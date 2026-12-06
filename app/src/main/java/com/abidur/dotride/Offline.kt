package com.abidur.dotride

import android.content.Context
import android.graphics.PointF
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** Area on screen to download. */
class Area(val north: Double, val south: Double, val east: Double, val west: Double) {
    fun bounds(): LatLngBounds = LatLngBounds.Builder()
        .include(LatLng(north, west))
        .include(LatLng(south, east))
        .build()
}

object Offline {
    const val MIN_ZOOM = 10

    fun visibleArea(m: MapLibreMap, wPx: Int, hPx: Int): Area {
        val a = m.projection.fromScreenLocation(PointF(0f, 0f))
        val b = m.projection.fromScreenLocation(PointF(wPx.toFloat(), 0f))
        val c = m.projection.fromScreenLocation(PointF(0f, hPx.toFloat()))
        val d = m.projection.fromScreenLocation(PointF(wPx.toFloat(), hPx.toFloat()))
        val lats = listOf(a.latitude, b.latitude, c.latitude, d.latitude)
        val lons = listOf(a.longitude, b.longitude, c.longitude, d.longitude)
        return Area(lats.max(), lats.min(), lons.max(), lons.min())
    }

    private fun tx(lon: Double, z: Int) = floor((lon + 180) / 360 * (1 shl z)).toLong()
    private fun ty(lat: Double, z: Int): Long {
        val r = Math.toRadians(lat)
        return floor((1 - ln(tan(r) + 1 / Math.cos(r)) / PI) / 2 * (1 shl z)).toLong()
    }

    fun tiles(a: Area, maxZ: Int): Long {
        var n = 0L
        for (z in MIN_ZOOM..maxZ) {
            n += (tx(a.east, z) - tx(a.west, z) + 1) * (ty(a.south, z) - ty(a.north, z) + 1)
        }
        return n
    }

    /** Highest detail that stays under the free tile limit. 0 = area too big. */
    fun bestZoom(a: Area): Int {
        for (z in 16 downTo 13) if (tiles(a, z) <= 5500) return z
        return 0
    }

    fun download(c: Context, a: Area, maxZ: Int, name: String, onProgress: (Float) -> Unit, onDone: () -> Unit, onError: (String) -> Unit) {
        val def = OfflineTilePyramidRegionDefinition(
            MapState.styleUrl, a.bounds(), MIN_ZOOM.toDouble(), maxZ.toDouble(), c.resources.displayMetrics.density
        )
        val meta = JSONObject().put("name", name).toString().toByteArray()
        OfflineManager.getInstance(c).createOfflineRegion(def, meta, object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) {
                offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) {
                        val req = status.requiredResourceCount
                        if (req > 0) onProgress(status.completedResourceCount.toFloat() / req.toFloat())
                        if (status.isComplete) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            onDone()
                        }
                    }

                    override fun onError(error: OfflineRegionError) {
                        onError(error.message)
                    }

                    override fun mapboxTileCountLimitExceeded(limit: Long) {
                        offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                        onError("AREA TOO BIG · ZOOM IN")
                    }
                })
                offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
            }

            override fun onError(error: String) {
                onError(error)
            }
        })
    }

    fun list(c: Context, onList: (List<Pair<String, OfflineRegion>>) -> Unit) {
        OfflineManager.getInstance(c).listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                onList((offlineRegions ?: emptyArray()).map { r ->
                    val n = runCatching { JSONObject(String(r.metadata)).optString("name", "AREA") }.getOrDefault("AREA")
                    n to r
                })
            }

            override fun onError(error: String) {
                onList(emptyList())
            }
        })
    }

    fun delete(r: OfflineRegion, onDone: () -> Unit) {
        r.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() = onDone()
            override fun onError(error: String) = onDone()
        })
    }
}

@Composable
fun OfflineDialog(area: Area, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val zoom = remember { Offline.bestZoom(area) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var done by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val defaultName = remember { "AREA " + SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date()).uppercase(Locale.US) }

    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(remember { MutableInteractionSource() }, null) { if (progress < 0f || done || err != null) onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.width(380.dp).clip(RoundedCornerShape(22.dp)).background(NCard).border(1.dp, NLine, RoundedCornerShape(22.dp))
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RedDot()
                Spacer(Modifier.width(8.dp))
                NText("SAVE MAP OFFLINE", 13.sp, spacing = 2.sp)
            }
            Spacer(Modifier.height(10.dp))
            if (zoom == 0) {
                NText("This area is too big. Zoom the map in (city size or smaller) and try again.", 11.sp, NGrey, maxLines = 3)
                Spacer(Modifier.height(14.dp))
                NButton("OK", filled = true, modifier = Modifier.fillMaxWidth()) { onClose() }
            } else {
            NText("Saves the map area you can see now, so the map works without internet.", 11.sp, NGrey, maxLines = 3)
            Spacer(Modifier.height(6.dp))
            NLabel("DETAIL LEVEL $zoom · ABOUT ${Offline.tiles(area, zoom)} TILES")
            Spacer(Modifier.height(14.dp))
            when {
                err != null -> NText(err ?: "", 11.sp, NRed, maxLines = 2)
                done -> NText("SAVED ✓  $defaultName", 12.sp, NWhite)
                progress >= 0f -> {
                    NText("DOWNLOADING ${(progress * 100).toInt()}%", 11.sp)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(NLine)) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(6.dp).background(NRed))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NButton(if (done || err != null) "Close" else "Cancel", modifier = Modifier.weight(1f)) { onClose() }
                if (progress < 0f && !done) {
                    NButton("Download", filled = true, modifier = Modifier.weight(1f)) {
                        progress = 0f
                        Offline.download(ctx, area, zoom, defaultName,
                            onProgress = { progress = it },
                            onDone = { done = true },
                            onError = { err = it })
                    }
                }
            }
            }
        }
    }
}
