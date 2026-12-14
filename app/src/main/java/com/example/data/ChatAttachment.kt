package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

enum class AttachmentKind {
    IMAGE,
    VIDEO,
    AUDIO,
    FILE
}

data class ChatAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String,
    val kind: AttachmentKind,
    val summary: String = "",
    val textExcerpt: String = ""
)

object AttachmentHelper {

    private const val MAX_TEXT_EXCERPT_CHARS = 2400
    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "csv", "json", "xml", "html", "htm",
        "kt", "kts", "java", "py", "js", "ts", "css", "log",
        "yaml", "yml", "ini", "conf", "sql", "sh"
    )

    fun encodeList(attachments: List<ChatAttachment>): String {
        if (attachments.isEmpty()) return "[]"
        val array = JSONArray()
        for (item in attachments) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("displayName", item.displayName)
                put("mimeType", item.mimeType)
                put("sizeBytes", item.sizeBytes)
                put("localPath", item.localPath)
                put("kind", item.kind.name)
                put("summary", item.summary)
                put("textExcerpt", item.textExcerpt)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun decodeList(json: String?): List<ChatAttachment> {
        if (json.isNullOrBlank() || json == "[]") return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val kindName = obj.optString("kind", AttachmentKind.FILE.name)
                    val kind = AttachmentKind.entries.firstOrNull { it.name == kindName }
                        ?: AttachmentKind.FILE
                    add(
                        ChatAttachment(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            displayName = obj.optString("displayName", "Archivo"),
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            localPath = obj.optString("localPath", ""),
                            kind = kind,
                            summary = obj.optString("summary", ""),
                            textExcerpt = obj.optString("textExcerpt", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun importFromUri(
        context: Context,
        uri: Uri,
        preferredKind: AttachmentKind? = null
    ): Result<ChatAttachment> = runCatching {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val resolvedName = queryDisplayName(context, uri)
            ?: uri.lastPathSegment?.substringAfterLast("/")
            ?: "archivo_${System.currentTimeMillis()}"
        val safeName = resolvedName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim()
            .ifEmpty { "archivo_${System.currentTimeMillis()}" }
        val mimeType = context.contentResolver.getType(uri)
            ?: guessMimeTypeFromName(safeName)

        val dir = File(context.filesDir, "chat_attachments").apply {
            if (!exists()) mkdirs()
        }
        val id = UUID.randomUUID().toString()
        val destFile = File(dir, "${id}_$safeName")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error("No se pudo leer el archivo seleccionado.")

        val sizeBytes = destFile.length()
        val detectedKind = when {
            preferredKind == AttachmentKind.IMAGE || mimeType.startsWith("image/") -> AttachmentKind.IMAGE
            mimeType.startsWith("video/") -> AttachmentKind.VIDEO
            mimeType.startsWith("audio/") -> AttachmentKind.AUDIO
            else -> AttachmentKind.FILE
        }

        val summary = buildSummary(destFile, detectedKind, mimeType, sizeBytes)
        val textExcerpt = if (isReadableText(safeName, mimeType)) {
            readTextExcerpt(destFile)
        } else {
            ""
        }

        ChatAttachment(
            id = id,
            displayName = resolvedName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            localPath = destFile.absolutePath,
            kind = detectedKind,
            summary = summary,
            textExcerpt = textExcerpt
        )
    }

    fun buildPromptContext(attachments: List<ChatAttachment>): String {
        if (attachments.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("\n\n[Archivos adjuntos del usuario]\n")
        attachments.forEachIndexed { index, att ->
            sb.append("${index + 1}. ${att.displayName} (${att.summary.ifBlank { formatSize(att.sizeBytes) }}, tipo ${att.mimeType})\n")
            if (att.textExcerpt.isNotBlank()) {
                sb.append("Contenido del archivo:\n\"\"\"\n")
                sb.append(att.textExcerpt)
                sb.append("\n\"\"\"\n")
            }
        }
        return sb.toString()
    }

    fun openExternally(context: Context, attachment: ChatAttachment): Boolean {
        val file = File(attachment.localPath)
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, attachment.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(viewIntent)
            true
        }.getOrDefault(false)
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", maxOf(1.0, kb))
        }
    }

    private fun buildSummary(
        file: File,
        kind: AttachmentKind,
        mimeType: String,
        sizeBytes: Long
    ): String {
        val sizeText = formatSize(sizeBytes)
        return when (kind) {
            AttachmentKind.IMAGE -> {
                val dims = runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) "${opts.outWidth}×${opts.outHeight}" else null
                }.getOrNull()
                if (dims != null) "Imagen · $dims · $sizeText" else "Imagen · $sizeText"
            }
            AttachmentKind.VIDEO -> {
                val duration = extractDurationLabel(file)
                if (duration != null) "Video · $duration · $sizeText" else "Video · $sizeText"
            }
            AttachmentKind.AUDIO -> {
                val duration = extractDurationLabel(file)
                if (duration != null) "Audio · $duration · $sizeText" else "Audio · $sizeText"
            }
            AttachmentKind.FILE -> {
                val ext = file.extension.uppercase(Locale.US).ifBlank {
                    mimeType.substringAfter("/", "Archivo").uppercase(Locale.US)
                }
                "Archivo $ext · $sizeText"
            }
        }
    }

    private fun extractDurationLabel(file: File): String? {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: return@runCatching null
                val totalSec = (ms / 1000L).coerceAtLeast(0L)
                val mins = totalSec / 60L
                val secs = totalSec % 60L
                String.format(Locale.US, "%d:%02d", mins, secs)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    private fun isReadableText(fileName: String, mimeType: String): Boolean {
        val ext = fileName.substringAfterLast(".", "").lowercase(Locale.US)
        return mimeType.startsWith("text/") ||
            mimeType == "application/json" ||
            mimeType == "application/xml" ||
            ext in TEXT_EXTENSIONS
    }

    private fun readTextExcerpt(file: File): String {
        return runCatching {
            val maxReadBytes = 12 * 1024
            val bytes = file.inputStream().use { input ->
                val buf = ByteArray(maxReadBytes)
                val read = input.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            }
            val text = bytes.toString(Charsets.UTF_8).trim()
            if (text.length > MAX_TEXT_EXCERPT_CHARS) {
                text.take(MAX_TEXT_EXCERPT_CHARS) + "\n…"
            } else {
                text
            }
        }.getOrDefault("")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun guessMimeTypeFromName(name: String): String {
        return when (name.substringAfterLast(".", "").lowercase(Locale.US)) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "pdf" -> "application/pdf"
            "txt", "log", "md" -> "text/plain"
            "json" -> "application/json"
            "csv" -> "text/csv"
            else -> "application/octet-stream"
        }
    }
}
