package com.uzaylikafasi.marasulasim

import android.content.Context
import com.uzaylikafasi.marasulasim.data.RegionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Lite sürümde altlık harita yok, indirilecek bir şey de yok. */
object OfflineMap {
    const val available = false
    val state: StateFlow<RegionState> = MutableStateFlow(RegionState())
    fun load(context: Context) = Unit
    fun autoOnce(context: Context) = Unit
    fun download(context: Context) = Unit
    fun delete(context: Context) = Unit
}
