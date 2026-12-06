package com.abidur.dotride

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NRed = Color(0xFFD71921)
val NBlack = Color(0xFF000000)
val NCard = Color(0xFF0D0D0D)
val NLine = Color(0xFF262626)
val NGrey = Color(0xFF8A8A8A)
val NDim = Color(0xFF5A5A5A)
val NWhite = Color(0xFFFFFFFF)
val NGhost = Color(0x1FFFFFFF)
val Mono = FontFamily.Monospace

enum class RideTheme(val label: String) { NOTHING("NOTHING"), MONO("MONO") }

val RideTheme.accent: Color get() = if (this == RideTheme.NOTHING) NRed else NWhite
val RideTheme.routeHex: String get() = if (this == RideTheme.NOTHING) "#D71921" else "#FFFFFF"

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NRed, onPrimary = NWhite, background = NBlack, onBackground = NWhite,
            surface = NCard, onSurface = NWhite, outline = NLine
        ),
        content = content
    )
}

@Composable
fun NText(
    text: String,
    size: TextUnit = 12.sp,
    color: Color = NWhite,
    modifier: Modifier = Modifier,
    spacing: TextUnit = 0.sp,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text, modifier = modifier, color = color, fontSize = size, fontFamily = Mono,
        letterSpacing = spacing, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align
    )
}

@Composable
fun NLabel(text: String, modifier: Modifier = Modifier, color: Color = NGrey) {
    NText(text.uppercase(), 8.sp, color, modifier, spacing = 1.2.sp)
}

@Composable
fun RedDot(size: Dp = 7.dp, color: Color = NRed) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun NButton(
    text: String,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
    color: Color = NRed,
    textColor: Color = NWhite,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape)
            .background(if (filled) color else Color.Transparent)
            .border(1.dp, if (filled) color else NLine, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        NText(text.uppercase(), 11.sp, textColor, spacing = 1.sp)
    }
}

/** Round map button. */
@Composable
fun RoundBtn(label: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape)
            .background(if (filled) NRed else NBlack)
            .border(1.dp, if (filled) NRed else Color(0xFF333333), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { NText(label, 9.sp, NWhite) }
}

@Composable
fun DotText(text: String, dot: Dp, color: Color, modifier: Modifier = Modifier, ghost: Color = Color.Transparent) {
    val cols = DotFont.columns(text).coerceAtLeast(1)
    Canvas(modifier.size(dot * cols, dot * 7)) {
        val cell = size.height / 7f
        val r = cell * 0.38f
        DotFont.forEachDot(text) { x, y, on ->
            val col = if (on) color else ghost
            if (col.alpha > 0f) drawCircle(col, r, Offset(x * cell + cell / 2f, y * cell + cell / 2f))
        }
    }
}

/** Dot text that shrinks to fit the width. */
@Composable
fun FitDot(text: String, color: Color, maxDot: Dp, modifier: Modifier = Modifier, ghost: Color = Color.Transparent) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cols = DotFont.columns(text).coerceAtLeast(1)
        val fit = maxWidth / cols
        DotText(text, if (fit < maxDot) fit else maxDot, color, ghost = ghost)
    }
}

private val SEGS = mapOf(
    '0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc", '5' to "afgcd",
    '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g", ' ' to ""
)

private fun segUnits(c: Char): Float = when (c) {
    '.' -> 0.21f
    ':' -> 0.29f
    else -> 0.71f
}

/** Casio-style 7-segment digits with faint "8" behind. */
@Composable
fun SegText(text: String, height: Dp, color: Color, modifier: Modifier = Modifier, ghost: Color = NGhost) {
    val units = text.sumOf { segUnits(it).toDouble() }.toFloat() - 0.16f + 0.16f
    Canvas(modifier.size(height * units.coerceAtLeast(0.4f), height)) {
        val h = size.height
        val w = h * 0.55f
        val t = h * 0.13f
        val gap = h * 0.16f
        val k = 0.12f
        fun quad(px: Float, py: Float, pw: Float, ph: Float, col: Color) {
            val p = Path()
            p.moveTo(px + k * (h - py), py)
            p.lineTo(px + pw + k * (h - py), py)
            p.lineTo(px + pw + k * (h - py - ph), py + ph)
            p.lineTo(px + k * (h - py - ph), py + ph)
            p.close()
            drawPath(p, col)
        }
        var x = 0f
        for (ch in text) {
            when (ch) {
                '.' -> {
                    quad(x, h - t, t, t, color)
                    x += t + gap * 0.5f
                }
                ':' -> {
                    quad(x, h * 0.28f, t, t, color)
                    quad(x, h * 0.62f, t, t, color)
                    x += t + gap
                }
                else -> {
                    val lit = SEGS[ch] ?: ""
                    val segs = mapOf(
                        'a' to floatArrayOf(x + t * .6f, 0f, w - t * 1.2f, t),
                        'd' to floatArrayOf(x + t * .6f, h - t, w - t * 1.2f, t),
                        'g' to floatArrayOf(x + t * .6f, (h - t) / 2f, w - t * 1.2f, t),
                        'f' to floatArrayOf(x, t * .6f, t, h / 2f - t * .9f),
                        'b' to floatArrayOf(x + w - t, t * .6f, t, h / 2f - t * .9f),
                        'e' to floatArrayOf(x, h / 2f + t * .3f, t, h / 2f - t * .9f),
                        'c' to floatArrayOf(x + w - t, h / 2f + t * .3f, t, h / 2f - t * .9f)
                    )
                    for ((k2, r) in segs) {
                        val on = lit.contains(k2)
                        val col = if (on) color else ghost
                        if (col.alpha > 0f) quad(r[0], r[1], r[2], r[3], col)
                    }
                    x += w + gap
                }
            }
        }
    }
}
