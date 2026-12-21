package com.anantyan.wavault.feature.chatdetail

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anantyan.wavault.core.media.AudioPlaybackState
import com.anantyan.wavault.core.media.formatAudioDuration
import com.anantyan.wavault.core.media.formatPlaybackSpeedLabel
import com.anantyan.wavault.core.model.AttachmentViewerKind
import com.anantyan.wavault.core.model.ChatMessage
import com.anantyan.wavault.core.model.DocumentFileSupport
import com.anantyan.wavault.core.model.LinkRiskLevel
import com.anantyan.wavault.core.model.LinkSafetyAnalyzer
import com.anantyan.wavault.core.model.LinkSafetyAssessment
import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.MessageContentFormatter
import com.anantyan.wavault.core.model.MessagePlaceholderType
import com.anantyan.wavault.core.model.SenderIdentityMatcher
import com.anantyan.wavault.core.ui.component.ChatBubbleSurface
import com.anantyan.wavault.core.ui.component.EmptyStateView
import com.anantyan.wavault.core.ui.component.WaVaultAvatar
import com.anantyan.wavault.core.ui.motion.WaVaultMotion
import com.anantyan.wavault.core.ui.theme.LocalWaVaultDarkTheme
import com.anantyan.wavault.core.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

private val INDONESIAN_LOCALE: Locale = Locale.forLanguageTag("id-ID")
private val INDONESIAN_INTEGER_FORMAT: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
    NumberFormat.getIntegerInstance(INDONESIAN_LOCALE)
}

private data class ResolvedMedia(
    val path: String,
    val sizeBytes: Long,
    val aspectRatio: Float? = null,
)

private sealed interface MediaResolveState {
    data object Loading : MediaResolveState
    data class Found(val media: ResolvedMedia) : MediaResolveState
    data object Missing : MediaResolveState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    roomId: Long,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    targetMessageId: Long? = null,
    showBackButton: Boolean = true,
    onOpenSearch: (Long) -> Unit = {},
    onOpenAttachment: (AttachmentViewerKind, File, String?) -> Unit = { _, _, _ -> },
    viewModel: ChatDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(roomId, targetMessageId) {
        viewModel.setRoomAndTarget(roomId = roomId, targetMessageId = targetMessageId)
    }

    val room by viewModel.room.collectAsStateWithLifecycle()
    val participants by viewModel.participants.collectAsStateWithLifecycle()
    val ownerIdentity by viewModel.ownerIdentity.collectAsStateWithLifecycle()
    val audioStateHolder = viewModel.audioState.collectAsStateWithLifecycle()
    val highlightedIdState = viewModel.highlightedMessageId.collectAsStateWithLifecycle()
    val scrollRestoreState by viewModel.scrollRestoreState.collectAsStateWithLifecycle()
    val lazyPagingItems = viewModel.messages.collectAsLazyPagingItems()
    val listState = rememberSaveable(roomId, targetMessageId, saver = LazyListState.Saver) {
        LazyListState()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current
    val context = LocalContext.current
    val isDarkTheme = LocalWaVaultDarkTheme.current
    val fallbackRoomDir = remember(roomId) { File(context.filesDir, "chats/$roomId") }

    var showIdentitySheet by remember { mutableStateOf(false) }
    var pendingApkFile by remember { mutableStateOf<File?>(null) }
    var pendingLinkAssessment by remember { mutableStateOf<LinkSafetyAssessment?>(null) }
    var positionRestored by rememberSaveable(roomId, targetMessageId) { mutableStateOf(false) }
    var hasUserScrolled by rememberSaveable(roomId, targetMessageId) { mutableStateOf(false) }
    var handledJumpNonce by rememberSaveable(roomId, targetMessageId) { mutableIntStateOf(0) }

    val readyState = (scrollRestoreState as? ScrollRestoreState.Ready)
        ?.takeIf { it.roomId == roomId && it.targetMessageId == targetMessageId }
    val isWaitingForLatestJump = readyState != null && readyState.forceLatestNonce > handledJumpNonce
    val isPositionReady = readyState != null && !isWaitingForLatestJump && (positionRestored || readyState.anchor == null)

    val showScrollToBottom by remember(listState, lazyPagingItems) {
        derivedStateOf {
            if (lazyPagingItems.itemCount == 0) {
                false
            } else {
                !lazyPagingItems.loadState.prepend.endOfPaginationReached ||
                    listState.firstVisibleItemIndex >= 2
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.stopAudio()
        if (isPositionReady && (targetMessageId == null || hasUserScrolled)) {
            captureScrollPosition(listState, lazyPagingItems)?.let { snapshot ->
                viewModel.persistScrollPosition(roomId, snapshot)
            }
        }
    }

    DisposableEffect(roomId, targetMessageId) {
        onDispose {
            viewModel.flushPendingScrollPosition(roomId)
            viewModel.stopAudio()
        }
    }

    LaunchedEffect(
        roomId,
        targetMessageId,
        readyState,
        lazyPagingItems.itemCount,
        lazyPagingItems.loadState.refresh,
    ) {
        val state = readyState ?: return@LaunchedEffect
        if (positionRestored) return@LaunchedEffect
        val anchor = state.anchor
        if (anchor == null) {
            positionRestored = true
            return@LaunchedEffect
        }
        if (lazyPagingItems.itemCount > 0) {
            var matchIndex = -1
            for (i in 0 until lazyPagingItems.itemCount) {
                val item = lazyPagingItems.peek(i)
                if (item is ChatTimelineItem.MessageItem && item.message.id == anchor.messageId) {
                    matchIndex = i
                    break
                }
            }
            if (matchIndex >= 0) {
                listState.scrollToItem(matchIndex, anchor.scrollOffsetPx.coerceAtLeast(0))
                positionRestored = true
                if (anchor.isSearchTarget) {
                    viewModel.scheduleHighlightClear()
                }
            } else if (lazyPagingItems.loadState.refresh is LoadState.NotLoading) {
                positionRestored = true
            }
        }
    }

    LaunchedEffect(
        roomId,
        targetMessageId,
        readyState,
        lazyPagingItems.itemCount,
        lazyPagingItems.loadState.prepend.endOfPaginationReached,
        lazyPagingItems.loadState.refresh,
    ) {
        val state = readyState ?: return@LaunchedEffect
        if (state.forceLatestNonce <= handledJumpNonce) return@LaunchedEffect
        if (lazyPagingItems.itemCount > 0 && lazyPagingItems.loadState.prepend.endOfPaginationReached) {
            listState.scrollToItem(0)
            handledJumpNonce = state.forceLatestNonce
            positionRestored = true
        } else if (lazyPagingItems.loadState.refresh is LoadState.NotLoading && lazyPagingItems.itemCount == 0) {
            handledJumpNonce = state.forceLatestNonce
            positionRestored = true
        }
    }

    LaunchedEffect(roomId, targetMessageId, isPositionReady) {
        if (!isPositionReady) return@LaunchedEffect
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
            .distinctUntilChanged()
            .collectLatest { (isScrolling, _, _) ->
                if (isScrolling) {
                    hasUserScrolled = true
                    captureScrollPosition(listState, lazyPagingItems)?.let { snapshot ->
                        viewModel.recordObservedScrollPosition(roomId, snapshot)
                    }
                } else if (targetMessageId == null || hasUserScrolled) {
                    captureScrollPosition(listState, lazyPagingItems)?.let { snapshot ->
                        viewModel.recordObservedScrollPosition(roomId, snapshot)
                        delay(250L)
                        viewModel.persistScrollPosition(roomId, snapshot)
                    }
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

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .consumeWindowInsets(innerPadding)
                            .graphicsLayer { alpha = if (isPositionReady) 1f else 0f },
                        reverseLayout = true,
                        contentPadding = PaddingValues(
                            start = innerPadding.calculateStartPadding(layoutDirection) + 12.dp,
                            top = innerPadding.calculateTopPadding() + 12.dp,
                            end = innerPadding.calculateEndPadding(layoutDirection) + 12.dp,
                            bottom = innerPadding.calculateBottomPadding() + 20.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                    items(
                        count = lazyPagingItems.itemCount,
                        key = lazyPagingItems.itemKey { item ->
                            when (item) {
                                is ChatTimelineItem.MessageItem -> "msg_${item.message.id}"
                                is ChatTimelineItem.DateHeader -> "date_${item.dayKey}_${item.anchorMessageId}"
                            }
                        },
                        contentType = lazyPagingItems.itemContentType { item ->
                            when (item) {
                                is ChatTimelineItem.DateHeader -> "date_header"
                                is ChatTimelineItem.MessageItem ->
                                    if (item.message.sender == null) {
                                        "system_message"
                                    } else {
                                        "msg_${item.message.mediaType.name}"
                                    }
                            }
                        },
                    ) { index ->
                        when (val item = lazyPagingItems[index]) {
                            is ChatTimelineItem.DateHeader -> DateDividerPill(label = item.label)
                            is ChatTimelineItem.MessageItem -> {
                                val msg = item.message
                                val isTargetMessage = targetMessageId != null && msg.id == targetMessageId
                                if (msg.sender == null) {
                                    if (msg.content.isNotBlank()) {
                                        SystemMessageChip(
                                            text = msg.content,
                                            canHighlight = isTargetMessage,
                                            isHighlightedProvider = { highlightedIdState.value == msg.id },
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
                                        canHighlight = isTargetMessage,
                                        isHighlightedProvider = { highlightedIdState.value == msg.id },
                                        mediaDirPath = mediaDirPath,
                                        fallbackRoomDir = fallbackRoomDir,
                                        isDarkTheme = isDarkTheme,
                                        context = context,
                                        audioStateProvider = { audioStateHolder.value },
                                        onImageClick = { file ->
                                            onOpenAttachment(AttachmentViewerKind.IMAGE, file, msg.sender)
                                        },
                                        onVideoClick = { file ->
                                            viewModel.stopAudio()
                                            onOpenAttachment(AttachmentViewerKind.VIDEO, file, msg.sender)
                                        },
                                        onDocumentClick = { localFile ->
                                            if (localFile == null) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Berkas tidak ditemukan di penyimpanan lokal arsip.")
                                                }
                                            } else {
                                                when {
                                                    DocumentFileSupport.isPdf(localFile.name) ->
                                                        onOpenAttachment(AttachmentViewerKind.PDF, localFile, msg.sender)

                                                    DocumentFileSupport.isVCard(localFile.name) ->
                                                        onOpenAttachment(AttachmentViewerKind.VCARD, localFile, msg.sender)

                                                    DocumentFileSupport.isInlineTextPreviewable(localFile.name) ->
                                                        onOpenAttachment(AttachmentViewerKind.TEXT, localFile, msg.sender)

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
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsBottomHeight(WindowInsets.navigationBars)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    ),
                                ),
                            ),
                    )
                    AnimatedVisibility(
                        visible = isPositionReady && showScrollToBottom,
                        enter = WaVaultMotion.overlayEnterTransition(),
                        exit = WaVaultMotion.overlayExitTransition(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(
                                end = 16.dp,
                                bottom = innerPadding.calculateBottomPadding() + 16.dp,
                            ),
                    ) {
                        Surface(
                            onClick = {
                                hasUserScrolled = true
                                if (lazyPagingItems.loadState.prepend.endOfPaginationReached) {
                                    coroutineScope.launch {
                                        if (listState.firstVisibleItemIndex <= 30) {
                                            listState.animateScrollToItem(0)
                                        } else {
                                            listState.scrollToItem(0)
                                        }
                                        viewModel.persistScrollPosition(roomId, ScrollPositionSnapshot.AtLatest)
                                    }
                                } else {
                                    viewModel.jumpToLatest()
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                            ),
                            shadowElevation = 2.dp,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Ke pesan terbaru",
                                    modifier = Modifier.size(24.dp),
                                )
                            }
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
                        .navigationBarsPadding()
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

private fun captureScrollPosition(
    listState: LazyListState,
    lazyPagingItems: LazyPagingItems<ChatTimelineItem>,
): ScrollPositionSnapshot? {
    val itemCount = lazyPagingItems.itemCount
    if (itemCount == 0) return null
    val firstIndex = listState.firstVisibleItemIndex.coerceIn(0, itemCount - 1)
    val firstOffset = listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
    if (firstIndex == 0 && firstOffset == 0 && lazyPagingItems.loadState.prepend.endOfPaginationReached) {
        return ScrollPositionSnapshot.AtLatest
    }
    val firstItem = lazyPagingItems.peek(firstIndex)
    if (firstItem is ChatTimelineItem.MessageItem) {
        return ScrollPositionSnapshot.AtMessage(firstItem.message.id, firstOffset)
    }
    for (info in listState.layoutInfo.visibleItemsInfo) {
        if (info.index in 0 until itemCount) {
            val candidate = lazyPagingItems.peek(info.index)
            if (candidate is ChatTimelineItem.MessageItem) {
                return ScrollPositionSnapshot.AtMessage(candidate.message.id, 0)
            }
        }
    }
    for (adjacent in intArrayOf(firstIndex + 1, firstIndex - 1)) {
        if (adjacent in 0 until itemCount) {
            val candidate = lazyPagingItems.peek(adjacent)
            if (candidate is ChatTimelineItem.MessageItem) {
                return ScrollPositionSnapshot.AtMessage(candidate.message.id, 0)
            }
        }
    }
    return null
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
private fun Modifier.jumpHighlight(
    enabled: Boolean,
    cornerRadiusDp: Dp,
    isHighlightedProvider: () -> Boolean,
): Modifier {
    if (!enabled) return this
    val highlightTarget = MaterialTheme.colorScheme.tertiaryContainer
    val alphaState = animateFloatAsState(
        targetValue = if (isHighlightedProvider()) 0.55f else 0f,
        animationSpec = WaVaultMotion.standardSpring(),
        label = "MessageJumpHighlight",
    )
    return drawBehind {
        val alpha = alphaState.value
        if (alpha > 0f) {
            val radius = cornerRadiusDp.toPx()
            drawRoundRect(
                color = highlightTarget.copy(alpha = alpha),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}

@Composable
private fun SystemMessageChip(
    text: String,
    canHighlight: Boolean,
    isHighlightedProvider: () -> Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .jumpHighlight(
                enabled = canHighlight,
                cornerRadiusDp = 16.dp,
                isHighlightedProvider = isHighlightedProvider,
            )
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
    canHighlight: Boolean,
    isHighlightedProvider: () -> Boolean,
    mediaDirPath: String?,
    fallbackRoomDir: File,
    isDarkTheme: Boolean,
    context: Context,
    audioStateProvider: () -> AudioPlaybackState,
    onImageClick: (File) -> Unit,
    onVideoClick: (File) -> Unit,
    onDocumentClick: (File?) -> Unit,
    onLinkClick: (String) -> Unit,
    onToggleAudio: (File) -> Unit,
    onSeekAudio: (Long) -> Unit,
    onCycleAudioSpeed: () -> Unit,
) {
    val hasMediaPath = message.mediaType != MediaType.NONE && !message.mediaRelativePath.isNullOrBlank()
    val mediaState by produceState<MediaResolveState>(
        initialValue = if (hasMediaPath) MediaResolveState.Loading else MediaResolveState.Missing,
        mediaDirPath,
        message.mediaRelativePath,
        fallbackRoomDir,
        message.mediaType,
    ) {
        val relPath = message.mediaRelativePath
        if (message.mediaType == MediaType.NONE || relPath.isNullOrBlank()) {
            value = MediaResolveState.Missing
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            resolveLocalMediaFile(mediaDirPath, relPath, fallbackRoomDir)?.let { file ->
                MediaResolveState.Found(
                    ResolvedMedia(
                        path = file.absolutePath,
                        sizeBytes = file.length(),
                        aspectRatio = if (message.mediaType == MediaType.IMAGE) {
                            readImageAspectRatio(file)
                        } else {
                            null
                        },
                    ),
                )
            } ?: MediaResolveState.Missing
        }
    }
    val resolvedMedia = (mediaState as? MediaResolveState.Found)?.media

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .jumpHighlight(
                enabled = canHighlight,
                cornerRadiusDp = 18.dp,
                isHighlightedProvider = isHighlightedProvider,
            )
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
                    when (val state = mediaState) {
                        MediaResolveState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        is MediaResolveState.Found -> {
                            val media = state.media
                            val request = remember(media.path) {
                                ImageRequest.Builder(context)
                                    .data(File(media.path))
                                    .size(960)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = request,
                                contentDescription = "Foto dari ${senderName ?: "obrolan"}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(media.aspectRatio ?: (4f / 3f))
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .clickable { onImageClick(File(media.path)) },
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        MediaResolveState.Missing -> {
                            MediaAttachmentPill(
                                mediaType = MediaType.IMAGE,
                                label = message.mediaRelativePath ?: "Photo",
                            )
                        }
                    }
                }

                MediaType.STICKER -> {
                    when (val state = mediaState) {
                        MediaResolveState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        is MediaResolveState.Found -> {
                            val media = state.media
                            val request = remember(media.path) {
                                ImageRequest.Builder(context)
                                    .data(File(media.path))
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
                                    .clickable { onImageClick(File(media.path)) },
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        MediaResolveState.Missing -> {
                            MediaAttachmentPill(
                                mediaType = MediaType.STICKER,
                                label = message.mediaRelativePath ?: "Sticker",
                            )
                        }
                    }
                }

                MediaType.AUDIO -> {
                    val media = resolvedMedia
                    if (media != null) {
                        VoiceNoteBubblePlayer(
                            messageId = message.id,
                            audioStateProvider = audioStateProvider,
                            onTogglePlay = { onToggleAudio(File(media.path)) },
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
                    when (val state = mediaState) {
                        MediaResolveState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        is MediaResolveState.Found -> {
                            val media = state.media
                            VideoPreviewCard(
                                label = message.mediaRelativePath ?: "Video",
                                senderName = senderName,
                                onClick = { onVideoClick(File(media.path)) },
                            )
                        }

                        MediaResolveState.Missing -> {
                            MediaAttachmentPill(
                                mediaType = MediaType.VIDEO,
                                label = message.mediaRelativePath ?: "Video",
                            )
                        }
                    }
                }

                MediaType.DOCUMENT,
                MediaType.OTHER,
                -> {
                    DocumentAttachmentCard(
                        fileName = message.mediaRelativePath ?: message.content.ifBlank { message.mediaType.name },
                        sizeBytes = resolvedMedia?.sizeBytes,
                        isOutgoing = isOutgoing,
                        onClick = { onDocumentClick(resolvedMedia?.path?.let(::File)) },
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
    messageId: Long,
    audioStateProvider: () -> AudioPlaybackState,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    val audioState = audioStateProvider()
    val isActive = audioState.activeMessageId == messageId
    val isPlaying = isActive && audioState.isPlaying
    val positionMs = if (isActive) audioState.positionMs else 0L
    val durationMs = if (isActive) audioState.durationMs else 0L
    val speed = audioState.speed
    val errorMessage = if (isActive) audioState.errorMessage else null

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
    INDONESIAN_INTEGER_FORMAT.get()?.format(value) ?: value.toString()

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
    sizeBytes: Long?,
    isOutgoing: Boolean,
    onClick: () -> Unit,
) {
    val badge = remember(fileName) { DocumentFileSupport.extensionBadge(fileName) }
    val sizeText = remember(sizeBytes) {
        if (sizeBytes != null) {
            DocumentFileSupport.formatFileSizeBytes(sizeBytes)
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

internal fun readImageAspectRatio(file: File): Float? = runCatching {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, options)
    var width = options.outWidth
    var height = options.outHeight
    if (width <= 0 || height <= 0) return@runCatching null
    val orientation = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE
    ) {
        val tmp = width
        width = height
        height = tmp
    }
    (width.toFloat() / height.toFloat()).coerceIn(0.80f, 1.78f)
}.getOrNull()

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
