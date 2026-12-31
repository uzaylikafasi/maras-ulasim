import java.util.Properties

// Yayın imzası depoda durmaz: ~/.config/maras-ulasim-imza/signing.properties (ya da MARAS_SIGNING ile başka yol)
val signingFile = file(System.getenv("MARAS_SIGNING") ?: "${System.getProperty("user.home")}/.config/maras-ulasim-imza/signing.properties")
val signing = Properties().apply { if (signingFile.isFile) signingFile.inputStream().use(::load) }

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Android 6 (API 23) için ayrı APK: ./gradlew :app:assembleRelease -Peski=true  (normal sürüm Android 8+ kalır)
val eski = providers.gradleProperty("eski").orNull == "true"
// Haritasız hafif APK (MapLibre yok, Android 6+): ./gradlew :app:assembleRelease -Plite=true
val lite = providers.gradleProperty("lite").orNull == "true"
val eskiTelefon = eski || lite
// Özellik anahtarları ozellikler.properties'te; komut satırından tek tek (-PADI=false) ya da hepsi (-Pozellikler=false) değişir
val ozellikler = Properties().apply { rootProject.file("ozellikler.properties").inputStream().use(::load) }

android {
    namespace = "com.uzaylikafasi.marasulasim"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.uzaylikafasi.marasulasim"
        minSdk = if (eskiTelefon) 23 else 26
        targetSdk = 35
        versionCode = 16
        versionName = "2.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
        if (!lite) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    signingConfigs {
        if (signing.isNotEmpty()) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-dev" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    defaultConfig {
        buildConfigField("boolean", "ESKI_ANDROID", eski.toString())
        buildConfigField("boolean", "LITE", lite.toString())
        ozellikler.stringPropertyNames().sorted().forEach { ad ->
            val deger = providers.gradleProperty(ad).orNull ?: providers.gradleProperty("ozellikler").orNull ?: ozellikler.getProperty(ad)
            buildConfigField("boolean", ad, (deger.trim() == "true").toString())
        }
    }
    sourceSets["main"].java.srcDir(if (lite) "src/lite/java" else "src/full/java")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = eskiTelefon // Android 6'da java.time için
    }
    kotlinOptions { jvmTarget = "17" }
    // Harita kütüphanesi APK içinde sıkıştırılır: indirme küçülür, kurulumda telefonda açılır (kurulu yer büyür).
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"; jniLibs.useLegacyPackaging = true }
    // Telefon ve tabletler için küçük arm64 APK'sı da üretilir (paylaşma sınırı 30 MB); evrensel APK da kalır
    // Lite APK'da yerel kütüphane yok: tek evrensel APK yeter
    splits { abi { isEnable = !lite; reset(); include("arm64-v8a"); isUniversalApk = true } }
    // Harita stilleri yalnız MapLibre'ye lazım
    if (lite) androidResources { ignoreAssetsPattern = "!harita" }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    if (eskiTelefon) coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(platform("androidx.compose:compose-bom:2025.08.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    if (!lite) implementation("org.maplibre.gl:android-sdk-opengl:13.7.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
