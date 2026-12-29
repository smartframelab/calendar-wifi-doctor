import java.security.MessageDigest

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
        versionCode = 33
        versionName = "0.11.11-dev"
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

// Always ship the signed Agent. Reject missing and unexpected release inputs.
val offlineDir=providers.gradleProperty("offlineAgentDir").orNull?.let { file(it) } ?: rootProject.file("offline")
android.sourceSets.getByName("main").assets.srcDir(offlineDir)
val verifyAgent by tasks.registering {
    val apk=offlineDir.resolve("DisplayAgent.apk")
    inputs.file(apk)
    doLast {
        require(offlineDir.listFiles()?.singleOrNull()==apk) { "Expected only DisplayAgent.apk" }
        val hash=MessageDigest.getInstance("SHA-256").digest(apk.readBytes()).joinToString("") { "%02x".format(it) }
        check(hash=="880ff2ab81396d5f0c8870740361e88dc3b7f98e0560a0fd26bf18edaea5a022") {
            "Unexpected Display Agent asset"
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyAgent) }
