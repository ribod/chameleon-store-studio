pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
        maven("https://packages.jetbrains.team/maven/p/ij-platform-plugin/ij-platform-plugins")
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://packages.jetbrains.team/maven/p/ij-platform-plugin/ij-platform-plugins")

        // Google's mirror of Maven Central, which often refuses this file (200 MB) to GitHub's machines
        exclusiveContent {
            forRepository {
                maven("https://maven-central.storage-download.googleapis.com/maven2/")
            }
            filter { includeModule("org.robolectric", "android-all-instrumented") }
        }

        // Tools of the wasm target. The Kotlin plugin would add them per project, which is forbidden.
        ivy("https://nodejs.org/dist") {
            patternLayout { artifact("v[revision]/[artifact](-v[revision]-[classifier]).[ext]") }
            metadataSources { artifact() }
            content { includeModule("org.nodejs", "node") }
        }
        ivy("https://github.com/yarnpkg/yarn/releases/download") {
            patternLayout { artifact("v[revision]/[artifact](-v[revision]).[ext]") }
            metadataSources { artifact() }
            content { includeModule("com.yarnpkg", "yarn") }
        }
        ivy("https://github.com/WebAssembly/binaryen/releases/download") {
            patternLayout {
                artifact("version_[revision]/[module]-version_[revision]-[classifier].[ext]")
            }
            metadataSources { artifact() }
            content { includeModule("com.github.webassembly", "binaryen") }
        }
    }
}

rootProject.name = "chameleon-store-studio"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

includeBuild("build-logic")

include(":store-studio-annotations")
include(":store-studio-model")
include(":store-studio-core")
include(":store-studio-ksp")
include(":store-studio-runtime")
include(":store-studio-testing")
include(":store-studio-videos")
include(":store-studio-gradle-plugin")
include(":store-studio-video-model")
include(":store-studio-video-engine")
include(":store-studio-video-cli")
include(":store-studio-video-player")
