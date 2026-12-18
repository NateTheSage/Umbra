package com.cosmos.unreddit.util

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class LinkValidator(link: String) {

    val validUrl: HttpUrl?

    val isValid: Boolean
        get() = validUrl != null

    init {
        val builder = StringBuilder()

        if (!link.startsWith("http:", ignoreCase = true) &&
            !link.startsWith("https:", ignoreCase = true)) {
            builder.append("https://")
        }

        builder.append(link)

        // HTTPS only: cleartext is blocked app-wide (network_security_config.xml).
        validUrl = builder.toString().toHttpUrlOrNull()?.takeIf { it.isHttps }
    }
}
