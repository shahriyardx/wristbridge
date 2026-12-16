package dev.wristbridge.ui.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import dev.wristbridge.R
import dev.wristbridge.ble.LinkState
import dev.wristbridge.ble.Uuids
import dev.wristbridge.pairing.bondedIphone
import dev.wristbridge.service.BridgeService
import dev.wristbridge.service.BridgeState
import dev.wristbridge.ui.components.cookieShape

private val PERMISSIONS = arrayOf(
    Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.BLUETOOTH_ADVERTISE,
    Manifest.permission.POST_NOTIFICATIONS,
)

private fun Context.hasPermissions() = PERMISSIONS.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

private fun Context.adapter(): BluetoothAdapter? = getSystemService(BluetoothManager::class.java).adapter

@SuppressLint("MissingPermission")
private fun Context.isPaired() = hasPermissions() && adapter()?.bondedIphone() != null

/** Three steps: make the watch visible, pair from iPhone Settings, allow notification sharing. */
@SuppressLint("MissingPermission")
@Composable
fun OnboardingScreen(restart: Boolean = false, onDone: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(if (!restart && context.isPaired()) 2 else 0) }
    var watchName by remember { mutableStateOf<String?>(null) }
    val link by BridgeState.link.collectAsStateWithLifecycle()

    val discoverable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != android.app.Activity.RESULT_CANCELED) step = 1
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (context.hasPermissions()) {
            watchName = context.adapter()?.name
            discoverable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300))
        }
    }
    val makeVisible = { permissions.launch(PERMISSIONS) }

    // A new bond (first pairing or pairing again) moves on to the notification step.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (step == 1 && intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1) == BluetoothDevice.BOND_BONDED && c.isPaired()) {
                    step = 2
                }
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(step) {
        if (context.hasPermissions()) watchName = context.adapter()?.name
        if (step == 2) BridgeService.start(context)
    }
    LaunchedEffect(link, step) {
        if (step == 2 && (link as? LinkState.Connected)?.services?.contains(Uuids.ANCS_SERVICE) == true) onDone()
    }

    val (icon, title, body) = when (step) {
        0 -> Triple(R.drawable.ic_bell, "Hi there", "Calls, alerts and music from your iPhone. No iPhone app needed.")
        1 -> Triple(R.drawable.ic_phone, "Pair on iPhone", "Settings › Bluetooth, then tap ${watchName ?: "this watch"}")
        else -> Triple(R.drawable.ic_bell, "Allow alerts", "On iPhone tap ⓘ next to the watch and turn on Share System Notifications")
    }

    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(onClick = { if (step < 2) makeVisible() }, enabled = step == 0 || step == 1) {
                Text(
                    when (step) {
                        0 -> "Start"
                        1 -> "Show again"
                        else -> "Waiting…"
                    },
                )
            }
        },
    ) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(64.dp).clip(cookieShape()).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Spacer(Modifier.height(10.dp))
                    StepDots(step)
                    Spacer(Modifier.height(8.dp))
                    Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text(body, fontSize = 13.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StepDots(step: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val width by animateDpAsState(if (i == step) 20.dp else 7.dp, label = "dot")
            Box(
                Modifier.height(7.dp).width(width).clip(RoundedCornerShape(4.dp))
                    .background(if (i == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}
