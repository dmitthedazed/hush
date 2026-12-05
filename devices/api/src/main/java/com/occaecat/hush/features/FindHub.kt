package com.occaecat.hush.features

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Google's Find Hub (formerly Find My Device): where headphones that joined its network through Fast Pair can be
 * rung and located. Hush only links to it; it has no access to that network and cannot tell whether a pair of
 * headphones was added there.
 */
object FindHub {
    const val PACKAGE = "com.google.android.apps.adm"
    const val WEB = "https://www.google.com/android/find"

    /** The Find Hub app when it is installed (the app must declare [PACKAGE] in its manifest queries), else the site. */
    fun intent(context: Context): Intent =
        (context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: Intent(Intent.ACTION_VIEW, Uri.parse(WEB)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
