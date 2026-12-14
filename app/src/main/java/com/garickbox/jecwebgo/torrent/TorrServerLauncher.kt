package com.garickbox.jecwebgo.torrent

import android.content.Context
import android.util.Log
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Запуск TorrServer с гарантией старта на СВОЁМ порту.
 * Если 8090 занят (зомби прошлого процесса, постороннее приложение) — бинарник
 * умирал на bind. Теперь: проба bind свободного порта (предпочтительно 8090,
 * иначе ephemeral от системы), запуск, проверка что процесс жив и порт отвечает;
 * при неудаче — следующий свободный порт, до 5 попыток в общем бюджете ~6 секунд.
 * Фактический порт — [port], все локальные URL строятся через [baseUrl].
 */
object TorrServerLauncher {
    private const val TAG = "TorrServer"
    private const val PREFERRED_PORT = 8090

    @Volatile private var proc: Process? = null

    /** Эффективный порт локального TorrServer (8090 или свободный ephemeral). */
    @Volatile var port: Int = PREFERRED_PORT
        private set

    fun baseUrl(): String = "http://127.0.0.1:$port"

    private fun isPortFree(p: Int): Boolean = try {
        ServerSocket().use { s ->
            s.reuseAddress = false
            s.bind(InetSocketAddress("127.0.0.1", p))
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun freeEphemeralPort(): Int = ServerSocket().use { s ->
        s.bind(InetSocketAddress("127.0.0.1", 0))
        s.localPort
    }

    private fun isResponding(p: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", p), 400); true }
    } catch (_: Exception) {
        false
    }

    @Synchronized
    fun start(ctx: Context) {
        if (proc?.isAlive == true) return
        val lib = File(ctx.applicationInfo.nativeLibraryDir, "libtorrserver.so")
        if (!lib.exists()) {
            Log.e(TAG, "not found: ${lib.absolutePath}")
            return
        }
        File(ctx.filesDir, "torrents_cache").mkdirs()

        val logFile = File(ctx.filesDir, "torrserver.log")
        if (logFile.exists() && logFile.length() > 5L * 1024L * 1024L) {
            logFile.writeText("")
        }

        val deadline = System.currentTimeMillis() + 6_000L
        for (attempt in 1..5) {
            val candidate = if (attempt == 1 && isPortFree(PREFERRED_PORT)) {
                PREFERRED_PORT
            } else {
                freeEphemeralPort()
            }
            var p: Process? = null
            try {
                val pb = ProcessBuilder(
                    lib.absolutePath,
                    "-p", candidate.toString(),
                    "-d", ctx.filesDir.absolutePath
                )
                    .redirectErrorStream(true)
                    .redirectOutput(logFile)
                p = pb.start()
                proc = p

                var ok = false
                while (System.currentTimeMillis() < deadline) {
                    if (!p.isAlive) break
                    if (isResponding(candidate)) { ok = true; break }
                    Thread.sleep(120)
                }
                if (p.isAlive && ok) {
                    port = candidate
                    Log.i(TAG, "started port=$candidate attempt=$attempt dir=${ctx.filesDir.absolutePath}")
                    return
                }
                Log.w(TAG, "attempt $attempt port=$candidate failed alive=${p.isAlive} responding=$ok")
            } catch (e: Exception) {
                Log.e(TAG, "start attempt $attempt fail: ${e.message}")
            }
            try { p?.destroy() } catch (_: Exception) {}
            proc = null
            if (System.currentTimeMillis() >= deadline) break
        }
        Log.e(TAG, "TorrServer failed to start after retries")
    }

    fun stop() {
        try { proc?.destroy() } catch (_: Exception) {}
        proc = null
    }

    fun isAlive(): Boolean = proc?.isAlive == true
}
