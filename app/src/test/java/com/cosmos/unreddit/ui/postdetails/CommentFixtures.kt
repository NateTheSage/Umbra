package com.cosmos.unreddit.ui.postdetails

import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.Block
import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.Comment.MoreEntity
import com.cosmos.unreddit.data.model.HtmlBlock
import com.cosmos.unreddit.data.model.PosterType
import com.cosmos.unreddit.data.model.RedditText

/** Builds comments for tests; [replies] become the comment's reply tree. */
internal fun comment(
    id: String,
    depth: Int = 0,
    replies: List<Comment> = emptyList(),
    text: String = "Comment $id",
    author: String = "user_$id",
    isSubmitter: Boolean = false
) = CommentEntity(
    totalAwards = 0,
    linkId = "t3_post",
    replies = replies.toMutableList(),
    author = author,
    score = "12",
    bodyHtml = "",
    body = RedditText().apply { addBlock(Block.TextBlock(text), HtmlBlock.BlockType.TEXT) },
    edited = -1,
    isSubmitter = isSubmitter,
    stickied = false,
    scoreHidden = false,
    permalink = "/c/$id",
    id = id,
    created = 0L,
    controversiality = 0,
    posterType = PosterType.REGULAR,
    linkTitle = null,
    linkPermalink = null,
    linkAuthor = null,
    subreddit = "test",
    commentIndicator = if (depth > 0) R.color.comment_indicator_1 else null,
    name = "t1_$id",
    depth = depth
)

internal fun more(id: String, depth: Int, parent: String, children: List<String>) = MoreEntity(
    count = children.size,
    more = children.toMutableList(),
    id = id,
    parent = parent,
    name = "t1_$id",
    depth = depth
)

internal fun samplePost(title: String = "A post about Compose") = com.cosmos.unreddit.data.model.db.PostEntity(
    id = "post", subreddit = "android", title = title, ratio = 90, totalAwards = 0,
    isOC = false, score = "10", type = com.cosmos.unreddit.data.model.PostType.TEXT,
    domain = "self.android", isSelf = true, selfTextHtml = null,
    suggestedSorting = com.cosmos.unreddit.data.model.Sorting(com.cosmos.unreddit.data.model.Sort.BEST),
    isOver18 = false, preview = null, isSpoiler = false, isArchived = false,
    isLocked = false, posterType = PosterType.REGULAR, author = "op",
    commentsNumber = "3", permalink = "/r/android/comments/post", isStickied = false,
    url = "https://www.reddit.com/r/android/comments/post", created = 0L,
    mediaType = com.cosmos.unreddit.data.model.MediaType.NO_MEDIA,
    mediaUrl = "", time = -1, profileId = -1
)
