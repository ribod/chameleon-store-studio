package dev.ribod.storestudio.gradle

import dev.ribod.storestudio.core.image.AppIconResolver
import dev.ribod.storestudio.gradle.dsl.StoreStudioExtension
import dev.ribod.storestudio.gradle.internal.RendererProcessSlots
import dev.ribod.storestudio.gradle.internal.UnpackLayoutlibTransform
import dev.ribod.storestudio.gradle.internal.parseDurationOption
import dev.ribod.storestudio.gradle.internal.parsePositiveIntOption
import dev.ribod.storestudio.gradle.tasks.ExportStoreMetadataTask
import dev.ribod.storestudio.gradle.tasks.LayoutlibRenderTask
import dev.ribod.storestudio.gradle.tasks.MergeStoreManifestTask
import dev.ribod.storestudio.gradle.tasks.ParseStoreMetadataTask
import dev.ribod.storestudio.gradle.tasks.RobolectricFallbackTask
import dev.ribod.storestudio.gradle.tasks.StoreDoctorTask
import dev.ribod.storestudio.gradle.tasks.StoreDumpTask
import dev.ribod.storestudio.gradle.tasks.StoreExportTask
import dev.ribod.storestudio.gradle.tasks.StoreValidateTask
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import java.io.File
import java.time.Duration

internal fun registerDiagnosticsTasks(project: Project, extension: StoreStudioExtension) {
    val tasks = project.tasks
    tasks.register("storeDoctor", StoreDoctorTask::class.java) { task ->
        task.configuredVariant.set(extension.variant)
        task.androidPluginApplied.set(
            project.pluginManager.hasPlugin("com.android.application") ||
                project.pluginManager.hasPlugin("com.android.library"),
        )
        task.kspPluginApplied.set(project.pluginManager.hasPlugin("com.google.devtools.ksp"))
        task.hasGooglePlayConfigured.set(extension.publishing.googlePlay.packageName.isPresent)
        task.hasAppStoreConfigured.set(extension.publishing.appStore.bundleId.isPresent)
        task.targets.set(extension.targets.map { list -> list.map { it.name }.toSet() })
    }

    tasks.register("storeDump", StoreDumpTask::class.java) { task ->
        task.variant.set(extension.variant)
        task.targets.set(extension.targets.map { list -> list.map { it.name }.toSet() })
        task.defaultDevices.set(
            extension.defaultDevices.map { list -> list.map { it.name }.toSet() },
        )
        task.locales.set(extension.locales.map { it.name })
        task.renderingEngine.set(extension.rendering.engine.map { it.name })
        task.baselineComparison.set(extension.baseline.comparison.map { it.name })
    }
}

internal fun registerCorePipelineTasks(
    project: Project,
    extension: StoreStudioExtension,
    layoutlibConfigs: LayoutlibConfigurations,
): PipelineTaskRefs {
    val tasks = project.tasks
    val layout = project.layout

    // The unpacked Layoutlib comes from a cached artifact transform shared by all modules;
    // storePrepareLayoutlib remains as the lifecycle task that materializes it.
    val unpackedLayoutlib = UnpackLayoutlibTransform.register(
        project,
        layoutlibConfigs.runtime,
        layoutlibConfigs.resources,
    )
    val prepareLayoutlibTask = tasks.register("storePrepareLayoutlib") { task ->
        task.group = "store studio"
        task.description =
            "Resolves the headless Layoutlib native runtime (cached per version)."
        task.dependsOn(unpackedLayoutlib)
    }

    val mergeManifestTask = tasks.register(
        "storeMergeManifest",
        MergeStoreManifestTask::class.java,
    ) { task ->
        task.mergedManifest.set(layout.buildDirectory.file("store/manifest/merged.json"))
    }

    // Register headless rendering execution task, allowing CI jobs to tune runner resources via -P
    val effectiveMaxParallelProcesses = project.providers
        .gradleProperty("storeStudio.rendering.maxParallelProcesses")
        .map { parsePositiveIntOption(it, "storeStudio.rendering.maxParallelProcesses") }
        .orElse(extension.rendering.maxParallelProcesses)
    val effectiveBatchSize = project.providers
        .gradleProperty("storeStudio.rendering.batchSize")
        .map { parsePositiveIntOption(it, "storeStudio.rendering.batchSize") }
        .orElse(extension.rendering.batchSize)
    val effectiveStallTimeout = project.providers
        .gradleProperty("storeStudio.rendering.stallTimeout")
        .map { parseDurationOption(it, "storeStudio.rendering.stallTimeout") }
        .orElse(extension.rendering.stallTimeout)
    extension.rendering.startupTimeout.convention(
        effectiveStallTimeout.map { maxOf(it, Duration.ofMinutes(3)) },
    )
    val effectiveStartupTimeout = project.providers
        .gradleProperty("storeStudio.rendering.startupTimeout")
        .map { parseDurationOption(it, "storeStudio.rendering.startupTimeout") }
        .orElse(extension.rendering.startupTimeout)

    val rendererSlots =
        RendererProcessSlots.register(project, effectiveMaxParallelProcesses)
    val renderTask = tasks.register("storeRender", LayoutlibRenderTask::class.java) { task ->
        task.processSlots.set(rendererSlots)
        task.usesService(rendererSlots)
        task.dependsOn(prepareLayoutlibTask)
        task.dependsOn(mergeManifestTask)
        task.manifestFile.set(mergeManifestTask.flatMap { it.mergedManifest })
        task.rendererClasspath.from(layoutlibConfigs.renderer)
        task.layoutlibDir.from(unpackedLayoutlib)
        task.layoutlibVersion.set(extension.rendering.layoutlibVersion)
        task.rendererVersion.set(extension.rendering.rendererVersion)
        task.engine.set(extension.rendering.engine)
        task.fallbackEngine.set(extension.rendering.fallbackEngine)
        task.batchSize.set(effectiveBatchSize)
        task.maxParallelProcesses.set(effectiveMaxParallelProcesses)
        task.executionTimeout.set(extension.rendering.timeout)
        task.startupTimeout.set(effectiveStartupTimeout)
        task.stallTimeout.set(effectiveStallTimeout)
        task.rendererJvmArgs.set(extension.rendering.rendererJvmArgs)
        task.statusBar.set(project.provider { extension.statusBar.toSystemProperty() })
        task.targets.set(extension.targets)
        task.defaultDevices.set(extension.defaultDevices)
        task.extraIphoneSizes.set(extension.appStore.extraIphoneSizes)
        task.locales.set(
            project.provider {
                extension.locales.map { it.name }.ifEmpty { listOf("en-US") }
            },
        )
        task.workDir.set(layout.buildDirectory.dir("store/render/work"))
        task.rawImagesDir.set(layout.buildDirectory.dir("store/render/raw"))
        task.semanticsDir.set(layout.buildDirectory.dir("store/semantics"))
        task.renderIndex.set(layout.buildDirectory.file("store/render/index.json"))
        task.failedJobsFile.set(layout.buildDirectory.file("store/render/failed_jobs.json"))
        task.apiLevel.convention("36")
        task.namespace.convention("")
        task.kmpModule.convention(false)
        task.libraryModule.convention(false)
    }

    // Register Robolectric fallback task
    val robolectricTask = tasks.register(
        "storeRenderRobolectric",
        RobolectricFallbackTask::class.java,
    ) { task ->
        task.failedJobsFile.set(renderTask.flatMap { it.failedJobsFile })
        task.renderIndexFile.set(renderTask.flatMap { it.renderIndex })
        // Its own outputs: storeRender's stay untouched, so both are up to date and cacheable
        task.fallbackIndexFile.set(
            layout.buildDirectory.file("store/render/robolectric/index.json"),
        )
        task.fallbackImagesDir.set(layout.buildDirectory.dir("store/render/robolectric/raw"))
        task.fallbackSemanticsDir.set(
            layout.buildDirectory.dir("store/render/robolectric/semantics"),
        )
        task.workDir.set(layout.buildDirectory.dir("store/render/robolectric-work"))
        task.fallbackEngine.set(extension.rendering.fallbackEngine)
        task.processTimeout.set(extension.rendering.fallbackTimeout)
        task.jvmArgs.set(extension.rendering.fallbackJvmArgs)
        task.statusBar.set(project.provider { extension.statusBar.toSystemProperty() })
        task.processSlots.set(rendererSlots)
        task.usesService(rendererSlots)
        task.namespace.convention("")
    }

    renderTask.configure { task ->
        task.finalizedBy(robolectricTask)
    }

    // Register export and validation pipeline tasks
    val exportTask = tasks.register("storeExport", StoreExportTask::class.java) { task ->
        task.renderIndex.set(renderTask.flatMap { it.renderIndex })
        task.rawImagesDir.set(renderTask.flatMap { it.rawImagesDir })
        task.semanticsDir.set(renderTask.flatMap { it.semanticsDir })
        task.fallbackIndexFile.set(robolectricTask.flatMap { it.fallbackIndexFile })
        task.fallbackImagesDir.set(robolectricTask.flatMap { it.fallbackImagesDir })
        task.fallbackSemanticsDir.set(robolectricTask.flatMap { it.fallbackSemanticsDir })
        task.mergedManifest.set(mergeManifestTask.flatMap { it.mergedManifest })
        task.backgroundColor.set(extension.export.background)
        task.sizeTolerancePx.set(extension.export.sizeTolerancePx)
        task.sizeMismatchPolicy.set(extension.export.sizeMismatchPolicy)
        task.jpegFallback.set(extension.export.jpegFallback)
        task.jpegQuality.set(extension.export.jpegQuality)
        task.layout.set(extension.export.layout)
        task.lowercaseFolders.set(extension.export.lowercaseFolders)
        task.exportDirectory.set(layout.buildDirectory.dir("store/export"))
        task.exportIndexFile.set(layout.buildDirectory.file("store/export/index.json"))
    }

    tasks.register("exportStoreAssets", DefaultTask::class.java) { task ->
        task.group = "store studio"
        task.description = "Exports, flattens, and optimizes visual store assets."
        task.dependsOn(exportTask)
    }

    val metaDirProvider = project.provider {
        val dir = extension.metadata.directory.orNull?.asFile
        if (dir != null && dir.exists()) extension.metadata.directory.get() else null
    }
    val playLocalesProvider = project.provider {
        extension.locales.associate { it.name to (it.playStore.orNull ?: it.name) }
    }
    val appStoreLocalesProvider = project.provider {
        extension.locales.associate { it.name to (it.appStore.orNull ?: it.name) }
    }

    // Icons: configured value, else the platform's convention. Roots are the module and the build
    // root, because the iOS icon of a multiplatform project lives outside the shared module.
    val iconRoots = listOf(
        project.projectDir,
        project.isolated.rootProject.projectDirectory.asFile,
    ).distinct()
    val googlePlayIcon = extension.icons.googlePlay.asFile
        .orElse(project.provider { AppIconResolver.findAndroid(iconRoots) })
    val appStoreIcon = extension.icons.appStore.asFile
        .orElse(project.provider { AppIconResolver.findIos(iconRoots) })
    // Previews fall back to the other platform's icon; publishing never does
    val googlePlayPreviewIcon = googlePlayIcon.orElse(appStoreIcon)
    val appStorePreviewIcon = appStoreIcon.orElse(googlePlayIcon)
    val googlePlayIconFile = layout.file(googlePlayIcon)
    val googlePlayPreviewIconFile = layout.file(googlePlayPreviewIcon)
    val appStorePreviewIconFile = layout.file(appStorePreviewIcon)
    fun moduleRelative(icon: Provider<File>) =
        icon.map { it.canonicalFile.relativeTo(project.projectDir.canonicalFile).path }

    val parseMetadataTask = tasks.register(
        "storeParseMetadata",
        ParseStoreMetadataTask::class.java,
    ) { task ->
        task.metadataDirectory.set(metaDirProvider)
        task.defaultLocale.set(extension.metadata.defaultLocale)
        task.configuredLocales.set(
            project.provider {
                extension.locales.map { it.name }.ifEmpty { listOf("en-US") }.toSet()
            },
        )
        task.googlePlayIcon.set(moduleRelative(googlePlayPreviewIcon))
        task.appStoreIcon.set(moduleRelative(appStorePreviewIcon))
        task.metadataFile.set(layout.buildDirectory.file("store/metadata/metadata.json"))
    }

    val exportMetadataTask = tasks.register(
        "storeExportMetadata",
        ExportStoreMetadataTask::class.java,
    ) { task ->
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })
        task.layout.set(extension.export.layout)
        task.lowercaseFolders.set(extension.export.lowercaseFolders)
        task.targets.set(extension.targets)
        // A sibling of store/export: storeExport owns and wipes that directory, and
        // overlapping outputs would disable caching for both tasks.
        task.outputDirectory.set(layout.buildDirectory.dir("store/export-metadata"))
    }
    // A plain storeExport also produces the texts; the image task stays independent.
    exportTask.configure { it.finalizedBy(exportMetadataTask) }

    val validateTask = tasks.register("storeValidate", StoreValidateTask::class.java) { task ->
        task.dependsOn(exportTask)
        task.dependsOn(parseMetadataTask)
        task.exportDirectory.set(exportTask.flatMap { it.exportDirectory })
        task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
        task.renderIndexFile.set(renderTask.flatMap { it.renderIndex })
        task.semanticsDir.set(renderTask.flatMap { it.semanticsDir })
        task.fallbackIndexFile.set(robolectricTask.flatMap { it.fallbackIndexFile })
        task.fallbackSemanticsDir.set(robolectricTask.flatMap { it.fallbackSemanticsDir })
        task.mergedManifestFile.set(mergeManifestTask.flatMap { it.mergedManifest })
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })
        task.failOnWarning.set(extension.validation.failOnWarning)
        task.featureGraphicMissing.set(extension.validation.featureGraphicMissing)
        task.severityOverrides.set(extension.validation.severityOverrides)
        task.configuredTargets.set(extension.targets)
        task.configuredLocales.set(
            project.provider {
                extension.locales.map { it.name }.ifEmpty { listOf("en-US") }.toSet()
            },
        )
        task.supportsIpad.set(extension.appStore.supportsIpad)
        // Library modules (set by configureLibraryRendering) are not a store listing
        task.listingModule.set(renderTask.flatMap { it.libraryModule }.map { !it })
        task.reportFile.set(layout.buildDirectory.file("store/validation/report.json"))
        task.inputsHashFile.set(layout.buildDirectory.file("store/validation/inputs.sha256"))
    }

    return PipelineTaskRefs(
        mergeManifestTask = mergeManifestTask,
        renderTask = renderTask,
        robolectricTask = robolectricTask,
        exportTask = exportTask,
        parseMetadataTask = parseMetadataTask,
        validateTask = validateTask,
        providers = SharedReportAndMetaProviders(
            metaDirProvider = metaDirProvider,
            playLocalesProvider = playLocalesProvider,
            appStoreLocalesProvider = appStoreLocalesProvider,
            googlePlayIconFile = googlePlayIconFile,
            googlePlayPreviewIconFile = googlePlayPreviewIconFile,
            appStorePreviewIconFile = appStorePreviewIconFile,
        ),
    )
}
