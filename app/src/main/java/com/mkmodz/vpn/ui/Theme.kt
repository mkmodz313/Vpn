package com.mkmodz.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Bg = Color(0xFF050505)
val Gold = Color(0xFFFFD700)
val Gold2 = Color(0xFFC99A28)
val Danger = Color(0xFFFF6B6B)
val TextSoft = Color(0xFFB9B2A0)

private val scheme = darkColorScheme(
    primary = Gold, onPrimary = Bg, secondary = Gold2, background = Bg, surface = Color(0xFF0E0E0E),
    onBackground = Color(0xFFF5F0DC), onSurface = Color(0xFFF5F0DC), outline = Gold2, error = Danger,
)

@Composable
fun MkTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)

/** Glassmorphism card: translucent fill with a gold gradient hairline. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color.White.copy(0.09f), Color.White.copy(0.02f))))
            .border(1.dp, Brush.linearGradient(listOf(Gold.copy(0.6f), Gold2.copy(0.08f))), shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(16.dp),
        content = content,
    )
}
