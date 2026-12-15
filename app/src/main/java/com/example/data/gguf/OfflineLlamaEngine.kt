package com.example.data.gguf

import android.content.Context
import android.util.Log
import com.example.data.AiStreamEvent
import com.example.data.local.MessageEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import org.nehuatl.llamacpp.LlamaHelper

sealed interface GgufEngineState {
    data object Unloaded : GgufEngineState
    data class Loading(val fileName: String) : GgufEngineState
    data class Ready(val model: LocalGgufModel) : GgufEngineState
    data class Error(val message: String) : GgufEngineState
}

class OfflineLlamaEngine(private val context: Context) {

    companion object {
        private const val TAG = "OfflineLlamaEngine"
        private const val CONTEXT_LENGTH = 4096
    }

    private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val llmEvents = MutableSharedFlow<LlamaHelper.LLMEvent>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val llamaHelper: LlamaHelper by lazy {
        LlamaHelper(
            contentResolver = context.contentResolver,
            scope = engineScope,
            sharedFlow = llmEvents
        )
    }

    private val _engineState = MutableStateFlow<GgufEngineState>(GgufEngineState.Unloaded)
    val engineState: StateFlow<GgufEngineState> = _engineState.asStateFlow()

    val isModelLoaded: Boolean
        get() = _engineState.value is GgufEngineState.Ready

    val activeModel: LocalGgufModel?
        get() = (_engineState.value as? GgufEngineState.Ready)?.model

    fun loadModel(model: LocalGgufModel) {
        val current = _engineState.value
        if (current is GgufEngineState.Ready && current.model.absolutePath == model.absolutePath) {
            return
        }
        if (current is GgufEngineState.Loading && current.fileName == model.fileName) {
            return
        }

        _engineState.value = GgufEngineState.Loading(model.fileName)

        engineScope.launch {
            runCatching {
                llamaHelper.release()
            }

            val eventWatcher = launch {
                llmEvents.collect { event ->
                    when (event) {
                        is LlamaHelper.LLMEvent.Loaded -> {
                            _engineState.value = GgufEngineState.Ready(model)
                        }
                        is LlamaHelper.LLMEvent.Error -> {
                            Log.e(TAG, "Error loading GGUF: ${event.message}")
                            _engineState.value = GgufEngineState.Error(event.message)
                        }
                        else -> Unit
                    }
                }
            }

            try {
                llamaHelper.load(
                    path = model.uriString,
                    contextLength = CONTEXT_LENGTH,
                    mmprojPath = null
                ) { ctxId ->
                    if (ctxId > 0L) {
                        _engineState.value = GgufEngineState.Ready(model)
                    } else if (_engineState.value is GgufEngineState.Loading) {
                        _engineState.value = GgufEngineState.Error(
                            "No se pudo inicializar el modelo GGUF (memoria insuficiente o formato no compatible)."
                        )
                    }
                    eventWatcher.cancel()
                }
            } catch (e: Exception) {
                eventWatcher.cancel()
                Log.e(TAG, "Exception loading GGUF model", e)
                _engineState.value = GgufEngineState.Error(
                    e.localizedMessage ?: "Error al cargar el modelo GGUF."
                )
            }
        }
    }

    fun unloadModel() {
        runCatching { llamaHelper.stopPrediction() }
        runCatching { llamaHelper.release() }
        _engineState.value = GgufEngineState.Unloaded
    }

    fun stopPrediction() {
        runCatching { llamaHelper.stopPrediction() }
    }

    fun streamChat(
        userPrompt: String,
        priorMessages: List<MessageEntity>,
        systemPrompt: String
    ): Flow<AiStreamEvent> = callbackFlow {
        val formattedPrompt = buildChatMlPrompt(userPrompt, priorMessages, systemPrompt)
        val accumulated = StringBuilder()

        val collectorJob = launch {
            llmEvents.collect { event ->
                when (event) {
                    is LlamaHelper.LLMEvent.Ongoing -> {
                        val cleaned = sanitizeStopTokens(event.word)
                        if (cleaned.isNotEmpty()) {
                            accumulated.append(cleaned)
                            trySend(AiStreamEvent.Chunk(cleaned))
                        }
                    }
                    is LlamaHelper.LLMEvent.Done -> {
                        val finalClean = sanitizeStopTokens(
                            if (accumulated.isNotEmpty()) accumulated.toString() else event.fullText
                        ).trim()
                        trySend(AiStreamEvent.Completed(finalClean.ifEmpty { "Listo." }))
                        close()
                    }
                    is LlamaHelper.LLMEvent.Error -> {
                        close(IllegalStateException(event.message))
                    }
                    else -> Unit
                }
            }
        }

        try {
            llamaHelper.predict(
                prompt = formattedPrompt,
                imagePath = null,
                partialCompletion = true
            )
        } catch (e: Exception) {
            collectorJob.cancel()
            close(e)
        }

        awaitClose {
            collectorJob.cancel()
            runCatching { llamaHelper.stopPrediction() }
        }
    }

    fun release() {
        runCatching { llamaHelper.stopPrediction() }
        runCatching { llamaHelper.release() }
        engineScope.cancel()
    }

    private fun buildChatMlPrompt(
        latestUserPrompt: String,
        priorMessages: List<MessageEntity>,
        @Suppress("UNUSED_PARAMETER") systemPrompt: String
    ): String {
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n")
        sb.append(com.example.data.DeviceAccount.DEFAULT_SYSTEM_PROMPT).append("\n")
        sb.append("<|im_end|>\n")

        val recent = priorMessages.takeLast(8)
        for (msg in recent) {
            if (msg.content.isBlank() && msg.attachmentsJson == "[]") continue
            val role = if (msg.role == "user") "user" else "assistant"
            val cleanContent = msg.content.replace("[Respuesta de muestra]", "").trim()
            val attachments = com.example.data.AttachmentHelper.decodeList(msg.attachmentsJson)
            val attContext = com.example.data.AttachmentHelper.buildPromptContext(attachments)
            sb.append("<|im_start|>").append(role).append("\n")
            sb.append(cleanContent)
            if (attContext.isNotBlank()) {
                sb.append(attContext)
            }
            sb.append("\n<|im_end|>\n")
        }

        val lowerPrompt = latestUserPrompt.lowercase()
        val asksForCssOnly = (lowerPrompt.contains("css") || lowerPrompt.contains("estilo")) &&
            !lowerPrompt.contains("html") &&
            !lowerPrompt.contains("página web") &&
            !lowerPrompt.contains("pagina web")

        sb.append("<|im_start|>user\n")
        sb.append(latestUserPrompt.trim())
        if (asksForCssOnly) {
            sb.append("\n\n[Nota: Entrega únicamente un bloque ```css puro, sin <!DOCTYPE html>, sin <html> y sin etiquetas <style>.]")
        }
        sb.append("\n<|im_end|>\n<|im_start|>assistant\n")
        return sb.toString()
    }

    private fun sanitizeStopTokens(text: String): String {
        return text
            .replace("<|im_end|>", "")
            .replace("<|eot_id|>", "")
            .replace("<|end_of_text|>", "")
            .replace("</s>", "")
    }
}
