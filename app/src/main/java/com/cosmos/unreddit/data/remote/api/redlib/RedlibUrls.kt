package com.cosmos.unreddit.data.remote.api.redlib

import okhttp3.HttpUrl

/**
 * Redlib rewrites Reddit media URLs to go through the instance (`/img/…`, `/vid/…`).
 * The rest of the app recognises media by Reddit's own hosts (i.redd.it, v.redd.it,
 * …), so links are turned back into Reddit URLs. Media is then loaded from Reddit's
 * CDN, which isn't rate-limited like the API.
 */
object RedlibUrls {

    private data class Rule(val prefix: String, val toReddit: (String) -> String?)

    private val VIDEO = Regex("""^([^/]+)/(.+)$""")

    // Prefix match, longest first. Mirrors Redlib's format_url mapping in reverse.
    private val RULES = listOf(
        Rule("/preview/external-pre/") { "https://external-preview.redd.it/$it" },
        Rule("/preview/pre/") { "https://preview.redd.it/$it" },
        Rule("/thumb/a/") { "https://a.thumbs.redditmedia.com/$it" },
        Rule("/thumb/b/") { "https://b.thumbs.redditmedia.com/$it" },
        Rule("/img/") { "https://i.redd.it/$it" },
        Rule("/emoji/") { "https://emoji.redditmedia.com/$it" },
        Rule("/style/") { "https://styles.redditmedia.com/$it" },
        Rule("/static/") { "https://www.redditstatic.com/$it" },
        // /vid/<id>/<size> came from v.redd.it/<id>/DASH_<size>
        Rule("/vid/") { rest ->
            VIDEO.matchEntire(rest)?.let { "https://v.redd.it/${it.groupValues[1]}/DASH_${it.groupValues[2]}" }
        },
        // /hls/<id>/<playlist> came from v.redd.it/<id>/<playlist>
        Rule("/hls/") { rest ->
            VIDEO.matchEntire(rest)?.let { "https://v.redd.it/${it.groupValues[1]}/${it.groupValues[2]}" }
        }
    )

    /**
     * Maps a link from a Redlib page back to Reddit: media to Reddit's CDN, and
     * Reddit pages (`/r/…`, `/user/…`) to their path. Links elsewhere are kept.
     */
    fun toReddit(link: String, instance: HttpUrl): String {
        if (link.isBlank()) return link
        val resolved = instance.resolve(link) ?: return link
        if (resolved.host != instance.host) return resolved.toString()

        val path = resolved.encodedPath
        val pathAndQuery = path + (resolved.encodedQuery?.let { "?$it" } ?: "")
        for (rule in RULES) {
            if (path.startsWith(rule.prefix)) {
                return rule.toReddit(pathAndQuery.removePrefix(rule.prefix)) ?: pathAndQuery
            }
        }
        // A Reddit page on the instance: keep the path, as Reddit's own JSON does.
        return pathAndQuery
    }

    /** Like [toReddit], for an absolute media URL; null if there is none. */
    fun mediaToReddit(link: String?, instance: HttpUrl): String? =
        link?.takeIf { it.isNotBlank() }?.let { toReddit(it, instance) }
}
