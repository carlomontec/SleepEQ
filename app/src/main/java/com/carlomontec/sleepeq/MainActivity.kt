package com.carlomontec.sleepeq

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.carlomontec.sleepeq.audio.MicAudioEngine
import com.carlomontec.sleepeq.data.SleepEqPreferences
import com.carlomontec.sleepeq.data.VisualizerSettings
import com.carlomontec.sleepeq.media.MediaNotificationListener
import com.carlomontec.sleepeq.media.NowPlayingBus
import com.carlomontec.sleepeq.scrobble.LastFmResult
import com.carlomontec.sleepeq.scrobble.ScrobbleTracker
import com.carlomontec.sleepeq.service.KeepAliveService
import com.carlomontec.sleepeq.sync.FadeSyncBus
import com.carlomontec.sleepeq.sync.SyncFadePhase
import com.carlomontec.sleepeq.ui.screens.SleepEqScreen
import com.carlomontec.sleepeq.ui.theme.SleepEqTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SleepEqPreferences
    private var settingsState by mutableStateOf(VisualizerSettings())
    private var hasMicPermission by mutableStateOf(false)
    private var hasListenerAccess by mutableStateOf(false)

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasMicPermission = granted
            if (granted) {
                KeepAliveService.start(this)
            }
        }

    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = SleepEqPreferences(this)
        settingsState = prefs.load()
        ScrobbleTracker.init(this)

        // Keep screen on for nightstand OLED use + immersive fullscreen.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersiveMode()
        applyWindowBrightness(settingsState.screenBrightness)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasListenerAccess = MediaNotificationListener.isAccessEnabled(this)

        if (hasMicPermission) {
            KeepAliveService.start(this)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            SleepEqTheme {
                val frame by MicAudioEngine.frames.collectAsState()
                val nowPlaying by NowPlayingBus.state.collectAsState()
                val scrobbleStatus by ScrobbleTracker.status.collectAsState()
                val fadeSync by FadeSyncBus.state.collectAsState()
                val uiScope = rememberCoroutineScope()

                val effectiveBrightness = when (fadeSync.phase) {
                    SyncFadePhase.FADING -> (settingsState.screenBrightness * fadeSync.factor).coerceAtLeast(0.01f)
                    SyncFadePhase.COMPLETED -> 0.01f
                    else -> settingsState.screenBrightness
                }
                LaunchedEffect(effectiveBrightness) {
                    applyWindowBrightness(effectiveBrightness)
                }

                SleepEqScreen(
                    frame = frame,
                    nowPlaying = nowPlaying,
                    settings = settingsState,
                    scrobbleStatus = scrobbleStatus,
                    fadeSync = fadeSync,
                    hasMicPermission = hasMicPermission,
                    hasListenerAccess = hasListenerAccess,
                    onSettingsChange = { updated ->
                        settingsState = updated
                        prefs.save(updated)
                        if (fadeSync.phase == SyncFadePhase.IDLE || fadeSync.phase == SyncFadePhase.HOLDING) {
                            applyWindowBrightness(updated.screenBrightness)
                        }
                    },
                    onOpenVolumeFader = {
                        val launchIntent = packageManager.getLaunchIntentForPackage(
                            FadeSyncBus.VOLUME_FADER_PACKAGE
                        )
                        if (launchIntent != null) {
                            FadeSyncBus.reset()
                            startActivity(launchIntent)
                        }
                    },
                    onRequestMicPermission = {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onOpenListenerSettings = {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    },
                    onToggleScrobble = {
                        ScrobbleTracker.toggleEnabled()
                    },
                    onConnectLastFm = { apiKey, apiSecret, username, password, onResult ->
                        uiScope.launch {
                            val res = ScrobbleTracker.connect(
                                context = this@MainActivity,
                                apiKey = apiKey,
                                apiSecret = apiSecret,
                                username = username,
                                password = password
                            )
                            onResult(
                                res is LastFmResult.Success,
                                if (res is LastFmResult.Failure) res.message else null
                            )
                        }
                    },
                    onDisconnectLastFm = {
                        ScrobbleTracker.disconnect()
                    },
                    initialApiKey = ScrobbleTracker.getCredentials().apiKey.ifBlank { BuildConfig.LASTFM_API_KEY },
                    initialApiSecret = ScrobbleTracker.getCredentials().apiSecret.ifBlank { BuildConfig.LASTFM_API_SECRET },
                    initialUsername = ScrobbleTracker.getCredentials().username
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasListenerAccess = MediaNotificationListener.isAccessEnabled(this)
        applyImmersiveMode()
        if (hasMicPermission) {
            KeepAliveService.start(this)
        }
    }

    private fun applyWindowBrightness(level: Float) {
        val lp = window.attributes
        lp.screenBrightness = level.coerceIn(0.01f, 1.0f)
        window.attributes = lp
    }

    private fun applyImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
