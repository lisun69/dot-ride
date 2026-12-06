package com.abidur.dotride

import android.graphics.PointF
import android.view.Gravity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale

const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"
const val STYLE_FALLBACK = "https://tiles.openfreemap.org/styles/liberty"

object MapState {
    var styleUrl = STYLE_DARK
}

private fun addRideLayers(s: Style, theme: RideTheme) {
    if (s.getSource("route") == null) s.addSource(GeoJsonSource("route", Nav.routeGeoJson(null)))
    if (s.getSource("dest") == null) s.addSource(GeoJsonSource("dest", Nav.pointGeoJson(null)))
    if (s.getLayer("route-casing") == null) {
        s.addLayer(
            LineLayer("route-casing", "route").withProperties(
                PropertyFactory.lineColor("#000000"),
                PropertyFactory.lineWidth(11f),
                PropertyFactory.lineOpacity(0.6f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (s.getLayer("route-line") == null) {
        s.addLayer(
            LineLayer("route-line", "route").withProperties(
                PropertyFactory.lineColor(theme.routeHex),
                PropertyFactory.lineWidth(6f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (s.getLayer("dest-dot") == null) {
        s.addLayer(
            CircleLayer("dest-dot", "dest").withProperties(
                PropertyFactory.circleRadius(8f),
                PropertyFactory.circleColor(theme.routeHex),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor("#000000")
            )
        )
    }
}

@Composable
fun MapPane(theme: RideTheme, onToggleTheme: () -> Unit, onOffline: (MapLibreMap) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { MapView(ctx).also { it.onCreate(null) } }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var follow by remember { mutableStateOf(true) }
    var tilt3d by remember { mutableStateOf(true) }
    var camTick by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(Unit) {
        var triedFallback = false
        mapView.addOnDidFailLoadingMapListener {
            val m = map
            if (!triedFallback && m != null) {
                triedFallback = true
                MapState.styleUrl = STYLE_FALLBACK
                m.setStyle(Style.Builder().fromUri(STYLE_FALLBACK)) { s ->
                    addRideLayers(s, theme)
                    style = s
                }
            }
        }
        mapView.getMapAsync { m ->
            m.uiSettings.isCompassEnabled = false
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isAttributionEnabled = true
            m.uiSettings.attributionGravity = Gravity.BOTTOM or Gravity.END
            m.uiSettings.setAttributionMargins(0, 0, 150, 12)
            m.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder().target(LatLng(23.7808, 90.4140)).zoom(12.0).build()
                )
            )
            m.addOnCameraMoveListener { camTick++ }
            m.addOnCameraIdleListener { camTick++ }
            m.addOnCameraMoveStartedListener { reason -> if (reason == 1) follow = false }
            m.addOnMapLongClickListener { ll ->
                follow = false
                Nav.setDestination(Place("DROPPED PIN", String.format(Locale.US, "%.5f, %.5f", ll.latitude, ll.longitude), ll.latitude, ll.longitude), Tracker.location)
                true
            }
            m.setStyle(Style.Builder().fromUri(MapState.styleUrl)) { s ->
                addRideLayers(s, theme)
                style = s
            }
            map = m
        }
    }

    // route + destination drawing
    val shownRoute = Nav.active ?: Nav.selected
    LaunchedEffect(style, shownRoute, Nav.dest) {
        val s = style ?: return@LaunchedEffect
        s.getSourceAs<GeoJsonSource>("route")?.setGeoJson(Nav.routeGeoJson(shownRoute))
        s.getSourceAs<GeoJsonSource>("dest")?.setGeoJson(Nav.pointGeoJson(Nav.dest))
    }
    // fit route preview on screen
    LaunchedEffect(Nav.selected, Nav.active) {
        val m = map ?: return@LaunchedEffect
        val r = Nav.selected
        if (Nav.active == null && r != null && r.points.size >= 2) {
            follow = false
            val b = LatLngBounds.Builder()
            r.points.forEach { b.include(LatLng(it[1], it[0])) }
            runCatching { m.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 140), 800) }
        }
        if (Nav.active != null) follow = true
    }
    // theme colour
    LaunchedEffect(style, theme) {
        val s = style ?: return@LaunchedEffect
        s.getLayer("route-line")?.setProperties(PropertyFactory.lineColor(theme.routeHex))
        s.getLayer("dest-dot")?.setProperties(PropertyFactory.circleColor(theme.routeHex))
    }
    // follow the rider
    val loc = Tracker.location
    LaunchedEffect(loc, follow, tilt3d, map) {
        val m = map ?: return@LaunchedEffect
        val l = loc ?: return@LaunchedEffect
        if (!follow) return@LaunchedEffect
        val kmh = Tracker.speedKmh
        val zoom = when {
            kmh > 70 -> 15.3
            kmh > 40 -> 15.8
            Nav.active != null -> 16.6
            else -> 16.4
        }
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(l.latitude, l.longitude))
                    .zoom(zoom)
                    .bearing(Tracker.heading.toDouble())
                    .tilt(if (tilt3d) 50.0 else 0.0)
                    .build()
            ),
            900
        )
    }

    Box(modifier.fillMaxSize().background(Color(0xFF0A0A0A))) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // ---- rider arrow ----
        val m = map
        @Suppress("UNUSED_VARIABLE") val tick = camTick
        val pt: PointF? = if (m != null && loc != null) m.projection.toScreenLocation(LatLng(loc.latitude, loc.longitude)) else null
        val rot = Tracker.heading - (m?.cameraPosition?.bearing?.toFloat() ?: 0f)
        Canvas(Modifier.fillMaxSize()) {
            if (pt != null) drawRiderArrow(Offset(pt.x, pt.y), rot)
        }

        // ---- top: search or turn banner ----
        val nav = Nav.active
        if (nav != null) {
            TurnBanner(Modifier.align(Alignment.TopStart).padding(10.dp))
        } else {
            Column(Modifier.align(Alignment.TopStart).padding(10.dp).width(300.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(NBlack)
                        .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NText("⌕", 13.sp, NGrey)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) NText("Search a place…", 11.sp, NGrey)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = NWhite, fontSize = 12.sp, fontFamily = Mono),
                            cursorBrush = SolidColor(NRed),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (query.isNotBlank()) {
                                    focus.clearFocus()
                                    searching = true
                                    scope.launch {
                                        results = try {
                                            Nav.search(query, Tracker.location)
                                        } catch (e: Exception) {
                                            Nav.error = "NO INTERNET · SEARCH FAILED"
                                            emptyList()
                                        }
                                        searching = false
                                    }
                                }
                            }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty() || Nav.dest != null) {
                        NText("✕", 12.sp, NGrey, Modifier.clickable {
                            query = ""
                            results = emptyList()
                            Nav.clear()
                            follow = true
                        }.padding(start = 8.dp))
                    }
                }
                if (searching) {
                    Spacer(Modifier.height(6.dp))
                    NText("SEARCHING…", 9.sp, NGrey, Modifier.padding(start = 14.dp))
                }
                if (results.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 200.dp).clip(RoundedCornerShape(16.dp))
                            .background(NBlack).border(1.dp, NLine, RoundedCornerShape(16.dp))
                    ) {
                        items(results) { p ->
                            Column(
                                Modifier.fillMaxWidth().clickable {
                                    results = emptyList()
                                    query = p.name
                                    follow = false
                                    Nav.setDestination(p, Tracker.location)
                                }.padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                NText(p.name, 12.sp)
                                NText(p.detail, 9.sp, NGrey)
                            }
                        }
                    }
                }
            }
        }

        // ---- right buttons ----
        Column(
            Modifier.align(Alignment.TopEnd).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoundBtn("◉", follow) {
                follow = true
                camTick++
            }
            RoundBtn("3D", tilt3d) { tilt3d = !tilt3d }
            RoundBtn("⬇", false) { map?.let(onOffline) }
            RoundBtn("THM", false) { onToggleTheme() }
        }

        // ---- bottom ----
        Box(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            when {
                nav != null -> EtaPill(theme)
                Nav.dest != null -> RouteSheet(theme)
                else -> Box(
                    Modifier.clip(RoundedCornerShape(50)).background(NBlack.copy(alpha = 0.85f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { NText("LONG-PRESS MAP TO SET DESTINATION", 8.sp, NGrey, spacing = 1.sp) }
            }
        }
    }
}

private fun DrawScope.drawRiderArrow(c: Offset, rotation: Float) {
    val ring = 21.dp.toPx()
    rotate(rotation, c) {
        val cone = Path()
        cone.moveTo(c.x, c.y)
        cone.lineTo(c.x - 40.dp.toPx(), c.y - 92.dp.toPx())
        cone.quadraticBezierTo(c.x, c.y - 112.dp.toPx(), c.x + 40.dp.toPx(), c.y - 92.dp.toPx())
        cone.close()
        drawPath(
            cone,
            Brush.radialGradient(listOf(NRed.copy(alpha = 0.45f), Color.Transparent), center = c, radius = 110.dp.toPx())
        )
    }
    drawCircle(Brush.radialGradient(listOf(NRed.copy(alpha = 0.45f), Color.Transparent), center = c, radius = ring * 1.8f), ring * 1.8f, c)
    drawCircle(NWhite, ring, c)
    drawCircle(Color(0xFF111111), ring * 0.83f, c)
    rotate(rotation, c) {
        val a = Path()
        val s = ring * 0.62f
        a.moveTo(c.x, c.y - s)
        a.lineTo(c.x + s * 0.77f, c.y + s * 0.77f)
        a.lineTo(c.x, c.y + s * 0.35f)
        a.lineTo(c.x - s * 0.77f, c.y + s * 0.77f)
        a.close()
        drawPath(a, NRed)
        drawPath(a, NWhite, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))
    }
}

@Composable
fun TurnIcon(step: Step?, color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val st = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val m = step?.modifier ?: ""
        val p = Path()
        when {
            step?.type == "arrive" -> {
                drawCircle(color, w * 0.32f, Offset(w / 2, w / 2), style = st)
                drawCircle(color, w * 0.1f, Offset(w / 2, w / 2))
                return@Canvas
            }
            m.contains("uturn") -> {
                p.moveTo(w * 0.65f, w * 0.9f); p.lineTo(w * 0.65f, w * 0.4f)
                p.quadraticBezierTo(w * 0.65f, w * 0.15f, w * 0.45f, w * 0.15f)
                p.quadraticBezierTo(w * 0.25f, w * 0.15f, w * 0.25f, w * 0.4f); p.lineTo(w * 0.25f, w * 0.65f)
                drawPath(p, color, style = st)
                val h = Path(); h.moveTo(w * 0.1f, w * 0.5f); h.lineTo(w * 0.25f, w * 0.68f); h.lineTo(w * 0.4f, w * 0.5f)
                drawPath(h, color, style = st)
                return@Canvas
            }
            m.contains("right") || m.contains("left") -> {
                val right = m.contains("right")
                val slight = m.contains("slight")
                val ex = if (right) w * (if (slight) 0.78f else 0.85f) else w * (if (slight) 0.22f else 0.15f)
                val ey = if (slight) w * 0.2f else w * 0.38f
                p.moveTo(w * 0.4f + (if (right) 0f else w * 0.2f), w * 0.92f)
                p.lineTo(w * 0.4f + (if (right) 0f else w * 0.2f), w * 0.5f)
                p.lineTo(ex, ey)
                drawPath(p, color, style = st)
                val dir = if (right) 1f else -1f
                val h = Path()
                h.moveTo(ex - dir * w * 0.2f, ey - w * 0.12f)
                h.lineTo(ex, ey)
                h.lineTo(ex - dir * w * 0.12f, ey + w * 0.18f)
                drawPath(h, color, style = st)
                return@Canvas
            }
            else -> {
                p.moveTo(w / 2, w * 0.92f); p.lineTo(w / 2, w * 0.12f)
                drawPath(p, color, style = st)
                val h = Path(); h.moveTo(w * 0.3f, w * 0.32f); h.lineTo(w / 2, w * 0.12f); h.lineTo(w * 0.7f, w * 0.32f)
                drawPath(h, color, style = st)
            }
        }
    }
}

@Composable
private fun TurnBanner(modifier: Modifier) {
    val s = Nav.nextStep
    Row(
        modifier.width(320.dp).clip(RoundedCornerShape(18.dp)).background(NRed).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TurnIcon(s, NWhite, 34.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            NText(Fmt.dist(Nav.distToNext), 20.sp)
            NText(
                (Nav.turnText(s) + if (!s?.road.isNullOrBlank()) " · ${s?.road}" else "").uppercase(Locale.US),
                9.sp, NWhite, spacing = 1.sp
            )
        }
    }
}

@Composable
private fun EtaPill(theme: RideTheme) {
    val arrive = System.currentTimeMillis() + (Nav.remainingS * 1000).toLong()
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(NBlack).border(1.dp, NLine, RoundedCornerShape(50))
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NText("${Fmt.mins(Nav.remainingS)} · ${Fmt.dist(Nav.remainingM).uppercase(Locale.US)}", 11.sp)
        Spacer(Modifier.width(10.dp))
        NLabel("ARRIVE ${Fmt.clock(arrive)}")
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(50)).border(1.dp, theme.accent, RoundedCornerShape(50))
                .clickable { Nav.clear() },
            contentAlignment = Alignment.Center
        ) { NText("✕", 10.sp, theme.accent) }
    }
}

@Composable
private fun RouteSheet(theme: RideTheme) {
    val ctx = LocalContext.current
    val r = Nav.selected
    Column(
        Modifier.width(320.dp).clip(RoundedCornerShape(20.dp)).background(NCard).border(1.dp, NLine, RoundedCornerShape(20.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RedDot(7.dp, theme.accent)
            Spacer(Modifier.width(8.dp))
            NText(Nav.dest?.name?.uppercase(Locale.US) ?: "", 11.sp, modifier = Modifier.weight(1f), spacing = 1.sp)
            NText("✕", 11.sp, NGrey, Modifier.clickable { Nav.clear() }.padding(4.dp))
        }
        Spacer(Modifier.height(8.dp))
        when {
            Nav.loading -> NText("FINDING ROUTE…", 10.sp, NGrey)
            Nav.error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                NText(Nav.error ?: "", 10.sp, NRed, Modifier.weight(1f))
                NButton("Retry") { Nav.retry(Tracker.location) }
            }
            r != null -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NButton("Fastest", Nav.choice == 0, Modifier.weight(1f)) { Nav.choice = 0 }
                    NButton("Shortest", Nav.choice == 1, Modifier.weight(1f)) { Nav.choice = 1 }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        NText("${Fmt.mins(r.durS)} · ${Fmt.dist(r.distM).uppercase(Locale.US)}", 14.sp)
                        NLabel("ARRIVE ${Fmt.clock(System.currentTimeMillis() + (r.durS * 1000).toLong())} · NO LIVE TRAFFIC")
                    }
                    NButton("▲ Go", filled = true) {
                        Nav.start()
                        if (!Tracker.riding) Tracker.startRide(ctx)
                    }
                }
            }
        }
    }
}
