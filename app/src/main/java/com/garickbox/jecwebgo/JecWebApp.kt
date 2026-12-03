package com.garickbox.jecwebgo

import android.app.Application
import android.util.Log
import coil.EventListener
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.ui.common.TvSupport

class JecWebApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.garickbox.jecwebgo.data.download.DownloadRepository.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        val lowMem = TvSupport.isLowRam(this) || TvSupport.isTvHardware(this)
        return ImageLoader.Builder(this)
            .respectCacheHeaders(false)
            .allowRgb565(lowMem)
            .callFactory(
                HttpClient.newDerivedClient(connectSec = 15, readSec = 30, writeSec = 15, callSec = 30)
            )
            .diskCache {
                DiskCache.Builder()
                    .directory(filesDir.resolve("image_cache"))
                    .maxSizeBytes(if (lowMem) 64L * 1024 * 1024 else 200L * 1024 * 1024)
                    .build()
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (lowMem) 0.12 else 0.25)
                    .build()
            }
            .eventListener(object : EventListener {
                override fun onError(request: ImageRequest, result: ErrorResult) {
                    Log.e("JecWeb:poster", "ERR ${request.data} → ${result.throwable.message}")
                }
            })
            .build()
    }
}
