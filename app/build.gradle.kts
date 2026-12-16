import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
  alias(libs.plugins.firebase.crashlytics)
}

val useSdk37 = providers.gradleProperty("useSdk37").orNull?.toBooleanStrictOrNull()
  ?: run {
    val sdkDirFromProps = providers
      .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
      .asText
      .orNull
      ?.lineSequence()
      ?.firstOrNull { it.startsWith("sdk.dir=") }
      ?.substringAfter("sdk.dir=")
      ?.replace("\\:", ":")
      ?.replace("\\\\", "\\")
      ?.trim()
    val sdkDir = sdkDirFromProps
      ?: providers.environmentVariable("ANDROID_HOME").orNull
      ?: providers.environmentVariable("ANDROID_SDK_ROOT").orNull
    sdkDir != null && file("$sdkDir/platforms/android-37.2").isDirectory
  }

android {
  namespace = "io.github.bojiunwang.dreambar"
  if (useSdk37) {
    compileSdk { version = release(37) { minorApiLevel = 2 } }
  } else {
    compileSdk { version = release(36) { minorApiLevel = 1 } }
  }

  defaultConfig {
    applicationId = "io.github.bojiunwang.dreambar"
    minSdk = if (useSdk37) 36 else 35
    targetSdk = if (useSdk37) 37 else 36
    versionCode = 15
    versionName = "1.0.5.5"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  androidResources {
    localeFilters += listOf("en", "zh-rTW")
  }

  sourceSets {
    getByName("main") {
      kotlin.directories.add(if (useSdk37) "src/m3Sdk37/java" else "src/m3Legacy/java")
      // 將專案根目錄 prompts/ 打包為 APK 內建 assets，讓 dream_sprite_prompt.json 成為出廠預設與遠端熱更新的單一真相源
      assets.directories.add("../prompts")
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(
    if (useSdk37) platform(libs.androidx.compose.bom.sdk37) else platform(libs.androidx.compose.bom)
  )
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(
    if (useSdk37) libs.androidx.compose.material3.sdk37 else libs.androidx.compose.material3
  )
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(if (useSdk37) libs.androidx.core.ktx.sdk37 else libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(
    if (useSdk37) libs.androidx.lifecycle.runtime.compose.sdk37 else libs.androidx.lifecycle.runtime.compose
  )
  implementation(
    if (useSdk37) libs.androidx.lifecycle.runtime.ktx.sdk37 else libs.androidx.lifecycle.runtime.ktx
  )
  implementation(
    if (useSdk37) libs.androidx.lifecycle.viewmodel.compose.sdk37 else libs.androidx.lifecycle.viewmodel.compose
  )
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.crashlytics)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(
    if (useSdk37) platform(libs.androidx.compose.bom.sdk37) else platform(libs.androidx.compose.bom)
  )
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
