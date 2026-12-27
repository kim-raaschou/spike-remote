import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "spikeremote.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "spike-remote"
            packageVersion = "1.0.0"
        }
    }
}

tasks.register<JavaExec>("probe") {
    group = "application"
    mainClass = "spikeremote.desktop.MainKt"
    classpath = sourceSets["main"].runtimeClasspath
    args("--probe")
}
