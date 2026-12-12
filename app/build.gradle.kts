import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun prop(name: String): String = (localProps.getProperty(name) ?: System.getenv(name) ?: "")

fun escapeForBuildConfig(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

val releaseStoreFilePath = prop("RELEASE_STORE_FILE").trim()
val releaseStorePassword = prop("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = prop("RELEASE_KEY_ALIAS").trim()
val releaseKeyPassword = prop("RELEASE_KEY_PASSWORD")
val hasReleaseSigning = releaseStoreFilePath.isNotEmpty() &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty() &&
    file(releaseStoreFilePath).exists()

android {
    namespace = "com.collector.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.collector.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        vectorDrawables { useSupportLibrary = true }

        // Default to empty keys so no variant accidentally bundles personal secrets.
        buildConfigField("String", "TMDB_API_KEY", "\"\"")
        buildConfigField("String", "OMDB_API_KEY", "\"\"")
        buildConfigField("String", "EBAY_CLIENT_ID", "\"\"")
        buildConfigField("String", "EBAY_CLIENT_SECRET", "\"\"")
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(releaseStoreFilePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            if (project.findProperty("stripApiKeys")?.toString() != "true") {
                buildConfigField("String", "TMDB_API_KEY", "\"${escapeForBuildConfig(prop("TMDB_API_KEY"))}\"")
                buildConfigField("String", "OMDB_API_KEY", "\"${escapeForBuildConfig(prop("OMDB_API_KEY"))}\"")
                buildConfigField("String", "EBAY_CLIENT_ID", "\"${escapeForBuildConfig(prop("EBAY_CLIENT_ID"))}\"")
                buildConfigField("String", "EBAY_CLIENT_SECRET", "\"${escapeForBuildConfig(prop("EBAY_CLIENT_SECRET"))}\"")
            }
        }
        release {
            // Release builds are always keyless; users enter their own keys in Settings.
            buildConfigField("String", "TMDB_API_KEY", "\"\"")
            buildConfigField("String", "OMDB_API_KEY", "\"\"")
            buildConfigField("String", "EBAY_CLIENT_ID", "\"\"")
            buildConfigField("String", "EBAY_CLIENT_SECRET", "\"\"")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.coil.compose)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode)

    implementation(libs.play.services.auth)

    testImplementation(libs.junit)
}
