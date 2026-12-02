package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.NavSection
import com.example.model.VaultFile
import com.example.model.VaultFolder
import com.example.model.ViewMode
import com.example.ui.components.FileThumbnail
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.StarAmber
import com.example.util.FormatUtils

@Composable
fun FileWorkspace(
    sectionTitle: String,
    navSection: NavSection,
    searchQuery: String,
    files: List<VaultFile>,
    folders: List<VaultFolder>,
    isLoading: Boolean,
    errorMessage: String?,
    viewMode: ViewMode,
    selectedIds: Set<String>,
    cachedPreviewPaths: Map<String, String>,
    isCompactLayout: Boolean,
    onToggleSelect: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenPreview: (VaultFile) -> Unit,
    onDownloadFile: (VaultFile) -> Unit,
    onToggleStar: (VaultFile) -> Unit,
    onTrashOrRestore: (List<VaultFile>, Boolean) -> Unit,
    onDeletePermanently: (List<VaultFile>) -> Unit,
    onMoveFilesToFolder: (List<String>, String?) -> Unit,
    onAddTagToFiles: (List<VaultFile>, String) -> Unit,
    onUploadClick: () -> Unit,
    onClearSearch: () -> Unit,
    onBackToHome: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vaultColors = LocalVaultColors.current
    val folderMap = remember(folders) { folders.associateBy { it.id } }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }

    val selectedFiles = remember(files, selectedIds) {
        files.filter { it.id in selectedIds }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Section Title + Back to Home + Select All
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompactLayout) 16.dp else 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (navSection != NavSection.Home || searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = onBackToHome,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("workspace_back_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back to Home",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Column {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${files.size} ${if (files.size == 1) "item" else "items"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (files.isNotEmpty()) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(
                            text = if (selectedIds.size == files.size && files.isNotEmpty()) "Deselect All" else "Select All",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            when {
                isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                    }
                }
                errorMessage != null -> {
                    EmptyWorkspaceState(
                        title = "Unable to load files",
                        subtitle = errorMessage,
                        ctaLabel = "Retry",
                        onCtaClick = onRetry
                    )
                }
                files.isEmpty() -> {
                    val isSearching = searchQuery.isNotBlank()
                    val isTrash = navSection == NavSection.Trash
                    EmptyWorkspaceState(
                        title = when {
                            isSearching -> "No matching files"
                            isTrash -> "Trash is empty"
                            else -> "No files here yet"
                        },
                        subtitle = when {
                            isSearching -> "Try clearing your search or checking another folder."
                            isTrash -> "Deleted files appear here before permanent removal."
                            else -> "Upload documents, images, audio, or archives directly to your Telegram vault."
                        },
                        ctaLabel = when {
                            isSearching -> "Clear Search"
                            isTrash -> ""
                            else -> "Upload Files"
                        },
                        onCtaClick = {
                            if (isSearching) onClearSearch() else onUploadClick()
                        }
                    )
                }
                viewMode == ViewMode.GRID -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (isCompactLayout) 156.dp else 188.dp),
                        contentPadding = PaddingValues(
                            start = if (isCompactLayout) 16.dp else 24.dp,
                            end = if (isCompactLayout) 16.dp else 24.dp,
                            top = 4.dp,
                            bottom = if (selectedIds.isNotEmpty()) 96.dp else 24.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(files, key = { it.id }) { file ->
                            FileGridCard(
                                file = file,
                                isSelected = file.id in selectedIds,
                                hasSelectionMode = selectedIds.isNotEmpty(),
                                cachedLocalPath = cachedPreviewPaths[file.id],
                                onClick = {
                                    if (selectedIds.isNotEmpty()) onToggleSelect(file.id)
                                    else onOpenPreview(file)
                                },
                                onLongClick = { onToggleSelect(file.id) },
                                onToggleSelect = { onToggleSelect(file.id) },
                                onPreview = { onOpenPreview(file) },
                                onDownload = { onDownloadFile(file) },
                                onToggleStar = { onToggleStar(file) },
                                onTrashOrRestore = { onTrashOrRestore(listOf(file), !file.trashed) },
                                onDeletePermanently = { onDeletePermanently(listOf(file)) }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = if (isCompactLayout) 12.dp else 24.dp,
                            end = if (isCompactLayout) 12.dp else 24.dp,
                            top = 4.dp,
                            bottom = if (selectedIds.isNotEmpty()) 96.dp else 24.dp
                        ),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (!isCompactLayout) {
                            item(key = "list_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Spacer(modifier = Modifier.width(36.dp))
                                    Text(
                                        "NAME",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(2.2f)
                                    )
                                    Text(
                                        "FOLDER",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    Text(
                                        "TAGS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1.2f)
                                    )
                                    Text(
                                        "SIZE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        "ADDED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(72.dp))
                                }
                                HorizontalDivider(thickness = 1.dp, color = vaultColors.border)
                            }
                        }

                        items(files, key = { it.id }) { file ->
                            FileListRow(
                                file = file,
                                folderName = file.folderId?.let { folderMap[it]?.name },
                                isSelected = file.id in selectedIds,
                                isCompactLayout = isCompactLayout,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) onToggleSelect(file.id)
                                    else onOpenPreview(file)
                                },
                                onToggleSelect = { onToggleSelect(file.id) },
                                onPreview = { onOpenPreview(file) },
                                onDownload = { onDownloadFile(file) },
                                onToggleStar = { onToggleStar(file) },
                                onTrashOrRestore = { onTrashOrRestore(listOf(file), !file.trashed) },
                                onDeletePermanently = { onDeletePermanently(listOf(file)) }
                            )
                            HorizontalDivider(thickness = 1.dp, color = vaultColors.borderSubtle)
                        }
                    }
                }
            }
        }

        // Floating Bottom Multi-Select Action Bar
        AnimatedVisibility(
            visible = selectedFiles.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .border(1.dp, vaultColors.border, RoundedCornerShape(12.dp))
                    .testTag("multi_select_action_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${selectedFiles.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    if (navSection == NavSection.Trash) {
                        TextButton(onClick = { onTrashOrRestore(selectedFiles, false) }) {
                            Icon(Icons.Outlined.RestoreFromTrash, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore")
                        }
                        TextButton(onClick = { onDeletePermanently(selectedFiles) }) {
                            Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        TextButton(onClick = { showMoveDialog = true }) {
                            Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null, Modifier.size(16.dp))
                            if (!isCompactLayout) {
                                Spacer(Modifier.width(4.dp))
                                Text("Move")
                            }
                        }
                        TextButton(onClick = { showTagDialog = true }) {
                            Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(16.dp))
                            if (!isCompactLayout) {
                                Spacer(Modifier.width(4.dp))
                                Text("Tag")
                            }
                        }
                        TextButton(onClick = { onTrashOrRestore(selectedFiles, true) }) {
                            Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            if (!isCompactLayout) {
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    TextButton(onClick = onClearSelection) {
                        Text("Cancel")
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        MoveFolderDialog(
            folders = folders,
            onDismiss = { showMoveDialog = false },
            onSelectFolder = { folderId ->
                showMoveDialog = false
                onMoveFilesToFolder(selectedFiles.map { it.id }, folderId)
            }
        )
    }

    if (showTagDialog) {
        AddTagDialog(
            onDismiss = { showTagDialog = false },
            onConfirm = { tag ->
                showTagDialog = false
                onAddTagToFiles(selectedFiles, tag)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(
    file: VaultFile,
    isSelected: Boolean,
    hasSelectionMode: Boolean,
    cachedLocalPath: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onToggleStar: () -> Unit,
    onTrashOrRestore: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    val vaultColors = LocalVaultColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else vaultColors.border
    val bgColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    else MaterialTheme.colorScheme.surface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(10.dp)
            .testTag("file_card_${file.id}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            FileThumbnail(
                file = file,
                cachedLocalPath = cachedLocalPath,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            )
            if (isSelected || hasSelectionMode) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            if (file.starred) {
                Icon(
                    imageVector = Icons.Outlined.Star,
                    contentDescription = "Starred",
                    tint = StarAmber,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = FormatUtils.formatBytes(file.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "File actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                FileActionsMenu(
                    expanded = menuExpanded,
                    file = file,
                    onDismiss = { menuExpanded = false },
                    onPreview = onPreview,
                    onDownload = onDownload,
                    onToggleStar = onToggleStar,
                    onTrashOrRestore = onTrashOrRestore,
                    onDeletePermanently = onDeletePermanently
                )
            }
        }
    }
}

@Composable
private fun FileListRow(
    file: VaultFile,
    folderName: String?,
    isSelected: Boolean,
    isCompactLayout: Boolean,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onToggleStar: () -> Unit,
    onTrashOrRestore: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                else androidx.compose.ui.graphics.Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag("file_row_${file.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggleSelect() },
            modifier = Modifier.size(36.dp)
        )

        if (isCompactLayout) {
            Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(
                        FormatUtils.formatBytes(file.size),
                        folderName,
                        FormatUtils.formatShortDate(file.createdAt)
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = file.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(2.2f)
                    .padding(end = 8.dp)
            )
            Text(
                text = folderName ?: "Root",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.1f)
            )
            Text(
                text = file.tags.joinToString(", ") { "#$it" }.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.2f)
            )
            Text(
                text = FormatUtils.formatBytes(file.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.8f)
            )
            Text(
                text = FormatUtils.formatShortDate(file.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }

        IconButton(
            onClick = onToggleStar,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = if (file.starred) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                contentDescription = if (file.starred) "Unstar" else "Star",
                tint = if (file.starred) StarAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "More actions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            FileActionsMenu(
                expanded = menuExpanded,
                file = file,
                onDismiss = { menuExpanded = false },
                onPreview = onPreview,
                onDownload = onDownload,
                onToggleStar = onToggleStar,
                onTrashOrRestore = onTrashOrRestore,
                onDeletePermanently = onDeletePermanently
            )
        }
    }
}

@Composable
private fun FileActionsMenu(
    expanded: Boolean,
    file: VaultFile,
    onDismiss: () -> Unit,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onToggleStar: () -> Unit,
    onTrashOrRestore: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Outlined.Visibility, null, Modifier.size(18.dp)) },
            text = { Text("Preview") },
            onClick = {
                onDismiss()
                onPreview()
            }
        )
        DropdownMenuItem(
            leadingIcon = { Icon(Icons.Outlined.Download, null, Modifier.size(18.dp)) },
            text = { Text("Download") },
            onClick = {
                onDismiss()
                onDownload()
            }
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    if (file.starred) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                    null,
                    Modifier.size(18.dp)
                )
            },
            text = { Text(if (file.starred) "Unstar" else "Star") },
            onClick = {
                onDismiss()
                onToggleStar()
            }
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    if (file.trashed) Icons.Outlined.RestoreFromTrash else Icons.Outlined.DeleteOutline,
                    null,
                    Modifier.size(18.dp)
                )
            },
            text = { Text(if (file.trashed) "Restore" else "Move to Trash") },
            onClick = {
                onDismiss()
                onTrashOrRestore()
            }
        )
        if (file.trashed) {
            DropdownMenuItem(
                leadingIcon = {
                    Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                },
                text = { Text("Delete Permanently", color = MaterialTheme.colorScheme.error) },
                onClick = {
                    onDismiss()
                    onDeletePermanently()
                }
            )
        }
    }
}

@Composable
private fun EmptyWorkspaceState(
    title: String,
    subtitle: String,
    ctaLabel: String,
    onCtaClick: () -> Unit
) {
    val vaultColors = LocalVaultColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, vaultColors.border, RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 28.dp, vertical = 32.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudUpload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (ctaLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(18.dp))
                OutlinedButton(
                    onClick = onCtaClick,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(ctaLabel)
                }
            }
        }
    }
}

@Composable
private fun MoveFolderDialog(
    folders: List<VaultFolder>,
    onDismiss: () -> Unit,
    onSelectFolder: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to Folder", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectFolder(null) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Text("Root (No folder)", style = MaterialTheme.typography.bodyMedium)
                }
                folders.forEach { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectFolder(folder.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.FolderOpen,
                            null,
                            tint = FormatUtils.parseHexColor(folder.colorHex),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(folder.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddTagDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var tag by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Tag", style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = tag,
                onValueChange = { if (it.length <= 32) tag = it },
                label = { Text("Tag name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tag) },
                enabled = tag.trim().isNotEmpty()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
