package com.navigator.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.navigator.app.analytics.GpxParser
import com.navigator.app.analytics.RideEventDetector
import com.navigator.app.analytics.RideSeriesBuilder
import com.navigator.app.location.RouteRecorder
import com.navigator.app.ui.components.Eyebrow
import com.navigator.app.ui.components.ScreenHeader
import com.navigator.app.ui.components.pressFeedback
import com.navigator.app.ui.theme.Barlow
import com.navigator.app.ui.theme.BarlowCondensed
import com.navigator.app.ui.theme.JetBrainsMono
import com.navigator.app.ui.theme.Ktm
import com.navigator.app.ui.theme.NavIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max

/* ------------------------------------------------------------------------- */
/* Ride data model + GPX post-processing                                      */
/* ------------------------------------------------------------------------- */

private data class RidePoint(
    val lat: Double,
    val lon: Double,
    val timeMs: Long,
    val speedKmh: Float,
    val engineOn: Boolean?, // null = ride recorded without vibration detection
)

private data class RideStop(
    val startMs: Long,
    val durationMs: Long,
    /** true = classified as traffic (engine kept running / short mid-ride halt). */
    val traffic: Boolean,
    val label: String,
)

private data class RideData(
    val points: List<RidePoint>,
    val trafficRanges: List<RideEventDetector.TrafficRange>,
    val distanceKm: Double,
    val totalMs: Long,
    val movingMs: Long,
    val maxKmh: Float,
    val avgMovingKmh: Float,
    val stops: List<RideStop>,
    val trafficMs: Long,
)

/** Speed→color buckets, as specified from the field: fast red, 50-60 band green, cruising blue, crawling black. */
private fun speedColor(kmh: Float): Color = when {
    kmh >= 75f -> Color(0xFFFF4B3A) // high speed - red
    kmh >= 45f -> Color(0xFF39D98A) // the 50-60 sweet spot - green
    kmh >= 5f -> Color(0xFF4B9BFF)  // easy riding - blue
    else -> Color(0xFF15181C)       // stationary/crawl - near-black
}

/** Stationary threshold + how long a halt must last before it counts as a stop. */
private const val STOP_KMH = 3f
private const val STOP_MIN_MS = 45_000L
/** Unknown-engine fallback: mid-ride halts up to this long are "likely traffic". */
private const val UNKNOWN_TRAFFIC_MAX_MS = 3 * 60_000L

/**
 * One recorded ride, post-processed into stop segments with a traffic verdict.
 * The numbers come from the same [RideSeriesBuilder] the analytics screen uses,
 * so the two can't disagree about a ride.
 *
 * Traffic logic: a stop with the ENGINE RUNNING is the rider waiting in
 * traffic (that's the only reason you sit still with the engine on); a stop
 * with the engine OFF is intentional - fuel, chai, done - and is ignored.
 * Rides recorded before vibration calibration have no engine trace, so there
 * the length decides: short mid-ride halts read as "likely traffic", long
 * ones as breaks.
 */
private fun parseRide(file: File): RideData? {
    val series = RideSeriesBuilder.build(GpxParser.parse(file)) ?: return null
    val points = series.points.mapIndexed { i, p ->
        RidePoint(p.lat, p.lon, p.timeMs, series.speedKmh[i], p.engineOn)
    }

    // Stop segmentation + classification.
    val stops = ArrayList<RideStop>()
    var stopStart = -1
    val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    fun closeStop(endIdx: Int) {
        if (stopStart < 0) return
        val startIdx = stopStart; stopStart = -1
        val durMs = points[minOf(endIdx + 1, points.size - 1)].timeMs - points[startIdx].timeMs
        if (durMs < STOP_MIN_MS) return
        val slice = points.subList(startIdx, endIdx + 1)
        val engineSamples = slice.mapNotNull { it.engineOn }
        val nearRideEdge = startIdx < 3 || endIdx > points.size - 4
        val (traffic, label) = when {
            engineSamples.isNotEmpty() && engineSamples.count { it } * 2 >= engineSamples.size ->
                true to "Traffic — engine kept running"
            engineSamples.isNotEmpty() ->
                false to "Stop — engine off"
            nearRideEdge ->
                false to "Ride start/end"
            durMs <= UNKNOWN_TRAFFIC_MAX_MS ->
                true to "Likely traffic — short mid-ride halt"
            else ->
                false to "Break — long halt"
        }
        stops.add(RideStop(points[startIdx].timeMs, durMs, traffic,
            "${timeFmt.format(points[startIdx].timeMs)} · ${durMs / 60_000}m ${(durMs / 1000) % 60}s · $label"))
    }
    for (i in points.indices) {
        if (points[i].speedKmh < STOP_KMH) {
            if (stopStart < 0) stopStart = i
        } else if (stopStart >= 0) closeStop(i - 1)
    }
    closeStop(points.size - 1)

    return RideData(
        points = points,
        trafficRanges = RideEventDetector.trafficRanges(series),
        distanceKm = series.distanceKm,
        totalMs = series.durationMs,
        movingMs = series.movingMs,
        maxKmh = series.maxKmh,
        avgMovingKmh = series.avgMovingKmh,
        stops = stops,
        trafficMs = stops.filter { it.traffic }.sumOf { it.durationMs },
    )
}

/* ------------------------------------------------------------------------- */
/* Screens                                                                    */
/* ------------------------------------------------------------------------- */

/** Ride list → tap → post-processed detail (speed-colored track, speed graph, stops). */
@Composable
fun RidesScreen(
    onBack: () -> Unit,
    initialFile: File? = null,
    onOpenAnalytics: (File) -> Unit = {},
    onOpenHeatmap: () -> Unit = {},
) {
    val context = LocalContext.current
    // Keyed on initialFile: a GPX opened from another app while this screen is
    // already up (singleTask onNewIntent) swaps the detail view to the new file.
    var selected by remember(initialFile) { mutableStateOf(initialFile) }
    var refreshKey by remember { mutableStateOf(0) }
    val recording by RouteRecorder.active.collectAsState()
    val files = remember(initialFile, refreshKey, recording?.fileName) { RouteRecorder.listRoutes(context) }

    androidx.activity.compose.BackHandler(enabled = selected != null) { selected = null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ktm.Screen)
            .systemBarsPadding()
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        ScreenHeader(
            title = if (selected == null) "Rides" else selected!!.nameWithoutExtension.removePrefix("route_"),
            onBack = { if (selected != null) selected = null else onBack() },
        ) {
            if (selected == null && files.isNotEmpty()) {
                // Count and total size: the two things that tell a rider whether
                // it is time to back up and clear some out.
                val totalKb = files.sumOf { it.length() } / 1024.0
                Text(
                    "${files.size} recorded · " +
                        if (totalKb >= 1024) "%.1f MB".format(totalKb / 1024) else "%.0f KB".format(totalKb),
                    color = Ktm.Dim, fontFamily = JetBrainsMono, fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        val sel = selected
        if (sel == null) {
            RecordRideButton(onStopped = { refreshKey++ })
            Spacer(Modifier.height(10.dp))
            if (files.isNotEmpty()) {
                com.navigator.app.ui.components.KtmOutlineButton("TRAFFIC HEATMAP — ALL RIDES") { onOpenHeatmap() }
                Spacer(Modifier.height(10.dp))
            }
            RideList(files) { selected = it }
        } else RideDetail(
            sel, onOpenAnalytics,
            isRecording = recording?.fileName == sel.name,
            onDelete = {
                com.navigator.app.analytics.ImuLog.sidecarFor(sel).delete()
                sel.delete()
                selected = null
                refreshKey++
            },
        )
    }
}

/**
 * Start/stop a ride by hand. Solid accent when idle; red with a live timer
 * while recording (whether it was started here or by auto-record), so the
 * rider can always see - and end - what's being logged.
 */
@Composable
private fun RecordRideButton(onStopped: () -> Unit) {
    val context = LocalContext.current
    val active by RouteRecorder.active.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        while (active != null) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }
    val rec = active
    val shape = RoundedCornerShape(3.dp)
    Row(
        modifier = Modifier.pressFeedback(pressedScale = 0.975f) {
                if (rec != null) {
                    com.navigator.app.ble.BccuConnectionService.stopRecordingIfRunning()
                    onStopped()
                } else {
                    when (com.navigator.app.ble.BccuConnectionService.startManualRecordingIfRunning()) {
                        true -> onStopped() // refresh: the new track shows in the list
                        false -> android.widget.Toast.makeText(
                            context, "Allow location access to record rides", android.widget.Toast.LENGTH_LONG
                        ).show()
                        null -> android.widget.Toast.makeText(
                            context, "Pair your bike first - recording runs in the connection service",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .fillMaxWidth()
            .clip(shape)
            .background(if (rec == null) Ktm.Orange else Ktm.Danger)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (rec == null) Ktm.OnAccent else Color.White
        Box(
            Modifier
                .size(14.dp)
                .clip(if (rec == null) CircleShape else RoundedCornerShape(2.dp))
                .background(fg)
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                if (rec == null) "RECORD RIDE" else "STOP RECORDING",
                color = fg, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic, fontSize = 18.sp, letterSpacing = 0.4.sp,
            )
            Text(
                if (rec == null) "Logs GPS now, bike connected or not"
                else (if (rec.manual) "Started by you" else "Auto-recording") + " · tap to stop",
                color = fg.copy(alpha = 0.8f), fontFamily = JetBrainsMono, fontSize = 11.sp,
            )
        }
        if (rec != null) {
            val secs = ((now - rec.startedMs) / 1000).coerceAtLeast(0)
            Text(
                if (secs >= 3600) "%d:%02d:%02d".format(secs / 3600, secs / 60 % 60, secs % 60)
                else "%02d:%02d".format(secs / 60, secs % 60),
                color = fg, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 16.sp,
            )
        }
    }
}

@Composable
private fun RideList(files: List<File>, onOpen: (File) -> Unit) {
    if (files.isEmpty()) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No rides recorded yet.", color = Ktm.TextSecondary, fontFamily = Barlow, fontSize = 15.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "Tap Record ride to start one now, or turn on\n\"Auto-record rides\" in Settings → Recording.",
                color = Ktm.Dim, fontFamily = Barlow, fontSize = 13.sp, lineHeight = 18.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        return
    }
    val nameFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    val displayFmt = SimpleDateFormat("EEE d MMM · HH:mm", Locale.US)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(files.size, key = { files[it].name }) { i ->
            val f = files[i]
            val stamp = runCatching { nameFmt.parse(f.nameWithoutExtension.removePrefix("route_"))?.let(displayFmt::format) }
                .getOrNull() ?: f.nameWithoutExtension
            Row(
                modifier = Modifier.pressFeedback(pressedScale = 0.98f) { onOpen(f) }
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Ktm.RadiusRow))
                    .background(Ktm.Surface)
                    .border(1.dp, Ktm.Border, RoundedCornerShape(Ktm.RadiusRow))
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NavIcons.Wave, contentDescription = null, tint = Ktm.Orange, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(stamp, color = Ktm.White, fontFamily = Barlow,
                        fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text("%.0f KB".format(f.length() / 1024.0), color = Ktm.Muted,
                        fontFamily = JetBrainsMono, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
                }
                Icon(NavIcons.ChevronRight, contentDescription = null, tint = Ktm.Dim,
                    modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun RideDetail(
    file: File,
    onOpenAnalytics: (File) -> Unit,
    isRecording: Boolean,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var ride by remember(file) { mutableStateOf<RideData?>(null) }
    var parseFailed by remember(file) { mutableStateOf(false) }
    LaunchedEffect(file) {
        val parsed = withContext(Dispatchers.Default) { parseRide(file) }
        if (parsed == null) parseFailed = true else ride = parsed
    }

    val r = ride
    if (parseFailed) {
        Column {
            Text("Couldn't read this ride (not enough GPS points).",
                color = Ktm.TextSecondary, fontFamily = Barlow, fontSize = 14.sp,
                modifier = Modifier.padding(top = 30.dp, bottom = 16.dp))
            if (!isRecording) DeleteRide(file, onDelete)
        }
        return
    }
    if (r == null) {
        Text("Crunching the ride…", color = Ktm.Dim, fontFamily = Barlow, fontSize = 14.sp,
            modifier = Modifier.padding(top = 30.dp))
        return
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Stat strip.
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("DISTANCE", "%.1f".format(r.distanceKm), "km", Modifier.weight(1f))
            StatTile("MOVING", "%d:%02d".format(r.movingMs / 3_600_000, (r.movingMs / 60_000) % 60), "h:m", Modifier.weight(1f))
            StatTile("AVG", "%.0f".format(r.avgMovingKmh), "km/h", Modifier.weight(1f))
            StatTile("MAX", "%.0f".format(r.maxKmh), "km/h", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))

        // Track, colored by speed - real Google map (traffic on) when a key is
        // configured, the canvas sketch otherwise. Amber = detected crawl.
        Eyebrow("Track — colored by speed", color = Ktm.Dim, fontSize = 11, letterSpacing = 1.5)
        Spacer(Modifier.height(6.dp))
        val geo = remember(r) {
            com.navigator.app.ui.components.TrackGeo(
                lats = DoubleArray(r.points.size) { r.points[it].lat },
                lons = DoubleArray(r.points.size) { r.points[it].lon },
                speedsKmh = FloatArray(r.points.size) { r.points[it].speedKmh },
                trafficRanges = r.trafficRanges,
            )
        }
        com.navigator.app.ui.components.SpeedTrackMap(geo = geo)
        Spacer(Modifier.height(16.dp))

        // Speed graph.
        Eyebrow("Speed over time", color = Ktm.Dim, fontSize = 11, letterSpacing = 1.5)
        Spacer(Modifier.height(6.dp))
        SpeedGraph(r)
        Spacer(Modifier.height(16.dp))

        // Stops / traffic post-processing.
        Eyebrow(
            "Stops — ${r.stops.count { it.traffic }} traffic · ${r.trafficMs / 60_000} min lost",
            color = Ktm.Dim, fontSize = 11, letterSpacing = 1.5,
        )
        Spacer(Modifier.height(6.dp))
        if (r.stops.isEmpty()) {
            Text("Non-stop ride — nice.", color = Ktm.TextSecondary, fontFamily = Barlow, fontSize = 13.sp)
        }
        r.stops.forEach { stop ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Ktm.Surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(9.dp).clip(CircleShape)
                        .background(if (stop.traffic) Color(0xFFFFB020) else Ktm.Dim)
                )
                Text(stop.label, color = Ktm.TextSecondary, fontFamily = Barlow, fontSize = 12.5.sp,
                    modifier = Modifier.padding(start = 10.dp))
            }
        }
        Spacer(Modifier.height(16.dp))

        // Full analytics: map + charts + scrub + fuel estimate.
        com.navigator.app.ui.components.KtmPrimaryButton("RIDE ANALYTICS") { onOpenAnalytics(file) }
        Spacer(Modifier.height(10.dp))

        // Share this ride's raw GPX.
        com.navigator.app.ui.components.KtmOutlineButton("Share GPX") {
            runCatching {
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context, "${com.navigator.app.BuildConfig.APPLICATION_ID}.fileprovider", file
                )
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("application/gpx+xml")
                    .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(android.content.Intent.createChooser(intent, "Share ride"))
            }
        }
        Spacer(Modifier.height(10.dp))

        if (isRecording) {
            Text("Still being recorded. Stop the recording to delete it.",
                color = Ktm.Dim, fontFamily = Barlow, fontSize = 13.sp)
        } else {
            DeleteRide(file, onDelete)
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun DeleteRide(file: File, onDelete: () -> Unit) {
    var confirmDelete by remember(file) { mutableStateOf(false) }
    com.navigator.app.ui.components.KtmOutlineButton("Delete ride") { confirmDelete = true }
    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this ride?", color = Ktm.White, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold) },
            text = { Text("This removes the GPX (and its sensor data) permanently. It also stops contributing to the traffic heatmap.", color = Ktm.TextSecondary, fontFamily = Barlow) },
            confirmButton = {
                Text(
                    "DELETE", color = Ktm.Danger, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { confirmDelete = false; onDelete() }.padding(10.dp),
                )
            },
            dismissButton = {
                Text(
                    "CANCEL", color = Ktm.Dim, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { confirmDelete = false }.padding(10.dp),
                )
            },
            containerColor = Ktm.Surface,
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Ktm.Surface)
            .border(1.dp, Ktm.Border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(label, color = Ktm.Dim2, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold,
            fontSize = 10.sp, letterSpacing = 1.2.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = Ktm.White, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text(" $unit", color = Ktm.Dim, fontFamily = Barlow, fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

/** Speed-vs-time line, stroked per segment in the same speed colors, with traffic bands shaded. */
@Composable
private fun SpeedGraph(r: RideData) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(Ktm.RadiusCard))
            .background(Ktm.ScreenDeep)
            .border(1.dp, Ktm.Bezel, RoundedCornerShape(Ktm.RadiusCard)),
    ) {
        val pts = r.points
        val t0 = pts.first().timeMs
        val span = max(1L, pts.last().timeMs - t0).toFloat()
        val vMax = max(60f, r.maxKmh * 1.1f)
        val padX = 8f; val padTop = 10f; val padBottom = 6f
        val w = size.width - 2 * padX
        val h = size.height - padTop - padBottom
        fun x(ms: Long) = padX + w * ((ms - t0) / span)
        fun y(kmh: Float) = padTop + h * (1f - (kmh / vMax).coerceIn(0f, 1f))

        // Traffic bands behind the curve.
        r.stops.filter { it.traffic }.forEach { s ->
            drawRect(
                Color(0x33FFB020),
                topLeft = Offset(x(s.startMs), padTop),
                size = androidx.compose.ui.geometry.Size(max(3f, x(s.startMs + s.durationMs) - x(s.startMs)), h),
            )
        }
        // Reference gridline at the 50-60 green band edges.
        listOf(45f, 75f).forEach { v ->
            drawLine(Color(0x22FFFFFF), Offset(padX, y(v)), Offset(padX + w, y(v)), strokeWidth = 1f)
        }
        for (i in 1 until pts.size) {
            drawLine(
                speedColor(pts[i].speedKmh).let { if (pts[i].speedKmh < 5f) Color(0xFF474C55) else it },
                Offset(x(pts[i - 1].timeMs), y(pts[i - 1].speedKmh)),
                Offset(x(pts[i].timeMs), y(pts[i].speedKmh)),
                strokeWidth = 2.5f,
            )
        }
    }
}
