package com.example.data

import com.example.data.gguf.OfflineLlamaEngine
import com.example.data.local.MessageEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed interface AiStreamEvent {
    data class Chunk(val delta: String) : AiStreamEvent
    data class Completed(val fullText: String) : AiStreamEvent
}

interface AiRepository {
    val isLiveOfflineModelLoaded: Boolean
    fun streamReply(
        prompt: String,
        priorMessages: List<MessageEntity>,
        systemPrompt: String
    ): Flow<AiStreamEvent>
    fun stopActiveReply()
}

class HybridOfflineAiRepository(
    private val offlineEngine: OfflineLlamaEngine
) : AiRepository {

    override val isLiveOfflineModelLoaded: Boolean
        get() = offlineEngine.isModelLoaded

    override fun streamReply(
        prompt: String,
        priorMessages: List<MessageEntity>,
        systemPrompt: String
    ): Flow<AiStreamEvent> {
        return if (offlineEngine.isModelLoaded) {
            offlineEngine.streamChat(prompt, priorMessages, systemPrompt)
        } else {
            streamSampleReply(prompt, priorMessages.size)
        }
    }

    override fun stopActiveReply() {
        offlineEngine.stopPrediction()
    }

    private fun streamSampleReply(prompt: String, historyCount: Int): Flow<AiStreamEvent> = flow {
        val sampleBody = buildSampleResponse(prompt, historyCount)
        val tokens = sampleBody.split(Regex("(?<=\\s)"))
        val accumulated = StringBuilder()

        delay(240L)
        for (token in tokens) {
            accumulated.append(token)
            emit(AiStreamEvent.Chunk(token))
            delay(22L)
        }
        emit(AiStreamEvent.Completed(accumulated.toString()))
    }

    private fun buildSampleResponse(prompt: String, historyCount: Int): String {
        val lower = prompt.lowercase()
        return when {
            "gguf" in lower || "sin internet" in lower || "offline" in lower || "model" in lower -> {
                """
                [Sin modelo activo]

                Para usar IA 100 % sin internet en Lumen AI:

                1. Toca **Modelos** en la barra superior o en el botón `+`.
                2. Descarga **Qwen2.5-0.5B-Instruct (491 MB)**.
                3. Al completarse al 100 %, el modelo se activará para chatear sin conexión.
                """.trimIndent()
            }
            "notific" in lower || "push" in lower || "recordatorio" in lower -> {
                """
                [Sin modelo activo]

                Lumen AI incluye notificaciones push para mantenerte al día. Puedes probar una notificación inmediata o programar un recordatorio desde el menú `+` o en **Perfil y notificaciones**.
                """.trimIndent()
            }
            "hola" in lower || "buen" in lower -> {
                """
                [Sin modelo activo]

                ¡Hola! Soy **Lumen AI**. Actualmente no hay ningún modelo cargado en memoria (${historyCount + 1} mensajes en este chat).

                Toca **Modelos** arriba para descargar **Qwen2.5-0.5B-Instruct (491 MB)** y chatear sin internet.
                """.trimIndent()
            }
            else -> {
                """
                [Sin modelo activo]

                Recibí tu mensaje: "${prompt.take(90)}${if (prompt.length > 90) "…" else ""}"

                Abre **Modelos** en la parte superior y descarga un modelo disponible para chatear sin internet.
                """.trimIndent()
            }
        }
    }
}
