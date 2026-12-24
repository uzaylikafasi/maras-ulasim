package com.uzaylikafasi.marasulasim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.uzaylikafasi.marasulasim.data.*
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

// Haritasız hafif sürüm: karo yok, seçili hatlar enlem/boylamdan düz bir izdüşümle çizilir.
// Şehir küçük olduğundan boylam, Maraş enlemindeki cos ile sıkıştırılır.
private val LON_SCALE = cos(Math.toRadians(37.58))
private const val MIN_SCALE = 2_000.0       // piksel / derece
private const val MAX_SCALE = 1_500_000.0
private const val HIT_DP = 24f

private class DrawnLine(val line: Line, val hex: String, val color: Color, val stops: List<Stop>, val vehicles: List<Vehicle>)
private val Stop.at get() = if (latitude != null && longitude != null) Coordinate(latitude, longitude) else null

private fun colorOf(hex: String) = Color(android.graphics.Color.parseColor(hex))

@Composable
fun TransportMap(snapshots: List<LineSnapshot>, focus: Stop?, favoritePlates: Set<String>, showVehicles: Boolean, locate: Pair<Long, Coordinate>?, modifier: Modifier = Modifier,
                 stopRangeMeters: Int = DEFAULT_STOP_RANGE_METERS, showAllStops: Boolean = true, dark: Boolean = false, appDark: Boolean = false,
                 follow: Pair<Coordinate, Stop>? = null, offline: Boolean = false, onStopClick: (Stop) -> Unit, onVehicleClick: (Line, Vehicle) -> Unit, onPlaceClick: (String, Coordinate) -> Unit, onError: (String?) -> Unit) {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (true) { kotlinx.coroutines.delay(5_000); tick = System.currentTimeMillis() }
    } }
    val codes = snapshots.map { it.line.code }.distinct()
    val lines = remember(snapshots, showVehicles, tick / 5_000, appDark) {
        snapshots.map { s ->
            val stops = runCatching { s.stops?.objectData?.requiredArray("lineStops")?.objects()?.map(::parseStop) }.getOrNull().orEmpty()
                .filter { it.at != null }
            val vehicles = if (!showVehicles) emptyList() else runCatching {
                s.vehicles?.takeUnless { it.isOld(java.time.Instant.ofEpochMilli(tick)) }?.arrayData?.let(::parseVehicles)
            }.getOrNull().orEmpty()
            lineColorFor(s.line.code, codes, appDark).let { DrawnLine(s.line, it, colorOf(it), stops, vehicles) }
        }
    }

    // Kamera: ekran ortasındaki nokta (cx = boylam * LON_SCALE, cy = enlem) ve piksel/derece ölçeği
    var size by remember { mutableStateOf(IntSize.Zero) }
    var cx by remember { mutableDoubleStateOf(36.877 * LON_SCALE) }
    var cy by remember { mutableDoubleStateOf(37.577) }
    var scale by remember { mutableDoubleStateOf(6_000.0) }
    var userAt by remember { mutableStateOf<Coordinate?>(null) }

    fun show(points: List<Coordinate>, maxScale: Double = 60_000.0) {
        if (points.isEmpty() || size == IntSize.Zero) return
        val xs = points.map { it.longitude * LON_SCALE }; val ys = points.map { it.latitude }
        cx = (xs.min() + xs.max()) / 2; cy = (ys.min() + ys.max()) / 2
        val w = max(xs.max() - xs.min(), 1e-4); val h = max(ys.max() - ys.min(), 1e-4)
        scale = min(min(size.width * 0.8 / w, size.height * 0.6 / h), maxScale).coerceIn(MIN_SCALE, MAX_SCALE)
    }

    // Yeni hat eklenince kamera o hatlara gider
    val lineKeys = snapshots.map { it.line.key }.toSet()
    val hasSize = size != IntSize.Zero
    LaunchedEffect(lineKeys, hasSize) {
        if (focus == null && follow == null) show(lines.flatMap { l -> l.stops.mapNotNull { it.at } })
    }
    LaunchedEffect(locate, hasSize) { locate?.let { (_, at) -> userAt = at; show(listOf(at), 40_000.0) } }
    // İnternet gidince ekran il dışındaysa hemen ilk görünüme dönülür (dokunmayı beklemeden)
    LaunchedEffect(offline) {
        if (offline) com.uzaylikafasi.marasulasim.data.MarasRegion.cameraWhenOffline(Coordinate(cy, cx / LON_SCALE))?.let { cx = it.longitude * LON_SCALE; cy = it.latitude }
    }
    LaunchedEffect(focus, hasSize) { focus?.at?.let { show(listOf(it), 40_000.0) } }
    LaunchedEffect(follow, hasSize) { follow?.let { (at, stop) -> show(listOfNotNull(at, stop.at), 40_000.0) } }

    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val hint = MaterialTheme.colorScheme.onSurfaceVariant
    val stopRing = MaterialTheme.colorScheme.surface
    val focusColor = MaterialTheme.colorScheme.primary
    val latestLines by rememberUpdatedState(lines)
    val latestFocus by rememberUpdatedState(focus)
    val stopClick by rememberUpdatedState(onStopClick)
    val vehicleClick by rememberUpdatedState(onVehicleClick)
    val plates by rememberUpdatedState(favoritePlates)
    val limited by rememberUpdatedState(offline)

    fun toScreen(at: Coordinate) = Offset(
        ((at.longitude * LON_SCALE - cx) * scale + size.width / 2).toFloat(),
        ((cy - at.latitude) * scale + size.height / 2).toFloat())

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Canvas(Modifier.fillMaxSize().onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    // Parmakların altındaki nokta, parmaklarla birlikte kaymalı
                    val wx = cx + (centroid.x - size.width / 2) / scale
                    val wy = cy - (centroid.y - size.height / 2) / scale
                    scale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    cx = wx - (centroid.x + pan.x - size.width / 2) / scale
                    cy = wy + (centroid.y + pan.y - size.height / 2) / scale
                    // İnternet yokken ekran ortası Kahramanmaraş'tan çıkamaz
                    if (limited) {
                        cx = cx.coerceIn(ServiceArea.MIN_LONGITUDE * LON_SCALE, ServiceArea.MAX_LONGITUDE * LON_SCALE)
                        cy = cy.coerceIn(ServiceArea.MIN_LATITUDE, ServiceArea.MAX_LATITUDE)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    val limit = HIT_DP * density
                    fun dist(at: Coordinate) = (toScreen(at) - tap).getDistance()
                    val bus = latestLines.flatMap { l -> l.vehicles.map { l.line to it } }
                        .filter { dist(it.second.coordinate) <= limit }.minByOrNull { dist(it.second.coordinate) }
                    if (bus != null) { vehicleClick(bus.first, bus.second); return@detectTapGestures }
                    val stops = latestLines.flatMap { it.stops } + listOfNotNull(latestFocus?.takeIf { it.at != null })
                    stops.filter { dist(it.at!!) <= limit }.minByOrNull { dist(it.at!!) }?.let(stopClick)
                }
            }) {
            val dp = density
            lines.forEach { l ->
                val points = l.stops.map { toScreen(it.at!!) }
                if (points.size > 1) drawPath(Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } },
                    l.color, style = Stroke(4 * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            lines.forEach { l -> l.stops.forEach {
                val p = toScreen(it.at!!)
                drawCircle(stopRing, 5.5f * dp, p); drawCircle(l.color, 3.5f * dp, p)
            } }
            focus?.at?.let { val p = toScreen(it); drawCircle(focusColor, 11 * dp, p, alpha = 0.25f); drawCircle(stopRing, 7 * dp, p); drawCircle(focusColor, 5 * dp, p) }
            lines.forEach { l -> l.vehicles.forEach { v ->
                val p = toScreen(v.coordinate)
                val ring = if (v.plate in plates) Color(0xFFFDE047) else Color.White
                drawCircle(ring, (if (v.plate in plates) 15 else 13) * dp, p)
                drawCircle(l.color, 11 * dp, p)
                val label = measurer.measure(l.line.code, TextStyle(color = colorOf(lineTextColorFor(l.hex)), fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                drawText(label, topLeft = Offset(p.x - label.size.width / 2f, p.y - label.size.height / 2f))
            } }
            userAt?.let { val p = toScreen(it); drawCircle(Color.White, 9 * dp, p); drawCircle(Color(0xFF1A73E8), 6.5f * dp, p) }
        }
        if (snapshots.isEmpty()) Text("Haritada görmek için bir hat seç.", Modifier.align(Alignment.Center).padding(32.dp),
            color = hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}
