package dev.wristbridge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text

/** Initial on a shape and color picked from the name, so each person keeps a stable, playful look. */
@Composable
fun Avatar(name: String, size: Dp = 36.dp) {
    val colors = MaterialTheme.colorScheme
    val palette = listOf(colors.primary to colors.onPrimary, colors.secondary to colors.onSecondary, colors.tertiary to colors.onTertiary)
    val shapes = listOf(CircleShape, RoundedCornerShape(30), RoundedCornerShape(50, 50, 50, 15), cookieShape(bumps = 7, depth = 0.07f))
    val hash = name.hashCode().let { if (it == Int.MIN_VALUE) 0 else kotlin.math.abs(it) }
    val (bg, fg) = palette[hash % palette.size]
    Box(
        Modifier.size(size).clip(shapes[(hash / palette.size) % shapes.size]).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "#",
            color = fg,
            fontSize = (size.value * 0.45f).sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}
