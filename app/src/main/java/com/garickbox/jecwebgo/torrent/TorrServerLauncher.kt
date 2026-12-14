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
 * иначе ephemeral от системы), запуск; проверка «жив + отвечает» и ретраи
 * на новых свободных портах выполняются в ФОНОВОМ потоке — main thread
 * сервиса никогда не блокируется (иначе ANR).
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

        val appCtx = ctx.applicationContext
        startAttempt(appCtx, lib, logFile, attempt = 1)

        // Фоновая проверка готовности: процесс жив и порт отвечает.
        // Не поднялся за 4 с — destroy и запуск на новом свободном порту (до 3 попыток).
        Thread {
            var tries = 0
            while (tries < 3) {
                val p = proc ?: break
                var ok = false
                val deadline = System.currentTimeMillis() + 4_000L
                while (System.currentTimeMillis() < deadline) {
                    if (!p.isAlive) break
                    if (isResponding(port)) { ok = true; break }
                    Thread.sleep(150)
                }
                if (ok && p.isAlive) {
                    Log.i(TAG, "TorrServer responding on port=$port")
                    break
                }
                tries++
                Log.w(TAG, "watchdog: attempt $tries not responding (alive=${p.isAlive}), restarting")
                var stopWatching = false
                synchronized(TorrServerLauncher) {
                    if (proc === p) {
                        try { p.destroy() } catch (_: Exception) {}
                        proc = null
                        if (tries < 3) startAttempt(appCtx, lib, logFile, attempt = tries + 1)
                    } else {
                        stopWatching = true
                    }
                }
                if (stopWatching) break
            }
        }.apply {
            name = "torrserver-watch"
            isDaemon = true
        }.start()
    }

    @Synchronized
    private fun startAttempt(ctx: Context, lib: File, logFile: File, attempt: Int) {
        val candidate = if (attempt == 1 && isPortFree(PREFERRED_PORT)) {
            PREFERRED_PORT
        } else {
            freeEphemeralPort()
        }
        try {
            val pb = ProcessBuilder(
                lib.absolutePath,
                "-p", candidate.toString(),
                "-d", ctx.filesDir.absolutePath
            )
                .redirectErrorStream(true)
                .redirectOutput(logFile)
            proc = pb.start()
            port = candidate
            Log.i(TAG, "started port=$candidate attempt=$attempt dir=${ctx.filesDir.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "start attempt $attempt fail: ${e.message}")
            proc = null
        }
    }

    fun stop() {
        try { proc?.destroy() } catch (_: Exception) {}
        proc = null
    }

    fun isAlive(): Boolean = proc?.isAlive == true
}
