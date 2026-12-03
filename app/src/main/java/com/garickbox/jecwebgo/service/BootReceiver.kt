package com.garickbox.jecwebgo.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.MY_PACKAGE_REPLACED") {
            if (com.garickbox.jecwebgo.ui.common.TvSupport.isTvHardware(context)) {
                try {
                    TorrServerService.start(context)
                } catch (e: Exception) {
                    Log.e("JecWeb", "BootReceiver TV service start fail: ${e.message}")
                }
            }
            val pending = com.garickbox.jecwebgo.data.store.DownloadStateStore.load(context)
            if (pending.isEmpty()) {
                Log.d("JecWeb", "BootReceiver: ${intent.action} -> queue empty, skip DownloadService")
                return
            }
            Log.d("JecWeb", "BootReceiver: ${intent.action} -> start DownloadService (${pending.size} pending)")
            try { DownloadService.start(context) } catch (e: Exception) {
                Log.e("JecWeb", "BootReceiver start fail: ${e.message}")
            }
        }
    }
}
