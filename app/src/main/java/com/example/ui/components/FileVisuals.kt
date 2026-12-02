package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.FileCategory
import com.example.model.VaultFile
import com.example.ui.theme.CategoryArchiveColor
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryDocColor
import com.example.ui.theme.CategoryImageColor
import com.example.ui.theme.CategoryVideoColor
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusDemo
import java.io.File

fun categoryColor(category: FileCategory): Color = when (category) {
    FileCategory.DOCUMENTS -> CategoryDocColor
    FileCategory.IMAGES -> CategoryImageColor
    FileCategory.VIDEOS -> CategoryVideoColor
    FileCategory.AUDIO -> CategoryAudioColor
    FileCategory.ARCHIVES -> CategoryArchiveColor
}

fun categoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.DOCUMENTS -> Icons.Outlined.Description
    FileCategory.IMAGES -> Icons.Outlined.Image
    FileCategory.VIDEOS -> Icons.Outlined.VideoFile
    FileCategory.AUDIO -> Icons.Outlined.AudioFile
    FileCategory.ARCHIVES -> Icons.Outlined.FolderZip
}

fun demoDrawableRes(demoPreviewKey: String?): Int? = when (demoPreviewKey) {
    "arch_diagram" -> R.drawable.img_demo_architecture_1796234972105
    "workspace_photo" -> R.drawable.img_demo_workspace_1796234972680
    else -> null
}

@Composable
fun FileThumbnail(
    file: VaultFile,
    cachedLocalPath: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp
) {
    val vaultColors = LocalVaultColors.current
    val category = file.fileCategory()
    val accent = categoryColor(category)
    val demoRes = demoDrawableRes(file.demoPreviewKey)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(vaultColors.subtleSurface)
            .border(1.dp, vaultColors.borderSubtle, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        when {
            cachedLocalPath != null && category == FileCategory.IMAGES && File(cachedLocalPath).exists() -> {
                AsyncImage(
                    model = File(cachedLocalPath),
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            demoRes != null -> {
                Image(
                    painter = painterResource(id = demoRes),
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .size(iconSize + 18.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = category.label,
                        tint = accent,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
    }
}

@Composable
fun ConnectionStatusBadge(
    isDemoMode: Boolean,
    isConnected: Boolean,
    accountLabel: String,
    modifier: Modifier = Modifier
) {
    val dotColor = when {
        isDemoMode -> StatusDemo
        isConnected -> StatusConnected
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when {
        isDemoMode -> "Demo Mode"
        isConnected -> accountLabel
        else -> "Not Connected"
    }
    val vaultColors = LocalVaultColors.current

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(vaultColors.subtleSurface)
            .border(1.dp, vaultColors.border, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
