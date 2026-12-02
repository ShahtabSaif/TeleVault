package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class FileCategory(val label: String) {
    DOCUMENTS("Documents"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    ARCHIVES("Archives");

    companion object {
        fun fromRaw(raw: String?): FileCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DOCUMENTS

        fun inferFrom(fileName: String, mimeType: String): FileCategory {
            val lowerName = fileName.lowercase()
            val lowerMime = mimeType.lowercase()
            return when {
                lowerMime.startsWith("image/") ||
                    lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
                    lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp") ||
                    lowerName.endsWith(".gif") || lowerName.endsWith(".svg") -> IMAGES
                lowerMime.startsWith("video/") ||
                    lowerName.endsWith(".mp4") || lowerName.endsWith(".mov") ||
                    lowerName.endsWith(".mkv") || lowerName.endsWith(".webm") -> VIDEOS
                lowerMime.startsWith("audio/") ||
                    lowerName.endsWith(".mp3") || lowerName.endsWith(".wav") ||
                    lowerName.endsWith(".flac") || lowerName.endsWith(".ogg") ||
                    lowerName.endsWith(".m4a") -> AUDIO
                lowerMime.contains("zip") || lowerMime.contains("tar") ||
                    lowerMime.contains("rar") || lowerMime.contains("7z") ||
                    lowerMime.contains("gzip") ||
                    lowerName.endsWith(".zip") || lowerName.endsWith(".tar") ||
                    lowerName.endsWith(".gz") || lowerName.endsWith(".7z") ||
                    lowerName.endsWith(".rar") -> ARCHIVES
                else -> DOCUMENTS
            }
        }
    }
}

sealed interface NavSection {
    data object Home : NavSection
    data object AllFiles : NavSection
    data object Recent : NavSection
    data object Starred : NavSection
    data object Trash : NavSection
    data class Folder(val folderId: String) : NavSection
    data class Category(val category: FileCategory) : NavSection
}

enum class ViewMode { GRID, LIST }

enum class SortField(val label: String) {
    DATE_ADDED("Date Added"),
    NAME("Name"),
    FILE_SIZE("File Size")
}

@Keep
@IgnoreExtraProperties
data class VaultFolder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorHex: String = "#3B82F6",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VaultFile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val size: Long = 0L,
    val mimeType: String = "application/octet-stream",
    val category: String = FileCategory.DOCUMENTS.name,
    val folderId: String? = null,
    val tags: List<String> = emptyList(),
    val starred: Boolean = false,
    val trashed: Boolean = false,
    val telegramFileId: String = "",
    val telegramMessageId: Long = 0L,
    val note: String = "",
    val demoPreviewKey: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun fileCategory(): FileCategory = FileCategory.fromRaw(category)
}

data class TelegramAccountConfig(
    val apiId: String = "",
    val apiHash: String = "",
    val phoneNumber: String = "",
    val username: String = "",
    val displayName: String = "",
    val isSessionAuthorized: Boolean = false,
    val demoMode: Boolean = true,
    val darkTheme: Boolean = false
) {
    val accountLabel: String
        get() = when {
            username.isNotBlank() -> "@${username.removePrefix("@")}"
            phoneNumber.isNotBlank() -> formatPhoneDisplay(phoneNumber)
            displayName.isNotBlank() -> displayName
            else -> "Saved Messages"
        }

    companion object {
        const val MAX_UPLOAD_BYTES = 2000L * 1024L * 1024L

        private fun formatPhoneDisplay(raw: String): String {
            val cleaned = raw.trim()
            return if (cleaned.startsWith("+")) cleaned else "+$cleaned"
        }
    }
}

sealed interface TelegramAuthStep {
    data object Idle : TelegramAuthStep
    data object Connecting : TelegramAuthStep
    data object WaitPhoneNumber : TelegramAuthStep
    data class WaitCode(val phoneNumber: String, val codeLength: Int = 5) : TelegramAuthStep
    data class WaitPassword(val passwordHint: String) : TelegramAuthStep
    data class Ready(
        val userId: Long,
        val savedMessagesChatId: Long,
        val username: String,
        val phoneNumber: String,
        val displayName: String
    ) : TelegramAuthStep
    data class Error(val message: String, val previousStep: TelegramAuthStep = WaitPhoneNumber) : TelegramAuthStep
}

sealed interface UploadProgressState {
    data object Idle : UploadProgressState
    data class Uploading(val fileName: String, val progress: Float, val statusText: String) : UploadProgressState
    data class Completed(val fileName: String) : UploadProgressState
    data class Failed(val fileName: String, val message: String) : UploadProgressState
}

sealed interface SyncState {
    data object Idle : SyncState
    data object Syncing : SyncState
    data class Success(val syncedCount: Int, val skippedCount: Int) : SyncState
    data class Error(val message: String) : SyncState
}

data class ToastMessage(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val isError: Boolean = false
)
