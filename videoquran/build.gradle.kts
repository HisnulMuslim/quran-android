import java.util.Properties

plugins {
  id("quran.android.application")
}

val useFirebase = !project.hasProperty("disableFirebase") && file("google-services.json").isFile

if (useFirebase) {
  apply(plugin = "com.google.gms.google-services")
  apply(plugin = "com.google.firebase.crashlytics")
}

val releaseSigningProps = Properties().apply {
  val appGradleProps = rootProject.file("app/gradle.properties")
  if (appGradleProps.isFile) {
    appGradleProps.inputStream().use { load(it) }
  }
}

fun signingProp(name: String): String? =
  (project.findProperty(name) as? String)?.takeIf { it.isNotBlank() }
    ?: releaseSigningProps.getProperty(name)?.takeIf { it.isNotBlank() }

val resolvedStoreFile = signingProp("STORE_FILE")?.let { path ->
  val raw = file(path)
  if (raw.isFile) raw else rootProject.file("app/$path")
}
val resolvedStorePassword = signingProp("STORE_PASSWORD")
val resolvedKeyAlias = signingProp("KEY_ALIAS")
val resolvedKeyPassword = signingProp("KEY_PASSWORD")
val hasReleaseSigning = resolvedStoreFile?.isFile == true &&
  !resolvedStorePassword.isNullOrBlank() &&
  !resolvedKeyAlias.isNullOrBlank() &&
  !resolvedKeyPassword.isNullOrBlank()

android {
  namespace = "com.hisnulmuslimdua.reels"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.quran.video"
    versionCode = 1
    versionName = "1.0.0"
    resValue("string", "file_authority", "com.quran.video.fileprovider")
  }

  bundle {
    language {
      enableSplit = false
    }
  }

  buildFeatures.buildConfig = true

  dependenciesInfo {
    includeInApk = useFirebase
    includeInBundle = useFirebase
  }

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = resolvedStoreFile
        storePassword = resolvedStorePassword
        keyAlias = resolvedKeyAlias
        keyPassword = resolvedKeyPassword
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
      ndk {
        debugSymbolLevel = "SYMBOL_TABLE"
      }
    }

    getByName("debug") {
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-debug"
      resValue("string", "file_authority", "com.quran.video.debug.fileprovider")
      matchingFallbacks += "release"
    }
  }

  packaging {
    resources {
      excludes += setOf("META-INF/*.kotlin_module", "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST")
    }
  }

  testOptions {
    unitTests.isIncludeAndroidResources = true
  }
}

dependencies {
  implementation(project(":feature:sharestudio"))
  implementation(project(":feature:translationview"))
  implementation(project(":feature:audio"))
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
  debugImplementation(libs.leakcanary.android)

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.android)

  implementation(libs.okhttp)
  implementation(libs.timber)
  implementation(libs.androidx.media)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.firebase.analytics.ktx)
  implementation(libs.firebase.crashlytics)
  implementation(libs.firebase.config.ktx)
  implementation(libs.firebase.messaging.ktx)

  testImplementation(libs.junit)
  testImplementation(libs.truth)
  testImplementation(libs.junit.ktx)
  testImplementation(libs.robolectric)
}
