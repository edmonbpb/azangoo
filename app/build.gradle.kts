import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The release key lives outside the repository; keystore.properties is gitignored and never committed.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) keystorePropertiesFile.reader().use { load(it) }
}

android {
    namespace = "com.azangoo.adhan"
    compileSdk = 34

    signingConfigs {
        if (keystorePropertiesFile.isFile) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.azangoo.adhan"
        // Android 10 Go (API 29+)
        minSdk = 29
        // Bazaar refuses releases below target 32, so the app targets 34; minSdk 29 above is what
        // keeps Android 10 Go supported.
        targetSdk = 34
        versionCode = 4
        versionName = "2.1.2"
        resourceConfigurations += listOf("en", "fa")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Bazaar rejects a package whose signature differs from the published one, and the first
            // uploaded package can never be deleted. So a release signed with the debug key would
            // burn the app id. signingConfig stays null here and the guard below fails the build;
            // only release tasks are checked so debug builds are unaffected.
            if (keystorePropertiesFile.isFile) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/kotlin")
        }
        getByName("test") {
            java.srcDirs("src/test/kotlin")
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/*.version", "META-INF/*.kotlin_module", "DebugProbesKt.bin")
    }

    lint {
        // Errors fail the build. Before this, abortOnError = false hid 155 orphaned palette
        // resources and six real mistakes; they are fixed, not silenced, and app/lint.xml is empty
        // because the old ExpiredTargetSdkVersion exception went away with target 34.
        abortOnError = true
        disable += setOf("GradleDependency", "ObsoleteLintCustomCheck")
    }
}

// A release build without the shared key would sign with the debug certificate, and Bazaar then
// refuses the package forever (the first upload cannot be replaced). Fail loudly, but only when a
// release assembly or bundle is actually requested, so `assembleDebug` and unit tests keep working.
gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any { task ->
        task.project == project && task.name in setOf(
            "assembleRelease",
            "bundleRelease",
            "packageRelease",
            "packageReleaseBundle"
        )
    }
    if (wantsRelease && !keystorePropertiesFile.isFile) {
        throw GradleException(
            "Release signing key missing: keystore.properties was not found at " +
                "${keystorePropertiesFile.path}. A release build must be signed with the same key " +
                "as the published package; refusing to fall back to the debug key. Restore " +
                "keystore.properties (storeFile/storePassword/keyAlias/keyPassword) and rebuild. " +
                "| کلید امضای انتشار پیدا نشد (keystore.properties). بستهٔ ریلیز باید با همان " +
                "کلید نسخهٔ منتشرشده امضا شود؛ بیلد متوقف شد."
        )
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.localbroadcastmanager:localbroadcastmanager:1.1.0")
    // 1.0.1 is the newest release whose minCompileSdk is 31; 1.2.0 needs compileSdk 35.
    implementation("androidx.core:core-splashscreen:1.0.1")
    // Bazaar's in-app updater. Ships as an AAR on JitPack; requires the Bazaar app on the device.
    implementation("com.github.cafebazaar:bazaarUpdater:1.2.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
}
