package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.remote.MembersRepository
import com.example.ui.LumenViewModel
import com.example.ui.MembersUiState
import com.example.ui.MembersViewModel
import com.example.ui.components.MandatoryAppUpdateDialog
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.screens.signOut
import com.example.ui.theme.LumenTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LumenTheme {
                LumenAppRoot()
            }
        }
    }
}

@Composable
private fun LumenAppRoot(
    viewModel: LumenViewModel = viewModel(),
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    val (membersUiState, onRetryMembersSync) = if (user == null) {
        // Offline-first: never instantiate Firestore queries/listeners when signed out
        MembersUiState.Unauthenticated to {}
    } else {
        key(user.uid) {
            val membersViewModel: MembersViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        MembersViewModel(
                            membersRepository = MembersRepository(db),
                            currentUserId = user.uid
                        )
                    }
                }
            )
            val collected by membersViewModel.totalMembersState.collectAsStateWithLifecycle()
            collected to membersViewModel::refreshMembership
        }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (!uiState.isInitialized) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    val showWelcome = uiState.account?.hasCompletedWelcome != true

    AnimatedContent(
        targetState = showWelcome,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(280)) + slideInHorizontally(
                    initialOffsetX = { -it / 4 },
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy)
                )) togetherWith (fadeOut(tween(200)) + slideOutHorizontally { it / 4 })
            } else {
                (fadeIn(tween(320)) + slideInHorizontally(
                    initialOffsetX = { it / 4 },
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
                )) togetherWith (fadeOut(tween(220)) + slideOutHorizontally { -it / 4 })
            }
        },
        label = "welcome_to_chat_transition"
    ) { isWelcome ->
        if (isWelcome) {
            WelcomeScreen(
                account = uiState.account,
                hasNotificationPermission = uiState.hasNotificationPermission,
                onPermissionResult = viewModel::refreshNotificationPermission,
                onStartClicked = { name, notificationsEnabled ->
                    viewModel.completeWelcome(name, notificationsEnabled)
                }
            )
        } else {
            ChatScreen(
                state = uiState,
                membersUiState = membersUiState,
                onRetryMembersSync = onRetryMembersSync,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                },
                onSearchChanged = viewModel::onSearchQueryChanged,
                onComposerChanged = viewModel::onComposerChanged,
                onSendMessage = viewModel::sendMessage,
                onStopGeneration = viewModel::stopGeneration,
                onRegenerateLast = viewModel::regenerateLastResponse,
                onNewChat = viewModel::startNewChat,
                onSelectConversation = viewModel::selectConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onClearHistory = viewModel::clearAllConversations,
                onUpdateDisplayName = viewModel::updateDisplayName,
                onToggleNotifications = viewModel::setNotificationsEnabled,
                onToggleNotifyOnResponse = viewModel::setNotifyOnResponseReady,
                onSendPushNotification = viewModel::triggerPushNotification,
                onSchedulePushNotification = viewModel::schedulePushNotification,
                onPermissionUpdated = viewModel::refreshNotificationPermission,
                onReopenWelcome = viewModel::reopenWelcome,
                onDismissBanner = viewModel::dismissBanner,
                onDownloadPresetGguf = viewModel::downloadPresetGguf,
                onCancelGgufDownload = viewModel::cancelGgufDownload,
                onClearDownloadStatus = viewModel::clearDownloadStatus,
                onActivateGgufModel = viewModel::activateGgufModel,
                onUnloadGgufModel = viewModel::unloadActiveModel,
                onDeleteGgufModel = viewModel::deleteGgufModel,
                onCheckForUpdate = viewModel::checkForAppUpdate,
                onStartAppUpdate = viewModel::startAppUpdate,
                onInstallPendingUpdate = viewModel::installPendingUpdate,
                onAttachUri = viewModel::attachFromUri,
                onRemovePendingAttachment = viewModel::removePendingAttachment,
                onAcceptFileAccess = viewModel::acceptFileAccess,
                onOpenAttachmentExternally = viewModel::openAttachmentExternally
            )
        }
    }

    MandatoryAppUpdateDialog(
        updateState = uiState.appUpdateState,
        isOnline = uiState.isOnline,
        onUpdateClick = viewModel::startAppUpdate,
        onInstallClick = viewModel::installPendingUpdate
    )
}
