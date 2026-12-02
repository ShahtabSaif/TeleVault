package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.model.SortField
import com.example.model.ViewMode
import com.example.ui.theme.LocalVaultColors

@Composable
fun TopHeaderBar(
    showMenuButton: Boolean,
    isCompactLayout: Boolean,
    showFileControls: Boolean,
    searchQuery: String,
    viewMode: ViewMode,
    sortField: SortField,
    sortAscending: Boolean,
    isDarkTheme: Boolean,
    onOpenMenu: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onViewModeChange: (ViewMode) -> Unit,
    onSortChange: (SortField) -> Unit,
    onPickDocuments: () -> Unit,
    onPickMedia: () -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vaultColors = LocalVaultColors.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var uploadMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isCompactLayout) 12.dp else 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showMenuButton) {
                IconButton(
                    onClick = onOpenMenu,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("open_sidebar_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Menu,
                        contentDescription = "Open navigation sidebar",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Minimalist Search Bar (always wide & readable)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(vaultColors.subtleSurface)
                    .border(1.dp, vaultColors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search files, tags, or type…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // On wide screens, render View Switcher and Sort inline
            if (!isCompactLayout && showFileControls) {
                ViewModeToggle(
                    viewMode = viewMode,
                    onViewModeChange = onViewModeChange
                )
                SortMenuButton(
                    expanded = sortMenuExpanded,
                    sortField = sortField,
                    sortAscending = sortAscending,
                    onOpen = { sortMenuExpanded = true },
                    onDismiss = { sortMenuExpanded = false },
                    onSortChange = onSortChange
                )
            }

            // Theme Toggle
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, vaultColors.border, RoundedCornerShape(8.dp))
                    .testTag("theme_toggle_button")
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Primary + Upload Button (with multi-file Document & Photo Picker menu)
            Box {
                Button(
                    onClick = { uploadMenuExpanded = true },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(
                        horizontal = if (isCompactLayout) 12.dp else 14.dp,
                        vertical = 0.dp
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(42.dp)
                        .testTag("upload_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Upload",
                        modifier = Modifier.size(18.dp)
                    )
                    if (!isCompactLayout) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload", style = MaterialTheme.typography.titleSmall)
                    }
                }

                DropdownMenu(
                    expanded = uploadMenuExpanded,
                    onDismissRequest = { uploadMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null)
                        },
                        text = { Text("Choose Files (Multi-Select)") },
                        onClick = {
                            uploadMenuExpanded = false
                            onPickDocuments()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Outlined.Image, contentDescription = null)
                        },
                        text = { Text("Photos & Videos (Multi-Select)") },
                        onClick = {
                            uploadMenuExpanded = false
                            onPickMedia()
                        }
                    )
                }
            }
        }

        // On compact phones when browsing files, show clean second toolbar row for Grid/List + Sort
        if (isCompactLayout && showFileControls) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sort: ${sortField.label}${if (sortAscending) " ↑" else " ↓"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewModeToggle(
                        viewMode = viewMode,
                        onViewModeChange = onViewModeChange
                    )
                    SortMenuButton(
                        expanded = sortMenuExpanded,
                        sortField = sortField,
                        sortAscending = sortAscending,
                        onOpen = { sortMenuExpanded = true },
                        onDismiss = { sortMenuExpanded = false },
                        onSortChange = onSortChange
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = vaultColors.borderSubtle)
    }
}

@Composable
private fun ViewModeToggle(
    viewMode: ViewMode,
    onViewModeChange: (ViewMode) -> Unit
) {
    val vaultColors = LocalVaultColors.current
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(vaultColors.subtleSurface)
            .border(1.dp, vaultColors.border, RoundedCornerShape(8.dp))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { onViewModeChange(ViewMode.GRID) },
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    if (viewMode == ViewMode.GRID) MaterialTheme.colorScheme.surface
                    else Color.Transparent
                )
                .testTag("view_mode_grid")
        ) {
            Icon(
                imageVector = Icons.Outlined.GridView,
                contentDescription = "Grid view",
                tint = if (viewMode == ViewMode.GRID) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = { onViewModeChange(ViewMode.LIST) },
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    if (viewMode == ViewMode.LIST) MaterialTheme.colorScheme.surface
                    else Color.Transparent
                )
                .testTag("view_mode_list")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ViewList,
                contentDescription = "List view",
                tint = if (viewMode == ViewMode.LIST) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SortMenuButton(
    expanded: Boolean,
    sortField: SortField,
    sortAscending: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onSortChange: (SortField) -> Unit
) {
    val vaultColors = LocalVaultColors.current
    Box {
        IconButton(
            onClick = onOpen,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, vaultColors.border, RoundedCornerShape(8.dp))
                .testTag("sort_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Sort,
                contentDescription = "Sort files",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss
        ) {
            SortField.entries.forEach { field ->
                val active = sortField == field
                val directionTag = if (active) (if (sortAscending) " ↑" else " ↓") else ""
                DropdownMenuItem(
                    text = { Text("${field.label}$directionTag") },
                    trailingIcon = {
                        if (active) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    onClick = {
                        onDismiss()
                        onSortChange(field)
                    }
                )
            }
        }
    }
}
