package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.security.AppSecurityManager
import com.example.ui.theme.BackgroundWallpaperManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

/**
 * Custom Application entry point ensuring SQLCipher native libraries are loaded
 * before any local encrypted Room database access occurs, initializing PDFBox resources,
 * and trimming cached UI bitmaps under memory pressure.
 */
class MasroufiApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ensureSqlCipherLoaded()
        runCatching { PDFBoxResourceLoader.init(applicationContext) }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            BackgroundWallpaperManager.trimMemoryCache()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        super.onLowMemory()
        BackgroundWallpaperManager.trimMemoryCache()
    }

    companion object {
        @Volatile
        private var nativeLoaded: Boolean = false

        val isSqlCipherNativeLoaded: Boolean
            get() = nativeLoaded

        /**
         * Loads `libsqlcipher.so` via [System.loadLibrary] once per process.
         * In local JVM / Robolectric unit tests (where Android native `.so` binaries
         * are absent on the host OS), safely returns `false` without throwing.
         */
        fun ensureSqlCipherLoaded(): Boolean {
            if (nativeLoaded) return true
            return synchronized(this) {
                if (nativeLoaded) return true
                try {
                    System.loadLibrary("sqlcipher")
                    nativeLoaded = true
                    true
                } catch (e: UnsatisfiedLinkError) {
                    if (AppSecurityManager.isRunningInUnitTest()) {
                        false
                    } else {
                        throw e
                    }
                }
            }
        }
    }
}
