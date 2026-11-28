import java.io.File

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  // Firebase setup declined by user; google-services kept inactive
  // alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.nimatiq.build"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Keep these signing configurations aligned with the keys used to build and update NIMATIQ.
  signingConfigs {
    create("release") {
      // Release credentials must come from the selected local keystore or GitHub Actions Secrets.
      val keystorePath = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
      val keystoreType = System.getenv("KEYSTORE_TYPE")?.takeIf { it.isNotBlank() }
        ?: when {
          keystorePath?.endsWith(".p12", ignoreCase = true) == true -> "PKCS12"
          keystorePath?.endsWith(".pfx", ignoreCase = true) == true -> "PKCS12"
          keystorePath?.endsWith(".jks", ignoreCase = true) == true -> "JKS"
          else -> null
        }
      if (keystorePath != null) storeFile = file(keystorePath)
      if (keystoreType != null) storeType = keystoreType
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS")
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
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Release updates must keep using the owner's release signing key.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Keep the debug build signing configuration stable for local builds.
      signingConfig = signingConfigs.getByName("debugConfig")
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
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

val ensureNimatiqDebugKeystore = tasks.register("ensureNimatiqDebugKeystore") {
  val debugKeystore = rootDir.resolve("debug.keystore")
  outputs.file(debugKeystore)
  doLast {
    if (!debugKeystore.exists()) {
      val keytool = File(System.getProperty("java.home"), "bin/keytool").absolutePath
      val process = ProcessBuilder(
        keytool, "-genkeypair", "-noprompt", "-storetype", "JKS",
        "-keystore", debugKeystore.absolutePath,
        "-storepass", "android", "-alias", "androiddebugkey", "-keypass", "android",
        "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
        "-dname", "CN=Android Debug,O=Android,C=US"
      ).redirectErrorStream(true).start()
      val output = process.inputStream.bufferedReader().use { it.readText() }
      check(process.waitFor() == 0) { "Could not generate debug.keystore: $output" }
    }
  }
}

tasks.configureEach {
  if (name == "validateSigningDebug") dependsOn(ensureNimatiqDebugKeystore)
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

// Some unused dependencies are commented out below instead of being removed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation("androidx.documentfile:documentfile:1.0.1")
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.firestore)
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}

// Guard against a known KSP 2.3.x teardown race where BinaryFileTypeDecompilers dispatches
// an EventQueue task after KSP2 disposes MockApplication in-process. AWT EventDispatchThread
// respawns when idle, so a JVM-wide default handler scoped strictly to this race is required.
tasks.withType<com.google.devtools.ksp.gradle.KspAATask>().configureEach {
  doFirst {
    val guardKey = "nimatiq.ksp.edt.default.guard"
    if (System.getProperty(guardKey) != "true") {
      System.setProperty(guardKey, "true")
      val previousDefault = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        val isKspTeardownRace =
          thread.name.startsWith("AWT-EventQueue-") &&
            throwable is NullPointerException &&
            throwable.message?.contains("ApplicationManager.getApplication()") == true &&
            throwable.stackTrace.any { frame ->
              frame.className == "ksp.com.intellij.openapi.fileTypes.BinaryFileTypeDecompilers"
            }
        if (!isKspTeardownRace) {
          if (previousDefault != null) {
            previousDefault.uncaughtException(thread, throwable)
          } else {
            System.err.print("Exception in thread \"${thread.name}\" ")
            throwable.printStackTrace(System.err)
          }
        }
      }
    }
  }
}
