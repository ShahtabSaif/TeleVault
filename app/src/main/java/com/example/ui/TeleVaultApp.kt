package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.TelegramAccountClient
import com.example.data.VaultRepository
import com.example.data.VaultSettingsStore
import com.example.model.NavSection
import com.example.model.TelegramAccountConfig
import com.example.model.ToastMessage
import com.example.model.UploadProgressState
import com.example.model.VaultFile
import com.example.model.VaultFolder
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.TeleVaultTheme
import com.example.viewmodel.VaultDataState
import com.example.viewmodel.VaultViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun TeleVaultRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current.applicationContext
    val settingsStore = remember(context) { VaultSettingsStore(context) }
    val config by settingsStore.configFlow.collectAsStateWithLifecycle(initialValue = TelegramAccountConfig())
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    TeleVaultTheme(darkTheme = config.darkTheme) {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = {})
        } else {
            key(user.uid) {
                val vaultViewModel: VaultViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            VaultViewModel(
                                repository = VaultRepository(db, app),
                                settingsStore = settingsStore,
                                telegramClient = TelegramAccountClient(app),
                                currentUserId = user.uid,
                                contentResolver = app.contentResolver,
                                cacheDir = app.cacheDir
                            )
                        }
                    }
                )
                TeleVaultWorkspaceShell(viewModel = vaultViewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TeleVaultWorkspaceShell(viewModel: VaultViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val foldersState by viewModel.foldersState.collectAsStateWithLifecycle()
    val filesState by viewModel.filesState.collectAsStateWithLifecycle()
    val visibleFiles by viewModel.visibleFiles.collectAsStateWithLifecycle()
    val storageSummary by viewModel.storageSummary.collectAsStateWithLifecycle()

    val folders: List<VaultFolder> = (foldersState as? VaultDataState.Success)?.data.orEmpty()
    val allFiles: List<VaultFile> = (filesState as? VaultDataState.Success)?.data.orEmpty()
    val previewFile = remember(allFiles, uiState.previewFileId) {
        uiState.previewFileId?.let { id -> allFiles.firstOrNull { it.id == id } }
    }

    var pendingDownloadFile by remember { mutableStateOf<VaultFile?>(null) }
    var showHomeCreateFolder by remember { mutableStateOf(false) }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.uploadUris(uris)
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.uploadUris(uris)
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val file = pendingDownloadFile
        pendingDownloadFile = null
        if (uri != null && file != null) {
            viewModel.downloadAndExportToUri(file, uri)
        }
    }

    val requestDownload: (VaultFile) -> Unit = { file ->
        pendingDownloadFile = file
        createDocumentLauncher.launch(file.name)
    }

    val sectionTitle = remember(uiState.navSection, folders) {
        when (val section = uiState.navSection) {
            NavSection.Home -> "Home"
            NavSection.AllFiles -> "All Files"
            NavSection.Recent -> "Recent"
            NavSection.Starred -> "Starred"
            NavSection.Trash -> "Trash"
            is NavSection.Folder -> folders.firstOrNull { it.id == section.folderId }?.name ?: "Folder"
            is NavSection.Category -> section.category.label
        }
    }

    val vaultColors = LocalVaultColors.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val showHomeDashboard = uiState.navSection == NavSection.Home && uiState.searchQuery.isBlank()
    val showFileControls = !showHomeDashboard

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWideScreen = maxWidth >= 840.dp
        val isCompactScreen = maxWidth < 600.dp

        val shouldHandleBack = drawerState.isOpen ||
            previewFile != null ||
            uiState.selectedIds.isNotEmpty() ||
            uiState.searchQuery.isNotBlank() ||
            uiState.navSection != NavSection.Home

        if (shouldHandleBack) {
            BackHandler {
                when {
                    drawerState.isOpen -> scope.launch { drawerState.close() }
                    previewFile != null -> viewModel.closePreview()
                    uiState.selectedIds.isNotEmpty() -> viewModel.clearSelection()
                    uiState.searchQuery.isNotBlank() -> viewModel.updateSearchQuery("")
                    uiState.navSection != NavSection.Home -> viewModel.selectSection(NavSection.Home)
                }
            }
        }

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                SidebarContent(
                    config = uiState.config,
                    activeSection = uiState.navSection,
                    folders = folders,
                    totalFilesCount = storageSummary.first,
                    totalBytes = storageSummary.second,
                    onSelectSection = viewModel::selectSection,
                    onCreateFolder = { name -> viewModel.createFolder(name) },
                    onRenameFolder = viewModel::renameFolder,
                    onDeleteFolder = viewModel::deleteFolder,
                    onOpenSettings = { viewModel.openSettings(true) },
                    onSignOut = { signOut(credentialManager, scope) }
                )

                VerticalDivider(thickness = 1.dp, color = vaultColors.border)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    TopHeaderBar(
                        showMenuButton = false,
                        isCompactLayout = false,
                        showFileControls = showFileControls,
                        searchQuery = uiState.searchQuery,
                        viewMode = uiState.viewMode,
                        sortField = uiState.sortField,
                        sortAscending = uiState.sortAscending,
                        isDarkTheme = uiState.config.darkTheme,
                        onOpenMenu = {},
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onViewModeChange = viewModel::setViewMode,
                        onSortChange = viewModel::setSort,
                        onPickDocuments = { docPickerLauncher.launch(arrayOf("*/*")) },
                        onPickMedia = {
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        onToggleTheme = viewModel::toggleDarkTheme
                    )

                    if (showHomeDashboard) {
                        HomeDashboard(
                            config = uiState.config,
                            files = allFiles,
                            folders = folders,
                            cachedPreviewPaths = uiState.cachedPreviewPaths,
                            syncState = uiState.syncState,
                            isLoading = filesState is VaultDataState.Loading,
                            isCompactLayout = false,
                            onSelectSection = viewModel::selectSection,
                            onOpenPreview = viewModel::openPreview,
                            onUploadFiles = { docPickerLauncher.launch(arrayOf("*/*")) },
                            onUploadMedia = {
                                mediaPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onOpenSettings = { viewModel.openSettings(true) },
                            onSyncSavedMessages = viewModel::syncSavedMessages,
                            onCreateFolder = { showHomeCreateFolder = true },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        FileWorkspace(
                            sectionTitle = if (uiState.navSection == NavSection.Home) "Search Results" else sectionTitle,
                            navSection = uiState.navSection,
                            searchQuery = uiState.searchQuery,
                            files = visibleFiles,
                            folders = folders,
                            isLoading = filesState is VaultDataState.Loading,
                            errorMessage = (filesState as? VaultDataState.Error)?.message,
                            viewMode = uiState.viewMode,
                            selectedIds = uiState.selectedIds,
                            cachedPreviewPaths = uiState.cachedPreviewPaths,
                            isCompactLayout = false,
                            onToggleSelect = viewModel::toggleFileSelection,
                            onToggleSelectAll = viewModel::toggleSelectAllVisible,
                            onClearSelection = viewModel::clearSelection,
                            onOpenPreview = viewModel::openPreview,
                            onDownloadFile = requestDownload,
                            onToggleStar = viewModel::toggleStar,
                            onTrashOrRestore = viewModel::moveSelectedOrSingleToTrash,
                            onDeletePermanently = viewModel::deletePermanently,
                            onMoveFilesToFolder = viewModel::moveFilesToFolder,
                            onAddTagToFiles = viewModel::addTagToFiles,
                            onUploadClick = { docPickerLauncher.launch(arrayOf("*/*")) },
                            onClearSearch = { viewModel.updateSearchQuery("") },
                            onBackToHome = {
                                viewModel.updateSearchQuery("")
                                viewModel.selectSection(NavSection.Home)
                            },
                            onRetry = viewModel::retryLoad,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = previewFile != null,
                    enter = slideInHorizontally { it } + fadeIn(),
                    exit = slideOutHorizontally { it } + fadeOut()
                ) {
                    previewFile?.let { file ->
                        Row(modifier = Modifier.fillMaxHeight()) {
                            VerticalDivider(thickness = 1.dp, color = vaultColors.border)
                            FilePreviewDrawer(
                                file = file,
                                folders = folders,
                                cachedLocalPath = uiState.cachedPreviewPaths[file.id],
                                isDownloadingPreview = uiState.isDownloadingPreview,
                                isDemoMode = uiState.config.demoMode,
                                isSidePane = true,
                                onClose = viewModel::closePreview,
                                onFetchPreview = { viewModel.fetchFileForPreview(file) },
                                onSaveMetadata = { n, fId, tags, note ->
                                    viewModel.updateFileMetadata(file.id, n, fId, tags, note)
                                },
                                onDownload = { requestDownload(file) },
                                onTrashOrRestore = {
                                    viewModel.moveSelectedOrSingleToTrash(listOf(file), !file.trashed)
                                },
                                onDeletePermanently = { viewModel.deletePermanently(listOf(file)) }
                            )
                        }
                    }
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = vaultColors.sidebar,
                        windowInsets = WindowInsets(0)
                    ) {
                        SidebarContent(
                            config = uiState.config,
                            activeSection = uiState.navSection,
                            folders = folders,
                            totalFilesCount = storageSummary.first,
                            totalBytes = storageSummary.second,
                            onSelectSection = { section ->
                                viewModel.selectSection(section)
                                scope.launch { drawerState.close() }
                            },
                            onCreateFolder = { name -> viewModel.createFolder(name) },
                            onRenameFolder = viewModel::renameFolder,
                            onDeleteFolder = viewModel::deleteFolder,
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                viewModel.openSettings(true)
                            },
                            onSignOut = {
                                scope.launch { drawerState.close() }
                                signOut(credentialManager, scope)
                            }
                        )
                    }
                }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TopHeaderBar(
                        showMenuButton = true,
                        isCompactLayout = isCompactScreen,
                        showFileControls = showFileControls,
                        searchQuery = uiState.searchQuery,
                        viewMode = uiState.viewMode,
                        sortField = uiState.sortField,
                        sortAscending = uiState.sortAscending,
                        isDarkTheme = uiState.config.darkTheme,
                        onOpenMenu = { scope.launch { drawerState.open() } },
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onViewModeChange = viewModel::setViewMode,
                        onSortChange = viewModel::setSort,
                        onPickDocuments = { docPickerLauncher.launch(arrayOf("*/*")) },
                        onPickMedia = {
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        onToggleTheme = viewModel::toggleDarkTheme
                    )

                    if (showHomeDashboard) {
                        HomeDashboard(
                            config = uiState.config,
                            files = allFiles,
                            folders = folders,
                            cachedPreviewPaths = uiState.cachedPreviewPaths,
                            syncState = uiState.syncState,
                            isLoading = filesState is VaultDataState.Loading,
                            isCompactLayout = isCompactScreen,
                            onSelectSection = viewModel::selectSection,
                            onOpenPreview = viewModel::openPreview,
                            onUploadFiles = { docPickerLauncher.launch(arrayOf("*/*")) },
                            onUploadMedia = {
                                mediaPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onOpenSettings = { viewModel.openSettings(true) },
                            onSyncSavedMessages = viewModel::syncSavedMessages,
                            onCreateFolder = { showHomeCreateFolder = true },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        FileWorkspace(
                            sectionTitle = if (uiState.navSection == NavSection.Home) "Search Results" else sectionTitle,
                            navSection = uiState.navSection,
                            searchQuery = uiState.searchQuery,
                            files = visibleFiles,
                            folders = folders,
                            isLoading = filesState is VaultDataState.Loading,
                            errorMessage = (filesState as? VaultDataState.Error)?.message,
                            viewMode = uiState.viewMode,
                            selectedIds = uiState.selectedIds,
                            cachedPreviewPaths = uiState.cachedPreviewPaths,
                            isCompactLayout = isCompactScreen,
                            onToggleSelect = viewModel::toggleFileSelection,
                            onToggleSelectAll = viewModel::toggleSelectAllVisible,
                            onClearSelection = viewModel::clearSelection,
                            onOpenPreview = viewModel::openPreview,
                            onDownloadFile = requestDownload,
                            onToggleStar = viewModel::toggleStar,
                            onTrashOrRestore = viewModel::moveSelectedOrSingleToTrash,
                            onDeletePermanently = viewModel::deletePermanently,
                            onMoveFilesToFolder = viewModel::moveFilesToFolder,
                            onAddTagToFiles = viewModel::addTagToFiles,
                            onUploadClick = { docPickerLauncher.launch(arrayOf("*/*")) },
                            onClearSearch = { viewModel.updateSearchQuery("") },
                            onBackToHome = {
                                viewModel.updateSearchQuery("")
                                viewModel.selectSection(NavSection.Home)
                            },
                            onRetry = viewModel::retryLoad,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (previewFile != null) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = viewModel::closePreview,
                    sheetState = sheetState,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    FilePreviewDrawer(
                        file = previewFile,
                        folders = folders,
                        cachedLocalPath = uiState.cachedPreviewPaths[previewFile.id],
                        isDownloadingPreview = uiState.isDownloadingPreview,
                        isDemoMode = uiState.config.demoMode,
                        isSidePane = false,
                        onClose = viewModel::closePreview,
                        onFetchPreview = { viewModel.fetchFileForPreview(previewFile) },
                        onSaveMetadata = { n, fId, tags, note ->
                            viewModel.updateFileMetadata(previewFile.id, n, fId, tags, note)
                        },
                        onDownload = { requestDownload(previewFile) },
                        onTrashOrRestore = {
                            viewModel.moveSelectedOrSingleToTrash(listOf(previewFile), !previewFile.trashed)
                        },
                        onDeletePermanently = { viewModel.deletePermanently(listOf(previewFile)) }
                    )
                }
            }
        }

        // Floating Upload Progress & Toast Notifications
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            AnimatedVisibility(
                visible = uiState.uploadState !is UploadProgressState.Idle,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                UploadProgressToast(
                    state = uiState.uploadState,
                    onDismiss = viewModel::dismissUploadBanner
                )
            }

            AnimatedVisibility(
                visible = uiState.toast != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                uiState.toast?.let { toast ->
                    ToastPill(toast = toast, onDismiss = viewModel::clearToast)
                }
            }
        }
    }

    if (uiState.showSettingsModal) {
        SettingsModal(
            config = uiState.config,
            authStep = uiState.authStep,
            isAuthLoading = uiState.isAuthLoading,
            syncState = uiState.syncState,
            onDismiss = { viewModel.openSettings(false) },
            onSendCode = viewModel::sendTelegramCode,
            onVerifyCode = viewModel::verifyTelegramCode,
            onVerifyPassword = viewModel::verifyTelegramPassword,
            onClearAuthError = viewModel::clearTelegramAuthError,
            onSyncSavedMessages = viewModel::syncSavedMessages,
            onLogoutTelegram = viewModel::logoutTelegramAccount,
            onToggleDemoMode = viewModel::setDemoMode,
            onResetDemo = viewModel::resetDemoWorkspace
        )
    }

    if (showHomeCreateFolder) {
        FolderNameDialog(
            title = "New Folder",
            initialName = "",
            confirmLabel = "Create",
            onDismiss = { showHomeCreateFolder = false },
            onConfirm = { name ->
                showHomeCreateFolder = false
                viewModel.createFolder(name)
            }
        )
    }
}

@Composable
private fun UploadProgressToast(
    state: UploadProgressState,
    onDismiss: () -> Unit
) {
    val vaultColors = LocalVaultColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier
            .widthIn(min = 240.dp, max = 340.dp)
            .border(1.dp, vaultColors.border, RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            when (state) {
                is UploadProgressState.Uploading -> {
                    Text(
                        text = state.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
                is UploadProgressState.Completed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.CheckCircleOutline,
                            null,
                            tint = StatusConnected,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Uploaded ${state.fileName}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Outlined.Close, "Dismiss", Modifier.size(14.dp))
                        }
                    }
                }
                is UploadProgressState.Failed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.ErrorOutline,
                            null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(state.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(
                                state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Outlined.Close, "Dismiss", Modifier.size(14.dp))
                        }
                    }
                }
                UploadProgressState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun ToastPill(
    toast: ToastMessage,
    onDismiss: () -> Unit
) {
    val vaultColors = LocalVaultColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (toast.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier
            .widthIn(max = 340.dp)
            .border(
                1.dp,
                if (toast.isError) MaterialTheme.colorScheme.error else vaultColors.border,
                RoundedCornerShape(10.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = toast.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (toast.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Outlined.Close, "Dismiss", Modifier.size(14.dp))
            }
        }
    }
}
