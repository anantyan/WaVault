package com.anantyan.wavault

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.anantyan.wavault.core.datastore.UserPreferencesDataSource
import com.anantyan.wavault.core.model.ThemeMode
import com.anantyan.wavault.core.model.UserPreferences
import com.anantyan.wavault.core.ui.component.WaVaultBrandMark
import com.anantyan.wavault.core.ui.theme.WaVaultTheme
import com.anantyan.wavault.importer.ChatImportEnqueuer
import com.anantyan.wavault.navigation.WaVaultNavHost
import com.anantyan.wavault.settings.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var chatImportEnqueuer: ChatImportEnqueuer

    @Inject
    lateinit var userPreferencesDataSource: UserPreferencesDataSource

    private val importMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    private var currentPreferences by mutableStateOf<UserPreferences?>(null)
    private var isUnlocked by mutableStateOf(false)
    private var authErrorMessage by mutableStateOf<String?>(null)
    private var isAuthenticating = false
    private var biometricPrompt: BiometricPrompt? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        isUnlocked = savedInstanceState?.getBoolean(KEY_UNLOCKED, false) ?: false

        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }

        lifecycleScope.launch {
            userPreferencesDataSource.preferences.collect { prefs ->
                val wasUnloaded = currentPreferences == null
                currentPreferences = prefs
                if (wasUnloaded && !isUnlocked) {
                    if (!prefs.biometricLockEnabled ||
                        !SettingsViewModel.checkBiometricAvailable(this@MainActivity)
                    ) {
                        isUnlocked = true
                    } else {
                        launchBiometricPrompt()
                    }
                }
            }
        }

        setContent {
            val prefs = currentPreferences
            val darkTheme = when (prefs?.themeMode ?: ThemeMode.SYSTEM) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val lastSystemBarKey = remember { arrayOfNulls<Pair<Boolean, Boolean>>(1) }
            val ready = prefs != null
            SideEffect {
                val targetKey = ready to darkTheme
                if (ready && lastSystemBarKey[0] != targetKey) {
                    lastSystemBarKey[0] = targetKey
                    val barStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(
                        statusBarStyle = barStyle,
                        navigationBarStyle = barStyle,
                    )
                }
            }

            val baseDensity = LocalDensity.current
            val appliedFontScale = prefs?.fontScale ?: 1.0f

            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = baseDensity.fontScale * appliedFontScale,
                ),
            ) {
                WaVaultTheme(
                    darkTheme = darkTheme,
                    dynamicColor = prefs?.dynamicColor ?: false,
                ) {
                    when {
                        prefs == null -> {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                            ) {}
                        }

                        prefs.biometricLockEnabled && !isUnlocked -> {
                            BiometricLockOverlay(
                                errorMessage = authErrorMessage,
                                onUnlockClick = ::launchBiometricPrompt,
                            )
                        }

                        else -> {
                            NotificationPermissionRequester()
                            WaVaultNavHost(
                                onImportUris = ::enqueueUris,
                                importMessages = importMessages.asSharedFlow(),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_UNLOCKED, isUnlocked)
    }

    override fun onStart() {
        super.onStart()
        val prefs = currentPreferences ?: return
        if (prefs.biometricLockEnabled && !isUnlocked && !isAuthenticating) {
            launchBiometricPrompt()
        }
    }

    override fun onStop() {
        super.onStop()
        val biometricEnabled = currentPreferences?.biometricLockEnabled == true
        if (!isChangingConfigurations && !isAuthenticating && biometricEnabled) {
            isUnlocked = false
            authErrorMessage = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun launchBiometricPrompt() {
        if (isAuthenticating) return
        if (!SettingsViewModel.checkBiometricAvailable(this)) {
            isUnlocked = true
            lifecycleScope.launch {
                userPreferencesDataSource.setBiometricLockEnabled(false)
            }
            return
        }

        isAuthenticating = true
        authErrorMessage = null
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isAuthenticating = false
                    authErrorMessage = null
                    isUnlocked = true
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    isAuthenticating = false
                    authErrorMessage = if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    ) {
                        "Autentikasi dibatalkan."
                    } else {
                        errString.toString()
                    }
                }

                override fun onAuthenticationFailed() {
                    authErrorMessage = "Autentikasi gagal, coba lagi."
                }
            },
        )
        biometricPrompt = prompt

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Buka WaVault")
            .setSubtitle("Verifikasi identitas untuk mengakses arsip chat")
            .setAllowedAuthenticators(SettingsViewModel.AUTHENTICATORS)
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun handleShareIntent(incomingIntent: Intent?) {
        val targetIntent = incomingIntent ?: return
        if ((targetIntent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return
        }
        val action = targetIntent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) {
            return
        }
        val uris = when (action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(targetIntent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let(::listOf)
                    .orEmpty()
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(
                    targetIntent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java,
                ).orEmpty()
            }

            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            enqueueUris(uris)
        }
        targetIntent.action = Intent.ACTION_MAIN
        targetIntent.removeExtra(Intent.EXTRA_STREAM)
        targetIntent.clipData = null
        setIntent(targetIntent)
    }

    private fun enqueueUris(uris: List<Uri>) {
        lifecycleScope.launch {
            val result = chatImportEnqueuer.enqueue(uris)
            val message = result.fold(
                onSuccess = { "Mengimpor arsip chat di latar belakang..." },
                onFailure = { err -> err.message ?: "Tidak dapat mengimpor file yang dipilih." },
            )
            importMessages.tryEmit(message)
        }
    }

    private companion object {
        const val KEY_UNLOCKED = "wavault_unlocked"
    }
}

@Composable
private fun NotificationPermissionRequester() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var hasRequested by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(Unit) {
        if (!hasRequested &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            hasRequested = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun BiometricLockOverlay(
    errorMessage: String?,
    onUnlockClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WaVaultBrandMark(size = 48.dp)
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "WaVault Terkunci",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "WaVault Terkunci",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = errorMessage ?: "Autentikasi biometrik atau kredensial perangkat diperlukan untuk membuka arsip Anda.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMessage != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(onClick = onUnlockClick) {
                    Text("Buka Kunci")
                }
            }
        }
    }
}
