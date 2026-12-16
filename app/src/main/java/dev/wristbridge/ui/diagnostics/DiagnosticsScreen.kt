package dev.wristbridge.ui.diagnostics

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import dev.wristbridge.ble.LinkState
import dev.wristbridge.ble.PhoneLink
import dev.wristbridge.ble.Uuids
import dev.wristbridge.pairing.bondedIphone

@Composable
fun DiagnosticsScreen() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val link = remember { PhoneLink(context) }
    val iphone = remember(granted) {
        if (granted) context.getSystemService(BluetoothManager::class.java).adapter.bondedIphone() else null
    }

    DisposableEffect(granted, iphone) {
        if (!granted) launcher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        iphone?.let { link.connect(it.address) }
        onDispose { link.close() }
    }
    val state by link.state.collectAsStateWithLifecycle()

    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { ListHeader { Text("Diagnostics") } }
            item {
                TitleCard(onClick = {}, title = { Text(iphone?.name ?: "No iPhone bonded") }) {
                    Text(iphone?.address ?: "Pair the watch in iPhone Settings > Bluetooth")
                }
            }
            item {
                val text = when (val s = state) {
                    LinkState.Disconnected -> "LE: disconnected"
                    LinkState.Connecting -> "LE: connecting…"
                    is LinkState.Connected -> "LE: connected, ${s.services.size} services"
                }
                Text(text)
            }
            val services = (state as? LinkState.Connected)?.services.orEmpty()
            item { Text(if (Uuids.ANCS_SERVICE in services) "✓ ANCS (notifications)" else "✗ ANCS (notifications)") }
            item { Text(if (Uuids.AMS_SERVICE in services) "✓ AMS (media)" else "✗ AMS (media)") }
            services.forEach { uuid -> item { Text(uuid.toString(), maxLines = 1) } }
        }
    }
}
