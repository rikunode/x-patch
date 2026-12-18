group = "app.xpatch"

// Compile only this local X 12.52 UI candidate and its manifest generator.
// The earlier release and the upstream reference trees remain in the checkout for history.
kotlin.sourceSets.named("main") {
    kotlin.setSrcDirs(listOf("src/x1252/kotlin", "src/main/kotlin/util"))
}

sourceSets.named("main") {
    // The add-on has no Java patch sources. Keep legacy/upstream Java trees out if one is added later.
    java.setSrcDirs(emptyList<String>())
    // Do not shadow Ahmed's shared.mpe or x.mpe. The candidate only owns this resource.
    resources.include("extensions/x1252-ui.mpe")
}

patches {
    about {
        name = "X Patch"
        description = "Local X 12.52 UI-only candidate: list navigation and copying the selected media link"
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

    // The old six-patch manifests remain historical tests; this local two-patch
    // candidate must meet its own exact inventory before any APK verification.
    test {
        useJUnitPlatform { includeTags("x1252-candidate") }
    }

    register<Test>("x1252CandidateTest") {
        description = "Verifies the exact local X 12.52 candidate bundle."
        group = "verification"
        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath
        useJUnitPlatform { includeTags("x1252-candidate") }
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
