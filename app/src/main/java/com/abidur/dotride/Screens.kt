package com.abidur.dotride

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.maplibre.android.offline.OfflineRegion
import java.util.Locale
import kotlin.math.roundToInt

// ------------------------------------------------------------ SPLASH
@Composable
fun Splash(name: String, bike: String, onDone: () -> Unit) {
    val sweep = remember { Animatable(0f) }
    val textIn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        sweep.animateTo(1f, tween(700))
        sweep.animateTo(0.75f, tween(500))
        textIn.animateTo(1f, tween(500))
        delay(1600)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(NBlack)
            .clickable(remember { MutableInteractionSource() }, null) { onDone() }
            .padding(horizontal = 48.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(Modifier.fillMaxWidth(0.62f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until 14) {
                    val f = i / 13f
                    val lit = f <= sweep.value
                    Box(
                        Modifier.size(12.dp, 22.dp).graphicsLayer { rotationZ = 0f }.clip(RoundedCornerShape(3.dp))
                            .background(if (!lit) Color(0xFF222222) else if (f > 0.75f) NRed else NWhite)
                    )
                }
            }
            Spacer(Modifier.height(26.dp))
            Column(Modifier.graphicsLayer { alpha = textIn.value }) {
                FitDot("HI ${name.uppercase(Locale.US)},", NWhite, 6.dp, ghost = Color(0xFF141414))
                Spacer(Modifier.height(18.dp))
                NText("WELCOME TO YOUR", 12.sp, Color(0xFFBBBBBB), spacing = 4.sp)
                Spacer(Modifier.height(10.dp))
                FitDot(bike.uppercase(Locale.US).ifBlank { "BIKE" }, NRed, 8.dp, ghost = Color(0xFF1A0506))
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RedDot(9.dp)
                    Spacer(Modifier.width(12.dp))
                    NText("LET'S RIDE", 15.sp, spacing = 6.sp)
                }
            }
        }
        NText("TAP TO START", 8.sp, NDim, Modifier.align(Alignment.BottomEnd).padding(bottom = 20.dp), spacing = 2.sp)
    }
}

// ------------------------------------------------------------ FIRST SETUP
@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, focused: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .border(1.dp, if (focused) NRed else NLine, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        NText(label, 9.sp, if (focused) NRed else NGrey)
        Spacer(Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = { onChange(it.take(20)) },
            singleLine = true,
            textStyle = TextStyle(color = NWhite, fontSize = 15.sp, fontFamily = Mono),
            cursorBrush = SolidColor(NRed),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SetupScreen(onSaved: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Prefs.name(ctx)) }
    var bike by remember { mutableStateOf(Prefs.bike(ctx).ifBlank { "Gixxer" }) }
    Row(Modifier.fillMaxSize().background(NBlack).padding(28.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DotText("SETUP", 4.dp, NWhite)
                Spacer(Modifier.width(10.dp))
                RedDot(8.dp)
            }
            Spacer(Modifier.height(16.dp))
            NText("Tell us who's riding. Your name and bike show on the welcome screen every time you open the app.", 12.sp, NGrey, maxLines = 4)
            Spacer(Modifier.height(24.dp))
            NLabel("PREVIEW")
            Spacer(Modifier.height(10.dp))
            NText("HI ${name.uppercase(Locale.US)},", 12.sp, Color(0xFFCCCCCC), spacing = 3.sp)
            Spacer(Modifier.height(6.dp))
            NText("WELCOME TO YOUR", 9.sp, NGrey, spacing = 2.sp)
            Spacer(Modifier.height(6.dp))
            FitDot(bike.uppercase(Locale.US).ifBlank { "BIKE" }, NRed, 4.dp)
            Spacer(Modifier.height(8.dp))
            NText("● LET'S RIDE", 10.sp, spacing = 4.sp)
        }
        Spacer(Modifier.width(28.dp))
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            Field("Your name", name, { name = it }, focused = true)
            Spacer(Modifier.height(10.dp))
            Field("Bike name", bike, { bike = it })
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Gixxer", "Gixxer SF", "Gixxer 250").forEach { b ->
                    NButton(b, filled = bike == b, modifier = Modifier.weight(1f)) { bike = b }
                }
            }
            Spacer(Modifier.height(16.dp))
            NButton("Save & start", filled = true, modifier = Modifier.fillMaxWidth()) {
                if (name.isNotBlank()) {
                    Prefs.setRider(ctx, name, bike)
                    onSaved()
                }
            }
            if (name.isBlank()) {
                Spacer(Modifier.height(6.dp))
                NText("Enter your name to continue", 10.sp, NRed)
            }
        }
    }
}

// ------------------------------------------------------------ SETTINGS
@Composable
fun SettingsScreen(theme: RideTheme, onTheme: (RideTheme) -> Unit, onClose: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("RIDES", "RIDER", "DISPLAY", "OFFLINE", "ABOUT")
    Row(
        Modifier.fillMaxSize().background(NBlack)
            .clickable(remember { MutableInteractionSource() }, null) {}
            .padding(16.dp)
    ) {
        Column(Modifier.width(150.dp).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DotText("SETUP", 3.dp, NWhite)
                Spacer(Modifier.width(8.dp))
                RedDot(6.dp)
            }
            Spacer(Modifier.height(18.dp))
            tabs.forEachIndexed { i, t ->
                Row(
                    Modifier.fillMaxWidth().clickable { tab = i }.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RedDot(5.dp, if (i == tab) NRed else Color.Transparent)
                    Spacer(Modifier.width(8.dp))
                    NText(t, 11.sp, if (i == tab) NWhite else NGrey, spacing = 1.5.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            NButton("◀ Back to ride", modifier = Modifier.fillMaxWidth()) { onClose() }
        }
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when (tab) {
                0 -> RidesTab()
                1 -> RiderTab()
                2 -> DisplayTab(theme, onTheme)
                3 -> OfflineTab()
                else -> AboutTab()
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(NCard)
            .border(1.dp, NLine, RoundedCornerShape(18.dp)).padding(14.dp)
    ) { content() }
}

@Composable
private fun Line(label: String, value: String, color: Color = NWhite) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        NLabel(label, Modifier.weight(1f))
        NText(value, 12.sp, color)
    }
}

@Composable
private fun RidesTab() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val rides = remember(version) { Prefs.rides(ctx) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rides.isEmpty()) {
            Card { NText("No rides yet. Tap START RIDE on the main screen.", 12.sp, NGrey, maxLines = 2) }
        } else {
        val last = rides.first()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                Card {
                    NLabel("LAST RIDE · ${Fmt.date(last.start)}")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        SegText(String.format(Locale.US, "%.1f", last.km), 40.dp, NWhite)
                        Spacer(Modifier.width(6.dp))
                        NText("KM", 11.sp, NGrey)
                    }
                    Spacer(Modifier.height(6.dp))
                    Line("RIDE TIME", Fmt.hms(last.durMs))
                }
            }
            Box(Modifier.weight(1f)) {
                Card {
                    NLabel("PERFORMANCE")
                    Line("TOP SPEED", "${last.maxKmh.roundToInt()} km/h")
                    Line("AVERAGE", "${last.avgKmh.roundToInt()} km/h")
                    Line("0 → 60", if (last.best060 > 0) String.format(Locale.US, "%.1f s", last.best060) else "--", NRed)
                    Line("MAX LEAN", "L ${last.maxL.roundToInt()}° · R ${last.maxR.roundToInt()}°")
                }
            }
        }
        Card {
            NLabel("ALL TIME")
            Spacer(Modifier.height(6.dp))
            val best = rides.filter { it.best060 > 0 }.minOfOrNull { it.best060 }
            Row {
                Column(Modifier.weight(1f)) { NLabel("RIDES"); NText("${rides.size}", 15.sp) }
                Column(Modifier.weight(1f)) { NLabel("DISTANCE"); NText(String.format(Locale.US, "%,.0f KM", rides.sumOf { it.km }), 15.sp) }
                Column(Modifier.weight(1f)) { NLabel("TOP"); NText("${rides.maxOf { it.maxKmh }.roundToInt()}", 15.sp) }
                Column(Modifier.weight(1f)) { NLabel("BEST 0-60"); NText(if (best != null) String.format(Locale.US, "%.1fs", best) else "--", 15.sp, NRed) }
            }
        }
        Card {
            NLabel("HISTORY")
            rides.take(30).forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    NText(Fmt.date(r.start), 10.sp, NGrey, Modifier.weight(1.3f))
                    NText(String.format(Locale.US, "%.1f KM", r.km), 11.sp, modifier = Modifier.weight(1f))
                    NText("TOP ${r.maxKmh.roundToInt()}", 11.sp, modifier = Modifier.weight(1f))
                    NText(Fmt.hms(r.durMs), 11.sp, NGrey)
                }
            }
            Spacer(Modifier.height(8.dp))
            var confirm by remember { mutableStateOf(false) }
            NButton(if (confirm) "Tap again to delete all" else "Clear ride history", modifier = Modifier.fillMaxWidth()) {
                if (confirm) {
                    Prefs.clearRides(ctx)
                    version++
                } else confirm = true
            }
        }
        }
    }
}

@Composable
private fun RiderTab() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Prefs.name(ctx)) }
    var bike by remember { mutableStateOf(Prefs.bike(ctx)) }
    var saved by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            NLabel("RIDER")
            Spacer(Modifier.height(10.dp))
            Field("Your name", name, { name = it; saved = false })
            Spacer(Modifier.height(10.dp))
            Field("Bike name", bike, { bike = it; saved = false })
            Spacer(Modifier.height(12.dp))
            NButton(if (saved) "Saved ✓" else "Save", filled = true, modifier = Modifier.fillMaxWidth()) {
                if (name.isNotBlank()) {
                    Prefs.setRider(ctx, name, bike)
                    saved = true
                }
            }
        }
    }
}

@Composable
private fun DisplayTab(theme: RideTheme, onTheme: (RideTheme) -> Unit) {
    val ctx = LocalContext.current
    var voice by remember { mutableStateOf(Prefs.voice(ctx)) }
    var flip by remember { mutableStateOf(Prefs.leanFlip(ctx)) }
    var zeroed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            NLabel("THEME")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RideTheme.values().forEach { t ->
                    NButton(t.label, filled = t == theme, modifier = Modifier.weight(1f)) { onTheme(t) }
                }
            }
            Spacer(Modifier.height(8.dp))
            NText(
                if (theme == RideTheme.NOTHING) "Dot-matrix speed, dotted ring, red route." else "Digital speed, tick ring, white route.",
                10.sp, NGrey
            )
        }
        Card {
            NLabel("LEAN ANGLE")
            Spacer(Modifier.height(6.dp))
            NText("Mount the phone, hold the bike straight and tap SET STRAIGHT. Use FLIP if left and right are swapped.", 10.sp, NGrey, maxLines = 3)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NButton(if (zeroed) "Set ✓" else "Set straight", filled = true, modifier = Modifier.weight(1f)) {
                    Tracker.setStraight(ctx)
                    zeroed = true
                }
                NButton(if (flip) "Flip: on" else "Flip: off", filled = flip, modifier = Modifier.weight(1f)) {
                    flip = !flip
                    Prefs.setLeanFlip(ctx, flip)
                    Tracker.leanFlip = flip
                }
            }
            Spacer(Modifier.height(6.dp))
            NText("NOW ${Fmt.lean(Tracker.lean)}", 11.sp)
        }
        Card {
            NLabel("VOICE DIRECTIONS")
            Spacer(Modifier.height(10.dp))
            NButton(if (voice) "Voice: on" else "Voice: off", filled = voice, modifier = Modifier.fillMaxWidth()) {
                voice = !voice
                Prefs.setVoice(ctx, voice)
            }
        }
    }
}

@Composable
private fun OfflineTab() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var areas by remember { mutableStateOf<List<Pair<String, OfflineRegion>>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(version) {
        Offline.list(ctx) {
            areas = it
            loaded = true
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            NLabel("OFFLINE MAPS")
            Spacer(Modifier.height(6.dp))
            NText(
                "To save an area: go back, move the map to the area (e.g. Dhaka), then tap ⬇ on the map. Saved areas work without internet. Search and new routes still need internet.",
                10.sp, NGrey, maxLines = 4
            )
        }
        Card {
            NLabel("SAVED AREAS")
            Spacer(Modifier.height(6.dp))
            if (loaded && areas.isEmpty()) NText("None yet.", 11.sp, NGrey)
            areas.forEach { (name, region) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RedDot(5.dp)
                    Spacer(Modifier.width(8.dp))
                    NText(name, 12.sp, modifier = Modifier.weight(1f))
                    NText("DELETE", 10.sp, NRed, Modifier.clickable { Offline.delete(region) { version++ } }.padding(6.dp), spacing = 1.sp)
                }
            }
        }
    }
}

@Composable
private fun AboutTab() {
    val ctx = LocalContext.current
    val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RedDot(6.dp)
                Spacer(Modifier.width(8.dp))
                NText("DOT RIDE  v$ver", 12.sp, spacing = 1.sp)
            }
            Spacer(Modifier.height(6.dp))
            NText("Developed by Lisun", 10.sp, NGrey)
        }
        Card {
            NLabel("MAP & DATA")
            Spacer(Modifier.height(6.dp))
            NText("Map data © OpenStreetMap contributors · Tiles: OpenFreeMap · Search: Nominatim · Routes: OSRM", 10.sp, NGrey, maxLines = 4)
            Spacer(Modifier.height(6.dp))
            NText("No live traffic. Always follow road signs and ride safely. Do not touch the phone while riding.", 10.sp, NGrey, maxLines = 3)
        }
    }
}
