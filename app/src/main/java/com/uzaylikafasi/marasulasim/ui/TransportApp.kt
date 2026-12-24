@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.uzaylikafasi.marasulasim.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import kotlin.math.roundToInt
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import com.uzaylikafasi.marasulasim.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.*
import androidx.lifecycle.repeatOnLifecycle
import com.uzaylikafasi.marasulasim.*
import com.uzaylikafasi.marasulasim.data.*
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Geçerli temanın koyu olup olmadığı (arka plan parlaklığından); sabit renkli birkaç öğe için. */
private object LocalDark { val current: Boolean @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f }
/** Durum çubuğu ve gezinme çubuğu simgeleri temaya göre; çubuklar saydam (kenardan kenara). */
@Composable
private fun SystemBarsEffect(dark: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        // Pencere zemini sistem temasına değil uygulama temasına uysun (telefon koyu, uygulama açıkken siyah şerit kalmasın ve tersi)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.parseColor(if (dark) "#0B111C" else "#F4F6F8")))
    }
}
private fun hex(value: String) = Color(android.graphics.Color.parseColor(value))
private fun badgeContentColor(color: Color) = if (color.luminance() > 0.179f) Color.Black else Color.White
private val mapCardShape = RoundedCornerShape(24.dp)
private val stopSaver = Saver<Stop?, String>(save = { it?.json()?.toString() ?: "" }, restore = {
    if (it.isBlank()) null else runCatching { parseStop(JSONObject(it)) }.getOrNull()
})

@Composable
fun TransportApp(vm: TransportViewModel, onNearby: () -> Unit, onLocate: ((Double, Double) -> Unit) -> Unit, showTracking: Boolean = false, onTrackingHandled: () -> Unit = {},
                 openStopId: Long? = null, onOpenStopHandled: () -> Unit = {}) {
    // Tema: Sistem (varsayılan) / Açık / Koyu. Renkler Theme.kt'de (petrol vurgu, gece lacivert).
    val themeMode = vm.settings.collectAsStateWithLifecycle().value.themeMode
    val dark = ThemeMode.isDark(themeMode, isSystemInDarkTheme())
    SystemBarsEffect(dark)
    MaterialTheme(colorScheme = if (dark) darkColors else lightColors, typography = appTypography) {
        UpdatePrompt()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val snapshots by vm.snapshots.collectAsStateWithLifecycle()
        val search by vm.search.collectAsStateWithLifecycle()
        val detail by vm.detail.collectAsStateWithLifecycle()
        val extra by vm.extra.collectAsStateWithLifecycle()
        val journey by vm.journey.collectAsStateWithLifecycle()
        val message by vm.message.collectAsStateWithLifecycle()
        val lineStops by vm.lineStops.collectAsStateWithLifecycle()
        val tracked by vm.tracked.collectAsStateWithLifecycle()
        val neighbourhoods by vm.neighbourhoods.collectAsStateWithLifecycle()
        val estimating by vm.estimating.collectAsStateWithLifecycle()
        val mapOffline by vm.mapOffline.collectAsStateWithLifecycle()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var query by rememberSaveable { mutableStateOf("") }
        var focusedStop by rememberSaveable(stateSaver = stopSaver) { mutableStateOf<Stop?>(null) }
        var openedStop by remember { mutableStateOf<Stop?>(null) }
        var openedLine by remember { mutableStateOf<Line?>(null) }
        var openedArrival by remember { mutableStateOf<Pair<Stop, Arrival>?>(null) }
        var alertSelection by remember { mutableStateOf<Pair<Stop, Arrival>?>(null) }
        var choosingOrigin by rememberSaveable { mutableStateOf<Boolean?>(null) }
        var openedVehicle by remember { mutableStateOf<Pair<Line, Vehicle>?>(null) }
        val journeyNow = ZonedDateTime.now(ZoneId.of("Europe/Istanbul"))
        var journeyHour by rememberSaveable { mutableIntStateOf(journeyNow.hour) }
        var journeyMinute by rememberSaveable { mutableIntStateOf(journeyNow.minute) }
        var journeyDay by rememberSaveable { mutableIntStateOf(journeyNow.dayOfWeek.value % 7) }
        var origin by rememberSaveable(stateSaver = stopSaver) { mutableStateOf<Stop?>(null) }
        var destination by rememberSaveable(stateSaver = stopSaver) { mutableStateOf<Stop?>(null) }
        var sheet by rememberSaveable { mutableStateOf<String?>(null) }
        var nearbyTitle by rememberSaveable { mutableStateOf<String?>(null) }
        LaunchedEffect(showTracking) { if(showTracking) { sheet="notifications"; tab=4; onTrackingHandled() } }
        val snackbar = remember { SnackbarHostState() }
        val appContext = LocalContext.current.applicationContext
        val stopLines by produceState(emptyMap<Long, List<String>>()) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StopCatalog.get(appContext).lines } }
        LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.monitor() } }
        LaunchedEffect(lifecycle, openedStop) {
            openedStop?.let { stop -> lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.watchStop(stop) } }
        }
        LaunchedEffect(lifecycle, tracked?.key) {
            if (tracked != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.watchTracked() }
        }
        LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.dismissMessage() } }
        val openStop: (Stop) -> Unit = { openedStop = it; vm.stopDetails(it) }
        LaunchedEffect(openStopId) {
            val id = openStopId ?: return@LaunchedEffect
            (settings.stops.firstOrNull { it.id == id } ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StopCatalog.get(appContext).byId[id] })?.let { tab = 0; openStop(it) }
            onOpenStopHandled()
        }
        // Geri tuşu diğer sekmelerde önce haritaya döner; uygulama yalnız haritadayken kapanır
        BackHandler(enabled = tab != 0) { choosingOrigin = null; tab = 0 }
        LaunchedEffect(openedLine) { openedLine?.let { if (snapshots[it.key]?.stops == null) vm.lineStops(it) } }
        val names = listOf("Harita", "Ara", "Yolculuk", "Favoriler", "Diğer")
        val icons = listOf(Icons.Outlined.Map, Icons.Outlined.Search, Icons.Outlined.Route, Icons.Outlined.StarOutline, Icons.Outlined.MoreHoriz)
        // Standart üst çubuk ve alt gezinme yerine: harita tam ekran, sekme başlığı sade metin, gezinme yüzen hap.
        Scaffold(snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = 76.dp)) { data -> Snackbar(data, shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            actionColor = MaterialTheme.colorScheme.inversePrimary) } },
            containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0), topBar = {
            if (tab != 0) Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(names[tab], Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                EstimateBadge(estimating, vm::explainEstimate)
            }
        }) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                Box(Modifier.fillMaxSize().then(if (tab == 0) Modifier else Modifier.padding(bottom = 72.dp).navigationBarsPadding())) {
                when (tab) {
                    0 -> MapScreen(settings, snapshots.values.toList(), focusedStop, openStop, tracked, vm::stopTracking,
                        onTrackedInfo = { t -> openedArrival=t.stop to Arrival(t.line.code,t.plate,"Süre belirtilmedi",t.vehicle()?.nextStop.orEmpty(),name=t.line.name,direction=t.line.directionName,lineId=t.line.id.toString()) },
                        onSearch = { tab = 1 }, onLine = { openedLine = it }, onSelect = vm::select, onRemove = vm::removeFromMap,
                        onVehicle = { line, vehicle -> openedVehicle = line to vehicle }, onShowVehicles = vm::showVehicles,
                        estimating = estimating, onEstimate = vm::explainEstimate, onMapFailed = vm::mapLoadFailed,
                        onNearby = { nearbyTitle = null; sheet = "nearby"; vm.prepareNearby(); onNearby() },
                        // İnternet yokken harita şehirle sınırlı; şehir dışındaki konum kamerayı oraya çekemez
                        onLocate = { show -> onLocate { lat, lng ->
                            if (!mapOffline || ServiceArea.contains(Coordinate(lat, lng))) show(lat, lng)
                            else vm.notify("İnternet yokken harita Kahramanmaraş'la sınırlı; konumun dışarıda.")
                        } },
                        offline = mapOffline,
                        onPlace = { name, at -> nearbyTitle = name; sheet = "nearby"; vm.nearby(at.latitude, at.longitude) })
                    1 -> SearchScreen(query, onQuery = { query = it; vm.search(it) }, search, settings, neighbourhoods, vm::favorite, vm::favorite,
                        { stop ->
                            val choosing = choosingOrigin
                            if (choosing == null) openStop(stop) else {
                                if (choosing) origin = stop else destination = stop
                                choosingOrigin = null; vm.clearJourney(); tab = 2
                            }
                        }, onSelect = vm::select, onLine = { openedLine = it }, onNearby = { nearbyTitle = null; sheet = "nearby"; vm.prepareNearby(); onNearby() },
                        onRemember = vm::remember, onForget = vm::forget, onClearHistory = vm::clearHistory,
                        choosing = choosingOrigin?.let { if (it) "Başlangıç durağını seç" else "Varış durağını seç" })
                    2 -> JourneyScreen(origin, destination, journey, journeyDay, journeyHour, journeyMinute,
                        onChoose = { from -> choosingOrigin = from; query = ""; vm.search(""); tab = 1 },
                        onSwap = { val old = origin; origin = destination; destination = old; vm.clearJourney() },
                        onPlan = { path -> vm.plan(path) },
                        onDay = { journeyDay = it; vm.clearJourney() },
                        onTime = { h, m -> journeyHour = h; journeyMinute = m; vm.clearJourney() })
                    3 -> FavoritesScreen(settings, vm::favorite, vm::favorite, vm::favoritePlate, vm::select, openStop, onLine = { openedLine = it },
                        onSearch = { tab = 1 })
                    else -> MoreScreen(onSheet = { sheet = it; if (it == "announcements") vm.extra("/v1/announcements") })
                }
                }
                FloatingNav(names, icons, tab, Modifier.align(Alignment.BottomCenter)) { choosingOrigin = null; tab = it }
            }
        }
        if (openedStop != null) {
            val stop = openedStop!!
            // Tek dokunuşta tam açılır; kaydırarak, geri tuşuyla ya da Kapat ile kapanır
            ModalBottomSheet(onDismissRequest = { openedStop = null; vm.clearDetail() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Outlined.DirectionsBus, null, Modifier.padding(12.dp).size(26.dp))
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(stop.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Durak ${stop.code}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { openedStop = null; vm.clearDetail() }) { Icon(Icons.Outlined.Close, "Kapat") }
                    }
                    // Hızlı işlemler: simgeli dört düğme
                    val fav = settings.stops.any { it.id == stop.id }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickAction(if (fav) Icons.Outlined.Star else Icons.Outlined.StarOutline, if (fav) "Favoride" else "Favori", Modifier.weight(1f), fav) { vm.favorite(stop) }
                        QuickAction(Icons.Outlined.Map, "Haritada", Modifier.weight(1f)) { focusedStop = stop; tab = 0; openedStop = null }
                        QuickAction(Icons.Outlined.TripOrigin, "Buradan", Modifier.weight(1f)) { origin = stop; vm.clearJourney(); tab = 2; openedStop = null }
                        QuickAction(Icons.Outlined.Flag, "Buraya", Modifier.weight(1f)) { destination = stop; vm.clearJourney(); tab = 2; openedStop = null }
                    }
                    StopShortcuts(stop, onMessage = vm::notify)
                    var linesOpen by rememberSaveable(stop.id) { mutableStateOf(false) }
                    var showAllArrivals by rememberSaveable(stop.id) { mutableStateOf(false) }
                    stopLines[stop.id]?.let { codes ->
                        Row(Modifier.fillMaxWidth().clickable { linesOpen = !linesOpen }, verticalAlignment = Alignment.CenterVertically) {
                            Text("Bu durağa uğrayan hatlar · ${codes.size}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Icon(if (linesOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (linesOpen) "Hatları gizle" else "Hatları göster")
                        }
                        if (linesOpen) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            codes.forEach { code -> LineBadgeButton(code, code in settings.favoriteCodes, onLongClick = { vm.favoriteCode(code) }) {
                                query = code; vm.search(code); tab = 1; openedStop = null; vm.clearDetail() } }
                        }
                        if (linesOpen) Text("Favori için hat numarasına basılı tut.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Yaklaşan otobüsler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (detail.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        IconButton(onClick = { vm.stopDetails(stop) }) { Icon(Icons.Outlined.Refresh, "Yenile") }
                    }
                    // Sadece favori hatlar: yalnız favori hat numaralarının otobüsleri (seçim hatırlanır)
                    val onlyFavorites = settings.favoritesOnly && settings.favoriteCodes.isNotEmpty()
                    FilterChip(selected = settings.favoritesOnly, onClick = { vm.favoritesOnly(!settings.favoritesOnly) },
                        label = { Text("Sadece favori hatlar") },
                        leadingIcon = { Icon(if (settings.favoritesOnly) Icons.Outlined.Star else Icons.Outlined.StarOutline, null, Modifier.size(18.dp)) })
                    if (settings.favoritesOnly && settings.favoriteCodes.isEmpty()) Text("Henüz favori hattın yok. Yukarıdaki hat numarasına basılı tut.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StateNotice(detail)
                    detail.result?.let { result ->
                        val now by produceState(Instant.now(), result) { while (true) { value = Instant.now(); kotlinx.coroutines.delay(5_000) } }
                        if (result.offline || result.stale) OfflineNotice(result)
                        val buses = runCatching { result.objectData.requiredArray("buses") }.getOrNull()
                        val all = runCatching { buses?.let(::parseArrivals) }.getOrNull().orEmpty()
                        val arrivals = if (onlyFavorites) all.filter { it.code in settings.favoriteCodes } else all
                        if (buses == null) Text("Yaklaşan araç bilgisi okunamadı.")
                        else if (arrivals.isEmpty() && all.isNotEmpty()) EmptyHint(Icons.Outlined.StarOutline, "Favori hatlarından yaklaşan otobüs yok", "${all.size} başka otobüs geliyor. Hepsini görmek için Sadece favori hatlar'ı kapat.")
                        else if (arrivals.isEmpty()) EmptyHint(Icons.Outlined.Schedule, "Şu an yaklaşan otobüs görünmüyor", "Biraz sonra yenile.")
                        // Otobüse dokununca (ayarlardan açıksa) haritada yalnız o otobüs izlenir
                        val track: ((Arrival) -> Unit)? = if (settings.trackOnTap) { a -> vm.track(a, stop); tab = 0; openedStop = null; vm.clearDetail() } else null
                        // Bekleme payı eklenmiş süreyle sırala (Eta): en erken gelen üstte
                        val rows = arrivals.sortedBy { shownSeconds(it, live = !result.offline && !result.stale) ?: Int.MAX_VALUE }
                        // Kalabalık duraklarda ilk 3 otobüs; gerisi "Tümünü göster" ile açılır
                        val shown = if (showAllArrivals) rows else rows.take(3)
                        shown.forEachIndexed { index, arrival -> AnimatedListItem(index) {
                            ArrivalCard(arrival, result.offline || result.stale, if (result.offline) "tahmin" else "son veri", old = VeriYasi.waitedOnScreen(result, now),
                                onClick = { if (settings.trackOnTap && arrival.plate.isNotBlank()) track?.invoke(arrival) else openedArrival = stop to arrival })
                        } }
                        if (rows.size > 3) TextButton(onClick = { showAllArrivals = !showAllArrivals }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (showAllArrivals) "Daha az göster" else "Tümünü göster · ${rows.size} otobüs")
                            Icon(if (showAllArrivals) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.padding(start = 4.dp))
                        }
                        if (!result.offline && !result.stale) Freshness(result)
                        if (arrivals.isNotEmpty()) Text(if (settings.trackOnTap) "Otobüse dokun, haritada izle." else "Ayrıntı için otobüse dokun.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        alertSelection?.let { (stop, arrival) -> ArrivalAlertDialog(stop,arrival) { alertSelection=null } }
        openedArrival?.let { (stop, opened) ->
            val sameStop = openedStop?.id == stop.id
            val answer = detail.result.takeIf { sameStop }
            val open = VeriYasi.latest(opened, answer, failed = sameStop && detail.error != null)
            // Otobüs listeden düşerse açılıştaki değil, son görülen süre kalsın
            LaunchedEffect(open) { if (!open.old && openedArrival?.second === opened) openedArrival = stop to open.arrival }
            val arrival = open.arrival
            val now by produceState(Instant.now(), answer) { while (true) { value = Instant.now(); kotlinx.coroutines.delay(5_000) } }
            val waited = answer?.let { VeriYasi.waitedOnScreen(it, now) } == true
            val line = snapshots.values.map { it.line }.firstOrNull { it.id.toString() == arrival.lineId && it.code == arrival.code }
                ?: settings.lines.firstOrNull { it.id.toString() == arrival.lineId && it.code == arrival.code }
            BusSheet(arrival.code, arrival.plate, arrival.direction.ifBlank { line?.directionName.orEmpty() }, arrival.name.ifBlank { line?.name.orEmpty() },
                stop = stop, arrival = arrival, nextStop = arrival.nextStop, speed = null, estimate = detail.result?.let { it.offline || it.stale } == true, old = open.old || waited,
                favoritePlate = arrival.plate in settings.plates, onDismiss = { openedArrival = null },
                onTrack = { vm.track(arrival, stop); tab = 0; openedStop = null; openedArrival = null; vm.clearDetail() },
                onAlert = if (arrival.plate.isNotBlank() && arrival.lineId.toLongOrNull() != null) ({ alertSelection = stop to arrival; openedArrival = null }) else null,
                onFavoritePlate = if (arrival.plate.isNotBlank()) ({ vm.favoritePlate(arrival.plate) }) else null,
                onLine = line?.let { l -> { openedArrival = null; openedLine = l } })
        }
        openedVehicle?.let { (line, vehicle) ->
            val t = tracked?.takeIf { it.plate == vehicle.plate }
            BusSheet(line.code, vehicle.plate, line.directionName, line.name, stop = t?.stop, arrival = null, nextStop = vehicle.nextStop, speed = vehicle.speed,
                estimate = false, favoritePlate = vehicle.plate in settings.plates, onDismiss = { openedVehicle = null },
                onTrack = null,
                onAlert = null, onFavoritePlate = { vm.favoritePlate(vehicle.plate) },
                onLine = { openedVehicle = null; openedLine = line })
        }
        openedLine?.let { line ->
            ModalBottomSheet(onDismissRequest = { openedLine = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                val snapshot = snapshots[line.key]
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val badge = hex(badgeColorFor(line.code, LocalDark.current))
                            Surface(shape = RoundedCornerShape(14.dp), color = badge, contentColor = badgeContentColor(badge), modifier = Modifier.widthIn(min = 60.dp)) {
                                Text(line.code, Modifier.padding(horizontal = 10.dp, vertical = 12.dp), style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
                            }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(line.directionName.ifBlank { line.code }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                if (line.name.isNotBlank()) Text(line.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        val fav = settings.lines.any { it.key == line.key }
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickAction(Icons.Outlined.Map, "Haritada", Modifier.weight(1f)) { if (!settings.isOnMap(line.code)) vm.select(line); tab = 0; openedLine = null }
                            QuickAction(if (fav) Icons.Outlined.Star else Icons.Outlined.StarOutline, if (fav) "Favoride" else "Favori", Modifier.weight(1f), fav) { vm.favorite(line) }
                            QuickAction(Icons.Outlined.Schedule, "Saatler", Modifier.weight(1f)) {
                                sheet = "timetable"; vm.extra("/v1/timetables?line_code=${java.net.URLEncoder.encode(line.code, "UTF-8")}")
                                openedLine = null
                            }
                        }
                        val source = snapshot?.stops ?: lineStops.result
                        if (snapshot?.stops == null) StateNotice(lineStops)
                        source?.let { Freshness(it) }
                    }
                    val stops = runCatching { (snapshot?.stops ?: lineStops.result)?.objectData?.requiredArray("lineStops")?.objects()?.map(::parseStop) }.getOrNull().orEmpty()
                    items(stops, key = { it.id }) { stop -> StopRow(stop, settings.stops.any { it.id == stop.id },
                        onClick = { openedLine = null; openStop(stop) }, onFavorite = { vm.favorite(stop) }) }
                    item { Spacer(Modifier.height(24.dp).navigationBarsPadding()) }
                }
            }
        }
        when (sheet) {
            "notifications" -> TrackingSheet(onDismiss={ sheet=null },onView={ item ->
                vm.track(item.arrival,item.stop); tab=0; sheet=null
            },onReminders={ sheet="reminders" },onAdd={ sheet="add-bus" })
            "add-bus" -> AddTrackingSheet(onDismiss={ sheet="notifications" },onChoose={ stop,arrival -> sheet=null; alertSelection=stop to arrival })
            "reminders" -> ReminderDialog(onDismiss = { sheet = null })
            "settings" -> SettingsSheet(settings, vm, onDismiss = { sheet = null })
            "announcements", "timetable", "nearby" -> ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 650.dp).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text(when (sheet) { "announcements" -> "Duyurular"; "timetable" -> "Sefer saatleri"; else -> nearbyTitle?.let { "$it · yakındaki duraklar" } ?: "Yakınımdaki duraklar" }, style = MaterialTheme.typography.titleLarge)
                        StateNotice(extra) }
                    extra.result?.let { result ->
                        item { Freshness(result) }
                        when (sheet) {
                            "announcements" -> {
                                val announcements = runCatching { result.objectData.requiredArray("Data").objects() }.getOrDefault(emptyList())
                                if (announcements.isEmpty()) item { Text("Gösterilecek duyuru yok.") }
                                items(announcements) { o ->
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(o.optString("Title"), fontWeight = FontWeight.SemiBold)
                                        Text(o.optString("Desc")); HorizontalDivider(Modifier.padding(top = 8.dp))
                                    }
                                }
                            }
                            "timetable" -> item { Timetables(result) }
                            else -> {
                                val stops = runCatching { parseNearby(result.objectData) }.getOrDefault(emptyList())
                                val distances = runCatching { parseNearbyDistances(result.objectData) }.getOrDefault(emptyMap())
                                if (stops.isEmpty()) item { Text("Bu bölgede durak bulunamadı.") }
                                // Yakından geçen hatlar: en yakın duraktan başlayarak, her hat bir kez
                                val nearLines = stops.flatMap { stopLines[it.id].orEmpty() }.distinct()
                                if (nearLines.isNotEmpty()) item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Yakından geçen hatlar · ${nearLines.size}", style = MaterialTheme.typography.titleMedium)
                                        Text("Dokununca hat haritaya eklenir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            nearLines.forEach { code ->
                                                val on = settings.isOnMap(code)
                                                FilterChip(selected = on, onClick = { if (on) { tab = 0; sheet = null } else { vm.showCode(code); tab = 0; sheet = null } },
                                                    label = { Text(code, fontWeight = FontWeight.SemiBold) },
                                                    leadingIcon = { Icon(if (on) Icons.Outlined.Map else Icons.Outlined.Add, null, Modifier.size(18.dp)) })
                                            }
                                        }
                                        HorizontalDivider(Modifier.padding(top = 4.dp))
                                        Text("Duraklar", style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                items(stops, key = { it.id }) { stop -> NearbyStopCard(stop, distances[stop.id], stopLines[stop.id].orEmpty(),
                                    settings.stops.any { it.id == stop.id }, onClick = { sheet = null; openStop(stop) }, onFavorite = { vm.favorite(stop) }) }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp).navigationBarsPadding()) }
                }
            }
        }
    }
}

@Composable
private fun MapScreen(settings: Settings, allSnapshots: List<LineSnapshot>, focus: Stop?, onStop: (Stop) -> Unit, tracked: TrackedBus?, onStopTracking: () -> Unit, onTrackedInfo: (TrackedBus) -> Unit,
                      onSearch: () -> Unit, onLine: (Line) -> Unit, onSelect: (Line) -> Unit, onRemove: (Line) -> Unit,
                      onVehicle: (Line, Vehicle) -> Unit, onShowVehicles: (Boolean) -> Unit,
                      onNearby: () -> Unit, onLocate: ((Double, Double) -> Unit) -> Unit, onPlace: (String, Coordinate) -> Unit,
                      estimating: Boolean = false, onEstimate: () -> Unit = {}, onMapFailed: () -> Unit = {}, offline: Boolean = false) {
    var locate by remember { mutableStateOf<Pair<Long, Coordinate>?>(null) }
    var mapError by remember { mutableStateOf<String?>(null) }
    var mapAttempt by remember { mutableIntStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Otobüs izlenirken haritada yalnız o otobüs kalır; öteki hatlar izleme bitince geri gelir
    val snapshots = tracked?.let { listOf(it.snapshot()) } ?: allSnapshots
    val trackedBus = tracked?.vehicle()
    val mapCodes = snapshots.map { it.line.code }.distinct()
    BackHandler(enabled = tracked != null) { onStopTracking() }
    Box(Modifier.fillMaxSize()) {
        key(mapAttempt) {
            TransportMap(snapshots, focus, settings.plates, tracked != null || settings.showVehicles, locate, Modifier.fillMaxSize(),
                stopRangeMeters = settings.stopRangeMeters, showAllStops = settings.showAllStops, dark = LocalDark.current && settings.darkMap, appDark = LocalDark.current,
                follow = tracked?.let { t -> trackedBus?.let { it.coordinate to t.stop } }, offline = offline, onStopClick = onStop, onVehicleClick = onVehicle,
                onPlaceClick = onPlace, onError = { mapError = it; if (it != null) onMapFailed() })
        }
        Column(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp).widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(onClick = onSearch, modifier = Modifier.weight(1f), shape = mapCardShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Hat ya da durak ara", Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
                if(tracked==null) MapRoundButton(if (settings.showVehicles) Icons.Outlined.DirectionsBus else Icons.Outlined.BusAlert,
                    if (settings.showVehicles) "Otobüsleri gizle" else "Otobüsleri göster", active = settings.showVehicles) { onShowVehicles(!settings.showVehicles) }
            }
            EstimateBadge(estimating, onEstimate)
            tracked?.let { t ->
                Surface(modifier = Modifier.widthIn(max = 420.dp), shape = mapCardShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                    Row(Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        val badgeColor = hex(lineColorFor(t.line.code, mapCodes, LocalDark.current))
                        Surface(color = badgeColor, contentColor = badgeContentColor(badgeColor), shape = RoundedCornerShape(10.dp)) {
                            Text(t.line.code, Modifier.padding(horizontal = 6.dp, vertical = 3.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(t.plate, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(t.error ?: trackedBus?.let { "→ ${t.stop.name}" + it.nextStop.takeIf { n -> n.isNotBlank() && n != t.stop.name }?.let { n -> " · sonraki: $n" }.orEmpty() } ?: "Konum alınıyor…",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onTrackedInfo(t) }) { Icon(Icons.Outlined.Info, "Otobüs bilgileri", Modifier.size(20.dp)) }
                        IconButton(onClick = onStopTracking) { Icon(Icons.Outlined.Close, "İzlemeyi bitir", Modifier.size(20.dp)) }
                    }
                }
            }
            // Hat başına tek düğme: gidiş ve dönüş birlikte açılıp kapanır
            val groups = settings.mapLines.groupBy { it.code }
            if (groups.isNotEmpty() && tracked == null) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(groups.keys.toList(), key = { it }) { code ->
                    val line = groups.getValue(code).first()
                    val on = settings.isOnMap(code)
                    val color = if (on) hex(lineColorFor(code, mapCodes, LocalDark.current)) else MaterialTheme.colorScheme.outline
                    Surface(onClick = { onSelect(line) }, shape = RoundedCornerShape(50), color = if (on) color else MaterialTheme.colorScheme.surface, shadowElevation = 4.dp,
                        modifier = Modifier.animateItem()) {
                        Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.DirectionsBus, null, Modifier.size(16.dp), tint = if (on) badgeContentColor(color) else color)
                            Text(code, Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold, color = if (on) badgeContentColor(color) else MaterialTheme.colorScheme.onSurfaceVariant)
                            IconButton(onClick = { onRemove(line) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Close, "$code hattını haritadan kaldır", Modifier.size(16.dp), tint = if (on) badgeContentColor(color) else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            mapError?.let {
                Panel {
                    Column(Modifier.padding(12.dp)) {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { mapAttempt++ }) { Text("Haritayı yeniden yükle") }
                    }
                }
            }
        }
        // Konumum: izin istenir, mavi nokta açılır ve harita konuma gelir
        SmallFloatingActionButton(onClick = { onLocate { lat, lng -> locate = System.currentTimeMillis() to Coordinate(lat, lng) } }, modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 212.dp),
            containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary, shape = CircleShape) {
            Icon(Icons.Outlined.GpsFixed, "Konumuma git")
        }
        // Yakınımdaki duraklar: konumdan en yakın duraklar ve yaklaşan otobüsler
        ExtendedFloatingActionButton(onClick = onNearby, modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(12.dp).padding(bottom = 136.dp),
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Outlined.NearMe, null) }, text = { Text("Yakınımdaki") })
        androidx.compose.animation.AnimatedVisibility(visible = snapshots.isEmpty(), modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(12.dp).padding(bottom = 64.dp).widthIn(max = 420.dp),
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 2 }) {
            Surface(shape = mapCardShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                        Icon(Icons.Outlined.TipsAndUpdates, null, Modifier.padding(8.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Text("Hat ara ya da haritada bir durağa dokun.", Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // Küçük özet: yalnız görünen hat varken; dokununca ayrıntılar açılır
        if (snapshots.isNotEmpty()) Surface(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(12.dp).padding(bottom = 64.dp).widthIn(max = 440.dp), shape = mapCardShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
            Column(Modifier.padding(14.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
                    val codes = snapshots.map { it.line.code }.distinct()
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        codes.forEach { code ->
                            // İki yönün araçları toplanır
                            val counts = snapshots.filter { it.line.code == code }.map { snap -> runCatching { snap.vehicles?.takeUnless { it.isOld() }?.arrayData?.length() }.getOrNull() }
                            val total = counts.filterNotNull().takeIf { it.isNotEmpty() }?.sum()
                            SmallBadge("$code${if (settings.showVehicles && total != null) " · $total araç" else ""}",
                                Color(android.graphics.Color.parseColor(lineColorFor(code, codes, LocalDark.current))))
                        }
                    }
                    Icon(if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess, if (expanded) "Özeti küçült" else "Ayrıntıları aç")
                }
                if (expanded) snapshots.forEach { snapshot ->
                    Row(Modifier.fillMaxWidth().clickable { onLine(snapshot.line) }, verticalAlignment = Alignment.CenterVertically) {
                        CodeBadge(snapshot.line.code, Color(android.graphics.Color.parseColor(lineColorFor(snapshot.line.code, mapCodes, LocalDark.current))))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("${snapshot.line.directionName} · ${if (snapshot.line.direction == 1) "düz çizgi" else "kesikli çizgi"}", fontWeight = FontWeight.Medium)
                            val live = snapshot.vehicles
                            val vehicles = runCatching { live?.arrayData?.length() }.getOrNull()
                            Text(when {
                                !settings.showVehicles -> "Otobüsler gizli"
                                live?.offline == true -> "Çevrimdışı tahmin · canlı konum yok"
                                live == null -> if (snapshot.error != null) "Canlı veriye ulaşılamıyor" else "Canlı veri alınıyor…"
                                live.isOld() -> "Araç verisi eski; yenilenmesi bekleniyor"
                                vehicles == 0 -> "Kaynak şu an araç bildirmiyor"
                                vehicles != null -> "$vehicles araç"
                                else -> "Araç bilgisi okunamadı"
                            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        Icon(Icons.Outlined.ChevronRight, "Hattın durakları")
                    }
                }
                if (expanded) {
                    val recorded = snapshots.firstOrNull { it.shape?.stale == true || it.shape?.bundled == true }?.shape
                    if (recorded != null) Freshness(recorded) else snapshots.firstOrNull()?.vehicles?.let { Freshness(it) }
                }
            }
        }
    }
}

/** Yüzen alt gezinme: seçili sekme dolu hap içinde adıyla, ötekiler yalnız simge. */
@Composable
private fun FloatingNav(names: List<String>, icons: List<ImageVector>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Surface(modifier.navigationBarsPadding().padding(bottom = 10.dp, start = 12.dp, end = 12.dp), shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp, tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.padding(6.dp).animateContentSize(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            names.forEachIndexed { index, name ->
                val on = index == selected
                Surface(onClick = { onSelect(index) }, shape = RoundedCornerShape(22.dp),
                    color = if (on) MaterialTheme.colorScheme.primary else Color.Transparent,
                    contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { role = androidx.compose.ui.semantics.Role.Tab; stateDescription = if (on) "Seçili" else "" }) {
                    Row(Modifier.heightIn(min = 44.dp).padding(horizontal = if (on) 16.dp else 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icons[index], name, Modifier.size(22.dp))
                        if (on) Text(name, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Durağı ana ekrana widget olarak ekle ya da bildirime sabitle (sonraki otobüsler kilit ekranında görünür). */
@Composable
private fun StopShortcuts(stop: Stop, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    var pinned by remember(stop.id) { mutableStateOf(StopPin.pinned(context)?.id == stop.id) }
    val pin = { if (StopPin.start(context, stop)) { pinned = true; onMessage("Durak bildirime sabitlendi. 90 dakika sonra kendiliğinden kapanır.") } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pin() else onMessage("Bildirim izni verilmedi.")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (com.uzaylikafasi.marasulasim.widget.WidgetPin.supported(context)) QuickAction(Icons.Outlined.Widgets, "Ana ekrana ekle", Modifier.weight(1f)) {
            if (!com.uzaylikafasi.marasulasim.widget.WidgetPin.request(context, stop)) onMessage("Başlatıcın widget eklemeyi desteklemiyor. Ana ekranda boş yere basılı tut, Widget'lar'dan ekle.")
        }
        QuickAction(if (pinned) Icons.Outlined.NotificationsOff else Icons.Outlined.PushPin, if (pinned) "Sabitlemeyi kaldır" else "Bildirime sabitle",
            Modifier.weight(1f), selected = pinned) {
            when {
                pinned -> { StopPin.stop(context); pinned = false }
                Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED ->
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> pin()
            }
        }
    }
}

@Composable
private fun MapRoundButton(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp,
        border = if (active) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        contentColor = MaterialTheme.colorScheme.primary) {
        Icon(icon, label, Modifier.padding(13.dp).size(24.dp))
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer) {
        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun LineBadgeButton(code: String, favorite: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val color = hex(badgeColorFor(code, LocalDark.current))
    Surface(shape = RoundedCornerShape(10.dp), color = color, contentColor = badgeContentColor(color),
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "$code favori")) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (favorite) Icon(Icons.Filled.Star, "Favori", Modifier.size(14.dp).padding(end = 2.dp))
            Text(code, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ArrivalCard(arrival: Arrival, estimate: Boolean = false, estimateLabel: String = "tahmin", old: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(20.dp)
    Surface(shape = shape, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(shape).clickable(onClickLabel = "Otobüs bilgileri", onClick = onClick) else Modifier)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val badgeColor = hex(badgeColorFor(arrival.code, LocalDark.current))
            Surface(shape = RoundedCornerShape(12.dp), color = badgeColor, contentColor = badgeContentColor(badgeColor), modifier = Modifier.widthIn(min = 52.dp)) {
                Text(arrival.code, Modifier.padding(horizontal = 8.dp, vertical = 10.dp), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val heading = arrival.direction.ifBlank { arrival.name }.ifBlank { arrival.nextStop }
                if (heading.isNotBlank()) Text(heading, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(arrival.plate.takeIf { it.isNotBlank() }, arrival.distance.takeIf { it.isNotBlank() })
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (arrival.nextStop.isNotBlank() && arrival.nextStop != heading) Text("Sonraki durak: ${arrival.nextStop}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ArrivalTime(arrival, estimate, estimateLabel, old)
        }
    }
}

/** Sağda büyük dakika (bekleme payı eklenmiş, bkz. Eta); altında verinin türü: canlı (yeşil nokta) ya da tahmin (mor). */
@Composable
private fun ArrivalTime(arrival: Arrival, offline: Boolean, estimateLabel: String = "tahmin", old: Boolean = false) {
    val total = shownSeconds(arrival, live = !offline)
    val estimate = offline || old // yalnız görünüş: ekranda bekleyen canlı veri de "son veri" diye işaretlenir
    val dark = LocalDark.current
    val tone = if (estimate) (if (dark) Ink.EstimateN else Ink.Estimate) else MaterialTheme.colorScheme.onSurface
    Column(horizontalAlignment = Alignment.End) {
        when {
            total == null -> Text(arrival.remaining, style = MaterialTheme.typography.titleSmall, color = tone, maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.widthIn(max = 96.dp))
            total < 60 -> Text("Şimdi", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = tone)
            else -> Row(verticalAlignment = Alignment.Bottom) {
                Text("${if (estimate) "~" else ""}${(total + 30) / 60}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = tone)
                Text("dk", Modifier.padding(start = 2.dp, bottom = 3.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dot = if (estimate) tone else (if (dark) Ink.LiveN else Ink.Live)
            Box(Modifier.size(6.dp).background(dot, CircleShape))
            Text(if (estimate) estimateLabel else "canlı", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall, color = dot)
        }
    }
}

/**
 * Otobüs ayrıntısı (duraktaki karta ya da haritadaki otobüse dokununca). Üstte hat ve yön, ortada bu durağa kalan süre,
 * altta tek dokunuşluk işlemler. Eskiden düz bir uyarı penceresiydi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BusSheet(code: String, plate: String, direction: String, lineName: String, stop: Stop?, arrival: Arrival?, nextStop: String,
                     speed: Double?, estimate: Boolean, old: Boolean = false, favoritePlate: Boolean, onDismiss: () -> Unit, onTrack: (() -> Unit)?,
                     onAlert: (() -> Unit)?, onFavoritePlate: (() -> Unit)?, onLine: (() -> Unit)?) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val badge = hex(badgeColorFor(code, LocalDark.current))
                Surface(shape = RoundedCornerShape(14.dp), color = badge, contentColor = badgeContentColor(badge), modifier = Modifier.widthIn(min = 60.dp)) {
                    Text(code, Modifier.padding(horizontal = 10.dp, vertical = 12.dp), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
                }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(direction.ifBlank { lineName }.ifBlank { code }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(plate.ifBlank { "Plaka bildirilmedi" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Kapat") }
            }
            val source = arrival?.let { sourceSecondsOf(it) }
            val seconds = arrival?.let { shownSeconds(it, live = !estimate) }
            val unsure = estimate || old // yalnız görünüş: son bilinen süre canlı gibi durmaz
            if (stop != null && arrival != null) Panel(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stop.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull("durağa", arrival.distance.takeIf { it.isNotBlank() }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // Kaynak süresi neredeyse hiç geç kalmaz: en erken bu kadar sürede gelebilir
                        if (!unsure && source != null && seconds != null && (seconds - source) >= 60)
                            Text("En erken ${(source + 30) / 60} dk", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val tone = if (unsure) (if (LocalDark.current) Ink.EstimateN else Ink.Estimate) else MaterialTheme.colorScheme.onSurface
                    when {
                        seconds == null -> Text(arrival.remaining, style = MaterialTheme.typography.titleMedium, color = tone)
                        seconds < 60 -> Text("Şimdi", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = tone)
                        else -> Row(verticalAlignment = Alignment.Bottom) {
                            Text("${if (unsure) "~" else ""}${(seconds + 30) / 60}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = tone)
                            Text("dk", Modifier.padding(start = 3.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            // Bilinen bilgiler; bildirilmeyen satır hiç gösterilmez
            val facts = listOfNotNull(
                nextStop.takeIf { it.isNotBlank() }?.let { Icons.Outlined.NearMe to ("Sonraki durak" to it) },
                speed?.takeIf { it >= 1 }?.let { Icons.Outlined.Speed to ("Hız" to "${it.roundToInt()} km/sa") },
                lineName.takeIf { it.isNotBlank() && it != direction }?.let { Icons.Outlined.Route to ("Güzergâh" to it) },
                arrival?.state?.takeIf { it.isNotBlank() }?.let { Icons.Outlined.Info to ("Durum" to it) })
            if (facts.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                facts.forEach { (icon, fact) ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(fact.first, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(fact.second, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                onTrack?.let { QuickAction(Icons.Outlined.MyLocation, "İzle", Modifier.weight(1f), onClick = it) }
                onAlert?.let { QuickAction(Icons.Outlined.NotificationsActive, "Uyarı kur", Modifier.weight(1f), onClick = it) }
                onFavoritePlate?.let { QuickAction(if (favoritePlate) Icons.Outlined.Star else Icons.Outlined.StarOutline, if (favoritePlate) "Favoride" else "Plaka", Modifier.weight(1f), favoritePlate, it) }
                onLine?.let { QuickAction(Icons.AutoMirrored.Outlined.FormatListBulleted, "Duraklar", Modifier.weight(1f), onClick = it) }
            }
            if (arrival != null) Text(if (estimate) "Bağlantı yok; süre son veriden ya da tarifeden." else if (old) "Otobüs son yanıtta yok ya da veri yenilenemedi; süre son bilinen değer."
                else "Canlı tahmin; durak ve ışık beklemesi için pay eklenmiş.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyHint(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Liste öğeleri sırayla, hafif kayarak belirir. */
@Composable
private fun AnimatedListItem(index: Int, content: @Composable () -> Unit) {
    val visible = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    androidx.compose.animation.AnimatedVisibility(visibleState = visible,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(250, delayMillis = index * 50)) +
            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(250, delayMillis = index * 50)) { it / 3 }) { content() }
}

@Composable
private fun NearbyStopCard(stop: Stop, meters: Int?, lines: List<String>, favorite: Boolean, onClick: () -> Unit, onFavorite: () -> Unit) {
    Panel(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stop.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(meters?.let { if (it < 1000) "$it m" else "%.1f km".format(it / 1000.0) },
                    meters?.let { "yürüyerek ${(it / 80).coerceAtLeast(1)} dk" }, "durak ${stop.code}").joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                if (lines.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lines.take(8).forEach { SmallBadge(it, hex(badgeColorFor(it, LocalDark.current))) }
                    if (lines.size > 8) Text("+${lines.size - 8}", style = MaterialTheme.typography.labelMedium)
                }
            }
            IconButton(onClick = onFavorite) { Icon(if (favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline, "${stop.name} favori") }
        }
    }
}

@Composable
private fun SheetHeader(title: String, subtitle: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(subtitle, color = MaterialTheme.colorScheme.secondary)
        }
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Kapat") }
    }
}

@Composable
private fun SmallBadge(text: String, color: Color) {
    Surface(color = color, contentColor = badgeContentColor(color), shape = RoundedCornerShape(8.dp)) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SearchScreen(query: String, onQuery: (String) -> Unit, state: LoadState, settings: Settings, neighbourhoods: List<Neighbourhood>,
                         onFavoriteLine: (Line) -> Unit, onFavoriteStop: (Stop) -> Unit, onStop: (Stop) -> Unit,
                         onSelect: (Line) -> Unit, onLine: (Line) -> Unit, onNearby: () -> Unit, onRemember: (String) -> Unit,
                         onForget: (String) -> Unit, onClearHistory: () -> Unit, choosing: String? = null) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var openNeighbourhood by rememberSaveable(query) { mutableStateOf<String?>(null) }
    val results = runCatching { state.result?.objectData?.let(::parseSearch) }.getOrNull()
    // Bir sonuca dokunulunca arama geçmişe yazılır; yalnız yazılıp bırakılan aramalar yazılmaz
    val pickStop: (Stop) -> Unit = { onRemember(query); onStop(it) }
    val pickLine: (Line) -> Unit = { onRemember(query); onLine(it) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            choosing?.let { Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp)) }
            OutlinedTextField(query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Hat, durak ya da mahalle") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, "Aramayı temizle") } })
        }
        if (query.isBlank()) {
            item { QuickRow(Icons.Outlined.MyLocation, "Yakınımdaki duraklar", onNearby) }
            if (settings.history.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Son aramalar", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        TextButton(onClick = onClearHistory) { Text("Temizle") }
                    }
                }
                items(settings.history, key = { "history-$it" }) { q ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onQuery(q) }.padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.History, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(q, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { onForget(q) }) { Icon(Icons.Outlined.Close, "$q aramasını sil", Modifier.size(18.dp)) }
                    }
                }
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tümü", "Hatlar", "Duraklar").forEachIndexed { index, name -> FilterChip(filter == index, { filter = index }, { Text(name) }) }
                }
                StateNotice(state)
            }
            if (filter != 2) items(results?.lines.orEmpty(), key = { "line-${it.key}" }) { line -> LineRow(line, settings,
                { onFavoriteLine(line) }, { onSelect(line) }, { pickLine(line) }) }
            if (filter != 1) items(neighbourhoods, key = { "mahalle-${it.name}" }) { n ->
                val open = openNeighbourhood == n.name
                Panel(Modifier.fillMaxWidth(), onClick = { openNeighbourhood = if (open) null else n.name }) {
                    Column {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Place, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text("${n.name} Mahallesi", style = MaterialTheme.typography.titleSmall)
                                Text("${n.stops.size} durak", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (open) "Durakları gizle" else "Durakları göster")
                        }
                        if (open) Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                            n.stops.sortedBy { it.name }.forEach { stop -> StopRow(stop, settings.stops.any { it.id == stop.id }, { pickStop(stop) }, { onFavoriteStop(stop) }) }
                        }
                    }
                }
            }
            if (filter != 1) items(results?.stops.orEmpty(), key = { "stop-${it.id}" }) { stop -> StopRow(stop,
                settings.stops.any { it.id == stop.id }, { pickStop(stop) }, { onFavoriteStop(stop) }) }
            if (results != null && results.lines.isEmpty() && results.stops.isEmpty() && neighbourhoods.isEmpty())
                item { Text("Sonuç yok.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (state.result != null && results == null) item { Notice("Arama yanıtı okunamadı. Tekrar dene.") }
            state.result?.takeIf { it.stale || it.offline }?.let { item { Freshness(it) } }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall)
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FavoritesScreen(s: Settings, onFavoriteLine: (Line) -> Unit, onFavoriteStop: (Stop) -> Unit, onFavoritePlate: (String) -> Unit,
                            onSelect: (Line) -> Unit, onStop: (Stop) -> Unit, onLine: (Line) -> Unit, onSearch: () -> Unit) {
    val lineGroups = s.lines.groupBy { it.code }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.lines.isEmpty() && s.stops.isEmpty() && s.plates.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.StarOutline, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Henüz favorin yok", style = MaterialTheme.typography.titleLarge)
                Text("Hat ya da durak açıp yıldıza dokun.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                Button(onClick = onSearch) { Icon(Icons.Outlined.Search, null); Text("Hat ve durak ara", Modifier.padding(start = 8.dp)) }
            }
        }
        if (lineGroups.isNotEmpty()) {
            item { SectionTitle(Icons.Outlined.DirectionsBus, "Hatlar") }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    lineGroups.forEach { (code, directions) ->
                        val on = s.isOnMap(code)
                        val color = Color(android.graphics.Color.parseColor(lineColorFor(code, s.visibleCodes().ifEmpty { lineGroups.keys.toList() }, LocalDark.current)))
                        Panel(onClick = { onLine(directions.first()) }, modifier = Modifier.widthIn(min = 160.dp, max = 260.dp)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CodeBadge(code, color)
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { directions.forEach(onFavoriteLine) }) { Icon(Icons.Outlined.Star, "$code favorisini kaldır", tint = MaterialTheme.colorScheme.primary) }
                                }
                                Text(directions.first().name.substringBefore(" (").ifBlank { directions.joinToString(" · ") { it.directionName } },
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                FilledTonalButton(onClick = { onSelect(directions.first()) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                                    Icon(if (on) Icons.Outlined.VisibilityOff else Icons.Outlined.Map, null, Modifier.size(18.dp))
                                    Text(if (on) "Haritadan kaldır" else "Haritada göster", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (s.stops.isNotEmpty()) {
            item { SectionTitle(Icons.Outlined.LocationOn, "Duraklar") }
            items(s.stops, key = { "stop-${it.id}" }) { stop ->
                Panel(onClick = { onStop(stop) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Outlined.LocationOn, null, Modifier.padding(8.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(stop.name, fontWeight = FontWeight.Medium)
                            Text("Durak ${stop.code}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        IconButton(onClick = { onFavoriteStop(stop) }) { Icon(Icons.Outlined.Star, "${stop.name} favorisini kaldır", tint = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
        if (s.plates.isNotEmpty()) {
            item {
                SectionTitle(Icons.Outlined.DirectionsBus, "Otobüsler")
                Text("Haritadaki hatlarda bu plaka görünürse sarı çerçeveyle işaretlenir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.plates.sorted().forEach { plate ->
                        InputChip(selected = true, onClick = {}, label = { Text(plate) },
                            leadingIcon = { Icon(Icons.Outlined.DirectionsBus, null, Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Outlined.Close, "$plate favorisini kaldır", Modifier.size(18.dp).clickable { onFavoritePlate(plate) }) })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, text: String) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LineRow(line: Line, settings: Settings, favorite: () -> Unit, select: () -> Unit, open: () -> Unit) {
    Panel(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CodeBadge(line.code)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(line.directionName, style = MaterialTheme.typography.labelLarge)
                    Text(line.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = favorite) { Icon(if (settings.lines.any { it.key == line.key }) Icons.Outlined.Star else Icons.Outlined.StarOutline, "${line.code} favori seçimini değiştir") }
            }
            TextButton(onClick = select) { Icon(Icons.Outlined.Map, null); Text(if (settings.isOnMap(line.code)) "Haritadan kaldır" else "Haritaya ekle (gidiş + dönüş)", Modifier.padding(start = 8.dp)) }
        }
    }
}
@Composable
private fun StopRow(stop: Stop, favorite: Boolean, onClick: () -> Unit, onFavorite: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stop.name, style = MaterialTheme.typography.bodyMedium)
            Text("Durak ${stop.code}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
        IconButton(onClick = onFavorite) { Icon(if (favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline, "${stop.name} favori seçimini değiştir") }
    }
}
@Composable
private fun CodeBadge(code: String, color: Color = Color.Unspecified) {
    val themed = color == Color.Unspecified
    Surface(color = if (themed) MaterialTheme.colorScheme.primary else color,
        contentColor = if (themed) MaterialTheme.colorScheme.onPrimary else badgeContentColor(color), shape = RoundedCornerShape(10.dp)) {
        Text(code, Modifier.padding(horizontal = 10.dp, vertical = 10.dp), fontWeight = FontWeight.Bold)
    }
}
@Composable
private fun Notice(text: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
        Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
    }
}
@Composable
private fun StateNotice(state: LoadState) {
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
    state.error?.let { Notice(it) }
}
/** Çevrimdışı tahminin görünür etiketi: canlı veri sanılmasın. */
@Composable
private fun OfflineNotice(result: ApiResult) {
    val at = result.fetchedAt?.let { runCatching { fetchedInstant(it).atZone(ZoneId.of("Europe/Istanbul")).format(DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull() }
    // Son canlı yanıttan geri sayım (stale) tarife tahmininden (offline) daha güvenilir; ikisi ayrı anlatılır.
    val (title, body) = if (result.offline) "Tarife tahmini" to "Bağlantı yok. Süreler tarife ve geçmiş ölçümlerden; otobüsün gerçek konumu değil."
        else "Son canlı veri${at?.let { " · $it" }.orEmpty()}" to "Bağlantı yok. Süreler o andan geri sayılıyor; bağlantı gelince yenilenir."
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WifiOff, null, Modifier.size(20.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Veri canlı değilken görünen küçük işaret (mor = tahmin). Dokununca kısa açıklama. Canlıyken hiç yer kaplamaz. */
@Composable
fun EstimateBadge(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (!visible) return
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shadowElevation = 2.dp) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WifiOff, null, Modifier.size(16.dp))
            Text("Tahmin", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Freshness(result: ApiResult) {
    val time = runCatching {
        fetchedInstant(result.fetchedAt ?: "").atZone(ZoneId.of("Europe/Istanbul")).format(DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.forLanguageTag("tr")))
    }.getOrNull()
    if (result.offline) { OfflineNotice(result); return }
    Text(when {
        result.bundled -> "21 Ekim örnek kaydı · güncel veri alınamadı"
        result.stale -> "Son kayıt${time?.let { " · $it" }.orEmpty()} · güncel veri alınamadı"
        time != null -> "Veri alınma zamanı · $time"
        else -> "Verinin alınma zamanı bilinmiyor"
    }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
}

@Composable
private fun JourneyScreen(origin: Stop?, destination: Stop?, state: LoadState, day: Int, hour: Int, minute: Int,
                          onChoose: (Boolean) -> Unit, onSwap: () -> Unit, onPlan: (String) -> Unit,
                          onDay: (Int) -> Unit, onTime: (Int, Int) -> Unit) {
    val context = LocalContext.current
    LazyColumn(Modifier.padding(horizontal = 16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Nasıl giderim?", style = MaterialTheme.typography.headlineSmall)
            Panel(onClick = { onChoose(true) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Column(Modifier.padding(16.dp)) { Text("Başlangıç", style = MaterialTheme.typography.labelMedium); Text(origin?.name ?: "Başlangıç durağı seç") }
            }
            Box(Modifier.fillMaxWidth()) { IconButton(onClick = onSwap, modifier = Modifier.align(Alignment.CenterEnd)) { Icon(Icons.Outlined.SwapVert, "Başlangıç ve varışı değiştir") } }
            Panel(onClick = { onChoose(false) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) { Text("Varış", style = MaterialTheme.typography.labelMedium); Text(destination?.name ?: "Varış durağı seç") }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val days = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
                items(7) { index -> val value = (index + 1) % 7; FilterChip(day == value, { onDay(value) }, { Text(days[index]) }) }
            }
            OutlinedButton(onClick = { TimePickerDialog(context, { _, h, m -> onTime(h, m) }, hour, minute, true).show() }) {
                Icon(Icons.Outlined.Schedule, null); Text(String.format(Locale.ROOT, " %02d:%02d", hour, minute))
            }
            Text("Seçilen gün ve saate ait tarifeyle planlanır. Canlı varış garantisi vermez.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
        item {
            Button(onClick = { if (origin != null && destination != null) onPlan(journeyPath(origin, destination, day, hour, minute)) },
                enabled = origin != null && destination != null && origin.id != destination.id && !state.loading, modifier = Modifier.fillMaxWidth()) { Text("Rota bul") }
            StateNotice(state)
        }
        state.result?.let { result ->
            item { Freshness(result) }
            val routes = parseJourneys(result.objectData)
            if (routes.isEmpty()) item { Text("Bu seçim için rota bulunamadı.") }
            items(routes) { route -> RouteCard(route) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
@Composable
private fun RouteCard(route: JourneyRoute) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${route.depart ?: "?"} → ${route.arrive ?: "?"}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${route.legs.sumOf { it.minutes }} dk", fontWeight = FontWeight.SemiBold)
            }
            Text(listOfNotNull(
                if (route.transfers == 0) "Aktarmasız" else "${route.transfers} aktarma",
                route.walkingMeters.takeIf { it > 0 }?.let { "$it m yürüme" },
            ).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            route.legs.forEach { leg ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (leg.walking) Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.DirectionsWalk, "Yürüme", Modifier.padding(8.dp))
                    } else CodeBadge(leg.code)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(if (leg.walking) "Yürü · ${leg.meters} m" else "${leg.from} → ${leg.to}", style = MaterialTheme.typography.bodyMedium)
                        Text(listOfNotNull(leg.depart?.let { d -> leg.arrive?.let { "$d → $it" } ?: d }, if (leg.walking) leg.to.takeIf { it.isNotBlank() }?.let { "$it durağına" } else null)
                            .joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Timetables(result: ApiResult) {
    var day by rememberSaveable { mutableStateOf("WORKDAY") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kalkış tarifesi", fontWeight = FontWeight.SemiBold)
        Text("Saatler hattın kalkış noktasına aittir. Ara duraktaki varış saati değildir.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("WORKDAY" to "Hafta içi", "SATURDAY" to "Cumartesi", "SUNDAY" to "Pazar").forEach { (key, name) -> FilterChip(day == key, { day = key }, { Text(name) }) }
        }
        val tables = runCatching { result.objectData.requiredArray("timeTable").objects() }.getOrDefault(emptyList())
        tables.forEach { table ->
            Text("${table.optString("routeCode")} · Güzergâh ${table.optInt("routeType")}", style = MaterialTheme.typography.titleMedium)
            Text(table.optString("routeName"), style = MaterialTheme.typography.bodySmall)
            val times = runCatching { table.optJSONObject("lineSchedules")?.array(day)?.texts().orEmpty() }.getOrDefault(emptyList())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                times.forEach { time -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(8.dp)) { Text(time, Modifier.padding(8.dp)) } }
            }
            if (times.isEmpty()) Text("Bu gün için sefer saati bildirilmemiş.")
        }
    }
}

@Composable
private fun MoreScreen(onSheet: (String) -> Unit) {
    val uri = LocalUriHandler.current
    Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(16.dp), color = colorResource(R.color.ic_launcher_background)) {
                Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(56.dp), tint = Color.Unspecified)
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text("Maraş Ulaşım", style = MaterialTheme.typography.titleMedium)
                Text("Sürüm ${BuildConfig.VERSION_NAME}${if (BuildConfig.LITE) " · lite" else ""}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            MenuRow(Icons.Outlined.Settings, "Ayarlar", "Tema, harita ve durak") { onSheet("settings") }
            MenuRow(Icons.Outlined.NotificationsActive, "Bildirimler", "Takip, varış uyarısı ve hatırlatmalar") { onSheet("notifications") }
            MenuRow(Icons.Outlined.Campaign, "Duyurular", "Yol ve güzergâh değişiklikleri") { onSheet("announcements") }
        }
        Panel(Modifier.fillMaxWidth()) {
            MenuRow(Icons.Outlined.Code, "Kaynak kodu", "GitHub · maras-ulasim") { uri.openUri(REPO_URL) }
            MenuRow(Icons.Outlined.Api, "Ulaşım API'si", "Kendi uygulaman için ücretsiz") { uri.openUri(API_DOCS_URL) }
            MenuRow(Icons.Outlined.Terminal, "API'nin kaynak kodu", "GitHub · kahramankart-ulasim-api") { uri.openUri(API_REPO_URL) }
        }
        Text("Bağımsız bir uygulamadır; Belediye'nin ya da Kahramankart'ın resmî uygulaması değildir.\n" +
            "Harita: MapLibre, OpenFreeMap, OpenStreetMap. Hat ve sefer verisi: Pallium / Kahramankart.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
    }
}
/** Diğer > Ayarlar. Seçimler cihazda saklanır. Bölümler kart içinde; düz liste yerine. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(settings: Settings, vm: TransportViewModel, onDismiss: () -> Unit) {
    val updateVm: UpdateViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val updateState by updateVm.state.collectAsState()
    // Model ilk kez okunuyorsa sıkıştırılmış dosya açılıp ayrıştırılır: ana iş parçacığında yapılmaz
    val offlineInfo by produceState("…") { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.offlineInfo } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ayarlar", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            SettingsGroup("Görünüm") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tema", style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { i, mode ->
                            SegmentedButton(selected = settings.themeMode == mode, onClick = { vm.themeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size)) { Text(mode.title) }
                        }
                    }
                }
                SettingSwitch(Icons.Outlined.DarkMode, "Koyu harita", "Koyu temada harita da koyu olur", settings.darkMap, vm::darkMap)
            }
            SettingsGroup("Harita") {
                SettingSwitch(Icons.Outlined.DirectionsBus, "Otobüsleri göster", "Haritadaki hatların otobüsleri canlı görünür", settings.showVehicles, vm::showVehicles)
                SettingSwitch(Icons.Outlined.MyLocation, "Dokununca izle", "Duraktaki otobüse dokununca ayrıntı yerine harita açılır ve yalnız o otobüs görünür", settings.trackOnTap, vm::trackOnTap)
                StopRangeSetting(settings.stopRangeMeters, settings.showAllStops, vm::stopRangeMeters, vm::showAllStops)
                if (OfflineMap.available) OfflineMapRow()
            }
            SettingsGroup("Durak") {
                SettingSwitch(Icons.Outlined.StarOutline, "Sadece favori hatlar", "Durakta yalnız favori hatlarının otobüsleri listelenir", settings.favoritesOnly, vm::favoritesOnly)
            }
            SettingsGroup("Varış süreleri") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Süreler düzeltilmiş gösterilir. Kaynağın verdiği süre otobüsün durakta ve trafikte beklemesini hesaba katmıyor, " +
                        "bu yüzden genelde erken kalıyor. Uygulama bunu ölçülmüş otobüs varışlarına göre düzeltiyor. " +
                        "Otobüs ayrıntısında \"en erken\" süreyi de görürsün.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Bağlantı yoksa son canlı veriden geri sayılır; 15 dakikadan eskiyse tarifeden tahmin edilir ($offlineInfo).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SettingsGroup("Güncelleme") {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Sürüm ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                        updateState.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    OutlinedButton(onClick = updateVm::checkNow, enabled = !updateState.checking) {
                        if (updateState.checking) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                        Text("Denetle")
                    }
                }
            }
        }
    }
}
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
    Panel(Modifier.fillMaxWidth(), content = content)
}
@Composable
private fun SettingSwitch(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Switch) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
/** Çevrimdışı Maraş haritası: durum, boyut ve tek düğme. İndirmeyi kullanıcı başlatır (karo sunucusunun koşulu, bkz. MarasRegion). */
@Composable
private fun OfflineMapRow() {
    val context = LocalContext.current
    val state by OfflineMap.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { OfflineMap.load(context) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Map, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Çevrimdışı Maraş haritası", style = MaterialTheme.typography.titleSmall)
            Text(regionLine(state), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (state.phase) {
            RegionPhase.NONE, RegionPhase.FAILED -> OutlinedButton(onClick = { OfflineMap.download(context) }) { Text("İndir") }
            RegionPhase.READY -> OutlinedButton(onClick = { OfflineMap.delete(context) }) { Text("Sil") }
            else -> OutlinedButton(onClick = { OfflineMap.delete(context) }) { Text("Vazgeç") }
        }
    }
}
private val STOP_RANGE_PRESETS = listOf(300, 750, 1500, 3000)
/** Haritada hangi duraklar çizilsin: hepsi ya da konumun çevresindeki bir çap (eski telefonlarda harita hafifler). */
@Composable
private fun StopRangeSetting(current: Int, showAll: Boolean, onChange: (Int) -> Unit, onShowAll: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Haritadaki duraklar", style = MaterialTheme.typography.titleSmall)
        Text("Bütün duraklar uygulamanın içinde, internet harcamaz. Telefon yavaşsa çevrendekilerle sınırla.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = showAll, onClick = { onShowAll(true) }, label = { Text("Hepsi") })
            STOP_RANGE_PRESETS.forEach { meters ->
                FilterChip(selected = !showAll && meters == current, onClick = { onShowAll(false); onChange(meters) },
                    label = { Text(when { meters < 1000 -> "$meters m"; meters % 1000 == 0 -> "${meters / 1000} km"; else -> "${meters / 1000},${meters % 1000 / 100} km" }) })
            }
        }
    }
}
@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
private fun ReminderDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var reminders by remember { mutableStateOf(Reminders.list(context)) }
    var title by rememberSaveable { mutableStateOf("") }
    var hour by rememberSaveable { mutableIntStateOf(7) }
    var minute by rememberSaveable { mutableIntStateOf(30) }
    var days by rememberSaveable { mutableStateOf(listOf(1, 2, 3, 4, 5)) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Reminder?>(null) }
    fun save(item: Reminder) { Reminders.save(context, item); reminders = Reminders.list(context); title = ""; error = null }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.let(::save) else error = "Bildirim izni verilmedi. Hatırlatma kaydedilmedi."
        pending = null
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Hatırlatmalar", style = MaterialTheme.typography.titleLarge)
            Text("Android, pil tasarrufu için hatırlatmayı birkaç dakika geciktirebilir.", style = MaterialTheme.typography.bodySmall)
            reminders.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.Medium)
                        Text(String.format(Locale.ROOT, "%02d:%02d", item.hour, item.minute) + " · " + item.days.sorted().joinToString(" ") { listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")[it - 1] }, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { Reminders.delete(context, item); reminders = Reminders.list(context) }) { Icon(Icons.Outlined.DeleteOutline, "${item.title} hatırlatmasını sil") }
                }
            }
            OutlinedTextField(title, { title = it.take(80) }, modifier = Modifier.fillMaxWidth(), label = { Text("Hatırlatma adı") }, placeholder = { Text("Örneğin okula çıkış") }, singleLine = true)
            OutlinedButton(onClick = { TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show() }) { Text(String.format(Locale.ROOT, "%02d:%02d", hour, minute)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz").forEachIndexed { index, label ->
                    val day = index + 1
                    FilterChip(day in days, { days = if (day in days) days - day else days + day }, { Text(label) })
                }
            }
            error?.let { Notice(it) }
            Button(onClick = {
                val item = Reminder(title = title.trim(), hour = hour, minute = minute, days = days.toSet())
                when {
                    Build.VERSION.SDK_INT >= 33 && !Reminders.enabled(context) -> { pending = item; permission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    !Reminders.enabled(context) -> error = "Bildirimler kapalı. Telefon ayarlarından Maraş Ulaşım bildirimlerini aç."
                    else -> save(item)
                }
            }, enabled = title.isNotBlank() && days.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Hatırlatma ekle") }
            TextButton(onClick = { openNotificationSettings(context) }) { Text("Bildirim ayarlarını aç") }
        }
    }
}
