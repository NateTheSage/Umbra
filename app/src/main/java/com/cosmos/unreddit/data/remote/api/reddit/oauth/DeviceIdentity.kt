package com.cosmos.unreddit.data.remote.api.reddit.oauth

import com.squareup.moshi.JsonClass
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/**
 * The made-up "device" this install presents to Reddit when it asks for an anonymous
 * token as the official Android app. It is created once per install and kept, as a
 * real app install would be, until the user resets it in Settings.
 *
 * Nothing here identifies the user or their phone: every value is random or picked
 * from a public list.
 */
@JsonClass(generateAdapter = true)
data class DeviceIdentity(
    /** Random UUID sent as `client-vendor-id` and `X-Reddit-Device-Id`. */
    val deviceId: String,
    /** An official app version, e.g. `Version 2024.47.0/Build 2029755`. */
    val appVersion: String,
    val androidVersion: Int,
    /** Network quality value the app reports, e.g. `12.345`. */
    val qos: String,
    val mediaCodecs: String,
    /** When this identity was made; 0 for identities saved before this was recorded. */
    val createdAtMillis: Long = 0
) {

    val userAgent: String
        get() = "Reddit/$appVersion/Android $androidVersion"

    /** Headers the official app sends with every request, token request included. */
    fun headers(): Map<String, String> = mapOf(
        "User-Agent" to userAgent,
        "x-reddit-retry" to "algo=no-retries",
        "x-reddit-compression" to "1",
        "x-reddit-qos" to qos,
        "x-reddit-media-codecs" to mediaCodecs,
        "client-vendor-id" to deviceId,
        "X-Reddit-Device-Id" to deviceId
    )

    companion object {
        private const val MIN_ANDROID = 10
        private const val MAX_ANDROID = 16

        fun generate(
            appVersions: List<String>,
            random: Random = Random.Default,
            nowMillis: Long = System.currentTimeMillis()
        ): DeviceIdentity {
            require(appVersions.isNotEmpty()) { "No Reddit app versions available" }
            val qos = random.nextInt(1_000, 100_001) / 1000.0
            val codecs = buildString {
                append("available-codecs=video/avc, video/hevc")
                if (random.nextBoolean()) append(", video/x-vnd.on2.vp9")
            }
            return DeviceIdentity(
                deviceId = UUID(random.nextLong(), random.nextLong()).toVersion4().toString(),
                appVersion = appVersions[random.nextInt(appVersions.size)],
                androidVersion = random.nextInt(MIN_ANDROID, MAX_ANDROID + 1),
                qos = String.format(Locale.ROOT, "%.3f", qos),
                mediaCodecs = codecs,
                createdAtMillis = nowMillis
            )
        }

        /** Sets the version and variant bits so the UUID looks like `randomUUID()`'s. */
        private fun UUID.toVersion4(): UUID {
            val msb = (mostSignificantBits and -0xf001L) or 0x4000L
            val lsb = (leastSignificantBits and 0x3fffffffffffffffL) or Long.MIN_VALUE
            return UUID(msb, lsb)
        }
    }
}
