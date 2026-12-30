package com.garickbox.jecwebgo.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.garickbox.jecwebgo.data.network.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/**
 * Автообновление с GitHub Releases (Garickbox/JecWebGo-Android).
 * Релизы CI выходят тегами build-<N> (versionCode = GITHUB_RUN_NUMBER), asset — JecWebGo.apk.
 * Сравнение: build-номер тега vs установленный versionCode.
 */
object AppUpdater {

    private const val API_LATEST = "https://api.github.com/repos/Garickbox/JecWebGo-Android/releases/latest"
    private const val PREFS = "app_update"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    private const val UA = "JecWebGo-Updater"

    private val checkClient by lazy {
        HttpClient.newDerivedClient(connectSec = 5, readSec = 8, writeSec = 5, callSec = 10)
    }

    data class UpdateInfo(
        val build: Int,
        val tag: String,
        val apkUrl: String,
        val sizeBytes: Long,
        val notes: String?
    )

    fun currentVersionCode(ctx: Context): Long = try {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
    } catch (_: Exception) {
        1L
    }

    private fun isDismissed(ctx: Context, build: Int): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("dismissed_build", -1) >= build

    fun dismiss(ctx: Context, build: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("dismissed_build", build).apply()
    }

    /** null — свежее нет / проверка была <24ч назад / уже отклоняли / сеть недоступна. force=true игнорирует лимит и «Позже». */
    suspend fun checkLatest(ctx: Context, force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) {
            return@withContext null
        }
        try {
            val req = Request.Builder()
                .url(API_LATEST)
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .build()
            val json = checkClient.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                r.body?.string().orEmpty()
            }
            if (json.isBlank()) return@withContext null
            prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
            val root = JSONObject(json)
            val tag = root.optString("tag_name")
            val build = Regex("build-(\\d+)").find(tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: return@withContext null
            if (build.toLong() <= currentVersionCode(ctx)) return@withContext null
            if (!force && isDismissed(ctx, build)) return@withContext null
            val assets = root.optJSONArray("assets") ?: return@withContext null
            var apkUrl = ""
            var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.optString("browser_download_url")
                    size = a.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl.isBlank()) null
            else UpdateInfo(
                build = build,
                tag = tag,
                apkUrl = apkUrl,
                sizeBytes = size,
                notes = root.optString("body").ifBlank { null }
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Скачивает APK в cacheDir/update/JecWebGo.apk, onProgress — доля 0..1 (если размер известен). */
    suspend fun downloadApk(ctx: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
            val out = File(dir, "JecWebGo.apk")
            val req = Request.Builder().url(info.apkUrl).header("User-Agent", UA).build()
            HttpClient.downloadClient.newCall(req).execute().use { resp ->
                val body = resp.body ?: throw IllegalStateException("Пустое тело ответа")
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes.takeIf { it > 0 } ?: -1L
                body.byteStream().use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            read += n
                            if (total > 0) onProgress((read.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            out
        }

    /** Открывает системный установщик; без разрешения на установку ведёт в настройки. */
    fun installApk(ctx: Context, apk: File) {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${ctx.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(intent)
    }
}
