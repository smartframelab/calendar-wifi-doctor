plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

android {
    namespace = "com.smartframelab.wifidoctor"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.smartframelab.wifidoctor"
        minSdk = 26
        targetSdk = 36
        versionCode = 19
        versionName = "0.10.1-dev"
    }
    sourceSets["main"].assets.srcDir("../../shared")
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
    testImplementation("junit:junit:4.13.2")
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
}
android.sourceSets.getByName("main").kotlin.srcDir("../protocol")

// Optional offline copy. Supply a directory containing only a signed DisplayAgent.apk.
providers.gradleProperty("offlineAgentDir").orNull?.let { dir ->
    require(file(dir).listFiles()?.map { it.name } == listOf("DisplayAgent.apk"))
    android.sourceSets.getByName("main").assets.srcDir(dir)
}
