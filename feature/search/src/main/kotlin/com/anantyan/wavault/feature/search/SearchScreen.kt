package com.anantyan.wavault.feature.search

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.MessageContentFormatter
import com.anantyan.wavault.core.ui.component.EmptyStateView
import com.anantyan.wavault.core.ui.component.TonalCard
import com.anantyan.wavault.core.ui.motion.WaVaultMotion
import com.anantyan.wavault.core.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    onResultClick: (roomId: Long, messageId: Long) -> Unit = { _, _ -> },
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val roomContextTitle by viewModel.roomContextTitle.collectAsStateWithLifecycle()
    val availableSenders by viewModel.availableSenders.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val hasActiveCriteria by viewModel.hasActiveCriteria.collectAsStateWithLifecycle()

    var showSenderSheet by remember { mutableStateOf(false) }
    var showMediaMenu by remember { mutableStateOf(false) }
    var showDateMenu by remember { mutableStateOf(false) }

    val highlightTokens = remember(filterState.query) {
        FtsQuerySanitizer.extractHighlightTokens(filterState.query)
    }
    val highlightSpanStyle = SpanStyle(
        background = MaterialTheme.colorScheme.primaryContainer,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        fontWeight = FontWeight.SemiBold,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Cari Pesan",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (filterState.scopeToRoom && !roomContextTitle.isNullOrBlank()) {
                            Text(
                                text = "Di $roomContextTitle",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            TextField(
                value = filterState.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                placeholder = {
                    Text(text = "Cari pesan atau kata kunci...")
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (filterState.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Hapus kata kunci",
                            )
                        }
                    }
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .animateContentSize(WaVaultMotion.standardSpring())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (viewModel.initialRoomId != null) {
                    FilterChip(
                        selected = filterState.scopeToRoom,
                        onClick = viewModel::toggleScopeToRoom,
                        label = { Text(if (filterState.scopeToRoom) "Obrolan Ini" else "Semua Arsip") },
                        border = null,
                        colors = tonalFilterChipColors(),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }

                FilterChip(
                    selected = filterState.selectedSender != null,
                    onClick = { showSenderSheet = true },
                    label = {
                        Text(filterState.selectedSender ?: "Pengirim")
                    },
                    border = null,
                    colors = tonalFilterChipColors(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )

                Box {
                    FilterChip(
                        selected = filterState.selectedMediaType != null,
                        onClick = { showMediaMenu = true },
                        label = {
                            Text(filterState.selectedMediaType?.displayLabel() ?: "Media")
                        },
                        border = null,
                        colors = tonalFilterChipColors(),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PermMedia,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    DropdownMenu(
                        expanded = showMediaMenu,
                        onDismissRequest = { showMediaMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Semua media") },
                            onClick = {
                                viewModel.selectMediaType(null)
                                showMediaMenu = false
                            },
                        )
                        listOf(
                            MediaType.IMAGE,
                            MediaType.VIDEO,
                            MediaType.AUDIO,
                            MediaType.DOCUMENT,
                            MediaType.STICKER,
                        ).forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.displayLabel()) },
                                onClick = {
                                    viewModel.selectMediaType(type)
                                    showMediaMenu = false
                                },
                            )
                        }
                    }
                }

                Box {
                    FilterChip(
                        selected = filterState.datePreset != DateRangePreset.ANY,
                        onClick = { showDateMenu = true },
                        label = { Text(filterState.datePreset.label) },
                        border = null,
                        colors = tonalFilterChipColors(),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    DropdownMenu(
                        expanded = showDateMenu,
                        onDismissRequest = { showDateMenu = false },
                    ) {
                        DateRangePreset.entries.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text(preset.label) },
                                onClick = {
                                    viewModel.selectDatePreset(preset)
                                    showDateMenu = false
                                },
                            )
                        }
                    }
                }

                if (filterState.selectedSender != null ||
                    filterState.selectedMediaType != null ||
                    filterState.datePreset != DateRangePreset.ANY
                ) {
                    FilterChip(
                        selected = false,
                        onClick = viewModel::clearAllFilters,
                        label = { Text("Hapus filter") },
                        border = null,
                        colors = tonalFilterChipColors(),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }

            when {
                !hasActiveCriteria -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyStateView(
                            icon = Icons.Rounded.Search,
                            title = "Pencarian offline instan",
                            description = "Cari kata kunci di seluruh pesan atau saring menurut pengirim, jenis media, dan rentang tanggal.",
                        )
                    }
                }

                results.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyStateView(
                            icon = Icons.Rounded.SearchOff,
                            title = "Tidak ada pesan yang cocok",
                            description = "Coba kata kunci lain atau ubah filter pencarian yang aktif.",
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = results,
                            key = { item -> item.id },
                            contentType = { "search_result" },
                        ) { item ->
                            SearchResultCard(
                                item = item,
                                highlightTokens = highlightTokens,
                                highlightStyle = highlightSpanStyle,
                                onClick = { onResultClick(item.roomId, item.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSenderSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSenderSheet = false },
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
                    text = "Saring menurut pengirim",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                SenderFilterRow(
                    label = "Semua pengirim",
                    selected = filterState.selectedSender == null,
                    onClick = {
                        viewModel.selectSender(null)
                        showSenderSheet = false
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                availableSenders.forEach { sender ->
                    SenderFilterRow(
                        label = sender,
                        selected = filterState.selectedSender == sender,
                        onClick = {
                            viewModel.selectSender(sender)
                            showSenderSheet = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultUiModel,
    highlightTokens: List<String>,
    highlightStyle: SpanStyle,
    onClick: () -> Unit,
) {
    val formatted = remember(item.content, item.mediaType) {
        MessageContentFormatter.format(item.content, item.mediaType)
    }
    val displayText = remember(formatted, item.mediaType, item.content) {
        val base = when {
            formatted.hasOmittedMedia &&
                formatted.placeholderType == null &&
                formatted.displayText.isNotEmpty() -> "Media · ${formatted.displayText}"

            formatted.displayText.isEmpty() && item.mediaType != MediaType.NONE -> item.content
            else -> formatted.displayText
        }
        if (formatted.isEdited && base.isNotEmpty()) {
            "$base (${formatted.editedLabel})"
        } else {
            base
        }
    }
    val snippet = remember(displayText, highlightTokens, highlightStyle) {
        buildHighlightedSnippet(displayText, highlightTokens, highlightStyle)
    }

    TonalCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.roomTitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = item.formattedTime,
                style = MaterialTheme.typography.labelSmall.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!item.sender.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.sender,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = snippet,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SenderFilterRow(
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
                    contentDescription = "Dipilih",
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

internal fun buildHighlightedSnippet(
    content: String,
    tokens: List<String>,
    highlightStyle: SpanStyle,
): AnnotatedString {
    if (tokens.isEmpty() || content.isEmpty()) return AnnotatedString(content)
    return buildAnnotatedString {
        append(content)
        val lowerContent = content.lowercase()
        for (token in tokens) {
            var searchFrom = 0
            while (searchFrom < lowerContent.length) {
                val matchIndex = lowerContent.indexOf(token, startIndex = searchFrom)
                if (matchIndex < 0) break
                addStyle(
                    style = highlightStyle,
                    start = matchIndex,
                    end = (matchIndex + token.length).coerceAtMost(content.length),
                )
                searchFrom = matchIndex + token.length
            }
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
    MediaType.NONE -> "Teks"
    MediaType.IMAGE -> "Foto"
    MediaType.VIDEO -> "Video"
    MediaType.AUDIO -> "Audio"
    MediaType.DOCUMENT -> "Dokumen"
    MediaType.STICKER -> "Stiker"
    MediaType.OTHER -> "Berkas"
}
