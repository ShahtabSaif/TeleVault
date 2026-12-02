package com.example.data

import android.content.Context
import android.os.Build
import com.example.model.FileCategory
import com.example.model.TelegramAuthStep
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.AuthorizationStateClosed
import dev.g000sha256.tdl.dto.AuthorizationStateClosing
import dev.g000sha256.tdl.dto.AuthorizationStateLoggingOut
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputDocument
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputMessageDocument
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.UpdateMessageSendFailed
import dev.g000sha256.tdl.dto.UpdateMessageSendSucceeded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

data class SyncedTelegramItem(
    val messageId: Long,
    val remoteFileId: String,
    val name: String,
    val size: Long,
    val mimeType: String,
    val category: FileCategory,
    val caption: String
)

data class SyncScanResult(
    val newItems: List<SyncedTelegramItem>,
    val skippedCount: Int
)

data class UploadedTelegramItem(
    val messageId: Long,
    val remoteFileId: String,
    val resolvedSize: Long
)

class TelegramAccountClient(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tdlibRootDir = File(appContext.filesDir, "tdlib_session")
    private val authStateMutex = Mutex()

    private var client: TdlClient? = null
    private var updatesJob: Job? = null
    private var configuredApiId: Int = 0
    private var configuredApiHash: String = ""
    private var pendingPhoneNumber: String = ""
    private var tdlibParamsSent: Boolean = false

    private val _authStep = MutableStateFlow<TelegramAuthStep>(TelegramAuthStep.Idle)
    val authStep: StateFlow<TelegramAuthStep> = _authStep.asStateFlow()

    fun restoreExistingSession(apiIdStr: String, apiHash: String, phoneNumber: String) {
        val apiId = apiIdStr.trim().toIntOrNull() ?: return
        val cleanHash = apiHash.trim()
        if (apiId <= 0 || cleanHash.isBlank()) return
        val dbDir = File(tdlibRootDir, "db")
        if (!dbDir.exists()) return
        if (client != null && configuredApiId == apiId && configuredApiHash == cleanHash) return

        pendingPhoneNumber = phoneNumber.trim()
        val tdl = ensureClientStarted(apiId, cleanHash)
        scope.launch {
            runCatching {
                val res = withTimeout(AUTH_TIMEOUT_MILLIS) { tdl.getAuthorizationState() }
                if (res is TdlResult.Success) {
                    handleAuthorizationState(tdl, res.result, apiId, cleanHash)
                }
            }
        }
    }

    suspend fun startLogin(apiIdStr: String, apiHash: String, phoneNumber: String) {
        val apiId = apiIdStr.trim().toIntOrNull()
        val cleanHash = apiHash.trim()
        val cleanPhone = phoneNumber.trim()

        if (apiId == null || apiId <= 0) {
            _authStep.value = TelegramAuthStep.Error(
                message = "API ID must be a valid positive number from my.telegram.org.",
                previousStep = TelegramAuthStep.Idle
            )
            return
        }
        if (cleanHash.length < 16) {
            _authStep.value = TelegramAuthStep.Error(
                message = "API Hash looks invalid. Copy it from my.telegram.org.",
                previousStep = TelegramAuthStep.Idle
            )
            return
        }
        if (!cleanPhone.startsWith("+") || cleanPhone.length < 8) {
            _authStep.value = TelegramAuthStep.Error(
                message = "Enter phone number with country code (e.g. +15551234567).",
                previousStep = TelegramAuthStep.Idle
            )
            return
        }

        pendingPhoneNumber = cleanPhone
        _authStep.value = TelegramAuthStep.Idle

        try {
            val tdl = ensureClientStarted(apiId, cleanHash)

            // Sending getAuthorizationState wakes TDLib's client thread immediately so
            // AuthorizationStateWaitTdlibParameters is processed instead of hanging forever.
            withTimeout(AUTH_TIMEOUT_MILLIS) {
                val initialRes = tdl.getAuthorizationState()
                if (initialRes is TdlResult.Success) {
                    handleAuthorizationState(tdl, initialRes.result, apiId, cleanHash)
                } else if (initialRes is TdlResult.Failure) {
                    throw IllegalStateException(
                        initialRes.message ?: "TDLib initialization failed (code ${initialRes.code})."
                    )
                }

                val readyForPhoneOrNext = _authStep.first {
                    it is TelegramAuthStep.WaitPhoneNumber ||
                        it is TelegramAuthStep.WaitCode ||
                        it is TelegramAuthStep.WaitPassword ||
                        it is TelegramAuthStep.Ready ||
                        it is TelegramAuthStep.Error
                }

                if (readyForPhoneOrNext is TelegramAuthStep.WaitPhoneNumber) {
                    val res = tdl.setAuthenticationPhoneNumber(
                        phoneNumber = cleanPhone,
                        settings = null
                    )
                    if (res is TdlResult.Failure) {
                        throw IllegalStateException(
                            res.message ?: "Failed to send verification code (code ${res.code})."
                        )
                    }

                    // Wait for TDLib to confirm WaitCode / WaitPassword / Ready
                    _authStep.first {
                        it is TelegramAuthStep.WaitCode ||
                            it is TelegramAuthStep.WaitPassword ||
                            it is TelegramAuthStep.Ready ||
                            it is TelegramAuthStep.Error
                    }
                }
            }
        } catch (_: TimeoutCancellationException) {
            _authStep.value = TelegramAuthStep.Error(
                message = "Connection to Telegram timed out after 10 seconds. Verify your internet connection, API ID, and API Hash.",
                previousStep = TelegramAuthStep.Idle
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _authStep.value = TelegramAuthStep.Error(
                message = e.message?.ifBlank { null } ?: "Failed to connect to Telegram MTProto.",
                previousStep = TelegramAuthStep.Idle
            )
        } finally {
            if (_authStep.value is TelegramAuthStep.Connecting) {
                _authStep.value = TelegramAuthStep.Idle
            }
        }
    }

    suspend fun verifyCode(code: String) {
        val cleanCode = code.trim()
        val fallbackStep = (_authStep.value as? TelegramAuthStep.Error)?.previousStep
            ?: _authStep.value.takeUnless { it is TelegramAuthStep.Connecting }
            ?: TelegramAuthStep.WaitCode(pendingPhoneNumber)

        if (cleanCode.length < 4) {
            _authStep.value = TelegramAuthStep.Error("Enter the 5-digit verification code.", fallbackStep)
            return
        }
        val activeClient = client ?: run {
            _authStep.value = TelegramAuthStep.Error("Telegram session expired. Please tap Send Code again.", TelegramAuthStep.Idle)
            return
        }

        _authStep.value = fallbackStep

        try {
            withTimeout(AUTH_TIMEOUT_MILLIS) {
                val res = activeClient.checkAuthenticationCode(code = cleanCode)
                if (res is TdlResult.Failure) {
                    throw IllegalStateException(res.message ?: "Invalid verification code (code ${res.code}).")
                }
                _authStep.first {
                    it is TelegramAuthStep.WaitPassword ||
                        it is TelegramAuthStep.Ready ||
                        it is TelegramAuthStep.Error
                }
            }
        } catch (_: TimeoutCancellationException) {
            _authStep.value = TelegramAuthStep.Error(
                message = "Verification timed out after 10 seconds. Please try again.",
                previousStep = fallbackStep
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _authStep.value = TelegramAuthStep.Error(
                message = e.message?.ifBlank { null } ?: "Invalid verification code.",
                previousStep = fallbackStep
            )
        }
    }

    suspend fun verifyPassword(password: String) {
        val fallbackStep = (_authStep.value as? TelegramAuthStep.Error)?.previousStep
            ?: _authStep.value.takeUnless { it is TelegramAuthStep.Connecting }
            ?: TelegramAuthStep.WaitPassword("")

        if (password.isBlank()) {
            _authStep.value = TelegramAuthStep.Error("Enter your 2FA password.", fallbackStep)
            return
        }
        val activeClient = client ?: run {
            _authStep.value = TelegramAuthStep.Error("Telegram session expired. Please start login again.", TelegramAuthStep.Idle)
            return
        }

        _authStep.value = fallbackStep

        try {
            withTimeout(AUTH_TIMEOUT_MILLIS) {
                val res = activeClient.checkAuthenticationPassword(password = password)
                if (res is TdlResult.Failure) {
                    throw IllegalStateException(res.message ?: "Incorrect 2FA password (code ${res.code}).")
                }
                _authStep.first {
                    it is TelegramAuthStep.Ready ||
                        it is TelegramAuthStep.Error
                }
            }
        } catch (_: TimeoutCancellationException) {
            _authStep.value = TelegramAuthStep.Error(
                message = "2FA verification timed out after 10 seconds. Please try again.",
                previousStep = fallbackStep
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _authStep.value = TelegramAuthStep.Error(
                message = e.message?.ifBlank { null } ?: "Incorrect 2FA password.",
                previousStep = fallbackStep
            )
        }
    }

    suspend fun logout() {
        withContext(Dispatchers.IO) {
            runCatching { client?.logOut() }
            updatesJob?.cancel()
            updatesJob = null
            client = null
            configuredApiId = 0
            configuredApiHash = ""
            pendingPhoneNumber = ""
            tdlibParamsSent = false
            tdlibRootDir.deleteRecursively()
            _authStep.value = TelegramAuthStep.Idle
        }
    }

    fun clearErrorToPreviousStep() {
        val current = _authStep.value
        if (current is TelegramAuthStep.Error) {
            _authStep.value = current.previousStep
        }
    }

    private fun ensureClientStarted(apiId: Int, apiHash: String): TdlClient {
        val existing = client
        if (existing != null && configuredApiId == apiId && configuredApiHash == apiHash) {
            return existing
        }
        updatesJob?.cancel()
        client = null
        tdlibParamsSent = false

        configuredApiId = apiId
        configuredApiHash = apiHash
        tdlibRootDir.mkdirs()

        val tdl = TdlClient.create()
        client = tdl

        updatesJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            tdl.authorizationStateUpdates.collect { update ->
                handleAuthorizationState(tdl, update.authorizationState, apiId, apiHash)
            }
        }
        return tdl
    }

    private suspend fun handleAuthorizationState(
        tdl: TdlClient,
        state: AuthorizationState,
        apiId: Int,
        apiHash: String
    ) {
        authStateMutex.withLock {
            when (state) {
                is AuthorizationStateWaitTdlibParameters -> {
                    if (!tdlibParamsSent) {
                        tdlibParamsSent = true
                        val paramsResult = tdl.setTdlibParameters(
                            useTestDc = false,
                            databaseDirectory = File(tdlibRootDir, "db").absolutePath,
                            filesDirectory = File(tdlibRootDir, "files").absolutePath,
                            databaseEncryptionKey = ByteArray(0),
                            useFileDatabase = true,
                            useChatInfoDatabase = true,
                            useMessageDatabase = true,
                            useSecretChats = false,
                            apiId = apiId,
                            apiHash = apiHash,
                            systemLanguageCode = "en",
                            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".take(64).ifBlank { "Android" },
                            systemVersion = Build.VERSION.RELEASE ?: "Android",
                            applicationVersion = "1.0"
                        )
                        if (paramsResult is TdlResult.Failure) {
                            tdlibParamsSent = false
                            _authStep.value = TelegramAuthStep.Error(
                                message = paramsResult.message ?: "Failed to initialize TDLib parameters (code ${paramsResult.code}).",
                                previousStep = TelegramAuthStep.Idle
                            )
                        }
                    }
                }
                is AuthorizationStateWaitPhoneNumber -> {
                    _authStep.value = TelegramAuthStep.WaitPhoneNumber
                }
                is AuthorizationStateWaitCode -> {
                    _authStep.value = TelegramAuthStep.WaitCode(
                        phoneNumber = pendingPhoneNumber
                    )
                }
                is AuthorizationStateWaitPassword -> {
                    _authStep.value = TelegramAuthStep.WaitPassword(
                        passwordHint = state.passwordHint
                    )
                }
                is AuthorizationStateReady -> {
                    resolveReadyIdentity(tdl)
                }
                is AuthorizationStateLoggingOut,
                is AuthorizationStateClosing -> Unit
                is AuthorizationStateClosed -> {
                    tdlibParamsSent = false
                    client = null
                    _authStep.value = TelegramAuthStep.Idle
                }
                else -> Unit
            }
        }
    }

    private suspend fun resolveReadyIdentity(tdl: TdlClient) {
        val meRes = tdl.getMe()
        if (meRes !is TdlResult.Success) {
            _authStep.value = TelegramAuthStep.Error(
                message = (meRes as? TdlResult.Failure)?.message ?: "Failed to load Telegram account profile.",
                previousStep = TelegramAuthStep.Idle
            )
            return
        }
        val me = meRes.result
        val chatRes = tdl.createPrivateChat(userId = me.id, force = false)
        val savedChatId = (chatRes as? TdlResult.Success)?.result?.id ?: me.id
        val username = me.usernames?.editableUsername.orEmpty()
        val displayName = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
        _authStep.value = TelegramAuthStep.Ready(
            userId = me.id,
            savedMessagesChatId = savedChatId,
            username = username,
            phoneNumber = me.phoneNumber.ifBlank { pendingPhoneNumber },
            displayName = displayName
        )
    }

    suspend fun syncSavedMessages(existingMessageIds: Set<Long>): Result<SyncScanResult> =
        withContext(Dispatchers.IO) {
            try {
                val activeClient = requireClient()
                val ready = _authStep.value as? TelegramAuthStep.Ready
                    ?: throw IllegalStateException("Connect your Telegram account first.")

                val collected = mutableListOf<SyncedTelegramItem>()
                val seenIds = HashSet(existingMessageIds)
                var skipped = 0
                var fromMessageId = 0L
                var pages = 0

                while (pages < 5) {
                    val res = activeClient.getChatHistory(
                        chatId = ready.savedMessagesChatId,
                        fromMessageId = fromMessageId,
                        offset = 0,
                        limit = 100,
                        onlyLocal = false
                    )
                    if (res is TdlResult.Failure) {
                        throw IllegalStateException(res.message ?: "Failed to fetch Saved Messages.")
                    }
                    val rawMessages = (res as TdlResult.Success).result.messages
                    val messages = rawMessages.filterNotNull()
                    if (messages.isEmpty()) break

                    for (msg in messages) {
                        val item = extractSyncedItem(msg) ?: continue
                        if (seenIds.add(msg.id)) {
                            collected.add(item)
                        } else {
                            skipped++
                        }
                    }

                    val oldestId = messages.last().id
                    if (oldestId == fromMessageId) break
                    fromMessageId = oldestId
                    pages++
                }

                Result.success(SyncScanResult(newItems = collected, skippedCount = skipped))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun uploadToSavedMessages(
        localFile: File,
        fileName: String,
        caption: String,
        onProgress: (Float) -> Unit
    ): Result<UploadedTelegramItem> = withContext(Dispatchers.IO) {
        try {
            val activeClient = requireClient()
            val ready = _authStep.value as? TelegramAuthStep.Ready
                ?: throw IllegalStateException("Connect your Telegram account first.")

            val finalMsg = coroutineScope {
                val completedDeferred = CompletableDeferred<Message>()
                val earlySucceeded = mutableListOf<UpdateMessageSendSucceeded>()
                val earlyFailed = mutableListOf<UpdateMessageSendFailed>()
                var pendingMessageId: Long? = null
                val lock = Mutex()

                val succeededJob = launch(start = CoroutineStart.UNDISPATCHED) {
                    activeClient.messageSendSucceededUpdates.collect { upd ->
                        if (upd.message.chatId == ready.savedMessagesChatId) {
                            lock.withLock {
                                val targetId = pendingMessageId
                                if (targetId != null && upd.oldMessageId == targetId) {
                                    completedDeferred.complete(upd.message)
                                } else if (targetId == null) {
                                    earlySucceeded.add(upd)
                                }
                            }
                        }
                    }
                }

                val failedJob = launch(start = CoroutineStart.UNDISPATCHED) {
                    activeClient.messageSendFailedUpdates.collect { upd ->
                        if (upd.message.chatId == ready.savedMessagesChatId) {
                            lock.withLock {
                                val targetId = pendingMessageId
                                if (targetId != null && upd.oldMessageId == targetId) {
                                    completedDeferred.completeExceptionally(
                                        IllegalStateException(upd.error.message.ifBlank { "Telegram upload failed." })
                                    )
                                } else if (targetId == null) {
                                    earlyFailed.add(upd)
                                }
                            }
                        }
                    }
                }

                val sendRes = activeClient.sendMessage(
                    chatId = ready.savedMessagesChatId,
                    inputMessageContent = InputMessageDocument(
                        document = InputDocument(
                            document = InputFileLocal(path = localFile.absolutePath),
                            thumbnail = null,
                            disableContentTypeDetection = true
                        ),
                        caption = FormattedText(text = caption, entities = emptyArray())
                    )
                )
                if (sendRes is TdlResult.Failure) {
                    succeededJob.cancel()
                    failedJob.cancel()
                    throw IllegalStateException(sendRes.message ?: "Failed to upload to Saved Messages.")
                }

                val pendingMessage = (sendRes as TdlResult.Success).result
                val docContent = pendingMessage.content as? MessageDocument
                val initialFileId = docContent?.document?.document?.id ?: 0

                val progressJob = if (initialFileId > 0) {
                    launch {
                        activeClient.fileUpdates.collect { update ->
                            val f = update.file
                            if (f.id == initialFileId) {
                                val expected = f.expectedSize.coerceAtLeast(1L)
                                val uploaded = f.remote.uploadedSize.coerceAtLeast(0L)
                                onProgress((uploaded.toFloat() / expected.toFloat()).coerceIn(0f, 0.99f))
                            }
                        }
                    }
                } else {
                    null
                }

                lock.withLock {
                    pendingMessageId = pendingMessage.id
                    val matchedFailure = earlyFailed.firstOrNull { it.oldMessageId == pendingMessage.id }
                    val matchedSuccess = earlySucceeded.firstOrNull { it.oldMessageId == pendingMessage.id }
                    when {
                        matchedFailure != null -> completedDeferred.completeExceptionally(
                            IllegalStateException(matchedFailure.error.message.ifBlank { "Telegram upload failed." })
                        )
                        matchedSuccess != null -> completedDeferred.complete(matchedSuccess.message)
                        pendingMessage.sendingState == null -> completedDeferred.complete(pendingMessage)
                    }
                }

                try {
                    withTimeout(30 * 60_000L) {
                        completedDeferred.await()
                    }
                } finally {
                    progressJob?.cancel()
                    succeededJob.cancel()
                    failedJob.cancel()
                }
            }

            val finalDoc = (finalMsg.content as? MessageDocument)?.document?.document
            val remoteId = finalDoc?.remote?.id.orEmpty().ifBlank { "tdlib_${finalMsg.id}" }
            val resolvedSize = finalDoc?.size?.takeIf { it > 0L } ?: localFile.length()

            onProgress(1f)
            Result.success(
                UploadedTelegramItem(
                    messageId = finalMsg.id,
                    remoteFileId = remoteId,
                    resolvedSize = resolvedSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadFromSavedMessages(
        messageId: Long,
        targetFile: File,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val activeClient = requireClient()
            val ready = _authStep.value as? TelegramAuthStep.Ready
                ?: throw IllegalStateException("Connect your Telegram account first.")

            val msgRes = activeClient.getMessage(
                chatId = ready.savedMessagesChatId,
                messageId = messageId
            )
            if (msgRes is TdlResult.Failure) {
                throw IllegalStateException(msgRes.message ?: "Saved Message #$messageId not found.")
            }
            val msg = (msgRes as TdlResult.Success).result
            val tdFile = extractTdFile(msg)
                ?: throw IllegalStateException("Message #$messageId does not contain downloadable media.")

            if (tdFile.local.isDownloadingCompleted && tdFile.local.path.isNotBlank()) {
                val existing = File(tdFile.local.path)
                if (existing.exists() && existing.length() > 0L) {
                    targetFile.parentFile?.mkdirs()
                    existing.copyTo(targetFile, overwrite = true)
                    onProgress(1f)
                    return@withContext Result.success(targetFile)
                }
            }

            val dlRes = activeClient.downloadFile(
                fileId = tdFile.id,
                priority = 32,
                offset = 0L,
                limit = 0L,
                synchronous = false
            )
            if (dlRes is TdlResult.Failure) {
                throw IllegalStateException(dlRes.message ?: "Failed to start Telegram download.")
            }

            val immediateFile = (dlRes as TdlResult.Success).result
            val completedFile = if (immediateFile.local.isDownloadingCompleted && immediateFile.local.path.isNotBlank()) {
                immediateFile
            } else {
                withTimeout(30 * 60_000L) {
                    activeClient.fileUpdates.first { update ->
                        val f = update.file
                        if (f.id == tdFile.id) {
                            val expected = f.expectedSize.coerceAtLeast(1L)
                            val downloaded = f.local.downloadedSize.coerceAtLeast(0L)
                            onProgress((downloaded.toFloat() / expected.toFloat()).coerceIn(0f, 0.99f))
                            f.local.isDownloadingCompleted && f.local.path.isNotBlank()
                        } else {
                            false
                        }
                    }.file
                }
            }

            val sourceFile = File(completedFile.local.path)
            if (!sourceFile.exists()) {
                throw IllegalStateException("Downloaded file path is unavailable.")
            }
            targetFile.parentFile?.mkdirs()
            sourceFile.copyTo(targetFile, overwrite = true)
            onProgress(1f)
            Result.success(targetFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteFromSavedMessages(messageId: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (messageId <= 0L) return@withContext Result.success(Unit)
                val activeClient = requireClient()
                val ready = _authStep.value as? TelegramAuthStep.Ready
                    ?: throw IllegalStateException("Connect your Telegram account first.")

                val res = activeClient.deleteMessages(
                    chatId = ready.savedMessagesChatId,
                    messageIds = longArrayOf(messageId),
                    revoke = true
                )
                if (res is TdlResult.Failure) {
                    throw IllegalStateException(res.message ?: "Failed to delete message from Saved Messages.")
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun extractSyncedItem(msg: Message): SyncedTelegramItem? {
        return when (val content = msg.content) {
            is MessageDocument -> {
                val doc = content.document
                val name = doc.fileName.ifBlank { "document_${msg.id}" }
                val mime = doc.mimeType.ifBlank { "application/octet-stream" }
                SyncedTelegramItem(
                    messageId = msg.id,
                    remoteFileId = doc.document.remote.id.ifBlank { "tdlib_${msg.id}" },
                    name = name,
                    size = doc.document.size.coerceAtLeast(0L),
                    mimeType = mime,
                    category = FileCategory.inferFrom(name, mime),
                    caption = content.caption.text
                )
            }
            is MessagePhoto -> {
                val largest = content.photo.sizes.maxByOrNull { it.width * it.height } ?: return null
                SyncedTelegramItem(
                    messageId = msg.id,
                    remoteFileId = largest.photo.remote.id.ifBlank { "tdlib_${msg.id}" },
                    name = "photo_${msg.id}.jpg",
                    size = largest.photo.size.coerceAtLeast(0L),
                    mimeType = "image/jpeg",
                    category = FileCategory.IMAGES,
                    caption = content.caption.text
                )
            }
            is MessageVideo -> {
                val vid = content.video
                val name = vid.fileName.ifBlank { "video_${msg.id}.mp4" }
                val mime = vid.mimeType.ifBlank { "video/mp4" }
                SyncedTelegramItem(
                    messageId = msg.id,
                    remoteFileId = vid.video.remote.id.ifBlank { "tdlib_${msg.id}" },
                    name = name,
                    size = vid.video.size.coerceAtLeast(0L),
                    mimeType = mime,
                    category = FileCategory.VIDEOS,
                    caption = content.caption.text
                )
            }
            is MessageAudio -> {
                val aud = content.audio
                val name = aud.fileName.ifBlank {
                    val title = aud.title.ifBlank { "audio_${msg.id}" }
                    "$title.mp3"
                }
                val mime = aud.mimeType.ifBlank { "audio/mpeg" }
                SyncedTelegramItem(
                    messageId = msg.id,
                    remoteFileId = aud.audio.remote.id.ifBlank { "tdlib_${msg.id}" },
                    name = name,
                    size = aud.audio.size.coerceAtLeast(0L),
                    mimeType = mime,
                    category = FileCategory.AUDIO,
                    caption = content.caption.text
                )
            }
            is MessageAnimation -> {
                val anim = content.animation
                val name = anim.fileName.ifBlank { "animation_${msg.id}.mp4" }
                val mime = anim.mimeType.ifBlank { "video/mp4" }
                SyncedTelegramItem(
                    messageId = msg.id,
                    remoteFileId = anim.animation.remote.id.ifBlank { "tdlib_${msg.id}" },
                    name = name,
                    size = anim.animation.size.coerceAtLeast(0L),
                    mimeType = mime,
                    category = FileCategory.VIDEOS,
                    caption = content.caption.text
                )
            }
            else -> null
        }
    }

    private fun extractTdFile(msg: Message): dev.g000sha256.tdl.dto.File? =
        when (val content = msg.content) {
            is MessageDocument -> content.document.document
            is MessagePhoto -> content.photo.sizes.maxByOrNull { it.width * it.height }?.photo
            is MessageVideo -> content.video.video
            is MessageAudio -> content.audio.audio
            is MessageAnimation -> content.animation.animation
            else -> null
        }

    private fun requireClient(): TdlClient =
        client ?: throw IllegalStateException("Telegram account client is not initialized.")

    private companion object {
        const val AUTH_TIMEOUT_MILLIS = 10_000L
    }
}
