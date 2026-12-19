import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
    alias(libs.plugins.moshix)
    alias(libs.plugins.navigation.safeargs)
}

// Release signing. Values come from environment variables (CI) or, failing that, from a
// local, git-ignored keystore.properties. With neither, release builds are left unsigned.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) FileInputStream(file).use { load(it) }
}

fun signingValue(env: String, property: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(property)?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("UMBRA_KEYSTORE_FILE", "storeFile")
val hasReleaseSigning = releaseStoreFile != null && rootProject.file(releaseStoreFile).exists()

android {
    namespace = Config.namespace

    compileSdk {
        version = release(Config.compileSdk) {
            minorApiLevel = Config.compileSdkMinor
        }
    }

    defaultConfig {
        applicationId = Config.applicationId

        minSdk = Config.minSdk
        targetSdk = Config.targetSdk

        versionCode = Config.versionCode
        versionName = Config.versionName

        resValue("string", "app_name", Config.appName)
        buildConfigField("String", "SOURCE_URL", "\"${Config.sourceUrl}\"")
        buildConfigField("String", "MATRIX_URL", "\"${Config.matrixUrl}\"")
        buildConfigField("String", "CONTACT_EMAIL", "\"${Config.contactEmail}\"")

        testInstrumentationRunner = "com.cosmos.unreddit.HiltTestRunner"

        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = signingValue("UMBRA_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("UMBRA_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("UMBRA_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        getByName("release") {
            // Reproducible builds: no Git details in the APK, so a build from a source
            // archive (no .git) matches one from a checkout.
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
        getByName("debug") {
            applicationIdSuffix = ".dev"
            isDebuggable = true
        }
    }

    // Google's encrypted dependency report is unreadable by F-Droid-style scanners.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        // Robolectric needs merged Android resources to inflate layouts in unit tests.
        unitTests.isIncludeAndroidResources = true
        // ./gradlew testDebugUnitTest --tests '*ThemeRenderTest' -PthemeRenderDir=/tmp/x
        // draws every layout to a PNG for before/after theme comparisons.
        val themeRenderDir = providers.gradleProperty("themeRenderDir").orNull
        unitTests.all { test ->
            themeRenderDir?.let { test.systemProperty("themeRenderDir", it) }
        }
    }

    buildFeatures {
        viewBinding = true
        compose = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

// Room's MigrationTestHelper reads the exported schemas as assets. Robolectric only sees the
// debug variant's assets, so they go there (debug builds only; never in a release APK).
android.sourceSets.getByName("debug").assets.directories.add("$projectDir/schemas")

// Tests that run both on the JVM (Robolectric) and on a device or emulator: the smoke test.
listOf("test", "androidTest").forEach {
    android.sourceSets.getByName(it).kotlin.directories.add("src/sharedTest/java")
}

dependencies {
    constraints {
        // Media3 brings Guava 33.3.1, affected by GHSA-xxph-c9ww-hj94 (only reachable through
        // Java deserialization, which the app doesn't use). Raise it so scanners stay quiet.
        implementation(libs.guava) { because("GHSA-xxph-c9ww-hj94, fixed in 33.7.2") }
    }
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    // Hilt 2.61 reads Kotlin metadata only up to 2.4. Remove once a Hilt release supports
    // the Kotlin version in use.
    ksp(libs.kotlin.metadata.jvm)
    annotationProcessor(libs.kotlin.metadata.jvm)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.fragment)
    implementation(libs.androidx.hilt.work)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.coordinatorlayout)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.preference.ktx)

    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)

    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.paging.runtime.ktx)

    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.material)

    // Jetpack Compose, moved in screen by screen; fragments host it in a ComposeView.
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.runtime.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.browser)

    implementation(libs.androidx.core.splashscreen)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)

    implementation(libs.moshi)
    implementation(libs.moshi.adapters)

    implementation(libs.okhttp)
    implementation(libs.okio)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.coil)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)

    implementation(libs.jsoup)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.android.compiler)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.android.compiler)
}
