rootProject.name = "morphe-patches"

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // Shared Instagram patch library (brosssh), published to GitHub Packages.
        maven {
            name = "InstagramPatchesLibrary"
            url = uri("https://maven.pkg.github.com/brosssh/instagram-morphe-patches-library")
            credentials {
                username = providers.gradleProperty("gpr.user").getOrElse(System.getenv("GITHUB_ACTOR"))
                password = providers.gradleProperty("gpr.key").getOrElse(System.getenv("GITHUB_TOKEN"))
            }
        }
        // Morphe shared patch library.
        maven {
            name = "MorpheRegistry"
            url = uri("https://maven.pkg.github.com/MorpheApp/registry")
            credentials {
                username = providers.gradleProperty("gpr.user").getOrElse(System.getenv("GITHUB_ACTOR"))
                password = providers.gradleProperty("gpr.key").getOrElse(System.getenv("GITHUB_TOKEN"))
            }
        }
        // Last, and only for the libraries this repository builds against, so a stale local
        // install cannot shadow the published artifact for anything else.
        mavenLocal {
            content { includeGroup("app.morphe") }
        }
    }
}

pluginManagement {
    // Optional local composite plugin build for offline verification; CI uses the published plugin.
    System.getenv("MORPHE_LOCAL_PLUGIN_DIR")?.takeIf { it.isNotBlank() }?.let { includeBuild(it) }
    repositories {
        gradlePluginPortal()
        google()
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/MorpheApp/registry")
            credentials {
                username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
                password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
            }
        }
        maven { url = uri("https://jitpack.io") }
    }
}

plugins {
    id("app.morphe.patches") version "2.0.0"
}

// Offline developer verification only: substitute locally built patcher sources when requested.
System.getenv("MORPHE_LOCAL_PATCHER_DIR")?.takeIf { it.isNotBlank() }?.let { includeBuild(it) }
// Local candidate verification can compose the same official tagged library, without a registry write.
System.getenv("MORPHE_LOCAL_PATCHES_LIBRARY_DIR")?.takeIf { it.isNotBlank() }?.let {
    includeBuild(it) {
        dependencySubstitution {
            substitute(module("app.morphe:morphe-patches-library")).using(project(":patch-library"))
            substitute(module("app.morphe:morphe-extensions-library")).using(project(":extension-library"))
        }
    }
}

settings {
    extensions {
        defaultNamespace = "app.morphe.extension"

        // Must resolve to an absolute path (not relative), otherwise extensions in
        // subfolders fail to find the proguard config.
        proguardFiles(rootProject.projectDir.resolve("extensions/proguard-rules.pro").toString())
    }
}
