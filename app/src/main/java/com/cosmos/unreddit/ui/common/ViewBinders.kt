package com.cosmos.unreddit.ui.common

import androidx.core.view.isVisible
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.BackupTypeItem
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.Comment.MoreEntity
import com.cosmos.unreddit.data.model.CreditItem
import com.cosmos.unreddit.data.model.ServiceExternal
import com.cosmos.unreddit.data.model.User
import com.cosmos.unreddit.data.model.db.PostEntity
import com.cosmos.unreddit.data.model.db.Profile
import com.cosmos.unreddit.data.model.db.Redirect
import com.cosmos.unreddit.data.model.db.SubredditEntity
import com.cosmos.unreddit.data.model.db.Subscription
import com.cosmos.unreddit.databinding.FragmentCommentMenuBinding
import com.cosmos.unreddit.databinding.FragmentLinkMenuBinding
import com.cosmos.unreddit.databinding.FragmentPostMenuBinding
import com.cosmos.unreddit.databinding.FragmentPrivacyEnhancerServiceBinding
import com.cosmos.unreddit.databinding.FragmentProfileBinding
import com.cosmos.unreddit.databinding.FragmentSortBinding
import com.cosmos.unreddit.databinding.FragmentUserBinding
import com.cosmos.unreddit.databinding.IncludePostFlairsBinding
import com.cosmos.unreddit.databinding.IncludePostInfoBinding
import com.cosmos.unreddit.databinding.IncludePostMetricsBinding
import com.cosmos.unreddit.databinding.ItemBackupTypeBinding
import com.cosmos.unreddit.databinding.ItemCommentBinding
import com.cosmos.unreddit.databinding.ItemContributorBinding
import com.cosmos.unreddit.databinding.ItemCreditBinding
import com.cosmos.unreddit.databinding.ItemMoreBinding
import com.cosmos.unreddit.databinding.ItemProfileBinding
import com.cosmos.unreddit.databinding.ItemProfileHomeBinding
import com.cosmos.unreddit.databinding.ItemSearchSubredditBinding
import com.cosmos.unreddit.databinding.ItemSearchUserBinding
import com.cosmos.unreddit.databinding.ItemSubscriptionBinding
import com.cosmos.unreddit.databinding.ItemUserCommentBinding
import com.cosmos.unreddit.databinding.LayoutSubredditAboutBinding
import com.cosmos.unreddit.databinding.LayoutSubredditContentBinding
import com.cosmos.unreddit.ui.commentmenu.CommentMenuFragment
import com.cosmos.unreddit.ui.postmenu.PostMenuFragment
import com.cosmos.unreddit.ui.sort.SortFragment.SortType
import com.cosmos.unreddit.util.DateUtil
import com.cosmos.unreddit.util.extension.titlecase

// View binding setters that replace the expressions these layouts had under data binding.
// Each function mirrors the removed XML expressions for one layout variable.

// region Menus

fun FragmentCommentMenuBinding.bindType(type: CommentMenuFragment.MenuType) {
    buttonUser.isVisible = type != CommentMenuFragment.MenuType.USER
}

fun FragmentCommentMenuBinding.bindComment(comment: CommentEntity) {
    buttonUser.text = root.context.getString(R.string.reddit_user_prefixed, comment.author)
    buttonSubreddit.text = comment.subreddit
}

fun FragmentPostMenuBinding.bindType(type: PostMenuFragment.MenuType) {
    buttonUser.isVisible = type != PostMenuFragment.MenuType.USER
    buttonSubreddit.isVisible = type != PostMenuFragment.MenuType.SUBREDDIT
}

fun FragmentPostMenuBinding.bindPost(post: PostEntity) {
    textTitle.text = post.title
    buttonUser.text = root.context.getString(R.string.reddit_user_prefixed, post.author)
    buttonSubreddit.text = post.subreddit
}

fun FragmentLinkMenuBinding.bindLink(link: String) {
    textLink.text = link
}

fun FragmentSortBinding.bindType(type: SortType) {
    chipRelevance.isVisible = type == SortType.SEARCH
    chipHot.isVisible = type != SortType.POST
    chipBest.isVisible = type == SortType.POST
    chipRising.isVisible = type == SortType.GENERAL
    chipControversial.isVisible = type != SortType.SEARCH
    chipComments.isVisible = type == SortType.SEARCH
    chipOld.isVisible = type == SortType.POST
    chipQa.isVisible = type == SortType.POST
}

// endregion

// region Posts

fun IncludePostFlairsBinding.bindPost(post: PostEntity) {
    nsfwFlair.isVisible = post.isOver18
    spoilerFlair.isVisible = post.isSpoiler
    ocFlair.isVisible = post.isOC
    pinnedIcon.isVisible = post.isStickied
    archivedIcon.isVisible = post.isArchived
    lockedIcon.isVisible = post.isLocked
    textDomain.text = post.domain
    textDomain.isVisible = !post.isSelf
}

fun IncludePostInfoBinding.bindPost(post: PostEntity) {
    textPostDate.text = DateUtil.getTimeDifference(root.context, post.created)
}

fun IncludePostMetricsBinding.bindPost(post: PostEntity) {
    textPostVote.text = post.score
    textPostComments.text = post.commentsNumber
}

// endregion

// region Comments

fun ItemCommentBinding.bindComment(comment: CommentEntity) {
    commentAuthor.text = comment.author
    commentScore.text = root.context.getString(R.string.comment_score, comment.score)
    commentControversialityIndicator.isVisible = comment.controversiality > 0
    commentDate.text = comment.getTimeDifference(root.context)
    commentPinnedIcon.isVisible = comment.stickied
}

fun ItemUserCommentBinding.bindComment(comment: CommentEntity) {
    commentLinkTitle.text = comment.linkTitle
    commentLinkInfo.text = root.context.getString(
        R.string.comment_link_info,
        comment.subreddit,
        comment.linkAuthor
    )
}

fun ItemMoreBinding.bindMore(more: MoreEntity) {
    commentBody.text = root.context.getString(R.string.comment_more, more.count)
}

// endregion

// region Subreddits and users

fun LayoutSubredditContentBinding.bindSubreddit(subreddit: SubredditEntity) {
    subredditName.text = subreddit.displayName
    subredditTitle.text = subreddit.title
    subredditSubscribers.text = subreddit.getSubscribersCount()
    subredditActiveUsers.text = subreddit.getActiveUsers()
}

fun LayoutSubredditAboutBinding.bindSubreddit(subreddit: SubredditEntity) {
    subredditName.text = subreddit.displayName
    subredditSubscribers.text = subreddit.getSubscribersCount()
    subredditActiveUsers.text = subreddit.getActiveUsers()
}

fun ItemSearchSubredditBinding.bindSubreddit(subreddit: SubredditEntity) {
    subredditName.text = subreddit.displayName
    subredditTitle.text = subreddit.title
    subredditSubscribers.text = subreddit.getSubscribersCount()
}

fun FragmentUserBinding.bindUser(user: User) {
    userName.text = user.displayName
    userTitle.text = user.title
    userLinkKarma.text = user.getPostKarmaCount()
    userCommentKarma.text = user.getCommentKarmaCount()
    userCakeDay.text = user.getCakeDay()
}

fun ItemSearchUserBinding.bindUser(user: User) {
    userName.text = user.displayName
}

fun ItemSubscriptionBinding.bindSubscription(subscription: Subscription) {
    subscriptionName.text = subscription.name
    subscriptionDate.text = DateUtil.getTimeDifference(root.context, subscription.time)
}

// endregion

// region Profiles

fun FragmentProfileBinding.bindProfile(profile: Profile) {
    profileImage.setText(profile.name)
    profileName.text = profile.name
}

fun ItemProfileBinding.bindProfile(profile: Profile) {
    profileAvatar.setText(profile.name)
    profileName.text = profile.name
}

fun ItemProfileHomeBinding.bindProfile(profile: Profile) {
    profileAvatar.setText(profile.name)
    profileName.text = profile.name
}

// endregion

// region Settings, backup and about

fun FragmentPrivacyEnhancerServiceBinding.bind(redirect: Redirect, service: ServiceExternal) {
    textService.text = service.name ?: redirect.service.titlecase
    switchEnabled.isChecked = redirect.mode.isEnabled
    listInstances.isEnabled = redirect.mode.isEnabled
    checkboxAsk.isChecked = redirect.mode == Redirect.RedirectMode.ALWAYS_ASK
    checkboxAsk.isEnabled = redirect.mode.isEnabled
}

fun ItemBackupTypeBinding.bindBackupType(backupType: BackupTypeItem) {
    typeName.text = backupType.type.displayName
}

fun ItemCreditBinding.bindCredit(credit: CreditItem.Credit) {
    creditTitle.text = credit.title
    creditAuthor.text = credit.author
    creditDescription.text = credit.description
    creditLicense.text = credit.license.license
}

fun ItemContributorBinding.bindContributor(contributor: CreditItem.Contributor) {
    contributorName.text = contributor.name
    contributorUsername.text = contributor.username
}

// endregion
