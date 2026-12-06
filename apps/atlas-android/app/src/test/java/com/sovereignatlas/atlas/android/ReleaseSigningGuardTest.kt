// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.android

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseSigningGuardTest {

    private fun resolveAppModuleDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        if (File(cwd, "build.gradle").isFile && cwd.name == "app") return cwd
        val nested = File(cwd, "apps/atlas-android/app")
        if (File(nested, "build.gradle").isFile) return nested
        val sibling = File(cwd, "app")
        if (File(sibling, "build.gradle").isFile) return sibling
        return cwd
    }

    @Test
    fun appBuildGradleEnforcesFailClosedReleaseSigningAndNoCommittedKeystore() {
        val appDir = resolveAppModuleDir()
        val buildGradle = File(appDir, "build.gradle")
        assertTrue(buildGradle.isFile)
        val content = buildGradle.readText(Charsets.UTF_8)
        assertTrue(content.contains("FAIL-CLOSED: Release signing credentials missing. Halting before packaging."))
        assertTrue(content.contains("gradle.taskGraph.whenReady"))

        assertFalse(File(appDir, "keystore.properties").exists())
        val keystoreFiles = appDir.listFiles { f ->
            f.isFile && (f.name.endsWith(".jks") || f.name.endsWith(".keystore"))
        }.orEmpty()
        assertTrue(keystoreFiles.isEmpty())
    }

    @Test
    fun candidateBuildTypeIsExplicitlyUnsignedWithoutRelaxingReleaseGuard() {
        val content = File(resolveAppModuleDir(), "build.gradle").readText(Charsets.UTF_8)
        val candidate = Regex("(?s)candidate\\s*\\{([^}]*)}").find(content)?.groupValues?.get(1)
        assertTrue(candidate != null)
        assertTrue(candidate!!.contains("initWith release"))
        assertTrue(candidate.contains("signingConfig null"))
        assertTrue(candidate.contains("matchingFallbacks = ['release']"))
        assertTrue(content.contains("if (isReleaseDerived && !hasReleaseSigning)"))
        assertTrue(content.contains("signingConfig signingConfigs.release"))
    }

    @Test
    fun signingGuardDerivesReleaseTypesFromBuildTypesNotTaskNames() {
        // P30/D10: the guard must not be a hardcoded "release" name match —
        // any future build type initWith release would have escaped it.
        val content = File(resolveAppModuleDir(), "build.gradle").readText(Charsets.UTF_8)
        assertTrue(content.contains("android.buildTypes"))
        assertTrue(content.contains("!buildType.debuggable"))
        assertFalse(content.contains("contains(\"release\")"))
        assertFalse(content.contains("contains('release')"))
        // Candidate APKs must never be distributed: the rule is written in
        // the build file next to the guard, not just in a doc somewhere.
        assertTrue(content.contains("CANDIDATE APKS MUST NEVER BE DISTRIBUTED"))
    }

    @Test
    fun candidateIsTheOnlyUnsignedReleaseDerivedBuildType() {
        // P30/D10: every build type block that sets signingConfig null must
        // be the candidate block — a second unsigned release-derived type
        // would be a new hole in the guard, and it must be called out here
        // rather than slipping in as a copy-paste.
        val content = File(resolveAppModuleDir(), "build.gradle").readText(Charsets.UTF_8)
        val unsignedBlocks = Regex("(?s)(\\w+)\\s*\\{[^}]*signingConfig null[^}]*\\}")
            .findAll(content)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(listOf("candidate"), unsignedBlocks)
    }
}
