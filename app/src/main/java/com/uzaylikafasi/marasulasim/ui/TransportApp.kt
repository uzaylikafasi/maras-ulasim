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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        val estimating by vm.estimating.collectAsStateWithLifecycle()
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
        val stopLines = remember { stopLineCodes(appContext) }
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
            (settings.stops.firstOrNull { it.id == id } ?: catalogStop(appContext, id))?.let { tab = 0; openStop(it) }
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
                        onNearby = { nearbyTitle = null; sheet = "nearby"; vm.prepareNearby(); onNearby() }, onLocate = onLocate,
                        onPlace = { name, at -> nearbyTitle = name; sheet = "nearby"; vm.nearby(at.latitude, at.longitude) })
                    1 -> SearchScreen(query, onQuery = { query = it; vm.search(it) }, search, settings, vm::favorite, vm::favorite,
                        { stop ->
                            val choosing = choosingOrigin
                            if (choosing == null) openStop(stop) else {
                                if (choosing) origin = stop else destination = stop
                                choosingOrigin = null; vm.clearJourney(); tab = 2
                            }
                        }, onSelect = vm::select, onLine = { openedLine = it }, onNearby = { nearbyTitle = null; sheet = "nearby"; vm.prepareNearby(); onNearby() },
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
                    // Sadece favorilerim: yalnız favori hat numaralarının otobüsleri (seçim hatırlanır)
                    val onlyFavorites = settings.favoritesOnly && settings.favoriteCodes.isNotEmpty()
                    FilterChip(selected = settings.favoritesOnly, onClick = { vm.favoritesOnly(!settings.favoritesOnly) },
                        label = { Text("Sadece favorilerim") },
                        leadingIcon = { Icon(if (settings.favoritesOnly) Icons.Outlined.Star else Icons.Outlined.StarOutline, null, Modifier.size(18.dp)) })
                    if (settings.favoritesOnly && settings.favoriteCodes.isEmpty()) Text("Henüz favori hattın yok. Yukarıdaki hat numarasına basılı tut.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StateNotice(detail)
                    detail.result?.let { result ->
                        if (result.offline) OfflineNotice(result)
                        val buses = runCatching { result.objectData.requiredArray("buses") }.getOrNull()
                        val all = runCatching { buses?.let(::parseArrivals) }.getOrNull().orEmpty()
                        val arrivals = if (onlyFavorites) all.filter { it.code in settings.favoriteCodes } else all
                        if (buses == null) Text("Yaklaşan araç bilgisi okunamadı.")
                        else if (arrivals.isEmpty() && all.isNotEmpty()) EmptyHint(Icons.Outlined.StarOutline, "Favori hatlarından yaklaşan otobüs yok", "${all.size} başka otobüs geliyor. Hepsini görmek için Sadece favorilerim'i kapat.")
                        else if (arrivals.isEmpty()) EmptyHint(Icons.Outlined.Schedule, "Şu an yaklaşan otobüs görünmüyor", "Biraz sonra yenile.")
                        val lineStopIds by vm.lineStopIds.collectAsState()
                        LaunchedEffect(stop.id, arrivals.map { it.lineId }.toSet(),settings.stopPad,settings.lightPad) { if(settings.stopPad || settings.lightPad) vm.prefetchLineStops(arrivals.map { it.lineId }.toSet()) }
                        // Otobüse dokununca (ayarlardan açıksa) haritada yalnız o otobüs izlenir
                        val track: ((Arrival) -> Unit)? = if (settings.trackOnTap) { a -> vm.track(a, stop); tab = 0; openedStop = null; vm.clearDetail() } else null
                        val liveBuses by vm.stopVehicles.collectAsState()
                        val now = System.currentTimeMillis()
                        val rows = arrivals.map { arrival ->
                            val lineStopList = lineStopIds[arrival.lineId]
                            val between = stopsBetween(lineStopList?.map { it.id }, arrival.nextStopId, stop.id)
                            // Yol: otobüsün konumu (biliniyorsa) → sıradaki durak → … → bu durak; üstündeki ışıklar sayılır
                            val path = if (between == null || lineStopList == null) emptyList() else {
                                val from = lineStopList.indexOfFirst { it.id == arrival.nextStopId }
                                listOfNotNull(liveBuses[arrival.plate]?.coordinate) + lineStopList.subList(from, from + between + 1)
                                    .mapNotNull { st -> st.latitude?.let { lat -> st.longitude?.let { Coordinate(lat, it) } } }
                            }
                            Triple(arrival, between, vm.lightLearner.lightsAlong(path))
                        // Paylar eklenince sıra değişebilir: en erken gelen üstte
                        }.sortedBy { (a, between, lights) -> secondsOf(a)?.let { it + padSeconds(between, settings.stopPad, lights, settings.lightPad) } ?: Int.MAX_VALUE }
                        // Kalabalık duraklarda ilk 3 otobüs; gerisi "Tümünü göster" ile açılır
                        val shown = if (showAllArrivals) rows else rows.take(3)
                        shown.forEachIndexed { index, (arrival, between, lights) -> AnimatedListItem(index) {
                            ArrivalCard(arrival, between, lights, vm.lightLearner.waitingAtLight(arrival.plate, now), settings, result.offline,
                                { if (settings.trackOnTap && arrival.plate.isNotBlank()) track?.invoke(arrival) else openedArrival = stop to arrival })
                        } }
                        if (rows.size > 3) TextButton(onClick = { showAllArrivals = !showAllArrivals }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (showAllArrivals) "Daha az göster" else "Tümünü göster · ${rows.size} otobüs")
                            Icon(if (showAllArrivals) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.padding(start = 4.dp))
                        }
                        Freshness(result)
                        if (arrivals.isNotEmpty()) Text(if (settings.trackOnTap) "Süreler kaynağın tahminidir. Otobüse dokun, haritada izle." else "Süreler kaynağın tahminidir.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        alertSelection?.let { (stop, arrival) -> ArrivalAlertDialog(stop,arrival) { alertSelection=null } }
        openedArrival?.let { (stop, arrival) ->
            AlertDialog(onDismissRequest = { openedArrival = null }, title = { Text("${arrival.code} · ${arrival.plate.ifBlank { "Plaka bildirilmedi" }}") },
                text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    arrivalDetails(stop, arrival).forEach { Text(it) }
                    TextButton(enabled=arrival.plate.isNotBlank() && arrival.lineId.toLongOrNull()!=null,
                        onClick={ alertSelection=stop to arrival; openedArrival=null }) { Text("Varış uyarısı") }
                    Text("Süreler kaynağın tahminidir.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.track(arrival, stop); tab = 0; openedStop = null; openedArrival = null; vm.clearDetail() }) { Text("Haritada izle") }
                } }, confirmButton = { TextButton(onClick = { openedArrival = null }) { Text("Kapat") } })
        }
        openedVehicle?.let { (line, vehicle) ->
            AlertDialog(onDismissRequest = { openedVehicle = null }, title = { Text("${line.code} · ${vehicle.plate}") },
                text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(line.directionName)
                    tracked?.takeIf { it.plate == vehicle.plate }?.let { t ->
                        TextButton(onClick = { openedVehicle = null; openedArrival = t.stop to Arrival(line.code, vehicle.plate, "Süre belirtilmedi", vehicle.nextStop, lineId = line.id.toString()) }) { Text("Durak bilgileri") }
                    }
                    Text("Sonraki durak: ${vehicle.nextStop.ifBlank { "Bildirilmedi" }}")
                    OutlinedButton(onClick = { vm.favoritePlate(vehicle.plate) }) {
                        Icon(if (vehicle.plate in settings.plates) Icons.Outlined.Star else Icons.Outlined.StarOutline, null)
                        Text(if (vehicle.plate in settings.plates) "Favorilerden çıkar" else "Plakayı favorile", Modifier.padding(start = 8.dp))
                    }
                } }, confirmButton = { TextButton(onClick = { openedVehicle = null; openedLine = line }) { Text("Hattın durakları") } },
                dismissButton = { TextButton(onClick = { openedVehicle = null }) { Text("Kapat") } })
        }
        openedLine?.let { line ->
            ModalBottomSheet(onDismissRequest = { openedLine = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                val snapshot = snapshots[line.key]
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text("${line.code} · ${line.directionName}", style = MaterialTheme.typography.titleLarge)
                        Text(line.name, Modifier.padding(vertical = 8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { if (!settings.isOnMap(line.code)) vm.select(line); tab = 0; openedLine = null }) { Text("Haritada izle") }
                            IconButton(onClick = { vm.favorite(line) }) {
                                Icon(if (settings.lines.any { it.key == line.key }) Icons.Outlined.Star else Icons.Outlined.StarOutline, "${line.code} favori")
                            }
                            OutlinedButton(onClick = {
                                sheet = "timetable"; vm.extra("/v1/timetables?line_code=${java.net.URLEncoder.encode(line.code, "UTF-8")}")
                                openedLine = null
                            }) { Text("Sefer saatleri") }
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
                      estimating: Boolean = false, onEstimate: () -> Unit = {}, onMapFailed: () -> Unit = {}) {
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
                follow = tracked?.let { t -> trackedBus?.let { it.coordinate to t.stop } }, onStopClick = onStop, onVehicleClick = onVehicle,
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

/** Gömülü durak listesinden tek durak (widget/bildirimden gelen kimlik için). */
private fun catalogStop(context: android.content.Context, id: Long): Stop? = runCatching {
    val stops = JSONObject(context.assets.open("all-stops.json").bufferedReader().use { it.readText() }).getJSONArray("stops")
    (0 until stops.length()).map { stops.getJSONObject(it) }.firstOrNull { it.getLong("id") == id }
        ?.let { o -> Stop(o.getLong("id"), o.optString("code"), o.optString("name"), o.getDouble("lat"), o.getDouble("lng")) }
}.getOrNull()

/** Gömülü durak listesindeki hat kodları (durak kimliğine göre). */
private fun stopLineCodes(context: android.content.Context): Map<Long, List<String>> = runCatching {
    val stops = JSONObject(context.assets.open("all-stops.json").bufferedReader().use { it.readText() }).getJSONArray("stops")
    (0 until stops.length()).mapNotNull { i ->
        val o = stops.getJSONObject(i)
        o.optJSONArray("lines")?.let { a -> o.getLong("id") to (0 until a.length()).map { a.getString(it) } }
    }.toMap()
}.getOrDefault(emptyMap())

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
private fun ArrivalCard(arrival: Arrival, stopsBetween: Int? = null, lightsAhead: Int = 0, waitingAtLight: Boolean = false,
                        settings: Settings = Settings(), estimate: Boolean = false, onClick: (() -> Unit)? = null) {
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
                val base = secondsOf(arrival)
                val sourceParts = arrivalSourceParts(arrival.remaining, base != null, settings.showSourceTime, stopsBetween, settings.stopPad, lightsAhead, settings.lightPad)
                val meta = listOfNotNull(arrival.plate.takeIf { it.isNotBlank() }, arrival.distance.takeIf { it.isNotBlank() }) + sourceParts
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (arrival.nextStop.isNotBlank() && arrival.nextStop != heading) Text("Sonraki durak: ${arrival.nextStop}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (waitingAtLight && settings.lightPad) Text("Işık yakınında bekliyor", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error)
            }
            ArrivalTime(arrival, stopsBetween, lightsAhead, settings, estimate)
        }
    }
}

/** Sağda büyük dakika; altında verinin türü: canlı (yeşil nokta) ya da tahmin (mor). */
@Composable
private fun ArrivalTime(arrival: Arrival, stopsBetween: Int?, lightsAhead: Int, settings: Settings, estimate: Boolean) {
    val base = secondsOf(arrival)
    val total = base?.let { it + padSeconds(stopsBetween, settings.stopPad, lightsAhead, settings.lightPad) }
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
            Text(if (estimate) "tahmin" else "canlı", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall, color = dot)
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
private fun SearchScreen(query: String, onQuery: (String) -> Unit, state: LoadState, settings: Settings,
                         onFavoriteLine: (Line) -> Unit, onFavoriteStop: (Stop) -> Unit, onStop: (Stop) -> Unit,
                         onSelect: (Line) -> Unit, onLine: (Line) -> Unit, onNearby: () -> Unit, choosing: String? = null) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val results = runCatching { state.result?.objectData?.let(::parseSearch) }.getOrNull()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            choosing?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            OutlinedTextField(query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Hat, durak adı veya numarası") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Close, "Aramayı temizle") } })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Tümü", "Hatlar", "Duraklar").forEachIndexed { index, name -> FilterChip(filter == index, { filter = index }, { Text(name) }) }
            }
            TextButton(onClick = onNearby) { Icon(Icons.Outlined.MyLocation, null); Text("Yakınımdaki duraklar", Modifier.padding(start = 8.dp)) }
            StateNotice(state)
            state.result?.let { Freshness(it) }
        }
        if (query.isBlank()) {
            item { Text("Bir hat veya durak ara", style = MaterialTheme.typography.titleMedium); Text("Örneğin H/1 veya Demokrasi Meydanı.", color = MaterialTheme.colorScheme.secondary) }
            item { LineRow(suggestedLine, settings, { onFavoriteLine(suggestedLine) }, { onSelect(suggestedLine) }, { onLine(suggestedLine) }) }
        } else {
            if (filter != 2) items(results?.lines.orEmpty(), key = { "line-${it.key}" }) { line -> LineRow(line, settings,
                { onFavoriteLine(line) }, { onSelect(line) }, { onLine(line) }) }
            if (filter != 1) items(results?.stops.orEmpty(), key = { "stop-${it.id}" }) { stop -> StopRow(stop,
                settings.stops.any { it.id == stop.id }, { onStop(stop) }, { onFavoriteStop(stop) }) }
            if (results != null && results.lines.isEmpty() && results.stops.isEmpty()) item { Text("Sonuç yok.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (state.result != null && results == null) item { Notice("Arama yanıtı okunamadı. Tekrar dene.") }
        }
        item { Spacer(Modifier.height(16.dp)) }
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
    val built = result.fetchedAt?.let { runCatching { fetchedInstant(it).atZone(ZoneId.of("Europe/Istanbul")).format(DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull() }
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WifiOff, null, Modifier.size(20.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text("Çevrimdışı tahmin", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Text("Canlı veri yok${built?.let { " · $it" }.orEmpty()}. Süreler tarife ve geçmiş ölçümlere dayanır; otobüsün gerçek konumu değildir.",
                    style = MaterialTheme.typography.bodySmall)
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
    Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MenuRow(Icons.Outlined.Settings, "Ayarlar", "Tema, harita ve bildirimler") { onSheet("settings") }
        MenuRow(Icons.Outlined.Campaign, "Duyurular", "Yol ve güzergâh değişiklikleri") { onSheet("announcements") }
        MenuRow(Icons.Outlined.NotificationsActive, "Bildirimler", "Takip, varış uyarıları ve saatli hatırlatmalar") { onSheet("notifications") }
        val uri = LocalUriHandler.current
        MenuRow(Icons.Outlined.Code, "Uygulamanın kaynak kodu", "GitHub · maras-ulasim") { uri.openUri(REPO_URL) }
        MenuRow(Icons.Outlined.Api, "Ulaşım API'si", "Kendi uygulaman için ücretsiz kullan") { uri.openUri(API_DOCS_URL) }
        MenuRow(Icons.Outlined.Terminal, "API'nin kaynak kodu", "GitHub · kahramankart-ulasim-api") { uri.openUri(API_REPO_URL) }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("Maraş Ulaşım · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
        Text("Bağımsız bir ulaşım uygulamasıdır. Belediye veya Kahramankart’ın resmî uygulaması değildir.", style = MaterialTheme.typography.bodySmall)
        Text("Harita: MapLibre · OpenFreeMap · OpenStreetMap\nHat ve sefer verileri: Pallium / Kahramankart", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
    }
}
/** Özellik anahtarları; Diğer > Ayarlar. Seçimler cihazda saklanır. */
@Composable
private fun SettingsSheet(settings: Settings, vm: TransportViewModel, onDismiss: () -> Unit) {
    val updateVm: UpdateViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val updateState by updateVm.state.collectAsState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Ayarlar", style = MaterialTheme.typography.titleLarge)
            Text("Tema", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            ThemeMode.entries.forEach { mode ->
                ListItem(headlineContent = { Text(mode.title) }, supportingContent = { Text(mode.subtitle) },
                    leadingContent = { RadioButton(selected = settings.themeMode == mode, onClick = null) },
                    modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { vm.themeMode(mode) })
            }
            SettingSwitch(Icons.Outlined.Map, "Koyu temada koyu harita", "Varsayılan açık. Kapatırsan harita koyu temada da açık renkli kalır", settings.darkMap, vm::darkMap)
            Text("Bağlantı yokken", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            Text("Canlı veri 3 saniyede gelmezse son kayıt ya da tarifeden tahmin gösterilir, canlı veri gelince yerine geçer. Tahmin modeli: ${vm.offlineInfo}.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Text("Varış süresi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            SettingSwitch(Icons.Outlined.Info, "Kaynak süresi", "Kaynağın verdiği çiğ süreyi göster (durak/ışık payı eklenmeden)", settings.showSourceTime, vm::showSourceTime)
            SettingSwitch(Icons.Outlined.Timer, "Durak payı", "Deneysel: arada kalan her durak için $SECONDS_PER_STOP sn eklenir ve kaç durak olduğunu gösterir", settings.stopPad, vm::stopPad)
            val known = remember { vm.lightLearner.lights().size }
            SettingSwitch(Icons.Outlined.Traffic, "Kırmızı ışık payı",
                "Deneysel: yoldaki her ışık için $LIGHT_WAIT_SECONDS sn eklenir ve kaç ışık olduğunu gösterir. Işıklar, durak dışında duran otobüslerden öğrenilir ($known ışık biliniyor)",
                settings.lightPad, vm::lightPad)
            Text("Harita", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            SettingSwitch(Icons.Outlined.DirectionsBus, "Otobüsleri göster", "Seçili hatların canlı otobüsleri", settings.showVehicles, vm::showVehicles)
            SettingSwitch(Icons.Outlined.MyLocation, "Dokununca otobüsü izle", "Duraktaki otobüse dokununca haritada yalnız o görünür", settings.trackOnTap, vm::trackOnTap)
            StopRangeSetting(settings.stopRangeMeters, settings.showAllStops, vm::stopRangeMeters, vm::showAllStops)
            Text("Durak", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            SettingSwitch(Icons.Outlined.StarOutline, "Sadece favorilerim", "Durakta yalnız favori hatların otobüsleri", settings.favoritesOnly, vm::favoritesOnly)
            Text("Uygulama güncellemesi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            ListItem(headlineContent = { Text("Kurulu sürüm") },
                supportingContent = { Text(BuildConfig.VERSION_NAME) }, leadingContent = { Icon(Icons.Outlined.Info, null) })
            OutlinedButton(onClick = updateVm::checkNow, enabled = !updateState.checking,
                modifier = Modifier.padding(horizontal = 16.dp)) {
                if(updateState.checking) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Güncellemeyi kontrol et")
            }
            updateState.message?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp)) }
        }
    }
}
@Composable
private fun SettingSwitch(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(headlineContent = { Text(title) }, supportingContent = { Text(subtitle) }, leadingContent = { Icon(icon, null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Switch) { onChange(!checked) })
}
private val STOP_RANGE_PRESETS = listOf(300, 750, 1500, 3000)
/** Haritada en az kaç metre çaptaki duraklar yüklensin; seçenekler az veri/pil ile daha geniş görünüm arasında. */
@Composable
private fun StopRangeSetting(current: Int, showAll: Boolean, onChange: (Int) -> Unit, onShowAll: (Boolean) -> Unit) {
    ListItem(headlineContent = { Text("Harita durak menzili") },
        supportingContent = { Text("Maraş'ın tüm durakları tek, küçük bir yerel dosyada; \"Tümü\" ekstra veri harcamaz. Daha küçük menzil yalnız eski/zayıf telefonlarda haritayı hafifletir.") },
        leadingContent = { Icon(Icons.Outlined.Map, null) })
    Row(Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = showAll, onClick = { onShowAll(true) }, label = { Text("Tümü") })
        STOP_RANGE_PRESETS.forEach { meters ->
            val selected = !showAll && meters == current
            FilterChip(selected = selected, onClick = { onShowAll(false); onChange(meters) },
                label = { Text(if (meters >= 1000) "${meters / 1000} km" else "$meters m") })
        }
    }
}
@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, click: () -> Unit) {
    ListItem(headlineContent = { Text(title) }, supportingContent = { Text(subtitle) }, leadingContent = { Icon(icon, null) },
        trailingContent = { Icon(Icons.Outlined.ChevronRight, null) }, modifier = Modifier.clickable(onClick = click))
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
