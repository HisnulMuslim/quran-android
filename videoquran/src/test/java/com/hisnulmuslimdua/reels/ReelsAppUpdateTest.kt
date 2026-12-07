package com.hisnulmuslimdua.reels

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReelsAppUpdateTest {

  @Test
  fun evaluate_returnsNull_whenUpToDate() {
    assertThat(
      ReelsAppUpdate.evaluate(
        currentVersionCode = 5,
        minVersionCode = 0,
        latestVersionCode = 0,
        message = "",
        storeUrl = "",
        postponedVersion = 0,
        postponeUntilMillis = 0L,
        nowMillis = 1_000L
      )
    ).isNull()

    assertThat(
      ReelsAppUpdate.evaluate(
        currentVersionCode = 5,
        minVersionCode = 3,
        latestVersionCode = 5,
        message = "Ignored",
        storeUrl = "https://example.com",
        postponedVersion = 0,
        postponeUntilMillis = 0L,
        nowMillis = 1_000L
      )
    ).isNull()
  }

  @Test
  fun evaluate_returnsMandatory_whenBelowMinVersion_evenIfPostponed() {
    val prompt = ReelsAppUpdate.evaluate(
      currentVersionCode = 2,
      minVersionCode = 3,
      latestVersionCode = 5,
      message = "  Critical fix  ",
      storeUrl = "  https://play.google.com/store/apps/details?id=com.quran.video  ",
      postponedVersion = 5,
      postponeUntilMillis = 9_999_999L,
      nowMillis = 1_000L
    )

    assertThat(prompt).isEqualTo(
      ReelsAppUpdatePrompt(
        isForced = true,
        targetVersion = 3,
        message = "Critical fix",
        storeUrl = "https://play.google.com/store/apps/details?id=com.quran.video"
      )
    )
  }

  @Test
  fun evaluate_handlesOptionalAndPostponeState() {
    val optional = ReelsAppUpdate.evaluate(
      currentVersionCode = 4,
      minVersionCode = 3,
      latestVersionCode = 5,
      message = "  New recitations  ",
      storeUrl = "   ",
      postponedVersion = 0,
      postponeUntilMillis = 0L,
      nowMillis = 1_000L
    )
    assertThat(optional).isEqualTo(
      ReelsAppUpdatePrompt(
        isForced = false,
        targetVersion = 5,
        message = "New recitations",
        storeUrl = null
      )
    )

    // Snoozed for the same version before deadline.
    assertThat(
      ReelsAppUpdate.evaluate(
        currentVersionCode = 4,
        minVersionCode = 3,
        latestVersionCode = 5,
        message = null,
        storeUrl = null,
        postponedVersion = 5,
        postponeUntilMillis = 10_000L,
        nowMillis = 5_000L
      )
    ).isNull()

    // Newer latestVersion overrides an older snooze.
    val newer = ReelsAppUpdate.evaluate(
      currentVersionCode = 4,
      minVersionCode = 3,
      latestVersionCode = 6,
      message = null,
      storeUrl = null,
      postponedVersion = 5,
      postponeUntilMillis = 10_000L,
      nowMillis = 5_000L
    )
    assertThat(newer?.isForced).isFalse()
    assertThat(newer?.targetVersion).isEqualTo(6)

    // Expired snooze prompts again.
    val expired = ReelsAppUpdate.evaluate(
      currentVersionCode = 4,
      minVersionCode = 3,
      latestVersionCode = 5,
      message = null,
      storeUrl = null,
      postponedVersion = 5,
      postponeUntilMillis = 10_000L,
      nowMillis = 10_000L
    )
    assertThat(expired?.isForced).isFalse()
    assertThat(expired?.targetVersion).isEqualTo(5)
  }

  @Test
  fun clampPostponeDays_enforcesDefaultsAndBounds() {
    assertThat(ReelsAppUpdate.clampPostponeDays(0L)).isEqualTo(3)
    assertThat(ReelsAppUpdate.clampPostponeDays(-5L)).isEqualTo(3)
    assertThat(ReelsAppUpdate.clampPostponeDays(1L)).isEqualTo(1)
    assertThat(ReelsAppUpdate.clampPostponeDays(7L)).isEqualTo(7)
    assertThat(ReelsAppUpdate.clampPostponeDays(90L)).isEqualTo(30)
  }
}
