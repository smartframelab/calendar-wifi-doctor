plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

android {
    namespace = "com.smartframelab.displayagent"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.smartframelab.displayagent"
        minSdk = 26
        targetSdk = 36
        versionCode = 24
        versionName = "0.10.6-dev"
    }
    buildFeatures { compose = true }
}

android.sourceSets.getByName("main").kotlin.srcDir("../protocol")

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
}

// Package the same license notices without bundling the phone catalog.
val agentNotices = tasks.register<Sync>("agentNotices") {
    from("../../shared/Notices.txt")
    into(layout.buildDirectory.dir("generated/notices"))
}
android.sourceSets["main"].assets.srcDir("build/generated/notices")
tasks.named("preBuild").configure { dependsOn(agentNotices) }
