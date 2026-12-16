package dev.wristbridge.ui.camera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import dev.wristbridge.R
import dev.wristbridge.camera.HidShutter
import dev.wristbridge.camera.ShutterState
import dev.wristbridge.service.BridgeState
import dev.wristbridge.ui.components.Squircle
import dev.wristbridge.ui.components.cookieShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Remote shutter for the iPhone's own Camera app: the watch acts as a Bluetooth "Volume Up" button. */
@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val shutter = remember { HidShutter(context) }
    val state by shutter.state.collectAsStateWithLifecycle()
    val address by BridgeState.phoneAddress.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var timer by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    val pulse = remember { Animatable(1f) }

    LaunchedEffect(state) {
        if (state == ShutterState.Connecting) {
            delay(10_000)
            shutter.markUnavailable()
        }
    }
    DisposableEffect(address) {
        address?.let { shutter.open(it) }
        onDispose { shutter.close() }
    }

    val shoot: () -> Unit = {
        scope.launch {
            if (timer) for (n in 3 downTo 1) { countdown = n; delay(1000) }
            countdown = 0
            shutter.press()
            pulse.snapTo(0.85f)
            pulse.animateTo(1f, tween(250))
        }
    }

    val colors = MaterialTheme.colorScheme
    ScreenScaffold {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                when (state) {
                    ShutterState.Ready -> if (countdown > 0) "$countdown" else "Ready"
                    ShutterState.Connecting -> "Connecting…"
                    ShutterState.Off -> if (address == null) "iPhone not connected" else "Connecting…"
                    ShutterState.Unavailable -> "Couldn't connect"
                },
                fontSize = if (countdown > 0) 28.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (state == ShutterState.Unavailable) colors.error else colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(40.dp).clip(Squircle).background(if (timer) colors.primary else colors.surfaceContainer)
                        .clickable { timer = !timer }
                        .semantics { contentDescription = if (timer) "3 second timer on" else "3 second timer off" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_timer), null, Modifier.size(22.dp), tint = if (timer) colors.onPrimary else colors.onSurface)
                }
                Box(
                    Modifier.size(84.dp).scale(pulse.value).clip(cookieShape())
                        .background(if (state == ShutterState.Ready) colors.secondary else colors.surfaceContainerHigh)
                        .clickable(enabled = state == ShutterState.Ready && countdown == 0, onClick = shoot)
                        .semantics { contentDescription = "Take photo" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (state == ShutterState.Ready) colors.onSecondary else colors.outline))
                }
                Spacer(Modifier.size(40.dp)) // balances the timer button so the shutter stays centred
            }
            Spacer(Modifier.height(10.dp))
            if (state == ShutterState.Unavailable) {
                Text(
                    "Tap to reconnect",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    modifier = Modifier.clickable { address?.let { shutter.close(); shutter.open(it) } },
                )
            } else {
                Text("Keep the Camera app open on iPhone", fontSize = 11.sp, color = colors.outline, textAlign = TextAlign.Center)
            }
        }
    }
}
