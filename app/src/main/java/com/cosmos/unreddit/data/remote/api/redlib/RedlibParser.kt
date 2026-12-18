package com.cosmos.unreddit.data.remote.api.redlib

import com.cosmos.unreddit.data.remote.api.reddit.model.AboutChild
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutData
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutUserChild
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutUserData
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.CommentChild
import com.cosmos.unreddit.data.remote.api.reddit.model.CommentData
import com.cosmos.unreddit.data.remote.api.reddit.model.Data
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryData
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryDataItem
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryImage
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryItem
import com.cosmos.unreddit.data.remote.api.reddit.model.Image
import com.cosmos.unreddit.data.remote.api.reddit.model.ImageSource
import com.cosmos.unreddit.data.remote.api.reddit.model.JsonMore
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.ListingData
import com.cosmos.unreddit.data.remote.api.reddit.model.Media
import com.cosmos.unreddit.data.remote.api.reddit.model.MediaMetadata
import com.cosmos.unreddit.data.remote.api.reddit.model.MediaPreview
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChild
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreData
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostData
import com.cosmos.unreddit.data.remote.api.reddit.model.RedditVideoPreview
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.nodes.Comment
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * The page didn't come from a working Redlib instance (bot wall, decoy page, instance or
 * upstream trouble). Another instance may do better.
 */
class RedlibInstanceException(message: String) : IOException(message)

/**
 * Turns Redlib's HTML into the Reddit models the rest of the app uses. Element names
 * follow Redlib's templates (the `templates` folder of redlib-org/redlib).
 *
 * Every page is checked first: a page that isn't Redlib's (a bot wall, or a decoy page
 * full of generated text) must never be shown as content.
 */
class RedlibParser(private val instance: HttpUrl) {

    //region Page checks

    /** Throws unless [document] is a Redlib page with content; maps Redlib's error page. */
    fun check(document: Document) {
        if (document.selectFirst("a#redlib") == null) {
            throw RedlibInstanceException("Not a Redlib page (bot protection or decoy?)")
        }
        val message = document.selectFirst("#error h1")?.text()?.trim() ?: return
        throw errorFor(message)
    }

    private fun errorFor(message: String): Exception {
        val lower = message.lowercase(Locale.ROOT)
        return when {
            "private community" in lower -> contentError(403, "private")
            "banned from reddit" in lower -> contentError(403, "banned")
            "quarantine" in lower -> contentError(403, "quarantined")
            "gated" in lower -> contentError(403, "gated")
            NOT_FOUND.containsMatchIn(lower) -> contentError(404, null)
            // Rate limits, Reddit outages, parse failures, unknown errors: maybe the instance.
            else -> RedlibInstanceException("Redlib error: $message")
        }
    }

    /** Same shape as Reddit's error replies, so the source router treats them alike. */
    private fun contentError(code: Int, reason: String?): HttpException {
        val body = (reason?.let { """{"reason": "$it", "error": $code}""" } ?: """{"error": $code}""")
            .toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(code, body))
    }

    //endregion

    //region Listings

    /** Posts (and, on user and search pages, comments) of a listing page. */
    fun listing(document: Document): Listing {
        check(document)
        // Posts and comments in page order, wherever forks wrap them; nested replies
        // (only on post pages, which aren't listings) are left out.
        val main = document.selectFirst("#column_one") ?: document.body()
        val items = main.select("div.post, div.comment")
            .filter { it.parents().none { parent -> parent.hasClass("comment") || parent.hasClass("post") } }
            .filterNot { it.hasClass("highlighted") }
        val children = items.mapNotNull { element ->
            when {
                element.hasClass("post") -> PostChild(post(element, fullPage = false))
                element.hasClass("comment") -> CommentChild(userComment(element))
                else -> null
            }
        }
        return listingOf(children, nextPage(document))
    }

    /** Subreddits found by a search (`type=sr_user`), as Reddit's t5 children. */
    fun subredditResults(document: Document): Listing {
        check(document)
        val children = document.select("#search_subreddits a.search_subreddit")
            .filterNot { it.id() == "more_subreddits" }
            .map { result ->
                val name = result.selectFirst(".search_subreddit_name")?.text()
                    ?.removePrefix("r/").orEmpty()
                val members = result.selectFirst(".search_subreddit_members")?.attr("title")
                    ?.let { NUMBER.find(it)?.value?.toIntOrNull() }
                val icon = result.selectFirst(".search_subreddit_left img")?.attr("src")
                    ?.let(::media)
                val description = result.selectFirst(".search_subreddit_description")?.text()
                AboutChild(aboutData(name, name, icon, members, null, description, null, false))
            }
        return listingOf(children, null)
    }

    private fun listingOf(children: List<Child>, after: String?) =
        Listing(LISTING, ListingData(null, children.size, children, after, null))

    private fun nextPage(document: Document): String? {
        val href = document.selectFirst("a[accesskey=N]")?.attr("href") ?: return null
        return AFTER.find(href.replace(WHITESPACE, ""))?.groupValues?.get(1)
    }

    //endregion

    //region Posts

    private fun post(element: Element, fullPage: Boolean, document: Document? = null): PostData {
        val header = element.selectFirst("p.post_header")
        val community = header?.selectFirst("a.post_subreddit")?.text().orEmpty()
        val subreddit = community.removePrefix("r/").let {
            if (community.startsWith("u/")) "u_" + community.removePrefix("u/") else it
        }
        val authorLink = header?.selectFirst("a.post_author")
        val author = authorLink?.text()?.removePrefix("u/") ?: DELETED

        val titleElement = element.selectFirst(if (fullPage) "h1.post_title" else "h2.post_title")
        val permalink = if (fullPage) {
            element.selectFirst("#post_links a")?.attr("href")
                ?: document?.selectFirst("meta[property=og:url]")?.attr("content")
        } else {
            titleElement?.select("a")?.lastOrNull { !it.hasClass("post_flair") }?.attr("href")
        }.orEmpty().let(::pathOnly)
        val id = element.id().ifEmpty { POST_ID.find(permalink)?.groupValues?.get(1).orEmpty() }

        val title = titleElement?.clone()?.apply {
            select(".post_flair, small").remove()
        }?.text().orEmpty()
        val flair = titleElement?.selectFirst("a.post_flair")?.text()?.takeIf { it.isNotBlank() }

        val created = header?.selectFirst("span.created")?.attr("title")?.let(::parseTimestamp) ?: 0L
        val score = element.selectFirst("div.post_score")?.attr("title")?.toIntOrNull() ?: 0
        val comments = if (fullPage) {
            document?.selectFirst("#comment_count")?.text()
        } else {
            element.selectFirst("a.post_comments")?.attr("title")
        }?.let { NUMBER.find(it)?.value?.toIntOrNull() } ?: 0
        val ratio = element.selectFirst(".post_footer > p")?.text()
            ?.let { PERCENT.find(it)?.groupValues?.get(1)?.toDoubleOrNull() }?.div(100)

        val body = element.selectFirst("div.post_body")?.let { bodyHtml(it) }

        val media = postMedia(element, fullPage, document)
        val isSelf = media.kind == PostKind.SELF
        val url = media.url ?: "https://www.reddit.com$permalink"
        val domain = media.domain ?: url.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: "self.$subreddit"

        return PostData(
            subreddit = subreddit,
            linkFlairRichText = emptyList(),
            authorFlairRichText = null,
            title = title,
            prefixedSubreddit = if (subreddit.startsWith("u_")) community else "r/$subreddit",
            name = "t3_$id",
            ratio = ratio,
            totalAwards = 0,
            isOC = false,
            flair = flair,
            authorFlair = header?.selectFirst("small.author_flair")?.text()?.takeIf { it.isNotBlank() },
            galleryData = media.galleryData,
            score = score,
            hint = media.hint,
            isSelf = isSelf,
            crossposts = null,
            domain = if (isSelf) "self.$subreddit" else domain,
            selfTextHtml = body,
            suggestedSort = null,
            isArchived = false,
            isOver18 = titleElement?.selectFirst("small.nsfw") != null,
            mediaPreview = media.preview,
            awardings = emptyList(),
            isSpoiler = titleElement?.selectFirst("small.spoiler") != null,
            isLocked = false,
            distinguished = distinguished(authorLink),
            author = author,
            commentsNumber = comments,
            permalink = permalink,
            isStickied = element.hasClass("stickied"),
            url = url,
            created = created,
            media = media.media,
            mediaMetadata = media.mediaMetadata,
            isRedditGallery = media.kind == PostKind.GALLERY,
            isVideo = media.isRedditVideo
        ).apply {
            thumbnail = media.thumbnail
        }
    }

    private enum class PostKind { SELF, IMAGE, VIDEO, GALLERY, LINK }

    private class PostMedia(
        val kind: PostKind,
        val url: String? = null,
        val domain: String? = null,
        val hint: String? = null,
        val preview: MediaPreview? = null,
        val media: Media? = null,
        val isRedditVideo: Boolean = false,
        val galleryData: GalleryData? = null,
        val mediaMetadata: MediaMetadata? = null,
        val thumbnail: String? = null
    )

    private fun postMedia(element: Element, fullPage: Boolean, document: Document?): PostMedia {
        val thumbnailLink = element.selectFirst("a.post_thumbnail")
        val thumbnail = thumbnailLink?.selectFirst("img")?.attr("src")
            ?.let(::media)
        val declaredType = postTypeComment(element)

        element.selectFirst("div.gallery")?.let { gallery ->
            val urls = gallery.select("figure").mapNotNull { figure ->
                figure.selectFirst("a")?.attr("href")?.let(::media)
            }
            val ids = urls.indices.map { "redlib$it" }
            return PostMedia(
                kind = PostKind.GALLERY,
                galleryData = GalleryData(ids.map { GalleryDataItem(null, it) }),
                mediaMetadata = MediaMetadata(urls.mapIndexed { index, url ->
                    GalleryItem(null, GalleryImage(0, 0, url, null), null, ids[index])
                }),
                thumbnail = thumbnail
            )
        }

        element.selectFirst("video.post_media_video")?.let { video ->
            val mp4 = (video.selectFirst("source[type=video/mp4]")?.attr("src") ?: video.attr("src"))
                .let(::media)
                ?: return PostMedia(kind = PostKind.LINK, thumbnail = thumbnail)
            val poster = video.attr("poster").takeIf { it.isNotBlank() }
                ?.let(::media)
            val width = video.attr("width").toIntOrNull() ?: 0
            val height = video.attr("height").toIntOrNull() ?: 0
            val redditVideo = REDDIT_VIDEO.find(mp4)
            return PostMedia(
                kind = PostKind.VIDEO,
                // Reddit's own JSON gives a v.redd.it video as its base URL.
                url = redditVideo?.let { "https://v.redd.it/${it.groupValues[1]}" } ?: mp4,
                domain = if (redditVideo != null) "v.redd.it" else null,
                media = Media(null, null, RedditVideoPreview(mp4, height, width, 0, declaredType == "gif")),
                isRedditVideo = redditVideo != null,
                preview = poster?.let { imagePreview(it, width, height) },
                thumbnail = poster ?: thumbnail
            )
        }

        element.selectFirst("a.post_media_image")?.let { image ->
            val url = media(image.attr("href"))
                ?: return PostMedia(kind = PostKind.LINK, thumbnail = thumbnail)
            val svg = image.selectFirst("svg")
            val width = svg?.attr("width")?.removeSuffix("px")?.toIntOrNull() ?: 0
            val height = svg?.attr("height")?.removeSuffix("px")?.toIntOrNull() ?: 0
            return PostMedia(
                kind = PostKind.IMAGE,
                url = url,
                hint = "image",
                preview = imagePreview(url, width, height),
                thumbnail = url
            )
        }

        val outbound = if (fullPage) element.selectFirst("a#post_url")?.attr("href") else null
        val thumbnailType = thumbnailLink?.selectFirst("span")?.text()?.trim()
        return when {
            declaredType == "gallery" || thumbnailType == "gallery" -> PostMedia(
                kind = PostKind.GALLERY,
                preview = thumbnail?.let { imagePreview(it, 0, 0) },
                thumbnail = thumbnail
            )
            outbound != null -> PostMedia(
                kind = PostKind.LINK,
                url = RedlibUrls.toReddit(outbound, instance),
                thumbnail = thumbnail
            )
            thumbnailLink != null -> {
                val href = RedlibUrls.toReddit(thumbnailLink.attr("href"), instance)
                val external = href.startsWith("http")
                PostMedia(
                    kind = PostKind.LINK,
                    url = if (external) href else null,
                    domain = thumbnailType?.takeIf { external && '.' in it },
                    thumbnail = thumbnail
                )
            }
            else -> PostMedia(kind = PostKind.SELF)
        }
    }

    /** The full post page says its type in a comment: `<!-- post_type: gallery -->`. */
    private fun postTypeComment(element: Element): String? {
        fun find(node: Node): String? {
            if (node is Comment) {
                POST_TYPE.find(node.data)?.let { return it.groupValues[1] }
            }
            return node.childNodes().firstNotNullOfOrNull(::find)
        }
        return find(element)
    }

    private fun imagePreview(url: String, width: Int, height: Int) =
        MediaPreview(listOf(Image(ImageSource(url, width, height), emptyList(), null)), null)

    //endregion

    //region Post page and comments

    /** A post page as Reddit returns it: the post listing, then the comment listing. */
    fun postPage(document: Document): List<Listing> {
        check(document)
        val postElement = document.selectFirst("div.post.highlighted")
            ?: throw RedlibInstanceException("Post page without a post")
        val post = post(postElement, fullPage = true, document = document)

        val context = CommentContext(post)
        val comments = document.select("div.thread > div.comment").map { comment(it, 0, context) }

        return listOf(listingOf(listOf(PostChild(post)), null), listingOf(comments, null))
    }

    /**
     * The replies under [parentId] from a "More replies" page, flattened in display order
     * with depths starting at [depth], as Reddit's morechildren endpoint returns them.
     */
    fun moreReplies(document: Document, parentId: String, depth: Int): MoreChildren {
        check(document)
        val postElement = document.selectFirst("div.post.highlighted")
        val context = CommentContext(postElement?.let { post(it, fullPage = true, document = document) })
        val parent = document.getElementById(parentId)
            ?: throw RedlibInstanceException("Comment $parentId missing from its thread page")

        val things = mutableListOf<Child>()
        fun flatten(children: List<Child>) {
            for (child in children) {
                when (child) {
                    is CommentChild -> {
                        things += CommentChild(child.data.withoutReplies())
                        flatten(child.data.replies?.data?.children.orEmpty())
                    }
                    else -> things += child
                }
            }
        }
        flatten(replies(parent, depth, context))
        return MoreChildren(JsonMore(Data(things)))
    }

    private class CommentContext(val post: PostData?) {
        val linkId get() = post?.name.orEmpty()
    }

    private fun comment(element: Element, depth: Int, context: CommentContext): CommentChild {
        val id = element.id()
        val summary = element.selectFirst("> details.comment_right > summary.comment_data")
        val authorElement = summary?.selectFirst(".comment_author")
        val author = authorElement?.text()?.removePrefix("u/") ?: DELETED
        val scoreElement = element.selectFirst("> div.comment_left > p.comment_score")
        val createdLink = summary?.selectFirst("a.created")
        val body = element.selectFirst("> details.comment_right > div.comment_body")

        val data = CommentData(
            totalAwards = 0,
            authorFlairRichText = null,
            linkId = context.linkId,
            replies = listingOf(replies(element, depth + 1, context), null),
            author = author,
            score = scoreElement?.attr("title")?.toIntOrNull() ?: 0,
            awardings = emptyList(),
            bodyHtml = body?.let { bodyHtml(it) }.orEmpty(),
            edited = summary?.selectFirst("span.edited")?.attr("title")?.let(::parseTimestamp) ?: -1L,
            isSubmitter = authorElement?.hasClass("op") == true,
            stickied = false,
            scoreHidden = scoreElement?.text()?.trim() == "•",
            permalink = pathOnly(createdLink?.attr("href").orEmpty()),
            id = id,
            name = "t1_$id",
            created = createdLink?.attr("title")?.let(::parseTimestamp) ?: 0L,
            controversiality = 0,
            flair = summary?.selectFirst("small.author_flair")?.text()?.takeIf { it.isNotBlank() },
            depth = depth,
            distinguished = distinguished(authorElement),
            subreddit = context.post?.prefixedSubreddit.orEmpty(),
            linkTitle = context.post?.title,
            linkPermalink = context.post?.permalink,
            linkAuthor = context.post?.author
        )
        return CommentChild(data)
    }

    /** Direct replies of a comment element: comments, and Redlib's "More replies" link. */
    private fun replies(element: Element, depth: Int, context: CommentContext): List<Child> {
        val container = element.selectFirst("> details.comment_right > blockquote.replies")
            ?: return emptyList()
        return container.children().mapNotNull { child ->
            when {
                child.hasClass("comment") -> comment(child, depth, context)
                child.hasClass("deeper_replies") -> {
                    val parentId = element.id()
                    val count = NUMBER.find(child.text())?.value?.toIntOrNull() ?: 0
                    MoreChild(
                        MoreData(
                            count,
                            "t1_more_$parentId",
                            "more_$parentId",
                            depth,
                            "t1_$parentId",
                            mutableListOf(moreToken(parentId, depth))
                        )
                    )
                }
                else -> null
            }
        }
    }

    /** A comment on a user page, which links to its post instead of nesting under it. */
    private fun userComment(element: Element): CommentData {
        val link = element.selectFirst("a.comment_link")
        val permalink = pathOnly(link?.attr("href").orEmpty())
        val id = COMMENT_ID.find(permalink)?.groupValues?.get(2).orEmpty()
        val postId = COMMENT_ID.find(permalink)?.groupValues?.get(1).orEmpty()
        val subreddit = element.selectFirst("a.comment_subreddit")?.text()
            ?: SUBREDDIT.find(permalink)?.value?.removePrefix("/").orEmpty()
        val scoreElement = element.selectFirst("p.comment_score")

        return CommentData(
            totalAwards = 0,
            authorFlairRichText = null,
            linkId = "t3_$postId",
            replies = null,
            author = USER_PAGE_AUTHOR,
            score = scoreElement?.attr("title")?.toIntOrNull() ?: 0,
            awardings = emptyList(),
            bodyHtml = element.selectFirst(".comment_body")?.let { bodyHtml(misnestedBody(it)) }.orEmpty(),
            edited = -1L,
            isSubmitter = false,
            stickied = false,
            scoreHidden = scoreElement?.text()?.trim() == "•",
            permalink = permalink,
            id = id,
            name = "t1_$id",
            created = element.selectFirst("span.created")?.attr("title")?.let(::parseTimestamp) ?: 0L,
            controversiality = 0,
            flair = null,
            depth = 0,
            distinguished = null,
            subreddit = subreddit,
            linkTitle = link?.attr("title")?.ifBlank { null } ?: link?.text(),
            linkPermalink = permalink.substringBeforeLast("/$id").plus("/"),
            linkAuthor = null
        )
    }

    private fun CommentData.withoutReplies() = CommentData(
        totalAwards, authorFlairRichText, linkId, null, author, score, awardings, bodyHtml,
        edited, isSubmitter, stickied, scoreHidden, permalink, id, name, created,
        controversiality, flair, depth, distinguished, subreddit, linkTitle, linkPermalink,
        linkAuthor
    )

    //endregion

    //region Subreddit and user

    /** Subreddit details from the sidebar of a subreddit page. */
    fun subredditAbout(document: Document, requested: String): AboutChild {
        check(document)
        val meta = document.selectFirst("#sub_meta")
            ?: throw RedlibInstanceException("Subreddit page without sidebar")
        val name = meta.selectFirst("#sub_name")?.text()?.removePrefix("r/") ?: requested
        val details = meta.select("#sub_details > div")
        return AboutChild(
            aboutData(
                name = name,
                title = meta.selectFirst("#sub_title")?.text().orEmpty().ifBlank { name },
                icon = meta.selectFirst("#sub_icon")?.attr("src")?.let(::media),
                subscribers = details.getOrNull(0)?.attr("title")?.toIntOrNull(),
                active = details.getOrNull(1)?.attr("title")?.toIntOrNull(),
                publicDescription = meta.selectFirst("#sub_description")?.text(),
                sidebarHtml = document.selectFirst("#sidebar_contents")?.let { bodyHtml(it) },
                wiki = document.selectFirst("#top a[href$=/wiki/index]") != null
            )
        )
    }

    private fun aboutData(
        name: String,
        title: String,
        icon: String?,
        subscribers: Int?,
        active: Int?,
        publicDescription: String?,
        sidebarHtml: String?,
        wiki: Boolean
    ) = AboutData(
        wikiEnabled = wiki,
        displayName = name,
        headerImg = null,
        title = title,
        primaryColor = null,
        activeUserCount = active,
        iconImg = icon,
        subscribers = subscribers,
        quarantine = null,
        publicDescriptionHtml = publicDescription?.let { "<div class=\"md\"><p>${escape(it)}</p></div>" },
        communityIcon = icon.orEmpty(),
        bannerBackgroundImage = "",
        keyColor = null,
        bannerBackgroundColor = null,
        over18 = null,
        descriptionHtml = sidebarHtml,
        url = "/r/$name/",
        created = 0L
    )

    /** User details from the side panel of a user page. */
    fun userAbout(document: Document, requested: String): AboutUserChild {
        check(document)
        val panel = document.selectFirst("#user")
            ?: throw RedlibInstanceException("User page without user panel")
        val details = panel.select("#user_details > div")
        return AboutUserChild(
            AboutUserData(
                isSuspended = false,
                isEmployee = false,
                subreddit = null,
                id = null,
                iconImg = panel.selectFirst("#user_icon")?.attr("src")?.let(::media),
                linkKarma = -1,
                totalKarma = details.getOrNull(0)?.text()?.let(::parseCount) ?: -1,
                name = panel.selectFirst("#user_name")?.text()?.removePrefix("u/") ?: requested,
                created = details.getOrNull(1)?.text()?.let(::parseShortDate) ?: -1,
                snoovatarImg = null,
                commentKarma = -1
            )
        )
    }

    //endregion

    //region Helpers

    /** Inner HTML of a body, with Redlib's media links turned back into Reddit's. */
    private fun bodyHtml(element: Element): String? {
        val copy = element.clone()
        copy.select(".post_poll").remove()
        copy.select("a[href]").forEach { it.attr("href", RedlibUrls.toReddit(it.attr("href"), instance)) }
        copy.select("img[src]").forEach { it.attr("src", RedlibUrls.toReddit(it.attr("src"), instance)) }
        return copy.html().trim().takeIf { it.isNotEmpty() }
    }

    /**
     * Redlib writes user-page comments as `<p class="comment_body"><div class="md">…`.
     * A `<div>` can't sit inside a `<p>`, so HTML parsers close the `<p>` first and the
     * text ends up in the elements right after it. Gather them back.
     */
    private fun misnestedBody(body: Element): Element {
        if (body.childrenSize() > 0 || body.text().isNotBlank()) return body
        return Element("div").also { wrapper ->
            body.nextElementSiblings().forEach { wrapper.appendChild(it.clone()) }
        }
    }

    /**
     * A media URL from the page, as a Reddit CDN URL; null if it points anywhere else. An
     * instance must not be able to make the app load images or video from other servers
     * (tracking pixels, S-10).
     */
    private fun media(link: String?): String? {
        if (link.isNullOrBlank()) return null
        val url = RedlibUrls.toReddit(link, instance).toHttpUrlOrNull() ?: return null
        val host = url.host
        val isRedditMedia = url.isHttps && REDDIT_MEDIA_HOSTS.any { host == it || host.endsWith(".$it") }
        return url.toString().takeIf { isRedditMedia }
    }

    private fun distinguished(author: Element?): String? = when {
        author == null -> null
        author.hasClass("moderator") -> "moderator"
        author.hasClass("admin") -> "admin"
        else -> null
    }

    private fun pathOnly(link: String): String =
        link.substringBefore('#').substringBefore('?').let { RedlibUrls.toReddit(it, instance) }

    private fun escape(text: String) =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    //endregion

    companion object {
        private const val LISTING = "Listing"

        private val REDDIT_MEDIA_HOSTS = listOf("redd.it", "redditmedia.com", "redditstatic.com")
        private const val DELETED = "[deleted]"

        /** User pages don't repeat the author on each comment; it's the page's user. */
        const val USER_PAGE_AUTHOR = ""

        /** Marks a "More replies" stub that only the Redlib source can expand. */
        const val MORE_PREFIX = "redlib:"

        fun moreToken(parentId: String, depth: Int) = "$MORE_PREFIX$parentId:$depth"

        /** Parses a [moreToken]: parent comment ID and depth of its replies. */
        fun parseMoreToken(token: String): Pair<String, Int>? {
            if (!token.startsWith(MORE_PREFIX)) return null
            val parts = token.removePrefix(MORE_PREFIX).split(':')
            if (parts.size != 2 || parts[0].isEmpty()) return null
            return parts[1].toIntOrNull()?.let { parts[0] to it }
        }

        private val NOT_FOUND = Regex("""not found|nothing here|does(n't| not) exist|no posts""")
        private val NUMBER = Regex("""-?\d+""")
        private val PERCENT = Regex("""(\d+(?:\.\d+)?)%""")
        private val AFTER = Regex("""[?&]after=([^&]+)""")
        private val WHITESPACE = Regex("""\s+""")
        private val POST_ID = Regex("""/comments/([A-Za-z0-9]+)""")
        private val COMMENT_ID = Regex("""/comments/([A-Za-z0-9]+)/[^/]*/([A-Za-z0-9]+)""")
        private val SUBREDDIT = Regex("""/r/[^/]+""")
        private val POST_TYPE = Regex("""post_type:\s*(\w+)""")
        private val REDDIT_VIDEO = Regex("""^https://v\.redd\.it/([^/]+)/""")

        /** Redlib's full timestamp, e.g. `Dec 17 2026, 21:03:12 UTC`, to epoch seconds. */
        fun parseTimestamp(text: String): Long? = parseDate(text.trim(), "MMM d yyyy, HH:mm:ss 'UTC'")

        /** Redlib's short date, e.g. `Mar 05 '19`, to epoch seconds. */
        fun parseShortDate(text: String): Long? = parseDate(text.trim(), "MMM d ''yy")

        private fun parseDate(text: String, pattern: String): Long? = try {
            SimpleDateFormat(pattern, Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }
                .parse(text)?.time?.div(1000)
        } catch (e: ParseException) {
            null
        }

        /** `15432`, `12.3k` or `1.2m` to a number (abbreviated ones are approximate). */
        fun parseCount(text: String): Int? {
            val match = Regex("""^(-?\d+(?:\.\d+)?)([km]?)$""").matchEntire(text.trim().lowercase(Locale.ROOT))
                ?: return null
            val value = match.groupValues[1].toDoubleOrNull() ?: return null
            val factor = when (match.groupValues[2]) {
                "k" -> 1_000
                "m" -> 1_000_000
                else -> 1
            }
            return (value * factor).toInt()
        }
    }
}
