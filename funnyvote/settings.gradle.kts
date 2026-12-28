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
    id("com.android.settings") version "9.6.0-rc01"
}

android {
    kotlinGradlePluginVersion = "2.5.0"
    compileSdk {
        version = release(35)
    }
    minSdk { version = release(24) }
    targetSdk { version = release(35) }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "FunnyVote"
include(":app")
include(":baselineprofile")
