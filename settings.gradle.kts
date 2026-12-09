pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    // Descarga el JDK 21 que pide gradle/gradle-daemon-jvm.properties si no está instalado
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "AIImageLab"

include(":app")
include(":core:designsystem")
include(":core:image")
include(":core:ai")
include(":ai:mediapipe")
include(":ai:litert")
include(":ai:mnn")
include(":ai:orchestration")
include(":feature:editor")
include(":feature:lab")
include(":feature:generate")
