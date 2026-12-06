package com.abidur.dotride

import android.content.Context
import android.location.Location
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt

data class Place(val name: String, val detail: String, val lat: Double, val lon: Double)

data class Step(
    val lat: Double,
    val lon: Double,
    val distM: Double,
    val type: String,
    val modifier: String,
    val road: String
)

data class Route(val points: List<DoubleArray>, val distM: Double, val durS: Double, val steps: List<Step>)

/** Search (OpenStreetMap Nominatim), routes (OSRM) and turn-by-turn guidance. */
object Nav {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private const val UA = "DotRide/1.0 (github.com/lisun69/dot-ride)"

    var dest by mutableStateOf<Place?>(null)
    var routes by mutableStateOf<List<Route>>(emptyList())
    var choice by mutableIntStateOf(0) // 0 fastest, 1 shortest
    var active by mutableStateOf<Route?>(null)
    var stepIdx by mutableIntStateOf(0)
    var distToNext by mutableDoubleStateOf(0.0)
    var remainingM by mutableDoubleStateOf(0.0)
    var remainingS by mutableDoubleStateOf(0.0)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var arrived by mutableStateOf(false)

    val selected: Route?
        get() = if (routes.isEmpty()) null else if (choice == 0) routes.minByOrNull { it.durS } else routes.minByOrNull { it.distM }

    val nextStep: Step?
        get() = active?.steps?.getOrNull(stepIdx + 1)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var appCtx: Context? = null
    private var spoken = 0
    private var offCount = 0
    private var lastReroute = 0L

    fun init(c: Context) {
        if (appCtx != null) return
        appCtx = c.applicationContext
        tts = TextToSpeech(c.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.UK
                ttsReady = true
            }
        }
    }

    private fun speak(text: String) {
        val c = appCtx ?: return
        if (!Prefs.voice(c) || !ttsReady) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav")
    }

    // ---------------- network ----------------
    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 10000
        c.readTimeout = 15000
        return try {
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    suspend fun search(q: String, near: Location?): List<Place> = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(q, "UTF-8")
        var url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=7&countrycodes=bd&q=$enc"
        if (near != null) {
            val la = near.latitude
            val lo = near.longitude
            url += "&viewbox=${lo - 0.4},${la + 0.4},${lo + 0.4},${la - 0.4}"
        }
        val a = JSONArray(get(url))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val full = o.optString("display_name")
            val name = o.optString("name").ifBlank { full.substringBefore(",") }
            Place(name, full, o.getString("lat").toDouble(), o.getString("lon").toDouble())
        }
    }

    private fun parseRoutes(json: String): List<Route> {
        val o = JSONObject(json)
        val arr = o.optJSONArray("routes") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val r = arr.getJSONObject(i)
            val coords = r.getJSONObject("geometry").getJSONArray("coordinates")
            val pts = (0 until coords.length()).map { j ->
                val c = coords.getJSONArray(j)
                doubleArrayOf(c.getDouble(0), c.getDouble(1))
            }
            val steps = mutableListOf<Step>()
            val legs = r.optJSONArray("legs")
            if (legs != null) {
                for (l in 0 until legs.length()) {
                    val st = legs.getJSONObject(l).optJSONArray("steps") ?: continue
                    for (s in 0 until st.length()) {
                        val so = st.getJSONObject(s)
                        val m = so.getJSONObject("maneuver")
                        val loc = m.getJSONArray("location")
                        steps += Step(
                            loc.getDouble(1), loc.getDouble(0), so.optDouble("distance", 0.0),
                            m.optString("type"), m.optString("modifier"), so.optString("name")
                        )
                    }
                }
            }
            Route(pts, r.optDouble("distance"), r.optDouble("duration"), steps)
        }
    }

    fun setDestination(p: Place, from: Location?) {
        dest = p
        routes = emptyList()
        active = null
        arrived = false
        error = null
        if (from == null) {
            error = "WAITING FOR GPS…"
            return
        }
        plan(from, p, keepActive = false)
    }

    private fun plan(from: Location, to: Place, keepActive: Boolean) {
        loading = true
        error = null
        scope.launch {
            try {
                val url = "https://router.project-osrm.org/route/v1/driving/" +
                    "${from.longitude},${from.latitude};${to.lon},${to.lat}" +
                    "?overview=full&geometries=geojson&steps=true&alternatives=true"
                val json = withContext(Dispatchers.IO) { get(url) }
                val list = parseRoutes(json)
                if (list.isEmpty()) {
                    error = "NO ROUTE FOUND"
                } else {
                    routes = list
                    if (keepActive) {
                        active = selected
                        stepIdx = 0
                        spoken = 0
                    }
                }
            } catch (e: Exception) {
                error = "NO INTERNET · ROUTE NOT LOADED"
            } finally {
                loading = false
            }
        }
    }

    fun retry(from: Location?) {
        val d = dest ?: return
        if (from != null) plan(from, d, keepActive = active != null)
    }

    fun start() {
        val r = selected ?: return
        active = r
        stepIdx = 0
        spoken = 0
        offCount = 0
        arrived = false
        speak("Let's ride. ${phrase(r.steps.getOrNull(1))}")
    }

    fun clear() {
        dest = null
        routes = emptyList()
        active = null
        error = null
        arrived = false
    }

    // ---------------- guidance ----------------
    fun turnText(s: Step?): String {
        if (s == null) return "CONTINUE"
        val m = s.modifier.replace("_", " ").uppercase(Locale.US)
        return when (s.type) {
            "arrive" -> "ARRIVE"
            "depart" -> "HEAD OUT"
            "roundabout", "rotary" -> "ROUNDABOUT"
            "fork" -> "KEEP $m"
            "merge" -> "MERGE $m"
            "on ramp" -> "TAKE RAMP $m"
            "off ramp" -> "EXIT $m"
            "end of road", "turn", "new name", "continue" ->
                when {
                    m == "STRAIGHT" || m.isBlank() -> "CONTINUE"
                    m == "UTURN" -> "U-TURN"
                    else -> "TURN $m"
                }
            else -> if (m.isBlank()) "CONTINUE" else "TURN $m"
        }
    }

    private fun phrase(s: Step?): String {
        if (s == null) return ""
        if (s.type == "arrive") return "You will arrive at your destination."
        val t = turnText(s).lowercase(Locale.UK).replaceFirstChar { it.titlecase(Locale.UK) }
        return if (s.road.isNotBlank()) "$t onto ${s.road}." else "$t."
    }

    fun onLocation(loc: Location) {
        val r = active ?: return
        val next = r.steps.getOrNull(stepIdx + 1)
        if (next == null) {
            finish()
            return
        }
        val d = meters(loc.latitude, loc.longitude, next.lat, next.lon)
        distToNext = d
        if (d < 25) {
            if (next.type == "arrive") {
                speak("You have arrived.")
                finish()
                return
            }
            stepIdx++
            spoken = 0
        }
        var rem = distToNext
        for (j in stepIdx + 1 until r.steps.size) rem += r.steps[j].distM
        remainingM = rem
        val avg = r.distM / max(r.durS, 1.0)
        remainingS = rem / max(avg, 1.0)

        if (spoken == 0 && d in 90.0..320.0) {
            speak("In ${(d / 50).toInt() * 50} metres, ${phrase(nextStep)}")
            spoken = 1
        } else if (spoken <= 1 && d < 60) {
            speak(phrase(nextStep))
            spoken = 2
        }

        val off = distanceToLine(loc.latitude, loc.longitude, r.points)
        offCount = if (off > 60) offCount + 1 else 0
        val now = System.currentTimeMillis()
        if (offCount >= 4 && !loading && now - lastReroute > 15000) {
            lastReroute = now
            offCount = 0
            speak("Rerouting.")
            dest?.let { plan(loc, it, keepActive = true) }
        }
    }

    private fun finish() {
        active = null
        arrived = true
        routes = emptyList()
    }

    // ---------------- maths ----------------
    fun meters(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val k = 111_320.0
        val dx = (lo2 - lo1) * k * cos(Math.toRadians((la1 + la2) / 2))
        val dy = (la2 - la1) * k
        return sqrt(dx * dx + dy * dy)
    }

    private fun distanceToLine(lat: Double, lon: Double, pts: List<DoubleArray>): Double {
        if (pts.size < 2) return 0.0
        val k = 111_320.0
        val kx = k * cos(Math.toRadians(lat))
        var best = Double.MAX_VALUE
        for (i in 0 until pts.size - 1) {
            val ax = (pts[i][0] - lon) * kx
            val ay = (pts[i][1] - lat) * k
            val bx = (pts[i + 1][0] - lon) * kx
            val by = (pts[i + 1][1] - lat) * k
            val dx = bx - ax
            val dy = by - ay
            val len = dx * dx + dy * dy
            val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
            val px = ax + t * dx
            val py = ay + t * dy
            val d = sqrt(px * px + py * py)
            if (d < best) best = d
        }
        return best
    }

    fun routeGeoJson(r: Route?): String {
        if (r == null || r.points.size < 2) return """{"type":"FeatureCollection","features":[]}"""
        val coords = r.points.joinToString(",") { "[${it[0]},${it[1]}]" }
        return """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[$coords]}}"""
    }

    fun pointGeoJson(p: Place?): String {
        if (p == null) return """{"type":"FeatureCollection","features":[]}"""
        return """{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[${p.lon},${p.lat}]}}"""
    }
}
