plugins {
  id("quran.android.application")
}

android {
  namespace = "com.hisnulmuslimdua.reels"

  defaultConfig {
    applicationId = "com.hisnulmuslimdua.quran"
    versionCode = 1
    versionName = "1.0.0"
    resValue("string", "file_authority", "com.hisnulmuslimdua.quran.fileprovider")
  }

  buildFeatures.buildConfig = true

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    }

    getByName("debug") {
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-debug"
      resValue("string", "file_authority", "com.hisnulmuslimdua.quran.debug.fileprovider")
      matchingFallbacks += "release"
    }
  }

  testOptions {
    unitTests.isIncludeAndroidResources = true
  }
}

dependencies {
  implementation(project(":feature:sharestudio"))
  implementation(project(":feature:translationview"))
  implementation(project(":common:audio"))
  implementation(project(":common:data"))
  implementation(project(":common:search"))
  implementation(project(":common:translation"))
  implementation(project(":common:ui:core"))
  implementation(project(":pages:data:madani"))

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.recyclerview)
  implementation(libs.androidx.work.runtime.ktx)

  implementation(libs.compose.foundation)
  implementation(libs.compose.material3)
  implementation(libs.compose.material.icons)
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.tooling.preview)
  debugImplementation(libs.compose.ui.tooling)

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.android)

  implementation(libs.okhttp)
  implementation(libs.timber)
  implementation(libs.androidx.media)
  implementation(libs.androidx.media3.exoplayer)

  testImplementation(libs.junit)
  testImplementation(libs.truth)
  testImplementation(libs.junit.ktx)
  testImplementation(libs.robolectric)
}
