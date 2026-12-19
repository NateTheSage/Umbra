package com.cosmos.unreddit.ui.postdetails

import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.Comment.MoreEntity
import com.cosmos.unreddit.data.model.db.PostEntity

/**
 * The visible comment list of a post: a flat list in display order, where a comment's
 * replies follow it while it is expanded. Comments keep their whole reply tree in
 * [CommentEntity.replies], so collapsing and expanding again restores the same view.
 *
 * Moved out of the old RecyclerView adapter unchanged in behavior, so it can be tested
 * and kept by the ViewModel across configuration changes.
 */
object CommentTree {

    const val LOAD_MORE_LIMIT = 100
    const val DEPTH_LIMIT = 10

    /**
     * Expands or collapses the comment at [index] in [list], in place. Returns false
     * (and changes nothing) for a comment without replies.
     */
    fun toggle(list: MutableList<Comment>, index: Int): Boolean {
        val comment = list.getOrNull(index) as? CommentEntity ?: return false
        if (!comment.hasReplies) return false

        val start = index + 1
        if (!comment.isExpanded) {
            comment.isExpanded = true
            list.addAll(start, expandedReplies(comment.replies))
        } else {
            comment.isExpanded = false
            val count = replyCount(list, start, comment.depth)
            comment.visibleReplyCount = count
            list.subList(start, start + count).clear()
        }
        return true
    }

    /** [comments] and, under each expanded one, its own expanded replies. */
    fun expandedReplies(comments: List<Comment>): List<Comment> = buildList {
        for (comment in comments) {
            add(comment)
            if (comment is CommentEntity && comment.isExpanded) {
                addAll(expandedReplies(comment.replies))
            }
        }
    }

    /** How many rows from [start] on are replies deeper than [depth]. */
    fun replyCount(list: List<Comment>, start: Int, depth: Int): Int {
        var count = 0
        for (i in start until list.size) {
            if (list[i].depth > depth) count++ else break
        }
        return count
    }

    /**
     * Rebuilds the reply tree of a flat, depth-ordered list (as "load more" returns it),
     * keeping the comments at [depth] and nesting deeper ones under them.
     */
    fun restoreHierarchy(comments: List<Comment>, depth: Int): List<Comment> {
        val restored = mutableListOf<Comment>()
        for (i in comments.indices) {
            val comment = comments[i]
            if (comment.depth > depth) continue
            if (comment.depth < depth) break

            val next = comments.getOrNull(i + 1)
            if (comment is CommentEntity && next != null && next.depth > depth) {
                // The old adapter passed lastIndex here, which skipped the last reply of
                // a loaded batch; use the whole rest of the list.
                comment.replies.addAll(restoreHierarchy(comments.subList(i + 1, comments.size), depth + 1))
                comment.visibleReplyCount = comment.replies.size
            }
            restored.add(comment)
        }
        return restored
    }

    /**
     * The "load more" row's next batch: up to [LOAD_MORE_LIMIT] child IDs, taken off
     * [more] so the row keeps the rest. Returns the IDs and whether any are left.
     */
    fun takeBatch(more: MoreEntity): Pair<List<String>, Boolean> {
        val batch = more.more.take(LOAD_MORE_LIMIT)
        val hasRest = more.more.size > LOAD_MORE_LIMIT
        if (hasRest) {
            more.more.subList(0, LOAD_MORE_LIMIT).clear()
            more.count = if (more.count > LOAD_MORE_LIMIT) more.count - LOAD_MORE_LIMIT else 0
        }
        return batch to hasRest
    }

    /**
     * Puts the loaded [fetched] comments where the [more] row at [index] was, keeping the
     * row after them if it still has comments to load. Returns false if the row's parent
     * was collapsed meanwhile, in which case the list is left as it is.
     */
    fun insertLoaded(
        list: MutableList<Comment>,
        index: Int,
        more: MoreEntity,
        fetched: List<Comment>,
        hasRest: Boolean,
        post: PostEntity,
        savedIds: Collection<String>
    ): Boolean {
        val comments = restoreHierarchy(fetched.filter { it.depth < DEPTH_LIMIT }, more.depth)
        comments.forEach { comment ->
            (comment as? CommentEntity)?.run {
                linkTitle = linkTitle ?: post.title
                linkPermalink = linkPermalink ?: post.permalink
                linkAuthor = linkAuthor ?: post.author
                saved = name in savedIds
            }
        }

        if (more.depth > 0) {
            val parent = list.find { it.name == more.parent } as? CommentEntity
            if (parent == null || !parent.isExpanded) return false
            parent.replies.removeLastOrNull()
            parent.replies.addAll(comments)
            if (hasRest) parent.replies.add(more)
        }

        list.removeAt(index)
        list.addAll(index, comments)
        if (hasRest) list.add(index + comments.size, more)
        return true
    }
}
