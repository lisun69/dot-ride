package com.abidur.dotride

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max

/** GPS speed, heading, lean angle and ride stats. */
object Tracker : LocationListener, SensorEventListener {
    var location by mutableStateOf<Location?>(null)
    var speedKmh by mutableFloatStateOf(0f)
    var heading by mutableFloatStateOf(0f)
    var lean by mutableFloatStateOf(0f)
    var accG by mutableFloatStateOf(0f)
    var altitude by mutableDoubleStateOf(0.0)
    var gpsFix by mutableStateOf(false)

    var riding by mutableStateOf(false)
    var rideStart by mutableLongStateOf(0L)
    var tripM by mutableDoubleStateOf(0.0)
    var movingMs by mutableLongStateOf(0L)
    var maxKmh by mutableFloatStateOf(0f)
    var maxL by mutableFloatStateOf(0f)
    var maxR by mutableFloatStateOf(0f)
    var best060 by mutableFloatStateOf(0f)

    var leanZero = 0f
    var leanFlip = false
    var rawLean = 0f
        private set

    private var started = false
    private var wm: WindowManager? = null
    private var lastLoc: Location? = null
    private var lastMs = 0f
    private var armed = true
    private var launchAt = 0L
    private val rot = FloatArray(9)

    @SuppressLint("MissingPermission")
    fun start(c: Context) {
        if (started) return
        val ctx = c.applicationContext
        if (ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        started = true
        leanZero = Prefs.leanZero(ctx)
        leanFlip = Prefs.leanFlip(ctx)
        wm = ctx.getSystemService(WindowManager::class.java)
        val lm = ctx.getSystemService(LocationManager::class.java)
        try {
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { location = it }
            lm?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
        } catch (e: Exception) {
            started = false
        }
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor != null) sm?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    // ---------------- GPS ----------------
    override fun onLocationChanged(loc: Location) {
        val prev = lastLoc
        location = loc
        gpsFix = loc.accuracy < 30f
        altitude = loc.altitude
        val kmhRaw = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
        val kmh = if (kmhRaw < 2f) 0f else kmhRaw
        speedKmh = kmh
        if (loc.hasBearing() && kmh > 4f) heading = loc.bearing

        val dt = if (prev != null) (loc.time - prev.time) / 1000f else 0f
        if (dt in 0.2f..5f) {
            val a = ((kmh / 3.6f) - lastMs) / dt
            accG = accG * 0.6f + (a / 9.81f) * 0.4f
        }
        lastMs = kmh / 3.6f

        if (riding) {
            if (prev != null && loc.accuracy < 35f && kmh > 2f) {
                val d = prev.distanceTo(loc)
                if (d < 250f) tripM += d
                if (dt in 0f..10f) movingMs += (dt * 1000).toLong()
            }
            maxKmh = max(maxKmh, kmh)
            // 0-60 km/h timer
            if (kmh < 3f) {
                armed = true
                launchAt = 0L
            } else if (armed && launchAt == 0L) {
                launchAt = loc.time
            }
            if (armed && launchAt > 0 && kmh >= 60f) {
                val t = (loc.time - launchAt) / 1000f
                if (t in 1f..20f && (best060 == 0f || t < best060)) best060 = t
                armed = false
            }
        }
        lastLoc = loc
        Nav.onLocation(loc)
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {
        gpsFix = false
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    // ---------------- Lean angle ----------------
    override fun onSensorChanged(event: SensorEvent) {
        @Suppress("DEPRECATION")
        val r = wm?.defaultDisplay?.rotation ?: Surface.ROTATION_90
        // screen "right" and "up" directions in device coordinates
        val right: FloatArray
        val up: FloatArray
        when (r) {
            Surface.ROTATION_90 -> { right = floatArrayOf(0f, -1f, 0f); up = floatArrayOf(1f, 0f, 0f) }
            Surface.ROTATION_180 -> { right = floatArrayOf(-1f, 0f, 0f); up = floatArrayOf(0f, -1f, 0f) }
            Surface.ROTATION_270 -> { right = floatArrayOf(0f, 1f, 0f); up = floatArrayOf(-1f, 0f, 0f) }
            else -> { right = floatArrayOf(1f, 0f, 0f); up = floatArrayOf(0f, 1f, 0f) }
        }
        val vert: FloatArray = when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rot, event.values)
                floatArrayOf(rot[6], rot[7], rot[8]) // world "up" in device coordinates
            }
            else -> floatArrayOf(event.values[0], event.values[1], event.values[2])
        }
        val rz = vert[0] * right[0] + vert[1] * right[1] + vert[2] * right[2]
        val uz = vert[0] * up[0] + vert[1] * up[1] + vert[2] * up[2]
        if (abs(rz) + abs(uz) < 0.05f) return
        val angle = Math.toDegrees(atan2(rz.toDouble(), uz.toDouble())).toFloat()
        rawLean = rawLean * 0.7f + angle * 0.3f
        var l = (rawLean - leanZero) * (if (leanFlip) -1f else 1f)
        l = l.coerceIn(-70f, 70f)
        lean = l
        if (riding && speedKmh > 10f) {
            if (l > maxR) maxR = l
            if (-l > maxL) maxL = -l
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // ---------------- Ride ----------------
    fun startRide(c: Context) {
        tripM = 0.0
        movingMs = 0L
        maxKmh = 0f
        maxL = 0f
        maxR = 0f
        best060 = 0f
        armed = true
        launchAt = 0L
        rideStart = System.currentTimeMillis()
        riding = true
        runCatching { ContextCompat.startForegroundService(c, Intent(c, RideService::class.java)) }
    }

    fun stopRide(c: Context): Ride? {
        if (!riding) return null
        riding = false
        runCatching { c.stopService(Intent(c, RideService::class.java)) }
        val ride = Ride(
            rideStart, System.currentTimeMillis() - rideStart, movingMs, tripM / 1000.0,
            maxKmh, maxL, maxR, best060
        )
        if (tripM > 50) Prefs.addRide(c, ride)
        return ride
    }

    fun setStraight(c: Context) {
        leanZero = rawLean
        Prefs.setLeanZero(c, rawLean)
    }
}
