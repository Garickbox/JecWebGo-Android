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
import coil.request.SuccessResult
import com.garickbox.jecwebgo.data.network.HttpClient

class JecWebApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.garickbox.jecwebgo.data.download.DownloadRepository.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .respectCacheHeaders(false)
            .callFactory(
                HttpClient.newDerivedClient(connectSec = 15, readSec = 30, writeSec = 15, callSec = 30)
            )
            .diskCache {
                DiskCache.Builder()
                    .directory(filesDir.resolve("image_cache"))
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .eventListener(object : EventListener {
                override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                    if (BuildConfig.DEBUG) Log.d("JecWeb:poster", "OK ${request.data}")
                }
                override fun onError(request: ImageRequest, result: ErrorResult) {
                    Log.e("JecWeb:poster", "ERR ${request.data} → ${result.throwable.message}")
                }
            })
            .build()
    }
}
