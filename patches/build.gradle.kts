group = "app.xpatch"

// Only the experimental working-branch build may select the isolated candidate.
val x1252CandidateBuild = providers.gradleProperty("morphe.x1252.candidate")
    .map { it.toBooleanStrict() }.getOrElse(false)
val x1252CandidateVersion = providers.gradleProperty("version").orNull == "0.0.0-x1252-local"
check(x1252CandidateBuild == x1252CandidateVersion) {
    "Only the local X 12.52 version may build with -Pmorphe.x1252.candidate=true; that version requires the flag."
}
val x1252CandidateTestClass = "app.ahmedyarub.patches.X1252CandidateTest"
val x1252TestSources = listOf(
    "app/ahmedyarub/patches/X1252CandidateTest.kt",
    "app/ahmedyarub/patches/X1252CrossTest.kt",
    "app/ahmedyarub/patches/X1252XapkCrossTest.kt",
)
val reusableHarness = listOf("ApkPatching", "Bundle", "ExtensionReferences", "PatchRunner")
    .map { "app/ahmedyarub/patches/harness/$it.kt" }

kotlin.sourceSets.named("main") {
    kotlin.setSrcDirs(listOf(if (x1252CandidateBuild) "src/x1252/kotlin" else "src/minimal/kotlin", "src/main/kotlin/util"))
}

kotlin.sourceSets.named("test") {
    if (x1252CandidateBuild) {
        // Legacy FingerprintAudit references an intentionally absent legacy patch.
        // Reuse only the loader, real-apk patch runner and extension checks.
        kotlin.include(x1252TestSources + reusableHarness)
    } else {
        kotlin.exclude(x1252TestSources)
    }
}

sourceSets.named("main") {
    java.setSrcDirs(emptyList<String>())
    if (x1252CandidateBuild) {
        resources.include("extensions/x1252-ui.mpe")
    } else {
        resources.include("extensions/shared.mpe", "extensions/x.mpe", "extensions/feedcleanup-x.mpe")
    }
}

patches {
    about {
        name = "X Patch"
        description = if (x1252CandidateBuild) {
            "Local X 12.52 UI-only candidate: list navigation and copying the selected media link"
        } else {
            "X interface improvements and media URL copying; compatible with Ahmed Yarub's Patches"
        }
        source = "https://github.com/" + providers.gradleProperty("sourceRepository").get()
        author = "X Patch Contributors"
        contact = "https://github.com/" + providers.gradleProperty("sourceRepository").get()
        website = "https://github.com/" + providers.gradleProperty("sourceRepository").get()
        license = "GPLv3"
    }
}

// Separate configuration so gson is available at runtime for the
// generatePatchesList task but never bundled into the APK.
val patchListGeneratorClasspath = configurations.create("patchListGeneratorClasspath")

dependencies {
    compileOnly(libs.gson)
    patchListGeneratorClasspath(libs.gson)

    // Shared helpers (returnEarly, findFreeRegister, ...).
    implementation(libs.morphe.patches.library)
    testImplementation(kotlin("test"))
    testImplementation(libs.gson)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks {
    val jar = named<Jar>("jar")

    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"

        dependsOn(build)

        classpath = sourceSets["main"].runtimeClasspath + patchListGeneratorClasspath
        mainClass.set("util.PatchListGeneratorKt")
        // The bundle this build produced, its version, and where the list goes. Without them the
        // generator picked whichever .mpp in build/libs the file system listed first.
        args(
            jar.get().archiveFile.get().asFile.absolutePath,
            project.version.toString(),
            rootProject.file("patches-list.json").absolutePath,
        )
    }

    // Used by gradle-semantic-release-plugin.
    publish {
        dependsOn("generatePatchesList")
    }

    withType<Test>().configureEach {
        // The tests load the bundle the way Morphe does, from the built .mpp.
        dependsOn(jar)
        systemProperty("morphe.bundle", jar.get().archiveFile.get().asFile.absolutePath)
        systemProperty("morphe.buildDir", layout.buildDirectory.get().asFile.absolutePath)
        listOf(
            "morphe.cross.x31",
            "morphe.cross.ahmed11",
            "morphe.cross.x32",
            "morphe.cross.ahmed12",
            "morphe.x1252.apk",
            "morphe.x1252.xapk",
            "morphe.x1252.xapkReceipt",
            "morphe.x1252.stockMergedApk",
            "morphe.x1252.stockMergeReceipt",
            "morphe.x1252.ahmed",
            "morphe.x1252.receipt",
            "morphe.x1252.ahmedSha256",
        ).forEach { key ->
            providers.gradleProperty(key).orNull?.let { systemProperty(key, it) }
        }
        testLogging {
            events("passed", "skipped", "failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    test {
        useJUnitPlatform {
            if (x1252CandidateBuild) includeTags("x1252-candidate") else excludeTags("apk")
        }
        if (x1252CandidateBuild) filter {
            includeTestsMatching(x1252CandidateTestClass)
            isFailOnNoMatchingTests = true
        }
    }

    if (x1252CandidateBuild) {
        register<Test>("x1252CandidateTest") {
            description = "Verifies the exact local X 12.52 candidate bundle."
            group = "verification"
            testClassesDirs = sourceSets["test"].output.classesDirs
            classpath = sourceSets["test"].runtimeClasspath
            useJUnitPlatform { includeTags("x1252-candidate") }
            filter {
                includeTestsMatching(x1252CandidateTestClass)
                isFailOnNoMatchingTests = true
            }
        }
    
        register<Test>("x1252ApkTest") {
            description = "Verifies isolated and both-order composition on an explicitly verified X 12.52 APK."
            group = "verification"
            testClassesDirs = sourceSets["test"].output.classesDirs
            classpath = sourceSets["test"].runtimeClasspath
            useJUnitPlatform { includeTags("x1252-apk") }
            maxHeapSize = "8g"
            outputs.upToDateWhen { false }
        }
    
        register<Test>("x1252XapkReceiptTest") {
            description = "Reads and validates the explicit non-uploaded XAPK input receipt."
            group = "verification"
            testClassesDirs = sourceSets["test"].output.classesDirs
            classpath = sourceSets["test"].runtimeClasspath
            useJUnitPlatform { includeTags("x1252-xapk-receipt") }
            outputs.upToDateWhen { false }
        }
    
        register<Test>("x1252XapkTest") {
            description = "Applies the proposed X 12.52 patches in both orders to a verified official merge."
            group = "verification"
            testClassesDirs = sourceSets["test"].output.classesDirs
            classpath = sourceSets["test"].runtimeClasspath
            useJUnitPlatform { includeTags("x1252-xapk") }
            maxHeapSize = "8g"
            outputs.upToDateWhen { false }
        }
    } else {
        // Applies the patches to real APKs, which are not in the repository:
        //   ./gradlew :patches:apkTest -Pmorphe.apks=instagram=<base.apk or .apkm>,reddit=<...>
        // Add -Pmorphe.isolated=true to also apply each patch on its own.
        register<Test>("apkTest") {
            description = "Applies the patches to the APKs passed with -Pmorphe.apks."
            group = "verification"
    
            testClassesDirs = sourceSets["test"].output.classesDirs
            classpath = sourceSets["test"].runtimeClasspath
            useJUnitPlatform { includeTags("apk") }
    
            maxHeapSize = "8g"
            systemProperty("morphe.apks", providers.gradleProperty("morphe.apks").getOrElse(""))
            systemProperty("morphe.isolated", providers.gradleProperty("morphe.isolated").getOrElse("false"))
            // The APKs are outside Gradle's view, so it cannot tell when a rerun is needed.
            outputs.upToDateWhen { false }
        }
    }
}
