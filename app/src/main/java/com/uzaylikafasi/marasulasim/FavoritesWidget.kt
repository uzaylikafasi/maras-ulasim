package com.uzaylikafasi.marasulasim

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.uzaylikafasi.marasulasim.widget.FavoriteStopsWidget
import com.uzaylikafasi.marasulasim.widget.WidgetRefresh

/** Sınıf adı 1.x'ten beri aynı: ana ekrana önceden konmuş widget'lar güncellemeden sonra da çalışır. */
class FavoritesWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FavoriteStopsWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetRefresh.schedule(context) }

    companion object {
        /** Uygulama açıkken harita yenilendikçe çağrılır: widget'lar ağa ayrıca gitmeden son veriyi gösterir. */
        suspend fun refreshAll(context: Context) = runCatching { WidgetRefresh.redrawAll(context) }
    }
}
