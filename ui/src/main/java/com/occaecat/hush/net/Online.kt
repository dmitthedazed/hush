package com.occaecat.hush.net

import com.occaecat.hush.settings.AppSettings
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Thrown instead of connecting while the user has online features switched off. */
class OfflineException : IOException("Online features are switched off in Hush's settings")

/**
 * The one door every request Hush makes goes through. With "Online features" off in the app settings nothing is
 * opened at all: callers get an [OfflineException], which they treat like any other failed request.
 */
object Online {
    /**
     * Whether this app goes online at all. The TV and watch apps don't (they hold no INTERNET permission) and say so
     * at start-up, so shared code that would fetch something gets the same [OfflineException] as with the setting off.
     */
    @Volatile var supported = true

    val allowed: Boolean get() = supported && AppSettings.values.value.online

    @Throws(IOException::class)
    fun check() {
        if (!allowed) throw OfflineException()
    }

    @Throws(IOException::class)
    fun open(url: URL): HttpURLConnection {
        check()
        return url.openConnection() as HttpURLConnection
    }

    @Throws(IOException::class)
    fun open(url: String): HttpURLConnection = open(URL(url))
}
