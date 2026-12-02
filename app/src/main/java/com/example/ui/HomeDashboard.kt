package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FileCategory
import com.example.model.NavSection
import com.example.model.SyncState
import com.example.model.TelegramAccountConfig
import com.example.model.VaultFile
import com.example.model.VaultFolder
import com.example.ui.components.ConnectionStatusBadge
import com.example.ui.components.FileThumbnail
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.StarAmber
import com.example.ui.theme.StatusConnected
import com.example.util.FormatUtils
import com.google.firebase.Timestamp
import java.util.Locale

@Composable
fun HomeDashboard(
    config: TelegramAccountConfig,
    files: List<VaultFile>,
    folders: List<VaultFolder>,
    cachedPreviewPaths: Map<String, String>,
    syncState: SyncState,
    isLoading: Boolean,
    isCompactLayout: Boolean,
    onSelectSection: (NavSection) -> Unit,
    onOpenPreview: (VaultFile) -> Unit,
    onUploadFiles: () -> Unit,
    onUploadMedia: () -> Unit,
    onOpenSettings: () -> Unit,
    onSyncSavedMessages: () -> Unit,
    onCreateFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vaultColors = LocalVaultColors.current
    val activeFiles = remember(files) { files.filterNot { it.trashed } }
    val trashedFiles = remember(files) { files.filter { it.trashed } }
    val starredCount = remember(activeFiles) { activeFiles.count { it.starred } }
    val totalActiveBytes = remember(activeFiles) { activeFiles.sumOf { it.size } }
    val quotaBytes = remember(totalActiveBytes) { computeQuotaTierBytes(totalActiveBytes) }
    val usedPercent = remember(totalActiveBytes, quotaBytes) {
        if (quotaBytes <= 0L) 0f
        else ((totalActiveBytes.toDouble() / quotaBytes.toDouble()) * 100.0).toFloat().coerceIn(0f, 100f)
    }

    val categoryBreakdown = remember(activeFiles) {
        FileCategory.entries.map { category ->
            val items = activeFiles.filter { it.fileCategory() == category }
            CategoryStat(
                category = category,
                count = items.size,
                bytes = items.sumOf { it.size }
            )
        }
    }

    val folderCounts = remember(activeFiles) {
        activeFiles.groupingBy { it.folderId }.eachCount()
    }

    val recentFiles = remember(activeFiles) {
        activeFiles.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }.take(5)
    }

    if (isLoading && files.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(strokeWidth = 2.dp)
        }
        return
    }

    val horizontalPad = if (isCompactLayout) 16.dp else 24.dp

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_dashboard"),
        contentPadding = PaddingValues(
            start = horizontalPad,
            end = horizontalPad,
            top = 18.dp,
            bottom = 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Greeting + Status + Quick Upload Strip
        item(key = "home_hero") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Overview",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ConnectionStatusBadge(
                        isDemoMode = config.demoMode,
                        isConnected = config.isSessionAuthorized,
                        accountLabel = config.accountLabel
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (config.isSessionAuthorized && !config.demoMode) {
                        OutlinedButton(
                            onClick = onSyncSavedMessages,
                            enabled = syncState !is SyncState.Syncing,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("home_sync_button")
                        ) {
                            if (syncState is SyncState.Syncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Outlined.Sync, contentDescription = "Sync", modifier = Modifier.size(17.dp))
                            }
                            if (!isCompactLayout) {
                                Spacer(Modifier.width(6.dp))
                                Text("Sync")
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("home_connect_button")
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isCompactLayout) "Account" else "Connect Telegram")
                        }
                    }
                }
            }
        }

        // Primary Storage Usage Widget (% Used + Ring + Category Bar)
        item(key = "home_storage_widget") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, vaultColors.border, RoundedCornerShape(14.dp))
                    .testTag("home_storage_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        StorageUsageRing(
                            percent = usedPercent,
                            ringTrackColor = vaultColors.subtleSurface,
                            ringProgressColor = if (config.isSessionAuthorized && !config.demoMode) {
                                StatusConnected
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(82.dp)
                        )

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "STORAGE USED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f%% used", usedPercent),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(totalActiveBytes)} of ${FormatUtils.formatBytes(quotaBytes)} vault tier · ${activeFiles.size} files",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Telegram single-file limit: 2.00 GB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Segmented Category Bar
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(vaultColors.subtleSurface)
                        ) {
                            if (totalActiveBytes > 0L) {
                                categoryBreakdown.filter { it.bytes > 0L }.forEach { stat ->
                                    val fraction = (stat.bytes.toFloat() / totalActiveBytes.toFloat()).coerceAtLeast(0.03f)
                                    Box(
                                        modifier = Modifier
                                            .weight(fraction)
                                            .height(8.dp)
                                            .background(categoryColor(stat.category))
                                    )
                                }
                            }
                        }

                        // Compact Legend Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            categoryBreakdown.take(3).forEach { stat ->
                                LegendDot(
                                    color = categoryColor(stat.category),
                                    label = "${stat.category.label} ${FormatUtils.formatBytes(stat.bytes)}",
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }

                    // Primary Multi-File Upload Shortcuts inside Hero
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onUploadFiles,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("home_upload_files_button")
                        ) {
                            Icon(Icons.Outlined.CloudUpload, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Upload Files")
                        }
                        OutlinedButton(
                            onClick = onUploadMedia,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("home_upload_media_button")
                        ) {
                            Icon(Icons.Outlined.Image, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Photos & Video")
                        }
                    }
                }
            }
        }

        // Quick Shortcuts Grid (All Files, Recent, Starred, Trash)
        item(key = "home_shortcuts") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "QUICK SHORTCUTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val shortcutItems = listOf(
                    ShortcutCardData(
                        title = "All Files",
                        subtitle = "${activeFiles.size} items",
                        icon = Icons.Outlined.FolderOpen,
                        accent = MaterialTheme.colorScheme.primary,
                        section = NavSection.AllFiles,
                        tag = "shortcut_all_files"
                    ),
                    ShortcutCardData(
                        title = "Recent",
                        subtitle = "Latest ${activeFiles.size.coerceAtMost(12)}",
                        icon = Icons.Outlined.AccessTime,
                        accent = Color(0xFF0EA5E9),
                        section = NavSection.Recent,
                        tag = "shortcut_recent"
                    ),
                    ShortcutCardData(
                        title = "Starred",
                        subtitle = "$starredCount pinned",
                        icon = Icons.Outlined.StarOutline,
                        accent = StarAmber,
                        section = NavSection.Starred,
                        tag = "shortcut_starred"
                    ),
                    ShortcutCardData(
                        title = "Trash",
                        subtitle = "${trashedFiles.size} deleted",
                        icon = Icons.Outlined.DeleteOutline,
                        accent = MaterialTheme.colorScheme.error,
                        section = NavSection.Trash,
                        tag = "shortcut_trash"
                    )
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth >= 680.dp) 4 else 2
                    val rows = shortcutItems.chunked(columns)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { item ->
                                    ShortcutCard(
                                        data = item,
                                        onClick = { onSelectSection(item.section) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Categories Breakdown Widgets
        item(key = "home_categories") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "CATEGORIES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(categoryBreakdown, key = { it.category.name }) { stat ->
                        val color = categoryColor(stat.category)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .width(148.dp)
                                .border(1.dp, vaultColors.border, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectSection(NavSection.Category(stat.category)) }
                                .testTag("home_category_${stat.category.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(color.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(stat.category),
                                        contentDescription = null,
                                        tint = color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = stat.category.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${stat.count} · ${FormatUtils.formatBytes(stat.bytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Folders Shelf Widget
        item(key = "home_folders") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FOLDERS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onCreateFolder) {
                        Icon(Icons.Outlined.CreateNewFolder, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Folder")
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        val tint = FormatUtils.parseHexColor(folder.colorHex, MaterialTheme.colorScheme.primary)
                        val count = folderCounts[folder.id] ?: 0
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .width(164.dp)
                                .border(1.dp, vaultColors.border, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectSection(NavSection.Folder(folder.id)) }
                                .testTag("home_folder_${folder.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.Folder, null, tint = tint, modifier = Modifier.size(18.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$count ${if (count == 1) "file" else "files"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    item(key = "home_new_folder_card") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = vaultColors.subtleSurface,
                            modifier = Modifier
                                .width(140.dp)
                                .border(1.dp, vaultColors.border, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onCreateFolder)
                                .testTag("home_new_folder_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp).height(36.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Add,
                                    contentDescription = "New Folder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "New Folder",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Files Strip
        if (recentFiles.isNotEmpty()) {
            item(key = "home_recent_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RECENT FILES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { onSelectSection(NavSection.Recent) }) {
                        Text("View All")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(15.dp))
                    }
                }
            }

            items(recentFiles, key = { "recent_${it.id}" }) { file ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, vaultColors.border, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenPreview(file) }
                        .testTag("home_recent_file_${file.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FileThumbnail(
                            file = file,
                            cachedLocalPath = cachedPreviewPaths[file.id],
                            iconSize = 20.dp,
                            modifier = Modifier.size(44.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(file.size)} · ${FormatUtils.formatShortDate(file.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = "Open file",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        item(key = "home_bottom_spacer") {
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

private data class CategoryStat(
    val category: FileCategory,
    val count: Int,
    val bytes: Long
)

private data class ShortcutCardData(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val section: NavSection,
    val tag: String
)

@Composable
private fun ShortcutCard(
    data: ShortcutCardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vaultColors = LocalVaultColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .border(1.dp, vaultColors.border, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(data.tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(data.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = data.icon,
                    contentDescription = null,
                    tint = data.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = data.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StorageUsageRing(
    percent: Float,
    ringTrackColor: Color,
    ringProgressColor: Color,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 8.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = ringTrackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringProgressColor,
                startAngle = -90f,
                sweepAngle = (percent / 100f).coerceIn(0f, 1f) * 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "${percent.toInt()}%",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun computeQuotaTierBytes(usedBytes: Long): Long {
    val mb = 1024L * 1024L
    val gb = 1024L * mb
    val tiers = listOf(100L * mb, 500L * mb, 2L * gb, 10L * gb, 50L * gb, 250L * gb, 1024L * gb)
    return tiers.firstOrNull { usedBytes < (it * 0.9).toLong() } ?: (usedBytes * 2L).coerceAtLeast(1024L * gb)
}
