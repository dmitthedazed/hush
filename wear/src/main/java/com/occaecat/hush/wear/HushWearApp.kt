package com.occaecat.hush.wear

import android.app.Application
import com.occaecat.hush.devices.Shell
import com.occaecat.hush.net.Online
import com.occaecat.hush.settings.AppSettings
import com.occaecat.hush.wear.hub.HushHub
import com.occaecat.hush.wear.hub.WatchDevices

class HushWearApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before any brand starts: they skip their phone-only work for this shell.
        Shell.current = Shell.WATCH
        // No INTERNET permission here: anything shared that would go online fails quietly instead.
        Online.supported = false
        AppSettings.init(this)
        WatchDevices.start(this)
        HushHub.get(this)
    }
}
