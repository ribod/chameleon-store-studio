import dev.ribod.storestudio.buildlogic.isIncludedBuild
import dev.ribod.storestudio.buildlogic.wasmBrowserTarget

plugins {
    alias(libs.plugins.dev.ribod.storestudio.kmp.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// The canvas of the web editor. The CLI carries it inside, so nobody has to install Node.
if (!isIncludedBuild) {
    wasmBrowserTarget {
        outputModuleName.set("player")
        binaries.executable()
    }
    kotlin.sourceSets.named("wasmJsMain") {
        dependencies { implementation(projects.storeStudioVideoEngine) }
    }
}
