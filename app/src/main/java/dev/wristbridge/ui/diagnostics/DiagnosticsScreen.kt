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

@Composable
fun DiagnosticsScreen() {
    val state by BridgeState.link.collectAsStateWithLifecycle()
    val name by BridgeState.phoneName.collectAsStateWithLifecycle()
    val services = (state as? LinkState.Connected)?.services.orEmpty()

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
            services.forEach { uuid -> item { Text(uuid.toString(), maxLines = 1) } }
        }
    }
}
