package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.VaultFile
import com.example.model.VaultFolder
import com.example.ui.components.InlinePreviewContent
import com.example.ui.theme.LocalVaultColors
import com.example.util.FormatUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilePreviewDrawer(
    file: VaultFile,
    folders: List<VaultFolder>,
    cachedLocalPath: String?,
    isDownloadingPreview: Boolean,
    isDemoMode: Boolean,
    isSidePane: Boolean,
    onClose: () -> Unit,
    onFetchPreview: () -> Unit,
    onSaveMetadata: (name: String, folderId: String?, tags: List<String>, note: String) -> Unit,
    onDownload: () -> Unit,
    onTrashOrRestore: () -> Unit,
    onDeletePermanently: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vaultColors = LocalVaultColors.current
    var name by remember(file.id) { mutableStateOf(file.name) }
    var selectedFolderId by remember(file.id) { mutableStateOf(file.folderId) }
    var tags by remember(file.id, file.tags) { mutableStateOf(file.tags) }
    var newTagInput by remember(file.id) { mutableStateOf("") }
    var note by remember(file.id) { mutableStateOf(file.note) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    val selectedFolderName = folders.firstOrNull { it.id == selectedFolderId }?.name ?: "Root (No folder)"

    Column(
        modifier = modifier
            .then(
                if (isSidePane) {
                    Modifier
                        .width(380.dp)
                        .fillMaxHeight()
                        .statusBarsPadding()
                } else {
                    Modifier.fillMaxWidth()
                }
            )
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("close_preview_button")
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Close preview")
            }
        }

        HorizontalDivider(thickness = 1.dp, color = vaultColors.borderSubtle)

        // Scrollable Body
        Column(
            modifier = Modifier
                .weight(1f, fill = isSidePane)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            InlinePreviewContent(
                file = file,
                cachedLocalPath = cachedLocalPath,
                isDownloadingPreview = isDownloadingPreview,
                isDemoMode = isDemoMode,
                onFetchPreview = onFetchPreview
            )

            // Editable Metadata
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "METADATA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 180) name = it },
                    label = { Text("File name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_rename_input")
                )

                // Folder Selector
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, vaultColors.border, RoundedCornerShape(8.dp))
                            .clickable { folderMenuExpanded = true }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "Folder",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                selectedFolderName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(Icons.Outlined.ExpandMore, contentDescription = "Select folder")
                    }

                    DropdownMenu(
                        expanded = folderMenuExpanded,
                        onDismissRequest = { folderMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Root (No folder)") },
                            onClick = {
                                selectedFolderId = null
                                folderMenuExpanded = false
                            }
                        )
                        folders.forEach { folder ->
                            DropdownMenuItem(
                                text = { Text(folder.name) },
                                onClick = {
                                    selectedFolderId = folder.id
                                    folderMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Tags Editor
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tags.forEach { tag ->
                                InputChip(
                                    selected = false,
                                    onClick = { tags = tags - tag },
                                    label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Remove tag $tag",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val commitPendingTag = {
                            val clean = newTagInput.trim()
                            if (clean.isNotEmpty() && tags.size < 10 && clean !in tags) {
                                tags = tags + clean
                                newTagInput = ""
                            }
                        }
                        OutlinedTextField(
                            value = newTagInput,
                            onValueChange = { if (it.length <= 32) newTagInput = it },
                            label = { Text("Add tag") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitPendingTag() }),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = commitPendingTag,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, vaultColors.border, RoundedCornerShape(8.dp))
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add tag")
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 1000) note = it },
                    label = { Text("Note") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val pending = newTagInput.trim()
                        val finalTags = if (pending.isNotEmpty() && tags.size < 10 && pending !in tags) {
                            tags + pending
                        } else {
                            tags
                        }
                        tags = finalTags
                        newTagInput = ""
                        onSaveMetadata(name, selectedFolderId, finalTags, note)
                    },
                    enabled = name.trim().isNotEmpty(),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("save_metadata_button")
                ) {
                    Text("Save Changes")
                }
            }

            // Technical Metadata Readout
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(vaultColors.subtleSurface)
                    .border(1.dp, vaultColors.borderSubtle, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "TECHNICAL DETAILS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TechDetailRow("MIME Type", file.mimeType)
                TechDetailRow("Byte Size", FormatUtils.formatExactBytes(file.size))
                TechDetailRow("Uploaded", FormatUtils.formatFullTimestamp(file.createdAt))
                TechDetailRow("Telegram msg_id", file.telegramMessageId.toString())
            }
        }

        HorizontalDivider(thickness = 1.dp, color = vaultColors.borderSubtle)

        // Primary Download & Delete Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onDownload,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("preview_download_button")
            ) {
                Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download")
            }

            if (file.trashed) {
                OutlinedButton(
                    onClick = onTrashOrRestore,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Outlined.RestoreFromTrash, null, Modifier.size(18.dp))
                }
                Button(
                    onClick = onDeletePermanently,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("preview_delete_button")
                ) {
                    Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp))
                }
            } else {
                OutlinedButton(
                    onClick = onTrashOrRestore,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("preview_delete_button")
                ) {
                    Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }
            }
        }
    }
}

@Composable
private fun TechDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
