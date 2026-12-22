package dev.ribod.storestudio.gradle.tasks

import dev.ribod.storestudio.annotations.StoreTarget
import dev.ribod.storestudio.core.metadata.PlayMetadataEntry
import dev.ribod.storestudio.core.metadata.StoreMetadataBundle
import dev.ribod.storestudio.core.metadata.StoreMetadataManifest
import dev.ribod.storestudio.core.report.ReportImageMode
import dev.ribod.storestudio.model.ExportAsset
import dev.ribod.storestudio.model.ExportIndex
import dev.ribod.storestudio.model.ImageFormat
import dev.ribod.storestudio.model.Severity
import dev.ribod.storestudio.model.StoreDeviceSlot
import dev.ribod.storestudio.model.ValidationReport
import dev.ribod.storestudio.model.Violation
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class StoreHtmlReportTaskTest {

    @get:Rule
    val tempDir: TemporaryFolder = TemporaryFolder()

    private fun writePng(file: File, color: Color = Color.CYAN) {
        file.parentFile?.mkdirs()
        val img = BufferedImage(120, 200, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = color
        g.fillRect(0, 0, img.width, img.height)
        g.dispose()
        ImageIO.write(img, "png", file)
    }

    private fun createFixture(): Fixture {
        val exportDir = tempDir.newFolder("export")
        val assetPath = "play_store/en-US/phone/01_home.png"
        val png = File(exportDir, assetPath)
        writePng(png)
        val icon = tempDir.newFile("icon.png").also { writePng(it, Color.GREEN) }

        val indexFile = File(exportDir, "index.json")
        indexFile.writeText(
            ExportIndex(
                assets = listOf(
                    ExportAsset(
                        slotKey = "PLAY_STORE/PHONE/en-US/home",
                        target = StoreTarget.PLAY_STORE,
                        deviceSlot = StoreDeviceSlot.PHONE,
                        storeLocale = "en-US",
                        id = "home",
                        order = 1,
                        position = 1,
                        file = assetPath,
                        format = ImageFormat.PNG,
                        widthPx = 120,
                        heightPx = 200,
                        bytes = png.length(),
                        hasAlpha = false,
                        colorSpace = "sRGB",
                        pixelSha256 = "sha",
                        fileSha256 = "filesha",
                        pHash = "0000000000000000",
                        md5 = "md5",
                    ),
                ),
            ).toJson(),
        )

        val validationFile = tempDir.newFile("validation.json")
        validationFile.writeText(
            ValidationReport(
                valid = false,
                violations = listOf(
                    Violation(
                        ruleId = "PLAY_SIZE_CHECK",
                        severity = Severity.ERROR,
                        slotKey = "PLAY_STORE/PHONE/en-US/home",
                        message = "Test error violation",
                        hint = "Resize asset",
                    ),
                    Violation(
                        ruleId = "META_TIP",
                        severity = Severity.WARNING,
                        slotKey = "PLAY_STORE/PHONE/en-US/home",
                        message = "Test warning",
                    ),
                ),
            ).toJson(),
        )

        val metadataFile = tempDir.newFile("metadata.json")
        metadataFile.writeText(
            StoreMetadataManifest(
                defaultLocale = "en-US",
                locales = mapOf(
                    "en-US" to StoreMetadataBundle(
                        locale = "en-US",
                        play = PlayMetadataEntry(
                            title = "Chameleon Demo",
                            shortDescription = "Short demo",
                            fullDescription = "Full demo description",
                        ),
                    ),
                ),
            ).toJson(),
        )

        return Fixture(exportDir, indexFile, validationFile, metadataFile, icon)
    }

    private data class Fixture(
        val exportDir: File,
        val indexFile: File,
        val validationFile: File,
        val metadataFile: File,
        val icon: File,
    )

    @Test
    fun missingExportIndexSkipsReportGenerationGracefully() {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("dev.ribod.storestudio")
        val task = project.tasks.getByName("exportStoreGalleryHtml") as ExportStoreGalleryHtmlTask
        val output = File(tempDir.root, "missing-gallery.html")
        task.exportIndexFile.set(File(tempDir.root, "does-not-exist.json"))
        task.exportDirectory.set(tempDir.newFolder("empty-export"))
        task.outputFile.set(output)

        task.generate()
        assertFalse(output.exists())
    }

    @Test
    fun galleryAndPreviewReportsRenderInAllImageModes() {
        val fixture = createFixture()
        val expectedPrefix = mapOf(
            ReportImageMode.THUMBNAIL to "data:image/jpeg;base64,",
            ReportImageMode.FULL to "data:image/png;base64,",
            ReportImageMode.LINK to "play_store/en-US/phone/01_home.png",
        )

        for ((mode, prefix) in expectedPrefix) {
            val project = ProjectBuilder.builder().build()
            project.pluginManager.apply("dev.ribod.storestudio")
            val gallery = project.tasks.getByName(
                "exportStoreGalleryHtml",
            ) as ExportStoreGalleryHtmlTask
            val galleryOut = File(tempDir.root, "gallery-${mode.name}.html")
            configure(gallery, fixture, mode, galleryOut)
            gallery.generate()

            val html = galleryOut.readText()
            assertTrue(mode.name, html.contains("Demo App"))
            assertTrue(mode.name, html.contains("Acme Studio"))
            assertTrue(mode.name, html.contains(prefix))
            assertTrue(mode.name, html.contains("data:image/png;base64,"))
            assertTrue(mode.name, html.contains("PLAY_SIZE_CHECK"))
            assertTrue(mode.name, html.contains("Test error violation"))
        }

        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply("dev.ribod.storestudio")
        val preview = project.tasks.getByName(
            "exportStoreListingPreviewHtml",
        ) as ExportStoreListingPreviewHtmlTask
        val previewOut = File(tempDir.root, "preview.html")
        configure(preview, fixture, ReportImageMode.THUMBNAIL, previewOut)
        preview.appStoreIcon.set(fixture.icon)
        preview.generate()

        val previewHtml = previewOut.readText()
        assertTrue(previewHtml.contains("Chameleon Demo"))
        assertTrue(previewHtml.contains("data:image/jpeg;base64,"))
    }

    private fun configure(
        task: StoreHtmlReportTask,
        fixture: Fixture,
        mode: ReportImageMode,
        output: File,
    ) {
        task.exportDirectory.set(fixture.exportDir)
        task.exportIndexFile.set(fixture.indexFile)
        task.validationReportFile.set(fixture.validationFile)
        task.metadataFile.set(fixture.metadataFile)
        task.imageMode.set(mode)
        task.maxThumbnailDimension.set(240)
        task.appName.set("Demo App")
        task.developerName.set("Acme Studio")
        task.category.set("Tools")
        task.appIcon.set(fixture.icon)
        task.outputFile.set(output)
    }
}
