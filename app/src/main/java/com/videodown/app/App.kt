package com.videodown.app

import android.app.Application
import com.videodown.app.adblock.AdBlocker
import com.videodown.app.detect.Thumbnails
import com.videodown.app.download.DownloadManager

/** Runs once when the app process starts, before any screen. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadManager.init(this)
        Thumbnails.init(this)
        AdBlocker.init(this)
    }
}
