package com.uzaylikafasi.marasulasim

import android.app.Application
import com.uzaylikafasi.marasulasim.data.DiskCache
import com.uzaylikafasi.marasulasim.data.LocalStore
import com.uzaylikafasi.marasulasim.data.ModelStore
import com.uzaylikafasi.marasulasim.data.ModelUpdater
import com.uzaylikafasi.marasulasim.data.OfflineProvider
import com.uzaylikafasi.marasulasim.data.TransportApi
import com.uzaylikafasi.marasulasim.data.TransportRepository
import com.uzaylikafasi.marasulasim.data.TrafficLights
import java.io.File

class TransportApplication : Application() {
    val store by lazy { LocalStore(this) }
    val lights by lazy { TrafficLights(this) }
    val api by lazy { TransportApi() }
    val modelStore by lazy {
        ModelStore(File(filesDir, "offline"), { assets.open("offline-model.json.gz") }, { assets.open("offline-model-meta.json") })
    }
    val modelUpdater by lazy { ModelUpdater(api, modelStore) }
    val repository by lazy { TransportRepository(api, DiskCache(this), OfflineProvider({ modelStore.model() }), online = ::online) }
    /** Durak varışlarının ortak kaynağı (widget, sabit bildirim, uygulama): aynı durağa tek istek, son yanıt diskte. */
    val arrivals by lazy { com.uzaylikafasi.marasulasim.data.StopArrivals({ id -> repository.fetch(com.uzaylikafasi.marasulasim.data.DEFAULT_SERVER, "", "/v1/stops/$id", true) }, File(filesDir, "varis")) }
    private val connectivity by lazy { getSystemService(android.net.ConnectivityManager::class.java) }
    /** İnternete çıkan, doğrulanmış bir bağlantı var mı. Bilinmiyorsa var sayılır (yanlışlıkla tahmine düşmesin). */
    fun online(): Boolean = runCatching {
        val cm = connectivity ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)
    override fun onCreate() {
        super.onCreate()
        Reminders.channel(this)
        Reminders.list(this).forEach { Reminders.schedule(this, it) }
        // Tahmin modeli günde bir kez, bağlantı varken güncellenir (küçük dosya).
        OfflineModelWorker.schedule(this)
        // İl haritası ilk açılışta bir kez sıraya girer; tarifesiz Wi-Fi'da iner.
        OfflineMap.autoOnce(this)
        com.uzaylikafasi.marasulasim.data.StopCatalog.preload(this)
    }
}
