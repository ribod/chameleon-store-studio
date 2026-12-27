import dev.ribod.storestudio.buildlogic.HostNatives

plugins {
    alias(libs.plugins.dev.ribod.storestudio.android.library.compose)
    alias(libs.plugins.dev.ribod.storestudio.publish)
}

description = "Records clips for videos from Compose functions, without an emulator."

android {
    namespace = "dev.ribod.storestudio.videos"
    testOptions.unitTests.isIncludeAndroidResources = true
    lint {
        abortOnError = false
    }
}

dependencies {
    implementation(platform(libs.compose.bom))

    // What the scripts are written with
    api(projects.storeStudioAnnotations)
    api(libs.compose.ui)
    api(libs.compose.ui.test)

    // What records them
    implementation(libs.robolectric)
    implementation(libs.junit)
    implementation(libs.compose.ui.test.junit4)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.test.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.compose.foundation)
    testImplementation(libs.javacpp)
    testImplementation(libs.ffmpeg)
    testRuntimeOnly(variantOf(libs.javacpp) { classifier(HostNatives.ffmpeg) })
    testRuntimeOnly(variantOf(libs.ffmpeg) { classifier(HostNatives.ffmpeg) })
}

// Robolectric would download Android on its own from Maven Central, which may refuse it in CI. This way
// Gradle does it, from the mirror in settings.gradle.kts, and keeps it in its cache.
val androidJar = configurations.dependencyScope("androidJar")
val androidJarFiles = configurations.resolvable("androidJarFiles") {
    extendsFrom(androidJar.get())
    isTransitive = false
}
dependencies { androidJar(libs.robolectric.android) }

val androidJarFolder = tasks.register<Sync>("androidJarFolder") {
    from(androidJarFiles)
    into(layout.buildDirectory.dir("robolectric"))
}

tasks.withType<Test>().configureEach {
    dependsOn(androidJarFolder)
    systemProperty("robolectric.offline", "true")
    systemProperty(
        "robolectric.dependency.dir",
        layout.buildDirectory.dir("robolectric").get().asFile.path,
    )
}
