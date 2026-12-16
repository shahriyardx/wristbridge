package dev.wristbridge.tile

import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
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
import dev.wristbridge.R
import kotlinx.coroutines.Dispatchers

/** One big lavender cookie that opens the camera remote. */
class CameraTileService : TileService() {
    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Main) {
            val open = ModifiersBuilders.Clickable.Builder()
                .setId("open")
                .setOnClick(
                    ActionBuilders.LaunchAction.Builder()
                        .setAndroidActivity(
                            ActionBuilders.AndroidActivity.Builder()
                                .setPackageName(packageName)
                                .setClassName(MainActivity::class.java.name)
                                .addKeyToExtraMapping(MainActivity.EXTRA_ROUTE, ActionBuilders.AndroidStringExtra.Builder().setValue("camera").build())
                                .build(),
                        )
                        .build(),
                )
                .build()
            val layout = materialScope(this@CameraTileService, requestParams.deviceConfiguration, allowDynamicTheme = false) {
                LayoutElementBuilders.Column.Builder()
                    .setWidth(expand())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        LayoutElementBuilders.Box.Builder()
                            .setWidth(dp(84f)).setHeight(dp(84f))
                            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(open).build())
                            .addContent(image("cookie", 84f, LAVENDER))
                            .addContent(image("camera", 36f, ON_LAVENDER))
                            .build(),
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(12f)).build())
                    .addContent(text("iPhone camera".layoutString, typography = Typography.TITLE_MEDIUM, color = TEXT.layoutArgb))
                    .addContent(text("Open WristBridge on iPhone first".layoutString, typography = Typography.BODY_SMALL, color = SUBTLE.layoutArgb))
                    .build()
            }
            TileBuilders.Tile.Builder()
                .setResourcesVersion("1")
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                .build()
        }

    @Deprecated("Superseded by ProtoLayoutScope resources in newer tiles versions")
    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture(Dispatchers.Main) {
            ResourceBuilders.Resources.Builder().setVersion("1").apply {
                mapOf("cookie" to R.drawable.tile_cookie, "camera" to R.drawable.ic_camera).forEach { (id, res) ->
                    addIdToImageMapping(
                        id,
                        ResourceBuilders.ImageResource.Builder()
                            .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(res).build())
                            .build(),
                    )
                }
            }.build()
        }

    private fun image(id: String, size: Float, tint: Int) = LayoutElementBuilders.Image.Builder()
        .setResourceId(id).setWidth(dp(size)).setHeight(dp(size))
        .setColorFilter(LayoutElementBuilders.ColorFilter.Builder().setTint(argb(tint)).build())
        .build()

    private companion object {
        const val LAVENDER = 0xFFD0BCFF.toInt()
        const val ON_LAVENDER = 0xFF21005D.toInt()
        const val TEXT = 0xFFE6E0E9.toInt()
        const val SUBTLE = 0xFFCAC4D0.toInt()
    }
}
