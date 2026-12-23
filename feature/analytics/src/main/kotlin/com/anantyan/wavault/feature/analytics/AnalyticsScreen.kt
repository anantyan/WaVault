package com.anantyan.wavault.feature.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anantyan.wavault.core.model.ChatRoom
import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.ui.component.EmptyStateView
import com.anantyan.wavault.core.ui.component.TonalCard
import com.anantyan.wavault.core.ui.motion.WaVaultMotion
import com.anantyan.wavault.core.ui.theme.LocalWaVaultDarkTheme
import com.anantyan.wavault.core.ui.theme.tabular
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    onOpenMessage: (roomId: Long, messageId: Long) -> Unit = { _, _ -> },
    viewModel: AnalyticsViewModel = hiltViewModel(),
) {
    val rooms by viewModel.rooms.collectAsStateWithLifecycle()
    val selectedRoomId by viewModel.selectedRoomId.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val summaryState by viewModel.summaryState.collectAsStateWithLifecycle()
    val extractionState by viewModel.extractionState.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val infoItems by viewModel.filteredInfoItems.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(selectedRoomId, rooms.size) {
        if (selectedRoomId != null && rooms.isNotEmpty() &&
            (summaryState.phase == SummaryPhase.IDLE || summaryState.roomScopeId != selectedRoomId)
        ) {
            viewModel.summarizeChat()
        }
    }

    LaunchedEffect(selectedTab, selectedRoomId) {
        if (selectedTab == 1 && extractionState.phase == ExtractionPhase.IDLE) {
            viewModel.extractImportantInfo()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Analitik Arsip",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
            )
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                ),
        ) {
            RoomScopeSelector(
                rooms = rooms,
                selectedRoomId = selectedRoomId,
                onSelectRoom = viewModel::selectRoom,
            )

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                divider = {},
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Statistik Chat") },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Info Penting") },
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { WaVaultMotion.tabTransitionSpec(isForward = targetState > initialState) },
                modifier = Modifier.weight(1f),
                label = "analytics_tabs",
            ) { tabIndex ->
                if (tabIndex == 0) {
                    ChatStatsTab(
                        selectedRoomId = selectedRoomId,
                        stats = stats,
                        summaryState = summaryState,
                        hasRooms = rooms.isNotEmpty(),
                        onRefreshSummary = { viewModel.summarizeChat(force = true) },
                        onDownloadGenAi = viewModel::downloadGenAiAndResummarize,
                        onCancelGenAiDownload = viewModel::cancelGenAiDownload,
                        bottomPadding = innerPadding.calculateBottomPadding(),
                    )
                } else {
                    ImportantInfoTab(
                        extractionState = extractionState,
                        items = infoItems,
                        selectedCategory = selectedCategory,
                        onSelectCategory = viewModel::selectCategory,
                        onScan = { viewModel.extractImportantInfo(force = true) },
                        onOpenMessage = onOpenMessage,
                        bottomPadding = innerPadding.calculateBottomPadding(),
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomScopeSelector(
    rooms: List<ChatRoom>,
    selectedRoomId: Long?,
    onSelectRoom: (Long?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .animateContentSize(WaVaultMotion.standardSpring())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selectedRoomId == null,
            onClick = { onSelectRoom(null) },
            label = { Text("Semua Arsip") },
            border = null,
            colors = tonalFilterChipColors(),
            modifier = Modifier.testTag("room_chip_all"),
        )
        rooms.forEach { room ->
            FilterChip(
                selected = selectedRoomId == room.id,
                onClick = { onSelectRoom(room.id) },
                label = {
                    Text(
                        text = room.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                border = null,
                colors = tonalFilterChipColors(),
                modifier = Modifier.testTag("room_chip_${room.id}"),
            )
        }
    }
}

@Composable
private fun ChatStatsTab(
    selectedRoomId: Long?,
    stats: ChatStatsSummary,
    summaryState: ChatSummaryUiState,
    hasRooms: Boolean,
    onRefreshSummary: () -> Unit,
    onDownloadGenAi: () -> Unit,
    onCancelGenAiDownload: () -> Unit,
    bottomPadding: Dp,
) {
    if (stats.isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomPadding),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    if (!hasRooms || stats.totalMessages == 0) {
        EmptyStateView(
            icon = Icons.Rounded.Insights,
            title = "Belum ada statistik",
            description = "Impor arsip chat WhatsApp terlebih dahulu untuk melihat pola pengirim, jam aktif, dan tren bulanan.",
            modifier = Modifier.padding(bottom = bottomPadding),
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selectedRoomId != null) {
            item(key = "chat_summary", contentType = "chat_summary") {
                ChatSummaryCard(
                    summaryState = summaryState,
                    onRefresh = onRefreshSummary,
                    onDownloadGenAi = onDownloadGenAi,
                    onCancelDownload = onCancelGenAiDownload,
                )
            }
        }

        item(key = "hero_total", contentType = "hero_total") {
            TonalCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Total Pesan Terindeks",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    stats.peakHourShort?.let { peak ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Puncak $peak",
                                style = MaterialTheme.typography.labelSmall.tabular,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatIndonesianCount(stats.totalMessages),
                    style = MaterialTheme.typography.headlineMedium.tabular.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        item(key = "metrics_pair", contentType = "metrics_pair") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatPairTile(
                    label = "Pesan Teks",
                    value = formatIndonesianCount(stats.textMessageCount),
                    share = formatSharePercent(stats.textMessageCount, stats.totalMessages),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                StatPairTile(
                    label = "Media & Lampiran",
                    value = formatIndonesianCount(stats.mediaMessageCount),
                    share = formatSharePercent(stats.mediaMessageCount, stats.totalMessages),
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        item(key = "ratio", contentType = "ratio") {
            TextVsMediaCard(stats = stats)
        }

        if (stats.topSenders.isNotEmpty()) {
            item(key = "senders", contentType = "senders") {
                TopSendersCard(stats = stats)
            }
        }

        item(key = "hourly", contentType = "hourly") {
            HourlyHistogramCard(stats = stats)
        }

        item(key = "weekday", contentType = "weekday") {
            DayOfWeekChartCard(stats = stats)
        }

        if (stats.monthlyTrend.isNotEmpty()) {
            item(key = "monthly", contentType = "monthly") {
                MonthlyTrendCard(buckets = stats.monthlyTrend)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatSummaryCard(
    summaryState: ChatSummaryUiState,
    onRefresh: () -> Unit,
    onDownloadGenAi: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    val summary = summaryState.summary
    var expanded by rememberSaveable(summary?.scopeTitle, summary?.longText) {
        mutableStateOf(false)
    }
    val isBusy = summaryState.phase == SummaryPhase.LOADING ||
        summaryState.phase == SummaryPhase.DOWNLOADING_MODEL
    val isDarkTheme = LocalWaVaultDarkTheme.current
    val summaryContainerColor = if (isDarkTheme) {
        lerp(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            0.6f,
        )
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    TonalCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary_card"),
        containerColor = summaryContainerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(WaVaultMotion.standardSpring()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Summarize",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = summary?.let { "Ringkasan • ${it.scopeTitle}" } ?: "Ringkasan Obrolan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    summary?.let { current ->
                        val sourceLabel = when (current.source) {
                            SummaryEngineSource.GEMINI_NANO -> "Gemini Nano"
                            SummaryEngineSource.LOCAL_ON_DEVICE -> "On-Device"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isBusy,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("summary_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Perbarui ringkasan",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            when (summaryState.phase) {
                SummaryPhase.IDLE, SummaryPhase.LOADING -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = if (summaryState.totalProgressCount > 0 &&
                            summaryState.scannedProgressCount < summaryState.totalProgressCount
                        ) {
                            "Memindai ${formatIndonesianCount(summaryState.scannedProgressCount)} / ${formatIndonesianCount(summaryState.totalProgressCount)} pesan…"
                        } else {
                            "Merangkum seluruh obrolan di perangkat…"
                        },
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SummaryPhase.DOWNLOADING_MODEL -> {
                    if (summaryState.downloadTotalBytes > 0L) {
                        val fraction = (summaryState.downloadProgressBytes.toFloat() /
                            summaryState.downloadTotalBytes.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = if (summaryState.downloadTotalBytes > 0L) {
                            "Mengunduh model Gemini Nano (${formatDownloadMb(summaryState.downloadProgressBytes)} / ${formatDownloadMb(summaryState.downloadTotalBytes)})…"
                        } else {
                            "Mengunduh model Gemini Nano on-device…"
                        },
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.testTag("summary_cancel_download_button"),
                    ) {
                        Text("Batalkan Unduhan")
                    }
                }

                SummaryPhase.ERROR -> {
                    Text(
                        text = summaryState.errorMessage ?: "Gagal merangkum percakapan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = onRefresh) {
                        Text("Coba Lagi")
                    }
                }

                SummaryPhase.READY -> {
                    if (summary != null) {
                        Text(
                            text = summary.longText,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (expanded) Int.MAX_VALUE else 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("summary_long_text"),
                        )

                        if (summary.longText.length > 360) {
                            TextButton(
                                onClick = { expanded = !expanded },
                            ) {
                                Text(if (expanded) "Ringkas" else "Baca selengkapnya")
                            }
                        }

                        if (summary.keyTopics.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                summary.keyTopics.forEach { topic ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = "#$topic",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = if (summary.analyzedMessageCount >= summary.totalMessageCount) {
                                "Menganalisis seluruh ${formatIndonesianCount(summary.totalMessageCount)} pesan • 100% di perangkat"
                            } else {
                                "Menganalisis ${formatIndonesianCount(summary.analyzedMessageCount)} dari ${formatIndonesianCount(summary.totalMessageCount)} pesan • 100% di perangkat"
                            },
                            style = MaterialTheme.typography.labelSmall.tabular,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (summary.genAiAvailability == GenAiAvailability.DOWNLOADABLE) {
                            FilledTonalButton(onClick = onDownloadGenAi) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tingkatkan dengan Gemini Nano")
                            }
                        } else if (summary.genAiAvailability == GenAiAvailability.DOWNLOADING) {
                            FilledTonalButton(onClick = onDownloadGenAi) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pantau Unduhan Gemini Nano")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPairTile(
    label: String,
    value: String,
    share: String,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    TonalCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = share,
            style = MaterialTheme.typography.labelMedium.tabular,
            color = accentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextVsMediaCard(stats: ChatStatsSummary) {
    val total = stats.totalMessages.coerceAtLeast(1)
    val rawMediaRatio = stats.mediaMessageCount.toFloat() / total.toFloat()

    val (textWeight, mediaWeight) = when {
        stats.textMessageCount > 0 && stats.mediaMessageCount > 0 -> {
            val mediaVisual = rawMediaRatio.coerceAtLeast(0.025f)
            val textVisual = (1f - mediaVisual).coerceAtLeast(0.025f)
            textVisual to mediaVisual
        }

        stats.textMessageCount > 0 -> 1f to 0f
        stats.mediaMessageCount > 0 -> 0f to 1f
        else -> 0f to 0f
    }

    TonalCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Rasio Teks vs Media",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                if (textWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(textWeight)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                if (mediaWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(mediaWeight)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.tertiary),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Teks ${formatSharePercent(stats.textMessageCount, total)} (${formatIndonesianCount(stats.textMessageCount)})",
                    style = MaterialTheme.typography.labelMedium.tabular,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Media ${formatSharePercent(stats.mediaMessageCount, total)} (${formatIndonesianCount(stats.mediaMessageCount)})",
                    style = MaterialTheme.typography.labelMedium.tabular,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }

            if (stats.mediaBreakdown.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    stats.mediaBreakdown.forEach { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "${item.mediaType.displayLabel()}: ${formatIndonesianCount(item.count)}",
                                style = MaterialTheme.typography.labelMedium.tabular,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopSendersCard(stats: ChatStatsSummary) {
    TonalCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pengirim Teraktif",
                    style = MaterialTheme.typography.titleMedium,
                )
                stats.topSenderLabel?.let { topLabel ->
                    Text(
                        text = topLabel,
                        style = MaterialTheme.typography.labelSmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            stats.topSenders.forEach { senderStat ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = senderStat.sender,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatIndonesianCount(senderStat.count),
                            style = MaterialTheme.typography.labelLarge.tabular,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(senderStat.fraction.coerceIn(0.04f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyHistogramCard(stats: ChatStatsSummary) {
    val maxCount = stats.hourlyActivity.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1

    TonalCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Aktivitas 24 Jam",
                    style = MaterialTheme.typography.titleMedium,
                )
                stats.peakHourLabel?.let { peak ->
                    Text(
                        text = "Puncak $peak",
                        style = MaterialTheme.typography.labelMedium.tabular,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                stats.hourlyActivity.forEach { bucket ->
                    val ratio = if (bucket.count == 0) 0.04f else (bucket.count.toFloat() / maxCount).coerceIn(0.08f, 1f)
                    val isPeak = bucket.count > 0 && bucket.count == maxCount
                    val barColor = when {
                        isPeak -> MaterialTheme.colorScheme.primary
                        bucket.count > 0 -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(ratio)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(barColor)
                            .semantics {
                                contentDescription = "Jam ${bucket.label}: ${bucket.count} pesan"
                            },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("00", "06", "12", "18", "23").forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.labelSmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayOfWeekChartCard(stats: ChatStatsSummary) {
    val maxCount = stats.dayOfWeekActivity.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1

    TonalCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Aktivitas Harian",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                stats.dayOfWeekActivity.forEach { bucket ->
                    val ratio = if (bucket.count == 0) 0.05f else (bucket.count.toFloat() / maxCount).coerceIn(0.10f, 1f)
                    val isPeak = bucket.count > 0 && bucket.count == maxCount
                    val barColor = when {
                        isPeak -> MaterialTheme.colorScheme.primary
                        bucket.count > 0 -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = formatCompactCount(bucket.count),
                            style = MaterialTheme.typography.labelSmall.tabular,
                            color = if (isPeak) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .weight(1f, fill = true),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(ratio)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(barColor),
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyTrendCard(buckets: List<ChartBucket>) {
    val maxCount = buckets.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1

    TonalCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Tren Bulanan (${buckets.size} bulan terakhir)",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                buckets.forEach { bucket ->
                    val barHeight = ((bucket.count.toFloat() / maxCount) * 72f).coerceAtLeast(6f).dp
                    val isPeak = bucket.count > 0 && bucket.count == maxCount
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = formatCompactCount(bucket.count),
                            style = MaterialTheme.typography.labelSmall.tabular,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(barHeight)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(
                                    if (isPeak) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.tertiary
                                    },
                                ),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelSmall.tabular,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportantInfoTab(
    extractionState: ExtractionUiState,
    items: List<ExtractedEntityRecord>,
    selectedCategory: ExtractedCategory?,
    onSelectCategory: (ExtractedCategory?) -> Unit,
    onScan: () -> Unit,
    onOpenMessage: (Long, Long) -> Unit,
    bottomPadding: Dp,
) {
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, indonesianLocale) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "privacy_notice", contentType = "notice") {
            TonalCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Pemindaian berjalan lokal di perangkat menggunakan ML Kit Entity Extraction dengan cadangan pemindai offline; isi chat tidak pernah dikirim ke server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "category_chips", contentType = "chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("Semua") },
                    border = null,
                    colors = tonalFilterChipColors(),
                )
                ExtractedCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onSelectCategory(category) },
                        label = { Text(category.label) },
                        border = null,
                        colors = tonalFilterChipColors(),
                    )
                }
            }
        }

        item(key = "scan_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val statusText = when (extractionState.phase) {
                    ExtractionPhase.IDLE -> "Siap memindai seluruh pesan arsip"
                    ExtractionPhase.LOADING -> if (extractionState.scannedMessageCount > 0) {
                        "Memindai ${formatIndonesianCount(extractionState.scannedMessageCount)} pesan di perangkat…"
                    } else {
                        "Memindai seluruh pesan di perangkat…"
                    }
                    ExtractionPhase.READY -> if (extractionState.isCapped) {
                        "${formatIndonesianCount(items.size)} item terbaru (maks. 500) dari ${formatIndonesianCount(extractionState.scannedMessageCount)} pesan"
                    } else {
                        "${formatIndonesianCount(items.size)} item dari ${formatIndonesianCount(extractionState.scannedMessageCount)} pesan"
                    }
                    ExtractionPhase.ERROR -> "Pemindaian gagal"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge.tabular,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = onScan,
                    enabled = extractionState.phase != ExtractionPhase.LOADING,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pindai Ulang")
                }
            }
        }

        when (extractionState.phase) {
            ExtractionPhase.LOADING -> {
                item(key = "loading", contentType = "loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Menyiapkan model ML Kit dan mengekstrak tanggal, nomor telepon, URL, email, dan alamat…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            ExtractionPhase.ERROR -> {
                item(key = "error", contentType = "error") {
                    TonalCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Tidak dapat memindai Info Penting",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = extractionState.errorMessage ?: "Terjadi kesalahan saat memuat model ML Kit.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Button(onClick = onScan) {
                                Text("Coba Lagi")
                            }
                        }
                    }
                }
            }

            ExtractionPhase.READY -> {
                if (items.isEmpty()) {
                    item(key = "empty_info", contentType = "empty") {
                        EmptyStateView(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Tidak ada entitas ditemukan",
                            description = "Coba ubah filter kategori atau pindai arsip chat lainnya.",
                        )
                    }
                } else {
                    items(
                        items = items,
                        key = { it.id },
                        contentType = { "entity_item" },
                    ) { item ->
                        TonalCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenMessage(item.roomId, item.messageId) },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = item.category.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                    if (item.timestampEpoch > 0L) {
                                        Text(
                                            text = dateFormat.format(Date(item.timestampEpoch)),
                                            style = MaterialTheme.typography.labelSmall.tabular,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = item.extractedText,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = buildString {
                                        append(item.roomTitle)
                                        item.sender?.let { append(" • ").append(it) }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            ExtractionPhase.IDLE -> Unit
        }
    }
}

@Composable
private fun tonalFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

private fun MediaType.displayLabel(): String = when (this) {
    MediaType.IMAGE -> "Foto"
    MediaType.VIDEO -> "Video"
    MediaType.AUDIO -> "Audio"
    MediaType.DOCUMENT -> "Dokumen"
    MediaType.STICKER -> "Stiker"
    MediaType.OTHER -> "Lainnya"
    MediaType.NONE -> "Teks"
}

private fun formatCompactCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(indonesianLocale, "%.1f jt", value / 1_000_000f)
    value >= 1_000 -> String.format(indonesianLocale, "%.1f rb", value / 1_000f)
    else -> value.toString()
}
