package com.cosmos.unreddit.ui.postdetails

import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
class CommentTreeTest {

    private fun ids(list: List<Comment>) = list.map { (it as? CommentEntity)?.id ?: it.name }

    /** a ─ a1 ─ a1x, a ─ a2; b */
    private fun sample(): MutableList<Comment> {
        val a1x = comment("a1x", depth = 2)
        val a1 = comment("a1", depth = 1, replies = listOf(a1x)).apply { isExpanded = true }
        val a2 = comment("a2", depth = 1)
        val a = comment("a", replies = listOf(a1, a2)).apply { isExpanded = true }
        val b = comment("b")
        return mutableListOf(a, a1, a1x, a2, b)
    }

    @Test
    fun collapseHidesAllRepliesAndExpandRestoresThem() {
        val list = sample()

        assertTrue(CommentTree.toggle(list, 0))
        assertEquals(listOf("a", "b"), ids(list))
        assertEquals(3, (list[0] as CommentEntity).visibleReplyCount)

        assertTrue(CommentTree.toggle(list, 0))
        assertEquals(listOf("a", "a1", "a1x", "a2", "b"), ids(list))
    }

    @Test
    fun nestedCollapseIsRememberedThroughTheParent() {
        val list = sample()
        CommentTree.toggle(list, 1) // collapse a1
        CommentTree.toggle(list, 0) // collapse a
        CommentTree.toggle(list, 0) // expand a: a1 stays collapsed
        assertEquals(listOf("a", "a1", "a2", "b"), ids(list))
    }

    @Test
    fun commentsWithoutRepliesDoNotToggle() {
        val list = sample()
        assertFalse(CommentTree.toggle(list, 4))
        assertFalse(CommentTree.toggle(list, 99))
        assertEquals(5, list.size)
    }

    @Test
    fun restoreHierarchyKeepsTheLastReplyOfABatch() {
        // As "load more" returns them: flat, in depth order.
        val flat = listOf(comment("x", depth = 1), comment("y", depth = 2), comment("z", depth = 1))
        val restored = CommentTree.restoreHierarchy(flat, depth = 1)
        assertEquals(listOf("x", "z"), ids(restored))
        assertEquals(listOf("y"), ids((restored[0] as CommentEntity).replies))

        // The old adapter lost "y" here: it was the batch's last item.
        val ending = listOf(comment("p", depth = 0), comment("q", depth = 1))
        val tree = CommentTree.restoreHierarchy(ending, depth = 0)
        assertEquals(listOf("q"), ids((tree[0] as CommentEntity).replies))
    }

    @Test
    fun loadMoreTakesBatchesOfAHundredAndKeepsTheRest() {
        val row = more("m", depth = 0, parent = "t3_post", children = (1..150).map { "c$it" })
        val (batch, hasRest) = CommentTree.takeBatch(row)
        assertEquals(100, batch.size)
        assertTrue(hasRest)
        assertEquals(50, row.more.size)
        assertEquals(50, row.count)
    }

    @Test
    fun loadedCommentsReplaceTheMoreRowAtTopLevel() {
        val row = more("m", depth = 0, parent = "t3_post", children = listOf("c", "d"))
        val list = mutableListOf<Comment>(comment("a"), row)
        val post = samplePost()

        val inserted = CommentTree.insertLoaded(
            list, 1, row,
            fetched = listOf(comment("c"), comment("c1", depth = 1), comment("d")),
            hasRest = false, post = post, savedIds = setOf("t1_d")
        )

        assertTrue(inserted)
        assertEquals(listOf("a", "c", "d"), ids(list))
        assertEquals(listOf("c1"), ids((list[1] as CommentEntity).replies))
        assertTrue((list[2] as CommentEntity).saved)
        assertEquals(post.title, (list[1] as CommentEntity).linkTitle)
    }
}
