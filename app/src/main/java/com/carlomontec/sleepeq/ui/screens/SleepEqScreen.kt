package com.carlomontec.sleepeq.ui.screens

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carlomontec.sleepeq.audio.AudioFrame
import com.carlomontec.sleepeq.audio.AudioInputOption
import com.carlomontec.sleepeq.data.VisualizerSettings
import com.carlomontec.sleepeq.media.NowPlayingState
import com.carlomontec.sleepeq.scrobble.ScrobbleUiStatus
import com.carlomontec.sleepeq.sync.FadeSyncState
import com.carlomontec.sleepeq.sync.SyncFadePhase
import com.carlomontec.sleepeq.ui.theme.OledBlack
import com.carlomontec.sleepeq.ui.theme.SleepPalettes
import com.carlomontec.sleepeq.ui.visualizer.VisualizerRegistry

@Composable
fun SleepEqScreen(
    frame: AudioFrame,
    nowPlaying: NowPlayingState,
    settings: VisualizerSettings,
    scrobbleStatus: ScrobbleUiStatus,
    fadeSync: FadeSyncState,
    availableInputs: List<AudioInputOption>,
    activeInputLabel: String,
    hasMicPermission: Boolean,
    hasListenerAccess: Boolean,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onOpenVolumeFader: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onToggleScrobble: () -> Unit,
    onConnectLastFm: (
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit,
    onDisconnectLastFm: () -> Unit,
    initialApiKey: String,
    initialApiSecret: String,
    initialUsername: String
) {
    var controlsVisible by remember { mutableStateOf(false) }
    var showLastFmDialog by remember { mutableStateOf(false) }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val basePalette = SleepPalettes.byId(settings.paletteId)
    val driftTransition = rememberInfiniteTransition(label = "colorDrift")
    val driftPhase by driftTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 45_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "driftPhase"
    )
    val palette = if (settings.colorDriftEnabled) basePalette.drifted(driftPhase) else basePalette
    val renderer = VisualizerRegistry.byId(settings.styleId)
    val rawFadeFactor = when (fadeSync.phase) {
        SyncFadePhase.FADING -> fadeSync.factor
        SyncFadePhase.COMPLETED -> 0f
        else -> 1f
    }
    val smoothFadeFactor by animateFloatAsState(
        targetValue = rawFadeFactor,
        animationSpec = tween(durationMillis = 800),
        label = "fadeFactor"
    )
    val effectiveSettings = settings.copy(
        intensity = (settings.intensity * smoothFadeFactor).coerceIn(0f, 1f),
        saturation = (settings.saturation * smoothFadeFactor).coerceIn(0f, 1f)
    )
    val accent = palette.swatchColor(effectiveSettings.saturation, effectiveSettings.intensity)
    val softTextColor = palette.adjusted(palette.high, effectiveSettings.saturation * 0.6f, effectiveSettings.intensity)
        .copy(alpha = (0.78f * smoothFadeFactor).coerceIn(0f, 0.78f))
    val dimTextColor = softTextColor.copy(alpha = (0.45f * smoothFadeFactor).coerceIn(0f, 0.45f))

    val smoothTimeFraction by animateFloatAsState(
        targetValue = fadeSync.timeFraction,
        animationSpec = tween(durationMillis = 900),
        label = "fadeTimer"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { controlsVisible = !controlsVisible }
    ) {
        // Active modular visualizer canvas (fades smoothly to zero with VolumeFader)
        renderer.Render(
            frame = frame,
            palette = palette,
            settings = effectiveSettings,
            modifier = Modifier.fillMaxSize()
        )

        // Minimal song + artist readout (tighter top margin in landscape)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = if (isLandscape) 22.dp else 56.dp,
                    start = 28.dp,
                    end = 28.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (nowPlaying.hasTrack) {
                Text(
                    text = nowPlaying.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = softTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (nowPlaying.artist.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = nowPlaying.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = dimTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            } else if (!hasListenerAccess) {
                Text(
                    text = "tap to connect song title",
                    style = MaterialTheme.typography.labelSmall,
                    color = dimTextColor,
                    modifier = Modifier.clickable { onOpenListenerSettings() }
                )
            }
        }

        // Mic permission prompt only if missing
        if (!hasMicPermission) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF141414))
                    .border(1.dp, palette.mid.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .clickable { onRequestMicPermission() }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "enable microphone",
                    style = MaterialTheme.typography.bodyMedium,
                    color = softTextColor
                )
            }
        }

        // Subtle tap-to-reveal sleep controls (compact & centered in landscape)
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    horizontal = if (isLandscape) 32.dp else 20.dp,
                    vertical = if (isLandscape) 16.dp else 28.dp
                )
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xE00B0B0B))
                    .border(1.dp, Color(0xFF222222), RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(
                        horizontal = 18.dp,
                        vertical = if (isLandscape) 12.dp else 16.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp)
            ) {
                // Style switcher + drift & reflection toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VisualizerRegistry.styles.forEach { style ->
                            val selected = style.id == settings.styleId
                            Text(
                                text = style.label.lowercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) accent else Color(0xFF888888),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) Color(0xFF1A1A1A) else Color.Transparent)
                                    .clickable {
                                        onSettingsChange(settings.copy(styleId = style.id))
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (settings.colorDriftEnabled) "drift: on" else "drift: off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.colorDriftEnabled) accent else Color(0xFF888888),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onSettingsChange(
                                        settings.copy(colorDriftEnabled = !settings.colorDriftEnabled)
                                    )
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "fade",
                            style = MaterialTheme.typography.labelSmall,
                            color = basePalette.swatchColor(),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenVolumeFader() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                // Palette swatches + reflection toggle (when on EQ Bands)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SleepPalettes.all.forEach { p ->
                            val selected = p.id == settings.paletteId
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(p.swatchColor())
                                    .border(
                                        width = if (selected) 2.dp else 0.dp,
                                        color = if (selected) Color.White.copy(alpha = 0.8f) else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onSettingsChange(settings.copy(paletteId = p.id))
                                    }
                            )
                        }
                    }

                    if (settings.styleId == "eq_bands") {
                        Text(
                            text = if (settings.showMirrorReflection) "reflect: on" else "reflect: off",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9A9A9A),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onSettingsChange(
                                        settings.copy(showMirrorReflection = !settings.showMirrorReflection)
                                    )
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "color intensity",
                                value = settings.intensity,
                                accent = accent,
                                onValueChange = { onSettingsChange(settings.copy(intensity = it)) }
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "saturation",
                                value = settings.saturation,
                                accent = accent,
                                onValueChange = { onSettingsChange(settings.copy(saturation = it)) }
                            )
                        }
                    }
                } else {
                    LabeledSlider(
                        label = "color intensity",
                        value = settings.intensity,
                        accent = accent,
                        onValueChange = { onSettingsChange(settings.copy(intensity = it)) }
                    )

                    LabeledSlider(
                        label = "saturation",
                        value = settings.saturation,
                        accent = accent,
                        onValueChange = { onSettingsChange(settings.copy(saturation = it)) }
                    )
                }

                // Mic input selector (defaults to built-in mic even when USB audio out is active)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "input: $activeInputLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9A9A9A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "switch",
                        style = MaterialTheme.typography.labelSmall,
                        color = softTextColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val options = if (availableInputs.isNotEmpty()) availableInputs else return@clickable
                                val idx = options.indexOfFirst { it.id == settings.audioInputId }
                                val next = options[(idx + 1) % options.size]
                                onSettingsChange(settings.copy(audioInputId = next.id))
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Minimal Last.fm scrobbler row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusLabel = when {
                        !scrobbleStatus.isConnected -> "last.fm: not connected"
                        !scrobbleStatus.enabled -> "last.fm: paused"
                        scrobbleStatus.queuedCount > 0 ->
                            "last.fm: ${scrobbleStatus.scrobbledCount} ok · ${scrobbleStatus.queuedCount} queued"
                        else -> "last.fm: ${scrobbleStatus.username} (${scrobbleStatus.scrobbledCount})"
                    }

                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (scrobbleStatus.isConnected && scrobbleStatus.enabled) accent else dimTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showLastFmDialog = true }
                            .padding(vertical = 4.dp)
                    )

                    if (scrobbleStatus.isConnected) {
                        Text(
                            text = if (scrobbleStatus.enabled) "pause" else "resume",
                            style = MaterialTheme.typography.labelSmall,
                            color = softTextColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleScrobble() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    } else {
                        Text(
                            text = "connect",
                            style = MaterialTheme.typography.labelSmall,
                            color = softTextColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showLastFmDialog = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!hasListenerAccess) {
                    Text(
                        text = "song reader off — tap to grant notification access",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent.copy(alpha = 0.7f),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clickable { onOpenListenerSettings() }
                            .padding(top = 2.dp)
                    )
                }
            }
        }

        // Whisper-thin bottom timer bar synced to VolumeFader
        if (fadeSync.isActive && smoothTimeFraction > 0.001f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color(0xFF141414))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(smoothTimeFraction)
                        .height(3.dp)
                        .background(
                            palette.adjusted(
                                palette.mid,
                                effectiveSettings.saturation.coerceAtLeast(0.15f),
                                (effectiveSettings.intensity).coerceAtLeast(0.22f)
                            )
                        )
                )
            }
        }
    }

    if (showLastFmDialog) {
        LastFmDialog(
            isConnected = scrobbleStatus.isConnected,
            connectedUser = scrobbleStatus.username,
            accent = accent,
            initialApiKey = initialApiKey,
            initialApiSecret = initialApiSecret,
            initialUsername = initialUsername,
            onDismiss = { showLastFmDialog = false },
            onDisconnect = {
                onDisconnectLastFm()
                showLastFmDialog = false
            },
            onConnect = { key, secret, user, pass, onDone ->
                onConnectLastFm(key, secret, user, pass) { ok, err ->
                    onDone(ok, err)
                    if (ok) showLastFmDialog = false
                }
            }
        )
    }
}

@Composable
private fun LastFmDialog(
    isConnected: Boolean,
    connectedUser: String,
    accent: Color,
    initialApiKey: String,
    initialApiSecret: String,
    initialUsername: String,
    onDismiss: () -> Unit,
    onDisconnect: () -> Unit,
    onConnect: (
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit
) {
    var apiKey by remember { mutableStateOf(initialApiKey) }
    var apiSecret by remember { mutableStateOf(initialApiSecret) }
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = Color(0xFF333333),
        focusedTextColor = Color(0xFFE0E0E0),
        unfocusedTextColor = Color(0xFFC0C0C0),
        focusedLabelColor = accent,
        unfocusedLabelColor = Color(0xFF888888),
        cursorColor = accent
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0E0E0E),
        titleContentColor = Color(0xFFE0E0E0),
        title = {
            Text(
                text = if (isConnected) "Last.fm ($connectedUser)" else "Connect Last.fm",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Uses your free Last.fm API key & secret (last.fm/api/account/create). Your password is exchanged once for a session key and never stored.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF888888)
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiSecret,
                    onValueChange = { apiSecret = it },
                    label = { Text("API Secret") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE57373)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && apiKey.isNotBlank() && apiSecret.isNotBlank() &&
                    username.isNotBlank() && password.isNotBlank(),
                onClick = {
                    busy = true
                    errorMsg = null
                    onConnect(apiKey, apiSecret, username, password) { ok, err ->
                        busy = false
                        if (!ok) errorMsg = err ?: "Could not connect"
                    }
                }
            ) {
                Text(if (busy) "connecting..." else "connect", color = accent)
            }
        },
        dismissButton = {
            Row {
                if (isConnected) {
                    TextButton(onClick = onDisconnect) {
                        Text("disconnect", color = Color(0xFFE57373))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("close", color = Color(0xFF9A9A9A))
                }
            }
        }
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF9A9A9A)
            )
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF707070)
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0.05f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent.copy(alpha = 0.8f),
                inactiveTrackColor = Color(0xFF222222)
            ),
            modifier = Modifier.height(28.dp)
        )
    }
}
