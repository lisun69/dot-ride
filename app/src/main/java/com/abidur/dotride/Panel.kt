package com.abidur.dotride

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MAX_KMH = 140f

/** Left 30% panel: speed ring and ride numbers. */
@Composable
fun SpeedPanel(
    theme: RideTheme,
    now: Long,
    hasPermission: Boolean,
    onAskPermission: () -> Unit,
    onStartStop: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val acc = theme.accent
    Column(modifier.fillMaxHeight().background(NBlack).padding(horizontal = 12.dp, vertical = 10.dp)) {
        // header
        Row(verticalAlignment = Alignment.CenterVertically) {
            RedDot(6.dp, acc)
            Spacer(Modifier.width(6.dp))
            NText(theme.label, 8.sp, NGrey, spacing = 2.sp)
            Spacer(Modifier.weight(1f))
            RedDot(5.dp, if (Tracker.gpsFix) NWhite else NRed)
            Spacer(Modifier.width(4.dp))
            NText(if (Tracker.gpsFix) "GPS" else "NO GPS", 8.sp, NGrey)
            Spacer(Modifier.width(10.dp))
            NText(Fmt.clock(now), 12.sp)
        }

        // ring + side stats
        Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SpeedRing(theme, Tracker.speedKmh, Modifier.weight(1f).fillMaxHeight())
            Spacer(Modifier.width(6.dp))
            Column(Modifier.width(62.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Stat("LEAN", Fmt.lean(Tracker.lean), acc)
                Stat("ACC", String.format(java.util.Locale.US, "%+.2fG", Tracker.accG))
                Stat("HDG", Fmt.cardinal(Tracker.heading))
                Stat("ALT", "${Tracker.altitude.roundToInt()} M")
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1E1E1E)))
        Spacer(Modifier.height(6.dp))
        val rideMs = if (Tracker.riding) now - Tracker.rideStart else 0L
        val avg = if (Tracker.movingMs > 0) Tracker.tripM / 1000.0 / (Tracker.movingMs / 3_600_000.0) else 0.0
        Row {
            Stat("TRIP", Fmt.km(Tracker.tripM), modifier = Modifier.weight(1.1f))
            Stat("RIDE", Fmt.hms(rideMs), modifier = Modifier.weight(1.2f))
            Stat("AVG", "${avg.roundToInt()}", modifier = Modifier.weight(0.7f))
        }
        Spacer(Modifier.height(5.dp))
        Row {
            Stat("MAX", "${Tracker.maxKmh.roundToInt()}", modifier = Modifier.weight(1.1f))
            Stat("MAX LEAN", "L${Tracker.maxL.roundToInt()} R${Tracker.maxR.roundToInt()}", modifier = Modifier.weight(1.2f))
            Stat("0-60", if (Tracker.best060 > 0f) String.format(java.util.Locale.US, "%.1fS", Tracker.best060) else "--", acc, Modifier.weight(0.7f))
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1E1E1E)))
        Spacer(Modifier.height(6.dp))

        // next turn line
        val next = Nav.nextStep
        if (Nav.active != null && next != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TurnIcon(next, acc, 16.dp)
                Spacer(Modifier.width(6.dp))
                NText("${Fmt.dist(Nav.distToNext).uppercase()} · ${next.road.ifBlank { Nav.turnText(next) }.uppercase()}", 10.sp)
            }
        } else if (Nav.arrived) {
            NText("ARRIVED ✓", 10.sp, acc)
        } else {
            NLabel(if (hasPermission) "READY" else "LOCATION OFF")
        }
        Spacer(Modifier.height(8.dp))

        // buttons
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!hasPermission) {
                NButton("Allow location", filled = true, modifier = Modifier.weight(1f)) { onAskPermission() }
            } else if (Tracker.riding) {
                NButton("■ Stop ride", modifier = Modifier.weight(1f).border(1.dp, NRed, RoundedCornerShape(50)), textColor = NRed) { onStartStop() }
            } else {
                NButton("● Start ride", filled = true, modifier = Modifier.weight(1f)) { onStartStop() }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(38.dp).clip(CircleShape).border(1.dp, Color(0xFF2A2A2A), CircleShape).clickable { onSettings() },
                contentAlignment = Alignment.Center
            ) { NText("⚙", 14.sp, NGrey) }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color = NWhite, modifier: Modifier = Modifier) {
    Column(modifier) {
        NLabel(label)
        NText(value, 11.sp, color)
    }
}

@Composable
fun SpeedRing(theme: RideTheme, kmh: Float, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
        val frac = (kmh / MAX_KMH).coerceIn(0f, 1f)
        Box(Modifier.size(side), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                val r = size.minDimension / 2f * 0.94f
                if (theme == RideTheme.NOTHING) {
                    val n = 34
                    for (i in 0 until n) {
                        val f = i / (n - 1f)
                        val a = Math.toRadians((135 + 270 * f).toDouble())
                        val lit = f <= frac && kmh > 0
                        val red = f > 0.82f
                        val col = if (lit) (if (red) NRed else NWhite) else (if (red) Color(0xFF4A0C0F) else Color(0xFF222222))
                        drawCircle(col, r * 0.045f, Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()))
                    }
                } else {
                    val n = 44
                    for (i in 0 until n) {
                        val f = i / (n - 1f)
                        val a = Math.toRadians((135 + 270 * f).toDouble())
                        val lit = f <= frac && kmh > 0
                        val red = f > 0.82f
                        val col = if (lit) (if (red) NRed else NWhite) else (if (red) Color(0xFF4A0C0F) else Color(0xFF262626))
                        val r1 = r * 0.86f
                        drawLine(
                            col,
                            Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                            Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()),
                            strokeWidth = r * 0.035f, cap = StrokeCap.Round
                        )
                    }
                }
                drawCircle(Color(0xFF1C1C1C), r * 0.76f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val s = kmh.roundToInt().toString()
                if (theme == RideTheme.NOTHING) {
                    DotText(s.padStart(2, ' '), side * 0.052f, NWhite, ghost = Color(0xFF161616))
                } else {
                    SegText(s.padStart(2, ' '), side * 0.27f, NWhite)
                }
                Spacer(Modifier.height(side * 0.04f))
                NText("KM/H", 8.sp, NGrey, spacing = 2.sp)
            }
        }
    }
}
