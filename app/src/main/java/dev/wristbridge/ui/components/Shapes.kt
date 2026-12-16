package dev.wristbridge.ui.components

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The scalloped "cookie" from the mockups: [bumps] waves, each [depth] (fraction of the radius) deep. */
fun cookieShape(bumps: Int = 9, depth: Float = 0.08f): Shape = GenericShape { size, _ ->
    val cx = size.width / 2
    val cy = size.height / 2
    val r = min(cx, cy)
    val steps = 180
    for (i in 0..steps) {
        val t = 2 * PI * i / steps
        val rr = r * (1 - depth + depth * cos(bumps * t)).toFloat()
        val x = cx + rr * cos(t).toFloat()
        val y = cy + rr * sin(t).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Asymmetric pill pair from the mockups: round on the outside, tighter where the two meet. */
val PairStart = RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp, topEnd = 12.dp, bottomEnd = 12.dp)
val PairEnd = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 32.dp, bottomEnd = 32.dp)
val Squircle = RoundedCornerShape(22.dp)
