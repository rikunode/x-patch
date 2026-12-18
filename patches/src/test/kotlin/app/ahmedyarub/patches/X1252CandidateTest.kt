package app.ahmedyarub.patches

import app.ahmedyarub.patches.harness.Bundle
import app.morphe.patcher.patch.SupportedAbi
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.util.jar.JarFile
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal object X1252Contract {
    const val PACKAGE = "com.twitter.android"
    const val VERSION = "12.52.0-prod.01"
    const val EXTENSION = "extensions/x1252-ui.mpe"
    const val AHMED_POST_COPY = "Add ability to copy media link"
    const val UPSTREAM_TOP_BAR = "Customize timeline top bar"
    val OWNER = setOf("Strict lists only", "Copy media URL")
}

/** Checks the artifact the Manager loader would see, not an edited README or source manifest. */
@Tag("x1252-candidate")
class X1252CandidateTest {
    @Test
    fun `the owner bundle exposes exactly two distinct patches only for selected X`() {
        val named = Bundle.patches.map { requireNotNull(it.name) }
        assertEquals(X1252Contract.OWNER.size, named.size)
        assertEquals(X1252Contract.OWNER, named.toSet())
        assertEquals(X1252Contract.OWNER, Bundle.loadedPatchNames)
        for (patch in Bundle.patches) {
            val target = requireNotNull(patch.compatibility).single()
            assertEquals(X1252Contract.PACKAGE, target.packageName)
            val appTarget = target.targets.single()
            assertEquals(X1252Contract.VERSION, appTarget.version)
            assertEquals(SupportedAbi.entries.associateWith { 312520001 }, appTarget.versionCodes)
            assertEquals(29, appTarget.minSdk)
            assertTrue(appTarget.isExperimental, "an unverified target must remain experimental")
        }
    }

    @Test
    fun `only the dedicated UI extension is present and no upstream implementation is included`() {
        JarFile(Bundle.file).use { jar ->
            val entries = jar.entries().toList()
            assertEquals(entries.size, entries.map { it.name }.toSet().size, "duplicate archive members")
            assertEquals(listOf(X1252Contract.EXTENSION),
                entries.filter { it.name.endsWith(".mpe", ignoreCase = true) }.map { it.name })
            assertTrue(jar.getJarEntry(X1252Contract.EXTENSION).size > 0)
            assertTrue(entries.none { it.name.startsWith("app/ahmedyarub/patches/") })
        }
    }
}
