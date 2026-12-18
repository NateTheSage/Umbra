package com.cosmos.unreddit.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Upgrades plain-HTTP requests to HTTPS. Cleartext is forbidden by the network security
 * config, so without this an `http://` image or video link would simply fail; with it,
 * the content loads encrypted. `.onion` addresses are left alone (Tor encrypts them).
 */
object HttpsUpgrade {

    fun upgrade(url: HttpUrl): HttpUrl =
        if (url.scheme == "http" && !url.host.endsWith(".onion")) {
            url.newBuilder().scheme("https").port(if (url.port == 80) 443 else url.port).build()
        } else {
            url
        }

    /** String form for places that take URLs as text (the video player). */
    fun upgrade(url: String): String = url.toHttpUrlOrNull()?.let { upgrade(it).toString() } ?: url

    val interceptor = Interceptor { chain ->
        val request = chain.request()
        val upgraded = upgrade(request.url)
        val response: Response = if (upgraded == request.url) {
            chain.proceed(request)
        } else {
            chain.proceed(request.newBuilder().url(upgraded).build())
        }
        response
    }
}
