package com.cosmos.unreddit.ui.postdetails

import android.os.Build
import com.cosmos.unreddit.util.isOnVpn
import com.cosmos.unreddit.util.LoadErrors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.Comment.MoreEntity
import com.cosmos.unreddit.data.model.PosterType
import com.cosmos.unreddit.data.model.Resource
import com.cosmos.unreddit.ui.common.widget.AwardView
import com.cosmos.unreddit.ui.common.widget.CradleView
import com.cosmos.unreddit.ui.common.widget.RedditFlairView
import com.cosmos.unreddit.ui.common.widget.RedditView
import com.cosmos.unreddit.ui.compose.AppInsets
import com.cosmos.unreddit.ui.compose.components.AppPillButton
import com.cosmos.unreddit.ui.compose.theme.StealthColors

/** What the comment list asks its host to do. */
interface CommentListActions {
    fun onToggle(key: String)
    fun onLoadMore(key: String)
    fun onCommentLongPress(comment: CommentEntity)
    fun onRetry()
}

/**
 * The post details list: the post itself ([header]), then the load state while comments
 * load or fail, then the comments.
 */
@Composable
fun CommentList(
    header: @Composable () -> Unit,
    status: Resource<List<Comment>>,
    rows: List<CommentRow>,
    linkListener: RedditView.OnLinkClickListener?,
    actions: CommentListActions,
    state: LazyListState,
    modifier: Modifier = Modifier
) {
    // The old list had no overscroll effect; the screen's drag-to-dismiss takes over-pulls.
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        LazyColumn(
            // Lets the drag-to-dismiss frame around the screen see this list's scrolling.
            modifier = modifier.nestedScroll(rememberNestedScrollInteropConnection()),
            state = state,
            contentPadding = AppInsets.safeBottom.asPaddingValues()
        ) {
            item(key = "header", contentType = "header") { header() }

            val empty = status is Resource.Success && status.data.isEmpty()
            if (status !is Resource.Success || empty) {
                item(key = "status", contentType = "status") {
                    ResourceState(status, onRetry = actions::onRetry)
                }
            }

            items(rows, key = { it.key }, contentType = { it.comment.javaClass.simpleName }) { row ->
                when (val comment = row.comment) {
                    is CommentEntity -> CommentItem(
                        comment = comment,
                        hiddenReplies = row.hiddenReplies,
                        linkListener = linkListener,
                        onClick = { actions.onToggle(row.key) },
                        onLongClick = { actions.onCommentLongPress(comment) }
                    )
                    is MoreEntity -> MoreItem(
                        more = comment,
                        loading = row.loading,
                        error = row.error,
                        onClick = { actions.onLoadMore(row.key) }
                    )
                }
            }
        }
    }
}

private val InfoStyle = TextStyle(fontSize = 14.sp)
private val CommentOffset = 8.dp
private val IndicatorGap = 10.dp

/**
 * Indents a reply by its depth and draws its colored thread line on the left, from the
 * top of the row's content to the bottom.
 */
@Composable
private fun Modifier.thread(comment: Comment): Modifier {
    if (comment.depth == 0) return this
    val color = comment.commentIndicator?.let { colorResource(it) } ?: MaterialTheme.colorScheme.primary
    return this
        .padding(start = CommentOffset * (comment.depth - 1) + IndicatorGap)
        .drawBehind {
            drawRoundRect(
                color = color,
                topLeft = Offset(-IndicatorGap.toPx(), 0f),
                size = Size(2.dp.toPx(), size.height),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommentItem(
    comment: CommentEntity,
    hiddenReplies: Int,
    linkListener: RedditView.OnLinkClickListener?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = StealthColors.app
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .thread(comment)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = comment.author,
                style = InfoStyle.copy(fontWeight = FontWeight.Bold),
                color = Color(PosterType.authorColor(context, comment.posterType)),
                maxLines = 1
            )
            if (comment.isSubmitter) {
                Text(
                    text = stringResource(R.string.comment_op).uppercase(),
                    style = InfoStyle.copy(fontWeight = FontWeight.Bold),
                    color = colorResource(R.color.text_color_op),
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            if (!comment.flair.isEmpty()) {
                AndroidView(
                    factory = { RedditFlairView(it).flairStyle() },
                    update = { it.setFlair(comment.flair) },
                    onReset = {},
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .weight(1f, fill = false)
                )
            }
            if (comment.stickied) {
                Image(
                    painter = painterResource(R.drawable.ic_pin),
                    contentDescription = stringResource(R.string.a11y_pinned),
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(16.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(visible = hiddenReplies > 0, enter = scaleIn(), exit = scaleOut()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
                    Text(hiddenReplies.toString(), style = InfoStyle, color = colors.textSecondary)
                    Image(painter = painterResource(R.drawable.ic_reply), contentDescription = null)
                }
            }
        }

        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = stringResource(R.string.comment_score, comment.score),
                style = InfoStyle,
                color = colors.textSecondary,
                modifier = Modifier.hiddenScore(comment.scoreHidden)
            )
            if (comment.controversiality > 0) {
                Text(
                    text = stringResource(R.string.comment_controversiality),
                    style = TextStyle(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 1.dp)
                )
            }
            if (comment.awards.isNotEmpty()) {
                AndroidView(
                    factory = { AwardView(it).awardStyle() },
                    update = { it.setAwards(comment.awards, comment.totalAwards) },
                    onReset = {},
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .align(Alignment.CenterVertically)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = comment.getTimeDifference(context),
                style = InfoStyle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        AndroidView(
            factory = { RedditView(it) },
            update = { view ->
                view.setText(comment.body)
                view.setOnLinkClickListener(linkListener)
                // Taps on the text (outside links) act on the comment, as before.
                view.setOnClickListener { onClick() }
                view.setOnLongClickListener { onLongClick(); true }
            },
            onReset = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
    }
}

/** Blurs a hidden score; Android 11 and older can't blur, so the score is faded there. */
private fun Modifier.hiddenScore(hidden: Boolean): Modifier = when {
    !hidden -> this
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> blur(4.dp)
    else -> alpha(0.25f)
}

@Composable
private fun MoreItem(more: MoreEntity, loading: Boolean, error: Boolean, onClick: () -> Unit) {
    val colors = StealthColors.app
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .thread(more),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.comment_more, more.count),
            style = InfoStyle,
            color = colors.textSecondary
        )
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (error) {
            Text(
                text = stringResource(R.string.comment_more_error),
                style = InfoStyle,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

/** item_resource_state.xml: the loading animation, an error with Retry, or "nothing here". */
@Composable
private fun ResourceState(status: Resource<*>, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        when (status) {
            is Resource.Loading -> AndroidView(
                factory = { CradleView(it).apply { isVisible = true } },
                onRelease = { it.isVisible = false }
            )
            is Resource.Error -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val message = LoadErrors.describe(status, LocalContext.current.isOnVpn())
                Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        text = stringResource(message.title),
                        color = StealthColors.app.text,
                        fontWeight = FontWeight.Bold
                    )
                    message.detail?.let {
                        Text(text = stringResource(it), color = StealthColors.app.text)
                    }
                }
                AppPillButton(
                    text = stringResource(R.string.network_retry_action),
                    onClick = onRetry,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            is Resource.Success -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painter = painterResource(R.drawable.empty), contentDescription = null)
                Text(stringResource(R.string.empty_data), color = StealthColors.app.text)
            }
        }
    }
}

private fun RedditFlairView.flairStyle(): RedditFlairView = apply {
    val padding = resources.getDimensionPixelSize(R.dimen.post_flair_padding)
    setPaddingRelative(padding, 0, padding, 0)
    setBackgroundResource(R.drawable.post_flair_background)
}

private fun AwardView.awardStyle(): AwardView = apply {
    val vertical = resources.getDimensionPixelSize(R.dimen.award_chip_padding_vertical)
    val horizontal = resources.getDimensionPixelSize(R.dimen.award_chip_padding_horizontal)
    setPaddingRelative(horizontal, vertical, horizontal, vertical)
}
