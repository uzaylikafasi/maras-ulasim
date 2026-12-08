package com.uzaylikafasi.marasulasim.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import com.uzaylikafasi.marasulasim.TransportApplication
import com.uzaylikafasi.marasulasim.data.*
import com.uzaylikafasi.marasulasim.ui.Panel
import com.uzaylikafasi.marasulasim.ui.appTypography
import com.uzaylikafasi.marasulasim.ui.darkColors
import com.uzaylikafasi.marasulasim.ui.lightColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Durak widget'ı için durak seçimi: widget eklenirken ve sonradan (uzun bas > widget ayarları) açılır. */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Vazgeçilirse widget eklenmez
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        enableEdgeToEdge()
        val app = application as TransportApplication
        setContent {
            val dark = ThemeMode.isDark(app.store.settings.collectAsState(Settings()).value.themeMode, isSystemInDarkTheme())
            MaterialTheme(colorScheme = if (dark) darkColors else lightColors, typography = appTypography) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) { Picker(app) { choose(it) } }
            }
        }
    }

    private fun choose(stop: Stop) = lifecycleScope.launch {
        assign(this@WidgetConfigActivity, widgetId, stop)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }

    @Composable
    private fun Picker(app: TransportApplication, onPick: (Stop) -> Unit) {
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf<List<Stop>>(emptyList()) }
        var error by remember { mutableStateOf<String?>(null) }
        val favorites = app.store.settings.collectAsState(Settings()).value.stops
        LaunchedEffect(query) {
            error = null
            if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
            delay(300)
            results = try {
                withContext(Dispatchers.IO) { parseSearch(app.repository.fetch(DEFAULT_SERVER, "", searchPath(query.trim().take(100))).objectData).stops }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = e.message; emptyList() }
        }
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
            Text("Widget için durak", Modifier.padding(top = 16.dp, bottom = 12.dp), style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Durak adı ya da numarası") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
            LazyColumn(Modifier.fillMaxSize().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val list = if (query.trim().length >= 2) results else favorites
                if (query.trim().length < 2 && favorites.isNotEmpty()) item {
                    Text("Favori duraklar", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
                if (query.trim().length >= 2 && results.isEmpty() && error == null) item {
                    Text("Sonuç yok.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(list, key = { it.id }) { stop ->
                    Panel(Modifier.fillMaxWidth(), onClick = { onPick(stop) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stop.name, style = MaterialTheme.typography.titleSmall)
                                Text("Durak ${stop.code}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (favorites.any { it.id == stop.id }) Icon(Icons.Outlined.Star, "Favori", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, widgetId: Int) = Intent(context, WidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Widget'a durağı yazar, veriyi alır ve çizer. */
        suspend fun assign(context: Context, widgetId: Int, stop: Stop) {
            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) {
                it.toMutablePreferences().apply { set(W.KEY_STOP, stop.id); set(W.KEY_NAME, stop.name); set(W.KEY_CODE, stop.code) }
            }
            StopWidget().update(context, glanceId)
            WidgetRefresh.schedule(context)
            WidgetRefresh.refreshOne(context, glanceId)
        }
    }
}
