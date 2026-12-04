package com.hisnulmuslimdua.reels

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.Locale
import java.util.UUID

data class ReelsTag(
  val id: String,
  val name: String,
  val colorKey: String,
  val isDefault: Boolean = false
)

data class ReelsSavedAyah(
  val id: String,
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int,
  val tagIds: List<String>,
  val note: String = "",
  val createdAtMs: Long,
  val updatedAtMs: Long
) {
  fun rangeLabel(): String = if (endAyah > startAyah) {
    "$sura:$startAyah-$endAyah"
  } else {
    "$sura:$startAyah"
  }
}

data class ReelsBookmarksSnapshot(
  val tags: List<ReelsTag> = ReelsBookmarksStore.DEFAULT_TAGS,
  val items: List<ReelsSavedAyah> = emptyList()
) {
  fun findForAyah(sura: Int, ayah: Int): ReelsSavedAyah? {
    val exact = items.firstOrNull {
      it.sura == sura && it.startAyah == ayah && it.endAyah == ayah
    }
    if (exact != null) return exact
    return items
      .filter { it.sura == sura && ayah in it.startAyah..it.endAyah }
      .maxByOrNull { it.updatedAtMs }
  }
}

object ReelsBookmarksStore {
  const val SCHEMA_VERSION = 1
  const val FILE_NAME = "reels_bookmarks_v1.json"
  const val MAX_NOTE_LENGTH = 300
  const val MAX_TAG_NAME_LENGTH = 32

  const val TAG_READ_LATER = "read_later"
  const val TAG_MEMORIZE = "memorize"
  const val TAG_STUDY = "study"
  const val TAG_MAKE_VIDEO = "make_video"

  val DEFAULT_TAGS: List<ReelsTag> = listOf(
    ReelsTag(id = TAG_READ_LATER, name = "Read Later", colorKey = "emerald", isDefault = true),
    ReelsTag(id = TAG_MEMORIZE, name = "Memorize", colorKey = "gold", isDefault = true),
    ReelsTag(id = TAG_STUDY, name = "Study", colorKey = "teal", isDefault = true),
    ReelsTag(id = TAG_MAKE_VIDEO, name = "Make Video", colorKey = "rose", isDefault = true)
  )

  private val defaultTagIds = DEFAULT_TAGS.mapTo(HashSet()) { it.id }

  private val lock = Any()
  private var loadedFilePath: String? = null
  private val _snapshot = MutableStateFlow(ReelsBookmarksSnapshot())

  internal var storageFileOverride: File? = null

  private fun targetFile(context: Context): File =
    storageFileOverride ?: File(context.applicationContext.filesDir, FILE_NAME)

  fun observe(context: Context): StateFlow<ReelsBookmarksSnapshot> {
    ensureLoaded(context)
    return _snapshot.asStateFlow()
  }

  fun currentSnapshot(context: Context): ReelsBookmarksSnapshot {
    ensureLoaded(context)
    return _snapshot.value
  }

  fun findExact(context: Context, sura: Int, startAyah: Int, endAyah: Int): ReelsSavedAyah? {
    val s = minOf(startAyah, endAyah).coerceAtLeast(1)
    val e = maxOf(startAyah, endAyah).coerceAtLeast(s)
    return currentSnapshot(context).items.firstOrNull {
      it.sura == sura && it.startAyah == s && it.endAyah == e
    }
  }

  fun isSaved(context: Context, sura: Int, startAyah: Int, endAyah: Int): Boolean =
    findExact(context, sura, startAyah, endAyah) != null

  fun upsertBookmark(
    context: Context,
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    tagIds: List<String>,
    note: String = "",
    nowMs: Long = System.currentTimeMillis()
  ): ReelsSavedAyah {
    val clampedSura = sura.coerceIn(1, 114)
    val normStart = minOf(startAyah, endAyah).coerceAtLeast(1)
    val normEnd = maxOf(startAyah, endAyah).coerceAtLeast(normStart)
    val trimmedNote = note.trim().take(MAX_NOTE_LENGTH)

    synchronized(lock) {
      val current = loadLocked(context)
      val validTagIdSet = current.tags.mapTo(HashSet()) { it.id }
      val cleanedTags = tagIds
        .map { it.trim() }
        .filter { it.isNotEmpty() && it in validTagIdSet }
        .distinct()
        .ifEmpty { listOf(TAG_READ_LATER) }

      val existing = current.items.firstOrNull {
        it.sura == clampedSura && it.startAyah == normStart && it.endAyah == normEnd
      }
      val updated = if (existing != null) {
        existing.copy(
          tagIds = cleanedTags,
          note = trimmedNote,
          updatedAtMs = nowMs
        )
      } else {
        ReelsSavedAyah(
          id = UUID.randomUUID().toString(),
          sura = clampedSura,
          startAyah = normStart,
          endAyah = normEnd,
          tagIds = cleanedTags,
          note = trimmedNote,
          createdAtMs = nowMs,
          updatedAtMs = nowMs
        )
      }

      val nextItems = buildList(current.items.size + 1) {
        add(updated)
        current.items.forEach { item ->
          if (item.id != updated.id) add(item)
        }
      }.sortedByDescending { it.updatedAtMs }

      val nextSnapshot = current.copy(items = nextItems)
      persistAndPublishLocked(context, nextSnapshot)
      return updated
    }
  }

  fun quickToggleReadLater(
    context: Context,
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    nowMs: Long = System.currentTimeMillis()
  ): ReelsSavedAyah {
    val normStart = minOf(startAyah, endAyah).coerceAtLeast(1)
    val normEnd = maxOf(startAyah, endAyah).coerceAtLeast(normStart)
    val existing = findExact(context, sura, normStart, normEnd)
    val mergedTags = if (existing != null) {
      if (TAG_READ_LATER in existing.tagIds) existing.tagIds else listOf(TAG_READ_LATER) + existing.tagIds
    } else {
      listOf(TAG_READ_LATER)
    }
    return upsertBookmark(
      context = context,
      sura = sura,
      startAyah = normStart,
      endAyah = normEnd,
      tagIds = mergedTags,
      note = existing?.note.orEmpty(),
      nowMs = nowMs
    )
  }

  fun removeBookmark(context: Context, id: String) {
    synchronized(lock) {
      val current = loadLocked(context)
      val nextItems = current.items.filterNot { it.id == id }
      if (nextItems.size == current.items.size) return
      persistAndPublishLocked(context, current.copy(items = nextItems))
    }
  }

  fun removeBookmarkByRange(context: Context, sura: Int, startAyah: Int, endAyah: Int) {
    val normStart = minOf(startAyah, endAyah).coerceAtLeast(1)
    val normEnd = maxOf(startAyah, endAyah).coerceAtLeast(normStart)
    synchronized(lock) {
      val current = loadLocked(context)
      val nextItems = current.items.filterNot {
        it.sura == sura && it.startAyah == normStart && it.endAyah == normEnd
      }
      if (nextItems.size == current.items.size) return
      persistAndPublishLocked(context, current.copy(items = nextItems))
    }
  }

  fun createCustomTag(
    context: Context,
    name: String,
    colorKey: String = "slate"
  ): ReelsTag? {
    val cleanName = name.trim().take(MAX_TAG_NAME_LENGTH)
    if (cleanName.isEmpty()) return null
    val normalizedColor = colorKey.trim().ifEmpty { "slate" }

    synchronized(lock) {
      val current = loadLocked(context)
      if (current.tags.any { it.name.equals(cleanName, ignoreCase = true) }) {
        return null
      }
      val newTag = ReelsTag(
        id = "custom_${UUID.randomUUID().toString().replace("-", "").take(12)}",
        name = cleanName,
        colorKey = normalizedColor,
        isDefault = false
      )
      val nextSnapshot = current.copy(tags = current.tags + newTag)
      persistAndPublishLocked(context, nextSnapshot)
      return newTag
    }
  }

  fun renameCustomTag(context: Context, tagId: String, newName: String): Boolean {
    if (tagId in defaultTagIds) return false
    val cleanName = newName.trim().take(MAX_TAG_NAME_LENGTH)
    if (cleanName.isEmpty()) return false

    synchronized(lock) {
      val current = loadLocked(context)
      val target = current.tags.firstOrNull { it.id == tagId && !it.isDefault } ?: return false
      if (current.tags.any { it.id != target.id && it.name.equals(cleanName, ignoreCase = true) }) {
        return false
      }
      val nextTags = current.tags.map {
        if (it.id == tagId) it.copy(name = cleanName) else it
      }
      persistAndPublishLocked(context, current.copy(tags = nextTags))
      return true
    }
  }

  fun deleteCustomTag(context: Context, tagId: String): Boolean {
    if (tagId in defaultTagIds) return false

    synchronized(lock) {
      val current = loadLocked(context)
      val existed = current.tags.any { it.id == tagId && !it.isDefault }
      if (!existed) return false

      val nextTags = current.tags.filterNot { it.id == tagId }
      val nextItems = current.items.map { item ->
        if (tagId in item.tagIds) {
          val remaining = item.tagIds.filterNot { it == tagId }
          item.copy(tagIds = remaining.ifEmpty { listOf(TAG_READ_LATER) })
        } else {
          item
        }
      }
      persistAndPublishLocked(context, ReelsBookmarksSnapshot(tags = nextTags, items = nextItems))
      return true
    }
  }

  fun filterItems(
    snapshot: ReelsBookmarksSnapshot,
    selectedTagId: String?,
    query: String,
    surahNamesByNumber: Map<Int, String>
  ): List<ReelsSavedAyah> {
    val trimmedQuery = query.trim().lowercase(Locale.US)
    val tagNamesById = snapshot.tags.associate { it.id to it.name.lowercase(Locale.US) }

    return snapshot.items
      .asSequence()
      .filter { item ->
        selectedTagId.isNullOrBlank() || selectedTagId in item.tagIds
      }
      .filter { item ->
        if (trimmedQuery.isEmpty()) {
          true
        } else {
          val surahName = surahNamesByNumber[item.sura].orEmpty().lowercase(Locale.US)
          val rangeStr = item.rangeLabel().lowercase(Locale.US)
          val singleRef = "${item.sura}:${item.startAyah}"
          val noteLower = item.note.lowercase(Locale.US)
          val tagMatch = item.tagIds.any { tid ->
            tagNamesById[tid]?.contains(trimmedQuery) == true
          }
          trimmedQuery in surahName ||
            trimmedQuery in rangeStr ||
            trimmedQuery in singleRef ||
            trimmedQuery in noteLower ||
            tagMatch
        }
      }
      .sortedByDescending { it.updatedAtMs }
      .toList()
  }

  internal fun resetForTesting(context: Context? = null) {
    synchronized(lock) {
      loadedFilePath = null
      _snapshot.value = ReelsBookmarksSnapshot()
      if (context != null) {
        runCatching { targetFile(context).delete() }
      }
    }
  }

  private fun ensureLoaded(context: Context) {
    synchronized(lock) {
      loadLocked(context)
    }
  }

  private fun loadLocked(context: Context): ReelsBookmarksSnapshot {
    val file = targetFile(context)
    val path = file.absolutePath
    if (loadedFilePath == path) {
      return _snapshot.value
    }
    val parsed = if (file.exists() && file.length() > 0L) {
      runCatching { parseSnapshotJson(file.readText()) }.getOrNull()
    } else {
      null
    }
    val resolved = parsed ?: ReelsBookmarksSnapshot()
    loadedFilePath = path
    _snapshot.value = resolved
    return resolved
  }

  private fun persistAndPublishLocked(context: Context, snapshot: ReelsBookmarksSnapshot) {
    val file = targetFile(context)
    runCatching {
      file.parentFile?.mkdirs()
      val tmp = File(file.parentFile, "${file.name}.tmp")
      tmp.writeText(serializeSnapshotJson(snapshot))
      if (file.exists()) {
        file.delete()
      }
      if (!tmp.renameTo(file)) {
        tmp.copyTo(file, overwrite = true)
        tmp.delete()
      }
    }.onFailure { err ->
      Timber.w(err, "Failed persisting bookmarks store")
    }
    loadedFilePath = file.absolutePath
    _snapshot.value = snapshot
  }

  internal fun parseSnapshotJson(raw: String): ReelsBookmarksSnapshot {
    val root = JSONObject(raw)
    val tagsById = LinkedHashMap<String, ReelsTag>()
    DEFAULT_TAGS.forEach { tagsById[it.id] = it }

    val tagsArr = root.optJSONArray("tags")
    if (tagsArr != null) {
      for (i in 0 until tagsArr.length()) {
        val obj = tagsArr.optJSONObject(i) ?: continue
        val id = obj.optString("id", "").trim()
        val name = obj.optString("name", "").trim()
        if (id.isEmpty() || name.isEmpty()) continue
        if (id in defaultTagIds) continue
        val colorKey = obj.optString("colorKey", "slate").trim().ifEmpty { "slate" }
        tagsById[id] = ReelsTag(id = id, name = name.take(MAX_TAG_NAME_LENGTH), colorKey = colorKey, isDefault = false)
      }
    }

    val validTagIds = tagsById.keys
    val items = mutableListOf<ReelsSavedAyah>()
    val itemsArr = root.optJSONArray("items")
    if (itemsArr != null) {
      for (i in 0 until itemsArr.length()) {
        val obj = itemsArr.optJSONObject(i) ?: continue
        val sura = obj.optInt("sura", -1)
        val startAyah = obj.optInt("startAyah", -1)
        if (sura !in 1..114 || startAyah < 1) continue
        val endAyah = obj.optInt("endAyah", startAyah).coerceAtLeast(startAyah)
        val id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() }
        val note = obj.optString("note", "").trim().take(MAX_NOTE_LENGTH)
        val createdAtMs = obj.optLong("createdAtMs", 0L)
        val updatedAtMs = obj.optLong("updatedAtMs", createdAtMs)

        val itemTags = mutableListOf<String>()
        val tagIdsArr = obj.optJSONArray("tagIds")
        if (tagIdsArr != null) {
          for (j in 0 until tagIdsArr.length()) {
            val tid = tagIdsArr.optString(j, "").trim()
            if (tid in validTagIds && tid !in itemTags) {
              itemTags.add(tid)
            }
          }
        }
        items.add(
          ReelsSavedAyah(
            id = id,
            sura = sura,
            startAyah = startAyah,
            endAyah = endAyah,
            tagIds = itemTags.ifEmpty { listOf(TAG_READ_LATER) },
            note = note,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs
          )
        )
      }
    }

    return ReelsBookmarksSnapshot(
      tags = tagsById.values.toList(),
      items = items.sortedByDescending { it.updatedAtMs }
    )
  }

  internal fun serializeSnapshotJson(snapshot: ReelsBookmarksSnapshot): String {
    val root = JSONObject()
    root.put("schemaVersion", SCHEMA_VERSION)

    val tagsArr = JSONArray()
    snapshot.tags.forEach { tag ->
      val obj = JSONObject()
      obj.put("id", tag.id)
      obj.put("name", tag.name)
      obj.put("colorKey", tag.colorKey)
      obj.put("isDefault", tag.isDefault)
      tagsArr.put(obj)
    }
    root.put("tags", tagsArr)

    val itemsArr = JSONArray()
    snapshot.items.forEach { item ->
      val obj = JSONObject()
      obj.put("id", item.id)
      obj.put("sura", item.sura)
      obj.put("startAyah", item.startAyah)
      obj.put("endAyah", item.endAyah)
      val tArr = JSONArray()
      item.tagIds.forEach { tArr.put(it) }
      obj.put("tagIds", tArr)
      if (item.note.isNotEmpty()) {
        obj.put("note", item.note)
      }
      obj.put("createdAtMs", item.createdAtMs)
      obj.put("updatedAtMs", item.updatedAtMs)
      itemsArr.put(obj)
    }
    root.put("items", itemsArr)

    return root.toString(2)
  }
}
