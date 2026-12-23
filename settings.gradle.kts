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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Only for Tesseract, which reads Thai, Arabic and Cyrillic.
        maven("https://jitpack.io") { content { includeGroupByRegex("cz\\.adaptech.*") } }
    }
}

rootProject.name = "Receiptify"
include(":app")
