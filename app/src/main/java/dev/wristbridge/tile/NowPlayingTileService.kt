package dev.wristbridge.tile

import android.content.Context
import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Arc
import androidx.wear.protolayout.LayoutElementBuilders.ArcLine
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.Image
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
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
import dev.wristbridge.R
import dev.wristbridge.ams.AmsClient
import dev.wristbridge.ams.AmsCommand
import dev.wristbridge.ams.NowPlaying
import dev.wristbridge.service.BridgeState
import kotlinx.coroutines.Dispatchers

/** Now playing on the iPhone: progress ring on the screen edge, cookie play/pause between previous and next. */
class NowPlayingTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Main) {
            when (requestParams.currentState.lastClickableId) {
                ID_TOGGLE -> AmsClient.active?.send(AmsCommand.TOGGLE_PLAY_PAUSE)
                ID_NEXT -> AmsClient.active?.send(AmsCommand.NEXT_TRACK)
                ID_PREV -> AmsClient.active?.send(AmsCommand.PREVIOUS_TRACK)
            }
            val np = BridgeState.nowPlaying.value
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                // Tiles can't animate; while playing, refresh each minute so the ring creeps forward.
                .setFreshnessIntervalMillis(if (np.isPlaying) 60_000 else 0)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout(this@NowPlayingTileService, requestParams, np)))
                .build()
        }

    @Deprecated("Superseded by ProtoLayoutScope resources in newer tiles versions")
    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Main) {
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .apply {
                    ICONS.forEach { (id, res) ->
                        addIdToImageMapping(
                            id,
                            ResourceBuilders.ImageResource.Builder()
                                .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(res).build())
                                .build(),
                        )
                    }
                }
                .build()
        }

    private fun layout(context: Context, request: RequestBuilders.TileRequest, np: NowPlaying): LayoutElement =
        materialScope(context, request.deviceConfiguration, allowDynamicTheme = false) {
            val center = Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            if (np.isEmpty) {
                center
                    .addContent(cookieButton(ID_TOGGLE, ICON_PLAY, PLUM, ON_PLUM, size = 72f))
                    .addContent(gap(12f))
                    .addContent(text("Nothing playing".layoutString, typography = Typography.TITLE_MEDIUM, color = TEXT.layoutArgb))
                    .addContent(text("Tap to resume on iPhone".layoutString, typography = Typography.BODY_SMALL, color = SUBTLE.layoutArgb))
            } else {
                center
                    .addContent(text(np.player.ifBlank { "Music" }.uppercase().layoutString, typography = Typography.LABEL_SMALL, color = PEACH.layoutArgb))
                    .addContent(gap(2f))
                    .addContent(text(np.title.layoutString, typography = Typography.TITLE_MEDIUM, color = TEXT.layoutArgb))
                    .addContent(text(np.artist.layoutString, typography = Typography.BODY_SMALL, color = SUBTLE.layoutArgb))
                    .addContent(gap(10f))
                    .addContent(
                        Row.Builder()
                            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                            .addContent(iconButton(ID_PREV, ICON_PREV))
                            .addContent(Spacer.Builder().setWidth(dp(10f)).build())
                            .addContent(cookieButton(ID_TOGGLE, if (np.isPlaying) ICON_PAUSE else ICON_PLAY, PEACH, ON_PEACH, size = 64f))
                            .addContent(Spacer.Builder().setWidth(dp(10f)).build())
                            .addContent(iconButton(ID_NEXT, ICON_NEXT))
                            .build(),
                    )
            }

            val root = Box.Builder().setWidth(expand()).setHeight(expand())
            if (!np.isEmpty) {
                root.addContent(ring(360f, TRACK))
                val p = progress(np)
                if (p > 0f) root.addContent(ring(360f * p, PEACH))
            }
            root.addContent(center.build()).build()
        }

    /** Fraction of the track played, extrapolated from the last AMS update. */
    private fun progress(np: NowPlaying): Float {
        val duration = np.durationSec ?: return 0f
        if (duration <= 0) return 0f
        val elapsed = (np.elapsedSec ?: 0.0) +
            if (np.isPlaying) (System.currentTimeMillis() - np.elapsedAtMs) / 1000.0 * np.rate else 0.0
        return (elapsed / duration).coerceIn(0.0, 1.0).toFloat()
    }

    private fun ring(sweep: Float, color: Int): LayoutElement = Arc.Builder()
        .setAnchorAngle(degrees(0f))
        .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
        .addContent(ArcLine.Builder().setLength(degrees(sweep)).setThickness(dp(6f)).setColor(argb(color)).build())
        .setModifiers(ModifiersBuilders.Modifiers.Builder().setPadding(ModifiersBuilders.Padding.Builder().setAll(dp(3f)).build()).build())
        .build()

    private fun cookieButton(id: String, icon: String, fill: Int, onFill: Int, size: Float): LayoutElement = Box.Builder()
        .setWidth(dp(size))
        .setHeight(dp(size))
        .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(clickable(id)).build())
        .addContent(image(ICON_COOKIE, size, fill))
        .addContent(image(icon, size * 0.42f, onFill))
        .build()

    private fun iconButton(id: String, icon: String): LayoutElement = Box.Builder()
        .setWidth(dp(40f))
        .setHeight(dp(40f))
        .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(clickable(id)).build())
        .addContent(image(icon, 24f, SUBTLE))
        .build()

    private fun image(id: String, size: Float, tint: Int): LayoutElement = Image.Builder()
        .setResourceId(id)
        .setWidth(dp(size))
        .setHeight(dp(size))
        .setColorFilter(LayoutElementBuilders.ColorFilter.Builder().setTint(argb(tint)).build())
        .build()

    private fun gap(height: Float): LayoutElement = Spacer.Builder().setHeight(dp(height)).build()

    private fun clickable(id: String) = ModifiersBuilders.Clickable.Builder()
        .setId(id)
        .setOnClick(ActionBuilders.LoadAction.Builder().build())
        .build()

    companion object {
        private const val RESOURCES_VERSION = "2"
        private const val ID_TOGGLE = "toggle"
        private const val ID_NEXT = "next"
        private const val ID_PREV = "prev"
        private const val ICON_PLAY = "play"
        private const val ICON_PAUSE = "pause"
        private const val ICON_NEXT = "next"
        private const val ICON_PREV = "prev"
        private const val ICON_COOKIE = "cookie"
        private val ICONS = mapOf(
            ICON_PLAY to R.drawable.ic_play,
            ICON_PAUSE to R.drawable.ic_pause,
            ICON_NEXT to R.drawable.ic_next,
            ICON_PREV to R.drawable.ic_prev,
            ICON_COOKIE to R.drawable.tile_cookie,
        )

        // App palette.
        private const val PEACH = 0xFFFFB59B.toInt()
        private const val ON_PEACH = 0xFF3D1D00.toInt()
        private const val PLUM = 0xFF4A4458.toInt()
        private const val ON_PLUM = 0xFFE8DEF8.toInt()
        private const val TRACK = 0xFF2B2930.toInt()
        private const val TEXT = 0xFFE6E0E9.toInt()
        private const val SUBTLE = 0xFFCAC4D0.toInt()

        fun requestUpdate(context: Context) {
            getUpdater(context).requestUpdate(NowPlayingTileService::class.java)
        }
    }
}
