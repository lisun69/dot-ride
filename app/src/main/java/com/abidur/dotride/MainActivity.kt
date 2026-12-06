package com.abidur.dotride

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapLibreMap
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        Nav.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { AppTheme { Root() } }
    }

    override fun onResume() {
        super.onResume()
        Tracker.start(this)
    }
}

private fun hasLocation(c: android.content.Context) =
    ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
fun Root() {
    val ctx = LocalContext.current
    // 0 = setup, 1 = splash, 2 = ride screen
    var stage by remember { mutableIntStateOf(if (Prefs.isSetup(ctx)) 1 else 0) }
    var permitted by remember { mutableStateOf(hasLocation(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permitted = hasLocation(ctx)
        if (permitted) Tracker.start(ctx)
    }
    val ask: () -> Unit = {
        val list = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.POST_NOTIFICATIONS
        launcher.launch(list.toTypedArray())
    }
    LaunchedEffect(stage) {
        if (stage == 2 && !permitted) ask()
    }

    when (stage) {
        0 -> SetupScreen { stage = 1 }
        1 -> Splash(Prefs.name(ctx), Prefs.bike(ctx)) { stage = 2 }
        else -> RideScreen(permitted, ask)
    }
}

@Composable
fun RideScreen(permitted: Boolean, ask: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    var theme by remember { mutableStateOf(Prefs.theme(ctx)) }
    var settings by remember { mutableStateOf(false) }
    var offlineArea by remember { mutableStateOf<Area?>(null) }
    var summary by remember { mutableStateOf<Ride?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    BackHandler(enabled = settings || offlineArea != null || summary != null) {
        settings = false
        offlineArea = null
        summary = null
    }
    val setTheme: (RideTheme) -> Unit = {
        theme = it
        Prefs.setTheme(ctx, it)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(NBlack)) {
        val mapW = with(density) { (maxWidth * 0.7f).toPx().roundToInt() }
        val mapH = with(density) { maxHeight.toPx().roundToInt() }
        Row(Modifier.fillMaxSize()) {
            SpeedPanel(
                theme = theme,
                now = now,
                hasPermission = permitted,
                onAskPermission = ask,
                onStartStop = {
                    if (Tracker.riding) {
                        Nav.clear()
                        summary = Tracker.stopRide(ctx)
                    } else {
                        Tracker.startRide(ctx)
                    }
                },
                onSettings = { settings = true },
                modifier = Modifier.weight(0.3f)
            )
            Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFF1E1E1E)))
            MapPane(
                theme = theme,
                onToggleTheme = { setTheme(if (theme == RideTheme.NOTHING) RideTheme.MONO else RideTheme.NOTHING) },
                onOffline = { m: MapLibreMap -> offlineArea = Offline.visibleArea(m, mapW, mapH) },
                modifier = Modifier.weight(0.7f)
            )
        }

        offlineArea?.let { a -> OfflineDialog(a) { offlineArea = null } }

        summary?.let { r ->
            Box(
                Modifier.fillMaxSize().background(Color(0xCC000000))
                    .clickable(remember { MutableInteractionSource() }, null) { summary = null },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.width(360.dp).clip(RoundedCornerShape(22.dp)).background(NCard)
                        .border(1.dp, NLine, RoundedCornerShape(22.dp)).padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RedDot()
                        Spacer(Modifier.width(8.dp))
                        NText(if (r.km * 1000 > 50) "RIDE SAVED" else "RIDE TOO SHORT · NOT SAVED", 12.sp, spacing = 2.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        SegText(String.format(Locale.US, "%.1f", r.km), 44.dp, NWhite)
                        Spacer(Modifier.width(6.dp))
                        NText("KM", 12.sp, NGrey)
                    }
                    Spacer(Modifier.height(10.dp))
                    NText(
                        "TIME ${Fmt.hms(r.durMs)} · TOP ${r.maxKmh.roundToInt()} · AVG ${r.avgKmh.roundToInt()}",
                        10.sp, NGrey
                    )
                    Spacer(Modifier.height(14.dp))
                    NButton("OK", filled = true, modifier = Modifier.padding(0.dp)) { summary = null }
                }
            }
        }

        if (settings) {
            SettingsScreen(theme, setTheme) { settings = false }
        }
    }
}
