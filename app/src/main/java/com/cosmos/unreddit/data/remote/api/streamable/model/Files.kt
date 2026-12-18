package com.cosmos.unreddit.data.remote.api.streamable.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class Files(
    @Json(name = "mp4")
    val mp4: VideoFile?,

    @Json(name = "mp4-mobile")
    val mp4Mobile: VideoFile? = null
) {
    /** The best available file, as an absolute HTTPS URL. */
    val bestUrl: String?
        get() = (mp4 ?: mp4Mobile)?.url?.let { if (it.startsWith("//")) "https:$it" else it }
}
