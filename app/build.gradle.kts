plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Nilai konfigurasi diambil dari GitHub Actions (Variables), bukan ditulis di kode.
// Semua nilai ini BUKAN rahasia (aplikasi publik tanpa client secret), tapi tetap divalidasi ketat.
fun env(name: String): String = System.getenv(name)?.trim().orEmpty()

val tenantId = env("CUTI_TENANT_ID")
val clientId = env("CUTI_CLIENT_ID")
val spHost = env("CUTI_SP_HOST").lowercase()
val spSite = env("CUTI_SP_SITE")
val sigHash = env("SIG_HASH").ifEmpty { "belum-dikonfigurasi" }

val guidRe = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
require(tenantId.isEmpty() || guidRe.matches(tenantId)) { "CUTI_TENANT_ID harus berupa GUID" }
require(clientId.isEmpty() || guidRe.matches(clientId)) { "CUTI_CLIENT_ID harus berupa GUID" }
require(spHost.isEmpty() || Regex("^[a-z0-9-]+\\.sharepoint\\.com$").matches(spHost)) {
    "CUTI_SP_HOST harus seperti namaperusahaan.sharepoint.com"
}
require(spSite.isEmpty() || Regex("^/(sites|teams)/[A-Za-z0-9_-]+$").matches(spSite)) {
    "CUTI_SP_SITE harus seperti /sites/NamaSitus"
}
require(Regex("^[A-Za-z0-9+/=-]+$").matches(sigHash)) { "SIG_HASH tidak valid" }

val runNumber = env("GITHUB_RUN_NUMBER").toIntOrNull() ?: 1

android {
    namespace = "com.tuan.cuti"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tuan.cuti"
        minSdk = 26
        targetSdk = 35
        versionCode = runNumber
        versionName = "1.0.$runNumber"

        buildConfigField("String", "TENANT_ID", "\"$tenantId\"")
        buildConfigField("String", "CLIENT_ID", "\"$clientId\"")
        buildConfigField("String", "SP_HOST", "\"$spHost\"")
        buildConfigField("String", "SP_SITE", "\"$spSite\"")
        buildConfigField("String", "SIG_HASH", "\"$sigHash\"")
        manifestPlaceholders["signatureHash"] = sigHash
    }

    signingConfigs {
        create("release") {
            val ks = env("KS_FILE")
            if (ks.isNotEmpty()) {
                storeFile = file(ks)
                storePassword = env("KS_PASS")
                keyAlias = "cuti"
                keyPassword = env("KS_PASS")
                storeType = "pkcs12"
            }
        }
        // Kunci khusus APK DEMO (bukan rahasia; APK demo tidak punya akses ke data asli).
        create("demo") {
            storeFile = rootProject.file("signing/demo.p12")
            storePassword = "demo-bukan-rahasia"
            keyAlias = "demo"
            keyPassword = "demo-bukan-rahasia"
            storeType = "pkcs12"
        }
    }

    flavorDimensions += "mode"
    productFlavors {
        create("prod") {
            dimension = "mode"
            buildConfigField("boolean", "DEMO", "false")
            signingConfig = signingConfigs.getByName("release")
        }
        create("demo") {
            dimension = "mode"
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            buildConfigField("boolean", "DEMO", "true")
            signingConfig = signingConfigs.getByName("demo")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST") }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.microsoft.identity.client:msal:5.10.2")
}
