import dev.ribod.storestudio.buildlogic.isIncludedBuild
import dev.ribod.storestudio.buildlogic.wasmBrowserTarget

plugins {
    alias(libs.plugins.dev.ribod.storestudio.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

description = "Format, validation and timeline of Chameleon Store Studio videos."

if (!isIncludedBuild) wasmBrowserTarget()

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
