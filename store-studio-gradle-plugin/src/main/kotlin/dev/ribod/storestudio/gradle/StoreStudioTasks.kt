package dev.ribod.storestudio.gradle

import dev.ribod.storestudio.gradle.dsl.StoreStudioExtension
import dev.ribod.storestudio.gradle.tasks.ExportStoreGalleryHtmlTask
import dev.ribod.storestudio.gradle.tasks.ExportStoreListingPreviewHtmlTask
import dev.ribod.storestudio.gradle.tasks.LayoutlibRenderTask
import dev.ribod.storestudio.gradle.tasks.MergeStoreManifestTask
import dev.ribod.storestudio.gradle.tasks.ParseStoreMetadataTask
import dev.ribod.storestudio.gradle.tasks.RobolectricFallbackTask
import dev.ribod.storestudio.gradle.tasks.StoreExportTask
import dev.ribod.storestudio.gradle.tasks.StoreValidateTask
import dev.ribod.storestudio.gradle.tasks.StoreVerifyBaselineTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.Directory
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider

internal fun registerTasks(
    project: Project,
    extension: StoreStudioExtension,
    layoutlibConfigs: LayoutlibConfigurations,
): Triple<
    TaskProvider<LayoutlibRenderTask>,
    TaskProvider<MergeStoreManifestTask>,
    TaskProvider<RobolectricFallbackTask>,
    > {
    registerDiagnosticsTasks(project, extension)
    val pipeline = registerCorePipelineTasks(project, extension, layoutlibConfigs)
    val reports = registerBaselineAndReportTasks(project, extension, pipeline)
    registerPublishingTasks(project, extension, pipeline)
    registerVideoTasks(project, extension)

    // Register main lifecycle umbrella task
    project.tasks.register("storeStudio", org.gradle.api.DefaultTask::class.java) { task ->
        task.group = "store studio"
        task.description =
            "Primary lifecycle task running validation and baseline verification."
        task.dependsOn(pipeline.validateTask, reports.verifyBaselineTask)
        task.dependsOn(
            project.provider {
                val reportsList = mutableListOf<Any>()
                if (extension.reports.htmlGallery.get()) {
                    reportsList.add(reports.galleryHtmlTask)
                }
                if (extension.reports.storeListingPreview.get()) {
                    reportsList.add(reports.listingPreviewHtmlTask)
                }
                reportsList
            },
        )
    }

    return Triple(pipeline.renderTask, pipeline.mergeManifestTask, pipeline.robolectricTask)
}

internal data class LayoutlibConfigurations(
    val renderer: Configuration,
    val runtime: Configuration,
    val resources: Configuration,
)

internal data class SharedReportAndMetaProviders(
    val metaDirProvider: Provider<Directory>,
    val playLocalesProvider: Provider<Map<String, String>>,
    val appStoreLocalesProvider: Provider<Map<String, String>>,
    val googlePlayIconFile: Provider<RegularFile>,
    val googlePlayPreviewIconFile: Provider<RegularFile>,
    val appStorePreviewIconFile: Provider<RegularFile>,
)

internal data class PipelineTaskRefs(
    val mergeManifestTask: TaskProvider<MergeStoreManifestTask>,
    val renderTask: TaskProvider<LayoutlibRenderTask>,
    val robolectricTask: TaskProvider<RobolectricFallbackTask>,
    val exportTask: TaskProvider<StoreExportTask>,
    val parseMetadataTask: TaskProvider<ParseStoreMetadataTask>,
    val validateTask: TaskProvider<StoreValidateTask>,
    val providers: SharedReportAndMetaProviders,
)

internal data class ReportTaskRefs(
    val verifyBaselineTask: TaskProvider<StoreVerifyBaselineTask>,
    val galleryHtmlTask: TaskProvider<ExportStoreGalleryHtmlTask>,
    val listingPreviewHtmlTask: TaskProvider<ExportStoreListingPreviewHtmlTask>,
)
