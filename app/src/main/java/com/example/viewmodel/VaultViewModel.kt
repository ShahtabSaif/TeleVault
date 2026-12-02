package com.example.viewmodel

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TelegramAccountClient
import com.example.data.VaultRepository
import com.example.data.VaultSettingsStore
import com.example.model.FileCategory
import com.example.model.NavSection
import com.example.model.SortField
import com.example.model.SyncState
import com.example.model.TelegramAccountConfig
import com.example.model.TelegramAuthStep
import com.example.model.ToastMessage
import com.example.model.UploadProgressState
import com.example.model.VaultFile
import com.example.model.VaultFolder
import com.example.model.ViewMode
import com.example.util.UriFileStager
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface VaultDataState<out T> {
    data object Loading : VaultDataState<Nothing>
    data class Success<T>(val data: T) : VaultDataState<T>
    data class Error(val message: String) : VaultDataState<Nothing>
}

data class VaultUiState(
    val config: TelegramAccountConfig = TelegramAccountConfig(),
    val authStep: TelegramAuthStep = TelegramAuthStep.Idle,
    val isAuthLoading: Boolean = false,
    val syncState: SyncState = SyncState.Idle,
    val navSection: NavSection = NavSection.Home,
    val searchQuery: String = "",
    val viewMode: ViewMode = ViewMode.GRID,
    val sortField: SortField = SortField.DATE_ADDED,
    val sortAscending: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val previewFileId: String? = null,
    val showSettingsModal: Boolean = false,
    val uploadState: UploadProgressState = UploadProgressState.Idle,
    val cachedPreviewPaths: Map<String, String> = emptyMap(),
    val isDownloadingPreview: Boolean = false,
    val toast: ToastMessage? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class VaultViewModel(
    private val repository: VaultRepository,
    private val settingsStore: VaultSettingsStore,
    private val telegramClient: TelegramAccountClient,
    private val currentUserId: String,
    private val contentResolver: ContentResolver,
    private val cacheDir: File
) : ViewModel() {

    private val _uiState = MutableStateFlow(VaultUiState())
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private val refreshTrigger = MutableStateFlow(0)
    private val uploadMutex = Mutex()

    val configState: StateFlow<TelegramAccountConfig> = settingsStore.configFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = TelegramAccountConfig()
        )

    val foldersState: StateFlow<VaultDataState<List<VaultFolder>>> = combine(configState, refreshTrigger) { cfg, _ -> cfg }
        .flatMapLatest { cfg ->
            if (cfg.demoMode) repository.observeDemoFolders(currentUserId)
            else repository.observeFolders(currentUserId)
        }
        .map<List<VaultFolder>, VaultDataState<List<VaultFolder>>> { VaultDataState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing folders", rootError)
            emit(VaultDataState.Error(rootError.localizedMessage ?: "Failed to load folders"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), VaultDataState.Loading)

    val filesState: StateFlow<VaultDataState<List<VaultFile>>> = combine(configState, refreshTrigger) { cfg, _ -> cfg }
        .flatMapLatest { cfg ->
            if (cfg.demoMode) repository.observeDemoFiles(currentUserId)
            else repository.observeFiles(currentUserId)
        }
        .map<List<VaultFile>, VaultDataState<List<VaultFile>>> { VaultDataState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing files", rootError)
            emit(VaultDataState.Error(rootError.localizedMessage ?: "Failed to load files"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), VaultDataState.Loading)

    val visibleFiles: StateFlow<List<VaultFile>> = combine(filesState, _uiState) { dataState, ui ->
        val all = (dataState as? VaultDataState.Success)?.data ?: emptyList()
        filterAndSortFiles(all, ui)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val storageSummary: StateFlow<Pair<Int, Long>> = filesState
        .map { state ->
            val files = (state as? VaultDataState.Success)?.data?.filterNot { it.trashed } ?: emptyList()
            files.size to files.sumOf { it.size }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0 to 0L)

    init {
        viewModelScope.launch {
            settingsStore.configFlow.collect { cfg ->
                _uiState.update { it.copy(config = cfg) }
                if (cfg.apiId.isNotBlank() && cfg.apiHash.isNotBlank()) {
                    telegramClient.restoreExistingSession(cfg.apiId, cfg.apiHash, cfg.phoneNumber)
                }
            }
        }
        viewModelScope.launch {
            var previousStep: TelegramAuthStep = TelegramAuthStep.Idle
            telegramClient.authStep.collect { step ->
                _uiState.update { it.copy(authStep = step) }
                when (step) {
                    is TelegramAuthStep.Ready -> {
                        val cfg = configState.value
                        val transitionedFromLogin = previousStep !is TelegramAuthStep.Idle &&
                            previousStep !is TelegramAuthStep.Ready
                        if (!cfg.isSessionAuthorized || transitionedFromLogin) {
                            settingsStore.markSessionAuthorized(
                                username = step.username,
                                phoneNumber = step.phoneNumber,
                                displayName = step.displayName,
                                enableConnectedMode = true
                            )
                            showToast("Connected as ${step.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: step.phoneNumber}")
                        } else if (
                            cfg.username != step.username ||
                            cfg.displayName != step.displayName
                        ) {
                            settingsStore.markSessionAuthorized(
                                username = step.username,
                                phoneNumber = step.phoneNumber,
                                displayName = step.displayName,
                                enableConnectedMode = false
                            )
                        }
                    }
                    is TelegramAuthStep.WaitPhoneNumber -> {
                        if (previousStep is TelegramAuthStep.Idle && configState.value.isSessionAuthorized) {
                            settingsStore.clearSession()
                        }
                    }
                    else -> Unit
                }
                previousStep = step
            }
        }
    }

    private fun filterAndSortFiles(all: List<VaultFile>, ui: VaultUiState): List<VaultFile> {
        val sectionFiltered = when (val section = ui.navSection) {
            NavSection.Home,
            NavSection.AllFiles -> all.filterNot { it.trashed }
            NavSection.Recent -> all.filterNot { it.trashed }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                .take(12)
            NavSection.Starred -> all.filter { !it.trashed && it.starred }
            NavSection.Trash -> all.filter { it.trashed }
            is NavSection.Folder -> all.filter { !it.trashed && it.folderId == section.folderId }
            is NavSection.Category -> all.filter { !it.trashed && it.fileCategory() == section.category }
        }

        val query = ui.searchQuery.trim().lowercase()
        val searchFiltered = if (query.isEmpty()) {
            sectionFiltered
        } else {
            sectionFiltered.filter { file ->
                file.name.lowercase().contains(query) ||
                    file.mimeType.lowercase().contains(query) ||
                    file.fileCategory().label.lowercase().contains(query) ||
                    file.tags.any { tag -> tag.lowercase().contains(query) }
            }
        }

        val comparator: Comparator<VaultFile> = when (ui.sortField) {
            SortField.DATE_ADDED -> compareBy { it.createdAt?.toDate()?.time ?: 0L }
            SortField.NAME -> compareBy { it.name.lowercase() }
            SortField.FILE_SIZE -> compareBy { it.size }
        }
        return if (ui.sortAscending) searchFiltered.sortedWith(comparator)
        else searchFiltered.sortedWith(comparator.reversed())
    }

    // --- NAVIGATION & VIEW CONTROLS ---

    fun selectSection(section: NavSection) {
        _uiState.update { it.copy(navSection = section, selectedIds = emptySet()) }
    }

    fun retryLoad() {
        refreshTrigger.update { it + 1 }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setViewMode(mode: ViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun setSort(field: SortField) {
        _uiState.update { current ->
            if (current.sortField == field) current.copy(sortAscending = !current.sortAscending)
            else current.copy(sortField = field, sortAscending = field == SortField.NAME)
        }
    }

    fun toggleDarkTheme() {
        val next = !configState.value.darkTheme
        viewModelScope.launch { settingsStore.setDarkTheme(next) }
    }

    fun openSettings(open: Boolean) {
        _uiState.update {
            it.copy(
                showSettingsModal = open,
                syncState = if (!open && it.syncState !is SyncState.Syncing) SyncState.Idle else it.syncState
            )
        }
    }

    // --- MULTI-SELECT ---

    fun toggleFileSelection(fileId: String) {
        _uiState.update { state ->
            val next = if (fileId in state.selectedIds) state.selectedIds - fileId else state.selectedIds + fileId
            state.copy(selectedIds = next)
        }
    }

    fun toggleSelectAllVisible() {
        val visibleIds = visibleFiles.value.map { it.id }.toSet()
        _uiState.update { state ->
            if (visibleIds.isNotEmpty() && state.selectedIds.containsAll(visibleIds)) {
                state.copy(selectedIds = emptySet())
            } else {
                state.copy(selectedIds = visibleIds)
            }
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    // --- PREVIEW DRAWER ---

    fun openPreview(file: VaultFile) {
        _uiState.update { it.copy(previewFileId = file.id) }
        val cfg = configState.value
        if (!cfg.demoMode && file.telegramMessageId > 0L &&
            !_uiState.value.cachedPreviewPaths.containsKey(file.id) &&
            shouldAutoFetchInlinePreview(file)
        ) {
            fetchFileForPreview(file)
        }
    }

    fun closePreview() {
        _uiState.update { it.copy(previewFileId = null) }
    }

    private fun shouldAutoFetchInlinePreview(file: VaultFile): Boolean {
        val maxAutoPreviewBytes = 15L * 1024L * 1024L
        if (file.size > maxAutoPreviewBytes) return false
        val cat = file.fileCategory()
        val mime = file.mimeType.lowercase()
        return cat == FileCategory.IMAGES ||
            mime.startsWith("text/") ||
            mime.contains("json") ||
            mime.contains("xml") ||
            mime.contains("pdf") ||
            cat == FileCategory.AUDIO
    }

    fun fetchFileForPreview(file: VaultFile) {
        val cfg = configState.value
        if (cfg.demoMode) return
        if (file.telegramMessageId <= 0L) {
            showToast("Missing Saved Messages message ID for this file.", isError = true)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingPreview = true) }
            val safeName = file.name.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            val target = File(cacheDir, "vault_downloads/${file.id}_$safeName")
            if (target.exists() && target.length() > 0L) {
                _uiState.update { state ->
                    state.copy(
                        isDownloadingPreview = false,
                        cachedPreviewPaths = state.cachedPreviewPaths + (file.id to target.absolutePath)
                    )
                }
                return@launch
            }
            telegramClient.downloadFromSavedMessages(
                messageId = file.telegramMessageId,
                targetFile = target,
                onProgress = {}
            ).onSuccess { downloaded ->
                _uiState.update { state ->
                    state.copy(
                        isDownloadingPreview = false,
                        cachedPreviewPaths = state.cachedPreviewPaths + (file.id to downloaded.absolutePath)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isDownloadingPreview = false) }
                showToast(err.message ?: "Unable to fetch preview from Saved Messages.", isError = true)
            }
        }
    }

    // --- FOLDERS ---

    fun createFolder(name: String, colorHex: String = "#2563EB") {
        if (name.isBlank()) return
        viewModelScope.launch {
            if (configState.value.demoMode) {
                repository.createDemoFolder(currentUserId, name, colorHex)
                showToast("Folder \"${name.trim()}\" created")
            } else {
                repository.createFolder(name, colorHex)
                    .onSuccess { showToast("Folder \"${it.name}\" created") }
                    .onFailure { showToast(it.localizedMessage ?: "Failed to create folder", isError = true) }
            }
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            if (configState.value.demoMode) {
                repository.renameDemoFolder(currentUserId, folderId, newName)
                showToast("Folder renamed")
            } else {
                repository.renameFolder(folderId, newName)
                    .onSuccess { showToast("Folder renamed") }
                    .onFailure { showToast(it.localizedMessage ?: "Failed to rename folder", isError = true) }
            }
        }
    }

    fun deleteFolder(folderId: String) {
        val currentFiles = (filesState.value as? VaultDataState.Success)?.data.orEmpty()
            .filter { it.folderId == folderId }
        viewModelScope.launch {
            if (_uiState.value.navSection == NavSection.Folder(folderId)) {
                _uiState.update { it.copy(navSection = NavSection.Home) }
            }
            if (configState.value.demoMode) {
                repository.deleteDemoFolder(currentUserId, folderId)
                showToast("Folder removed (files moved to root)")
            } else {
                repository.deleteFolder(folderId, currentFiles)
                    .onSuccess { showToast("Folder removed (files moved to root)") }
                    .onFailure { showToast(it.localizedMessage ?: "Failed to delete folder", isError = true) }
            }
        }
    }

    // --- UPLOAD & DOWNLOAD ---

    fun uploadUri(uri: Uri) = uploadUris(listOf(uri))

    fun uploadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val cfg = configState.value
        val activeFolderId = (_uiState.value.navSection as? NavSection.Folder)?.folderId

        if (!cfg.demoMode && (!cfg.isSessionAuthorized || _uiState.value.authStep !is TelegramAuthStep.Ready)) {
            _uiState.update { it.copy(showSettingsModal = true) }
            showToast("Sign in with your Telegram account in Settings first.", isError = true)
            return
        }

        viewModelScope.launch {
            uploadMutex.withLock {
                val total = uris.size
                var successCount = 0
                val failedNames = mutableListOf<String>()
                var lastSuccessName = ""
                var lastErrorMsg = ""

                for ((index, uri) in uris.withIndex()) {
                    val batchPrefix = if (total > 1) "[${index + 1}/$total] " else ""
                    val meta = runCatching { UriFileStager.resolveMetadata(contentResolver, uri) }.getOrNull()
                    if (meta == null) {
                        failedNames.add("File ${index + 1}")
                        lastErrorMsg = "Could not read selected file."
                        continue
                    }

                    if (cfg.demoMode) {
                        _uiState.update {
                            it.copy(
                                uploadState = UploadProgressState.Uploading(
                                    fileName = meta.name,
                                    progress = 0.15f,
                                    statusText = "${batchPrefix}Simulating upload…"
                                )
                            )
                        }
                        for (step in 2..8) {
                            delay(65L)
                            _uiState.update {
                                it.copy(
                                    uploadState = UploadProgressState.Uploading(
                                        fileName = meta.name,
                                        progress = step / 10f,
                                        statusText = "${batchPrefix}Uploading to Demo Vault…"
                                    )
                                )
                            }
                        }
                        repository.addDemoFile(currentUserId, meta.name, meta.size, meta.mimeType, activeFolderId)
                        successCount++
                        lastSuccessName = meta.name
                        continue
                    }

                    if (meta.size > TelegramAccountConfig.MAX_UPLOAD_BYTES) {
                        failedNames.add(meta.name)
                        lastErrorMsg = "Exceeds 2 GB Saved Messages limit."
                        continue
                    }

                    _uiState.update {
                        it.copy(
                            uploadState = UploadProgressState.Uploading(
                                fileName = meta.name,
                                progress = 0.02f,
                                statusText = "${batchPrefix}Preparing file…"
                            )
                        )
                    }

                    val safeName = meta.name.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").ifBlank { "upload.bin" }
                    var stagedFile: File? = null
                    try {
                        stagedFile = UriFileStager.stageToTempFile(
                            contentResolver = contentResolver,
                            uri = uri,
                            cacheDir = cacheDir,
                            safeFileName = safeName,
                            expectedSize = meta.size,
                            onProgress = { ratio ->
                                _uiState.update {
                                    it.copy(
                                        uploadState = UploadProgressState.Uploading(
                                            fileName = meta.name,
                                            progress = 0.02f + ratio * 0.18f,
                                            statusText = "${batchPrefix}Staging file…"
                                        )
                                    )
                                }
                            }
                        )
                        if (stagedFile.length() > TelegramAccountConfig.MAX_UPLOAD_BYTES) {
                            throw IllegalStateException("File exceeds Telegram's 2 GB Saved Messages limit.")
                        }

                        val uploadRes = telegramClient.uploadToSavedMessages(
                            localFile = stagedFile,
                            fileName = meta.name,
                            caption = "Uploaded via TeleVault",
                            onProgress = { progress ->
                                _uiState.update {
                                    it.copy(
                                        uploadState = UploadProgressState.Uploading(
                                            fileName = meta.name,
                                            progress = 0.2f + progress * 0.74f,
                                            statusText = "${batchPrefix}Uploading to Saved Messages (${(progress * 100).toInt()}%)…"
                                        )
                                    )
                                }
                            }
                        )

                        val tg = uploadRes.getOrThrow()
                        _uiState.update {
                            it.copy(
                                uploadState = UploadProgressState.Uploading(
                                    fileName = meta.name,
                                    progress = 0.96f,
                                    statusText = "${batchPrefix}Indexing in Firestore…"
                                )
                            )
                        }
                        repository.addFileMetadata(
                            name = meta.name,
                            size = tg.resolvedSize,
                            mimeType = meta.mimeType,
                            folderId = activeFolderId,
                            telegramFileId = tg.remoteFileId,
                            telegramMessageId = tg.messageId
                        ).getOrThrow()

                        successCount++
                        lastSuccessName = meta.name
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failedNames.add(meta.name)
                        lastErrorMsg = e.message ?: "Saved Messages upload failed."
                    } finally {
                        stagedFile?.delete()
                    }
                }

                when {
                    failedNames.isEmpty() && successCount > 0 -> {
                        val summary = if (successCount == 1) lastSuccessName else "$successCount files"
                        completeUploadBanner(summary)
                    }
                    failedNames.isNotEmpty() && successCount > 0 -> {
                        _uiState.update {
                            it.copy(
                                uploadState = UploadProgressState.Failed(
                                    fileName = "Uploaded $successCount of $total files",
                                    message = "Failed: ${failedNames.take(3).joinToString()}"
                                )
                            )
                        }
                    }
                    else -> {
                        _uiState.update {
                            it.copy(
                                uploadState = UploadProgressState.Failed(
                                    fileName = failedNames.firstOrNull() ?: "Upload failed",
                                    message = lastErrorMsg.ifBlank { "Unable to upload selected files." }
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun completeUploadBanner(fileName: String) {
        _uiState.update { it.copy(uploadState = UploadProgressState.Completed(fileName)) }
        delay(2500L)
        _uiState.update { state ->
            if (state.uploadState is UploadProgressState.Completed) state.copy(uploadState = UploadProgressState.Idle)
            else state
        }
    }

    fun dismissUploadBanner() {
        _uiState.update { it.copy(uploadState = UploadProgressState.Idle) }
    }

    fun downloadAndExportToUri(file: VaultFile, destinationUri: Uri) {
        val cfg = configState.value
        viewModelScope.launch {
            if (cfg.demoMode) {
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(destinationUri)?.use { out ->
                        out.write(UriFileStager.buildDemoDownloadBytes(file))
                        out.flush()
                    }
                }
                showToast("Saved demo copy of \"${file.name}\"")
                return@launch
            }

            if (file.telegramMessageId <= 0L) {
                showToast("Missing Saved Messages message ID for this file.", isError = true)
                return@launch
            }

            showToast("Downloading \"${file.name}\" from Saved Messages…")
            val safeName = file.name.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            val cacheFile = File(cacheDir, "vault_downloads/${file.id}_$safeName")
            val result = if (cacheFile.exists() && cacheFile.length() > 0L) {
                Result.success(cacheFile)
            } else {
                telegramClient.downloadFromSavedMessages(file.telegramMessageId, cacheFile, onProgress = {})
            }

            result.onSuccess { localFile ->
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(destinationUri)?.use { out ->
                        localFile.inputStream().use { input -> input.copyTo(out) }
                        out.flush()
                    }
                }
                _uiState.update { state ->
                    state.copy(cachedPreviewPaths = state.cachedPreviewPaths + (file.id to localFile.absolutePath))
                }
                showToast("Saved \"${file.name}\"")
            }.onFailure { err ->
                showToast(err.message ?: "Download failed.", isError = true)
            }
        }
    }

    // --- FILE METADATA MUTATIONS ---

    fun updateFileMetadata(fileId: String, name: String, folderId: String?, tags: List<String>, note: String) {
        viewModelScope.launch {
            if (configState.value.demoMode) {
                repository.updateDemoFileMetadata(currentUserId, fileId, name, folderId, tags, note)
                showToast("File details updated")
            } else {
                repository.updateFileMetadata(fileId, name, folderId, tags, note)
                    .onSuccess { showToast("File details updated") }
                    .onFailure { showToast(it.localizedMessage ?: "Failed to update file", isError = true) }
            }
        }
    }

    fun toggleStar(file: VaultFile) {
        viewModelScope.launch {
            if (configState.value.demoMode) {
                repository.toggleDemoStar(currentUserId, file.id, !file.starred)
            } else {
                repository.toggleStar(file.id, !file.starred)
                    .onFailure { showToast(it.localizedMessage ?: "Failed to update star", isError = true) }
            }
        }
    }

    fun moveSelectedOrSingleToTrash(files: List<VaultFile>, moveToTrash: Boolean) {
        if (files.isEmpty()) return
        val ids = files.map { it.id }
        viewModelScope.launch {
            if (configState.value.demoMode) {
                repository.setDemoTrashed(currentUserId, ids, moveToTrash)
                clearSelectionAndPreviewIfTrashed(ids, moveToTrash)
                showToast(if (moveToTrash) "Moved to Trash" else "Restored from Trash")
            } else {
                repository.setTrashed(ids, moveToTrash)
                    .onSuccess {
                        clearSelectionAndPreviewIfTrashed(ids, moveToTrash)
                        showToast(if (moveToTrash) "Moved to Trash" else "Restored from Trash")
                    }
                    .onFailure { showToast(it.localizedMessage ?: "Action failed", isError = true) }
            }
        }
    }

    private fun clearSelectionAndPreviewIfTrashed(ids: List<String>, removedFromView: Boolean) {
        _uiState.update { state ->
            val nextPreview = if (removedFromView && state.previewFileId in ids) null else state.previewFileId
            state.copy(selectedIds = emptySet(), previewFileId = nextPreview)
        }
    }

    fun deletePermanently(files: List<VaultFile>) {
        if (files.isEmpty()) return
        val ids = files.map { it.id }
        val cfg = configState.value
        viewModelScope.launch {
            if (cfg.demoMode) {
                repository.deleteDemoFilesPermanently(currentUserId, ids)
                clearSelectionAndPreviewIfTrashed(ids, true)
                showToast("Permanently deleted ${files.size} file(s)")
                return@launch
            }

            if (cfg.isSessionAuthorized) {
                files.forEach { f ->
                    if (f.telegramMessageId > 0L) {
                        telegramClient.deleteFromSavedMessages(f.telegramMessageId)
                    }
                }
            }

            repository.deleteFileMetadata(ids)
                .onSuccess {
                    clearSelectionAndPreviewIfTrashed(ids, true)
                    showToast("Permanently deleted ${files.size} file(s)")
                }
                .onFailure { showToast(it.localizedMessage ?: "Delete failed", isError = true) }
        }
    }

    fun moveFilesToFolder(fileIds: List<String>, folderId: String?) {
        if (fileIds.isEmpty()) return
        viewModelScope.launch {
            if (configState.value.demoMode) {
                repository.moveDemoFiles(currentUserId, fileIds, folderId)
                _uiState.update { it.copy(selectedIds = emptySet()) }
                showToast("Moved ${fileIds.size} file(s)")
            } else {
                repository.moveFilesToFolder(fileIds, folderId)
                    .onSuccess {
                        _uiState.update { it.copy(selectedIds = emptySet()) }
                        showToast("Moved ${fileIds.size} file(s)")
                    }
                    .onFailure { showToast(it.localizedMessage ?: "Move failed", isError = true) }
            }
        }
    }

    fun addTagToFiles(files: List<VaultFile>, tag: String) {
        val clean = tag.trim()
        if (files.isEmpty() || clean.isEmpty()) return
        viewModelScope.launch {
            if (configState.value.demoMode) {
                repository.addDemoTag(currentUserId, files.map { it.id }, clean)
                _uiState.update { it.copy(selectedIds = emptySet()) }
                showToast("Added tag #$clean")
            } else {
                repository.addTagToFiles(files, clean)
                    .onSuccess {
                        _uiState.update { it.copy(selectedIds = emptySet()) }
                        showToast("Added tag #$clean")
                    }
                    .onFailure { showToast(it.localizedMessage ?: "Failed to add tag", isError = true) }
            }
        }
    }

    // --- PERSONAL TELEGRAM ACCOUNT LOGIN, SYNC & DEMO MODE ---

    fun sendTelegramCode(apiId: String, apiHash: String, phoneNumber: String) {
        if (_uiState.value.isAuthLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthLoading = true) }
            try {
                settingsStore.saveApiCredentials(apiId, apiHash, phoneNumber)
                telegramClient.startLogin(apiId, apiHash, phoneNumber)
            } finally {
                _uiState.update { it.copy(isAuthLoading = false) }
            }
        }
    }

    fun verifyTelegramCode(code: String) {
        if (_uiState.value.isAuthLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthLoading = true) }
            try {
                telegramClient.verifyCode(code)
            } finally {
                _uiState.update { it.copy(isAuthLoading = false) }
            }
        }
    }

    fun verifyTelegramPassword(password: String) {
        if (_uiState.value.isAuthLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthLoading = true) }
            try {
                telegramClient.verifyPassword(password)
            } finally {
                _uiState.update { it.copy(isAuthLoading = false) }
            }
        }
    }

    fun clearTelegramAuthError() {
        telegramClient.clearErrorToPreviousStep()
    }

    fun logoutTelegramAccount() {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthLoading = true) }
            try {
                telegramClient.logout()
                settingsStore.clearSession()
                _uiState.update {
                    it.copy(
                        syncState = SyncState.Idle,
                        selectedIds = emptySet(),
                        previewFileId = null,
                        cachedPreviewPaths = emptyMap()
                    )
                }
                showToast("Logged out of Telegram · Demo Mode active")
            } finally {
                _uiState.update { it.copy(isAuthLoading = false) }
            }
        }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && !configState.value.isSessionAuthorized) {
                showToast("Sign in with your Telegram account first.", isError = true)
                return@launch
            }
            settingsStore.setDemoMode(enabled)
            _uiState.update { it.copy(selectedIds = emptySet(), previewFileId = null) }
            showToast(if (enabled) "Switched to Demo Mode" else "Switched to Saved Messages")
        }
    }

    fun syncSavedMessages() {
        if (_uiState.value.authStep !is TelegramAuthStep.Ready) {
            _uiState.update { it.copy(syncState = SyncState.Error("Connect your Telegram account first.")) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(syncState = SyncState.Syncing) }
            val existingIds = repository.getExistingTelegramMessageIds().getOrElse { err ->
                _uiState.update { it.copy(syncState = SyncState.Error(err.localizedMessage ?: "Failed reading index.")) }
                return@launch
            }
            telegramClient.syncSavedMessages(existingIds).onSuccess { scan ->
                var inserted = 0
                for (item in scan.newItems) {
                    val res = repository.addFileMetadata(
                        name = item.name,
                        size = item.size,
                        mimeType = item.mimeType,
                        folderId = null,
                        telegramFileId = item.remoteFileId,
                        telegramMessageId = item.messageId,
                        note = item.caption
                    )
                    if (res.isSuccess) inserted++
                }
                if (configState.value.demoMode) {
                    settingsStore.setDemoMode(false)
                }
                _uiState.update {
                    it.copy(syncState = SyncState.Success(syncedCount = inserted, skippedCount = scan.skippedCount))
                }
                showToast("Synced $inserted new file(s) from Saved Messages")
            }.onFailure { err ->
                val msg = err.message ?: "Saved Messages sync failed."
                _uiState.update { it.copy(syncState = SyncState.Error(msg)) }
                showToast(msg, isError = true)
            }
        }
    }

    fun resetDemoWorkspace() {
        viewModelScope.launch {
            repository.resetDemoWorkspace(currentUserId)
            showToast("Demo files restored")
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toast = null) }
    }

    private fun showToast(message: String, isError: Boolean = false) {
        val newToast = ToastMessage(message = message, isError = isError)
        _uiState.update { it.copy(toast = newToast) }
        viewModelScope.launch {
            delay(3200L)
            _uiState.update { current ->
                if (current.toast?.id == newToast.id) current.copy(toast = null) else current
            }
        }
    }

    private companion object {
        const val TAG = "VaultVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
