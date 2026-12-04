package com.quran.labs.androidquran.common.audio.util

import android.content.Context
import com.quran.data.model.audio.Qari
import com.quran.data.source.PageProvider
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.common.audio.model.QariItem
import com.quran.mobile.di.qualifier.ApplicationContext
import javax.inject.Inject

class QariUtil @Inject constructor(
  private val pageProvider: PageProvider,
  @ApplicationContext private val appContext: Context
) {

  /**
   * Get a list of all available qaris as [Qari].
   *
   * Unlike the method with the context parameter, this version does not have
   * the actual qari name. It only has the resource id for the qari.
   */
  fun getQariList(): List<Qari> {
    val snapshot = DynamicQariCatalog.loadCachedSnapshot(appContext)
    return DynamicQariCatalog.applyCatalogToBaseQaris(
      baseQaris = pageProvider.getQaris(),
      snapshot = snapshot,
      target = DynamicQariCatalog.TARGET_APP
    )
  }

  /**
   * Get the default qari id when no qari is selected.
   */
  fun getDefaultQariId(): Int {
    val availableIds = getQariList().map { it.id }
    val snapshot = DynamicQariCatalog.loadCachedSnapshot(appContext)
    return DynamicQariCatalog.resolveDefaultQariId(
      target = DynamicQariCatalog.TARGET_APP,
      pageType = pageProvider.pageType().ifEmpty { null },
      availableIds = availableIds,
      fallbackDefaultId = pageProvider.getDefaultQariId(),
      snapshot = snapshot
    )
  }

  /**
   * Get a list of all available qaris as [QariItem]s
   *
   * @param context the current context
   * @return a list of [QariItem] representing the qaris to show.
   */
  fun getQariList(context: Context): List<QariItem> {
    return getQariList().map { item -> QariItem.fromQari(context, item) }
  }
}

fun Qari.resolveDisplayName(context: Context): String {
  return customName?.takeIf { it.isNotBlank() } ?: context.getString(nameResource)
}
