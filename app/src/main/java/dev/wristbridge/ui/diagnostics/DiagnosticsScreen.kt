package dev.wristbridge.ui.diagnostics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import dev.wristbridge.ble.LinkState
import dev.wristbridge.ble.Uuids
import dev.wristbridge.service.BridgeState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.Button
import dev.wristbridge.health.passiveDataTypes
import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.WatchGattServer
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun DiagnosticsScreen() {
    val state by BridgeState.link.collectAsStateWithLifecycle()
    val name by BridgeState.phoneName.collectAsStateWithLifecycle()
    val services = (state as? LinkState.Connected)?.services.orEmpty()
    val phoneApp by BridgeState.phoneAppConnected.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pingResult by remember { mutableStateOf("") }
    var healthTypes by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) { healthTypes = passiveDataTypes(context) }

    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { ListHeader { Text("Diagnostics") } }
            item { Text(name ?: "No iPhone bonded") }
            item {
                Text(
                    when (val s = state) {
                        LinkState.Disconnected -> "LE: disconnected"
                        LinkState.Connecting -> "LE: connecting…"
                        is LinkState.Connected -> "LE: connected, ${s.services.size} services"
                    },
                )
            }
            item { Text(if (Uuids.ANCS_SERVICE in services) "✓ ANCS (notifications)" else "✗ ANCS (notifications)") }
            item { Text(if (Uuids.AMS_SERVICE in services) "✓ AMS (media)" else "✗ AMS (media)") }
            item { Text(if (phoneApp) "✓ iPhone app connected" else "✗ iPhone app not connected") }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            val ok = WatchGattServer.active?.send(Frame.json(FrameType.HEALTH_AVAILABLE, JSONObject().put("upTo", 0))) == true
                            pingResult = if (ok) "Ping sent" else "Ping failed"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ping iPhone app") },
                    secondaryLabel = { if (pingResult.isNotEmpty()) Text(pingResult) },
                )
            }
            item { Text("Health types: ${healthTypes.joinToString()}") }
            services.forEach { uuid -> item { Text(uuid.toString(), maxLines = 1) } }
        }
    }
}
