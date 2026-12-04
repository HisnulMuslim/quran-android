package com.quran.labs.androidquran.common.audio.repository

import android.content.Context
import android.preference.PreferenceManager
import com.quran.data.model.audio.Qari
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.common.audio.util.QariUtil
import com.quran.mobile.di.qualifier.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CurrentQariManager @Inject constructor(@ApplicationContext appContext: Context, private val qariUtil: QariUtil) {
  private val prefs = PreferenceManager.getDefaultSharedPreferences(appContext)
  private val selectedQariIdFlow = MutableStateFlow(readSavedQariId())

  private val qariListFlow: Flow<List<Qari>> = DynamicQariCatalog.catalogUpdates
    .map { qariUtil.getQariList() }
    .onStart { emit(qariUtil.getQariList()) }

  fun flow(): Flow<Qari> = combine(selectedQariIdFlow, qariListFlow) { savedId, qaris ->
    resolveEffectiveQari(qaris, savedId)
  }.distinctUntilChanged()

  fun currentQariId(): Int = currentQari().id

  fun currentQari(): Qari = resolveEffectiveQari(qariUtil.getQariList(), selectedQariIdFlow.value)

  fun setCurrentQari(qariId: Int) {
    prefs.edit().putInt(PREF_DEFAULT_QARI, qariId).apply()
    selectedQariIdFlow.value = qariId
  }

  private fun readSavedQariId(): Int? {
    return if (prefs.contains(PREF_DEFAULT_QARI)) {
      prefs.getInt(PREF_DEFAULT_QARI, -1).takeIf { it >= 0 }
    } else {
      null
    }
  }

  private fun resolveEffectiveQari(qaris: List<Qari>, savedId: Int?): Qari {
    val activeList = qaris.ifEmpty { qariUtil.getQariList() }
    if (savedId != null) {
      activeList.firstOrNull { it.id == savedId }?.let { return it }
    }
    val defaultId = qariUtil.getDefaultQariId()
    return activeList.firstOrNull { it.id == defaultId } ?: activeList.first()
  }

  companion object {
    const val PREF_DEFAULT_QARI = "defaultQari"
  }
}
