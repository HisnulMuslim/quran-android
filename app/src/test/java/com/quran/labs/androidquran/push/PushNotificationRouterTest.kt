package com.quran.labs.androidquran.push

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PushNotificationRouterTest {

  @Test
  fun `parseRoute returns simple screen targets`() {
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to " Translations ")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_TRANSLATIONS))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "audio")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_AUDIO))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "bookmarks")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_BOOKMARKS))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "search")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_SEARCH))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "settings")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_SETTINGS))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "home")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_HOME))
  }

  @Test
  fun `parseRoute returns surah route with default and explicit ayah`() {
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "surah", "surah" to "18")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_SURAH, surah = 18, ayah = 1))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "surah", "surah" to "2", "ayah" to "255")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_SURAH, surah = 2, ayah = 255))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "surah", "surah" to "36", "ayah" to "-4")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_SURAH, surah = 36, ayah = 1))
  }

  @Test
  fun `parseRoute rejects out-of-range or missing surah`() {
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "surah"))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "surah", "surah" to "0"))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "surah", "surah" to "115"))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "surah", "surah" to "abc"))).isNull()
  }

  @Test
  fun `parseRoute parses juz and page with bounds checks`() {
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "juz", "juz" to "29")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_JUZ, juz = 29))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "juz", "juz" to "0"))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "juz", "juz" to "31"))).isNull()

    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "page", "page" to "582")))
      .isEqualTo(PushRoute(target = PushNotificationRouter.TARGET_PAGE, page = 582))
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "page", "page" to "0"))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "page", "page" to "605"))).isNull()
  }

  @Test
  fun `parseRoute parses share_image and share_video`() {
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "share_image")))
      .isEqualTo(
        PushRoute(
          target = PushNotificationRouter.TARGET_SHARE_IMAGE,
          surah = 1,
          ayah = 1,
          endAyah = 1
        )
      )
    assertThat(
      PushNotificationRouter.parseRoute(
        mapOf(
          "target" to "share_video",
          "surah" to "18",
          "ayah" to "1",
          "end_ayah" to "3",
          "qari_id" to "8",
          "background_id" to "bg_vid_emerald_night_starfield"
        )
      )
    ).isEqualTo(
      PushRoute(
        target = PushNotificationRouter.TARGET_SHARE_VIDEO,
        surah = 18,
        ayah = 1,
        endAyah = 3,
        qariId = 8,
        backgroundId = "bg_vid_emerald_night_starfield"
      )
    )
    assertThat(
      PushNotificationRouter.parseRoute(
        mapOf("target" to "share_image", "qari_id" to "-2", "background_id" to "   ")
      )
    ).isEqualTo(
      PushRoute(
        target = PushNotificationRouter.TARGET_SHARE_IMAGE,
        surah = 1,
        ayah = 1,
        endAyah = 1,
        qariId = null,
        backgroundId = null
      )
    )
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "share_image", "surah" to "115")))
      .isNull()
  }

  @Test
  fun `parseRoute parses message eid and announcement aliases`() {
    assertThat(
      PushNotificationRouter.parseRoute(
        mapOf("target" to "eid", "title" to "Eid Mubarak", "message" to "Taqabbal Allahu minna wa minkum")
      )
    ).isEqualTo(
      PushRoute(
        target = PushNotificationRouter.TARGET_MESSAGE,
        title = "Eid Mubarak",
        message = "Taqabbal Allahu minna wa minkum"
      )
    )
    assertThat(
      PushNotificationRouter.parseRoute(
        mapOf("target" to "announcement", "body" to "Important update")
      )
    ).isEqualTo(
      PushRoute(
        target = PushNotificationRouter.TARGET_MESSAGE,
        title = null,
        message = "Important update"
      )
    )
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "message"))).isNull()
  }

  @Test
  fun `parseRoute allows https urls and rejects insecure schemes`() {
    assertThat(
      PushNotificationRouter.parseRoute(
        mapOf("target" to "url", "url" to "https://play.google.com/store/apps/details?id=com.quran.kannada")
      )
    ).isEqualTo(
      PushRoute(
        target = PushNotificationRouter.TARGET_URL,
        url = "https://play.google.com/store/apps/details?id=com.quran.kannada"
      )
    )
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "url", "url" to "http://example.com"))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "url", "url" to "javascript:alert(1)"))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "url", "url" to "file:///etc/passwd"))).isNull()
  }

  @Test
  fun `parseRoute returns null for unknown or empty target`() {
    assertThat(PushNotificationRouter.parseRoute(emptyMap())).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to ""))).isNull()
    assertThat(PushNotificationRouter.parseRoute(mapOf("target" to "unknown"))).isNull()
  }
}
