import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt.android)
}

// Firebase is kept for one thing only — FCM push delivery (docs/TECH_STACK.md §6). Its Gradle
// plugin needs a real google-services.json per environment, so it is applied only once the
// matching config file exists — that keeps `./gradlew build` working on a fresh checkout.
val hasGoogleServicesConfig =
  file("google-services.json").exists() ||
    listOf("dev", "prod").any { flavor -> file("src/$flavor/google-services.json").exists() }

if (hasGoogleServicesConfig) {
  apply(plugin = "com.google.gms.google-services")
}

// Supabase + Sentry config per environment (docs/TECH_STACK.md §9b, docs/SUPABASE_SETUP.md):
// `app/src/<flavor>/supabase.properties`, gitignored, with a checked-in `.example`. A missing file
// still builds — the app then shows its "backend not configured" state instead of crashing.
fun backendProperties(flavor: String): Properties =
  Properties().apply {
    val propertiesFile = file("src/$flavor/supabase.properties")
    if (propertiesFile.exists()) propertiesFile.inputStream().use { load(it) }
  }

fun com.android.build.api.dsl.VariantDimension.backendConfig(flavor: String) {
  val properties = backendProperties(flavor)
  fun quoted(key: String) = "\"${properties.getProperty(key, "").trim()}\""
  buildConfigField("String", "SUPABASE_URL", quoted("SUPABASE_URL"))
  buildConfigField("String", "SUPABASE_ANON_KEY", quoted("SUPABASE_ANON_KEY"))
  buildConfigField("String", "SENTRY_DSN", quoted("SENTRY_DSN"))
}

android {
    namespace = "com.codigitech.belay"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.codigitech.belay"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    flavorDimensions += "env"
    productFlavors {
        // Both flavors share the applicationId: the (FCM-only) dev Firebase Android app is
        // registered under the bare package name, and Google Services matches applicationId
        // exactly — an applicationIdSuffix here would break dev's push wiring.
        create("dev") {
            dimension = "env"
            versionNameSuffix = "-dev"
            backendConfig("dev")
        }
        create("prod") {
            dimension = "env"
            backendConfig("prod")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }
}

kotlin {
    jvmToolchain(17)
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
  androidTestImplementation(libs.androidx.room.testing)
  androidTestImplementation(libs.kotlinx.coroutines.test)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // Dependency injection
  implementation(libs.hilt.android)
  ksp(libs.hilt.android.compiler)
  implementation(libs.androidx.hilt.navigation.compose)

  // Backend: Supabase (Auth, Postgres via PostgREST, Realtime, Edge Functions) — docs/TECH_STACK.md §3
  implementation(platform(libs.supabase.bom))
  implementation(libs.supabase.auth)
  implementation(libs.supabase.postgrest)
  implementation(libs.supabase.realtime)
  implementation(libs.supabase.functions)
  // Ktor engine for supabase-kt; OkHttp so BackendHealth can intercept every response (di/BackendModule.kt)
  implementation(libs.ktor.client.okhttp)
  implementation(libs.kotlinx.serialization.json)

  // Push delivery only: FCM is the one Firebase service left (docs/TECH_STACK.md §6)
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.messaging)
  implementation(libs.kotlinx.coroutines.play.services)

  // Crash & non-fatal reporting (docs/TECH_STACK.md §6a)
  implementation(libs.sentry.android)

  // Local persistence (offline cache + sync queue, see docs/TECH_STACK.md §5)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)
  testImplementation(libs.androidx.room.testing)

  // Offline check-in sync queue (PRD §6.6)
  implementation(libs.androidx.work.runtime.ktx)
}
