package com.abidur.dotride

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Ride(
    val start: Long,
    val durMs: Long,
    val movingMs: Long,
    val km: Double,
    val maxKmh: Float,
    val maxL: Float,
    val maxR: Float,
    val best060: Float
) {
    val avgKmh: Double get() = if (movingMs > 0) km / (movingMs / 3_600_000.0) else 0.0
}

object Prefs {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("dot_ride", Context.MODE_PRIVATE)

    fun name(c: Context): String = p(c).getString("name", "") ?: ""
    fun bike(c: Context): String = p(c).getString("bike", "") ?: ""
    fun isSetup(c: Context) = name(c).isNotBlank()
    fun setRider(c: Context, name: String, bike: String) =
        p(c).edit().putString("name", name.trim()).putString("bike", bike.trim()).apply()

    fun theme(c: Context): RideTheme = RideTheme.values().getOrElse(p(c).getInt("theme", 0)) { RideTheme.NOTHING }
    fun setTheme(c: Context, t: RideTheme) = p(c).edit().putInt("theme", t.ordinal).apply()

    fun leanZero(c: Context) = p(c).getFloat("leanZero", 0f)
    fun setLeanZero(c: Context, v: Float) = p(c).edit().putFloat("leanZero", v).apply()
    fun leanFlip(c: Context) = p(c).getBoolean("leanFlip", false)
    fun setLeanFlip(c: Context, v: Boolean) = p(c).edit().putBoolean("leanFlip", v).apply()

    fun voice(c: Context) = p(c).getBoolean("voice", true)
    fun setVoice(c: Context, v: Boolean) = p(c).edit().putBoolean("voice", v).apply()

    fun rides(c: Context): List<Ride> = try {
        val a = JSONArray(p(c).getString("rides", "[]") ?: "[]")
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Ride(
                o.getLong("start"), o.getLong("dur"), o.optLong("moving"), o.getDouble("km"),
                o.optDouble("max").toFloat(), o.optDouble("l").toFloat(), o.optDouble("r").toFloat(),
                o.optDouble("b060", 0.0).toFloat()
            )
        }.sortedByDescending { it.start }
    } catch (e: Exception) {
        emptyList()
    }

    fun addRide(c: Context, r: Ride) {
        val list = (listOf(r) + rides(c)).take(200)
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("start", it.start).put("dur", it.durMs).put("moving", it.movingMs).put("km", it.km)
                    .put("max", it.maxKmh.toDouble()).put("l", it.maxL.toDouble()).put("r", it.maxR.toDouble())
                    .put("b060", it.best060.toDouble())
            )
        }
        p(c).edit().putString("rides", a.toString()).apply()
    }

    fun clearRides(c: Context) = p(c).edit().remove("rides").apply()
}

object Fmt {
    fun clock(t: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))
    fun date(t: Long): String = SimpleDateFormat("dd MMM · HH:mm", Locale.US).format(Date(t)).uppercase(Locale.US)

    fun hms(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    fun km(m: Double): String = String.format(Locale.US, "%.1f KM", m / 1000.0)

    fun dist(m: Double): String = when {
        m >= 1000 -> String.format(Locale.US, "%.1f km", m / 1000.0)
        m >= 100 -> "${(m / 10).toInt() * 10} m"
        else -> "${m.toInt()} m"
    }

    fun mins(s: Double): String {
        val m = (s / 60).toInt().coerceAtLeast(1)
        return if (m >= 60) "${m / 60} H ${m % 60} MIN" else "$m MIN"
    }

    fun lean(v: Float): String = if (v >= 0) "R${v.toInt()}°" else "L${(-v).toInt()}°"

    fun cardinal(b: Float): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return dirs[(((b % 360) + 360) % 360 / 45f + 0.5f).toInt() % 8]
    }
}
