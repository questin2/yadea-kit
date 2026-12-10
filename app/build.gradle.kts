plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.yadea.kit"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yadea.kit"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        // 版本号唯一来源：界面里一律读 BuildConfig.VERSION_NAME，不要再手写
        versionName = "0.7.0-alpha"
        resourceConfigurations += listOf("zh", "en")

        // 密钥一律不入库：构建时用 -Pyadea.cloudSecret=xxx / -Pamap.key=xxx 注入，留空则相关通道自动关闭
        val yadeaSecret = (project.findProperty("yadea.cloudSecret") as String?) ?: ""
        val amapKey = (project.findProperty("amap.key") as String?) ?: ""
        buildConfigField("String", "YADEA_CLOUD_SECRET", "\"$yadeaSecret\"")
        buildConfigField("String", "AMAP_KEY", "\"$amapKey\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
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
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
