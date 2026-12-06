package com.hisnulmuslimdua.reels

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsRecitationsWidgetTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("reels_custom_routines_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  private fun saveRoutine(id: String, name: String) = ReelsCustomRoutines.save(
    context, CustomRoutine(id, name, listOf(CustomItem.range("Al-Mulk", 67, 1, 30)))
  )

  @Test
  fun rows_listMyRoutinesFirst_thenThePresets() {
    assertThat(ReelsRecitationsWidget.rows(context).map { it.id })
      .containsExactly("night", "protection", "ruqyah").inOrder()

    saveRoutine("r1", "Daily Al-Mulk")
    val rows = ReelsRecitationsWidget.rows(context)
    assertThat(rows.map { it.id }).containsExactly("r1", "night", "protection", "ruqyah").inOrder()
    assertThat(rows[0].title).isEqualTo("Daily Al-Mulk")
    assertThat(rows[0].detail).isEqualTo("1 recitation · ~3 min")
  }

  @Test
  fun views_renderEverySize_largeCountsTheRest() {
    (1..4).forEach { saveRoutine("r$it", "Routine $it") }
    val rows = ReelsRecitationsWidget.rows(context)
    val parent = FrameLayout(context)
    ReelsTodayWidget.Size.entries.forEach { size ->
      ReelsRecitationsWidget.views(context, rows, size).apply(context, parent)
    }
    val large = ReelsRecitationsWidget.views(context, rows, ReelsTodayWidget.Size.LARGE).apply(context, parent)
    // 7 rows, 5 shown.
    assertThat(large.findViewById<TextView>(R.id.widget_more).text.toString()).isEqualTo("+2 more in the app")
    val medium = ReelsRecitationsWidget.views(context, rows, ReelsTodayWidget.Size.MEDIUM).apply(context, parent)
    assertThat(medium.findViewById<TextView>(R.id.widget_row_title_0).text.toString()).isEqualTo("Routine 1  ~3 min")
  }
}
