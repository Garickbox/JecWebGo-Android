package com.garickbox.jecwebgo.ui.common

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.data.store.SettingsStore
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
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets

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

object TvCinema {
    // Poster-wall (вариант C): глубокий тёмный фон, серо-синие поверхности, фиолетовый фокус
    val Bg = Color(0xFF05060B)
    val BgElev = Color(0xFF0C0F18)
    val Surface = Color(0xFF10131D)
    val SurfaceRaised = Color(0xFF1B202E)
    val PanelGlass = Color(0xE60B0E16)
    val BorderSubtle = Color(0x26FFFFFF)
    val Accent = Color(0xFF7C5CFF)
    val AccentSoft = Color(0x2E7C5CFF)
    val AccentRose = Color(0xFFFF5CA8)
    val Gold = Color(0xFFF6C453)
    val GoldInk = Color(0xFF1A1505)
    val Mint = Color(0xFF7CFFB0)
    val Text = Color(0xFFEDEFF5)
    val Muted = Color(0xFFA3A9BF)
}

/**
 * Быстрый TV-фокус в стиле ALPAC v2:
 * - виден с дивана на любом фоне (подсветка + толстая рамка + белый внешний контур);
 * - в liteMode / 1ГБ ТВ: 0 рекомпозиций, мгновенная отрисовка без анимации.
 */
@Composable
fun Modifier.tvFocusable(
    focusedBorderColor: Color = TvCinema.Accent,
    cornerRadius: Dp = 14.dp,
    borderWidth: Dp = 3.dp,
    liteMode: Boolean = false,
    scaleOnFocus: Float = 1.03f,
    enabled: Boolean = true
): Modifier {
    val focused = remember { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (!enabled) focused.value = false
    }
    val scaleModifier = if (!liteMode && scaleOnFocus > 1.001f) {
        val sc by animateFloatAsState(
            targetValue = if (enabled && focused.value) scaleOnFocus else 1f,
            animationSpec = tween(durationMillis = 130),
            label = "tvFocusScale"
        )
        Modifier.graphicsLayer {
            scaleX = sc
            scaleY = sc
        }
    } else {
        Modifier
    }
    return this
        .then(scaleModifier)
        .onFocusChanged { st ->
            val next = enabled && st.hasFocus
            if (focused.value != next) focused.value = next
        }
        .drawWithContent {
            drawContent()
            if (enabled && focused.value) {
                val strokePx = borderWidth.toPx()
                val half = strokePx / 2f
                val r = (cornerRadius.toPx() - half).coerceAtLeast(0f)
                drawRoundRect(
                    color = focusedBorderColor.copy(alpha = 0.22f),
                    topLeft = Offset(half, half),
                    size = Size(
                        (size.width - strokePx).coerceAtLeast(0f),
                        (size.height - strokePx).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(r, r)
                )
                drawRoundRect(
                    color = focusedBorderColor,
                    topLeft = Offset(half, half),
                    size = Size(
                        (size.width - strokePx).coerceAtLeast(0f),
                        (size.height - strokePx).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx)
                )
                if (focusedBorderColor != Color.White) {
                    val rimPx = 1.2.dp.toPx()
                    val rimHalf = rimPx / 2f
                    val rimR = (cornerRadius.toPx() - rimHalf).coerceAtLeast(0f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.95f),
                        topLeft = Offset(rimHalf, rimHalf),
                        size = Size(
                            (size.width - rimPx).coerceAtLeast(0f),
                            (size.height - rimPx).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius(rimR, rimR),
                        style = Stroke(width = rimPx)
                    )
                }
            }
        }
}

/**
 * Надёжный клик для пульта Android TV и тача:
 * срабатывает сразу на KeyDown (repeatCount == 0) для OK / Enter / NumpadEnter / ButtonA,
 * не теряется при рекомпозиции между KeyDown и KeyUp (лечит запуск «с 2–3 раза»),
 * и защищён коротким антидребезгом 250мс от двойного срабатывания.
 */
fun Modifier.tvClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    var lastFireMs by remember { mutableLongStateOf(0L) }
    var consumedDownKey by remember { mutableStateOf<Int?>(null) }

    fun fire() {
        if (!enabled) return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastFireMs < 250L) return
        lastFireMs = now
        onClick()
    }

    this
        .onPreviewKeyEvent { ev ->
            if (!enabled) return@onPreviewKeyEvent false
            val code = ev.nativeKeyEvent.keyCode
            val isOkKey = code == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                code == AndroidKeyEvent.KEYCODE_ENTER ||
                code == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER ||
                code == AndroidKeyEvent.KEYCODE_BUTTON_A
            if (!isOkKey) return@onPreviewKeyEvent false
            when (ev.type) {
                KeyEventType.KeyDown -> {
                    if (ev.nativeKeyEvent.repeatCount == 0) {
                        consumedDownKey = code
                        fire()
                    }
                    true
                }
                KeyEventType.KeyUp -> {
                    if (consumedDownKey == code) {
                        consumedDownKey = null
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = { fire() }
        )
}

enum class TvTargetKind {
    JECWEB,
    DLNA,
    KODI
}

data class TvTarget(
    val id: String,
    val name: String,
    val ip: String,
    val kind: TvTargetKind,
    val controlUrl: String = ""
)

object TvCastHelper {
    private val castClient = HttpClient.newDerivedClient(connectSec = 2, readSec = 8, writeSec = 5)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val xmlMedia = "text/xml; charset=utf-8".toMediaType()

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

    private fun isUrlHostAlive(urlStr: String, timeoutMs: Int = 350): Boolean {
        return try {
            val uri = URI(urlStr)
            val host = uri.host ?: return false
            val port = if (uri.port > 0) uri.port else 80
            probePort(host, port, timeoutMs)
        } catch (_: Exception) {
            false
        }
    }

    private fun isJecWebTvAlive(ip: String): Boolean {
        if (!probePort(ip, 8099, 260)) return false
        return try {
            val req = Request.Builder().url("http://$ip:8099/ping").get().build()
            castClient.newCall(req).execute().use { resp ->
                resp.code in 200..299 && (resp.body?.string()?.contains("JecWebGo") == true)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isKodiAlive(ip: String): Boolean {
        if (!probePort(ip, 8080, 220)) return false
        return try {
            val req = Request.Builder()
                .url("http://$ip:8080/jsonrpc")
                .post("""{"jsonrpc":"2.0","method":"JSONRPC.Ping","id":1}""".toRequestBody(jsonMedia))
                .build()
            castClient.newCall(req).execute().use { resp ->
                resp.code in 200..299 && (resp.body?.string()?.contains("pong") == true)
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Параллельный поиск устройств, которые МОГУТ СРАЗУ ПРОИГРАТЬ поток:
     * 1) JecWeb Go на Android TV (:8099)
     * 2) DLNA / UPnP Smart TV и ТВ-приставки (SSDP AVTransport:1)
     * 3) Kodi Media Center (:8080)
     */
    suspend fun discoverTargets(): List<TvTarget> = withContext(Dispatchers.IO) {
        val localIp = TvSupport.localLanIp()
        val prefix = localIp?.substringBeforeLast(".", "") ?: ""

        coroutineScope {
            val dlnaDeferred = async(Dispatchers.IO) { discoverDlnaRenderers() }
            val lanDeferred = async(Dispatchers.IO) {
                if (prefix.isBlank()) emptyList()
                else {
                    val sem = Semaphore(40)
                    (1..254).mapNotNull { host ->
                        val ip = "$prefix.$host"
                        if (ip == localIp) null
                        else async(Dispatchers.IO) {
                            sem.withPermit {
                                val found = mutableListOf<TvTarget>()
                                if (isJecWebTvAlive(ip)) {
                                    found.add(TvTarget("jecweb|$ip", "JecWeb TV ($ip)", ip, TvTargetKind.JECWEB))
                                }
                                if (isKodiAlive(ip)) {
                                    found.add(TvTarget("kodi|$ip", "Kodi ($ip)", ip, TvTargetKind.KODI))
                                }
                                found
                            }
                        }
                    }.flatMap { it.await() }
                }
            }

            val all = (lanDeferred.await() + dlnaDeferred.await())
                .distinctBy { it.id }
                .sortedWith(
                    compareBy<TvTarget> {
                        when (it.kind) {
                            TvTargetKind.JECWEB -> 0
                            TvTargetKind.DLNA -> 1
                            TvTargetKind.KODI -> 2
                        }
                    }.thenBy { it.name.lowercase() }
                )
            all
        }
    }

    private suspend fun discoverDlnaRenderers(): List<TvTarget> = withContext(Dispatchers.IO) {
        val locations = linkedSetOf<String>()
        try {
            val queries = listOf(
                "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: urn:schemas-upnp-org:service:AVTransport:1\r\n\r\n",
                "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"
            )
            val mcastAddr = InetAddress.getByName("239.255.255.250")
            DatagramSocket().use { sock ->
                sock.soTimeout = 300
                for (q in queries) {
                    val bytes = q.toByteArray(StandardCharsets.US_ASCII)
                    val pkt = DatagramPacket(bytes, bytes.size, mcastAddr, 1900)
                    runCatching { sock.send(pkt) }
                }
                val buf = ByteArray(4096)
                val deadline = System.currentTimeMillis() + 1100L
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val resp = DatagramPacket(buf, buf.size)
                        sock.receive(resp)
                        val txt = String(resp.data, 0, resp.length, StandardCharsets.UTF_8)
                        txt.lineSequence().forEach { line ->
                            if (line.startsWith("LOCATION:", ignoreCase = true)) {
                                val loc = line.substringAfter(':').trim()
                                if (loc.startsWith("http", ignoreCase = true)) locations.add(loc)
                            }
                        }
                    } catch (_: Exception) {
                        // socket receive timeout slice; continue until deadline
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (locations.isEmpty()) return@withContext emptyList()
        val sem = Semaphore(10)
        coroutineScope {
            locations.map { loc ->
                async(Dispatchers.IO) {
                    sem.withPermit { parseDlnaDevice(loc) }
                }
            }.mapNotNull { it.await() }
        }
    }

    private fun parseDlnaDevice(locationUrl: String): TvTarget? {
        return try {
            val req = Request.Builder().url(locationUrl).get().build()
            val xml = castClient.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) return null
                resp.body?.string().orEmpty()
            }
            if (xml.isBlank()) return null

            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }

            var friendlyName = ""
            var inService = false
            var curServiceType = ""
            var curControlUrl = ""
            var avControlUrl = ""
            var curTag = ""

            var ev = parser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        curTag = parser.name.lowercase()
                        if (curTag == "service") {
                            inService = true
                            curServiceType = ""
                            curControlUrl = ""
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            if (curTag == "friendlyname" && friendlyName.isBlank()) {
                                friendlyName = txt
                            } else if (inService && curTag == "servicetype") {
                                curServiceType = txt
                            } else if (inService && curTag == "controlurl") {
                                curControlUrl = txt
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val endName = parser.name.lowercase()
                        if (endName == "service") {
                            if (curServiceType.contains("AVTransport", ignoreCase = true) && curControlUrl.isNotBlank()) {
                                avControlUrl = curControlUrl
                            }
                            inService = false
                        }
                        curTag = ""
                    }
                }
                ev = parser.next()
            }

            if (avControlUrl.isBlank()) return null
            val resolvedControl = URI(locationUrl).resolve(avControlUrl).toString()
            val hostIp = URI(locationUrl).host ?: return null
            TvTarget(
                id = "dlna|$resolvedControl",
                name = friendlyName.ifBlank { "Smart TV ($hostIp)" },
                ip = hostIp,
                kind = TvTargetKind.DLNA,
                controlUrl = resolvedControl
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun xmlEscape(s: String): String = buildString(s.length + 16) {
        for (ch in s) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private suspend fun prepareLocalStream(magnet: String): Result<Triple<String, String, String>> {
        val lanIp = TvSupport.localLanIp()
            ?: return Result.failure(IllegalStateException("Нет Wi-Fi/LAN IP для передачи потока на ТВ"))
        val added = TorrentRepository.addWithFile(magnet)
        val hash = added?.hash ?: MagnetUtil.hashOf(magnet)
        val idx = added?.firstVideoIndex ?: 1
        val fname = added?.firstVideoName ?: ""
        if (hash.isBlank()) {
            return Result.failure(IllegalStateException("TorrServer на телефоне не смог открыть торрент"))
        }
        runCatching { TorrentRepository.waitReadyWarm(hash, idx, 3500L) }
        val streamUrl = "http://$lanIp:${com.garickbox.jecwebgo.torrent.TorrServerLauncher.port}/stream?link=$hash&index=$idx&play"
        return Result.success(Triple(streamUrl, fname, hash))
    }

    private fun sendDlnaSetAndPlay(controlUrl: String, streamUrl: String, title: String, fileName: String): Boolean {
        val mime = when (fileName.substringAfterLast(".", "").lowercase()) {
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "webm" -> "video/webm"
            "ts", "m2ts" -> "video/mp2t"
            else -> "video/mp4"
        }
        val escUrl = xmlEscape(streamUrl)
        val escTitle = xmlEscape(title.ifBlank { "Video" })
        val didl = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>$escTitle</dc:title><upnp:class>object.item.videoItem.movie</upnp:class><res protocolInfo="http-get:*:$mime:*">$escUrl</res></item></DIDL-Lite>"""

        fun soapCall(action: String, innerBody: String): Boolean {
            val envelope = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body>$innerBody</s:Body></s:Envelope>"""
            val req = Request.Builder()
                .url(controlUrl)
                .header("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
                .post(envelope.toRequestBody(xmlMedia))
                .build()
            return try {
                castClient.newCall(req).execute().use { it.code in 200..299 }
            } catch (_: Exception) {
                false
            }
        }

        val setWithMeta = """<u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><CurrentURI>$escUrl</CurrentURI><CurrentURIMetaData>${xmlEscape(didl)}</CurrentURIMetaData></u:SetAVTransportURI>"""
        val setPlain = """<u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><CurrentURI>$escUrl</CurrentURI><CurrentURIMetaData></CurrentURIMetaData></u:SetAVTransportURI>"""
        if (!soapCall("SetAVTransportURI", setWithMeta) && !soapCall("SetAVTransportURI", setPlain)) {
            return false
        }
        val playBody = """<u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play>"""
        return soapCall("Play", playBody)
    }

    /**
     * Мгновенный запуск потока на выбранном ТВ (никакого ручного поиска в TorrServer):
     * JECWEB -> запускает плеер в JecWeb Go на ТВ;
     * DLNA -> сразу отправляет HTTP-поток и нажимает Play на Smart TV;
     * KODI -> сразу запускает поток fullscreen в Kodi.
     */
    suspend fun castToTarget(
        ctx: Context,
        target: TvTarget,
        magnet: String,
        title: String,
        poster: String = "",
        description: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        if (magnet.isBlank()) return@withContext Result.failure(IllegalArgumentException("Magnet-ссылка пуста"))

        when (target.kind) {
            TvTargetKind.JECWEB -> {
                val payload = JSONObject().apply {
                    put("magnet", magnet)
                    put("title", title)
                    put("poster", poster)
                    put("description", description)
                }.toString()
                try {
                    val req = Request.Builder()
                        .url("http://${target.ip}:8099/play")
                        .post(payload.toRequestBody(jsonMedia))
                        .build()
                    castClient.newCall(req).execute().use { resp ->
                        if (resp.code in 200..299) {
                            saveRememberedTarget(ctx, target)
                            return@withContext Result.success("▶ Запущено на ${target.name}")
                        }
                    }
                } catch (_: Exception) {
                }
                Result.failure(IllegalStateException("${target.name} не ответил на :8099"))
            }

            TvTargetKind.DLNA -> {
                val prep = prepareLocalStream(magnet).getOrElse { return@withContext Result.failure(it) }
                val (streamUrl, fname, _) = prep
                val ok = sendDlnaSetAndPlay(target.controlUrl, streamUrl, title, fname)
                if (ok) {
                    saveRememberedTarget(ctx, target)
                    Result.success("▶ Поток запущен на ${target.name}")
                } else {
                    Result.failure(IllegalStateException("ТВ ${target.name} отклонил DLNA-поток (проверьте формат или используйте «Системный Cast / Плеер»)"))
                }
            }

            TvTargetKind.KODI -> {
                val prep = prepareLocalStream(magnet).getOrElse { return@withContext Result.failure(it) }
                val (streamUrl, _, _) = prep
                val payload = JSONObject().apply {
                    put("jsonrpc", "2.0")
                    put("id", 1)
                    put("method", "Player.Open")
                    put("params", JSONObject().apply {
                        put("item", JSONObject().apply {
                            put("file", streamUrl)
                        })
                    })
                }.toString()
                val ok = try {
                    val req = Request.Builder()
                        .url("http://${target.ip}:8080/jsonrpc")
                        .post(payload.toRequestBody(jsonMedia))
                        .build()
                    castClient.newCall(req).execute().use { it.code in 200..299 }
                } catch (_: Exception) {
                    false
                }
                if (ok) {
                    saveRememberedTarget(ctx, target)
                    Result.success("▶ Поток запущен в Kodi (${target.ip})")
                } else {
                    Result.failure(IllegalStateException("Kodi (${target.ip}:8080) не запустил поток"))
                }
            }
        }
    }

    /**
     * Отправка по введённому вручную IP:
     * проверяем JecWeb TV (:8099), Kodi (:8080), и DLNA-рендерер на этом IP — чтобы СРАЗУ стримить на экран ТВ.
     */
    suspend fun castByIp(
        ctx: Context,
        ipInput: String,
        magnet: String,
        title: String,
        poster: String = "",
        description: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val ip = ipInput.trim()
        if (ip.isBlank()) return@withContext Result.failure(IllegalArgumentException("Укажите IP телевизора"))

        if (isJecWebTvAlive(ip)) {
            return@withContext castToTarget(
                ctx, TvTarget("jecweb|$ip", "JecWeb TV ($ip)", ip, TvTargetKind.JECWEB),
                magnet, title, poster, description
            )
        }
        val dlnaOnIp = discoverDlnaRenderers().firstOrNull { it.ip == ip }
        if (dlnaOnIp != null) {
            return@withContext castToTarget(ctx, dlnaOnIp, magnet, title, poster, description)
        }
        if (isKodiAlive(ip)) {
            return@withContext castToTarget(
                ctx, TvTarget("kodi|$ip", "Kodi ($ip)", ip, TvTargetKind.KODI),
                magnet, title, poster, description
            )
        }
        Result.failure(
            IllegalStateException("На $ip не найден активный плеер (JecWeb TV :8099, DLNA или Kodi :8080). Откройте JecWeb Go на ТВ или выберите DLNA-ТВ из списка.")
        )
    }

    fun saveRememberedTarget(ctx: Context, target: TvTarget) {
        val cur = SettingsStore.load(ctx)
        val kindStr = when (target.kind) {
            TvTargetKind.JECWEB -> "jecweb"
            TvTargetKind.DLNA -> "dlna"
            TvTargetKind.KODI -> "kodi"
        }
        SettingsStore.save(
            ctx,
            cur.copy(
                tv_ip = target.ip,
                tv_cast_kind = kindStr,
                tv_dlna_control_url = if (target.kind == TvTargetKind.DLNA) target.controlUrl else "",
                tv_dlna_name = target.name
            )
        )
    }

    /**
     * «Кликнул — смотрю»: если ТВ уже запомнен и сейчас в сети — сразу запускает фильм на ТВ.
     * Возвращает null, если ТВ ещё не выбран или не отвечает (тогда открывается TvCastDialog).
     */
    suspend fun tryQuickCastSavedTarget(
        ctx: Context,
        magnet: String,
        title: String,
        poster: String = "",
        description: String = ""
    ): Result<String>? = withContext(Dispatchers.IO) {
        val s = SettingsStore.load(ctx)
        if (!s.tv_instant_cast || s.tv_cast_kind.isBlank()) return@withContext null

        val target = when (s.tv_cast_kind) {
            "dlna" -> {
                if (s.tv_dlna_control_url.isBlank() || !isUrlHostAlive(s.tv_dlna_control_url)) return@withContext null
                TvTarget(
                    id = "dlna|${s.tv_dlna_control_url}",
                    name = s.tv_dlna_name.ifBlank { "Smart TV (${s.tv_ip})" },
                    ip = s.tv_ip,
                    kind = TvTargetKind.DLNA,
                    controlUrl = s.tv_dlna_control_url
                )
            }
            "kodi" -> {
                if (s.tv_ip.isBlank() || !isKodiAlive(s.tv_ip)) return@withContext null
                TvTarget("kodi|${s.tv_ip}", s.tv_dlna_name.ifBlank { "Kodi (${s.tv_ip})" }, s.tv_ip, TvTargetKind.KODI)
            }
            "jecweb" -> {
                if (s.tv_ip.isBlank() || !isJecWebTvAlive(s.tv_ip)) return@withContext null
                TvTarget("jecweb|${s.tv_ip}", s.tv_dlna_name.ifBlank { "JecWeb TV (${s.tv_ip})" }, s.tv_ip, TvTargetKind.JECWEB)
            }
            else -> return@withContext null
        }

        val res = castToTarget(ctx, target, magnet, title, poster, description)
        if (res.isSuccess) res else null
    }

    suspend fun openExternalCast(
        ctx: Context,
        magnet: String,
        title: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (magnet.isBlank()) return@withContext Result.failure(IllegalArgumentException("Magnet-ссылка пуста"))
        val prep = prepareLocalStream(magnet).getOrElse { return@withContext Result.failure(it) }
        val streamUrl = prep.first
        withContext(Dispatchers.Main) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(streamUrl), "video/*")
                putExtra("title", title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(viewIntent, "Передать поток на ТВ / внешний Cast").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
        }
        Result.success(streamUrl)
    }
}
