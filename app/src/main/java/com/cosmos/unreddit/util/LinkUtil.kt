package com.cosmos.unreddit.util

import android.webkit.MimeTypeMap
import com.cosmos.unreddit.data.model.MediaType
import com.cosmos.unreddit.data.remote.api.imgur.model.Image
import com.cosmos.unreddit.util.extension.extension
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object LinkUtil {

    /**
     * Browser user agent for media hosts (Redgifs, video CDNs). Redgifs ties its temporary
     * token to the user agent, so the token request, the API and the player must all
     * send this same value. Firefox 15 (2012) was increasingly refused.
     */
    const val USER_AGENT = "Mozilla/5.0 (Android 15; Mobile; rv:140.0) Gecko/140.0 Firefox/140.0"

    private val HTTP_REGEX = Regex("^\\bhttp\\b")

    private val GIF_REGEX = Regex("gif(v)?")
    private val REDDIT_VIDEO_REGEX = Regex("DASH_(\\d+)")

    private val SUBREDDIT_REGEX = Regex("/r/[A-Za-z0-9_-]{3,21}")
    private val USER_REGEX = Regex("/u/[A-Za-z0-9_-]{3,20}")

    private val REDDIT_LINK = Regex("((.+?)\\.)?reddit\\.com")
    private val IMGUR_LINK = Regex("([im]\\.)?(stack\\.)?imgur\\.(com|io)")
    private val GFYCAT_LINK = Regex("(.+?\\.)?gfycat\\.com")
    private val REDGIFS_LINK = Regex("(.+?\\.)?redgifs\\.com")
    private val STREAMABLE_LINK = Regex("(.+?\\.)?streamable\\.com")

    private const val REDDIT_SOUNDTRACK_NAME: String = "DASH_AUDIO_128"

    val String.https: String
        get() = this.replace(HTTP_REGEX, "https")

    fun getImageIdFromImgurLink(link: String): String {
        return link.toHttpUrlOrNull()?.pathSegments?.getOrNull(0) ?: ""
    }

    fun getAlbumIdFromImgurLink(link: String): String {
        return link.toHttpUrlOrNull()?.pathSegments?.getOrNull(1) ?: ""
    }

    fun getUrlFromImgurImage(image: Image, convertToMp4: Boolean = true): String {
        val ext = if (convertToMp4 && image.ext.contains(GIF_REGEX)) {
            ".mp4"
        } else {
            image.ext
        }
        return getUrlFromImgurId(image.hash, ext)
    }

    fun getUrlFromImgurId(hash: String, extension: String = ".jpeg"): String {
        return "https://i.imgur.com/$hash$extension"
    }

    fun getImgurVideo(link: String): String {
        return link.replace(GIF_REGEX, "mp4")
    }

    fun getRedditSoundTrack(link: String): String {
        return link.replace(REDDIT_VIDEO_REGEX, REDDIT_SOUNDTRACK_NAME)
    }

    /**
     * Reddit's HLS playlist for a v.redd.it video: video and audio together, in the
     * quality the connection allows. Null if [link] isn't a v.redd.it video.
     */
    fun getRedditHlsPlaylist(link: String): String? {
        val url = link.toHttpUrlOrNull() ?: return null
        if (url.host != "v.redd.it") return null
        val id = url.pathSegments.firstOrNull { it.isNotEmpty() } ?: return null
        return "https://v.redd.it/$id/HLSPlaylist.m3u8"
    }

    fun isHlsPlaylist(link: String): Boolean =
        link.toHttpUrlOrNull()?.encodedPath?.endsWith(".m3u8") == true

    fun isRedditSoundTrack(link: String): Boolean {
        return link.contains(REDDIT_SOUNDTRACK_NAME)
    }

    /** Last path segment of a media link, e.g. the ID in `redgifs.com/watch/<id>`. */
    fun getLastPathSegment(link: String): String {
        return link.toHttpUrlOrNull()?.pathSegments?.lastOrNull { it.isNotEmpty() } ?: link
    }

    /** The Internet Archive's latest copy of [link]. */
    fun getArchiveLink(link: String): String = "https://web.archive.org/web/2023/$link"

    fun getStreamableShortcode(link: String): String {
        return link.toHttpUrlOrNull()?.pathSegments?.getOrNull(0) ?: ""
    }

    fun getLinkType(link: String): MediaType {
        when {
            link.matches(SUBREDDIT_REGEX) -> return MediaType.REDDIT_SUBREDDIT
            link.matches(USER_REGEX) -> return MediaType.REDDIT_USER
            link.startsWith("/r/") -> return MediaType.REDDIT_PERMALINK
        }

        val httpUrl = link.toHttpUrlOrNull() ?: return MediaType.NO_MEDIA
        val domain = httpUrl.host
        val extension by lazy { link.extension }
        val mime by lazy { MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "" }

        return when {
            domain.matches(REDDIT_LINK) -> {
                if (httpUrl.pathSegments.contains("wiki")) {
                    // TODO: Handle Wiki links
                    MediaType.REDDIT_WIKI
                } else if (httpUrl.pathSegments.contains("poll")) {
                    MediaType.REDDIT_POLL
                } else {
                    MediaType.REDDIT_LINK
                }
            }

            domain.matches(IMGUR_LINK) -> {
                when {
                    link.contains("/a/") -> MediaType.IMGUR_ALBUM
                    link.contains("/gallery/") -> MediaType.IMGUR_GALLERY
                    extension.contains("gif") -> MediaType.IMGUR_GIF
                    mime.startsWith("video") -> MediaType.IMGUR_VIDEO
                    mime.startsWith("image") -> MediaType.IMGUR_IMAGE
                    else -> MediaType.IMGUR_LINK
                }
            }

            domain.matches(GFYCAT_LINK) -> MediaType.GFYCAT

            domain.matches(REDGIFS_LINK) -> MediaType.REDGIFS

            domain.matches(STREAMABLE_LINK) -> MediaType.STREAMABLE

            mime.startsWith("image") -> MediaType.IMAGE

            mime.startsWith("video") -> MediaType.VIDEO

            else -> MediaType.LINK
        }
    }

    /**
     * Makes a tapped link safe to open: Reddit-relative paths (`/message/compose`,
     * `/wiki/…`) become `https://www.reddit.com/…` and scheme-less `//host/…` gets https.
     * The app's own short forms (`/r/x`, `/u/x`) are kept, as they open in-app. Returns
     * null for anything that isn't http, https or mailto (javascript:, file:, intent:,
     * other apps' schemes): those are never opened.
     */
    fun normalizeLink(link: String): String? {
        val trimmed = link.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.matches(SUBREDDIT_REGEX) || trimmed.matches(USER_REGEX)) return trimmed
        if (trimmed.startsWith("/r/")) return trimmed

        val absolute = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "https://www.reddit.com$trimmed"
            else -> trimmed
        }

        val scheme = absolute.substringBefore(':', missingDelimiterValue = "").lowercase()
        return when (scheme) {
            "http", "https" -> absolute.takeIf { it.toHttpUrlOrNull() != null }
            "mailto" -> absolute.takeIf { it.length > "mailto:".length }
            // Reddit-style bare links ("reddit.com/r/x", "example.com/page").
            "" -> "https://$absolute".takeIf { '.' in absolute.substringBefore('/') }
                ?.takeIf { it.toHttpUrlOrNull() != null }
            else -> null
        }
    }

    /** Query parameters that only track who shared a link and where it was opened. */
    private val TRACKING_PARAMETERS = setOf(
        "share_id", "rdt", "ref", "ref_source", "ref_campaign", "correlation_id",
        "_branch_match_id", "_branch_referrer", "\$deep_link", "\$3p", "\$og_redirect",
        "fbclid", "gclid", "dclid", "msclkid", "igshid", "igsh", "mc_cid", "mc_eid",
        "yclid", "twclid", "si", "_ga", "_gl", "vero_id", "oly_enc_id", "oly_anon_id"
    )

    /**
     * Removes tracking parameters (utm_*, Reddit's share_id and rdt, branch.io's `$…`,
     * fbclid, gclid…) from a link before it is shared or copied. Other parameters, like
     * `context` on a comment link, are kept.
     */
    fun stripTracking(link: String): String {
        val url = link.toHttpUrlOrNull() ?: return link
        val tracked = url.queryParameterNames.filter { name ->
            val lower = name.lowercase()
            lower.startsWith("utm_") || lower in TRACKING_PARAMETERS
        }
        if (tracked.isEmpty()) return link
        return url.newBuilder()
            .apply { tracked.forEach { removeAllQueryParameters(it) } }
            .build()
            .toString()
    }

    fun getPermalinkFromMediaUrl(link: String): String {
        return link.toHttpUrlOrNull()?.pathSegments?.lastOrNull() ?: link
    }
}
