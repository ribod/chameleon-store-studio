import dev.ribod.storestudio.buildlogic.HostNatives
import dev.ribod.storestudio.buildlogic.isIncludedBuild
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.kotlin.dsl.support.serviceOf

plugins {
    alias(libs.plugins.dev.ribod.storestudio.jvm.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.dev.ribod.storestudio.publish)
    application
}

description = "Commands, MCP server, preview server and export of Chameleon Store Studio videos."

application {
    applicationName = "chameleon"
    mainClass.set("dev.ribod.storestudio.video.cli.MainKt")
}

// Only for the program installed from here and for the tests: a published jar works on every system,
// and the Gradle plugin adds the ones of the computer that uses it.
val natives = configurations.dependencyScope("natives")
configurations.runtimeClasspath { extendsFrom(natives.get()) }
configurations.testRuntimeClasspath { extendsFrom(natives.get()) }

// Nobody else uses them, so they travel inside the program: every package counts for Maven Central
val inside = configurations.dependencyScope("inside")
listOf(
    configurations.compileClasspath,
    configurations.runtimeClasspath,
    configurations.testCompileClasspath,
    configurations.testRuntimeClasspath,
)
    .forEach { classpath -> classpath { extendsFrom(inside.get()) } }

tasks.jar {
    val archives = serviceOf<ArchiveOperations>()
    val modules = configurations.runtimeClasspath.get().incoming
        .artifactView { componentFilter { it is ProjectComponentIdentifier } }.files
    from(modules.elements.map { jars -> jars.map { archives.zipTree(it) } }) {
        exclude("META-INF/MANIFEST.MF")
    }
}

dependencies {
    inside(projects.storeStudioVideoModel)
    inside(projects.storeStudioVideoEngine)
    // What the modules inside need, for the published program to bring it
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.compose.multiplatform.runtime)
    implementation(libs.compose.multiplatform.ui)
    implementation(libs.skiko)
    implementation(libs.compose.multiplatform.foundation)
    implementation(libs.javacpp)
    implementation(libs.ffmpeg)
    implementation(libs.icu4j)
    natives(variantOf(libs.javacpp) { classifier(HostNatives.ffmpeg) })
    natives(variantOf(libs.ffmpeg) { classifier(HostNatives.ffmpeg) })
    natives(
        "org.jetbrains.skiko:skiko-awt-runtime-${HostNatives.skiko}:${libs.skiko.get().version}",
    )

    testImplementation(libs.junit)
}

// The page of the editor. Building Chameleon needs Node; using it does not.
val editor = rootProject.layout.projectDirectory.dir("store-studio-video-editor")
val npm = if ("win" in System.getProperty("os.name").lowercase()) "npm.cmd" else "npm"

fun npmTask(name: String, vararg args: String, configure: Exec.() -> Unit) =
    tasks.register<Exec>(name) {
        workingDir(editor)
        commandLine(npm, *args)
        inputs.files(editor.file("package.json"), editor.file("package-lock.json"))
        configure()
    }

val editorInstall = npmTask("editorInstall", "ci") {
    outputs.file(editor.file("node_modules/.package-lock.json"))
}

fun Exec.editorSources() {
    dependsOn(editorInstall)
    inputs.dir(editor.dir("src"))
    inputs.files(
        editor.file("index.html"),
        editor.file("tsconfig.json"),
        editor.file("vite.config.ts"),
    )
}

val editorBuild = npmTask("editorBuild", "run", "build") {
    editorSources()
    outputs.dir(editor.dir("build/web"))
}

val editorTest = npmTask("editorTest", "test") {
    editorSources()
    // A test compares the fields of the page with those of the model
    inputs.dir(rootDir.resolve("store-studio-video-model/src/commonMain"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    val passed = layout.buildDirectory.file("editor-tests-passed")
    outputs.file(passed)
    doLast { passed.get().asFile.writeText("") }
}

// The page and its canvas travel inside the program
if (!isIncludedBuild) {
    tasks.processResources {
        from(editorBuild) { into("web") }
        from(project(":store-studio-video-player").tasks.named("wasmJsBrowserDistribution")) {
            into("web/player")
            exclude("*.map")
        }
    }
    tasks.named("check") { dependsOn(editorTest) }
}
