package com.cosmos.unreddit.ui.common

import android.app.Application
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.viewbinding.ViewBinding
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.MediaType
import com.cosmos.unreddit.data.model.PostType
import com.cosmos.unreddit.data.model.PosterType
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.Sorting
import com.cosmos.unreddit.data.model.db.PostEntity
import com.cosmos.unreddit.databinding.FragmentPostMenuBinding
import com.cosmos.unreddit.databinding.FragmentSortBinding
import com.cosmos.unreddit.databinding.IncludePostFlairsBinding
import com.cosmos.unreddit.databinding.ItemCommentBinding
import com.cosmos.unreddit.ui.postmenu.PostMenuFragment
import com.cosmos.unreddit.ui.sort.SortFragment.SortType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Checks the layouts that used to rely on data binding: they all inflate, and the
 * functions in ViewBinders.kt reproduce what the old XML expressions did.
 */
@RunWith(RobolectricTestRunner::class)
// The real Application starts Hilt, which unit tests don't need.
@Config(application = Application::class, sdk = [34])
class ViewBindersTest {

    private val context: Context = ContextThemeWrapper(
        ApplicationProvider.getApplicationContext<Application>(),
        R.style.AppTheme
    )
    private val inflater = LayoutInflater.from(context)

    @Test
    fun `every converted layout inflates`() {
        val converted = listOf(
            "FragmentCommentMenu", "FragmentLinkMenu", "FragmentPostMenu",
            "FragmentPrivacyEnhancerService", "FragmentProfile", "FragmentSort",
            "FragmentSubreddit", "FragmentUser", "IncludePostFlairs", "IncludePostInfo",
            "IncludePostMetrics", "IncludePostTitle", "ItemBackupType", "ItemComment",
            "ItemContributor", "ItemCredit", "ItemMore", "ItemProfile", "ItemProfileHome",
            "ItemSearchSubreddit", "ItemSearchUser", "ItemSubscription", "ItemUserComment",
            "LayoutSubredditAbout", "LayoutSubredditContent"
        )
        converted.forEach { name ->
            val cls = Class.forName("com.cosmos.unreddit.databinding.${name}Binding")
            val inflate = cls.getMethod("inflate", LayoutInflater::class.java)
            val binding = inflate.invoke(null, inflater) as ViewBinding
            assertNotNull(name, binding.root)
        }
    }

    @Test
    fun `sort chips follow the sort type`() {
        val binding = FragmentSortBinding.inflate(inflater)

        binding.bindType(SortType.POST)
        assertVisible(true, binding.chipBest, binding.chipOld, binding.chipQa, binding.chipControversial)
        assertVisible(false, binding.chipHot, binding.chipRising, binding.chipRelevance, binding.chipComments)

        binding.bindType(SortType.SEARCH)
        assertVisible(true, binding.chipRelevance, binding.chipComments, binding.chipHot)
        assertVisible(false, binding.chipBest, binding.chipRising, binding.chipControversial)

        binding.bindType(SortType.GENERAL)
        assertVisible(true, binding.chipHot, binding.chipRising, binding.chipControversial)
        assertVisible(false, binding.chipBest, binding.chipRelevance, binding.chipComments)
    }

    @Test
    fun `post menu hides the button for the current page`() {
        val binding = FragmentPostMenuBinding.inflate(inflater)

        binding.bindType(PostMenuFragment.MenuType.USER)
        assertVisible(false, binding.buttonUser)
        assertVisible(true, binding.buttonSubreddit)

        binding.bindType(PostMenuFragment.MenuType.SUBREDDIT)
        assertVisible(true, binding.buttonUser)
        assertVisible(false, binding.buttonSubreddit)

        binding.bindPost(post())
        assertEquals("A title", binding.textTitle.text.toString())
        assertEquals("u/someone", binding.buttonUser.text.toString())
        assertEquals("android", binding.buttonSubreddit.text.toString())
    }

    @Test
    fun `post flairs show only the flags that are set`() {
        val binding = IncludePostFlairsBinding.inflate(inflater)

        binding.bindPost(post(isOver18 = true, isSelf = false))

        assertVisible(true, binding.nsfwFlair, binding.textDomain)
        assertVisible(false, binding.spoilerFlair, binding.ocFlair, binding.pinnedIcon)
        assertEquals("example.com", binding.textDomain.text.toString())
    }

    @Test
    fun `comment item shows author, score and pinned state`() {
        val binding = ItemCommentBinding.inflate(inflater)

        binding.bindComment(comment(stickied = true, controversiality = 0))

        assertEquals("someone", binding.commentAuthor.text.toString())
        assertEquals("42 pts", binding.commentScore.text.toString())
        assertVisible(true, binding.commentPinnedIcon)
        assertVisible(false, binding.commentControversialityIndicator)
    }

    private fun assertVisible(visible: Boolean, vararg views: View) {
        views.forEach {
            val name = context.resources.getResourceEntryName(it.id)
            assertEquals(name, if (visible) View.VISIBLE else View.GONE, it.visibility)
        }
    }

    private fun post(isOver18: Boolean = false, isSelf: Boolean = true) = PostEntity(
        id = "p1", subreddit = "android", title = "A title", ratio = 90, totalAwards = 0,
        isOC = false, score = "10", type = PostType.LINK, domain = "example.com",
        isSelf = isSelf, selfTextHtml = null, suggestedSorting = Sorting(Sort.BEST),
        isOver18 = isOver18, preview = null, isSpoiler = false, isArchived = false,
        isLocked = false, posterType = PosterType.REGULAR, author = "someone",
        commentsNumber = "3", permalink = "/r/android/comments/p1", isStickied = false,
        url = "https://example.com", created = 0L, mediaType = MediaType.NO_MEDIA,
        mediaUrl = "", time = -1, profileId = -1
    )

    private fun comment(stickied: Boolean, controversiality: Int) = CommentEntity(
        totalAwards = 0, linkId = "t3_p1", author = "someone", score = "42",
        bodyHtml = "", edited = -1, isSubmitter = false, stickied = stickied,
        scoreHidden = false, permalink = "/c1", id = "c1", created = 0L,
        controversiality = controversiality, posterType = PosterType.REGULAR,
        linkTitle = null, linkPermalink = null, linkAuthor = null, subreddit = "android",
        name = "t1_c1", time = -1, profileId = -1
    )
}
