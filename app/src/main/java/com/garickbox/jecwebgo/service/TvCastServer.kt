package com.garickbox.jecwebgo.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.garickbox.jecwebgo.MainActivity
import com.garickbox.jecwebgo.ui.common.PlayActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets

/**
 * Лёгкий LAN HTTP-приёмник (порт 8099) внутри TorrServerService:
 * позволяет телефону отправлять раздачу прямо в плеер JecWeb Go на Android TV ("кликнул — смотрю").
 */
object TvCastServer {
    const val PORT = 8099
    private const val TAG = "TvCastServer"
    private const val MAX_BODY_BYTES = 262_144
    private const val CAST_NOTIF_CH = "jecweb_tv_cast"
    private const val CAST_NOTIF_ID = 8810

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var running = false
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var appCtx: Context? = null

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        if (running) return
        running = true
        val t = Thread({
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(PORT))
                }
                serverSocket = ss
                android.util.Log.i(TAG, "listening on 0.0.0.0:$PORT")
                while (running && !ss.isClosed) {
                    val client = try {
                        ss.accept()
                    } catch (_: Exception) {
                        if (!running) break else continue
                    }
                    scope.launch { handleClient(client) }
                }
            } catch (e: Exception) {
                if (running) android.util.Log.e(TAG, "server error: ${e.message}")
            } finally {
                running = false
            }
        }, "JecWeb-TvCast")
        t.isDaemon = true
        t.start()
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                s.soTimeout = 5000
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLineAscii(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    writeResponse(s, 400, "{\"ok\":false}")
                    return
                }
                val method = parts[0].uppercase()
                val path = parts[1].substringBefore('?')

                var contentLength = 0
                while (true) {
                    val h = readLineAscii(input) ?: break
                    if (h.isEmpty()) break
                    val idx = h.indexOf(':')
                    if (idx > 0 && h.substring(0, idx).trim().equals("Content-Length", ignoreCase = true)) {
                        contentLength = h.substring(idx + 1).trim().toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
                    }
                }

                if (method == "OPTIONS") {
                    writeResponse(s, 200, "")
                    return
                }

                if (method == "GET" && (path == "/" || path == "/ping")) {
                    writeResponse(s, 200, "{\"app\":\"JecWebGo\",\"tv\":true,\"port\":$PORT}")
                    return
                }

                if (method == "POST" && path == "/play") {
                    val bodyBytes = if (contentLength > 0) readExact(input, contentLength) else ByteArray(0)
                    val bodyStr = String(bodyBytes, StandardCharsets.UTF_8)
                    val obj = JSONObject(bodyStr)
                    val magnet = obj.optString("magnet", "").trim()
                    val title = obj.optString("title", "Видео").ifBlank { "Видео" }
                    val poster = obj.optString("poster", "")
                    val description = obj.optString("description", "")

                    if (magnet.isBlank()) {
                        writeResponse(s, 400, "{\"ok\":false,\"error\":\"empty_magnet\"}")
                        return
                    }

                    val ctx = appCtx
                    if (ctx == null) {
                        writeResponse(s, 503, "{\"ok\":false,\"error\":\"no_context\"}")
                        return
                    }

                    scope.launch(Dispatchers.Main) {
                        try {
                            PlayActions.playPhone(ctx, scope, magnet, title, poster, description)
                            bringPlayerToFront(ctx, title)
                        } catch (e: Exception) {
                            android.util.Log.e(TAG, "launch play fail: ${e.message}")
                        }
                    }

                    writeResponse(s, 200, "{\"ok\":true}")
                    return
                }

                writeResponse(s, 404, "{\"ok\":false,\"error\":\"not_found\"}")
            } catch (e: Exception) {
                android.util.Log.w(TAG, "client fail: ${e.message}")
                runCatching { writeResponse(s, 500, "{\"ok\":false}") }
            }
        }
    }

    private fun bringPlayerToFront(ctx: Context, title: String) {
        val launchIntent = Intent(ctx, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        runCatching { ctx.startActivity(launchIntent) }

        // Резерв на случай блокировки background startActivity прошивкой Android TV
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel(CAST_NOTIF_CH, "Запуск на ТВ", NotificationManager.IMPORTANCE_HIGH)
                )
            }
            val pi = PendingIntent.getActivity(ctx, 8099, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notif = NotificationCompat.Builder(ctx, CAST_NOTIF_CH)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("📺 Запуск на ТВ")
                .setContentText(title)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setTimeoutAfter(8000L)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .build()
            nm.notify(CAST_NOTIF_ID, notif)
        } catch (_: Exception) {
        }
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString(StandardCharsets.US_ASCII.name())
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                out.write(b)
                if (out.size() > 4096) break
            }
        }
        return out.toString(StandardCharsets.US_ASCII.name())
    }

    private fun readExact(input: BufferedInputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var off = 0
        while (off < len) {
            val n = input.read(buf, off, len - off)
            if (n <= 0) break
            off += n
        }
        return if (off == len) buf else buf.copyOf(off)
    }

    private fun writeResponse(socket: Socket, code: Int, jsonBody: String) {
        val bytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            503 -> "Service Unavailable"
            else -> "Error"
        }
        val headers = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(statusText).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        val out = socket.getOutputStream()
        out.write(headers)
        if (bytes.isNotEmpty()) out.write(bytes)
        out.flush()
    }
}
