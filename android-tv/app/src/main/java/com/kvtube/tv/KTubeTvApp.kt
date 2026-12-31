package com.kvtube.tv

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.kvtube.tv.data.api.ApiClient
import com.kvtube.tv.data.api.MpdGenerator
import com.kvtube.tv.player.TvPlaybackManager
import com.kvtube.tv.viewmodel.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class KTubeTvApp : Application(), ImageLoaderFactory {
    companion object {
        lateinit var instance: KTubeTvApp
            private set
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun isLowRamDevice(): Boolean {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        if (am.isLowRamDevice) return true
        val memInfo = ActivityManager.MemoryInfo()
        return runCatching {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem in 1L..2_500_000_000L
        }.getOrDefault(false)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Standalone YouTube Innertube mode (v2.0.1-tv): bootstrap Google OAuth, WebView JS decipherer & NewPipeExtractor.
        com.kvtube.tv.data.api.TvJsDecipherer.init(this)
        scope.launch {
            try {
                MpdGenerator.cleanupOldMpds(this@KTubeTvApp)
                com.kvtube.tv.data.auth.TvYouTubeAuth.bootstrap(this@KTubeTvApp)
                com.kvtube.tv.data.api.InnerTubeApi.ensureNewPipe()
                com.kvtube.tv.data.local.TvPrefs(this@KTubeTvApp).bootstrap()
            } catch (_: Exception) {}
        }
    }

    override fun newImageLoader(): ImageLoader {
        val lowRam = isLowRamDevice()
        return ImageLoader.Builder(this)
            .okHttpClient(ApiClient.okHttp)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (lowRam) 0.08 else 0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_image_cache"))
                    .maxSizeBytes((if (lowRam) 32L else 64L) * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
            PlayerViewModel.clearCaches()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            TvPlaybackManager.onMemoryPressureIfInitialized(isBackground = true)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        PlayerViewModel.clearCaches()
        TvPlaybackManager.onMemoryPressureIfInitialized(isBackground = false)
    }
}
