package com.cosmos.unreddit.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Opens a web page in a browser tab. The browser is named explicitly: once the user lets
 * this app open Reddit links by default, an unnamed VIEW intent for a reddit.com page
 * would come straight back here.
 */
object Browsers {

    /** Returns false if the link wasn't opened (not http(s), or no browser). */
    fun open(context: Context, link: String): Boolean {
        val uri = Uri.parse(link)
        if (uri.scheme?.lowercase() !in setOf("http", "https")) return false
        val intent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .build()
        CustomTabsClient.getPackageName(context, null)?.let { intent.intent.setPackage(it) }
        return try {
            intent.launchUrl(context, uri)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
