import dev.ribod.storestudio.buildlogic.isIncludedBuild
import dev.ribod.storestudio.buildlogic.wasmBrowserTarget

plugins {
    alias(libs.plugins.dev.ribod.storestudio.kmp.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

description = "Draws every frame of a Chameleon Store Studio video with Compose."

if (!isIncludedBuild) wasmBrowserTarget()

kotlin {
    sourceSets {
        commonMain { kotlin.srcDir("../store-studio-runtime/src/statusBarIcons/kotlin") }
        commonMain.dependencies {
            api(projects.storeStudioVideoModel)
            api(libs.compose.multiplatform.runtime)
            api(libs.compose.multiplatform.foundation)
            api(libs.compose.multiplatform.ui)
            // The one Compose already brings, named here to compile shaders
            implementation(libs.skiko)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(compose.desktop.currentOs)
        }
    }
}
