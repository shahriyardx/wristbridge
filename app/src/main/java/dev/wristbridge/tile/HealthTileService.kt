package dev.wristbridge.tile

import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.types.argb as layoutArgb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import dev.wristbridge.MainActivity
import dev.wristbridge.health.HealthStore
import dev.wristbridge.health.summarize
import dev.wristbridge.ui.health.STEP_GOAL
import dev.wristbridge.ui.health.startOfToday
import java.util.Locale
import kotlinx.coroutines.Dispatchers

/** Today's steps as a ring around the edge, with heart rate and distance. */
class HealthTileService : TileService() {
    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.IO) {
            val today = summarize(HealthStore.get(this@HealthTileService).since(startOfToday()), startOfToday())
            val progress = (today.steps.toFloat() / STEP_GOAL).coerceIn(0f, 1f)
            val open = ModifiersBuilders.Clickable.Builder().setId("open").setOnClick(
                ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                    ActionBuilders.AndroidActivity.Builder()
                        .setPackageName(packageName).setClassName(MainActivity::class.java.name)
                        .addKeyToExtraMapping(MainActivity.EXTRA_ROUTE, ActionBuilders.AndroidStringExtra.Builder().setValue("health").build())
                        .build(),
                ).build(),
            ).build()
            val layout = materialScope(this@HealthTileService, requestParams.deviceConfiguration, allowDynamicTheme = false) {
                val root = LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand())
                    .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(open).build())
                    .addContent(ring(360f, TRACK))
                if (progress > 0f) root.addContent(ring(360f * progress, PEACH))
                root.addContent(
                    LayoutElementBuilders.Column.Builder()
                        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                        .addContent(text("STEPS".layoutString, typography = Typography.LABEL_SMALL, color = PEACH.layoutArgb))
                        .addContent(text("%,d".format(Locale.getDefault(), today.steps).layoutString, typography = Typography.DISPLAY_SMALL, color = TEXT.layoutArgb))
                        .addContent(
                            text(
                                ((today.latestBpm?.let { "♥ ${it.toInt()} bpm · " } ?: "") + "%.1f km".format(Locale.getDefault(), today.distanceM / 1000)).layoutString,
                                typography = Typography.BODY_SMALL, color = SUBTLE.layoutArgb,
                            ),
                        )
                        .build(),
                ).build()
            }
            TileBuilders.Tile.Builder()
                .setResourcesVersion("1")
                .setFreshnessIntervalMillis(15 * 60_000L)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                .build()
        }

    @Deprecated("Superseded by ProtoLayoutScope resources in newer tiles versions")
    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Main) { ResourceBuilders.Resources.Builder().setVersion("1").build() }

    private fun ring(sweep: Float, color: Int) = LayoutElementBuilders.Arc.Builder()
        .setAnchorAngle(degrees(0f))
        .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
        .addContent(LayoutElementBuilders.ArcLine.Builder().setLength(degrees(sweep)).setThickness(dp(8f)).setColor(argb(color)).build())
        .setModifiers(ModifiersBuilders.Modifiers.Builder().setPadding(ModifiersBuilders.Padding.Builder().setAll(dp(3f)).build()).build())
        .build()

    private companion object {
        const val PEACH = 0xFFFFB59B.toInt()
        const val TRACK = 0xFF2B2930.toInt()
        const val TEXT = 0xFFE6E0E9.toInt()
        const val SUBTLE = 0xFFCAC4D0.toInt()
    }
}
