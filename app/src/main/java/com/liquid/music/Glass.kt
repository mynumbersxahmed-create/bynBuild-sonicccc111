package com.liquid.music

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

val LocalSettings = compositionLocalOf { Settings() }

/**
 * سطح زجاجي: ضبابية حقيقية لما خلفه (عند تمرير haze) + لمعة علوية + حافة عاكسة.
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    haze: HazeState? = null,
    corner: Float = LocalSettings.current.corner,
    content: @Composable BoxScope.() -> Unit,
) {
    val s = LocalSettings.current
    val shape = RoundedCornerShape(corner.dp)
    val base = if (s.dark) Color.White else Color.White
    val alpha = if (s.dark) s.glassAlpha else s.glassAlpha + 0.35f
    var m = modifier.clip(shape)
    if (haze != null) {
        val back = if (s.dark) Color(0xFF0B0B14) else Color(0xFFF2F2FA)
        m = m.hazeEffect(
            state = haze,
            style = HazeStyle(
                backgroundColor = back,
                tints = listOf(HazeTint(back.copy(alpha = 0.35f))),
                blurRadius = s.blur.dp,
                noiseFactor = 0.08f,
            ),
        )
    }
    Box(
        m.background(
            Brush.verticalGradient(
                listOf(base.copy(alpha = alpha + 0.06f), base.copy(alpha = alpha * 0.5f))
            )
        ).border(
            BorderStroke(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        base.copy(alpha = 0.55f), base.copy(alpha = 0.06f),
                        base.copy(alpha = 0.04f), base.copy(alpha = 0.3f),
                    )
                ),
            ),
            shape,
        ),
        content = content,
    )
}

/** خلفية "سائلة": فقاعات ضوئية ملونة تتحرك ببطء. */
@Composable
fun LiquidBackground(accent: Color, modifier: Modifier = Modifier) {
    val s = LocalSettings.current
    val t = if (s.animatedBackground) {
        val transition = rememberInfiniteTransition(label = "bg")
        transition.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
            label = "t",
        )
    } else {
        mutableFloatStateOf(0.35f)
    }
    val value by t
    val back = if (s.dark) Color(0xFF07070E) else Color(0xFFEDEEF8)
    Canvas(modifier.background(back)) {
        fun blob(color: Color, x: Float, y: Float, r: Float) {
            val center = Offset(size.width * x, size.height * y)
            val radius = size.width * r
            drawCircle(
                Brush.radialGradient(listOf(color, Color.Transparent), center, radius),
                radius, center,
            )
        }
        blob(accent.copy(alpha = 0.75f), 0.1f + 0.5f * value, 0.12f + 0.15f * value, 0.85f)
        blob(Color(0xFFFF4D8D).copy(alpha = 0.45f), 0.95f - 0.4f * value, 0.45f + 0.1f * value, 0.7f)
        blob(Color(0xFF22D3EE).copy(alpha = 0.4f), 0.2f + 0.3f * value, 0.9f - 0.2f * value, 0.8f)
    }
}
