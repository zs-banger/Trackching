import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment) // P5-1: the app lock prompt needs a FragmentActivity

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

// P5-4: the release key. On your computer it comes from keystore.properties (never committed);
// on CI from the TRACKCHING_* secrets. Without either (a fork's PR), release falls back to the debug key.
val keyFile = rootProject.file("keystore.properties")
val keyProps = Properties().apply { if (keyFile.exists()) keyFile.inputStream().use { load(it) } }
fun releaseSecret(name: String, env: String): String? = keyProps.getProperty(name) ?: System.getenv(env)
val releaseStore = releaseSecret("storeFile", "TRACKCHING_KEYSTORE_PATH")
val hasReleaseKey = releaseStore != null

android {
    namespace = "app.trackching"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.trackching"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // P5-5: the one place the version lives. Each release: versionCode + 1 (Android only installs a higher
        // number over a lower one), versionName as MAJOR.MINOR.PATCH, a CHANGELOG entry, and a matching vX.Y.Z tag.
        versionCode = 4
        versionName = "1.0.3"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseStore!!)
                storePassword = releaseSecret("storePassword", "TRACKCHING_KEYSTORE_PASSWORD")
                keyAlias = releaseSecret("keyAlias", "TRACKCHING_KEY_ALIAS")
                keyPassword = releaseSecret("keyPassword", "TRACKCHING_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            // A separate app next to the everyday one: own icon, own database.
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            // P5-4: R8 removes unused code and resources, so the APK is smaller and harder to pick apart.
            // P6-12: back on after 1.0.1 turned it off. The 1.0.0 launch crash is fixed by the keep rules in
            // proguard-rules.pro. Test a shrunk build (the qa variant below) on a phone before every release.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("release")
            } else {
                logger.lifecycle("No release key found: the release APK is signed with the debug key.")
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // P6-12: "Trackching QA", a shrunk build next to the everyday app, to test R8 on a phone without
        // touching real data. Same settings as release, but its own app id and the debug key.
        create("qa") {
            initWith(getByName("release"))
            applicationIdSuffix = ".qa"
            versionNameSuffix = "-qa"
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}
