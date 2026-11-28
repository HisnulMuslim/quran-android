plugins {
  id("quran.android.library.android")
}

android.namespace = "com.quran.mobile.feature.translationview"

dependencies {
  implementation(project(":common:data"))
  implementation(project(":common:search"))
  implementation(project(":common:translation"))
  implementation(project(":feature:sharestudio"))

  implementation(libs.androidx.annotation)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.recyclerview)
  implementation(libs.insetter)

  testImplementation(libs.junit)
  testImplementation(libs.truth)
}
