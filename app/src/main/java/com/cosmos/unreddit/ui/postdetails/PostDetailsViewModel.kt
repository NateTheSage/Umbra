package com.cosmos.unreddit.ui.postdetails

import androidx.lifecycle.viewModelScope
import com.cosmos.unreddit.data.local.mapper.CommentMapper2
import com.cosmos.unreddit.data.local.mapper.PostMapper2
import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Comment.CommentEntity
import com.cosmos.unreddit.data.model.Comment.MoreEntity
import com.cosmos.unreddit.data.model.Resource
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.Sorting
import com.cosmos.unreddit.data.model.db.PostEntity
import com.cosmos.unreddit.data.repository.PostListRepository
import com.cosmos.unreddit.data.repository.PreferencesRepository
import com.cosmos.unreddit.di.DispatchersModule.DefaultDispatcher
import com.cosmos.unreddit.ui.base.BaseViewModel
import com.cosmos.unreddit.util.PostUtil
import com.cosmos.unreddit.util.extension.updateValue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class PostDetailsViewModel @Inject constructor(
    preferencesRepository: PreferencesRepository,
    private val repository: PostListRepository,
    private val postMapper: PostMapper2,
    private val commentMapper: CommentMapper2,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher
) : BaseViewModel(preferencesRepository, repository) {

    private val _sorting: MutableStateFlow<Sorting> = MutableStateFlow(DEFAULT_SORTING)
    val sorting: StateFlow<Sorting> = _sorting

    private val _permalink: MutableStateFlow<String?> = MutableStateFlow(null)
    val permalink: StateFlow<String?> = _permalink

    private val _singleThread: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val singleThread: StateFlow<Boolean> = _singleThread

    val savedCommentIds: Flow<List<String>> = currentProfile.flatMapLatest {
        repository.getSavedCommentIds(it.id)
    }

    private val _post: MutableStateFlow<Resource<PostEntity>> =
        MutableStateFlow(Resource.Loading())

    private val _comments: MutableStateFlow<Resource<List<Comment>>> =
        MutableStateFlow(Resource.Loading())

    val post: Flow<Resource<PostEntity>> = combine(_post, savedPostIds) { post, savedIds ->
        post.apply {
            if (this is Resource.Success) {
                data.saved = savedIds.contains(data.id)
            }
        }
    }.flowOn(defaultDispatcher)

    /** Loading, error or loaded; the comments themselves are in [commentRows]. */
    val commentsStatus: StateFlow<Resource<List<Comment>>> = _comments

    /** The visible comments, in order; see [CommentTree]. Only touched on the main thread. */
    private val tree = mutableListOf<Comment>()
    private var savedIds: Set<String> = emptySet()

    private val _commentRows = MutableStateFlow<List<CommentRow>>(emptyList())
    val commentRows: StateFlow<List<CommentRow>> = _commentRows

    init {
        viewModelScope.launch {
            savedCommentIds.collect { ids ->
                savedIds = ids.toSet()
                tree.forEach { (it as? CommentEntity)?.saved = it.name in savedIds }
                publishComments()
            }
        }
    }

    private fun setTree(comments: List<Comment>) {
        tree.clear()
        tree.addAll(comments)
        tree.forEach { (it as? CommentEntity)?.saved = it.name in savedIds }
        publishComments()
    }

    /** Copies the tree's mutable state into immutable rows for the UI. */
    private fun publishComments() {
        _commentRows.value = CommentRow.rowsOf(tree)
    }

    /** The comment shown in the row with [key] (keys are only unique within the shown rows). */
    private fun rowComment(key: String): Comment? = _commentRows.value.firstOrNull { it.key == key }?.comment

    /** Expands or collapses the replies of the comment with [key]. */
    fun toggleComment(key: String) {
        val comment = rowComment(key) ?: return
        val index = tree.indexOfFirst { it === comment }
        if (index >= 0 && CommentTree.toggle(tree, index)) publishComments()
    }

    /** Loads the next batch of the "load more" row with [key]. */
    fun loadMoreComments(key: String) {
        val more = rowComment(key) as? MoreEntity ?: return
        val post = (_post.value as? Resource.Success)?.data ?: return
        if (more.isLoading) return

        val children = more.more.take(CommentTree.LOAD_MORE_LIMIT).joinToString(",")
        more.isLoading = true
        more.isError = false
        publishComments()

        viewModelScope.launch {
            try {
                val fetched = repository.getMoreChildren(children, post.id)
                    .map { commentMapper.dataToEntities(it.json.data.things, null) }
                    .flowOn(defaultDispatcher)
                    .first()
                more.isLoading = false
                // Only now drop the loaded IDs, so a failed load can be retried.
                val (_, hasRest) = CommentTree.takeBatch(more)
                val index = tree.indexOfFirst { it === more }
                if (index >= 0) {
                    CommentTree.insertLoaded(tree, index, more, fetched, hasRest, post, savedIds)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                more.isLoading = false
                more.isError = true
            }
            publishComments()
        }
    }

    /** Whether the comment with [name] is saved in the current profile. */
    fun isCommentSaved(name: String): Boolean = name in savedIds

    private suspend fun getComments(list: List<Comment>, depthLimit: Int): List<Comment> =
        withContext(defaultDispatcher) {
            val comments = mutableListOf<Comment>()
            for (comment in list) {
                comments.add(comment)
                if (comment is CommentEntity && comment.depth < depthLimit) {
                    comment.isExpanded = true
                    comments.addAll(getComments(comment.replies, depthLimit))
                }
            }
            return@withContext comments
        }

    private var currentPermalink: String? = null
    private var currentSorting: Sorting? = null

    fun loadPost(forceUpdate: Boolean) {
        if (_permalink.value != null) {
            if (
                _permalink.value != currentPermalink ||
                _sorting.value != currentSorting ||
                forceUpdate
            ) {
                currentPermalink = _permalink.value
                currentSorting = _sorting.value
                loadPost(_permalink.value!!, _sorting.value)
            }
        } else {
            _post.value = Resource.Error()
            _comments.value = Resource.Error()
        }
    }

    private fun loadPost(permalink: String, sorting: Sorting) {
        viewModelScope.launch {
            repository.getPost(permalink, sorting)
                .onStart {
                    _post.value = Resource.Loading()
                    _comments.value = Resource.Loading()
                }
                .catch { e ->
                    when (e) {
                        is IOException -> {
                            _post.value = Resource.Error(message = e.message, throwable = e)
                            _comments.value = Resource.Error(message = e.message, throwable = e)
                        }
                        is HttpException -> {
                            _post.value = Resource.Error(e.code(), e.message(), e)
                            _comments.value = Resource.Error(e.code(), e.message(), e)
                        }
                        else -> {
                            _post.value = Resource.Error(throwable = e)
                            _comments.value = Resource.Error(throwable = e)
                        }
                    }
                }
                .collect { listings ->
                    // A reply the mappers can't read must show an error, not crash: .catch
                    // above only covers the request, not this block.
                    val loaded = try {
                        coroutineScope {
                            val postData = PostUtil.getPostData(listings)
                            val post = async { postMapper.dataToEntity(postData) }
                            val comments = async {
                                val list = commentMapper.dataToEntities(PostUtil.getCommentsData(listings), postData)
                                getComments(list, DEPTH_LIMIT)
                            }
                            post.await() to comments.await()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val error = IOException("Couldn't read the post", e)
                        _post.value = Resource.Error(throwable = error)
                        _comments.value = Resource.Error(throwable = error)
                        return@collect
                    }
                    _post.value = Resource.Success(loaded.first)
                    setTree(loaded.second)
                    _comments.value = Resource.Success(loaded.second)
                }
        }
    }

    fun setSorting(sorting: Sorting) {
        _sorting.updateValue(sorting)
    }

    fun setPermalink(permalink: String) {
        _permalink.updateValue(permalink)
    }

    fun setSingleThread(singleThread: Boolean) {
        _singleThread.updateValue(singleThread)
    }

    companion object {
        private const val DEPTH_LIMIT = 3
        private val DEFAULT_SORTING = Sorting(Sort.BEST)
    }
}
