import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use(::load)
    }
}

fun resolveSecret(key: String): String {
    val raw = System.getenv(key) ?: localProps.getProperty(key) ?: ""
    return raw.replace("\\", "\\\\").replace("\"", "\\\"")
}

android {
    namespace = "com.animeflow.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.animeflow.tv"
        minSdk = 24
        targetSdk = 35
        versionCode = 5
        versionName = "1.0.0-alpha05"

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }

        buildConfigField("String", "ANIME_FLOW_APP_ID", "\"${resolveSecret("ANIME_FLOW_APP_ID")}\"")
        buildConfigField("String", "ANIME_FLOW_SECRET", "\"${resolveSecret("ANIME_FLOW_SECRET")}\"")
        buildConfigField("String", "GITHUB_REPO", "\"Poixtig/AnimeFlowTV\"")
        buildConfigField("String", "FIXED_APK_ASSET_NAME", "\"AnimeFlowTV.apk\"")
    }

    signingConfigs {
        create("fixed") {
            storeFile = file(System.getenv("ANIMEFLOW_KEYSTORE_PATH") ?: "animeflow-tv-fixed.jks")
            storePassword = System.getenv("ANIMEFLOW_KEYSTORE_PASSWORD") ?: "animeflowtv2026"
            keyAlias = System.getenv("ANIMEFLOW_KEY_ALIAS") ?: "animeflowtv"
            keyPassword = System.getenv("ANIMEFLOW_KEY_PASSWORD") ?: "animeflowtv2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("fixed")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,INDEX.LIST,io.netty.versions.properties}"
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:scraper"))
    implementation(project(":core:player"))
    implementation(project(":core:danmaku"))
    implementation(project(":core:companion"))

    implementation(project(":feature:home"))
    implementation(project(":feature:schedule"))
    implementation(project(":feature:ranking"))
    implementation(project(":feature:search"))
    implementation(project(":feature:detail"))
    implementation(project(":feature:player"))
    implementation(project(":feature:sources"))
    implementation(project(":feature:profile"))
    implementation(project(":feature:community"))
    implementation(project(":feature:wallpaper"))
    implementation(project(":feature:downloads"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
