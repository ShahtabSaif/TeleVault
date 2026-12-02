package com.example.util

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.DemoDataProvider
import com.example.model.VaultFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class UriFileMetadata(
    val name: String,
    val size: Long,
    val mimeType: String
)

object UriFileStager {

    suspend fun resolveMetadata(contentResolver: ContentResolver, uri: Uri): UriFileMetadata =
        withContext(Dispatchers.IO) {
            var name = "file_${System.currentTimeMillis()}"
            var size = 0L
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
            val mimeType = contentResolver.getType(uri) ?: "application/octet-stream"
            UriFileMetadata(name = name, size = size, mimeType = mimeType)
        }

    suspend fun stageToTempFile(
        contentResolver: ContentResolver,
        uri: Uri,
        cacheDir: File,
        safeFileName: String,
        expectedSize: Long,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val uploadDir = File(cacheDir, "td_upload").apply { mkdirs() }
        val stagedFile = File(uploadDir, "${System.currentTimeMillis()}_$safeFileName")
        val input = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected file stream.")
        input.use { stream ->
            stagedFile.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var totalCopied = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    totalCopied += read
                    if (expectedSize > 0L) {
                        onProgress((totalCopied.toFloat() / expectedSize.toFloat()).coerceIn(0f, 1f))
                    }
                }
                out.flush()
            }
        }
        stagedFile
    }

    fun buildDemoDownloadBytes(file: VaultFile): ByteArray {
        val text = DemoDataProvider.getDemoTextContent(file.demoPreviewKey)
        return if (file.demoPreviewKey in listOf("protocol_md", "client_kt", "release_zip")) {
            text.toByteArray()
        } else {
            "TeleVault Demo Export\nFile: ${file.name}\nMIME: ${file.mimeType}\nSize: ${file.size} bytes\nTelegram Message ID: ${file.telegramMessageId}\n".toByteArray()
        }
    }
}
