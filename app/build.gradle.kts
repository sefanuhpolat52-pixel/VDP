plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.chaquopy)
}

// gradle.properties içindeki değerleri okur
fun prop(anahtar: String, varsayilan: String = ""): String =
    (project.findProperty(anahtar) as String?) ?: varsayilan

val keystoreDosyasi = rootProject.file(prop("VDP_KEYSTORE_FILE", "keystore.jks"))
val imzaVar = keystoreDosyasi.exists()

// Sürüm iş numarasından gelir; güncelleme denetimi buna dayanır
val surumKodu = prop("versionCode", "1").toIntOrNull() ?: 1
val surumAdi = prop("versionName", "0.1.0")

// Kök assets klasörü derleme öncesi modül içine kopyalanır
// Böylece device.wvd gibi ikili dosyalar tek yerde durur, çift kayıt olmaz
val assetsKopyala = tasks.register<Copy>("assetsKopyala") {
    from(rootProject.file("assets"))
    into(layout.projectDirectory.dir("src/main/assets"))
}

tasks.named("preBuild") {
    dependsOn(assetsKopyala)
}

android {
    namespace = "com.vdp.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vdp.app"
        minSdk = 26
        targetSdk = 35
        versionCode = surumKodu
        versionName = surumAdi

        // Sadece 64 bit kol desteği
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        create("release") {
            if (imzaVar) {
                storeFile = keystoreDosyasi
                storePassword = prop("VDP_KEYSTORE_PASSWORD")
                keyAlias = prop("VDP_KEY_ALIAS")
                keyPassword = prop("VDP_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (imzaVar) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Gömülü Python ortamı ve paketleri
// Her paket tek satırda ve sürümü sabit; aynı paket iki kez yazılmaz
chaquopy {
    defaultConfig {
        version = "3.11"
        pip {
            install("requests")
            install("httpx")
            install("cryptography")
            install("pycryptodome==3.21.0")
            install("pycryptodomex==3.21.0")
            install("pywidevine==1.7.0")
            install("yt-dlp")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.exoplayer.dash)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.security.crypto)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.ui.tooling)
}
