package com.cosmos.unreddit.ui.postdetails

import androidx.compose.runtime.Immutable
import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.Comment.MoreEntity

/**
 * One row of the comment list, with the tree's mutable state (expanded, loading...)
 * copied out so Compose sees each change.
 */
@Immutable
data class CommentRow(
    val key: String,
    val comment: Comment,
    val expanded: Boolean = false,
    /** Replies hidden under a collapsed comment, or 0. */
    val hiddenReplies: Int = 0,
    val loading: Boolean = false,
    val error: Boolean = false,
    val saved: Boolean = false
) {
    companion object {
        fun keyOf(comment: Comment): String = when (comment) {
            is CommentEntity -> comment.name
            is MoreEntity -> "more:${comment.id}"
        }

        /**
         * Rows for [comments], with keys made unique. A list key must never repeat (Compose
         * throws), but IDs come from Reddit or a third-party Redlib instance: a page without
         * comment IDs, or a "load more" answer repeating a comment, must not crash the screen.
         */
        fun rowsOf(comments: List<Comment>): List<CommentRow> {
            val seen = HashMap<String, Int>()
            return comments.map { comment ->
                val row = of(comment)
                val count = seen.merge(row.key, 1, Int::plus)!!
                if (count == 1) row else row.copy(key = "${row.key}#$count")
            }
        }

        fun of(comment: Comment): CommentRow = when (comment) {
            is CommentEntity -> CommentRow(
                key = keyOf(comment),
                comment = comment,
                expanded = comment.isExpanded,
                hiddenReplies = if (comment.hasReplies && !comment.isExpanded) comment.visibleReplyCount else 0,
                saved = comment.saved
            )
            is MoreEntity -> CommentRow(
                key = keyOf(comment),
                comment = comment,
                loading = comment.isLoading,
                error = comment.isError
            )
        }
    }
}
