package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import com.example.data.AiStreamEvent
import com.example.data.AttachmentHelper
import com.example.data.AttachmentKind
import com.example.data.ChatAttachment
import com.example.data.ChatRepository
import com.example.data.DeviceAccount
import com.example.data.DeviceAccountManager
import com.example.data.HybridOfflineAiRepository
import com.example.data.InternalKnowledgeBase
import com.example.data.OnlineKnowledgeResult
import com.example.data.OnlineKnowledgeService
import com.example.data.gguf.CuratedGgufPreset
import com.example.data.gguf.GgufDownloadService
import com.example.data.gguf.GgufDownloadState
import com.example.data.gguf.GgufEngineState
import com.example.data.gguf.GgufModelManager
import com.example.data.gguf.LocalGgufModel
import com.example.data.gguf.OfflineLlamaEngine
import com.example.ui.components.CodePreviewRequest
import com.example.data.local.ConversationEntity
import com.example.data.local.LumenDatabase
import com.example.data.local.MessageEntity
import com.example.notifications.LumenNotificationHelper
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateState
import com.example.update.InstallLaunchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InAppPushBanner(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val message: String
)

data class LumenUiState(
    val isInitialized: Boolean = false,
    val account: DeviceAccount? = null,
    val conversations: List<ConversationEntity> = emptyList(),
    val activeConversationId: String? = null,
    val messages: List<MessageEntity> = emptyList(),
    val searchQuery: String = "",
    val composerText: String = "",
    val isGenerating: Boolean = false,
    val streamingMessageId: String? = null,
    val pendingAttachments: List<ChatAttachment> = emptyList(),
    val hasAcceptedFileAccess: Boolean = false,
    val totalConversationsCount: Int = 0,
    val totalMessagesCount: Int = 0,
    val hasNotificationPermission: Boolean = false,
    val pushBanner: InAppPushBanner? = null,
    val installedGgufModels: List<LocalGgufModel> = emptyList(),
    val partialGgufBytes: Map<String, Long> = emptyMap(),
    val curatedPresets: List<CuratedGgufPreset> = emptyList(),
    val ggufDownloadState: GgufDownloadState = GgufDownloadState.Idle,
    val ggufEngineState: GgufEngineState = GgufEngineState.Unloaded,
    val appUpdateState: AppUpdateState = AppUpdateState.Idle,
    val isUpdateRepoConfigured: Boolean = false,
    val isOnline: Boolean = false,
    val expandedCodeBlockKeys: Set<String> = emptySet(),
    val previewingCode: CodePreviewRequest? = null
) {
    val isOfflineModelReady: Boolean
        get() = ggufEngineState is GgufEngineState.Ready

    val isChatUnlocked: Boolean
        get() = true
}

@OptIn(ExperimentalCoroutinesApi::class)
class LumenViewModel(application: Application) : AndroidViewModel(application) {

    private val database = LumenDatabase.getInstance(application)
    private val accountManager = DeviceAccountManager(application)
    private val repository = ChatRepository(database.chatDao(), accountManager)

    private val ggufModelManager = GgufModelManager.getInstance(application)
    private val offlineEngine = OfflineLlamaEngine(application)
    private val aiRepository: AiRepository = HybridOfflineAiRepository(offlineEngine)
    private val appUpdateManager = AppUpdateManager.getInstance(application)

    private val prefs = application.getSharedPreferences("lumen_file_prefs", Context.MODE_PRIVATE)
    private val _activeConversationId = MutableStateFlow<String?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _composerText = MutableStateFlow("")
    private val _isGenerating = MutableStateFlow(false)
    private val _streamingMessageId = MutableStateFlow<String?>(null)
    private val _pendingAttachments = MutableStateFlow<List<ChatAttachment>>(emptyList())
    private val _hasAcceptedFileAccess = MutableStateFlow(
        prefs.getBoolean("accepted_file_access", false)
    )
    private val _hasNotificationPermission = MutableStateFlow(
        LumenNotificationHelper.hasNotificationPermission(application)
    )
    private val _pushBanner = MutableStateFlow<InAppPushBanner?>(null)
    private val _isOnline = MutableStateFlow(checkCurrentlyOnline(application))
    private val _expandedCodeBlockKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _previewingCode = MutableStateFlow<CodePreviewRequest?>(null)

    private var generationJob: Job? = null
    private var bannerJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val accountFlow = repository.accountFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    private val conversationsFlow = accountFlow.flatMapLatest { account ->
        if (account == null) flowOf(emptyList())
        else repository.observeConversations(account.deviceId)
    }

    private val messagesFlow = _activeConversationId.flatMapLatest { conversationId ->
        if (conversationId == null) flowOf(emptyList())
        else repository.observeMessages(conversationId)
    }

    private val countsFlow = accountFlow.flatMapLatest { account ->
        if (account == null) flowOf(0 to 0)
        else combine(
            repository.countConversations(account.deviceId),
            repository.countMessages(account.deviceId)
        ) { convCount, msgCount -> convCount to msgCount }
    }

    private data class ExtraUiExtras(
        val expandedCodeBlockKeys: Set<String>,
        val previewingCode: CodePreviewRequest?
    )

    private val extraUiFlow = combine(
        _expandedCodeBlockKeys,
        _previewingCode
    ) { expandedKeys, previewReq ->
        ExtraUiExtras(
            expandedCodeBlockKeys = expandedKeys,
            previewingCode = previewReq
        )
    }

    val uiState: StateFlow<LumenUiState> = combine(
        accountFlow,
        conversationsFlow,
        _activeConversationId,
        messagesFlow,
        _searchQuery,
        _composerText,
        _isGenerating,
        _streamingMessageId,
        countsFlow,
        _hasNotificationPermission,
        _pushBanner,
        ggufModelManager.installedModels,
        ggufModelManager.partialDownloads,
        ggufModelManager.downloadState,
        offlineEngine.engineState,
        appUpdateManager.updateState,
        _isOnline,
        _pendingAttachments,
        _hasAcceptedFileAccess,
        extraUiFlow
    ) { values ->
        val account = values[0] as DeviceAccount?
        @Suppress("UNCHECKED_CAST")
        val conversations = values[1] as List<ConversationEntity>
        val activeConvId = values[2] as String?
        @Suppress("UNCHECKED_CAST")
        val messages = values[3] as List<MessageEntity>
        val searchQuery = values[4] as String
        val composerText = values[5] as String
        val isGenerating = values[6] as Boolean
        val streamingId = values[7] as String?
        @Suppress("UNCHECKED_CAST")
        val counts = values[8] as Pair<Int, Int>
        val hasNotifPerm = values[9] as Boolean
        val pushBanner = values[10] as InAppPushBanner?
        @Suppress("UNCHECKED_CAST")
        val installedModels = values[11] as List<LocalGgufModel>
        @Suppress("UNCHECKED_CAST")
        val partialBytes = values[12] as Map<String, Long>
        val downloadState = values[13] as GgufDownloadState
        val engineState = values[14] as GgufEngineState
        val appUpdateState = values[15] as AppUpdateState
        val isOnline = values[16] as Boolean
        @Suppress("UNCHECKED_CAST")
        val pendingAttachments = values[17] as List<ChatAttachment>
        val hasAcceptedFileAccess = values[18] as Boolean
        val extras = values[19] as ExtraUiExtras

        val filteredConversations = if (searchQuery.isBlank()) {
            conversations
        } else {
            conversations.filter { it.title.contains(searchQuery, ignoreCase = true) }
        }

        LumenUiState(
            isInitialized = account != null,
            account = account,
            conversations = filteredConversations,
            activeConversationId = activeConvId,
            messages = messages,
            searchQuery = searchQuery,
            composerText = composerText,
            isGenerating = isGenerating,
            streamingMessageId = streamingId,
            pendingAttachments = pendingAttachments,
            hasAcceptedFileAccess = hasAcceptedFileAccess,
            totalConversationsCount = counts.first,
            totalMessagesCount = counts.second,
            hasNotificationPermission = hasNotifPerm,
            pushBanner = pushBanner,
            installedGgufModels = installedModels,
            partialGgufBytes = partialBytes,
            curatedPresets = ggufModelManager.curatedPresets,
            ggufDownloadState = downloadState,
            ggufEngineState = engineState,
            appUpdateState = appUpdateState,
            isUpdateRepoConfigured = appUpdateManager.isRepoConfigured(),
            isOnline = isOnline,
            expandedCodeBlockKeys = extras.expandedCodeBlockKeys,
            previewingCode = extras.previewingCode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LumenUiState(
            curatedPresets = ggufModelManager.curatedPresets,
            isUpdateRepoConfigured = appUpdateManager.isRepoConfigured(),
            isOnline = _isOnline.value,
            hasAcceptedFileAccess = _hasAcceptedFileAccess.value
        )
    )

    init {
        viewModelScope.launch {
            LumenNotificationHelper.ensureChannel(getApplication())
            val account = repository.ensureAccountInitialized()
            refreshNotificationPermission()
            val savedModelName = account.activeGgufFileName
            if (!savedModelName.isNullOrBlank()) {
                val match = ggufModelManager.installedModels.first()
                    .firstOrNull { it.fileName == savedModelName }
                if (match != null) {
                    offlineEngine.loadModel(match)
                }
            }
        }
        viewModelScope.launch {
            ggufModelManager.downloadState.collect { downloadState ->
                if (downloadState is GgufDownloadState.Completed) {
                    val completedModel = downloadState.model
                    if (offlineEngine.activeModel?.fileName != completedModel.fileName &&
                        offlineEngine.engineState.value !is GgufEngineState.Loading
                    ) {
                        activateGgufModel(completedModel)
                        showInAppBanner(
                            title = "Modelo listo para chatear",
                            message = "${completedModel.fileName} se descargó al 100 %. Chat desbloqueado sin internet."
                        )
                    }
                }
            }
        }
        registerNetworkMonitor()
        viewModelScope.launch {
            if (_isOnline.value) {
                appUpdateManager.checkForUpdate(silent = true)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        offlineEngine.release()
    }

    private fun registerNetworkMonitor() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasOffline = !_isOnline.value
                _isOnline.value = true
                if (wasOffline || appUpdateManager.updateState.value is AppUpdateState.Idle ||
                    appUpdateManager.updateState.value is AppUpdateState.UpToDate
                ) {
                    viewModelScope.launch {
                        appUpdateManager.checkForUpdate(silent = true)
                    }
                }
            }

            override fun onLost(network: Network) {
                _isOnline.value = checkCurrentlyOnline(getApplication())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val wasOffline = !_isOnline.value
                _isOnline.value = hasInternet
                if (hasInternet && wasOffline) {
                    viewModelScope.launch {
                        appUpdateManager.checkForUpdate(silent = true)
                    }
                }
            }
        }
        networkCallback = callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }
    }

    private fun checkCurrentlyOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun refreshNotificationPermission() {
        _hasNotificationPermission.value =
            LumenNotificationHelper.hasNotificationPermission(getApplication())
    }

    fun completeWelcome(displayName: String?, notificationsEnabled: Boolean) {
        viewModelScope.launch {
            repository.completeWelcome(displayName, notificationsEnabled)
            refreshNotificationPermission()
            if (notificationsEnabled && LumenNotificationHelper.hasNotificationPermission(getApplication())) {
                val label = displayName?.trim().takeIf { !it.isNullOrEmpty() } ?: "¡Hola!"
                triggerPushNotification(
                    title = "Lumen AI listo",
                    body = "$label, tus conversaciones y avisos ya están configurados."
                )
            }
        }
    }

    fun updateDisplayName(newName: String) {
        viewModelScope.launch {
            repository.updateDisplayName(newName)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationsEnabled(enabled)
        }
    }

    fun setNotifyOnResponseReady(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotifyOnResponseReady(enabled)
        }
    }

    fun reopenWelcome() {
        viewModelScope.launch {
            repository.resetWelcomeForPreview()
        }
    }

    fun onComposerChanged(text: String) {
        _composerText.value = text
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun startNewChat() {
        stopGeneration()
        _activeConversationId.value = null
        _pendingAttachments.value = emptyList()
    }

    fun selectConversation(conversationId: String) {
        stopGeneration()
        _activeConversationId.value = conversationId
        _pendingAttachments.value = emptyList()
    }

    fun acceptFileAccess() {
        _hasAcceptedFileAccess.value = true
        prefs.edit().putBoolean("accepted_file_access", true).apply()
    }

    fun toggleCodeBlockExpanded(blockKey: String) {
        _expandedCodeBlockKeys.value = if (blockKey in _expandedCodeBlockKeys.value) {
            _expandedCodeBlockKeys.value - blockKey
        } else {
            _expandedCodeBlockKeys.value + blockKey
        }
    }

    fun openCodePreview(request: CodePreviewRequest) {
        _previewingCode.value = request
    }

    fun dismissCodePreview() {
        _previewingCode.value = null
    }

    fun attachFromUri(uri: Uri, preferredKind: AttachmentKind? = null) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                AttachmentHelper.importFromUri(getApplication(), uri, preferredKind)
            }
            result.onSuccess { attachment ->
                _pendingAttachments.value = _pendingAttachments.value + attachment
            }.onFailure { err ->
                showInAppBanner(
                    title = "No se pudo adjuntar",
                    message = err.localizedMessage ?: "No se pudo leer el archivo seleccionado."
                )
            }
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.id == attachmentId }
    }

    fun openAttachmentExternally(attachment: ChatAttachment) {
        val opened = AttachmentHelper.openExternally(getApplication(), attachment)
        if (!opened) {
            showInAppBanner(
                title = "No se pudo abrir",
                message = "No hay una aplicación compatible instalada para ver este archivo."
            )
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) {
                stopGeneration()
                _activeConversationId.value = null
            }
            repository.deleteConversation(conversationId)
        }
    }

    fun clearAllConversations() {
        val account = uiState.value.account ?: return
        viewModelScope.launch {
            stopGeneration()
            _activeConversationId.value = null
            repository.deleteAllConversations(account.deviceId)
        }
    }

    fun downloadPresetGguf(preset: CuratedGgufPreset) {
        startDownloadAndActivate(
            url = preset.downloadUrl,
            fileName = preset.fileName,
            displayName = preset.displayName,
            expectedBytes = preset.expectedSizeBytes
        )
    }

    private fun startDownloadAndActivate(
        url: String,
        fileName: String,
        displayName: String,
        expectedBytes: Long
    ) {
        GgufDownloadService.startDownload(
            context = getApplication(),
            url = url,
            fileName = fileName,
            displayName = displayName,
            expectedBytes = expectedBytes
        )
    }

    fun cancelGgufDownload() {
        GgufDownloadService.cancelDownload(getApplication())
    }

    fun activateGgufModel(model: LocalGgufModel) {
        viewModelScope.launch {
            repository.setActiveGgufFileName(model.fileName)
            offlineEngine.loadModel(model)
        }
    }

    fun unloadActiveModel() {
        viewModelScope.launch {
            stopGeneration()
            offlineEngine.unloadModel()
            repository.setActiveGgufFileName(null)
        }
    }

    fun deleteGgufModel(model: LocalGgufModel) {
        viewModelScope.launch {
            if (offlineEngine.activeModel?.fileName == model.fileName) {
                stopGeneration()
                offlineEngine.unloadModel()
                repository.setActiveGgufFileName(null)
            }
            ggufModelManager.deleteModel(model.fileName)
        }
    }

    fun clearDownloadStatus() {
        ggufModelManager.clearDownloadStatus()
    }

    fun sendMessage(overridePrompt: String? = null) {
        val rawPrompt = (overridePrompt ?: _composerText.value).trim()
        val attachmentsToSend = if (overridePrompt == null) _pendingAttachments.value else emptyList()
        if ((rawPrompt.isEmpty() && attachmentsToSend.isEmpty()) || _isGenerating.value) return

        val displayUserText = rawPrompt.ifEmpty {
            "Adjunté: ${attachmentsToSend.joinToString(", ") { it.displayName }}"
        }
        val promptForLlm = buildString {
            append(displayUserText)
            append(AttachmentHelper.buildPromptContext(attachmentsToSend))
        }

        val canUseOnlineSilently = _isOnline.value
        val hasLocalModel = aiRepository.isLiveOfflineModelLoaded

        val account = uiState.value.account ?: return
        if (overridePrompt == null) {
            _composerText.value = ""
            _pendingAttachments.value = emptyList()
        }

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            var assistantMsgId: String? = null
            try {
                val existingConvId = _activeConversationId.value
                val conversationId = if (existingConvId == null) {
                    val created = repository.createConversation(account.deviceId, displayUserText)
                    _activeConversationId.value = created.id
                    created.id
                } else {
                    val existing = uiState.value.conversations.firstOrNull { it.id == existingConvId }
                    if (existing != null) {
                        repository.touchConversation(existing)
                    }
                    existingConvId
                }

                val priorMessages = uiState.value.messages
                repository.addMessage(
                    conversationId = conversationId,
                    role = "user",
                    content = displayUserText,
                    attachments = attachmentsToSend,
                    isSampleNotice = false
                )

                val assistantMsg = repository.addMessage(
                    conversationId = conversationId,
                    role = "assistant",
                    content = "",
                    isSampleNotice = false
                )
                assistantMsgId = assistantMsg.id
                _streamingMessageId.value = assistantMsg.id

                val internalAnswer = InternalKnowledgeBase.generateSmartAnswer(
                    rawPrompt = displayUserText,
                    priorMessages = priorMessages,
                    attachments = attachmentsToSend
                )
                val shouldFetchOnline = canUseOnlineSilently &&
                    shouldFetchOnlineContext(displayUserText, hasLocalModel, internalAnswer.matchedTopicTitle)

                var onlineResult: OnlineKnowledgeResult? = null
                if (shouldFetchOnline) {
                    onlineResult = OnlineKnowledgeService.searchWikipedia(displayUserText)
                }

                if (!hasLocalModel) {
                    val finalText = when {
                        internalAnswer.matchedTopicTitle in setOf("Cálculo", "Programación", "Seguimiento", "Archivos adjuntos") -> {
                            internalAnswer.responseText
                        }
                        onlineResult != null && onlineResult.articles.isNotEmpty() -> {
                            val onlineBody = OnlineKnowledgeService.formatDirectOnlineAnswer(
                                userQuestion = displayUserText,
                                result = onlineResult
                            )
                            val internalEntry = InternalKnowledgeBase.findBestEntry(displayUserText)
                            if (internalEntry != null) {
                                "$onlineBody\n\n**En resumen:**\n" +
                                    internalEntry.keyPoints.joinToString("\n") { "- $it" }
                            } else {
                                onlineBody
                            }
                        }
                        else -> internalAnswer.responseText
                    }

                    // Stream cleanly token-by-token so the chat feels fluid and responsive
                    val tokens = finalText.split(Regex("(?<=\\s)"))
                    val streamed = StringBuilder()
                    delay(120L)
                    for (token in tokens) {
                        streamed.append(token)
                        repository.updateMessageContent(assistantMsg.id, streamed.toString())
                        delay(11L)
                    }
                    repository.updateMessageContent(assistantMsg.id, finalText)
                    notifyIfEnabled(account, finalText)
                    return@launch
                }

                val enrichedPrompt = buildString {
                    append(promptForLlm)
                    val internalContext = InternalKnowledgeBase.buildPromptContext(displayUserText)
                    if (internalContext.isNotBlank()) {
                        append(internalContext)
                    }
                    if (onlineResult != null && onlineResult.articles.isNotEmpty()) {
                        append(OnlineKnowledgeService.buildPromptContext(onlineResult))
                    }
                }

                val buffer = StringBuilder()
                var completedText: String? = null
                aiRepository.streamReply(
                    prompt = enrichedPrompt,
                    priorMessages = priorMessages,
                    systemPrompt = DeviceAccount.DEFAULT_SYSTEM_PROMPT
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Chunk -> {
                            buffer.append(event.delta)
                            repository.updateMessageContent(assistantMsg.id, buffer.toString())
                        }
                        is AiStreamEvent.Completed -> {
                            completedText = event.fullText
                        }
                    }
                }

                val baseFinal = (completedText ?: buffer.toString()).trim().ifEmpty { "Listo." }
                repository.updateMessageContent(assistantMsg.id, baseFinal)
                notifyIfEnabled(account, baseFinal)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val id = assistantMsgId
                if (id != null) {
                    repository.updateMessageContent(
                        id,
                        "No se pudo generar la respuesta: ${e.localizedMessage ?: "error inesperado"}."
                    )
                }
            } finally {
                _isGenerating.value = false
                _streamingMessageId.value = null
            }
        }
    }

    private fun shouldFetchOnlineContext(
        prompt: String,
        hasLocalModel: Boolean,
        matchedCategory: String?
    ): Boolean {
        if (matchedCategory in setOf("Cálculo", "Programación", "Seguimiento", "Archivos adjuntos")) {
            return false
        }
        val lower = prompt.trim().lowercase()
        val trivialGreetings = setOf(
            "hola", "hola!", "buenas", "buenos días", "buenos dias", "gracias",
            "ok", "vale", "adiós", "adios", "quién eres", "quien eres"
        )
        if (lower in trivialGreetings) return false
        val pureCodeCreation = (lower.contains("código") || lower.contains("codigo") ||
            lower.contains("escribe un programa") || lower.contains("crea una tarjeta") ||
            lower.contains("cuadrado animado")) &&
            !lower.contains("qué es") && !lower.contains("que es") && !lower.contains("historia")
        if (pureCodeCreation) return false
        return !hasLocalModel || lower.length >= 6
    }

    private fun notifyIfEnabled(account: DeviceAccount, responseText: String) {
        val currentAccount = uiState.value.account ?: account
        if (currentAccount.notificationsEnabled && currentAccount.notifyOnResponseReady) {
            val preview = responseText
                .replace("[Respuesta de muestra · Sin modelo GGUF activo]", "")
                .trim()
                .take(90)
            if (preview.isNotEmpty()) {
                LumenNotificationHelper.showNotification(
                    context = getApplication(),
                    title = "Lumen AI respondió",
                    body = preview
                )
            }
        }
    }

    fun regenerateLastResponse() {
        if (_isGenerating.value) return
        val lastUserMessage = uiState.value.messages.lastOrNull { it.role == "user" } ?: return
        sendMessage(overridePrompt = lastUserMessage.content)
    }

    fun stopGeneration() {
        aiRepository.stopActiveReply()
        generationJob?.cancel()
        generationJob = null
        _isGenerating.value = false
        _streamingMessageId.value = null
    }

    fun triggerPushNotification(title: String, body: String) {
        val sentSystem = LumenNotificationHelper.showNotification(getApplication(), title, body)
        showInAppBanner(
            title = title,
            message = if (sentSystem) body else "$body (Activa el permiso para verla en la barra de estado)"
        )
    }

    fun schedulePushNotification(title: String, body: String, delaySeconds: Int = 10) {
        LumenNotificationHelper.scheduleReminderNotification(
            context = getApplication(),
            title = title,
            body = body,
            delaySeconds = delaySeconds
        )
        showInAppBanner(
            title = "Recordatorio programado",
            message = "Recibirás una notificación push en $delaySeconds segundos."
        )
    }

    fun dismissBanner() {
        bannerJob?.cancel()
        _pushBanner.value = null
    }

    fun checkForAppUpdate() {
        viewModelScope.launch {
            appUpdateManager.checkForUpdate(silent = false)
            when (val st = appUpdateManager.updateState.value) {
                is AppUpdateState.UpToDate -> showInAppBanner(
                    title = "Lumen AI al día",
                    message = "Ya tienes la última versión disponible."
                )
                is AppUpdateState.NotConfigured -> showInAppBanner(
                    title = "Actualizaciones",
                    message = st.message
                )
                is AppUpdateState.Error -> showInAppBanner(
                    title = "No se pudo verificar",
                    message = st.message
                )
                else -> Unit
            }
        }
    }

    fun startAppUpdate() {
        val release = when (val st = appUpdateManager.updateState.value) {
            is AppUpdateState.Available -> st.release
            is AppUpdateState.Error -> st.retryRelease
            else -> null
        } ?: return
        viewModelScope.launch {
            val apkFile = appUpdateManager.downloadAndPrepareUpdate(release)
            if (apkFile != null) {
                installPendingUpdate()
            }
        }
    }

    fun installPendingUpdate() {
        val ready = appUpdateManager.updateState.value as? AppUpdateState.ReadyToInstall ?: return
        when (appUpdateManager.launchApkInstaller(ready.apkFile)) {
            InstallLaunchResult.Launched -> Unit
            InstallLaunchResult.NeedsUnknownSourcesPermission -> showInAppBanner(
                title = "Permiso necesario",
                message = "Activa 'Permitir desde esta fuente' una vez para completar la actualización."
            )
            InstallLaunchResult.Failed -> showInAppBanner(
                title = "No se pudo instalar",
                message = "Toca 'Instalar actualización' para reintentar abrir el instalador."
            )
        }
    }

    fun onAppResumed() {
        val onlineNow = checkCurrentlyOnline(getApplication())
        _isOnline.value = onlineNow
        val ready = appUpdateManager.updateState.value as? AppUpdateState.ReadyToInstall
        if (ready != null && appUpdateManager.canRequestPackageInstalls()) {
            appUpdateManager.launchApkInstaller(ready.apkFile)
        } else if (onlineNow && (appUpdateManager.updateState.value is AppUpdateState.Idle ||
                appUpdateManager.updateState.value is AppUpdateState.UpToDate)
        ) {
            viewModelScope.launch {
                appUpdateManager.checkForUpdate(silent = true)
            }
        }
    }

    private fun showInAppBanner(title: String, message: String) {
        bannerJob?.cancel()
        _pushBanner.value = InAppPushBanner(title = title, message = message)
        bannerJob = viewModelScope.launch {
            delay(3800L)
            _pushBanner.value = null
        }
    }
}
