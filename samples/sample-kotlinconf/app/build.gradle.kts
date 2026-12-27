import dev.ribod.storestudio.annotations.DeviceFamily

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.storestudio)
}

android {
    namespace = "org.jetbrains.kotlinconf"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.jetbrains.kotlinconf"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.storestudio.annotations)
    implementation(libs.storestudio.runtime)
}

// Chameleon comes from the sources around this sample, and there the page of the editor is only in
// the installed program: ./gradlew :store-studio-video-cli:installDist
val chameleon = rootDir.resolve("../../store-studio-video-cli/build/install/chameleon/lib")
if (chameleon.isDirectory) dependencies { "storeStudioVideo"(fileTree(chameleon)) }

storeStudio {
    variant.set("debug")
    targets.set(setOf(
        dev.ribod.storestudio.annotations.StoreTarget.PLAY_STORE,
        dev.ribod.storestudio.annotations.StoreTarget.APP_STORE,
    ))
    defaultDevices.set(setOf(
        dev.ribod.storestudio.annotations.DeviceFamily.PHONE,
        dev.ribod.storestudio.annotations.DeviceFamily.TABLET_7,
        dev.ribod.storestudio.annotations.DeviceFamily.TABLET,
    ))
    appStore {
        extraIphoneSizes.set(setOf("IPHONE_6_5"))
    }
    locales {
        register("en-US")
        register("es-MX") {
            playStore.set("es-419")
        }
    }
    export {
        background.set("#19191C")
        sizeTolerancePx.set(2)
    }
    validation {
        failOnWarning.set(false)
    }
    videos {
        // Every device family Chameleon knows; without this, the ones of defaultDevices
        devices.set(DeviceFamily.entries.toSet())
        directory.set(rootProject.layout.projectDirectory.dir("videos"))
    }
    reports {
        appName.set("KotlinConf")
        developerName.set("JetBrains")
        category.set("Events")
    }
}
