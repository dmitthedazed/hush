package com.occaecat.hush.tv

import android.app.Application
import com.occaecat.hush.devices.Shell
import com.occaecat.hush.net.Online
import com.occaecat.hush.settings.AppSettings

class HushTvApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before any brand starts: they skip their phone-only work for this shell.
        Shell.current = Shell.TV
        // No INTERNET permission here: renders and firmware lookups that would go online fail quietly instead.
        Online.supported = false
        AppSettings.init(this)
        TvDevices.launch(this)
    }
}
