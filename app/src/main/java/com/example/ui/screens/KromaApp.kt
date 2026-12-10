package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.AuthScreen
import com.example.data.KromaRepository
import com.example.ui.viewmodel.KromaTab
import com.example.ui.viewmodel.KromaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: KromaViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        KromaViewModel(KromaRepository(db), uid)
                    }
                }
            )
            KromaMainScaffold(viewModel = viewModel)
        }
    }
}

@Composable
private fun KromaMainScaffold(viewModel: KromaViewModel) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val feedState by viewModel.publicFeedState.collectAsStateWithLifecycle()
    val userPostsState by viewModel.userPostsState.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIds.collectAsStateWithLifecycle()
    val customFiltersState by viewModel.customFiltersState.collectAsStateWithLifecycle()

    val studioBitmap by viewModel.studioBitmap.collectAsStateWithLifecycle()
    val studioThumb by viewModel.studioThumb.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val studioCaption by viewModel.studioCaption.collectAsStateWithLifecycle()
    val studioVisibility by viewModel.studioVisibility.collectAsStateWithLifecycle()
    val isPublishing by viewModel.isPublishing.collectAsStateWithLifecycle()

    val activeCommentPost by viewModel.activeCommentPost.collectAsStateWithLifecycle()
    val activeCommentsState by viewModel.activePostCommentsState.collectAsStateWithLifecycle()
    val selectedDetailPost by viewModel.selectedDetailPost.collectAsStateWithLifecycle()
    val storyViewerPosts by viewModel.storyViewerPosts.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeStatusMessage()
        }
    }

    if (selectedTab != KromaTab.FEED) {
        BackHandler {
            viewModel.selectTab(KromaTab.FEED)
        }
    }

    val navItems = listOf(
        Triple(KromaTab.FEED, stringResource(R.string.nav_feed), Pair(Icons.Rounded.Home, Icons.Outlined.Home)),
        Triple(KromaTab.STUDIO, stringResource(R.string.nav_studio), Pair(Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt)),
        Triple(KromaTab.FILTERS, stringResource(R.string.nav_filters), Pair(Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome)),
        Triple(KromaTab.PROFILE, stringResource(R.string.nav_profile), Pair(Icons.Rounded.Person, Icons.Outlined.Person))
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                when (selectedTab) {
                    KromaTab.FEED -> {
                        FeedScreen(
                            feedState = feedState,
                            likedPostIds = likedPostIds,
                            currentUserId = viewModel.currentUserId,
                            currentUserProfile = userProfile,
                            onOpenStudio = { viewModel.selectTab(KromaTab.STUDIO) },
                            onToggleLike = viewModel::toggleLike,
                            onOpenComments = viewModel::openComments,
                            onRemixFilter = viewModel::remixFilterInStudio,
                            onOpenStory = viewModel::openStoryForUser,
                            onOpenPostDetail = viewModel::openPostDetail,
                            onDeletePost = viewModel::deletePost,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    KromaTab.STUDIO -> {
                        StudioScreen(
                            studioBitmap = studioBitmap,
                            studioThumb = studioThumb,
                            activeFilter = activeFilter,
                            customFiltersState = customFiltersState,
                            caption = studioCaption,
                            visibility = studioVisibility,
                            isPublishing = isPublishing,
                            onBitmapSelected = viewModel::setStudioBitmap,
                            onSelectFilter = viewModel::applyFilterPreset,
                            onAdjustFilter = { b, c, s, w, t, f, v ->
                                viewModel.updateFilterAdjustment(b, c, s, w, t, f, v)
                            },
                            onResetFilter = viewModel::resetFilterToOriginal,
                            onSaveCustomFilter = { name -> viewModel.saveCurrentFilterPreset(name) },
                            onCaptionChange = viewModel::updateStudioCaption,
                            onVisibilityChange = viewModel::updateStudioVisibility,
                            onPublish = viewModel::publishStudioPhoto,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    KromaTab.FILTERS -> {
                        FiltersLibraryScreen(
                            customFiltersState = customFiltersState,
                            publicFeedState = feedState,
                            onTryFilterInStudio = viewModel::remixFilterInStudio,
                            onDeleteCustomFilter = viewModel::deleteCustomFilter,
                            onOpenStudio = { viewModel.selectTab(KromaTab.STUDIO) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    KromaTab.PROFILE -> {
                        ProfileScreen(
                            userProfile = userProfile,
                            userPostsState = userPostsState,
                            customFiltersState = customFiltersState,
                            onUpdateProfile = viewModel::updateProfile,
                            onOpenPostDetail = viewModel::openPostDetail,
                            onOpenStudio = { viewModel.selectTab(KromaTab.STUDIO) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    val commentPost = activeCommentPost
    if (commentPost != null) {
        CommentsBottomSheet(
            post = commentPost,
            commentsState = activeCommentsState,
            currentUserId = viewModel.currentUserId,
            onDismiss = viewModel::closeComments,
            onSendComment = { text -> viewModel.addComment(commentPost, text) },
            onDeleteComment = { commentId -> viewModel.deleteComment(commentPost.id, commentId) }
        )
    }

    if (storyViewerPosts.isNotEmpty()) {
        StoryViewerDialog(
            posts = storyViewerPosts,
            onDismiss = viewModel::closeStoryViewer,
            onTryFilter = viewModel::remixFilterInStudio
        )
    }

    val detailPost = selectedDetailPost
    if (detailPost != null) {
        PostDetailDialog(
            post = detailPost,
            isOwner = detailPost.userId == viewModel.currentUserId,
            onDismiss = viewModel::closePostDetail,
            onTryFilter = viewModel::remixFilterInStudio,
            onUpdatePost = { caption, vis ->
                viewModel.updatePostDetails(detailPost.id, caption, vis)
            },
            onDeletePost = { viewModel.deletePost(detailPost.id) }
        )
    }
}
