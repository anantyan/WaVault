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
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anantyan.wavault.core.media.AudioPlaybackState
import com.anantyan.wavault.core.media.formatAudioDuration
import com.anantyan.wavault.core.media.formatPlaybackSpeedLabel
import com.anantyan.wavault.core.model.ChatMessage
import com.anantyan.wavault.core.model.DocumentFileSupport
import com.anantyan.wavault.core.model.LinkRiskLevel
import com.anantyan.wavault.core.model.LinkSafetyAnalyzer
import com.anantyan.wavault.core.model.LinkSafetyAssessment
import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.MessageContentFormatter
import com.anantyan.wavault.core.model.MessagePlaceholderType
import com.anantyan.wavault.core.model.SenderIdentityMatcher
import com.anantyan.wavault.core.model.VCardContact
import com.anantyan.wavault.core.model.VCardParser
import com.anantyan.wavault.core.ui.component.ChatBubbleSurface
import com.anantyan.wavault.core.ui.component.EmptyStateView
import com.anantyan.wavault.core.ui.component.WaVaultAvatar
import com.anantyan.wavault.core.ui.motion.WaVaultMotion
import com.anantyan.wavault.core.ui.theme.tabular
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.NumberFormat
import java.util.Locale

private data class ViewerMedia(
    val messageId: Long,
    val file: File,
    val sender: String?,
)

private data class ViewerVideo(
    val messageId: Long,
    val file: File,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    roomId: Long,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    targetMessageId: Long? = null,
    showBackButton: Boolean = true,
    onOpenSearch: (Long) -> Unit = {},
    viewModel: ChatDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(roomId, targetMessageId) {
        viewModel.setRoomAndTarget(roomId = roomId, targetMessageId = targetMessageId)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.stopAudio()
    }

    DisposableEffect(roomId) {
        onDispose {
            viewModel.stopAudio()
        }
    }

    val room by viewModel.room.collectAsStateWithLifecycle()
    val participants by viewModel.participants.collectAsStateWithLifecycle()
    val ownerIdentity by viewModel.ownerIdentity.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val highlightedMessageId by viewModel.highlightedMessageId.collectAsStateWithLifecycle()
    val lazyPagingItems = viewModel.messages.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val fallbackRoomDir = remember(roomId) { File(context.filesDir, "chats/$roomId") }

    var showIdentitySheet by remember { mutableStateOf(false) }
    var viewerMedia by remember { mutableStateOf<ViewerMedia?>(null) }
    var viewerVideo by remember { mutableStateOf<ViewerVideo?>(null) }
    var viewerPdfFile by remember { mutableStateOf<File?>(null) }
    var viewerVCardFile by remember { mutableStateOf<File?>(null) }
    var viewerTextFile by remember { mutableStateOf<File?>(null) }
    var pendingApkFile by remember { mutableStateOf<File?>(null) }
    var pendingLinkAssessment by remember { mutableStateOf<LinkSafetyAssessment?>(null) }
    var scrolledToTarget by rememberSaveable(roomId, targetMessageId) { mutableStateOf(false) }

    LaunchedEffect(roomId, targetMessageId, lazyPagingItems.itemCount) {
        if (targetMessageId != null && !scrolledToTarget && lazyPagingItems.itemCount > 0) {
            var matchIndex = -1
            for (i in 0 until lazyPagingItems.itemCount) {
                val item = lazyPagingItems.peek(i)
                if (item is ChatTimelineItem.MessageItem && item.message.id == targetMessageId) {
                    matchIndex = i
                    break
                }
            }
            if (matchIndex >= 0) {
                scrolledToTarget = true
                listState.scrollToItem(matchIndex)
                viewModel.scheduleHighlightClear()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
            topBar = {
                val roomTitle = room?.title ?: "Arsip #$roomId"
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            WaVaultAvatar(
                                title = roomTitle,
                                size = 36.dp,
                            )
                            Column {
                                Text(
                                    text = roomTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${formatChatCount(room?.messageCount ?: 0)} pesan",
                                    style = MaterialTheme.typography.labelSmall.tabular,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        if (showBackButton) {
                            IconButton(onClick = onNavigateBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Kembali",
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { onOpenSearch(roomId) }) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Cari di obrolan ini",
                            )
                        }
                        IconButton(onClick = { showIdentitySheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Identitas Saya",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
        ) { innerPadding ->
            val refreshLoadState = lazyPagingItems.loadState.refresh
            if (room == null || (lazyPagingItems.itemCount == 0 && refreshLoadState is LoadState.Loading)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                )
            } else if (refreshLoadState is LoadState.NotLoading && lazyPagingItems.itemCount == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateView(
                        icon = Icons.Rounded.Forum,
                        title = "Belum ada pesan",
                        description = "Percakapan yang diimpor ini tidak memiliki pesan untuk ditampilkan.",
                    )
                }
            } else {
                val mySenderName = room?.mySenderName
                val mediaDirPath = room?.mediaDirPath

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(innerPadding),
                    reverseLayout = true,
                    contentPadding = PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection) + 12.dp,
                        top = innerPadding.calculateTopPadding() + 12.dp,
                        end = innerPadding.calculateEndPadding(layoutDirection) + 12.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(
                        count = lazyPagingItems.itemCount,
                        key = lazyPagingItems.itemKey { item ->
                            when (item) {
                                is ChatTimelineItem.MessageItem -> "msg_${item.message.id}"
                                is ChatTimelineItem.DateHeader -> "date_${item.dayKey}"
                            }
                        },
                        contentType = lazyPagingItems.itemContentType { item ->
                            when (item) {
                                is ChatTimelineItem.DateHeader -> "date_header"
                                is ChatTimelineItem.MessageItem ->
                                    if (item.message.sender == null) "system_message" else "chat_message"
                            }
                        },
                    ) { index ->
                        when (val item = lazyPagingItems[index]) {
                            is ChatTimelineItem.DateHeader -> DateDividerPill(label = item.label)
                            is ChatTimelineItem.MessageItem -> {
                                val msg = item.message
                                val isHighlighted = msg.id == highlightedMessageId
                                if (msg.sender == null) {
                                    if (msg.content.isNotBlank()) {
                                        SystemMessageChip(
                                            text = msg.content,
                                            isHighlighted = isHighlighted,
                                        )
                                    }
                                } else {
                                    val isOutgoing = SenderIdentityMatcher.isOutgoing(
                                        sender = msg.sender,
                                        roomOverride = mySenderName,
                                        ownerPhoneNumber = ownerIdentity.first,
                                        ownerDisplayName = ownerIdentity.second,
                                    )
                                    val olderAbove = if (index + 1 < lazyPagingItems.itemCount) {
                                        lazyPagingItems.peek(index + 1)
                                    } else {
                                        null
                                    }
                                    val newerBelow = if (index > 0) {
                                        lazyPagingItems.peek(index - 1)
                                    } else {
                                        null
                                    }
                                    val isGroupedWithPrevious = isSameSenderCluster(item, olderAbove)
                                    val isGroupedWithNext = isSameSenderCluster(item, newerBelow)
                                    ChatMessageRow(
                                        message = msg,
                                        formattedTime = item.formattedTime,
                                        isOutgoing = isOutgoing,
                                        isGroupedWithPrevious = isGroupedWithPrevious,
                                        isGroupedWithNext = isGroupedWithNext,
                                        isHighlighted = isHighlighted,
                                        mediaDirPath = mediaDirPath,
                                        fallbackRoomDir = fallbackRoomDir,
                                        isDarkTheme = isDarkTheme,
                                        context = context,
                                        audioState = audioState,
                                        onImageClick = { file ->
                                            viewerMedia = ViewerMedia(
                                                messageId = msg.id,
                                                file = file,
                                                sender = msg.sender,
                                            )
                                        },
                                        onVideoClick = { file ->
                                            viewModel.stopAudio()
                                            viewerVideo = ViewerVideo(
                                                messageId = msg.id,
                                                file = file,
                                            )
                                        },
                                        onDocumentClick = { localFile ->
                                            if (localFile == null) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Berkas tidak ditemukan di penyimpanan lokal arsip.")
                                                }
                                            } else {
                                                when {
                                                    DocumentFileSupport.isPdf(localFile.name) -> viewerPdfFile = localFile
                                                    DocumentFileSupport.isVCard(localFile.name) -> viewerVCardFile = localFile
                                                    DocumentFileSupport.isInlineTextPreviewable(localFile.name) -> viewerTextFile = localFile
                                                    DocumentFileSupport.isApk(localFile.name) -> pendingApkFile = localFile
                                                    else -> openWithExternalApp(context, localFile) { err ->
                                                        coroutineScope.launch {
                                                            snackbarHostState.showSnackbar(err)
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onLinkClick = { rawUrl ->
                                            pendingLinkAssessment = LinkSafetyAnalyzer.assess(rawUrl)
                                        },
                                        onToggleAudio = { file ->
                                            viewModel.toggleAudio(msg.id, file)
                                        },
                                        onSeekAudio = { posMs ->
                                            viewModel.seekAudio(msg.id, posMs)
                                        },
                                        onCycleAudioSpeed = viewModel::cycleAudioSpeed,
                                    )
                                }
                            }

                            null -> Unit
                        }
                    }
                }
            }
        }

        if (showIdentitySheet) {
            ModalBottomSheet(
                onDismissRequest = { showIdentitySheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                ) {
                    Text(
                        text = "Tampilkan obrolan sebagai",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    val configuredSummary = listOf(
                        ownerIdentity.first,
                        ownerIdentity.second,
                    ).filter { it.isNotBlank() }.joinToString(" / ")
                    val autoLabel = if (configuredSummary.isNotEmpty()) {
                        "Otomatis (Pengaturan: $configuredSummary)"
                    } else {
                        "Otomatis (belum diatur di Pengaturan)"
                    }
                    IdentityOptionItem(
                        label = autoLabel,
                        selected = room?.mySenderName == null,
                        onClick = {
                            viewModel.selectMySenderName(null)
                            showIdentitySheet = false
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    participants.forEach { sender ->
                        IdentityOptionItem(
                            label = sender,
                            selected = room?.mySenderName == sender,
                            onClick = {
                                viewModel.selectMySenderName(sender)
                                showIdentitySheet = false
                            },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = viewerMedia != null,
            enter = WaVaultMotion.overlayEnterTransition(),
            exit = WaVaultMotion.overlayExitTransition(),
        ) {
            val activeMedia = viewerMedia
            if (activeMedia != null) {
                FullScreenImageViewer(
                    media = activeMedia,
                    context = context,
                    onClose = { viewerMedia = null },
                )
            }
        }

        AnimatedVisibility(
            visible = viewerVideo != null,
            enter = WaVaultMotion.overlayEnterTransition(),
            exit = WaVaultMotion.overlayExitTransition(),
        ) {
            val activeVideo = viewerVideo
            if (activeVideo != null) {
                FullScreenVideoPlayer(
                    video = activeVideo,
                    context = context,
                    onClose = { viewerVideo = null },
                )
            }
        }

        AnimatedVisibility(
            visible = viewerPdfFile != null,
            enter = WaVaultMotion.overlayEnterTransition(),
            exit = WaVaultMotion.overlayExitTransition(),
        ) {
            val activePdf = viewerPdfFile
            if (activePdf != null) {
                InAppPdfViewerOverlay(
                    file = activePdf,
                    onOpenExternal = {
                        openWithExternalApp(context, activePdf) { err ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                        }
                    },
                    onClose = { viewerPdfFile = null },
                )
            }
        }

        AnimatedVisibility(
            visible = viewerVCardFile != null,
            enter = WaVaultMotion.overlayEnterTransition(),
            exit = WaVaultMotion.overlayExitTransition(),
        ) {
            val activeVCard = viewerVCardFile
            if (activeVCard != null) {
                InAppVCardViewerOverlay(
                    file = activeVCard,
                    onCopyText = { label, value ->
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
                        coroutineScope.launch { snackbarHostState.showSnackbar("$label disalin") }
                    },
                    onShowMessage = { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    onOpenExternal = {
                        openWithExternalApp(context, activeVCard) { err ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                        }
                    },
                    onClose = { viewerVCardFile = null },
                )
            }
        }

        AnimatedVisibility(
            visible = viewerTextFile != null,
            enter = WaVaultMotion.overlayEnterTransition(),
            exit = WaVaultMotion.overlayExitTransition(),
        ) {
            val activeText = viewerTextFile
            if (activeText != null) {
                InAppTextViewerOverlay(
                    file = activeText,
                    onOpenExternal = {
                        openWithExternalApp(context, activeText) { err ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                        }
                    },
                    onClose = { viewerTextFile = null },
                )
            }
        }

        pendingLinkAssessment?.let { assessment ->
            LinkSafetyWarningDialog(
                assessment = assessment,
                onCopy = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("URL", assessment.normalizedUrl))
                    pendingLinkAssessment = null
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Tautan disalin")
                    }
                },
                onOpen = {
                    pendingLinkAssessment = null
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, assessment.normalizedUrl.toUri())
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Tidak ada browser untuk membuka tautan.")
                        }
                    }
                },
                onDismiss = { pendingLinkAssessment = null },
            )
        }

        pendingApkFile?.let { apkFile ->
            AlertDialog(
                onDismissRequest = { pendingApkFile = null },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                title = { Text("File Aplikasi (.apk) Berisiko") },
                text = {
                    Text(
                        "Berkas \"${apkFile.name}\" adalah paket installer Android (.apk). Pastikan Anda memercayai pengirim sebelum membukanya di installer sistem.",
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            pendingApkFile = null
                            openWithExternalApp(context, apkFile) { err ->
                                coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Tetap Buka")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingApkFile = null }) {
                        Text("Batal")
                    }
                },
            )
        }
    }
}

@Composable
private fun DateDividerPill(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SystemMessageChip(
    text: String,
    isHighlighted: Boolean,
) {
    val highlightColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
        } else {
            Color.Transparent
        },
        animationSpec = WaVaultMotion.standardSpring(),
        label = "SystemJumpHighlight",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (highlightColor.alpha > 0f) {
                    val radius = 16.dp.toPx()
                    drawRoundRect(
                        color = highlightColor,
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
            }
            .padding(horizontal = 24.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    formattedTime: String,
    isOutgoing: Boolean,
    isGroupedWithPrevious: Boolean,
    isGroupedWithNext: Boolean,
    isHighlighted: Boolean,
    mediaDirPath: String?,
    fallbackRoomDir: File,
    isDarkTheme: Boolean,
    context: Context,
    audioState: AudioPlaybackState,
    onImageClick: (File) -> Unit,
    onVideoClick: (File) -> Unit,
    onDocumentClick: (File?) -> Unit,
    onLinkClick: (String) -> Unit,
    onToggleAudio: (File) -> Unit,
    onSeekAudio: (Long) -> Unit,
    onCycleAudioSpeed: () -> Unit,
) {
    val localFile = remember(mediaDirPath, message.mediaRelativePath, fallbackRoomDir) {
        resolveLocalMediaFile(mediaDirPath, message.mediaRelativePath, fallbackRoomDir)
    }
    val highlightColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
        } else {
            Color.Transparent
        },
        animationSpec = WaVaultMotion.standardSpring(),
        label = "MessageJumpHighlight",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (highlightColor.alpha > 0f) {
                    val radius = 18.dp.toPx()
                    drawRoundRect(
                        color = highlightColor,
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
            }
            .padding(
                top = if (isGroupedWithPrevious) 1.dp else 5.dp,
                bottom = if (isGroupedWithNext) 1.dp else 2.dp,
            ),
    ) {
        ChatBubbleSurface(
            isOutgoing = isOutgoing,
            isGroupedWithPrevious = isGroupedWithPrevious,
            isGroupedWithNext = isGroupedWithNext,
            modifier = Modifier
                .align(if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart)
                .widthIn(max = 310.dp),
        ) {
            val senderName = message.sender
            if (!isOutgoing && !isGroupedWithPrevious && senderName != null) {
                Text(
                    text = senderName,
                    style = MaterialTheme.typography.labelMedium,
                    color = ChatDetailViewModel.senderAccentColor(senderName, isDarkTheme),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
            }

            when (message.mediaType) {
                MediaType.IMAGE -> {
                    if (localFile != null) {
                        val request = remember(localFile) {
                            ImageRequest.Builder(context)
                                .data(localFile)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = "Foto dari ${senderName ?: "obrolan"}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable { onImageClick(localFile) },
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    } else {
                        MediaAttachmentPill(
                            mediaType = MediaType.IMAGE,
                            label = message.mediaRelativePath ?: "Photo",
                        )
                    }
                }

                MediaType.STICKER -> {
                    if (localFile != null) {
                        val request = remember(localFile) {
                            ImageRequest.Builder(context)
                                .data(localFile)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = "Stiker dari ${senderName ?: "obrolan"}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(120.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable { onImageClick(localFile) },
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    } else {
                        MediaAttachmentPill(
                            mediaType = MediaType.STICKER,
                            label = message.mediaRelativePath ?: "Sticker",
                        )
                    }
                }

                MediaType.AUDIO -> {
                    if (localFile != null) {
                        VoiceNoteBubblePlayer(
                            isActive = audioState.activeMessageId == message.id,
                            isPlaying = audioState.activeMessageId == message.id && audioState.isPlaying,
                            positionMs = if (audioState.activeMessageId == message.id) audioState.positionMs else 0L,
                            durationMs = if (audioState.activeMessageId == message.id) audioState.durationMs else 0L,
                            speed = audioState.speed,
                            errorMessage = if (audioState.activeMessageId == message.id) audioState.errorMessage else null,
                            onTogglePlay = { onToggleAudio(localFile) },
                            onSeekTo = onSeekAudio,
                            onCycleSpeed = onCycleAudioSpeed,
                        )
                    } else {
                        MediaAttachmentPill(
                            mediaType = MediaType.AUDIO,
                            label = message.mediaRelativePath ?: "Voice note",
                        )
                    }
                }

                MediaType.VIDEO -> {
                    if (localFile != null) {
                        VideoPreviewCard(
                            label = message.mediaRelativePath ?: "Video",
                            senderName = senderName,
                            onClick = { onVideoClick(localFile) },
                        )
                    } else {
                        MediaAttachmentPill(
                            mediaType = MediaType.VIDEO,
                            label = message.mediaRelativePath ?: "Video",
                        )
                    }
                }

                MediaType.DOCUMENT,
                MediaType.OTHER,
                -> {
                    DocumentAttachmentCard(
                        fileName = message.mediaRelativePath ?: message.content.ifBlank { message.mediaType.name },
                        localFile = localFile,
                        isOutgoing = isOutgoing,
                        onClick = { onDocumentClick(localFile) },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                MediaType.NONE -> Unit
            }

            val formatted = remember(message.id, message.content, message.mediaType) {
                MessageContentFormatter.format(message.content, message.mediaType)
            }
            val metaColor = if (isOutgoing) {
                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            when (val placeholder = formatted.placeholderType) {
                MessagePlaceholderType.DELETED -> {
                    PlaceholderMessageRow(
                        icon = Icons.Rounded.Block,
                        text = formatted.displayText,
                        tint = metaColor,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                MessagePlaceholderType.MEDIA_OMITTED -> {
                    PlaceholderMessageRow(
                        icon = Icons.Rounded.HideImage,
                        text = formatted.displayText,
                        tint = metaColor,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                MessagePlaceholderType.EMPTY_OR_UNAVAILABLE,
                MessagePlaceholderType.VIEW_ONCE_OR_CALL,
                -> {
                    PlaceholderMessageRow(
                        icon = Icons.Rounded.VisibilityOff,
                        text = formatted.displayText,
                        tint = metaColor,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                null -> {
                    val isStandaloneDocName = (message.mediaType == MediaType.DOCUMENT || message.mediaType == MediaType.OTHER) &&
                        !message.mediaRelativePath.isNullOrBlank() &&
                        formatted.displayText == message.mediaRelativePath
                    if (formatted.hasOmittedMedia) {
                        OmittedMediaBanner(
                            isOutgoing = isOutgoing,
                            metaColor = metaColor,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    if (formatted.displayText.isNotEmpty() && !isStandaloneDocName) {
                        LinkAwareMessageText(
                            text = formatted.displayText,
                            onLinkClick = onLinkClick,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (formatted.isEdited) {
                    Text(
                        text = formatted.editedLabel ?: "Diedit",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontStyle = FontStyle.Italic,
                        ),
                        color = metaColor,
                    )
                }
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall.tabular,
                    color = metaColor,
                )
            }
        }
    }
}

@Composable
private fun VoiceNoteBubblePlayer(
    isActive: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    errorMessage: String?,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    var draggingFraction by remember { mutableFloatStateOf(-1f) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progressFraction = if (isActive && durationMs > 0L) {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderFraction = if (draggingFraction >= 0f) draggingFraction else progressFraction
    val displayedPositionMs = if (draggingFraction >= 0f && durationMs > 0L) {
        (draggingFraction * durationMs).toLong()
    } else {
        positionMs
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda pesan suara" else "Putar pesan suara",
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = sliderFraction,
                    onValueChange = { fraction -> draggingFraction = fraction },
                    onValueChangeFinished = {
                        if (draggingFraction >= 0f && durationMs > 0L) {
                            onSeekTo((draggingFraction * durationMs).toLong())
                        }
                        draggingFraction = -1f
                    },
                    enabled = isActive && durationMs > 0L,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${formatAudioDuration(displayedPositionMs)} / ${formatAudioDuration(durationMs)}",
                        style = MaterialTheme.typography.labelSmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        onClick = onCycleSpeed,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.semantics(mergeDescendants = true) {},
                    ) {
                        Text(
                            text = formatPlaybackSpeedLabel(speed),
                            style = MaterialTheme.typography.labelSmall.tabular,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun VideoPreviewCard(
    label: String,
    senderName: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .align(Alignment.Center),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Putar video dari ${senderName ?: "obrolan"}",
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomStart),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun MediaAttachmentPill(
    mediaType: MediaType,
    label: String,
) {
    val icon = when (mediaType) {
        MediaType.IMAGE -> Icons.Rounded.Image
        MediaType.STICKER -> Icons.Rounded.EmojiEmotions
        MediaType.VIDEO -> Icons.Rounded.Videocam
        MediaType.AUDIO -> Icons.Rounded.AudioFile
        MediaType.DOCUMENT -> Icons.Rounded.Description
        MediaType.OTHER,
        MediaType.NONE,
        -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IdentityOptionItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                Color.Transparent
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    )
}

@Composable
private fun FullScreenImageViewer(
    media: ViewerMedia,
    context: Context,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    var scale by remember(media.messageId) { mutableFloatStateOf(1f) }
    var offset by remember(media.messageId) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .pointerInput(media.messageId) {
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
            .pointerInput(media.messageId) {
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
        val request = remember(media.file) {
            ImageRequest.Builder(context)
                .data(media.file)
                .crossfade(false)
                .build()
        }

        AsyncImage(
            model = request,
            contentDescription = "Full screen image from ${media.sender ?: "chat"}",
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
    video: ViewerVideo,
    context: Context,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val exoPlayer = remember(video.file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(video.file)))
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

@Composable
private fun OmittedMediaBanner(
    isOutgoing: Boolean,
    metaColor: Color,
) {
    val surfaceColor = if (isOutgoing) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = surfaceColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.HideImage,
                contentDescription = null,
                tint = metaColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Media tidak disertakan",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = FontStyle.Italic,
                ),
                color = metaColor,
            )
        }
    }
}

@Composable
private fun PlaceholderMessageRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontStyle = FontStyle.Italic,
            ),
            color = tint,
        )
    }
}

private fun isSameSenderCluster(
    current: ChatTimelineItem.MessageItem,
    neighbor: Any?,
): Boolean {
    val other = neighbor as? ChatTimelineItem.MessageItem ?: return false
    val currentSender = current.message.sender ?: return false
    val otherSender = other.message.sender ?: return false
    return other.dayKey == current.dayKey &&
        currentSender == otherSender
}

private fun formatChatCount(value: Int): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(value)

@Composable
private fun LinkAwareMessageText(
    text: String,
    onLinkClick: (String) -> Unit,
) {
    val links = remember(text) { LinkSafetyAnalyzer.extractLinks(text) }
    if (links.isEmpty()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, links, linkColor) {
        buildAnnotatedString {
            append(text)
            for (link in links) {
                addLink(
                    clickable = LinkAnnotation.Clickable(
                        tag = link.normalizedUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium,
                            ),
                        ),
                        linkInteractionListener = { onLinkClick(link.normalizedUrl) },
                    ),
                    start = link.start,
                    end = link.end,
                )
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun DocumentAttachmentCard(
    fileName: String,
    localFile: File?,
    isOutgoing: Boolean,
    onClick: () -> Unit,
) {
    val badge = remember(fileName) { DocumentFileSupport.extensionBadge(fileName) }
    val sizeText = remember(localFile) {
        if (localFile != null) {
            DocumentFileSupport.formatFileSizeBytes(localFile.length())
        } else {
            "Tidak tersedia di lokal"
        }
    }
    val cardColor = if (isOutgoing) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = cardColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.labelSmall.tabular,
                    color = if (isOutgoing) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Buka $fileName",
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LinkSafetyWarningDialog(
    assessment: LinkSafetyAssessment,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (badgeBg, badgeFg, badgeIcon) = when (assessment.riskLevel) {
        LinkRiskLevel.SAFE -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.VerifiedUser,
        )

        LinkRiskLevel.CAUTION -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.WarningAmber,
        )

        LinkRiskLevel.DANGER -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.GppBad,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg,
                    contentColor = badgeFg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = assessment.headline,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Domain: ${assessment.host}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = assessment.normalizedUrl,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    assessment.reasons.forEach { reason ->
                        Text(
                            text = "• $reason",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpen,
                colors = if (assessment.riskLevel == LinkRiskLevel.DANGER) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text("Buka Link")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCopy) {
                    Text("Salin")
                }
                TextButton(onClick = onDismiss) {
                    Text("Batal")
                }
            }
        },
    )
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
    BackHandler(onBack = onClose)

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
    BackHandler(onBack = onClose)

    var previewState by remember(file.absolutePath) { mutableStateOf<TextPreviewState?>(null) }

    LaunchedEffect(file.absolutePath) {
        previewState = withContext(Dispatchers.IO) {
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
                                text = DocumentFileSupport.formatFileSizeBytes(file.length()),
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
    var state by remember(file.absolutePath) { mutableStateOf<VCardViewerState>(VCardViewerState.Loading) }
    var zoomedPhoto by remember(file.absolutePath) { mutableStateOf<ImageBitmap?>(null) }

    BackHandler {
        if (zoomedPhoto != null) {
            zoomedPhoto = null
        } else {
            onClose()
        }
    }

    LaunchedEffect(file.absolutePath) {
        state = VCardViewerState.Loading
        state = withContext(Dispatchers.IO) {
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

private fun openWithExternalApp(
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

internal fun resolveLocalMediaFile(
    mediaDirPath: String?,
    relativePath: String?,
    fallbackDir: File? = null,
): File? {
    if (relativePath.isNullOrBlank()) return null
    val safeBasename = DocumentFileSupport.sanitizeAttachmentFileName(relativePath, fallbackPrefix = "")

    fun searchInside(dir: File?): File? {
        if (dir == null) return null
        return runCatching {
            val baseDir = dir.canonicalFile
            val direct = File(baseDir, relativePath).canonicalFile
            if (direct.isFile && direct.path.startsWith(baseDir.path + File.separator)) {
                return@runCatching direct
            }
            if (safeBasename.isNotEmpty()) {
                val byName = File(baseDir, safeBasename).canonicalFile
                if (byName.isFile && byName.path.startsWith(baseDir.path + File.separator)) {
                    return@runCatching byName
                }
            }
            null
        }.getOrNull()
    }

    val primaryDir = mediaDirPath?.takeIf { it.isNotBlank() }?.let(::File)
    return searchInside(primaryDir) ?: searchInside(fallbackDir)
}
