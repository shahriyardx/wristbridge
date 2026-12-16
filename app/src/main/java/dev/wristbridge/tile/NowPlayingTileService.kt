package dev.wristbridge.tile

import android.content.Context
import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.ButtonColors
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.buttonGroup
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.iconButton
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.types.argb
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

/** Now playing on the iPhone, with play/pause and next. */
class NowPlayingTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Main) {
            when (requestParams.currentState.lastClickableId) {
                ID_TOGGLE -> AmsClient.active?.send(AmsCommand.TOGGLE_PLAY_PAUSE)
                ID_NEXT -> AmsClient.active?.send(AmsCommand.NEXT_TRACK)
            }
            val np = BridgeState.nowPlaying.value
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setFreshnessIntervalMillis(0)
                .setTileTimeline(
                    TimelineBuilders.Timeline.fromLayoutElement(layout(this@NowPlayingTileService, requestParams, np)),
                )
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

    private fun layout(context: Context, request: RequestBuilders.TileRequest, np: NowPlaying): LayoutElementBuilders.LayoutElement =
        materialScope(context, request.deviceConfiguration, allowDynamicTheme = false, defaultColorScheme = TILE_COLORS) {
            primaryLayout(
                titleSlot = {
                    text(
                        (if (np.isEmpty) "iPhone" else np.player.ifBlank { "iPhone" }).layoutString,
                        color = colorScheme.secondary,
                    )
                },
                mainSlot = {
                    if (np.isEmpty) {
                        LayoutElementBuilders.Column.Builder()
                            .setWidth(expand())
                            .addContent(text("Nothing playing".layoutString, typography = TITLE_TYPOGRAPHY))
                            .addContent(
                                text(
                                    "Resume on iPhone".layoutString,
                                    typography = androidx.wear.protolayout.material3.Typography.BODY_SMALL,
                                    color = colorScheme.onSurfaceVariant,
                                ),
                            )
                            .addContent(
                                iconButton(
                                    onClick = clickable(ID_TOGGLE),
                                    iconContent = { icon(ICON_PLAY) },
                                    width = expand(),
                                    height = androidx.wear.protolayout.DimensionBuilders.dp(52f),
                                ),
                            )
                            .build()
                    } else {
                        LayoutElementBuilders.Column.Builder()
                            .setWidth(expand())
                            .addContent(text(np.title.layoutString, typography = TITLE_TYPOGRAPHY))
                            .addContent(text(np.artist.layoutString))
                            .addContent(
                                buttonGroup {
                                    buttonGroupItem {
                                        iconButton(
                                            onClick = clickable(ID_TOGGLE),
                                            iconContent = { icon(if (np.isPlaying) ICON_PAUSE else ICON_PLAY) },
                                            width = expand(),
                                            height = expand(),
                                            shape = shapes.full,
                                            colors = PEACH_BUTTON,
                                        )
                                    }
                                    buttonGroupItem {
                                        iconButton(
                                            onClick = clickable(ID_NEXT),
                                            iconContent = { icon(ICON_NEXT) },
                                            width = expand(),
                                            height = expand(),
                                            shape = shapes.large,
                                            colors = PLUM_BUTTON,
                                        )
                                    }
                                },
                            )
                            .build()
                    }
                },
            )
        }

    private fun clickable(id: String) = ModifiersBuilders.Clickable.Builder()
        .setId(id)
        .setOnClick(ActionBuilders.LoadAction.Builder().build())
        .build()

    companion object {
        private const val RESOURCES_VERSION = "1"
        private const val ID_TOGGLE = "toggle"
        private const val ID_NEXT = "next"
        private const val ICON_PLAY = "play"
        private const val ICON_PAUSE = "pause"
        private const val ICON_NEXT = "next"
        private val ICONS = mapOf(ICON_PLAY to R.drawable.ic_play, ICON_PAUSE to R.drawable.ic_pause, ICON_NEXT to R.drawable.ic_next)
        private const val TITLE_TYPOGRAPHY = androidx.wear.protolayout.material3.Typography.TITLE_MEDIUM

        // Same palette as the app: peach play button on black.
        private val TILE_COLORS = ColorScheme(
            primary = 0xFFFFB59B.toInt().argb,
            onPrimary = 0xFF3D1D00.toInt().argb,
            primaryContainer = 0xFFFFB59B.toInt().argb,
            onPrimaryContainer = 0xFF3D1D00.toInt().argb,
            secondary = 0xFFD0BCFF.toInt().argb,
            onSurface = 0xFFE6E0E9.toInt().argb,
            onSurfaceVariant = 0xFFCAC4D0.toInt().argb,
        )

        private val PEACH_BUTTON = ButtonColors(
            containerColor = 0xFFFFB59B.toInt().argb,
            iconColor = 0xFF3D1D00.toInt().argb,
            labelColor = 0xFF3D1D00.toInt().argb,
            secondaryLabelColor = 0xFF3D1D00.toInt().argb,
        )
        private val PLUM_BUTTON = ButtonColors(
            containerColor = 0xFF4A4458.toInt().argb,
            iconColor = 0xFFE8DEF8.toInt().argb,
            labelColor = 0xFFE8DEF8.toInt().argb,
            secondaryLabelColor = 0xFFE8DEF8.toInt().argb,
        )

        fun requestUpdate(context: Context) {
            getUpdater(context).requestUpdate(NowPlayingTileService::class.java)
        }
    }
}
