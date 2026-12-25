package com.quran.mobile.feature.sharestudio

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.random.Random

class BackgroundDefaultPickerTest {

  private fun item(id: String, isVideo: Boolean = true): RemoteAyahBackgroundItem {
    return RemoteAyahBackgroundItem(
      id = id,
      name = id,
      nameKn = null,
      thumbnailUrl = "https://example.com/$id.jpg",
      imageUrl = if (isVideo) "" else "https://example.com/$id.jpg",
      videoUrl = if (isVideo) "https://example.com/$id.mp4" else null
    )
  }

  @Test
  fun `online pick excludes recentIds when fresh items exist`() {
    val items = listOf(item("a"), item("b"), item("c"), item("d"))
    val picked = RemoteBackgroundRepository.pickDefaultBackground(
      allItems = items,
      cachedIds = setOf("a"),
      recentIds = listOf("a", "b"),
      isOnline = true,
      random = Random(42)
    )
    assertThat(picked?.id).isAnyOf("c", "d")
  }

  @Test
  fun `when all items are in recentIds, never repeats the most recent one`() {
    val items = listOf(item("a"), item("b"))
    val picked = RemoteBackgroundRepository.pickDefaultBackground(
      allItems = items,
      cachedIds = emptySet(),
      recentIds = listOf("a", "b"),
      isOnline = true,
      random = Random(123)
    )
    assertThat(picked?.id).isEqualTo("a")
  }

  @Test
  fun `offline pick restricts to cachedIds and still avoids recentIds`() {
    val items = listOf(item("a"), item("b"), item("c"), item("d"))
    val picked = RemoteBackgroundRepository.pickDefaultBackground(
      allItems = items,
      cachedIds = setOf("a", "c"),
      recentIds = listOf("a"),
      isOnline = false,
      random = Random(7)
    )
    assertThat(picked?.id).isEqualTo("c")
  }

  @Test
  fun `offline pick falls back to allItems when cachedIds is empty`() {
    val items = listOf(item("a"), item("b"), item("c"))
    val picked = RemoteBackgroundRepository.pickDefaultBackground(
      allItems = items,
      cachedIds = emptySet(),
      recentIds = listOf("a"),
      isOnline = false,
      random = Random(9)
    )
    assertThat(picked?.id).isAnyOf("b", "c")
  }
}
