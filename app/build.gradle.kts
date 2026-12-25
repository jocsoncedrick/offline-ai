import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "com.offlineai.assistant"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.offlineai.assistant"
    minSdk = 31 // Android 12
    targetSdk = 36
    // Each published build gets its own number (the build's run number on GitHub), so the
    // version shown in the app says which build is on the phone.
    val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
    versionCode = build ?: 1
    versionName = "0.1.${build ?: 0}"
    // The name in other apps' Share and text-selection menus.
    manifestPlaceholders["shownName"] = "Off-Grid AI"

    // Phones with 8 GB of memory or more all use 64-bit ARM chips, so only that
    // version of the AI engine is packed. This keeps the app download smaller.
    ndk {
      abiFilters.add("arm64-v8a")
      // The virtual phone that tests the app in the cloud (device-test.yml) is an x86 one.
      if (project.hasProperty("emulator")) abiFilters.add("x86_64")
    }

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // Lets the phone test save its pictures where Gradle collects them after the run.
    testInstrumentationRunnerArguments["useTestStorageService"] = "true"
  }

  // Published builds are signed with a private key that is never stored in this repository: the
  // build on main reads it from the repository's secrets (see build.yml). Without it (other
  // branches, the phone test, a local build) Android's ordinary debug key is used, and such a
  // build can't be installed over the published app.
  val keystorePath = System.getenv("SIGNING_KEYSTORE")?.takeIf { it.isNotBlank() }
  signingConfigs {
    if (keystorePath != null) {
      create("release") {
        storeFile = file(keystorePath)
        storePassword = System.getenv("SIGNING_PASSWORD")
        keyAlias = "release"
        keyPassword = System.getenv("SIGNING_PASSWORD")
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      signingConfig = signingConfigs.getByName(if (keystorePath != null) "release" else "debug")
    }
    // The same app under another name, icon colour and id, so a new build can be tried beside the
    // real one without touching its chats. What differs is in src/sideBySide.
    create("sideBySide") {
      initWith(getByName("release"))
      matchingFallbacks += "release"
      applicationIdSuffix = ".beside"
      versionNameSuffix = "-test"
      manifestPlaceholders["shownName"] = "Off-Grid AI Test"
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  packaging {
    jniLibs { pickFirsts.add("**/liblitertlm_jni.so") }
    // The Apache libraries each carry the same licence files. The PDF reader brings Bouncy Castle
    // for locked PDFs; its post-quantum data tables (about 4 MB) are never used by the app.
    resources {
      excludes +=
        listOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "org/bouncycastle/pqc/**")
    }
    // The app is installed from a downloaded APK, so a smaller file matters more than the few
    // seconds Android spends unpacking compressed code once at install time.
    dex { useLegacyPackaging = true }
  }

  testOptions {
    unitTests {
      // Screenshot tests draw real screens with Robolectric, which needs the app's resources.
      isIncludeAndroidResources = true
      all {
        it.systemProperty("roborazzi.test.record", "true")
        it.maxHeapSize = "2g"
      }
    }
  }

  lint {
    abortOnError = false
    checkReleaseBuilds = false
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_11)
    freeCompilerArgs.addAll(
      // LiteRT-LM 0.18.1 is compiled with a newer Kotlin than this project
      // uses. The Gallery app uses the same flag for the same reason.
      "-Xskip-metadata-version-check",
      "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
      "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
    )
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.ui)
  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidx.ui.tooling.preview)
  implementation(libs.androidx.material3)
  implementation(libs.material.icon.extended)
  implementation(libs.androidx.work.runtime)
  implementation(libs.androidx.biometric)
  // biometric pulls in an old fragment that rejects the permission request codes
  // used by activity-compose, which crashed the Download button.
  implementation(libs.androidx.fragment)
  // Reads the text of PDF files on the phone (no network).
  implementation(libs.pdfbox.android)
  // Reads 7-Zip and .tar archives; xz unpacks 7-Zip's LZMA and LZMA2.
  implementation(libs.commons.compress)
  implementation(libs.xz)
  implementation(libs.litertlm)
  implementation(libs.kotlin.reflect)
  testImplementation(libs.junit)
  // Android's JSON classes are stubs in local unit tests, so use the real library.
  testImplementation("org.json:json:20240303")
  // Screenshot tests: pictures of screens, saved by every build (see ScreenshotTest).
  testImplementation(platform(libs.androidx.compose.bom))
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.androidx.ui.test.junit4)
  debugImplementation(libs.androidx.ui.test.manifest)
  // Tests on a virtual Android phone (see app/src/androidTest and device-test.yml).
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.ui.test.junit4)
  androidTestImplementation("androidx.test:runner:1.6.2")
  androidTestImplementation("androidx.test:rules:1.6.1")
  androidTestImplementation("androidx.test.ext:junit:1.2.1")
  androidTestImplementation("androidx.test.services:storage:1.5.0")
  androidTestUtil("androidx.test.services:test-services:1.5.0")
}
