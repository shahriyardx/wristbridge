package dev.wristbridge.ui.health

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import dev.wristbridge.health.HealthStore
import dev.wristbridge.health.TodaySummary
import dev.wristbridge.health.summarize
import java.util.Calendar
import java.util.Locale
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

const val STEP_GOAL = 10_000

fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Today's summary from the watch's own store, refreshed every 30 s while shown. */
@Composable
fun rememberTodaySummary(context: Context = LocalContext.current): Pair<TodaySummary?, Long?> {
    var summary by remember { mutableStateOf<TodaySummary?>(null) }
    var lastSync by remember { mutableStateOf<Long?>(null) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        val store = HealthStore.get(context)
        // Only while the screen is visible, so it doesn't keep reading the database in the background.
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                withContext(Dispatchers.IO) {
                    summary = summarize(store.since(startOfToday()), startOfToday())
                    lastSync = store.lastAckOrNull()
                }
                delay(30_000)
            }
        }
    }
    return summary to lastSync
}

@Composable
fun StepRing(steps: Long, size: Dp, stroke: Dp, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
    val fill = MaterialTheme.colorScheme.secondary
    Canvas(modifier.size(size)) {
        val style = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
        drawArc(track, 0f, 360f, false, style = style)
        val progress = (steps.toFloat() / STEP_GOAL).coerceIn(0f, 1f)
        if (progress > 0f) drawArc(fill, -90f, 360f * progress, false, style = style)
    }
}

/** The UI locale, read so Compose recomposes if it changes. */
@Composable
fun currentLocale(): Locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]

@Composable
fun HealthScreen() {
    val locale = currentLocale()
    val (summary, lastSync) = rememberTodaySummary()
    val colors = MaterialTheme.colorScheme
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    StepRing(summary?.steps ?: 0, 120.dp, 12.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("%,d".format(locale, summary?.steps ?: 0), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Text("of %,d steps".format(locale, STEP_GOAL), fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
            item {
                Tile(
                    title = "Heart rate",
                    value = summary?.latestBpm?.let { "${it.toInt()} bpm" } ?: "—",
                    detail = if (summary?.minBpm != null) "${summary.minBpm.toInt()}–${summary.maxBpm?.toInt()} today" else "No readings yet",
                    accent = Color(0xFFFF8FA3),
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tile("Distance", "%.2f km".format(locale, (summary?.distanceM ?: 0.0) / 1000), null, colors.tertiary, Modifier.weight(1f))
                    Tile("Floors", "${summary?.floors?.toInt() ?: 0}", null, colors.primary, Modifier.weight(1f))
                }
            }
            item {
                Text(
                    lastSync?.let { "Synced to iPhone " + DateUtils.getRelativeTimeSpanString(it).toString().lowercase() } ?: "Not synced yet",
                    fontSize = 12.sp,
                    color = colors.outline,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Tile(title: String, value: String, detail: String?, accent: Color, modifier: Modifier = Modifier.fillMaxWidth()) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(title, fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        detail?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
