package com.example.data

import com.example.model.FileCategory
import com.example.model.VaultFile
import com.example.model.VaultFolder
import com.google.firebase.Timestamp
import java.util.Date

object DemoDataProvider {
    fun defaultFolders(userId: String): List<VaultFolder> {
        val now = Timestamp.now()
        return listOf(
            VaultFolder(
                id = "demo_folder_specs",
                userId = userId,
                name = "Engineering Specs",
                colorHex = "#2563EB",
                createdAt = now,
                updatedAt = now
            ),
            VaultFolder(
                id = "demo_folder_media",
                userId = userId,
                name = "Brand & Media",
                colorHex = "#0EA5E9",
                createdAt = now,
                updatedAt = now
            ),
            VaultFolder(
                id = "demo_folder_releases",
                userId = userId,
                name = "Releases",
                colorHex = "#10B981",
                createdAt = now,
                updatedAt = now
            )
        )
    }

    fun defaultFiles(userId: String): List<VaultFile> {
        val nowMs = System.currentTimeMillis()
        fun ts(hoursAgo: Long) = Timestamp(Date(nowMs - hoursAgo * 3_600_000L))

        return listOf(
            VaultFile(
                id = "demo_file_arch",
                userId = userId,
                name = "system-architecture-v2.png",
                size = 1_489_240L,
                mimeType = "image/png",
                category = FileCategory.IMAGES.name,
                folderId = "demo_folder_specs",
                tags = listOf("architecture", "diagram"),
                starred = true,
                trashed = false,
                telegramFileId = "AgACAgIAAxkBAAIBZWdemoArch01",
                telegramMessageId = 1042L,
                note = "Updated ingestion pipeline and edge gateway diagram.",
                demoPreviewKey = "arch_diagram",
                createdAt = ts(2),
                updatedAt = ts(1)
            ),
            VaultFile(
                id = "demo_file_workspace",
                userId = userId,
                name = "studio-desk-setup.jpg",
                size = 2_978_412L,
                mimeType = "image/jpeg",
                category = FileCategory.IMAGES.name,
                folderId = "demo_folder_media",
                tags = listOf("workspace", "editorial"),
                starred = false,
                trashed = false,
                telegramFileId = "AgACAgIAAxkBAAIBZWdemoDesk02",
                telegramMessageId = 1045L,
                note = "Hero shot for Q4 press kit.",
                demoPreviewKey = "workspace_photo",
                createdAt = ts(6),
                updatedAt = ts(5)
            ),
            VaultFile(
                id = "demo_file_protocol",
                userId = userId,
                name = "televault-protocol.md",
                size = 18_842L,
                mimeType = "text/markdown",
                category = FileCategory.DOCUMENTS.name,
                folderId = "demo_folder_specs",
                tags = listOf("spec", "protocol"),
                starred = true,
                trashed = false,
                telegramFileId = "BQACAgIAAxkBAAIBZWdemoProto03",
                telegramMessageId = 1048L,
                note = "Chunking & Bot API proxy spec for large archives.",
                demoPreviewKey = "protocol_md",
                createdAt = ts(12),
                updatedAt = ts(8)
            ),
            VaultFile(
                id = "demo_file_client",
                userId = userId,
                name = "storage-client.kt",
                size = 9_420L,
                mimeType = "text/x-kotlin",
                category = FileCategory.DOCUMENTS.name,
                folderId = "demo_folder_specs",
                tags = listOf("kotlin", "api"),
                starred = false,
                trashed = false,
                telegramFileId = "BQACAgIAAxkBAAIBZWdemoClient04",
                telegramMessageId = 1051L,
                note = "Multipart streaming wrapper for Telegram sendDocument.",
                demoPreviewKey = "client_kt",
                createdAt = ts(24),
                updatedAt = ts(20)
            ),
            VaultFile(
                id = "demo_file_roadmap",
                userId = userId,
                name = "q4-product-roadmap.pdf",
                size = 1_942_110L,
                mimeType = "application/pdf",
                category = FileCategory.DOCUMENTS.name,
                folderId = "demo_folder_specs",
                tags = listOf("roadmap", "pdf"),
                starred = true,
                trashed = false,
                telegramFileId = "BQACAgIAAxkBAAIBZWdemoPdf05",
                telegramMessageId = 1056L,
                note = "Milestone schedule and Local Bot API Server rollout.",
                demoPreviewKey = "roadmap_pdf",
                createdAt = ts(36),
                updatedAt = ts(30)
            ),
            VaultFile(
                id = "demo_file_audio",
                userId = userId,
                name = "ambient-focus-loop.mp3",
                size = 4_320_512L,
                mimeType = "audio/mpeg",
                category = FileCategory.AUDIO.name,
                folderId = "demo_folder_media",
                tags = listOf("audio", "ambient"),
                starred = false,
                trashed = false,
                telegramFileId = "CQACAgIAAxkBAAIBZWdemoAudio06",
                telegramMessageId = 1061L,
                note = "Background soundbed for onboarding walkthrough.",
                demoPreviewKey = "ambient_audio",
                createdAt = ts(48),
                updatedAt = ts(44)
            ),
            VaultFile(
                id = "demo_file_video",
                userId = userId,
                name = "product-launch-teaser.mp4",
                size = 15_309_824L,
                mimeType = "video/mp4",
                category = FileCategory.VIDEOS.name,
                folderId = "demo_folder_media",
                tags = listOf("launch", "video"),
                starred = false,
                trashed = false,
                telegramFileId = "BAACAgIAAxkBAAIBZWdemoVideo07",
                telegramMessageId = 1069L,
                note = "1080p 60fps cut exported for social preview.",
                demoPreviewKey = "launch_video",
                createdAt = ts(72),
                updatedAt = ts(68)
            ),
            VaultFile(
                id = "demo_file_archive",
                userId = userId,
                name = "televault-release-v1.4.zip",
                size = 30_291_456L,
                mimeType = "application/zip",
                category = FileCategory.ARCHIVES.name,
                folderId = "demo_folder_releases",
                tags = listOf("release", "backup"),
                starred = false,
                trashed = false,
                telegramFileId = "BQACAgIAAxkBAAIBZWdemoZip08",
                telegramMessageId = 1077L,
                note = "Signed release artifacts + checksum manifest.",
                demoPreviewKey = "release_zip",
                createdAt = ts(96),
                updatedAt = ts(90)
            )
        )
    }

    fun getDemoTextContent(demoPreviewKey: String?): String = when (demoPreviewKey) {
        "protocol_md" -> """
            # TeleVault Storage Protocol v2.0

            ## 1. Index & Metadata Layer
            Telegram channels store immutable binary blobs (`sendDocument`) keyed by
            `file_id` and `message_id`. Virtual folders, tags, stars, and notes are
            indexed in Firebase Firestore under `/users/{uid}/files`.

            ## 2. Standard vs Local Bot API Limits
            - **Cloud Bot API (`https://api.telegram.org`)**: 50 MB upload / 20 MB download
            - **Self-Hosted Local Bot API Server**: Up to **2,000 MB (2 GB)** per file

            ## 3. Consistency Rules
            - Deleting a file permanently removes both the Telegram channel message
              (`deleteMessage`) and its Firestore metadata entry.
            - Soft deletes set `trashed = true` without touching the remote message.
        """.trimIndent()

        "client_kt" -> """
            package com.televault.network

            import okhttp3.MediaType.Companion.toMediaType
            import okhttp3.MultipartBody
            import okhttp3.OkHttpClient
            import okhttp3.Request

            class TelegramStorageClient(
                private val http: OkHttpClient,
                private val baseUrl: String
            ) {
                suspend fun sendDocument(
                    token: String,
                    chatId: String,
                    filename: String,
                    mime: String,
                    bytes: ByteArray
                ): TelegramUploadResult {
                    val body = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("chat_id", chatId)
                        .addFormDataPart(
                            "document",
                            filename,
                            bytes.toRequestBody(mime.toMediaType())
                        )
                        .build()

                    val req = Request.Builder()
                        .url("${'$'}baseUrl/bot${'$'}token/sendDocument")
                        .post(body)
                        .build()
                    // Executes and parses file_id + message_id
                    return execute(req)
                }
            }
        """.trimIndent()

        "release_zip" -> """
            Archive: televault-release-v1.4.zip
            Compression: Deflate (68.4% ratio)
            ─────────────────────────────────────────────
            Length      Method    Size    Name
            ─────────────────────────────────────────────
            18,412,000  Deflate   6.2 MB  televault-core.jar
             8,940,120  Deflate   3.1 MB  native-codecs.so
             2,810,440  Deflate   1.1 MB  assets/icons.pak
               128,896  Deflate   42 KB   SHA256SUMS.asc
            ─────────────────────────────────────────────
            30,291,456            10.4 MB  4 files
        """.trimIndent()

        else -> "Preview content unavailable for this demo item."
    }

    fun getDemoPdfPages(): List<Pair<String, String>> = listOf(
        "Page 1 of 3 — Executive Summary" to
            "Q4 TeleVault Roadmap\n\n• Seamless Firestore metadata sync with local offline fallback.\n• Native Local Bot API Server support (up to 2 GB files).\n• Zero-knowledge folder organization & custom tagging.",
        "Page 2 of 3 — Throughput Benchmarks" to
            "Upload Benchmarks (100 Mbps Fiber)\n\n• 12 MB PDF Document: 1.4s via sendDocument\n• 45 MB Video Asset: 4.9s via sendDocument\n• 1.2 GB Archive (Local Bot API): 1m 48s",
        "Page 3 of 3 — Security & Access" to
            "Zero-Trust Storage Controls\n\n1. Bot tokens remain strictly in encrypted local preferences.\n2. Firestore rules enforce per-UID isolation.\n3. Trash retains Telegram blobs until permanent purge."
    )
}
