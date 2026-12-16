package dev.wristbridge.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import dev.wristbridge.R
import dev.wristbridge.settings.SettingsStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.wristbridge.health.PassiveCollector
import dev.wristbridge.pairing.SetupPermissions
import dev.wristbridge.ui.components.Avatar
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onPairAgain: () -> Unit, onDiagnostics: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    val vibrate by store.vibrate.collectAsStateWithLifecycle(initialValue = true)
    val muted by store.mutedApps.collectAsStateWithLifecycle(initialValue = emptySet())
    val apps by store.seenApps.collectAsStateWithLifecycle(initialValue = emptyMap())
    val scope = rememberCoroutineScope()
    fun granted(p: String) = context.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var healthAllowed by remember { mutableStateOf(PassiveCollector.hasPermissions(context)) }
    var filesAllowed by remember { mutableStateOf(SetupPermissions.MEDIA.all(::granted)) }
    // Health is asked in steps (foreground, then background); each result asks for the next one.
    val health = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        healthAllowed = PassiveCollector.hasPermissions(context)
        if (healthAllowed) scope.launch { PassiveCollector.register(context) }
    }
    val media = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        filesAllowed = SetupPermissions.MEDIA.all(::granted)
    }

    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { ListHeader { Text("Settings") } }
            item {
                SwitchButton(
                    checked = vibrate,
                    onCheckedChange = { scope.launch { store.setVibrate(it) } },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    icon = { Icon(painterResource(R.drawable.ic_bell), contentDescription = null) },
                    label = { Text("Vibrate") },
                    secondaryLabel = { Text("For iPhone alerts") },
                )
            }

            if (apps.isNotEmpty()) {
                item { ListHeader { Text("Notifications from", color = MaterialTheme.colorScheme.outline) } }
                apps.entries.sortedBy { it.value.lowercase() }.forEach { (appId, name) ->
                    item {
                        SwitchButton(
                            checked = appId !in muted,
                            onCheckedChange = { on -> scope.launch { store.setMuted(appId, !on) } },
                            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                            transformation = SurfaceTransformation(spec),
                            icon = { Avatar(name) },
                            label = { Text(name, maxLines = 1) },
                        )
                    }
                }
            }

            item { ListHeader { Text("Access", color = MaterialTheme.colorScheme.outline) } }
            item {
                Button(
                    onClick = { SetupPermissions.nextStep(granted = ::granted)?.let { health.launch(it) } },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = if (healthAllowed) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
                    icon = { Icon(painterResource(R.drawable.ic_bell), contentDescription = null) },
                    label = { Text(if (healthAllowed) "Health sync on" else "Allow health access") },
                    secondaryLabel = { Text("Steps, heart rate, distance, floors") },
                )
            }
            item {
                Button(
                    onClick = { if (!filesAllowed) media.launch(SetupPermissions.MEDIA) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = if (filesAllowed) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
                    icon = { Icon(painterResource(R.drawable.ic_camera), contentDescription = null) },
                    label = { Text(if (filesAllowed) "Photos & files on" else "Allow photos & files") },
                    secondaryLabel = { Text("For the iPhone app's file manager") },
                )
            }
            item { ListHeader { Text("iPhone", color = MaterialTheme.colorScheme.outline) } }
            item {
                Button(
                    onClick = onPairAgain,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    icon = { Icon(painterResource(R.drawable.ic_phone), contentDescription = null) },
                    label = { Text("Pair again") },
                    secondaryLabel = { Text("Set up a new iPhone") },
                )
            }
            item {
                Button(
                    onClick = onDiagnostics,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.childButtonColors(),
                    label = { Text("Diagnostics", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
    }
}
