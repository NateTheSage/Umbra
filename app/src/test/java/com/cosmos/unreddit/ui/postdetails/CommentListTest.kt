package com.cosmos.unreddit.ui.postdetails

import android.app.Application
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.Resource
import com.cosmos.unreddit.ui.compose.theme.StealthTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CommentListTest {

    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val actions = object : CommentListActions {
        override fun onToggle(key: String) { calls += "toggle $key" }
        override fun onLoadMore(key: String) { calls += "more $key" }
        override fun onCommentLongPress(comment: CommentEntity) { calls += "menu ${comment.name}" }
        override fun onRetry() { calls += "retry" }
    }

    private fun show(status: Resource<List<Comment>>, comments: List<Comment>) {
        compose.setContent {
            StealthTheme {
                CommentList(
                    header = { Text("POST HEADER") },
                    status = status,
                    rows = CommentRow.rowsOf(comments),
                    linkListener = null,
                    actions = actions,
                    state = rememberLazyListState()
                )
            }
        }
    }

    @Test
    fun tapsToggleLongPressOpensMenuAndMoreLoads() {
        val reply = comment("r", depth = 1)
        val top = comment("t", replies = listOf(reply), author = "alice", isSubmitter = true)
        val list = listOf(top, more("m", depth = 0, parent = "t3_post", children = listOf("x", "y")))
        show(Resource.Success(list), list)

        compose.onNodeWithText("POST HEADER").assertExists()
        compose.onNodeWithText("alice").performClick()
        compose.onNodeWithText("alice").performTouchInput { longClick() }
        compose.onNodeWithText("More (2)").performClick()

        assertEquals(listOf("toggle t1_t", "menu t1_t", "more more:m"), calls)
    }

    @Test
    fun collapsedCommentShowsHowManyRepliesItHides() {
        val top = comment("t", replies = listOf(comment("r1", 1), comment("r2", 1)), author = "bob")
        show(Resource.Success(listOf(top)), listOf(top))
        // Not expanded: both replies hidden.
        compose.onNodeWithText("2").assertExists()
    }

    @Test
    fun repeatedIdsFromASourceDoNotCrashAndStayDistinct() {
        // A Redlib page without comment ids gives every comment the name "t1_".
        val list = listOf(
            comment("", author = "first"),
            comment("", author = "second"),
            more("", depth = 0, parent = "t3_post", children = listOf("a")),
            more("", depth = 0, parent = "t3_post", children = listOf("b"))
        )
        show(Resource.Success(list), list)

        compose.onNodeWithText("second").performClick()
        assertEquals(listOf("toggle t1_#2"), calls)
        assertEquals(listOf("t1_", "t1_#2", "more:", "more:#2"), CommentRow.rowsOf(list).map { it.key })
    }

    @Test
    fun errorOffersRetry() {
        show(Resource.Error(), emptyList())
        compose.onNodeWithText("RETRY").performClick()
        assertEquals(listOf("retry"), calls)
    }
}
