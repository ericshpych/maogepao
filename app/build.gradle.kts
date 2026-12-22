plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.ericshpy.maogepao"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.ericshpych.maogepao"
        minSdk = 35
        targetSdk = 35
        versionCode = 2
        versionName = "2.0"
        manifestPlaceholders["appLabel"] = "冒泡"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters.add("arm64-v8a") }
    }

    val spaceQaBuild = providers.gradleProperty("maopaoSpaceQa").orNull == "true"
    val companionQaBuild = providers.gradleProperty("maopaoCompanionQa").orNull == "true"
    val qaBuild = providers.gradleProperty("maopaoQa").orNull == "true"
    buildTypes {
        debug {
            if (spaceQaBuild) {
                applicationIdSuffix = ".spaceqa"
                versionNameSuffix = "-space-qa"
                manifestPlaceholders["appLabel"] = "冒泡 空间实验"
            } else if (companionQaBuild) {
                applicationIdSuffix = ".companionqa"
                versionNameSuffix = "-companion-qa"
                manifestPlaceholders["appLabel"] = "冒泡 陪伴测试"
            } else if (qaBuild) {
                applicationIdSuffix = ".qa"
                versionNameSuffix = "-qa"
                manifestPlaceholders["appLabel"] = "冒泡 2.0 测试"
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.tracking)
    implementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.ui.tooling.preview)
}

configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
