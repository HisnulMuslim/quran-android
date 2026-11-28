plugins {
  id("quran.android.library.compose")
}

android {
  namespace = "com.quran.mobile.feature.sharestudio"

  testOptions {
    unitTests.isIncludeAndroidResources = true
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)

  implementation(libs.compose.foundation)
  implementation(libs.compose.material3)
  implementation(libs.compose.material.icons)
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.tooling.preview)
  debugImplementation(libs.compose.ui.tooling)

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.android)

  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.okhttp)
  implementation(libs.timber)
  implementation("com.google.zxing:core:3.5.3")

  testImplementation(libs.junit)
  testImplementation(libs.truth)
  testImplementation(libs.junit.ktx)
  testImplementation(libs.robolectric)
  testImplementation(libs.kotlinx.coroutines.test)
}
