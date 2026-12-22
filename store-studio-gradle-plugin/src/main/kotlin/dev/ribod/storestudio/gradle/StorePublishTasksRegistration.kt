package dev.ribod.storestudio.gradle

import dev.ribod.storestudio.core.publish.PublishPart
import dev.ribod.storestudio.gradle.dsl.StoreStudioExtension
import dev.ribod.storestudio.gradle.tasks.StorePublishAppStoreBinaryTask
import dev.ribod.storestudio.gradle.tasks.StorePublishAppStoreTask
import dev.ribod.storestudio.gradle.tasks.StorePublishPlayBinaryTask
import dev.ribod.storestudio.gradle.tasks.StorePublishPlayTask
import dev.ribod.storestudio.gradle.tasks.StorePublishTask
import org.gradle.api.DefaultTask
import org.gradle.api.Project

internal fun registerPublishingTasks(
    project: Project,
    extension: StoreStudioExtension,
    pipeline: PipelineTaskRefs,
) {
    val tasks = project.tasks
    val renderTask = pipeline.renderTask
    val exportTask = pipeline.exportTask
    val parseMetadataTask = pipeline.parseMetadataTask
    val validateTask = pipeline.validateTask
    val metaDirProvider = pipeline.providers.metaDirProvider
    val playLocalesProvider = pipeline.providers.playLocalesProvider
    val appStoreLocalesProvider = pipeline.providers.appStoreLocalesProvider
    val googlePlayIconFile = pipeline.providers.googlePlayIconFile

    // Dry-run can also be forced with -PstoreStudio.publish.dryRun=true or -PdryRun=true
    val dryRunFromProperties = project.providers.gradleProperty("storeStudio.publish.dryRun")
        .map { it == "true" }
        .orElse(false)
        .zip(
            project.providers.gradleProperty("dryRun").map { it == "true" }.orElse(false),
        ) { publishDryRun, dryRun -> publishDryRun || dryRun }
    val partsFromProperties = project.providers.gradleProperty("storeStudio.publish.parts")

    // Publishing tasks. Those that upload images depend on the validated export and enforce the
    // publishing gate; text-only ones depend on the parsed metadata alone and run the metadata
    // rules instead, so they never trigger rendering or export.
    val playRelease = extension.publishing.googlePlay.release
    val ascBuild = extension.publishing.appStore.build
    val ascBetaGroupsFromProperties =
        project.providers.gradleProperty("storeStudio.publish.betaGroups")
            .map { raw -> raw.split(',').map { it.trim() }.filter { it.isNotEmpty() } }
            .orElse(ascBuild.betaGroups)
    val ascSubmitBetaReviewFromProperties =
        project.providers.gradleProperty("storeStudio.publish.submitBetaReview")
            .map { it.toBoolean() }
            .orElse(ascBuild.submitBetaReview)
    val ascSubmitForReviewFromProperties =
        project.providers.gradleProperty("storeStudio.publish.submitForReview")
            .map { it.toBoolean() }
            .orElse(ascBuild.submitForReview)

    fun registerPublishPlay(
        name: String,
        parts: Set<PublishPart>,
        includeBinary: Boolean,
        summary: String,
    ) = tasks.register(name, StorePublishPlayTask::class.java) { task ->
        task.description = summary
        task.parts.set(parts)
        task.includeBinary.set(includeBinary)
        task.partsFromProperties.set(partsFromProperties)
        task.dryRunFromProperties.set(dryRunFromProperties)
        if (PublishPart.IMAGES in parts) {
            task.dependsOn(validateTask)
            task.exportDirectory.set(exportTask.flatMap { it.exportDirectory })
            task.reportFile.set(validateTask.flatMap { it.reportFile })
            task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
            task.inputsHashFile.set(validateTask.flatMap { it.inputsHashFile })
            task.appIcon.set(googlePlayIconFile)
        } else {
            task.dependsOn(parseMetadataTask)
            task.severityOverrides.set(extension.validation.severityOverrides)
            task.failOnWarning.set(extension.validation.failOnWarning)
        }
        task.packageName.set(
            extension.publishing.googlePlay.packageName.orElse(
                // The rendered variant's namespace, read from AGP (AgpVariantWiring)
                renderTask.flatMap { it.namespace },
            ),
        )
        task.serviceAccountJson.set(extension.publishing.googlePlay.serviceAccountJson)
        task.changesNotSentForReview.set(
            extension.publishing.googlePlay.changesNotSentForReview,
        )
        task.track.convention(
            project.providers.gradleProperty("storeStudio.publish.track")
                .orElse(playRelease.track)
                .orElse(extension.publishing.googlePlay.track)
                .orElse("internal"),
        )
        task.metadataDirectory.set(metaDirProvider)
        task.storeLocales.set(playLocalesProvider)
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })

        if (includeBinary) {
            task.status.convention(
                project.providers.gradleProperty("storeStudio.publish.releaseStatus")
                    .orElse(playRelease.status),
            )
            task.userFraction.convention(playRelease.userFraction)
            task.inAppUpdatePriority.convention(playRelease.inAppUpdatePriority)
            task.releaseName.convention(playRelease.releaseName)
            task.existingEditId.convention(playRelease.existingEditId)
            task.retainVersionCodes.convention(playRelease.retainVersionCodes)
            task.uploadTimeout.convention(playRelease.uploadTimeout)
            task.useReleaseNotes.convention(playRelease.useReleaseNotes)
            task.releaseFiles.from(playRelease.releaseFiles)
            task.mappingFile.convention(playRelease.mappingFile)
            task.debugSymbols.convention(playRelease.debugSymbols)
        }
    }

    fun registerPublishAppStore(
        name: String,
        parts: Set<PublishPart>,
        includeBinary: Boolean,
        summary: String,
    ) = tasks.register(name, StorePublishAppStoreTask::class.java) { task ->
        task.description = summary
        task.parts.set(parts)
        task.includeBinary.set(includeBinary)
        task.partsFromProperties.set(partsFromProperties)
        task.dryRunFromProperties.set(dryRunFromProperties)
        if (PublishPart.IMAGES in parts) {
            task.dependsOn(validateTask)
            task.exportDirectory.set(exportTask.flatMap { it.exportDirectory })
            task.reportFile.set(validateTask.flatMap { it.reportFile })
            task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
            task.inputsHashFile.set(validateTask.flatMap { it.inputsHashFile })
        } else {
            task.dependsOn(parseMetadataTask)
            task.severityOverrides.set(extension.validation.severityOverrides)
            task.failOnWarning.set(extension.validation.failOnWarning)
        }
        task.bundleId.set(extension.publishing.appStore.bundleId)
        task.keyId.set(extension.publishing.appStore.keyId)
        task.issuerId.set(extension.publishing.appStore.issuerId)
        task.privateKey.set(extension.publishing.appStore.privateKey)
        task.metadataDirectory.set(metaDirProvider)
        task.storeLocales.set(appStoreLocalesProvider)
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })

        if (includeBinary) {
            task.ipaFile.convention(ascBuild.ipaFile)
            task.bundleShortVersion.convention(ascBuild.bundleShortVersion)
            task.bundleVersion.convention(ascBuild.bundleVersion)
            task.platform.convention(ascBuild.platform)
            task.betaGroups.convention(ascBetaGroupsFromProperties)
            task.submitBetaReview.convention(ascSubmitBetaReviewFromProperties)
            task.submitForReview.convention(ascSubmitForReviewFromProperties)
            task.useReleaseNotesAsWhatToTest.convention(ascBuild.useReleaseNotesAsWhatToTest)
            task.pollInterval.convention(ascBuild.pollInterval)
            task.processingTimeout.convention(ascBuild.processingTimeout)
            task.uploadTimeout.convention(ascBuild.uploadTimeout)
        }
    }

    registerPublishPlay(
        "storePublishPlay",
        PublishPart.ALL,
        includeBinary = true,
        "Publishes the app binary (AAB) and complete store listing to Google Play " +
            "in a single atomic edit.",
    )
    registerPublishPlay(
        "storePublishPlayListing",
        PublishPart.ALL,
        includeBinary = false,
        "Uploads the complete store listing (screenshots, feature graphic, icon, texts, " +
            "and release notes) to Google Play Console without uploading a binary.",
    )
    registerPublishPlay(
        "storePublishPlayTexts",
        setOf(PublishPart.LISTING),
        includeBinary = false,
        "Publishes only the listing texts (title and descriptions) to Google Play. " +
            "Does not render or export.",
    )
    registerPublishPlay(
        "storePublishPlayReleaseNotes",
        setOf(PublishPart.RELEASE_NOTES),
        includeBinary = false,
        "Publishes only the release notes to a Google Play track (requires a track). " +
            "Does not render or export.",
    )
    registerPublishPlay(
        "storePublishPlayImages",
        setOf(PublishPart.IMAGES),
        includeBinary = false,
        "Uploads only the screenshots, feature graphic and icon to Google Play.",
    )

    registerPublishAppStore(
        "storePublishAppStore",
        PublishPart.ALL,
        includeBinary = true,
        "Publishes the IPA binary and complete store listing to Apple App Store Connect.",
    )
    registerPublishAppStore(
        "storePublishAppStoreListing",
        PublishPart.ALL,
        includeBinary = false,
        "Uploads the complete store listing (screenshots, texts, and What's New) to Apple " +
            "App Store Connect without uploading a binary.",
    )
    registerPublishAppStore(
        "storePublishAppStoreTexts",
        setOf(PublishPart.LISTING),
        includeBinary = false,
        "Publishes only the listing texts (name, subtitle, description, keywords, " +
            "promotional text, support and marketing URLs) to App Store Connect. " +
            "Does not render or export.",
    )
    registerPublishAppStore(
        "storePublishAppStoreReleaseNotes",
        setOf(PublishPart.RELEASE_NOTES),
        includeBinary = false,
        "Publishes only the release notes (What's New) to App Store Connect. " +
            "Does not render or export.",
    )
    registerPublishAppStore(
        "storePublishAppStoreImages",
        setOf(PublishPart.IMAGES),
        includeBinary = false,
        "Uploads only the screenshots to App Store Connect.",
    )

    // Binary publishing: independent of render/export/validate; only release notes need metadata
    tasks.register("storePublishPlayBinary", StorePublishPlayBinaryTask::class.java) { task ->
        task.dependsOn(parseMetadataTask)
        task.dryRunFromProperties.set(dryRunFromProperties)
        task.packageName.set(
            extension.publishing.googlePlay.packageName.orElse(
                renderTask.flatMap { it.namespace },
            ),
        )
        task.serviceAccountJson.set(extension.publishing.googlePlay.serviceAccountJson)
        task.changesNotSentForReview.set(
            extension.publishing.googlePlay.changesNotSentForReview,
        )
        task.track.convention(
            project.providers.gradleProperty("storeStudio.publish.track")
                .orElse(playRelease.track)
                .orElse(extension.publishing.googlePlay.track)
                .orElse("internal"),
        )
        task.status.convention(
            project.providers.gradleProperty("storeStudio.publish.releaseStatus")
                .orElse(playRelease.status),
        )
        task.userFraction.convention(playRelease.userFraction)
        task.inAppUpdatePriority.convention(playRelease.inAppUpdatePriority)
        task.releaseName.convention(playRelease.releaseName)
        task.existingEditId.convention(playRelease.existingEditId)
        task.retainVersionCodes.convention(playRelease.retainVersionCodes)
        task.uploadTimeout.convention(playRelease.uploadTimeout)
        task.useReleaseNotes.convention(playRelease.useReleaseNotes)
        task.releaseFiles.from(playRelease.releaseFiles)
        task.mappingFile.convention(playRelease.mappingFile)
        task.debugSymbols.convention(playRelease.debugSymbols)
        task.metadataDirectory.set(metaDirProvider)
        task.storeLocales.set(playLocalesProvider)
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })
    }
    tasks.register(
        "storePublishAppStoreBinary",
        StorePublishAppStoreBinaryTask::class.java,
    ) { task ->
        task.dependsOn(parseMetadataTask)
        task.dryRunFromProperties.set(dryRunFromProperties)
        task.bundleId.set(extension.publishing.appStore.bundleId)
        task.keyId.set(extension.publishing.appStore.keyId)
        task.issuerId.set(extension.publishing.appStore.issuerId)
        task.privateKey.set(extension.publishing.appStore.privateKey)
        task.ipaFile.convention(ascBuild.ipaFile)
        task.bundleShortVersion.convention(ascBuild.bundleShortVersion)
        task.bundleVersion.convention(ascBuild.bundleVersion)
        task.platform.convention(ascBuild.platform)
        task.betaGroups.convention(ascBetaGroupsFromProperties)
        task.submitBetaReview.convention(ascSubmitBetaReviewFromProperties)
        task.submitForReview.convention(ascSubmitForReviewFromProperties)
        task.useReleaseNotesAsWhatToTest.convention(ascBuild.useReleaseNotesAsWhatToTest)
        task.pollInterval.convention(ascBuild.pollInterval)
        task.processingTimeout.convention(ascBuild.processingTimeout)
        task.uploadTimeout.convention(ascBuild.uploadTimeout)
        task.metadataDirectory.set(metaDirProvider)
        task.storeLocales.set(appStoreLocalesProvider)
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })
    }
    // Runs the binary uploads that are configured: Play when files or an Android plugin exist,
    // App Store Connect when an IPA is set. Use the specific tasks to force one.
    tasks.register("storePublishBinary", DefaultTask::class.java) { task ->
        task.group = "store studio"
        task.description = "Uploads the app binaries (AAB and/or IPA) that are configured."
        task.dependsOn(
            project.provider {
                buildList {
                    val androidApplied = project.pluginManager.hasPlugin(
                        "com.android.application",
                    )
                    if (androidApplied || !playRelease.releaseFiles.isEmpty) {
                        add("storePublishPlayBinary")
                    }
                    if (ascBuild.ipaFile.isPresent) add("storePublishAppStoreBinary")
                }
            },
        )
    }

    fun registerPublishMultiStore(
        name: String,
        parts: Set<PublishPart>,
        includeBinary: Boolean,
        summary: String,
    ) = tasks.register(name, StorePublishTask::class.java) { task ->
        task.description = summary
        task.parts.set(parts)
        task.includeBinary.set(includeBinary)
        task.partsFromProperties.set(partsFromProperties)
        task.dryRunFromProperties.set(dryRunFromProperties)
        if (PublishPart.IMAGES in parts) {
            task.dependsOn(validateTask)
            task.exportDirectory.set(exportTask.flatMap { it.exportDirectory })
            task.reportFile.set(validateTask.flatMap { it.reportFile })
            task.exportIndexFile.set(exportTask.flatMap { it.exportIndexFile })
            task.inputsHashFile.set(validateTask.flatMap { it.inputsHashFile })
            task.appIcon.set(googlePlayIconFile)
        } else {
            task.dependsOn(parseMetadataTask)
            task.severityOverrides.set(extension.validation.severityOverrides)
            task.failOnWarning.set(extension.validation.failOnWarning)
        }
        task.targets.set(extension.targets)
        task.playPackageName.set(
            extension.publishing.googlePlay.packageName.orElse(
                // The rendered variant's namespace, read from AGP (AgpVariantWiring)
                renderTask.flatMap { it.namespace },
            ),
        )
        task.playServiceAccountJson.set(extension.publishing.googlePlay.serviceAccountJson)
        task.playChangesNotSentForReview.set(
            extension.publishing.googlePlay.changesNotSentForReview,
        )
        task.playTrack.convention(
            project.providers.gradleProperty("storeStudio.publish.track")
                .orElse(playRelease.track)
                .orElse(extension.publishing.googlePlay.track)
                .orElse("internal"),
        )
        task.appStoreBundleId.set(extension.publishing.appStore.bundleId)
        task.appStoreKeyId.set(extension.publishing.appStore.keyId)
        task.appStoreIssuerId.set(extension.publishing.appStore.issuerId)
        task.appStorePrivateKey.set(extension.publishing.appStore.privateKey)
        task.metadataDirectory.set(metaDirProvider)
        task.playLocales.set(playLocalesProvider)
        task.appStoreLocales.set(appStoreLocalesProvider)
        task.metadataFile.set(parseMetadataTask.flatMap { it.metadataFile })

        if (includeBinary) {
            task.playReleaseStatus.convention(
                project.providers.gradleProperty("storeStudio.publish.releaseStatus")
                    .orElse(playRelease.status),
            )
            task.playUserFraction.convention(playRelease.userFraction)
            task.playInAppUpdatePriority.convention(playRelease.inAppUpdatePriority)
            task.playReleaseName.convention(playRelease.releaseName)
            task.playExistingEditId.convention(playRelease.existingEditId)
            task.playRetainVersionCodes.convention(playRelease.retainVersionCodes)
            task.playUploadTimeout.convention(playRelease.uploadTimeout)
            task.playUseReleaseNotes.convention(playRelease.useReleaseNotes)
            task.playReleaseFiles.from(playRelease.releaseFiles)
            task.playMappingFile.convention(playRelease.mappingFile)
            task.playDebugSymbols.convention(playRelease.debugSymbols)

            task.ascIpaFile.convention(ascBuild.ipaFile)
            task.ascBundleShortVersion.convention(ascBuild.bundleShortVersion)
            task.ascBundleVersion.convention(ascBuild.bundleVersion)
            task.ascPlatform.convention(ascBuild.platform)
            task.ascBetaGroups.convention(ascBetaGroupsFromProperties)
            task.ascSubmitBetaReview.convention(ascSubmitBetaReviewFromProperties)
            task.ascSubmitForReview.convention(ascSubmitForReviewFromProperties)
            task.ascUseReleaseNotesAsWhatToTest.convention(
                ascBuild.useReleaseNotesAsWhatToTest,
            )
            task.ascPollInterval.convention(ascBuild.pollInterval)
            task.ascProcessingTimeout.convention(ascBuild.processingTimeout)
            task.ascUploadTimeout.convention(ascBuild.uploadTimeout)
        }
    }

    registerPublishMultiStore(
        "storePublish",
        PublishPart.ALL,
        includeBinary = true,
        "Publishes binaries, visual assets, and metadata across configured application " +
            "stores.",
    )
    registerPublishMultiStore(
        "storePublishListing",
        PublishPart.ALL,
        includeBinary = false,
        "Publishes visual assets and metadata (without binaries) across configured " +
            "application stores.",
    )
    registerPublishMultiStore(
        "storePublishTexts",
        setOf(PublishPart.LISTING),
        includeBinary = false,
        "Publishes only the listing texts across configured application stores. " +
            "Does not render or export.",
    )
    registerPublishMultiStore(
        "storePublishImages",
        setOf(PublishPart.IMAGES),
        includeBinary = false,
        "Uploads only the visual assets across configured application stores.",
    )
    registerPublishMultiStore(
        "storePublishReleaseNotes",
        setOf(PublishPart.RELEASE_NOTES),
        includeBinary = false,
        "Publishes only the release notes across configured application stores. " +
            "Does not render or export.",
    )
}
