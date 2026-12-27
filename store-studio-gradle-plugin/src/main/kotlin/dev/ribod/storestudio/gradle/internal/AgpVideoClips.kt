package dev.ribod.storestudio.gradle.internal

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import dev.ribod.storestudio.gradle.StoreStudioBuildConfig
import dev.ribod.storestudio.gradle.dsl.StoreStudioExtension
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Compiles `src/videos/kotlin`, where the clips are, with the unit tests: they see all of the app and
 * never travel inside it. Only for the modules that have that folder.
 */
internal object AgpVideoClips {
    private const val FOLDER = "src/videos"

    fun hasClips(project: Project): Boolean = project.file(FOLDER).isDirectory

    fun configure(project: Project, extension: StoreStudioExtension, kmp: Boolean) {
        if (!hasClips(project)) return
        val components = project.extensions
        val test: String
        if (kmp) {
            test = "androidHostTest"
            project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
                components.getByType(KotlinMultiplatformExtension::class.java).sourceSets
                    .matching { it.name == test }
                    .configureEach { it.kotlin.srcDir("$FOLDER/kotlin") }
            }
        } else {
            test = "test"
            val app = components.findByType(ApplicationAndroidComponentsExtension::class.java)
            val library = components.findByType(LibraryAndroidComponentsExtension::class.java)
            app?.finalizeDsl { dsl ->
                dsl.testOptions.unitTests.isIncludeAndroidResources = true
                dsl.sourceSets.getByName(test).kotlin.directories.add("$FOLDER/kotlin")
            }
            library?.finalizeDsl { dsl ->
                dsl.sourceSets.getByName(test).kotlin.directories.add("$FOLDER/kotlin")
            }
        }
        val dependency = extension.autoDependencies.zip(extension.pluginVersion) { auto, version ->
            if (auto) "dev.ribod.storestudio:store-studio-videos:$version" else null
        }
        project.configurations.matching { it.name == "${test}Implementation" }.configureEach {
            it.dependencies.addLater(dependency.map(project.dependencies::create))
        }
    }
}
