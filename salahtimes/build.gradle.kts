import java.util.Properties

plugins {
  id("quran.android.application")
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
  namespace = "com.quran.myprayers"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.hisnulmuslimdua.prayers"
    versionCode = 1
    versionName = "1.0.0"
  }

  bundle {
    language {
      enableSplit = false
    }
  }

  buildFeatures.buildConfig = true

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
    }

    getByName("debug") {
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-debug"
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
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.activity.compose)

  implementation(libs.compose.foundation)
  implementation(libs.compose.material3)
  implementation(libs.compose.material.icons)
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.tooling.preview)
  debugImplementation(libs.compose.ui.tooling)

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.android)

  testImplementation(libs.junit)
  testImplementation(libs.truth)
  testImplementation(libs.junit.ktx)
  testImplementation(libs.robolectric)
}
