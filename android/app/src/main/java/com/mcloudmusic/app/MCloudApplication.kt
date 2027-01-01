package com.mcloudmusic.app

import android.app.Application

class MCloudApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        QuarkLibraryController.init(this)
        QuarkVideoController.init(this)
    }
}
