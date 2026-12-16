package dev.wristbridge.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import dev.wristbridge.R
import kotlinx.coroutines.launch
import dev.wristbridge.ble.LinkState
import dev.wristbridge.service.BridgeState
import dev.wristbridge.ui.components.PairEnd
import dev.wristbridge.ui.components.PairStart
import dev.wristbridge.ui.components.cookieShape
import dev.wristbridge.ui.health.StepRing
import dev.wristbridge.ui.health.rememberTodaySummary
import androidx.compose.foundation.clickable

@Composable
fun HomeScreen(onMusic: () -> Unit, onContacts: () -> Unit, onCamera: () -> Unit, onFindPhone: () -> Unit, onHealth: () -> Unit, onSettings: () -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(onClick = onSettings, buttonSize = EdgeButtonSize.Small) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
            }
        },
    ) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Logo() }
            item { StatusCard() }
            item { FinishSetupCard() }
            item { NowPlayingCard(onMusic) }
            item { HealthPausedCard() }
            item { HealthCard(onHealth) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onCamera,
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = PairStart,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    ) { PairLabel(R.drawable.ic_camera, "Camera") }
                    Button(
                        onClick = onFindPhone,
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = PairEnd,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary),
                    ) { PairLabel(R.drawable.ic_find, "Find") }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onContacts,
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = PairStart,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    ) { PairLabel(R.drawable.ic_person, "People") }
                    Button(
                        onClick = onMusic,
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = PairEnd,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    ) { PairLabel(R.drawable.ic_play, "Music") }
                }
            }
        }
    }
}

/**
 * Asks for health access until it's granted, so no adb is needed. After Android stops showing the dialog
 * (two denials) it opens the app's settings page instead. "Not now" hides the card for good.
 */
@Composable
private fun FinishSetupCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val prefs = context.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
    fun next() = dev.wristbridge.pairing.SetupPermissions.nextStep {
        context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    var step by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(next()) }
    var hidden by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(prefs.getBoolean("setup_hidden", false)) }
    var denied by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    fun refresh() {
        val was = step
        step = next()
        if (was != null && step == null) scope.launch { dev.wristbridge.health.PassiveCollector.register(context) }
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        denied = result.values.any { !it }
        refresh()
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose { }
    }
    val pending = step ?: return
    if (hidden) return
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.primaryContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text("Finish setup", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.onPrimaryContainer)
        Text(
            if (denied) "Allow health in the watch's app settings" else "Allow health to sync steps and heart rate",
            fontSize = 12.sp,
            color = colors.onPrimaryContainer,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (denied) "Settings" else "Allow",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = colors.onPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.primary)
                    .clickable {
                        if (denied) {
                            context.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(android.net.Uri.fromParts("package", context.packageName, null)),
                            )
                        } else {
                            launcher.launch(pending)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Text(
                "Not now",
                fontSize = 13.sp,
                color = colors.onPrimaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        prefs.edit().putBoolean("setup_hidden", true).apply()
                        hidden = true
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** Only while the iPhone is playing something: play/pause right here, tap anywhere else for Now Playing. */
@Composable
private fun NowPlayingCard(onOpen: () -> Unit) {
    val np by BridgeState.nowPlaying.collectAsStateWithLifecycle()
    if (np.isEmpty) return
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF3D2A22))
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(cookieShape())
                .background(colors.secondary)
                .clickable { dev.wristbridge.ams.AmsClient.active?.send(dev.wristbridge.ams.AmsCommand.TOGGLE_PLAY_PAUSE) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (np.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = if (np.isPlaying) "Pause" else "Play",
                modifier = Modifier.size(18.dp),
                tint = colors.onSecondary,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(np.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(np.artist.ifBlank { np.player }, fontSize = 12.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Today's steps and heart rate at a glance; opens the Health screen. */
@Composable
private fun HealthCard(onClick: () -> Unit) {
    val (summary, _) = rememberTodaySummary()
    val locale = dev.wristbridge.ui.health.currentLocale()
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            StepRing(summary?.steps ?: 0, 40.dp, 5.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("%,d steps".format(locale, summary?.steps ?: 0), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(summary?.latestBpm?.let { "♥ ${it.toInt()} bpm" } ?: "Health", fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
    }
}

/** Shown when the iPhone app hasn't synced health data for a day (e.g. its 7-day signature expired). */
@Composable
private fun HealthPausedCard() {
    val paused by BridgeState.healthPaused.collectAsStateWithLifecycle()
    if (!paused) return
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text("Health sync paused", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Text("Open WristBridge on iPhone", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** The app mark (watch ring + phone, as on the launcher icon) and name; fills the narrow top of the round screen. */
@Composable
private fun Logo() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        // The app icon: gradient background with the white bridge wave, cropped round like the launcher.
        Box(Modifier.size(28.dp).clip(CircleShape)) {
            androidx.compose.foundation.Image(painterResource(R.drawable.ic_launcher_bg), contentDescription = null, modifier = Modifier.size(28.dp))
            androidx.compose.foundation.Image(painterResource(R.drawable.ic_launcher_wave), contentDescription = null, modifier = Modifier.size(28.dp).scale(1.45f))
        }
        Spacer(Modifier.width(8.dp))
        Text("WristBridge", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun PairLabel(icon: Int, text: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun StatusCard() {
    val link by BridgeState.link.collectAsStateWithLifecycle()
    val name by BridgeState.phoneName.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val battery by BridgeState.phoneBattery.collectAsStateWithLifecycle()
    val (label, dot) = when {
        name == null -> "Not paired" to colors.outline
        link is LinkState.Connected -> (battery?.let { (level, charging) -> "Connected · $level%" + if (charging) " ⚡" else "" } ?: "Connected") to colors.tertiary
        else -> "Reconnecting…" to colors.secondary
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(if (link is LinkState.Connected) colors.tertiary else colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_phone),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (link is LinkState.Connected) colors.onTertiary else colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name ?: "iPhone", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(6.dp))
                Text(label, fontSize = 13.sp, color = if (dot == colors.outline) colors.onSurfaceVariant else dot)
            }
        }
    }
}
