package com.uzaylikafasi.marasulasim

import android.content.Context
import android.os.SystemClock
import androidx.work.*
import com.uzaylikafasi.marasulasim.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.*
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Kahramanmaraş haritasını MapLibre'nin çevrimdışı bölge indirmesiyle telefona kaydeder (sınırlar: [MarasRegion]).
 * İlk açılışta kendiliğinden ([autoOnce]) ya da Ayarlar'dan başlar; iş ölçüsüz Wi-Fi bekler, yarım kalırsa kaldığı yerden
 * sürer, bitince yeniden inmez.
 */
object OfflineMap {
    const val available = BuildConfig.CEVRIMDISI_MARAS
    private const val WORK = "cevrimdisi-harita"
    /** İndirilen stilin harita veritabanındaki adı; ağda böyle bir adres yok, içeriğini [run] yazar. */
    private const val STYLE_URL = "https://maras-ulasim.invalid/cevrimdisi-harita.json"
    private val REGION_NAME = "maras-1".toByteArray()
    private const val YEAR_2100 = 4_102_444_800L
    private val scope = MainScope()
    private val _state = MutableStateFlow(RegionState())
    val state: StateFlow<RegionState> = _state.asStateFlow()

    private fun prefs(c: Context) = c.getSharedPreferences("cevrimdisi-harita", Context.MODE_PRIVATE)
    private fun wanted(c: Context) = prefs(c).getBoolean("istendi", false)
    private fun finished(c: Context) = prefs(c).getLong("bitti", 0)

    /** Kayıtlı durumu okur; "telefonda" yazıyor ama bölge silinmişse kaydı düzeltir. */
    fun load(context: Context) {
        val c = context.applicationContext
        if (_state.value.phase == RegionPhase.DOWNLOADING && wanted(c)) return
        val p = prefs(c)
        val bytes = p.getLong("boyut", 0)
        _state.value = when {
            finished(c) > 0 -> RegionState(RegionPhase.READY, bytes = bytes, finishedAt = finished(c))
            wanted(c) -> RegionState(RegionPhase.WAITING, bytes = bytes)
            else -> RegionState(if (p.getBoolean("olmadi", false)) RegionPhase.FAILED else RegionPhase.NONE)
        }
        if (finished(c) > 0) scope.launch {
            runCatching { if (find(manager(c)) == null) { prefs(c).edit().clear().apply(); _state.value = RegionState() } }
        }
    }

    /** Kurulumdan sonra yalnız bir kez kendiliğinden başlatır; kullanıcı vazgeçer ya da silerse yeniden başlatmaz. */
    fun autoOnce(context: Context) {
        if (!available || !BuildConfig.CEVRIMDISI_OTOMATIK) return
        // Ayrı dosya: indirme kaydı silinince bu işaret kalmalı
        val once = context.applicationContext.getSharedPreferences("cevrimdisi-harita-otomatik", Context.MODE_PRIVATE)
        if (once.getBoolean("basladi", false)) return
        download(context)
        once.edit().putBoolean("basladi", true).apply()
    }

    fun download(context: Context) {
        val c = context.applicationContext
        if (finished(c) > 0 || wanted(c)) return
        prefs(c).edit().clear().putBoolean("istendi", true).apply()
        _state.value = RegionState(RegionPhase.WAITING)
        WorkManager.getInstance(c).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<OfflineMapWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES).build())
    }

    fun delete(context: Context) {
        val c = context.applicationContext
        prefs(c).edit().clear().apply()
        WorkManager.getInstance(c).cancelUniqueWork(WORK)
        _state.value = RegionState()
        scope.launch { runCatching { find(manager(c))?.let { remove(it) } } }
    }

    /** Bölge telefondaysa haritanın stili indirilen karolara sabitlenir: internet gidince stil değişmez, harita kırpışmaz. */
    fun style(context: Context, asset: String): String? {
        if (!available || finished(context) == 0L) return null
        val tileJson = prefs(context).getString("karo", null) ?: return null
        return runCatching { MarasRegion.pinnedStyle(context.assets.open(asset).bufferedReader().use { it.readText() }, tileJson) }.getOrNull()
    }

    private fun manager(c: Context): OfflineManager { MapLibre.getInstance(c); return OfflineManager.getInstance(c) }
    private suspend fun find(m: OfflineManager): OfflineRegion? = suspendCancellableCoroutine { k ->
        m.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) { if (k.isActive) k.resume(offlineRegions?.firstOrNull { it.metadata.contentEquals(REGION_NAME) }) }
            override fun onError(error: String) { if (k.isActive) k.resumeWithException(DataException(error)) }
        })
    }
    private suspend fun create(m: OfflineManager, pixelRatio: Float): OfflineRegion = suspendCancellableCoroutine { k ->
        val box = LatLngBounds.from(ServiceArea.MAX_LATITUDE, ServiceArea.MAX_LONGITUDE, ServiceArea.MIN_LATITUDE, ServiceArea.MIN_LONGITUDE)
        m.createOfflineRegion(OfflineTilePyramidRegionDefinition(STYLE_URL, box, 0.0, MarasRegion.MAX_ZOOM.toDouble(), pixelRatio, false), REGION_NAME,
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) { if (k.isActive) k.resume(offlineRegion) }
                override fun onError(error: String) { if (k.isActive) k.resumeWithException(DataException(error)) }
            })
    }
    private suspend fun remove(r: OfflineRegion): Unit = suspendCancellableCoroutine { k ->
        r.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() { if (k.isActive) k.resume(Unit) }
            override fun onError(error: String) { if (k.isActive) k.resumeWithException(DataException(error)) }
        })
    }

    /** SHORT: tur bitti ama karolar belirgin eksik. STALLED: uzun süre ilerlemedi (zayıf bağlantı da olabilir, vazgeçirmez). */
    private enum class End { DONE, LATER, SHORT, STALLED, OVER_LIMIT }

    /** İşin bir turu; ana iş parçacığında çağrılır. true: bitti (ya da artık istenmiyor), false: sonra sürdür. */
    internal suspend fun run(app: TransportApplication): Boolean {
        if (!available || !wanted(app) || finished(app) > 0) return true
        val p = prefs(app)
        _state.value = RegionState(RegionPhase.DOWNLOADING, bytes = p.getLong("boyut", 0))
        try {
            // Karo adresi bir kez alınıp saklanır: yarım kalan indirme aynı sürümle sürer
            val saved = p.getString("karo", null)
            // Önceki tur eksik bittiyse ya da ilerlemediyse sunucu o sürümü kaldırmış olabilir: adres yeniden sorulur
            val tileJson = saved?.takeIf { p.getInt("eksik", 0) == 0 } ?: String(app.api.download(MarasRegion.TILE_HOST, "", "/planet", 300_000), Charsets.UTF_8)
                .also { if (wanted(app) && MarasRegion.newTiles(saved, it)) p.edit().putString("karo", it).putBoolean("yeni", saved != null).remove("eksik").apply() }
                .let { if (saved != null && !MarasRegion.newTiles(saved, it)) saved else it }
            val style = withContext(Dispatchers.IO) { MarasRegion.pinnedStyle(app.assets.open("harita/gunduz.json").bufferedReader().use { it.readText() }, tileJson) }
            if (!wanted(app)) return true
            val m = manager(app)
            if (p.getBoolean("yeni", false)) { find(m)?.let { remove(it) }; p.edit().remove("yeni").remove("boyut").apply() } // eski sürümün yarım bölgesi
            m.putResourceWithUrl(STYLE_URL, style.toByteArray(), 0, YEAR_2100, null, false)
            val region = find(m) ?: create(m, app.resources.displayMetrics.density)
            return when (follow(app, region)) {
                End.DONE -> { p.edit().putLong("bitti", System.currentTimeMillis()).putBoolean("istendi", false).apply(); true }
                End.OVER_LIMIT -> { p.edit().clear().putBoolean("olmadi", true).apply(); remove(region); true }
                End.LATER -> false
                End.STALLED -> { if (wanted(app)) p.edit().putInt("eksik", maxOf(1, p.getInt("eksik", 0))).apply(); false }
                End.SHORT -> {
                    val times = p.getInt("eksik", 0) + 1
                    if (times < MarasRegion.MAX_SHORT_RUNS) { if (wanted(app)) p.edit().putInt("eksik", times).apply(); false }
                    else { p.edit().clear().putBoolean("olmadi", true).apply(); remove(region); true }
                }
            }
        } finally {
            // Bitiş, iptal, bağlantı kaybı ya da hata: yazı "iniyor"da kalmasın
            _state.value = RegionState()
            load(app)
        }
    }

    private suspend fun follow(app: Context, region: OfflineRegion): End = coroutineScope {
        val end = CompletableDeferred<End>()
        var moved = SystemClock.elapsedRealtime()
        var serverErrors = 0
        var bytes = 0L
        region.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                if (end.isCompleted || !wanted(app)) return
                moved = SystemClock.elapsedRealtime()
                bytes = status.completedResourceSize
                _state.value = RegionState(RegionPhase.DOWNLOADING, status.completedResourceCount, status.requiredResourceCount, bytes)
                when {
                    bytes > MarasRegion.MAX_BYTES || status.completedTileCount > MarasRegion.MAX_TILES -> end.complete(End.OVER_LIMIT)
                    // Sunucuda bulunamayan karolar atlanır; belirgin eksikle "bitti" denmez
                    status.isComplete && status.isRequiredResourceCountPrecise ->
                        end.complete(if (status.completedTileCount >= MarasRegion.tileCount() * 95L / 100) End.DONE else End.SHORT)
                }
            }
            // Bağlantı hatasında MapLibre kendisi yeniden dener; sunucu "meşgul" diyorsa ara verilir
            override fun onError(error: OfflineRegionError) {
                if (error.reason == OfflineRegionError.REASON_SERVER && ++serverErrors >= 3) end.complete(End.LATER)
            }
            override fun mapboxTileCountLimitExceeded(limit: Long) { end.complete(End.OVER_LIMIT) }
        })
        region.setDownloadState(OfflineRegion.STATE_ACTIVE)
        val watch = launch { while (true) { delay(15_000); if (SystemClock.elapsedRealtime() - moved > 90_000) end.complete(End.STALLED) } }
        try { end.await() } finally {
            watch.cancel()
            region.setObserver(null)
            region.setDownloadState(OfflineRegion.STATE_INACTIVE)
            if (wanted(app) && bytes > 0) prefs(app).edit().putLong("boyut", bytes).apply()
        }
    }
}

class OfflineMapWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        try { if (OfflineMap.run(applicationContext as TransportApplication)) Result.success() else Result.retry() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { Result.retry() }
    }
}
