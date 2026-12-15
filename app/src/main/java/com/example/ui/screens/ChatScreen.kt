package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.data.AttachmentKind
import com.example.data.ChatAttachment
import com.example.data.gguf.CuratedGgufPreset
import com.example.data.gguf.GgufDownloadState
import com.example.data.gguf.LocalGgufModel
import com.example.ui.LumenUiState
import com.example.ui.components.AttachmentViewerDialog
import com.example.ui.components.ChatComposer
import com.example.ui.components.ChatEmptyState
import com.example.ui.components.ChatMessageList
import com.example.ui.components.CodePreviewDialog
import com.example.ui.components.CodePreviewRequest
import com.example.ui.components.DeviceAccountAndNotificationsSheet
import com.example.ui.components.FileAccessConsentDialog
import com.example.ui.components.FloatingPushBanner
import com.example.ui.components.GgufModelsBottomSheet
import com.example.ui.components.LumenDrawerContent
import com.example.ui.components.LumenTopBar
import com.example.ui.components.QuickActionsBottomSheet
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    state: LumenUiState,
    onSearchChanged: (String) -> Unit,
    onComposerChanged: (String) -> Unit,
    onSendMessage: (String?) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerateLast: () -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onClearHistory: () -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleNotifyOnResponse: (Boolean) -> Unit,
    onSendPushNotification: (String, String) -> Unit,
    onSchedulePushNotification: (String, String, Int) -> Unit,
    onPermissionUpdated: () -> Unit,
    onReopenWelcome: () -> Unit,
    onDismissBanner: () -> Unit,
    onDownloadPresetGguf: (CuratedGgufPreset) -> Unit,
    onCancelGgufDownload: () -> Unit,
    onClearDownloadStatus: () -> Unit,
    onActivateGgufModel: (LocalGgufModel) -> Unit,
    onUnloadGgufModel: () -> Unit,
    onDeleteGgufModel: (LocalGgufModel) -> Unit,
    onCheckForUpdate: () -> Unit,
    onStartAppUpdate: () -> Unit,
    onInstallPendingUpdate: () -> Unit,
    onAttachUri: (Uri, AttachmentKind?) -> Unit,
    onRemovePendingAttachment: (String) -> Unit,
    onAcceptFileAccess: () -> Unit,
    onOpenAttachmentExternally: (ChatAttachment) -> Unit,
    onToggleCodeExpanded: (String) -> Unit,
    onOpenCodePreview: (CodePreviewRequest) -> Unit,
    onDismissCodePreview: () -> Unit
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showQuickActions by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var showGgufSheet by rememberSaveable { mutableStateOf(false) }
    var showFileConsentDialog by rememberSaveable { mutableStateOf(false) }
    var viewingAttachment by remember { mutableStateOf<ChatAttachment?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachUri(uri, AttachmentKind.IMAGE)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAttachUri(uri, null)
        }
    }

    BackHandler(
        enabled = drawerState.isOpen ||
            showQuickActions ||
            showAccountSheet ||
            showGgufSheet ||
            showFileConsentDialog ||
            viewingAttachment != null ||
            state.previewingCode != null
    ) {
        when {
            state.previewingCode != null -> onDismissCodePreview()
            viewingAttachment != null -> viewingAttachment = null
            showFileConsentDialog -> showFileConsentDialog = false
            showGgufSheet -> showGgufSheet = false
            showQuickActions -> showQuickActions = false
            showAccountSheet -> showAccountSheet = false
            drawerState.isOpen -> scope.launch { drawerState.close() }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            LumenDrawerContent(
                account = state.account,
                conversations = state.conversations,
                activeConversationId = state.activeConversationId,
                searchQuery = state.searchQuery,
                onSearchChanged = onSearchChanged,
                onNewChat = {
                    onNewChat()
                    scope.launch { drawerState.close() }
                },
                onOpenGgufModels = {
                    scope.launch { drawerState.close() }
                    showGgufSheet = true
                },
                onSelectConversation = { id ->
                    onSelectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onDeleteConversation = onDeleteConversation,
                onOpenAccountSheet = {
                    scope.launch { drawerState.close() }
                    showAccountSheet = true
                }
            )
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    LumenTopBar(
                        engineState = state.ggufEngineState,
                        downloadState = state.ggufDownloadState,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onNewChat = onNewChat,
                        onModeBadgeClick = { showGgufSheet = true }
                    )
                },
                bottomBar = {
                    val downloadingState = state.ggufDownloadState as? GgufDownloadState.Downloading
                    val pausedState = state.ggufDownloadState as? GgufDownloadState.Paused
                    ChatComposer(
                        text = state.composerText,
                        pendingAttachments = state.pendingAttachments,
                        isGenerating = state.isGenerating,
                        isChatUnlocked = state.isChatUnlocked,
                        isDownloading = downloadingState != null,
                        downloadPercent = downloadingState?.percent ?: 0,
                        pausedPercent = pausedState?.percent,
                        onTextChanged = onComposerChanged,
                        onRemoveAttachment = onRemovePendingAttachment,
                        onViewAttachment = { viewingAttachment = it },
                        onSend = { onSendMessage(null) },
                        onStop = onStopGeneration,
                        onQuickActionsClick = { showQuickActions = true },
                        onOpenModels = { showGgufSheet = true }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.messages.isEmpty()) {
                        val resumeTargetPreset = when (val dl = state.ggufDownloadState) {
                            is GgufDownloadState.Paused -> state.curatedPresets.firstOrNull { it.fileName == dl.fileName }
                            else -> state.curatedPresets.firstOrNull { (state.partialGgufBytes[it.fileName] ?: 0L) > 0L }
                        } ?: state.curatedPresets.firstOrNull()

                        ChatEmptyState(
                            accountName = state.account?.displayName,
                            engineState = state.ggufEngineState,
                            downloadState = state.ggufDownloadState,
                            hasInstalledModels = state.installedGgufModels.isNotEmpty(),
                            onOpenGgufSheet = { showGgufSheet = true },
                            onDownloadDefaultModel = {
                                resumeTargetPreset?.let(onDownloadPresetGguf)
                            },
                            onActivateInstalledModel = {
                                state.installedGgufModels.firstOrNull()?.let(onActivateGgufModel)
                            },
                            onCancelDownload = onCancelGgufDownload,
                            onSuggestionClick = { prompt -> onSendMessage(prompt) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        ChatMessageList(
                            messages = state.messages,
                            streamingMessageId = state.streamingMessageId,
                            expandedCodeBlockKeys = state.expandedCodeBlockKeys,
                            onToggleCodeExpanded = onToggleCodeExpanded,
                            onRegenerateLast = onRegenerateLast,
                            onQuickFollowUp = { followUp -> onSendMessage(followUp) },
                            onReusePrompt = { promptText -> onComposerChanged(promptText) },
                            onSendAsNotification = { content ->
                                val snippet = content
                                    .replace("[Respuesta de muestra · Sin modelo GGUF activo]", "")
                                    .trim()
                                    .take(110)
                                onSendPushNotification("Mensaje guardado de Lumen AI", snippet)
                            },
                            onViewAttachment = { viewingAttachment = it },
                            onPreviewCode = onOpenCodePreview,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            FloatingPushBanner(
                banner = state.pushBanner,
                onDismiss = onDismissBanner,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showQuickActions) {
        QuickActionsBottomSheet(
            onDismiss = { showQuickActions = false },
            onPickImages = {
                imagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickFiles = {
                if (state.hasAcceptedFileAccess) {
                    filePickerLauncher.launch(arrayOf("*/*"))
                } else {
                    showFileConsentDialog = true
                }
            }
        )
    }

    if (showFileConsentDialog) {
        FileAccessConsentDialog(
            onAccept = {
                onAcceptFileAccess()
                showFileConsentDialog = false
                filePickerLauncher.launch(arrayOf("*/*"))
            },
            onDismiss = { showFileConsentDialog = false }
        )
    }

    viewingAttachment?.let { selected ->
        AttachmentViewerDialog(
            attachment = selected,
            onOpenExternal = onOpenAttachmentExternally,
            onDismiss = { viewingAttachment = null }
        )
    }

    state.previewingCode?.let { request ->
        CodePreviewDialog(
            request = request,
            onDismiss = onDismissCodePreview
        )
    }

    if (showAccountSheet) {
        DeviceAccountAndNotificationsSheet(
            account = state.account,
            totalConversations = state.totalConversationsCount,
            totalMessages = state.totalMessagesCount,
            hasNotificationPermission = state.hasNotificationPermission,
            appUpdateState = state.appUpdateState,
            isUpdateRepoConfigured = state.isUpdateRepoConfigured,
            onPermissionUpdated = onPermissionUpdated,
            onUpdateDisplayName = onUpdateDisplayName,
            onToggleNotifications = onToggleNotifications,
            onToggleNotifyOnResponse = onToggleNotifyOnResponse,
            onSendTestNotification = {
                onSendPushNotification(
                    "Notificación de prueba",
                    "Los avisos push de Lumen AI están funcionando correctamente."
                )
            },
            onSchedule10sNotification = {
                onSchedulePushNotification(
                    "Aviso programado de Lumen AI",
                    "Notificación push recibida tras 10 segundos.",
                    10
                )
            },
            onCheckForUpdate = onCheckForUpdate,
            onStartAppUpdate = onStartAppUpdate,
            onInstallPendingUpdate = onInstallPendingUpdate,
            onReopenWelcome = onReopenWelcome,
            onClearHistory = onClearHistory,
            onDismiss = { showAccountSheet = false }
        )
    }

    if (showGgufSheet) {
        GgufModelsBottomSheet(
            installedModels = state.installedGgufModels,
            partialBytesMap = state.partialGgufBytes,
            curatedPresets = state.curatedPresets,
            downloadState = state.ggufDownloadState,
            engineState = state.ggufEngineState,
            onDownloadPreset = onDownloadPresetGguf,
            onCancelDownload = onCancelGgufDownload,
            onClearDownloadStatus = onClearDownloadStatus,
            onActivateModel = onActivateGgufModel,
            onUnloadModel = onUnloadGgufModel,
            onDeleteModel = onDeleteGgufModel,
            onDismiss = { showGgufSheet = false }
        )
    }
}
