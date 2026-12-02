package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.DemoDataProvider
import com.example.model.FileCategory
import com.example.model.VaultFile
import com.example.ui.theme.LocalVaultColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun InlinePreviewContent(
    file: VaultFile,
    cachedLocalPath: String?,
    isDownloadingPreview: Boolean,
    isDemoMode: Boolean,
    onFetchPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vaultColors = LocalVaultColors.current
    val localFile = cachedLocalPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    val demoDrawable = demoDrawableRes(file.demoPreviewKey)
    val category = file.fileCategory()
    val mime = file.mimeType.lowercase()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(vaultColors.subtleSurface)
            .border(1.dp, vaultColors.border, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        when {
            isDownloadingPreview -> {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                    Text(
                        "Fetching preview from Telegram…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // Image Preview
            demoDrawable != null -> {
                Image(
                    painter = painterResource(id = demoDrawable),
                    contentDescription = file.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    contentScale = ContentScale.Crop
                )
            }
            category == FileCategory.IMAGES && localFile != null -> {
                AsyncImage(
                    model = localFile,
                    contentDescription = file.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentScale = ContentScale.Fit
                )
            }
            // PDF Preview
            mime.contains("pdf") -> {
                if (localFile != null) {
                    LocalPdfPreview(localFile)
                } else if (isDemoMode) {
                    DemoPdfPreview()
                } else {
                    LoadPreviewPrompt(file.name, onFetchPreview)
                }
            }
            // Text / Code / Markdown Preview
            isTextLike(file) -> {
                val text = remember(localFile?.absolutePath, file.demoPreviewKey) {
                    when {
                        localFile != null -> runCatching {
                            localFile.readText().take(12_000)
                        }.getOrDefault("Unable to decode text file.")
                        isDemoMode -> DemoDataProvider.getDemoTextContent(file.demoPreviewKey)
                        else -> null
                    }
                }
                if (text != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    LoadPreviewPrompt(file.name, onFetchPreview)
                }
            }
            // Audio Player
            category == FileCategory.AUDIO -> {
                if (localFile != null) {
                    RealAudioPlayer(localFile = localFile, title = file.name)
                } else if (isDemoMode) {
                    DemoAudioPlayer(title = file.name)
                } else {
                    LoadPreviewPrompt(file.name, onFetchPreview)
                }
            }
            // Video Player
            category == FileCategory.VIDEOS -> {
                if (localFile != null) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoPath(localFile.absolutePath)
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                start()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                } else if (isDemoMode) {
                    DemoVideoPreview(file.name)
                } else {
                    LoadPreviewPrompt(file.name, onFetchPreview)
                }
            }
            // Archives or binary files
            isDemoMode && file.demoPreviewKey == "release_zip" -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = DemoDataProvider.getDemoTextContent(file.demoPreviewKey),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            else -> {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = categoryColor(category),
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Binary / ${category.label} preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun isTextLike(file: VaultFile): Boolean {
    val mime = file.mimeType.lowercase()
    val name = file.name.lowercase()
    return mime.startsWith("text/") ||
        mime.contains("json") ||
        mime.contains("xml") ||
        name.endsWith(".md") ||
        name.endsWith(".kt") ||
        name.endsWith(".java") ||
        name.endsWith(".ts") ||
        name.endsWith(".js") ||
        name.endsWith(".py") ||
        name.endsWith(".txt") ||
        name.endsWith(".json") ||
        name.endsWith(".yaml") ||
        name.endsWith(".yml")
}

@Composable
private fun LoadPreviewPrompt(fileName: String, onFetchPreview: () -> Unit) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Preview \"$fileName\" from Telegram",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = onFetchPreview, shape = RoundedCornerShape(8.dp)) {
            Icon(Icons.Outlined.Download, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Load Preview")
        }
    }
}

@Composable
private fun LocalPdfPreview(pdfFile: File) {
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(1) }

    val bitmap by produceState<Bitmap?>(initialValue = null, pdfFile.absolutePath, pageIndex) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        pageCount = renderer.pageCount.coerceAtLeast(1)
                        val idx = pageIndex.coerceIn(0, pageCount - 1)
                        renderer.openPage(idx).use { page ->
                            val bmp = Bitmap.createBitmap(
                                page.width.coerceAtLeast(1),
                                page.height.coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }.getOrNull()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF Page ${pageIndex + 1}",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Rendering PDF…", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { if (pageIndex > 0) pageIndex-- },
                enabled = pageIndex > 0
            ) { Text("Prev") }
            Text("Page ${pageIndex + 1} / $pageCount", style = MaterialTheme.typography.labelSmall)
            OutlinedButton(
                onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                enabled = pageIndex < pageCount - 1
            ) { Text("Next") }
        }
    }
}

@Composable
private fun DemoPdfPreview() {
    val pages = remember { DemoDataProvider.getDemoPdfPages() }
    var pageIdx by remember { mutableIntStateOf(0) }
    val (header, body) = pages[pageIdx]
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = header,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { if (pageIdx > 0) pageIdx-- },
                enabled = pageIdx > 0
            ) { Text("Prev") }
            Text("${pageIdx + 1} / ${pages.size}", style = MaterialTheme.typography.labelSmall)
            OutlinedButton(
                onClick = { if (pageIdx < pages.lastIndex) pageIdx++ },
                enabled = pageIdx < pages.lastIndex
            ) { Text("Next") }
        }
    }
}

@Composable
private fun RealAudioPlayer(localFile: File, title: String) {
    var isPlaying by remember(localFile.absolutePath) { mutableStateOf(false) }
    var isPrepared by remember(localFile.absolutePath) { mutableStateOf(false) }
    var audioError by remember(localFile.absolutePath) { mutableStateOf<String?>(null) }
    val player = remember(localFile.absolutePath) { MediaPlayer() }

    DisposableEffect(player, localFile.absolutePath) {
        isPrepared = false
        isPlaying = false
        audioError = null
        player.setOnPreparedListener { isPrepared = true }
        player.setOnCompletionListener { isPlaying = false }
        player.setOnErrorListener { _, _, _ ->
            isPrepared = false
            isPlaying = false
            audioError = "Unable to decode audio file."
            true
        }
        runCatching {
            player.setDataSource(localFile.absolutePath)
            player.prepareAsync()
        }.onFailure {
            audioError = "Unable to open audio file."
        }
        onDispose {
            runCatching { player.release() }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconButton(
            onClick = {
                if (!isPrepared) return@IconButton
                if (isPlaying) {
                    player.pause()
                    isPlaying = false
                } else {
                    player.start()
                    isPlaying = true
                }
            },
            enabled = isPrepared && audioError == null,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (isPrepared && audioError == null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                )
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = if (isPrepared && audioError == null) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                text = when {
                    audioError != null -> audioError!!
                    !isPrepared -> "Preparing audio…"
                    isPlaying -> "Playing audio…"
                    else -> "Ready to play"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (audioError != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DemoAudioPlayer(title: String) {
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0.24f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (isPlaying) {
            delay(150L)
            progress = (progress + 0.03f) % 1f
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = { isPlaying = !isPlaying },
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Pause demo audio" else "Play demo audio",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    if (isPlaying) "Playing ambient preview (Demo)" else "Paused · 02:14",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Outlined.AudioFile, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun DemoVideoPreview(title: String) {
    var isPlaying by remember { mutableStateOf(false) }
    var frameStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(200L)
            frameStep = (frameStep + 1) % 100
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.VideoFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            if (isPlaying) "Playing demo stream · 00:${String.format(Locale.US, "%02d", frameStep % 60)}"
            else "1080p MP4 Demo Preview",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = { isPlaying = !isPlaying },
            shape = RoundedCornerShape(8.dp)
        ) {
            Icon(
                if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                null,
                Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(if (isPlaying) "Pause" else "Preview Video")
        }
    }
}
