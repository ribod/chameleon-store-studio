package dev.ribod.storestudio.buildlogic

import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.the
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinWasmJsTargetDsl
import org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec
import org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootEnvSpec

/**
 * Adds the browser target used by the video editor canvas. Its tools come from the repositories
 * declared in `settings.gradle.kts`, because this build forbids repositories added per project.
 */
@OptIn(ExperimentalWasmDsl::class)
public fun Project.wasmBrowserTarget(configure: KotlinWasmJsTargetDsl.() -> Unit = {}) {
    extensions.configure<KotlinMultiplatformExtension> {
        wasmJs {
            browser()
            configure()
        }
    }
    // Kotlin keeps the shared copy of each tool in the root project
    setOf(this, rootProject).forEach(Project::useDeclaredWasmTools)
}

private fun Project.useDeclaredWasmTools() {
    plugins.withType<WasmNodeJsPlugin> {
        the<WasmNodeJsEnvSpec>().downloadBaseUrl.set(null as String?)
    }
    plugins.withType<WasmYarnPlugin> {
        the<WasmYarnRootEnvSpec>().downloadBaseUrl.set(null as String?)
    }
    plugins.withType<BinaryenPlugin> {
        the<BinaryenEnvSpec>().downloadBaseUrl.set(null as String?)
    }
}
