package com.garickbox.jecwebgo.ui.common

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.domain.TorrentRepository
import com.garickbox.jecwebgo.domain.model.Settings
import com.garickbox.jecwebgo.util.MagnetUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

object TvSupport {
    fun isTvHardware(ctx: Context): Boolean {
        return try {
            val um = ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            val isTvMode = um?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
            val hasLeanback = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
            isTvMode || hasLeanback
        } catch (_: Exception) {
            false
        }
    }

    fun isTvUi(ctx: Context, settings: Settings? = null): Boolean {
        return when (settings?.tv_ui_mode) {
            "tv" -> true
            "phone" -> false
            else -> isTvHardware(ctx)
        }
    }

    fun isLowRam(ctx: Context): Boolean {
        return try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am == null) return false
            if (am.isLowRamDevice) return true
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.totalMem <= 3L * 1024L * 1024L * 1024L
        } catch (_: Exception) {
            false
        }
    }

    fun overscanPaddingDp(pct: Int): Dp = (pct.coerceIn(0, 8) * 4).dp

    fun localLanIp(): String? {
        return try {
            val candidates = mutableListOf<String>()
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("127.")) candidates.add(ip)
                    }
                }
            }
            candidates.firstOrNull {
                it.startsWith("192.168.") || it.startsWith("10.") || it.startsWith("172.")
            } ?: candidates.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Быстрый ALPAC-style фокус для TV:
 * без тяжёлых blur-теней и лишних перерисовок — только чёткая контрастная рамка
 * и опциональный лёгкий zoom (отключаемый в liteMode для слабых приставок).
 */
fun Modifier.tvFocusable(
    focusedBorderColor: Color = Color(0xFF00A0D0),
    cornerRadius: Dp = 10.dp,
    borderWidth: Dp = 3.dp,
    liteMode: Boolean = false,
    scaleOnFocus: Float = 1.03f,
    enabled: Boolean = true
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val activeScale = if (focused && !liteMode && scaleOnFocus != 1f) scaleOnFocus else 1f
    this
        .onFocusChanged { focused = it.isFocused }
        .focusable(enabled = enabled)
        .graphicsLayer {
            scaleX = activeScale
            scaleY = activeScale
        }
        .then(
            if (focused) Modifier.border(borderWidth, focusedBorderColor, shape)
            else Modifier
        )
}

data class DiscoveredTvHost(
    val ip: String,
    val isJecWebTv: Boolean,
    val hasTorrServer: Boolean
)

object TvCastHelper {
    private val castClient = HttpClient.newDerivedClient(connectSec = 3, readSec = 8, writeSec = 5)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun probePort(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { sock ->
                sock.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun discoverTvHosts(): List<DiscoveredTvHost> = withContext(Dispatchers.IO) {
        val localIp = TvSupport.localLanIp() ?: return@withContext emptyList()
        val prefix = localIp.substringBeforeLast(".", "")
        if (prefix.isBlank()) return@withContext emptyList()

        val sem = Semaphore(32)
        coroutineScope {
            val jobs = (1..254).mapNotNull { host ->
                val ip = "$prefix.$host"
                if (ip == localIp) null
                else async(Dispatchers.IO) {
                    sem.withPermit {
                        val jecTv = probePort(ip, 8099, 260)
                        val torr = if (jecTv) true else probePort(ip, 8090, 220)
                        if (jecTv || torr) DiscoveredTvHost(ip, jecTv, torr) else null
                    }
                }
            }
            jobs.mapNotNull { it.await() }
                .sortedWith(compareByDescending<DiscoveredTvHost> { it.isJecWebTv }.thenBy { it.ip })
        }
    }

    suspend fun sendToTv(
        tvIp: String,
        magnet: String,
        title: String,
        poster: String = "",
        description: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val ip = tvIp.trim()
        if (ip.isBlank()) return@withContext Result.failure(IllegalArgumentException("Укажите IP адрес ТВ"))
        if (magnet.isBlank()) return@withContext Result.failure(IllegalArgumentException("Magnet-ссылка пуста"))

        // 1) Прямая отправка в JecWeb Go на Android TV (порт 8099)
        try {
            val payload = JSONObject().apply {
                put("magnet", magnet)
                put("title", title)
                put("poster", poster)
                put("description", description)
            }.toString()
            val req = Request.Builder()
                .url("http://$ip:8099/play")
                .post(payload.toRequestBody(jsonMedia))
                .build()
            castClient.newCall(req).execute().use { resp ->
                if (resp.code in 200..299) {
                    return@withContext Result.success("Открыто на JecWeb TV ($ip)")
                }
            }
        } catch (_: Exception) {
        }

        // 2) Fallback: TorrServer на ТВ (порт 8090) — добавляем торрент в библиотеку ТВ
        try {
            val enriched = MagnetUtil.enrich(magnet)
            val payload = JSONObject().apply {
                put("action", "add")
                put("link", enriched)
                put("title", title)
                put("poster", poster)
                put("save_to_db", true)
            }.toString()
            val req = Request.Builder()
                .url("http://$ip:8090/torrents")
                .post(payload.toRequestBody(jsonMedia))
                .build()
            castClient.newCall(req).execute().use { resp ->
                if (resp.code in 200..299) {
                    return@withContext Result.success("Добавлено на TorrServer ТВ ($ip:8090)")
                }
            }
        } catch (_: Exception) {
        }

        Result.failure(
            IllegalStateException("ТВ $ip не отвечает на :8099 (JecWeb TV) и :8090 (TorrServer). Откройте JecWeb Go на ТВ или проверьте IP.")
        )
    }

    suspend fun openExternalCast(
        ctx: Context,
        magnet: String,
        title: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (magnet.isBlank()) return@withContext Result.failure(IllegalArgumentException("Magnet-ссылка пуста"))
        val lanIp = TvSupport.localLanIp()
            ?: return@withContext Result.failure(IllegalStateException("Нет Wi-Fi/LAN IP для отдачи потока в сеть"))

        val added = TorrentRepository.addWithFile(magnet)
        val hash = added?.hash ?: MagnetUtil.hashOf(magnet)
        val idx = added?.firstVideoIndex ?: 1
        if (hash.isBlank()) {
            return@withContext Result.failure(IllegalStateException("TorrServer не смог открыть торрент"))
        }

        val streamUrl = "http://$lanIp:8090/stream?link=$hash&index=$idx&play"
        withContext(Dispatchers.Main) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(streamUrl), "video/*")
                putExtra("title", title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(viewIntent, "Передать поток на ТВ / внешний плеер").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
        }
        Result.success(streamUrl)
    }
}
