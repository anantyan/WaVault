package com.anantyan.wavault.feature.chatdetail

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anantyan.wavault.core.model.AttachmentViewerKind
import com.anantyan.wavault.core.model.DocumentFileSupport
import com.anantyan.wavault.core.model.VCardContact
import com.anantyan.wavault.core.model.VCardParser
import com.anantyan.wavault.core.ui.component.WaVaultAvatar
import com.anantyan.wavault.core.ui.theme.tabular
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

private sealed interface AttachmentLoadState {
    data object Loading : AttachmentLoadState
    data class Ready(val file: File) : AttachmentLoadState
    data class Error(val message: String) : AttachmentLoadState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentViewerScreen(
    kind: AttachmentViewerKind,
    filePath: String,
    sender: String?,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val loadState by produceState<AttachmentLoadState>(
        initialValue = AttachmentLoadState.Loading,
        filePath,
        context,
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val baseChatsDir = File(context.filesDir, "chats").canonicalFile
                val target = File(filePath).canonicalFile
                val insideChatsDir = target.path.startsWith(baseChatsDir.path + File.separator)
                if (insideChatsDir && target.isFile) {
                    AttachmentLoadState.Ready(target)
                } else {
                    AttachmentLoadState.Error("Berkas tidak ditemukan di penyimpanan arsip.")
                }
            }.getOrElse { err ->
                AttachmentLoadState.Error(err.message ?: "Gagal membuka berkas lampiran.")
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (val current = loadState) {
            AttachmentLoadState.Loading -> {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is AttachmentLoadState.Error -> {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Lampiran") },
                            navigationIcon = {
                                IconButton(onClick = onNavigateBack) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Kembali",
                                    )
                                }
                            },
                        )
                    },
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        FilledTonalButton(onClick = onNavigateBack) {
                            Text("Kembali")
                        }
                    }
                }
            }

            is AttachmentLoadState.Ready -> {
                val activeFile = current.file
                val launchExternal: () -> Unit = {
                    openWithExternalApp(context, activeFile) { err ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                    }
                }

                when (kind) {
                    AttachmentViewerKind.IMAGE -> FullScreenImageViewer(
                        file = activeFile,
                        sender = sender,
                        context = context,
                        onClose = onNavigateBack,
                    )

                    AttachmentViewerKind.VIDEO -> FullScreenVideoPlayer(
                        file = activeFile,
                        context = context,
                        onClose = onNavigateBack,
                    )

                    AttachmentViewerKind.PDF -> InAppPdfViewerOverlay(
                        file = activeFile,
                        onOpenExternal = launchExternal,
                        onClose = onNavigateBack,
                    )

                    AttachmentViewerKind.VCARD -> InAppVCardViewerOverlay(
                        file = activeFile,
                        onCopyText = { label, value ->
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
                            coroutineScope.launch { snackbarHostState.showSnackbar("$label disalin") }
                        },
                        onShowMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onOpenExternal = launchExternal,
                        onClose = onNavigateBack,
                    )

                    AttachmentViewerKind.TEXT -> InAppTextViewerOverlay(
                        file = activeFile,
                        onOpenExternal = launchExternal,
                        onClose = onNavigateBack,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        )
    }
}

@Composable
private fun FullScreenImageViewer(
    file: File,
    sender: String?,
    context: Context,
    onClose: () -> Unit,
) {
    var scale by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var offset by remember(file.absolutePath) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .pointerInput(file.absolutePath) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val updatedScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = updatedScale
                    offset = if (updatedScale <= 1f) {
                        Offset.Zero
                    } else {
                        val maxX = (size.width * (updatedScale - 1f)) / 2f
                        val maxY = (size.height * (updatedScale - 1f)) / 2f
                        Offset(
                            x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y).coerceIn(-maxY, maxY),
                        )
                    }
                }
            }
            .pointerInput(file.absolutePath) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            },
    ) {
        val request = remember(file) {
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(false)
                .build()
        }

        AsyncImage(
            model = request,
            contentDescription = "Gambar dari ${sender ?: "obrolan"}",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Tutup penampil gambar",
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun FullScreenVideoPlayer(
    file: File,
    context: Context,
    onClose: () -> Unit,
) {
    val exoPlayer = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        exoPlayer.pause()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                }
            },
            update = { view ->
                view.player = exoPlayer
            },
            modifier = Modifier.fillMaxSize(),
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Tutup pemutar video",
                tint = Color.White,
            )
        }
    }
}

private class PdfSession(
    val descriptor: ParcelFileDescriptor,
    val renderer: PdfRenderer,
) {
    private val lock = Any()

    @Volatile
    private var closed = false

    val pageCount: Int
        get() = synchronized(lock) { if (closed) 0 else renderer.pageCount }

    fun renderPage(index: Int, maxWidthPx: Int = 1440): ImageBitmap? = synchronized(lock) {
        if (closed || index < 0 || index >= renderer.pageCount) return null
        return renderer.openPage(index).use { page ->
            val scale = (maxWidthPx.toFloat() / page.width.coerceAtLeast(1)).coerceIn(0.5f, 2.5f)
            val width = (page.width * scale).toInt().coerceIn(1, maxWidthPx)
            val height = (page.height * scale).toInt().coerceAtLeast(1)
            val bitmap = createBitmap(width, height)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap.asImageBitmap()
        }
    }

    fun closeSafely() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InAppPdfViewerOverlay(
    file: File,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    var session by remember(file.absolutePath) { mutableStateOf<PdfSession?>(null) }
    var pageCount by remember(file.absolutePath) { mutableIntStateOf(0) }
    var pageIndex by rememberSaveable(file.absolutePath) { mutableIntStateOf(0) }
    var renderedBitmap by remember(file.absolutePath) { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember(file.absolutePath) { mutableStateOf(true) }
    var errorText by remember(file.absolutePath) { mutableStateOf<String?>(null) }

    DisposableEffect(file.absolutePath) {
        onDispose {
            val active = session
            session = null
            if (active != null) {
                CoroutineScope(Dispatchers.IO).launch { active.closeSafely() }
            }
        }
    }

    LaunchedEffect(file.absolutePath) {
        isLoading = true
        errorText = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = try {
                    PdfRenderer(pfd)
                } catch (t: Throwable) {
                    runCatching { pfd.close() }
                    throw t
                }
                PdfSession(pfd, renderer)
            }
        }
        opened.fold(
            onSuccess = { newSession ->
                session = newSession
                pageCount = newSession.pageCount
                if (pageCount == 0) {
                    isLoading = false
                    errorText = "Dokumen PDF tidak memiliki halaman."
                }
            },
            onFailure = { err ->
                isLoading = false
                errorText = if (err is SecurityException) {
                    "PDF ini dilindungi kata sandi dan tidak dapat dipratinjau di dalam aplikasi."
                } else {
                    "Berkas PDF rusak atau tidak didukung."
                }
            },
        )
    }

    LaunchedEffect(session, pageIndex, pageCount) {
        val active = session ?: return@LaunchedEffect
        if (pageCount <= 0) return@LaunchedEffect
        val boundedIndex = pageIndex.coerceIn(0, pageCount - 1)
        isLoading = true
        val result = withContext(Dispatchers.IO) {
            runCatching { active.renderPage(boundedIndex) }
        }
        isLoading = false
        result.fold(
            onSuccess = { bmp -> renderedBitmap = bmp },
            onFailure = { errorText = "Gagal merender halaman PDF." },
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (pageCount > 0) {
                                Text(
                                    text = "Hal ${pageIndex + 1} / $pageCount",
                                    style = MaterialTheme.typography.labelSmall.tabular,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup penampil PDF",
                            )
                        }
                    },
                    actions = {
                        TextButton(onClick = onOpenExternal) {
                            Text("Buka di App Lain")
                        }
                    },
                )
            },
            bottomBar = {
                if (pageCount > 1) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalIconButton(
                                onClick = { if (pageIndex > 0) pageIndex-- },
                                enabled = pageIndex > 0 && !isLoading,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Halaman sebelumnya",
                                )
                            }
                            Text(
                                text = "Hal ${pageIndex + 1} / $pageCount",
                                style = MaterialTheme.typography.labelLarge.tabular,
                            )
                            FilledTonalIconButton(
                                onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                                enabled = pageIndex < pageCount - 1 && !isLoading,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Halaman berikutnya",
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    errorText != null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = errorText!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            Button(onClick = onOpenExternal) {
                                Text("Buka di App Lain")
                            }
                        }
                    }

                    renderedBitmap != null -> {
                        Image(
                            bitmap = renderedBitmap!!,
                            contentDescription = "Halaman PDF ${pageIndex + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                        )
                    }
                }

                if (isLoading && errorText == null) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

private data class TextPreviewState(
    val content: String,
    val isTruncated: Boolean,
    val errorMessage: String? = null,
)

private const val MAX_INLINE_TEXT_BYTES = 512 * 1024

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InAppTextViewerOverlay(
    file: File,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    val fileSize = remember(file.absolutePath) { file.length() }
    val previewState by produceState<TextPreviewState?>(initialValue = null, file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val totalSize = file.length()
                val truncated = totalSize > MAX_INLINE_TEXT_BYTES
                val bytesToRead = minOf(totalSize, MAX_INLINE_TEXT_BYTES.toLong()).toInt()
                val buffer = ByteArray(bytesToRead)
                FileInputStream(file).use { stream ->
                    var offset = 0
                    while (offset < bytesToRead) {
                        val read = stream.read(buffer, offset, bytesToRead - offset)
                        if (read <= 0) break
                        offset += read
                    }
                    TextPreviewState(
                        content = String(buffer, 0, offset, Charsets.UTF_8),
                        isTruncated = truncated,
                    )
                }
            }.getOrElse { err ->
                TextPreviewState(
                    content = "",
                    isTruncated = false,
                    errorMessage = err.message ?: "Gagal membaca isi berkas.",
                )
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = DocumentFileSupport.formatFileSizeBytes(fileSize),
                                style = MaterialTheme.typography.labelSmall.tabular,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup pratinjau teks",
                            )
                        }
                    },
                    actions = {
                        TextButton(onClick = onOpenExternal) {
                            Text("Buka di App Lain")
                        }
                    },
                )
            },
        ) { innerPadding ->
            val current = previewState
            when {
                current == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                current.errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = current.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (current.isTruncated) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Pratinjau dibatasi hingga 512 KB pertama. Gunakan \"Buka di App Lain\" untuk melihat seluruh isi berkas.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        SelectionContainer {
                            Text(
                                text = current.content.ifEmpty { "(Berkas kosong)" },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_INLINE_VCARD_BYTES = 2 * 1024 * 1024

private data class RenderedVCardContact(
    val contact: VCardContact,
    val photoBitmap: ImageBitmap?,
)

private sealed interface VCardViewerState {
    data object Loading : VCardViewerState
    data class Ready(val contacts: List<RenderedVCardContact>) : VCardViewerState
    data class Error(val message: String) : VCardViewerState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InAppVCardViewerOverlay(
    file: File,
    onCopyText: (label: String, value: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var zoomedPhoto by remember(file.absolutePath) { mutableStateOf<ImageBitmap?>(null) }

    BackHandler(enabled = zoomedPhoto != null) {
        zoomedPhoto = null
    }

    val state by produceState<VCardViewerState>(initialValue = VCardViewerState.Loading, file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (file.length() > MAX_INLINE_VCARD_BYTES) {
                    return@runCatching VCardViewerState.Error(
                        "Berkas kontak terlalu besar untuk dipratinjau. Gunakan \"Buka di App Lain\".",
                    )
                }
                val raw = file.readText(Charsets.UTF_8)
                val parsed = VCardParser.parse(rawText = raw, fallbackName = file.nameWithoutExtension)
                if (parsed.isEmpty()) {
                    VCardViewerState.Error("Data kontak .vcf kosong atau tidak dikenali.")
                } else {
                    val rendered = parsed.map { contact ->
                        val bitmap = contact.photoBytes?.let { bytes ->
                            decodeDownsampledImageBitmap(bytes, maxSidePx = 512)
                        }
                        RenderedVCardContact(contact = contact, photoBitmap = bitmap)
                    }
                    VCardViewerState.Ready(rendered)
                }
            }.getOrElse { err ->
                VCardViewerState.Error(err.message ?: "Gagal membaca berkas kontak.")
            }
        }
    }

    val contactCount = (state as? VCardViewerState.Ready)?.contacts?.size ?: 0
    val subtitleText = if (contactCount > 1) {
        "$contactCount kontak • ${file.name}"
    } else {
        file.name
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = "Kartu Kontak",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onClose) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup kartu kontak",
                                )
                            }
                        },
                        actions = {
                            TextButton(onClick = onOpenExternal) {
                                Text("Buka di App Lain")
                            }
                        },
                    )
                },
            ) { innerPadding ->
                when (val current = state) {
                    VCardViewerState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    is VCardViewerState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = current.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            FilledTonalButton(onClick = onOpenExternal) {
                                Text("Buka di App Lain")
                            }
                        }
                    }

                    is VCardViewerState.Ready -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            current.contacts.forEach { entry ->
                                val contact = entry.contact
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (entry.photoBitmap != null) {
                                        Image(
                                            bitmap = entry.photoBitmap,
                                            contentDescription = "Foto ${contact.fullName}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(96.dp)
                                                .clip(CircleShape)
                                                .clickable { zoomedPhoto = entry.photoBitmap },
                                        )
                                    } else {
                                        WaVaultAvatar(
                                            title = contact.fullName,
                                            size = 96.dp,
                                        )
                                    }

                                    Text(
                                        text = contact.fullName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        textAlign = TextAlign.Center,
                                    )

                                    val roleOrg = listOfNotNull(contact.title, contact.organization)
                                        .joinToString(" • ")
                                    if (roleOrg.isNotEmpty()) {
                                        Text(
                                            text = roleOrg,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }

                                    val hasDetails = contact.phones.isNotEmpty() ||
                                        contact.emails.isNotEmpty() ||
                                        !contact.note.isNullOrBlank()
                                    if (hasDetails) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column {
                                                var needsDivider = false

                                                contact.phones.forEach { phone ->
                                                    if (needsDivider) {
                                                        HorizontalDivider(
                                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                                        )
                                                    }
                                                    needsDivider = true
                                                    val meta = listOfNotNull(
                                                        phone.label,
                                                        if (phone.whatsappId != null) "WhatsApp" else null,
                                                    ).joinToString(" • ")
                                                    ListItem(
                                                        leadingContent = {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Phone,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                            )
                                                        },
                                                        headlineContent = {
                                                            SelectionContainer {
                                                                Text(
                                                                    text = phone.number,
                                                                    style = MaterialTheme.typography.bodyLarge.tabular,
                                                                )
                                                            }
                                                        },
                                                        supportingContent = meta.takeIf { it.isNotEmpty() }?.let { labelText ->
                                                            {
                                                                Text(
                                                                    text = labelText,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                )
                                                            }
                                                        },
                                                        trailingContent = {
                                                            Row {
                                                                IconButton(
                                                                    onClick = { onCopyText("Nomor telepon", phone.number) },
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.ContentCopy,
                                                                        contentDescription = "Salin nomor",
                                                                    )
                                                                }
                                                                IconButton(
                                                                    onClick = {
                                                                        try {
                                                                            val dialIntent = Intent(
                                                                                Intent.ACTION_DIAL,
                                                                                "tel:${Uri.encode(phone.number)}".toUri(),
                                                                            )
                                                                            context.startActivity(dialIntent)
                                                                        } catch (_: ActivityNotFoundException) {
                                                                            onShowMessage("Tidak ada aplikasi telepon tersedia.")
                                                                        }
                                                                    },
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.Call,
                                                                        contentDescription = "Hubungi nomor",
                                                                    )
                                                                }
                                                            }
                                                        },
                                                        colors = ListItemDefaults.colors(
                                                            containerColor = Color.Transparent,
                                                        ),
                                                    )
                                                }

                                                contact.emails.forEach { email ->
                                                    if (needsDivider) {
                                                        HorizontalDivider(
                                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                                        )
                                                    }
                                                    needsDivider = true
                                                    ListItem(
                                                        leadingContent = {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Email,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                            )
                                                        },
                                                        headlineContent = {
                                                            SelectionContainer {
                                                                Text(
                                                                    text = email.value,
                                                                    style = MaterialTheme.typography.bodyLarge,
                                                                )
                                                            }
                                                        },
                                                        supportingContent = email.label?.let { labelText ->
                                                            {
                                                                Text(
                                                                    text = labelText,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                )
                                                            }
                                                        },
                                                        trailingContent = {
                                                            IconButton(
                                                                onClick = { onCopyText("Email", email.value) },
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.ContentCopy,
                                                                    contentDescription = "Salin email",
                                                                )
                                                            }
                                                        },
                                                        colors = ListItemDefaults.colors(
                                                            containerColor = Color.Transparent,
                                                        ),
                                                    )
                                                }

                                                contact.note?.let { noteText ->
                                                    if (needsDivider) {
                                                        HorizontalDivider(
                                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                                        )
                                                    }
                                                    ListItem(
                                                        leadingContent = {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Description,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        },
                                                        headlineContent = {
                                                            SelectionContainer {
                                                                Text(
                                                                    text = noteText,
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                )
                                                            }
                                                        },
                                                        colors = ListItemDefaults.colors(
                                                            containerColor = Color.Transparent,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = onOpenExternal,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Simpan ke Kontak")
                            }
                        }
                    }
                }
            }

            zoomedPhoto?.let { photo ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.9f))
                        .clickable { zoomedPhoto = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = photo,
                        contentDescription = "Pratinjau foto kontak",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                    )
                    IconButton(
                        onClick = { zoomedPhoto = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup foto",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private fun decodeDownsampledImageBitmap(
    bytes: ByteArray,
    maxSidePx: Int,
): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxSidePx || bounds.outHeight / sampleSize > maxSidePx) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)?.asImageBitmap()
}.getOrNull()

internal fun openWithExternalApp(
    context: Context,
    file: File,
    onError: (String) -> Unit,
) {
    try {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val mimeType = DocumentFileSupport.mimeTypeForFileName(file.name)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(viewIntent, file.name))
    } catch (_: ActivityNotFoundException) {
        onError("Tidak ada aplikasi terpasang yang dapat membuka berkas ini.")
    } catch (t: Throwable) {
        onError(t.message ?: "Gagal membuka berkas.")
    }
}
