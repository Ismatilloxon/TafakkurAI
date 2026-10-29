import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(projects.shared)

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)

    // Ktor engine + Koin for Application bootstrap (including widget-only launches).
    implementation("io.ktor:ktor-client-okhttp:3.0.1")
    implementation("io.insert-koin:koin-core:4.0.0")

    testImplementation(libs.junit)
    // org.json is provided by Android at runtime; use its JVM implementation in parser tests.
    testImplementation("org.json:json:20240303")
}

android {
    namespace = "com.example.tafakkurai"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.example.tafakkurai"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "com.example.tafakkurai.surfaces.SurfaceSmokeInstrumentation"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    // Widgets follow the in-app language, which may differ from the device language.
    bundle { language { enableSplit = false } }
    buildFeatures {
        buildConfig = true
    }
    buildTypes {
        getByName("debug") {
            buildConfigField(
                "String",
                "TAFAKKUR_API_BASE_URL",
                "\"http://10.0.2.2:8080/\"",
            )
        }
        getByName("release") {
            isMinifyEnabled = false
            buildConfigField(
                "String",
                "TAFAKKUR_API_BASE_URL",
                "\"https://80-225-79-136.sslip.io/\"",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
