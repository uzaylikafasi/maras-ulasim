package com.uzaylikafasi.marasulasim.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.uzaylikafasi.marasulasim.TransportApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Widget yenileme. Android arka planda en sık 15 dakikada bir izin verir; bu yüzden ayrıca: Yenile düğmesi,
 * uygulama açıkken harita yenilendikçe ve durak bildirime sabitliyken her yoklamada widget'lar da güncellenir.
 * Aynı durağı gösteren widget'lar ve bildirim tek isteği paylaşır (StopArrivals).
 */
object WidgetRefresh {
    private const val NAME = "widget-refresh"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
    fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(NAME)

    private suspend fun stopIds(context: Context) = GlanceAppWidgetManager(context).getGlanceIds(StopWidget::class.java)
    private suspend fun favoriteIds(context: Context) = GlanceAppWidgetManager(context).getGlanceIds(FavoriteStopsWidget::class.java)

    suspend fun hasWidgets(context: Context) = stopIds(context).isNotEmpty() || favoriteIds(context).isNotEmpty()

    private suspend fun stopOf(context: Context, id: GlanceId): Long? =
        getAppWidgetState(context, PreferencesGlanceStateDefinition, id)[W.KEY_STOP]

    private suspend fun fetch(context: Context, stopId: Long, force: Boolean) {
        try { (context.applicationContext as TransportApplication).arrivals.get(stopId, force) }
        catch (e: CancellationException) { throw e } catch (_: Exception) { /* son kayıt "veri eski" olarak kalır */ }
    }

    /** Bütün widget'lar: her durak bir kez sorulur. */
    suspend fun refreshAll(context: Context, force: Boolean = false) {
        val stopWidgets = stopIds(context).map { it to stopOf(context, it) }
        val favorites = favoriteIds(context)
        val favoriteStops = if (favorites.isEmpty()) emptyList()
            else (context.applicationContext as TransportApplication).store.settings.first().stops.take(FavoriteStopsWidget.MAX).map { it.id }
        (stopWidgets.mapNotNull { it.second } + favoriteStops).distinct().forEach { fetch(context, it, force) }
        stopWidgets.forEach { StopWidget().update(context, it.first) }
        favorites.forEach { FavoriteStopsWidget().update(context, it) }
    }

    /** Ağa gitmeden yeniden çiz (uygulama açıkken): dakikalar son veriye göre güncellenir. */
    suspend fun redrawAll(context: Context) {
        stopIds(context).forEach { StopWidget().update(context, it) }
        favoriteIds(context).forEach { FavoriteStopsWidget().update(context, it) }
    }

    /** Yalnız bu durağı gösteren widget'lar (veri zaten alınmışken, ör. sabit bildirim yoklamasında). */
    suspend fun showStop(context: Context, stopId: Long) {
        stopIds(context).filter { stopOf(context, it) == stopId }.forEach { StopWidget().update(context, it) }
        favoriteIds(context).forEach { FavoriteStopsWidget().update(context, it) }
    }

    /** Tek widget: Yenile düğmesi. */
    suspend fun refreshOne(context: Context, id: GlanceId) {
        if (id in favoriteIds(context)) {
            (context.applicationContext as TransportApplication).store.settings.first().stops.take(FavoriteStopsWidget.MAX).forEach { fetch(context, it.id, true) }
            FavoriteStopsWidget().update(context, id)
        } else {
            stopOf(context, id)?.let { fetch(context, it, true) }
            StopWidget().update(context, id)
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = WidgetRefresh.refreshOne(context, glanceId)
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!WidgetRefresh.hasWidgets(applicationContext)) { WidgetRefresh.cancel(applicationContext); return Result.success() }
        WidgetRefresh.refreshAll(applicationContext)
        return Result.success()
    }
}
