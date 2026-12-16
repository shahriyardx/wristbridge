package dev.wristbridge.ui.contacts

import android.app.RemoteInput
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.input.RemoteInputIntentHelper
import dev.wristbridge.pbap.CallEntry
import dev.wristbridge.pbap.ContactsRepository
import dev.wristbridge.service.BridgeState
import dev.wristbridge.ui.components.Avatar
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private const val SEARCH_KEY = "query"

@Composable
fun ContactsScreen(onContact: (Int) -> Unit, onRecent: (Int) -> Unit) {
    val context = LocalContext.current
    val repo = remember { ContactsRepository.get(context) }
    val contacts by repo.contacts.collectAsStateWithLifecycle()
    val recent by repo.recent.collectAsStateWithLifecycle()
    val refreshing by repo.refreshing.collectAsStateWithLifecycle()
    val failed by repo.lastRefreshFailed.collectAsStateWithLifecycle()
    val address by BridgeState.phoneAddress.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }

    val search = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.let { query = RemoteInput.getResultsFromIntent(it)?.getCharSequence(SEARCH_KEY)?.toString().orEmpty() }
    }
    val launchSearch = {
        val intent: Intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(RemoteInput.Builder(SEARCH_KEY).setLabel("Search contacts").build()))
        search.launch(intent)
    }

    val shown = contacts.withIndex().filter { query.isBlank() || it.value.name.contains(query, ignoreCase = true) }
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = listState,
        edgeButton = { EdgeButton(onClick = launchSearch) { Text(if (query.isBlank()) "Search" else "“$query”") } },
    ) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { ListHeader { Text("Contacts") } }

            if (contacts.isEmpty() && recent.isEmpty()) {
                item {
                    Text(
                        when {
                            refreshing -> "Loading from iPhone…"
                            failed -> "Allow contact sync on iPhone: Settings › Bluetooth › ⓘ › Sync Contacts"
                            else -> "No contacts yet"
                        },
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (query.isBlank() && recent.isNotEmpty()) {
                item { ListHeader { Text("Recent", color = MaterialTheme.colorScheme.outline) } }
                recent.take(10).forEachIndexed { index, call ->
                    item {
                        Button(
                            onClick = { onRecent(index) },
                            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                            transformation = SurfaceTransformation(spec),
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            icon = { Avatar(call.name ?: call.number) },
                            label = { Text(call.name ?: call.number, maxLines = 1) },
                            secondaryLabel = {
                                Text(
                                    describe(call),
                                    maxLines = 1,
                                    color = if (call.type == "missed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                }
                item { ListHeader { Text("All", color = MaterialTheme.colorScheme.outline) } }
            }

            shown.forEach { (index, contact) ->
                item {
                    Button(
                        onClick = { onContact(index) },
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        icon = { Avatar(contact.name) },
                        label = { Text(contact.name, maxLines = 1) },
                    )
                }
            }

            item {
                Button(
                    onClick = { address?.let { scope.launch { repo.refresh(it) } } },
                    enabled = !refreshing && address != null,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.outlinedButtonColors(),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = !refreshing && address != null),
                    label = { Text(if (refreshing) "Refreshing…" else "Refresh from iPhone", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
    }
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val DAY = DateTimeFormatter.ofPattern("EEE")

internal fun describe(call: CallEntry, now: LocalDateTime = LocalDateTime.now()): String {
    val kind = when (call.type) {
        "missed" -> "Missed"
        "received" -> "Incoming"
        "dialed" -> "Outgoing"
        else -> "Call"
    }
    val t = call.time ?: return kind
    val day = t.toLocalDate()
    val today = now.toLocalDate()
    val whenText = when {
        day == today -> t.format(TIME)
        day == today.minusDays(1) -> "Yesterday"
        day.isAfter(today.minusDays(7)) -> t.format(DAY)
        else -> day.format(DateTimeFormatter.ofPattern("d MMM"))
    }
    return "$kind · $whenText"
}
