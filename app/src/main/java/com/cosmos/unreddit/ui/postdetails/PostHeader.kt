package com.cosmos.unreddit.ui.postdetails

import android.view.View
import androidx.core.view.isVisible
import coil3.request.ImageRequest
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.MediaType
import com.cosmos.unreddit.data.model.PostType
import com.cosmos.unreddit.data.model.PosterType
import com.cosmos.unreddit.data.model.db.PostEntity
import com.cosmos.unreddit.data.model.preferences.ContentPreferences
import com.cosmos.unreddit.databinding.ItemPostHeaderBinding
import com.cosmos.unreddit.ui.common.widget.RedditView
import com.cosmos.unreddit.ui.postlist.PostListAdapter
import com.cosmos.unreddit.util.extension.load
import com.cosmos.unreddit.util.extension.setRatio
import com.cosmos.unreddit.ui.common.bindPost
import coil3.request.error
import coil3.request.fallback

/**
 * The post at the top of the post details screen (item_post_header.xml).
 *
 * Was the single-item RecyclerView adapter in front of the comments; now a plain binder
 * that the Compose comment list hosts.
 */
class PostHeader(
    val binding: ItemPostHeaderBinding,
    private val contentPreferences: ContentPreferences,
    private val postClickListener: PostListAdapter.PostClickListener,
    private val onLinkClickListener: RedditView.OnLinkClickListener? = null
) {

    private var post: PostEntity? = null
    private var preview: String? = null

    /**
     * Shows [post]. The first call binds everything, with [preview] as the image (the
     * caller keeps the first preview it saw, often the feed's cached one, so the image
     * doesn't reload when the full post arrives); later calls only refresh what can
     * change: score, comments, saved state, text, awards and flairs.
     */
    fun show(post: PostEntity, preview: String?) {
        val previous = this.post
        this.post = post
        if (previous == null) {
            this.preview = preview
            bind(post)
        } else {
            // The same instance can come back after an in-place change (saved, votes), so refresh.
            update(post)
        }
    }

    private fun bind(post: PostEntity) {
        binding.includePostMetrics.bindPost(post)
        binding.includePostFlairs.bindPost(post)

        binding.includePostInfo.run {
            bindPost(post)
            textPostAuthor.text = post.author
            textSubreddit.text = post.subreddit
        }

        binding.textPostTitle.text = post.title

        binding.includePostMetrics.setRatio(post.ratio)

        binding.includePostInfo.groupCrosspost.isVisible = false
        binding.includePostInfo.textPostAuthor.apply {
            setTextColor(PosterType.authorColor(context, post.posterType))
        }

        bindText(post)

        bindAwards(post)

        bindFlairs(post)

        when (post.type) {
            PostType.IMAGE -> {
                bindImage(post) {
                    error(R.drawable.preview_image_fallback)
                    fallback(R.drawable.preview_image_fallback)
                }
                binding.imagePost.setOnClickListener { postClickListener.onImageClick(post) }
            }
            PostType.LINK -> {
                bindImage(post) {
                    error(R.drawable.preview_link_fallback)
                    fallback(R.drawable.preview_link_fallback)
                }
                binding.imagePost.setOnClickListener { postClickListener.onLinkClick(post) }
            }
            PostType.VIDEO -> {
                bindImage(post) {
                    error(R.drawable.preview_video_fallback)
                    fallback(R.drawable.preview_video_fallback)
                }
                binding.imagePost.setOnClickListener { postClickListener.onVideoClick(post) }
            }
            else -> {
                // Ignore
            }
        }

        binding.buttonTypeIndicator.apply {
            when {
                post.mediaType == MediaType.REDDIT_GALLERY ||
                        post.mediaType == MediaType.IMGUR_ALBUM ||
                        post.mediaType == MediaType.IMGUR_GALLERY -> {
                    visibility = View.VISIBLE
                    setIcon(R.drawable.ic_gallery)
                }
                post.type == PostType.VIDEO -> {
                    visibility = View.VISIBLE
                    setIcon(R.drawable.ic_play)
                }
                post.type == PostType.LINK -> {
                    isVisible = true
                    setIcon(R.drawable.ic_link)
                }
                else -> {
                    visibility = View.GONE
                }
            }
        }

        binding.includePostMetrics.buttonMore.setOnClickListener {
            postClickListener.onMenuClick(post)
        }

        binding.includePostMetrics.buttonSave.setOnClickListener {
            postClickListener.onSaveClick(post)
        }

        when {
            post.crosspost != null -> {
                binding.includeCrosspost.run {
                    root.isVisible = true
                    root.setOnClickListener { postClickListener.onClick(post.crosspost) }
                    title.text = post.crosspost.title
                    includePostInfo.bindPost(post.crosspost)
                    includePostInfo.textPostAuthor.text = post.crosspost.author
                    includePostInfo.textSubreddit.text = post.crosspost.subreddit
                    includePostInfo.groupCrosspost.isVisible = false
                }
            }

            post.crosspostScrap != null -> {
                binding.includeCrosspost.run {
                    root.isVisible = true
                    title.text = post.crosspostScrap?.title
                    includePostInfo.textPostAuthor.text = post.crosspostScrap?.author
                    includePostInfo.textSubreddit.text = post.crosspostScrap?.subreddit
                    includePostInfo.textPostDate.isVisible = false
                    includePostInfo.groupCrosspost.isVisible = false
                }
            }

            else -> binding.includeCrosspost.root.isVisible = false
        }

        binding.includePostMetrics.buttonSave.isChecked = post.saved
    }

    private fun update(post: PostEntity) {
        binding.includePostMetrics.bindPost(post)
        binding.includePostFlairs.bindPost(post)

        binding.includePostMetrics.buttonSave.isChecked = post.saved

        bindText(post)

        bindAwards(post)

        bindFlairs(post)
    }

    private fun bindText(post: PostEntity) {
        binding.textPost.apply {
            if (post.selfRedditText.isNotEmpty()) {
                visibility = View.VISIBLE
                setText(post.selfRedditText)
                setOnLinkClickListener(onLinkClickListener)
            } else {
                visibility = View.GONE
            }
        }
    }

    private fun bindFlairs(post: PostEntity) {
        when {
            post.hasFlairs -> {
                binding.includePostFlairs.root.visibility = View.VISIBLE
                binding.includePostFlairs.postFlair.apply {
                    if (!post.flair.isEmpty()) {
                        visibility = View.VISIBLE

                        setFlair(post.flair)
                    } else {
                        visibility = View.GONE
                    }
                }
            }
            post.isSelf -> {
                binding.includePostFlairs.root.visibility = View.GONE
            }
            else -> {
                binding.includePostFlairs.postFlair.visibility = View.GONE
            }
        }
        binding.includePostInfo.postFlair.apply {
            if (!post.authorFlair.isEmpty()) {
                visibility = View.VISIBLE

                setFlair(post.authorFlair)
            } else {
                visibility = View.GONE
            }
        }
    }

    private fun bindAwards(post: PostEntity) {
        binding.awards.apply {
            if (post.totalAwards > 0) {
                visibility = View.VISIBLE
                setAwards(post.awards)
            } else {
                visibility = View.GONE
            }
        }
    }

    private fun bindImage(
        post: PostEntity,
        requestBuilder: ImageRequest.Builder.() -> Unit = {}
    ) {
        binding.imagePost.apply {
            visibility = View.VISIBLE
            load(preview, !post.shouldShowPreview(contentPreferences), builder = requestBuilder)
        }
    }
}
