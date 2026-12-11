package com.runes.sunrex.ui

import android.content.Intent
import android.net.Uri

/**
 * A6 (#8): Settings → "Privacy policy" opens the hosted policy in the user's browser. Opening a link needs no
 * INTERNET permission: the browser loads it, Sunrex sends nothing.
 */
object PrivacyPolicy {
    /** The hosted policy page. Empty (placeholder) until chat gives the URL; the button stays disabled until then. */
    const val URL = ""

    /** The browser intent, or null while no URL is set (or [url] isn't an https link). */
    fun intent(url: String = URL): Intent? = url.takeIf { it.startsWith("https://") }
        ?.let { Intent(Intent.ACTION_VIEW, Uri.parse(it)).addCategory(Intent.CATEGORY_BROWSABLE) }
}
