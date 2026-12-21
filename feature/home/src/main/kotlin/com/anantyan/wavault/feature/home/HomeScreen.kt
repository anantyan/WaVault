package com.anantyan.wavault.feature.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anantyan.wavault.core.model.ChatRoom
import com.anantyan.wavault.core.model.ImportProgress
import com.anantyan.wavault.core.model.ImportState
import com.anantyan.wavault.core.model.MessageContentFormatter
import com.anantyan.wavault.core.ui.component.EmptyStateView
import com.anantyan.wavault.core.ui.component.TonalCard
import com.anantyan.wavault.core.ui.component.WaVaultAvatar
import com.anantyan.wavault.core.ui.component.WaVaultBrandMark
import com.anantyan.wavault.core.ui.component.WaVaultSectionHeader
import com.anantyan.wavault.core.ui.motion.WaVaultMotion
import com.anantyan.wavault.core.ui.theme.tabular
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.text.NumberFormat
import java.util.Locale

private val INDONESIAN_LOCALE: Locale = Locale.forLanguageTag("id-ID")
private val INDONESIAN_INTEGER_FORMAT: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
    NumberFormat.getIntegerInstance(INDONESIAN_LOCALE)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenRoom: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAnalytics: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
    selectedRoomId: Long? = null,
    onRoomDeleted: (Long) -> Unit = {},
    onImportUris: (List<Uri>) -> Unit = {},
    importMessages: Flow<String> = emptyFlow(),
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val roomsState by viewModel.roomsState.collectAsStateWithLifecycle()
    val rooms = roomsState.items
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val layoutDirection = LocalLayoutDirection.current

    var renameTarget by remember { mutableStateOf<ChatRoom?>(null) }
    var renameDraft by rememberSaveable { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ChatRoom?>(null) }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportUris(listOf(uri))
        }
    }

    LaunchedEffect(importMessages) {
        importMessages.collect { message ->
            snackbarHostState.showSnackbar(message = message)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        WaVaultBrandMark(size = 28.dp)
                        Text(
                            text = "WaVault",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari pesan di arsip",
                        )
                    }
                    IconButton(onClick = onOpenAnalytics) {
                        Icon(
                            imageVector = Icons.Rounded.Insights,
                            contentDescription = "Buka analitik arsip",
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Buka pengaturan",
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    documentPickerLauncher.launch(
                        arrayOf(
                            "application/zip",
                            "application/x-zip-compressed",
                            "application/octet-stream",
                            "text/plain",
                        ),
                    )
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Impor arsip WhatsApp",
                )
            }
        },
    ) { innerPadding ->
        val isImporting = importProgress.state == ImportState.EXTRACTING ||
            importProgress.state == ImportState.PARSING

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (importProgress.state != ImportState.IDLE) {
                item(key = "import_progress_banner", contentType = "import_banner") {
                    ImportProgressBanner(
                        progress = importProgress,
                        onDismiss = viewModel::dismissImportBanner,
                    )
                }
            }

            if (roomsState.isLoaded && rooms.isEmpty() && !isImporting) {
                item(key = "empty_vault_state", contentType = "empty_state") {
                    EmptyStateView(
                        icon = Icons.Rounded.FolderZip,
                        title = "Belum ada arsip diimpor",
                        description = "Ketuk + untuk memilih ekspor WhatsApp (.zip atau .txt), atau bagikan langsung dari WhatsApp.",
                    )
                }
            } else if (rooms.isNotEmpty()) {
                item(key = "vault_summary_header", contentType = "summary_header") {
                    val totalMessages = remember(rooms) { rooms.sumOf { it.room.messageCount } }
                    val totalBytes = remember(rooms) { rooms.sumOf { it.dirBytes } }
                    WaVaultSectionHeader(
                        title = "Arsip Tersimpan",
                        trailing = "${rooms.size} Arsip  •  ${formatHomeCount(totalMessages)} Pesan  •  ${HomeViewModel.formatByteSize(totalBytes)}",
                    )
                }
                items(
                    items = rooms,
                    key = { item -> item.room.id },
                    contentType = { "chat_room" },
                ) { item ->
                    ChatRoomCard(
                        model = item,
                        isSelected = item.room.id == selectedRoomId,
                        onClick = { onOpenRoom(item.room.id) },
                        onRenameClick = {
                            renameTarget = item.room
                            renameDraft = item.room.title
                        },
                        onDeleteClick = {
                            deleteTarget = item.room
                        },
                        modifier = Modifier.animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = WaVaultMotion.standardSpring(),
                        ),
                    )
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ubah nama arsip") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Judul arsip") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameRoom(target.id, renameDraft)
                        renameTarget = null
                    },
                    enabled = renameDraft.trim().isNotEmpty(),
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Batal")
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus arsip?") },
            text = {
                Text(
                    "\"${target.title}\" beserta seluruh pesan dan media lokalnya akan dihapus permanen dari perangkat ini.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteRoom(target.id, target.mediaDirPath)
                        onRoomDeleted(target.id)
                        deleteTarget = null
                    },
                ) {
                    Text(
                        text = "Hapus",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun ImportProgressBanner(
    progress: ImportProgress,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetFraction = when (progress.state) {
        ImportState.EXTRACTING -> 0.25f
        ImportState.PARSING -> (0.35f + (progress.savedMessages.coerceAtMost(5000) / 5000f) * 0.60f)
            .coerceIn(0.35f, 0.95f)
        ImportState.COMPLETED -> 1f
        ImportState.FAILED,
        ImportState.IDLE,
        -> 0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = WaVaultMotion.standardSpring(),
        label = "ImportProgress",
    )

    TonalCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = if (progress.state == ImportState.FAILED) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (progress.state == ImportState.FAILED) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
    ) {
        AnimatedContent(
            targetState = progress.state,
            transitionSpec = { WaVaultMotion.bannerTransitionSpec() },
            label = "ImportBannerContent",
        ) { state ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (state) {
                        ImportState.COMPLETED -> {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        ImportState.FAILED -> {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        ImportState.EXTRACTING,
                        ImportState.PARSING,
                        ImportState.IDLE,
                        -> Unit
                    }

                    val headline = when (state) {
                        ImportState.EXTRACTING -> "Mengekstrak arsip..."
                        ImportState.PARSING -> "Mengimpor ${formatHomeCount(progress.savedMessages)} pesan..."
                        ImportState.COMPLETED -> "Berhasil mengimpor ${formatHomeCount(progress.savedMessages)} pesan"
                        ImportState.FAILED -> progress.errorMessage ?: "Gagal mengimpor arsip chat"
                        ImportState.IDLE -> ""
                    }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall.tabular,
                        modifier = Modifier.weight(1f),
                    )
                    if (state == ImportState.COMPLETED || state == ImportState.FAILED) {
                        TextButton(onClick = onDismiss) {
                            Text("Tutup")
                        }
                    }
                }

                AnimatedVisibility(visible = state == ImportState.EXTRACTING || state == ImportState.PARSING) {
                    Column {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { animatedFraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatRoomCard(
    model: HomeRoomUiModel,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val room = model.room

    TonalCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WaVaultAvatar(
                title = room.title,
                size = 44.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = room.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (model.formattedTime.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = model.formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val preview = remember(room.lastMessagePreview) {
                    room.lastMessagePreview?.let { raw ->
                        val formatted = MessageContentFormatter.format(raw)
                        val base = if (formatted.hasOmittedMedia &&
                            formatted.placeholderType == null &&
                            formatted.displayText.isNotEmpty()
                        ) {
                            "Media · ${formatted.displayText}"
                        } else {
                            formatted.displayText
                        }
                        if (formatted.isEdited && base.isNotEmpty()) {
                            "$base (${formatted.editedLabel})"
                        } else {
                            base
                        }
                    }?.takeIf { it.isNotBlank() }
                }
                if (preview != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${formatHomeCount(room.messageCount)} pesan  •  ${model.formattedSize}",
                    style = MaterialTheme.typography.labelSmall.tabular,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opsi arsip untuk ${room.title}",
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Ubah Nama") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Rounded.Edit, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onRenameClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Hapus") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteClick()
                        },
                    )
                }
            }
        }
    }
}

private fun formatHomeCount(value: Int): String =
    INDONESIAN_INTEGER_FORMAT.get()?.format(value) ?: value.toString()
