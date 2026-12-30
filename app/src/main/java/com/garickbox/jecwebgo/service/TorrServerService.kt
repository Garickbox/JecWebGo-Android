package com.garickbox.jecwebgo.service
import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.torrent.TorrServerLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

class TorrServerService : Service() {
    companion object {
        private const val CH = "jecweb"
        private const val ID = 8809
        private const val TAG = "TorrServer"
        fun start(ctx: Context) {
            val i = Intent(ctx, TorrServerService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(
            NotificationChannel(CH, "TorrServer", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(ID, NotificationCompat.Builder(this, CH)
            .setContentTitle("JecWeb Go")
            .setContentText("TorrServer running")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true).build())
        TorrServerLauncher.start(this)
        TvCastServer.start(this)
        val prefs = getSharedPreferences("torrsettings", android.content.Context.MODE_PRIVATE)
        val configDb = java.io.File(filesDir, "config.db")
        val configAge = if (configDb.exists()) System.currentTimeMillis() - configDb.lastModified() else Long.MAX_VALUE
        val forceReapply = configAge > 24L * 60 * 60 * 1000
        val alreadyApplied = prefs.getBoolean("settings_v2_done", false) && !forceReapply
        android.util.Log.i(TAG, "settings check: configAge=${configAge}ms forceReapply=$forceReapply alreadyApplied=$alreadyApplied")
        if (!alreadyApplied) {
            scope.launch {
                if (applySettings()) {
                    prefs.edit().putBoolean("settings_v2_done", true).apply()
                }
            }
        } else {
            android.util.Log.i(TAG, "settings already applied, skip (torrents preserved)")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    /** Retry POST /settings до 15 сек — пока TorrServer не поднимется */
    private suspend fun applySettings(): Boolean {
        val cacheFolder = java.io.File(filesDir, "torrents_cache").apply { mkdirs() }
        val realPath = cacheFolder.absolutePath
        val freeBytes = cacheFolder.usableSpace
        val lowMem = com.garickbox.jecwebgo.ui.common.TvSupport.isLowRam(this) ||
            com.garickbox.jecwebgo.ui.common.TvSupport.isTvHardware(this) ||
            freeBytes < 4L * 1024L * 1024L * 1024L
        val cacheSizeBytes = if (lowMem) {
            (freeBytes / 4L).coerceIn(64L * 1024L * 1024L, 256L * 1024L * 1024L)
        } else {
            2147483648L
        }
        val preloadPct = if (lowMem) 30 else 100
        val connLimit = if (lowMem) 25 else 50

        val body = JSONObject().apply {
            put("action", "set")
            put("sets", JSONObject().apply {
                put("CacheSize", cacheSizeBytes)
                put("PreloadCache", preloadPct)
                put("ReaderReadAHead", 95)
                put("UseDisk", true)
                put("TorrentsSavePath", realPath)
                put("RemoveCacheOnDrop", true)
                put("ConnectionsLimit", connLimit)
                put("TorrentDisconnectTimeout", 1800)
            })
        }.toString()

        for (attempt in 1..10) {
            val url = "${TorrServerLauncher.baseUrl()}/settings"
            try {
                val resp = HttpClient.postJson(url, body)
                android.util.Log.i(TAG, "settings applied (attempt $attempt, $url): ${resp.take(80)}")
                android.util.Log.i(TAG, "settings: CacheSize=${cacheSizeBytes / (1024 * 1024)}MB conn=$connLimit preload=$preloadPct Path=$realPath")
                return true
            } catch (e: Exception) {
                android.util.Log.w(TAG, "settings attempt $attempt fail ($url): ${e.message}")
                delay(1500)
            }
        }
        android.util.Log.e(TAG, "settings FAILED after 10 attempts")
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        TvCastServer.stop()
        TorrServerLauncher.stop()
        super.onDestroy()
    }
    override fun onBind(i: Intent?): IBinder? = null
}
