package dev.ribod.storestudio.gradle

import dev.ribod.storestudio.gradle.dsl.StoreStudioExtension
import dev.ribod.storestudio.gradle.tasks.ExportStoreDiffHtmlTask
import dev.ribod.storestudio.gradle.tasks.ExportStoreGalleryHtmlTask
import dev.ribod.storestudio.gradle.tasks.ExportStoreListingPreviewHtmlTask
import dev.ribod.storestudio.gradle.tasks.StoreCiTask
import dev.ribod.storestudio.gradle.tasks.StoreDiffTask
import dev.ribod.storestudio.gradle.tasks.StoreRecordBaselineTask
import dev.ribod.storestudio.gradle.tasks.StoreVerifyBaselineTask
import org.gradle.api.DefaultTask
import org.gradle.api.Project

internal fun registerBaselineAndReportTasks(
    project: Project,
    extension: StoreStudioExtension,
    pipeline: PipelineTaskRefs,
): ReportTaskRefs {
    val tasks = project.tasks
    val layout = project.layout
    val exportTask = pipeline.exportTask
    val validateTask = pipeline.validateTask
    val parseMetadataTask = pipeline.parseMetadataTask
    val metaDirProvider = pipeline.providers.metaDirProvider
    val googlePlayPreviewIconFile = pipeline.providers.googlePlayPreviewIconFile
    val appStorePreviewIconFile = pipeline.providers.appStorePreviewIconFile

    val verifyBaselineTask = tasks.register(
        "storeVerify",
        StoreVerifyBaselineTask::class.java,
    ) { task ->
        task.dependsOn(exportTask)
        task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
        task.baselineFile.set(extension.baseline.file)
        task.baselineFiles.from(
            project.provider {
                val file = extension.baseline.file.get().asFile
                if (file.exists()) listOf(file) else emptyList()
            },
        )
        task.comparison.set(extension.baseline.comparison)
        task.perceptualThreshold.set(extension.baseline.perceptualThreshold)
        task.failOnDrift.set(extension.baseline.failOnDrift)
        task.required.set(extension.baseline.required)
        task.reportFile.set(layout.buildDirectory.file("store/verification/report.json"))
    }

    val recordBaselineTask =
        tasks.register("storeRecordBaseline", StoreRecordBaselineTask::class.java) { task ->
            task.dependsOn(exportTask)
            task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
            task.layoutlibVersion.set(extension.rendering.layoutlibVersion)
            task.baselineFile.set(extension.baseline.file)
        }

    // Register HTML reporting and store preview tasks
    val galleryHtmlTask = tasks.register(
        "exportStoreGalleryHtml",
        ExportStoreGalleryHtmlTask::class.java,
    ) { task ->
        task.dependsOn(exportTask)
        task.mustRunAfter(validateTask)
        task.exportDirectory.set(exportTask.flatMap { it.exportDirectory })
        task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
        task.validationReportFile.set(validateTask.flatMap { it.reportFile })
        task.metadataDirectory.set(metaDirProvider)
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })
        task.imageMode.set(extension.reports.imageMode)
        task.maxThumbnailDimension.set(extension.reports.maxThumbnailDimension)
        task.appName.set(extension.reports.appName)
        task.developerName.set(extension.reports.developerName)
        task.category.set(extension.reports.category)
        task.appIcon.set(googlePlayPreviewIconFile)
        task.outputFile.set(extension.reports.outputDirectory.file("gallery.html"))
    }

    val listingPreviewHtmlTask = tasks.register(
        "exportStoreListingPreviewHtml",
        ExportStoreListingPreviewHtmlTask::class.java,
    ) { task ->
        task.dependsOn(exportTask)
        task.mustRunAfter(validateTask)
        task.exportDirectory.set(exportTask.flatMap { it.exportDirectory })
        task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
        task.validationReportFile.set(validateTask.flatMap { it.reportFile })
        task.metadataDirectory.set(metaDirProvider)
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })
        task.imageMode.set(extension.reports.imageMode)
        task.maxThumbnailDimension.set(extension.reports.maxThumbnailDimension)
        task.appName.set(extension.reports.appName)
        task.developerName.set(extension.reports.developerName)
        task.category.set(extension.reports.category)
        task.appIcon.set(googlePlayPreviewIconFile)
        task.appStoreIcon.set(appStorePreviewIconFile)
        task.outputFile.set(extension.reports.outputDirectory.file("listing-preview.html"))
    }

    val diffTask = tasks.register("storeDiff", StoreDiffTask::class.java) { task ->
        task.dependsOn(exportTask)
        task.headExportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
        task.headExportDirectory.set(exportTask.flatMap { it.exportDirectory })
        task.baselineFile.set(extension.baseline.file)
        task.baselineFiles.from(
            project.provider {
                val file = extension.baseline.file.get().asFile
                if (file.exists()) listOf(file) else emptyList()
            },
        )
        task.comparison.set(extension.baseline.comparison)
        task.perceptualThreshold.set(extension.baseline.perceptualThreshold)
        // -PstoreStudio.diff.* reach storeDiff when it runs as a dependency (e.g. of storeCi),
        // where its command-line options can't be passed
        val diffProperty = { name: String ->
            project.providers.gradleProperty("storeStudio.diff.$name")
        }
        task.againstRef.convention(diffProperty("against"))
        task.renderBase.convention(
            diffProperty("renderBase").map {
                it.toBoolean()
            }.orElse(false),
        )
        task.baseExportDir.convention(
            project.layout.dir(
                diffProperty("baseExport").map { project.rootDir.resolve(it) },
            ).orElse(extension.baseline.baseExportDir),
        )
        task.rootProjectDir.set(project.isolated.rootProject.projectDirectory)
        task.projectPath.set(project.path)
        task.workDirectory.set(layout.buildDirectory.dir("store/diff/base-render"))
        task.cacheDirectory.set(
            project.layout.projectDirectory.dir(".gradle/store-studio/cache/images"),
        )
        task.projectDir.set(project.layout.projectDirectory)
        task.diffJsonFile.set(layout.buildDirectory.file("store/diff/diff.json"))
        task.beforeImagesDir.set(layout.buildDirectory.dir("store/diff/base-images"))
    }

    // Recording and checking a baseline in one build: check against the new recording
    verifyBaselineTask.configure { it.mustRunAfter(recordBaselineTask) }
    diffTask.configure { it.mustRunAfter(recordBaselineTask) }

    val diffHtmlTask = tasks.register(
        "exportStoreDiffHtml",
        ExportStoreDiffHtmlTask::class.java,
    ) { task ->
        task.dependsOn(diffTask)
        task.diffJsonFile.set(diffTask.flatMap { it.diffJsonFile })
        task.headExportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
        task.headExportDirectory.set(exportTask.flatMap { it.exportDirectory })
        task.beforeImagesDir.set(diffTask.flatMap { it.beforeImagesDir })
        task.imageMode.set(extension.reports.imageMode)
        task.maxThumbnailDimension.set(extension.reports.maxThumbnailDimension)
        task.thumbnailQuality.set(extension.reports.thumbnailQuality)
        task.includeUnchanged.set(extension.reports.includeUnchangedInDiff)
        task.appName.set(extension.reports.appName)
        task.developerName.set(extension.reports.developerName)
        task.appIcon.set(googlePlayPreviewIconFile)
        task.outputHtmlFile.set(extension.reports.outputDirectory.file("diff.html"))
        task.outputSummaryMarkdownFile.set(
            extension.reports.outputDirectory.file("diff-summary.md"),
        )
    }

    tasks.register("storeDiffReport", DefaultTask::class.java) { task ->
        task.group = "store studio"
        task.description = "Generates the interactive HTML diff report and markdown summary."
        task.dependsOn(diffHtmlTask)
    }

    val ciTask = tasks.register("storeCi", StoreCiTask::class.java) { task ->
        task.dependsOn(validateTask, diffHtmlTask)
        task.diffJsonFile.set(diffTask.flatMap { it.diffJsonFile })
        task.diffSummaryMarkdownFile.set(diffHtmlTask.flatMap { it.outputSummaryMarkdownFile })
        task.diffHtmlFile.set(diffHtmlTask.flatMap { it.outputHtmlFile })
        task.validationReportFile.set(validateTask.flatMap { it.reportFile })
        task.failOnDrift.set(extension.ci.failOnDrift)
        task.failOnValidationErrors.set(extension.ci.failOnValidationErrors)
        task.postPrComment.set(extension.ci.postPrComment)
        task.commentMarker.set(extension.ci.commentMarker)
        task.prNumber.set(extension.ci.prNumber)
        task.githubToken.set(extension.ci.githubToken)
        task.gitlabToken.set(extension.ci.gitlabToken)
    }

    tasks.register("storeCiCheck", DefaultTask::class.java) { task ->
        task.group = "store studio"
        task.description =
            "Lifecycle task running full CI quality gate (compliance + visual diff)."
        task.dependsOn(ciTask)
    }

    tasks.register("storeGallery", DefaultTask::class.java) { task ->
        task.group = "store studio"
        task.description = "Generates the minimalist HTML gallery report."
        task.dependsOn(galleryHtmlTask)
    }

    tasks.register("storeListingPreview", DefaultTask::class.java) { task ->
        task.group = "store studio"
        task.description = "Generates the authentic store listing preview HTML report."
        task.dependsOn(listingPreviewHtmlTask)
    }

    // Attach validation to standard lifecycle check task lazily without afterEvaluate
    project.pluginManager.withPlugin("com.android.application") {
        project.tasks.matching { it.name == "check" }.configureEach { checkTask ->
            // Not attachToCheck.map { }: Gradle never reads its value when it comes from a Gradle
            // property or environment variable, and check would silently skip the validation
            checkTask.dependsOn(
                project.provider {
                    if (extension.validation.attachToCheck.get()) {
                        listOf(validateTask)
                    } else {
                        emptyList<Any>()
                    }
                },
            )
        }
    }

    return ReportTaskRefs(
        verifyBaselineTask = verifyBaselineTask,
        galleryHtmlTask = galleryHtmlTask,
        listingPreviewHtmlTask = listingPreviewHtmlTask,
    )
}
