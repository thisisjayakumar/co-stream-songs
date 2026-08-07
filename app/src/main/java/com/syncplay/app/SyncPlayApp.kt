package com.syncplay.app

import android.app.Application
import com.syncplay.app.core.logging.DebugLogManager
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class SyncPlayApp : Application() {

    @Inject
    lateinit var debugLogManager: DebugLogManager

    override fun onCreate() {
        super.onCreate()
        Timber.plant(Timber.DebugTree())
        Timber.i("SyncPlay Application Initialized (Debug Logging Active)")
    }
}
