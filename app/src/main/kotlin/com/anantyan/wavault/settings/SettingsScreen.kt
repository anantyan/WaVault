package com.anantyan.wavault.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anantyan.wavault.core.model.MAX_FONT_SCALE
import com.anantyan.wavault.core.model.MIN_FONT_SCALE
import com.anantyan.wavault.core.model.ThemeMode
import com.anantyan.wavault.core.ui.component.ChatBubbleSurface
import com.anantyan.wavault.core.ui.theme.tabular
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsGroupPosition {
    SINGLE,
    FIRST,
    MIDDLE,
    LAST,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val canUseBiometric by viewModel.canUseBiometric.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showIdentitySheet by rememberSaveable { mutableStateOf(false) }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showFontScaleSheet by rememberSaveable { mutableStateOf(false) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshBiometricAvailability()
    }

    val indonesianLocale = remember { Locale.forLanguageTag("id-ID") }
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Pengaturan") },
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
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
            ),
        ) {
            item(key = "section_identity") {
                SettingsSectionTitle(title = "Identitas")
            }

            item(key = "group_identity") {
                val identitySummary = buildIdentitySummary(
                    displayName = preferences.ownerDisplayName,
                    phoneNumber = preferences.ownerPhoneNumber,
                )
                SettingsListItem(
                    icon = Icons.Rounded.Person,
                    title = "Identitas WhatsApp",
                    subtitle = identitySummary,
                    position = SettingsGroupPosition.SINGLE,
                    onClick = { showIdentitySheet = true },
                )
            }

            item(key = "section_appearance") {
                SettingsSectionTitle(title = "Tampilan")
            }

            item(key = "group_appearance") {
                val themeIcon = when (preferences.themeMode) {
                    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                    ThemeMode.LIGHT -> Icons.Rounded.LightMode
                    ThemeMode.DARK -> Icons.Rounded.DarkMode
                }
                val themeSummary = when (preferences.themeMode) {
                    ThemeMode.SYSTEM -> "Mengikuti sistem"
                    ThemeMode.LIGHT -> "Terang"
                    ThemeMode.DARK -> "Gelap"
                }
                val dynamicSummary = when {
                    !dynamicSupported -> "Tersedia di Android 12+; memakai palet Emerald-Sage"
                    preferences.dynamicColor -> "Mengikuti warna wallpaper sistem"
                    else -> "Palet khas Emerald-Sage WaVault"
                }
                val formattedScale = String.format(indonesianLocale, "%.2fx", preferences.fontScale)
                val fontScaleSummary = "${fontScaleLabel(preferences.fontScale)} ($formattedScale)"

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsListItem(
                        icon = themeIcon,
                        title = "Tema tampilan",
                        subtitle = themeSummary,
                        position = SettingsGroupPosition.FIRST,
                        onClick = { showThemeDialog = true },
                    )
                    SettingsSwitchItem(
                        icon = Icons.Rounded.Palette,
                        title = "Warna dinamis",
                        subtitle = dynamicSummary,
                        checked = dynamicSupported && preferences.dynamicColor,
                        enabled = dynamicSupported,
                        position = SettingsGroupPosition.MIDDLE,
                        onCheckedChange = viewModel::setDynamicColor,
                    )
                    SettingsListItem(
                        icon = Icons.Rounded.FormatSize,
                        title = "Ukuran teks",
                        subtitle = fontScaleSummary,
                        position = SettingsGroupPosition.LAST,
                        onClick = { showFontScaleSheet = true },
                    )
                }
            }

            item(key = "section_security") {
                SettingsSectionTitle(title = "Keamanan & Privasi")
            }

            item(key = "group_security") {
                val biometricSummary = when {
                    !canUseBiometric -> "Atur PIN, pola, atau biometrik di Pengaturan perangkat"
                    preferences.biometricLockEnabled -> "Biometrik atau PIN perangkat aktif"
                    else -> "Nonaktif • Lindungi arsip saat dibuka"
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsSwitchItem(
                        icon = Icons.Rounded.Lock,
                        title = "Kunci aplikasi",
                        subtitle = biometricSummary,
                        checked = preferences.biometricLockEnabled && canUseBiometric,
                        enabled = canUseBiometric,
                        position = SettingsGroupPosition.FIRST,
                        onCheckedChange = viewModel::setBiometricLockEnabled,
                    )
                    SettingsListItem(
                        icon = Icons.Rounded.Shield,
                        title = "Privasi & penyimpanan lokal",
                        subtitle = "100% lokal • allowBackup nonaktif",
                        position = SettingsGroupPosition.LAST,
                        onClick = { showPrivacyDialog = true },
                    )
                }
            }
        }
    }

    if (showIdentitySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var phoneInput by rememberSaveable(showIdentitySheet) {
            mutableStateOf(preferences.ownerPhoneNumber)
        }
        var nameInput by rememberSaveable(showIdentitySheet) {
            mutableStateOf(preferences.ownerDisplayName)
        }
        val hasExisting = preferences.ownerPhoneNumber.isNotBlank() ||
            preferences.ownerDisplayName.isNotBlank()

        ModalBottomSheet(
            onDismissRequest = { showIdentitySheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Identitas Bubble Kanan",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Otomatis menempatkan pesan Anda di sisi kanan pada semua arsip kecuali ada pilihan manual per obrolan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("Nomor Telepon WhatsApp Anda") },
                    placeholder = { Text("Contoh: 081234567890 atau +62 812-3456-7890") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nama Profil WhatsApp (Opsional)") },
                    placeholder = { Text("Contoh: Arya") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hasExisting) {
                        TextButton(
                            onClick = {
                                viewModel.setOwnerIdentity("", "")
                                showIdentitySheet = false
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Identitas pengguna dihapus")
                                }
                            },
                        ) {
                            Text("Hapus")
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { showIdentitySheet = false }) {
                        Text("Batal")
                    }
                    FilledTonalButton(
                        onClick = {
                            viewModel.setOwnerIdentity(phoneInput, nameInput)
                            showIdentitySheet = false
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Identitas pengguna disimpan")
                            }
                        },
                    ) {
                        Text("Simpan")
                    }
                }
            }
        }
    }

    if (showThemeDialog) {
        val options = listOf(
            ThemeMode.SYSTEM to "Mengikuti sistem",
            ThemeMode.LIGHT to "Terang",
            ThemeMode.DARK to "Gelap",
        )
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Tema tampilan") },
            text = {
                Column(modifier = Modifier.selectableGroup()) {
                    options.forEach { (mode, label) ->
                        val selected = preferences.themeMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        viewModel.setThemeMode(mode)
                                        showThemeDialog = false
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null,
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Tutup")
                }
            },
        )
    }

    if (showFontScaleSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val formattedScale = String.format(indonesianLocale, "%.2fx", preferences.fontScale)

        ModalBottomSheet(
            onDismissRequest = { showFontScaleSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ukuran Teks Pesan",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            text = formattedScale,
                            style = MaterialTheme.typography.labelLarge.tabular,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChatBubbleSurface(isOutgoing = false) {
                        Text(
                            text = "Pratinjau bubble masuk pada skala $formattedScale.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ChatBubbleSurface(
                            isOutgoing = true,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        ) {
                            Text(
                                text = "Pesan Anda di sisi kanan terlihat rapi.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                Slider(
                    value = preferences.fontScale,
                    onValueChange = { raw ->
                        val stepped = ((raw * 20f).roundToInt() / 20f)
                            .coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
                        viewModel.setFontScale(stepped)
                    },
                    valueRange = MIN_FONT_SCALE..MAX_FONT_SCALE,
                    steps = 8,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (preferences.fontScale != 1.0f) {
                        TextButton(onClick = { viewModel.setFontScale(1.0f) }) {
                            Text("Atur Ulang")
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    FilledTonalButton(onClick = { showFontScaleSheet = false }) {
                        Text("Selesai")
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text("Privasi & Penyimpanan Lokal") },
            text = {
                Text(
                    "Seluruh database pesan dan lampiran media disimpan lokal di ruang pribadi WaVault dengan allowBackup dinonaktifkan.\n\nIzin internet hanya digunakan saat Anda membuka tab Info Penting untuk mengunduh model bahasa ML Kit secara lokal satu kali.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Mengerti")
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsListItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    position: SettingsGroupPosition,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailing: @Composable (() -> Unit)? = {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    },
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = settingsItemShape(position),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SettingsRowContent(
            icon = icon,
            title = title,
            subtitle = subtitle,
            enabled = enabled,
            trailing = trailing,
        )
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    position: SettingsGroupPosition,
    onCheckedChange: (Boolean) -> Unit,
) {
    val shape = settingsItemShape(position)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
    ) {
        SettingsRowContent(
            icon = icon,
            title = title,
            subtitle = subtitle,
            enabled = enabled,
            trailing = {
                Switch(
                    checked = checked,
                    onCheckedChange = null,
                    enabled = enabled,
                )
            },
        )
    }
}

@Composable
private fun SettingsRowContent(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    trailing: @Composable (() -> Unit)?,
) {
    val titleAlpha = if (enabled) 1f else 0.48f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = titleAlpha),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = titleAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

private fun settingsItemShape(position: SettingsGroupPosition): Shape = when (position) {
    SettingsGroupPosition.SINGLE -> RoundedCornerShape(24.dp)
    SettingsGroupPosition.FIRST -> RoundedCornerShape(
        topStart = 24.dp,
        topEnd = 24.dp,
        bottomStart = 6.dp,
        bottomEnd = 6.dp,
    )

    SettingsGroupPosition.MIDDLE -> RoundedCornerShape(6.dp)
    SettingsGroupPosition.LAST -> RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 6.dp,
        bottomStart = 24.dp,
        bottomEnd = 24.dp,
    )
}

private fun buildIdentitySummary(
    displayName: String,
    phoneNumber: String,
): String {
    val cleanName = displayName.trim()
    val cleanPhone = phoneNumber.trim()
    return when {
        cleanName.isNotEmpty() && cleanPhone.isNotEmpty() -> "$cleanName • $cleanPhone"
        cleanName.isNotEmpty() -> cleanName
        cleanPhone.isNotEmpty() -> cleanPhone
        else -> "Default (You / Anda) • Ketuk untuk atur"
    }
}

private fun fontScaleLabel(scale: Float): String = when {
    scale <= 0.9f -> "Kecil"
    scale < 1.08f -> "Normal"
    scale < 1.25f -> "Besar"
    else -> "Sangat Besar"
}
