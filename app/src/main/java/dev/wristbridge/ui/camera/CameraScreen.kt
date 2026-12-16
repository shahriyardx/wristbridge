package dev.wristbridge.ui.camera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import dev.wristbridge.camera.CameraRemote
import dev.wristbridge.camera.CameraState
import dev.wristbridge.ui.components.Squircle
import dev.wristbridge.ui.components.cookieShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun CameraScreen() {
    val remote = CameraRemote.active
    val state by (remote?.session?.state ?: remember { MutableStateFlow(CameraState.Unreachable) }).collectAsStateWithLifecycle()
    val preview by (remote?.preview ?: remember { MutableStateFlow(null) }).collectAsStateWithLifecycle()
    val shots by (remote?.shots ?: remember { MutableStateFlow(0) }).collectAsStateWithLifecycle()
    val flash = remember { Animatable(0f) }

    DisposableEffect(remote) {
        remote?.open()
        onDispose { remote?.close() }
    }
    LaunchedEffect(remote) {
        while (true) {
            remote?.tick()
            delay(500)
        }
    }
    LaunchedEffect(shots) {
        if (shots > 0) {
            flash.snapTo(0.8f)
            flash.animateTo(0f, tween(400))
        }
    }

    ScreenScaffold {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
            when (val s = state) {
                is CameraState.Ready -> {
                    preview?.let {
                        Image(it.asImageBitmap(), contentDescription = "iPhone camera preview", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Controls(s, remote)
                }
                CameraState.Unreachable -> Unreachable { remote?.open() }
                else -> Text("Connecting to iPhone camera…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
        }
    }
}

@Composable
private fun Controls(state: CameraState.Ready, remote: CameraRemote?) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(bottom = 18.dp), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallButton(R.drawable.ic_timer, if (state.timer) "Timer on" else "Timer off", active = state.timer) { remote?.toggleTimer() }
            Box(
                Modifier.size(72.dp).clip(cookieShape()).background(colors.secondary).clickable { remote?.shutter() }
                    .semantics { contentDescription = "Take photo" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(colors.onSecondary))
            }
            SmallButton(R.drawable.ic_flip, if (state.front) "Use back camera" else "Use front camera", active = false) { remote?.flip() }
        }
    }
}

@Composable
private fun SmallButton(icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp).clip(Squircle)
            .background(if (active) colors.primary else colors.surfaceContainer.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = if (active) colors.onPrimary else colors.onSurface)
    }
}

@Composable
private fun Unreachable(onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
        Box(Modifier.size(60.dp).clip(cookieShape()).background(colors.primaryContainer).clickable(onClick = onRetry), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_camera), contentDescription = "Try again", modifier = Modifier.size(28.dp), tint = colors.onPrimaryContainer)
        }
        Spacer(Modifier.height(10.dp))
        Text("Open WristBridge on iPhone", fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
        Text("Camera tab, then tap to retry", fontSize = 13.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
