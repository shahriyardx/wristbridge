package dev.wristbridge.ui.media

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import dev.wristbridge.R
import dev.wristbridge.ams.AmsClient
import dev.wristbridge.ams.AmsCommand
import dev.wristbridge.ams.NowPlaying
import dev.wristbridge.service.BridgeState
import dev.wristbridge.ui.components.Squircle
import dev.wristbridge.ui.components.cookieShape
import kotlin.math.abs
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen() {
    val np by BridgeState.nowPlaying.collectAsStateWithLifecycle()
    val send: (Int) -> Unit = { AmsClient.active?.send(it) }
    val focus = remember { FocusRequester() }
    var rotaryAccum by remember { mutableFloatStateOf(0f) }
    var lastVolumeAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    ScreenScaffold {
        Box(
            Modifier
                .fillMaxSize()
                .onRotaryScrollEvent { event ->
                    rotaryAccum += event.verticalScrollPixels
                    // One volume step per bezel detent, at most every 100 ms.
                    if (abs(rotaryAccum) > 40f && event.uptimeMillis - lastVolumeAt > 100) {
                        send(if (rotaryAccum > 0) AmsCommand.VOLUME_UP else AmsCommand.VOLUME_DOWN)
                        rotaryAccum = 0f
                        lastVolumeAt = event.uptimeMillis
                    }
                    true
                }
                .focusRequester(focus)
                .focusable(),
            contentAlignment = Alignment.Center,
        ) {
            if (np.isEmpty) {
                EmptyState()
            } else {
                ProgressRing(np)
                Player(np, send)
            }
        }
    }
}

@Composable
private fun ProgressRing(np: NowPlaying) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(np.isPlaying) {
        while (np.isPlaying) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val duration = np.durationSec ?: 0.0
    val elapsed = (np.elapsedSec ?: 0.0) + if (np.isPlaying) (now - np.elapsedAtMs) / 1000.0 * np.rate else 0.0
    val target = if (duration > 0) (elapsed / duration).coerceIn(0.0, 1.0).toFloat() else 0f
    val progress by animateFloatAsState(target, tween(900), label = "progress")
    val track = MaterialTheme.colorScheme.surfaceContainer
    val fill = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.fillMaxSize().padding(5.dp)) {
        val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
        drawArc(track, 0f, 360f, false, style = stroke)
        if (progress > 0f) drawArc(fill, -90f, 360f * progress, false, style = stroke)
    }
}

@Composable
private fun Player(np: NowPlaying, send: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "${np.player.ifEmpty { "Music" }} · iPhone".uppercase(),
            color = colors.secondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            np.title.ifEmpty { "Unknown track" },
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(170.dp).basicMarquee(),
        )
        Text(
            np.artist,
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(150.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SkipButton(R.drawable.ic_prev, "Previous") { send(AmsCommand.PREVIOUS_TRACK) }
            PlayPauseCookie(np.isPlaying) { send(if (np.isPlaying) AmsCommand.PAUSE else AmsCommand.PLAY) }
            SkipButton(R.drawable.ic_next, "Next") { send(AmsCommand.NEXT_TRACK) }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_volume), null, Modifier.size(12.dp), tint = colors.outline)
            Spacer(Modifier.width(4.dp))
            Text("Turn bezel for volume", fontSize = 11.sp, color = colors.outline)
        }
    }
}

@Composable
private fun SkipButton(icon: Int, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(Squircle)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** Play/pause on a cookie that slowly spins while playing and smooths out when paused. */
@Composable
private fun PlayPauseCookie(playing: Boolean, onClick: () -> Unit) {
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by spin.animateFloat(
        0f, 360f, infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart), label = "angle",
    )
    val depth by animateFloatAsState(if (playing) 0.08f else 0.03f, tween(400), label = "depth")
    Box(
        Modifier
            .size(72.dp)
            .graphicsLayer { rotationZ = if (playing) angle else 0f }
            .clip(cookieShape(depth = depth))
            .background(MaterialTheme.colorScheme.secondary)
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (playing) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            null,
            Modifier.size(30.dp).graphicsLayer { rotationZ = if (playing) -angle else 0f },
            tint = MaterialTheme.colorScheme.onSecondary,
        )
    }
}

@Composable
private fun EmptyState() {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(cookieShape()).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_play), null, Modifier.size(28.dp), tint = colors.onPrimaryContainer)
        }
        Spacer(Modifier.height(10.dp))
        Text("Nothing playing", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Start music on your iPhone", fontSize = 13.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
