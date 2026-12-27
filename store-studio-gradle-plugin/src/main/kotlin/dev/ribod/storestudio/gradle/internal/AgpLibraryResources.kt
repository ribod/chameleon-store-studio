package dev.ribod.storestudio.gradle.internal

import com.android.build.api.dsl.KotlinMultiplatformAndroidHostTest
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.Project
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * The only place that touches AGP's typed API. Kept in its own class so the plugin class itself
 * loads in projects without AGP; this object is only loaded once an Android library plugin applies.
 */
internal object AgpLibraryResources {

    /**
     * Enables `includeAndroidResources` for the library's unit tests (KMP: host tests) when
     * [enabled] is true, and captures the KMP namespace into [namespace]. Runs in `finalizeDsl`,
     * i.e. after the build script, so values set in `storeStudio { }` are honored.
     */
    fun configure(
        project: Project,
        kmp: Boolean,
        enabled: Provider<Boolean>,
        namespace: Property<String>,
    ) {
        if (kmp) {
            project.extensions.getByType(KotlinMultiplatformAndroidComponentsExtension::class.java)
                .finalizeDsl { dsl ->
                    dsl.namespace?.let(namespace::set)
                    if (enabled.get()) hostTests(project)
                }
        } else {
            project.extensions.getByType(LibraryAndroidComponentsExtension::class.java)
                .finalizeDsl { dsl ->
                    if (enabled.get()) dsl.testOptions.unitTests.isIncludeAndroidResources = true
                }
        }
    }

    /** They can only be turned on once, so the ones the module already has are changed. */
    private fun hostTests(project: Project) {
        val android = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            .targets.withType(KotlinMultiplatformAndroidLibraryTarget::class.java)
        android.forEach { target ->
            val tests = target.compilations.filterIsInstance<KotlinMultiplatformAndroidHostTest>()
            if (tests.isEmpty()) target.withHostTest { isIncludeAndroidResources = true }
            tests.forEach { it.isIncludeAndroidResources = true }
        }
    }
}
