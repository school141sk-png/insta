package com.example.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.KromaRepository
import com.example.filter.FilterEngine
import com.example.model.BuiltInFilters
import com.example.model.CustomFilter
import com.example.model.FilterSpec
import com.example.model.PhotoPost
import com.example.model.PostComment
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class KromaTab {
    FEED,
    STUDIO,
    FILTERS,
    PROFILE
}

class KromaViewModel(
    private val repository: KromaRepository,
    val currentUserId: String
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(KromaTab.FEED)
    val selectedTab: StateFlow<KromaTab> = _selectedTab.asStateFlow()

    // Studio state
    private val _studioBitmap = MutableStateFlow<Bitmap?>(null)
    val studioBitmap: StateFlow<Bitmap?> = _studioBitmap.asStateFlow()

    private val _studioThumb = MutableStateFlow<Bitmap?>(null)
    val studioThumb: StateFlow<Bitmap?> = _studioThumb.asStateFlow()

    private val _activeFilter = MutableStateFlow(BuiltInFilters.presets.first())
    val activeFilter: StateFlow<FilterSpec> = _activeFilter.asStateFlow()

    private val _studioCaption = MutableStateFlow("")
    val studioCaption: StateFlow<String> = _studioCaption.asStateFlow()

    private val _studioVisibility = MutableStateFlow("public")
    val studioVisibility: StateFlow<String> = _studioVisibility.asStateFlow()

    private val _isPublishing = MutableStateFlow(false)
    val isPublishing: StateFlow<Boolean> = _isPublishing.asStateFlow()

    // Modals & notifications
    private val _activeCommentPost = MutableStateFlow<PhotoPost?>(null)
    val activeCommentPost: StateFlow<PhotoPost?> = _activeCommentPost.asStateFlow()

    private val _selectedDetailPost = MutableStateFlow<PhotoPost?>(null)
    val selectedDetailPost: StateFlow<PhotoPost?> = _selectedDetailPost.asStateFlow()

    private val _storyViewerPosts = MutableStateFlow<List<PhotoPost>>(emptyList())
    val storyViewerPosts: StateFlow<List<PhotoPost>> = _storyViewerPosts.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                repository.ensureUserProfile(user)
            }
        }
    }

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val fsErr = unwrapFirestoreException(error)
            if (fsErr == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val publicFeedState: StateFlow<UiState<List<PhotoPost>>> = repository.observePublicFeed()
        .asUiState("Failed to load live photo feed")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val userPostsState: StateFlow<UiState<List<PhotoPost>>> = repository.observeUserPosts(currentUserId)
        .asUiState("Failed to load your posts")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val likedPostIds: StateFlow<Set<String>> = repository.observeLikedPostIds(currentUserId)
        .catch { error ->
            val fsErr = unwrapFirestoreException(error)
            if (fsErr == null && error is CancellationException) throw error
            emit(emptySet())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val customFiltersState: StateFlow<UiState<List<CustomFilter>>> =
        repository.observeCustomFilters(currentUserId)
            .asUiState("Failed to load custom filters")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val activePostCommentsState: StateFlow<UiState<List<PostComment>>> =
        _activeCommentPost.flatMapLatest { post ->
            if (post == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeComments(post.id, post.visibility, post.userId)
                    .asUiState("Failed to load comments")
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    fun selectTab(tab: KromaTab) {
        _selectedTab.value = tab
    }

    fun setStudioBitmap(bitmap: Bitmap) {
        _studioBitmap.value = bitmap
        viewModelScope.launch(Dispatchers.Default) {
            val thumb = FilterEngine.createThumbnail(bitmap, 132)
            _studioThumb.value = thumb
        }
    }

    fun applyFilterPreset(spec: FilterSpec) {
        _activeFilter.value = spec
    }

    fun updateFilterAdjustment(
        brightness: Float = _activeFilter.value.brightness,
        contrast: Float = _activeFilter.value.contrast,
        saturation: Float = _activeFilter.value.saturation,
        warmth: Float = _activeFilter.value.warmth,
        tint: Float = _activeFilter.value.tint,
        fade: Float = _activeFilter.value.fade,
        vignette: Float = _activeFilter.value.vignette
    ) {
        _activeFilter.value = _activeFilter.value.copy(
            id = "custom_live",
            name = "Custom Mix",
            brightness = brightness.coerceIn(-1f, 1f),
            contrast = contrast.coerceIn(0.5f, 2f),
            saturation = saturation.coerceIn(0f, 2f),
            warmth = warmth.coerceIn(-1f, 1f),
            tint = tint.coerceIn(-1f, 1f),
            fade = fade.coerceIn(0f, 1f),
            vignette = vignette.coerceIn(0f, 1f),
            isCustom = true
        )
    }

    fun resetFilterToOriginal() {
        _activeFilter.value = BuiltInFilters.presets.first()
    }

    fun updateStudioCaption(text: String) {
        _studioCaption.value = text.take(300)
    }

    fun updateStudioVisibility(visibility: String) {
        _studioVisibility.value = if (visibility == "private") "private" else "public"
    }

    fun remixFilterInStudio(spec: FilterSpec) {
        _activeFilter.value = spec.copy(isCustom = true)
        _selectedDetailPost.value = null
        _storyViewerPosts.value = emptyList()
        _selectedTab.value = KromaTab.STUDIO
        _statusMessage.value = "Loaded \"${spec.name}\" into Filter Studio"
    }

    fun saveCurrentFilterPreset(name: String, existingId: String? = null) {
        val cleanName = name.trim().take(32)
        if (cleanName.isEmpty()) {
            _statusMessage.value = "Enter a name for your custom filter"
            return
        }
        val spec = _activeFilter.value.copy(name = cleanName, isCustom = true)
        viewModelScope.launch {
            val result = repository.saveCustomFilter(currentUserId, spec, existingId)
            result.onSuccess {
                _activeFilter.value = spec
                _statusMessage.value = "Saved custom filter \"$cleanName\""
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Could not save custom filter"
            }
        }
    }

    fun deleteCustomFilter(filterId: String, name: String) {
        viewModelScope.launch {
            repository.deleteCustomFilter(currentUserId, filterId)
                .onSuccess { _statusMessage.value = "Deleted filter \"$name\"" }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete filter"
                }
        }
    }

    fun publishStudioPhoto() {
        val source = _studioBitmap.value
        if (source == null) {
            _statusMessage.value = "Select or load a photo first"
            return
        }
        if (_isPublishing.value) return
        _isPublishing.value = true

        val spec = _activeFilter.value
        val caption = _studioCaption.value
        val visibility = _studioVisibility.value
        val profile = userProfile.value

        viewModelScope.launch {
            try {
                val base64 = withContext(Dispatchers.Default) {
                    val baked = FilterEngine.bakeFilterToBitmap(source, spec)
                    FilterEngine.encodeBitmapToBase64Jpeg(baked)
                }
                val result = repository.createPost(
                    imageBase64 = base64,
                    caption = caption,
                    filterSpec = spec,
                    visibility = visibility,
                    profile = profile
                )
                result.onSuccess {
                    _studioCaption.value = ""
                    _selectedTab.value = KromaTab.FEED
                    _statusMessage.value = if (visibility == "public") {
                        "Shared live to the Kroma feed!"
                    } else {
                        "Saved to your private vault"
                    }
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to publish photo"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Failed to process photo"
            } finally {
                _isPublishing.value = false
            }
        }
    }

    fun toggleLike(post: PhotoPost, isLiked: Boolean) {
        viewModelScope.launch {
            repository.toggleLike(post.id, isLiked)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not update like"
                }
        }
    }

    fun openComments(post: PhotoPost) {
        _activeCommentPost.value = post
    }

    fun closeComments() {
        _activeCommentPost.value = null
    }

    fun addComment(post: PhotoPost, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.addComment(post, trimmed, userProfile.value)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to post comment"
                }
        }
    }

    fun deleteComment(postId: String, commentId: String) {
        viewModelScope.launch {
            repository.deleteComment(postId, commentId)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete comment"
                }
        }
    }

    fun openPostDetail(post: PhotoPost) {
        _selectedDetailPost.value = post
    }

    fun closePostDetail() {
        _selectedDetailPost.value = null
    }

    fun updatePostDetails(postId: String, caption: String, visibility: String) {
        viewModelScope.launch {
            repository.updatePostCaptionAndVisibility(postId, caption, visibility)
                .onSuccess {
                    _selectedDetailPost.value = _selectedDetailPost.value?.copy(
                        caption = caption.trim(),
                        visibility = visibility
                    )
                    _statusMessage.value = "Updated post"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update post"
                }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            repository.deletePost(postId)
                .onSuccess {
                    if (_selectedDetailPost.value?.id == postId) {
                        _selectedDetailPost.value = null
                    }
                    if (_activeCommentPost.value?.id == postId) {
                        _activeCommentPost.value = null
                    }
                    _statusMessage.value = "Post deleted"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete post"
                }
        }
    }

    fun openStoryForUser(posts: List<PhotoPost>) {
        _storyViewerPosts.value = posts
    }

    fun closeStoryViewer() {
        _storyViewerPosts.value = emptyList()
    }

    fun updateProfile(displayName: String, handle: String, bio: String) {
        viewModelScope.launch {
            repository.updateUserProfile(currentUserId, displayName, handle, bio)
                .onSuccess { _statusMessage.value = "Profile updated" }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update profile"
                }
        }
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    private fun <T> Flow<T>.asUiState(fallbackError: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.message ?: fallbackError))
            }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
