// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.sdk

import java.io.File
import java.util.Properties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P25 (D4) — contract test (runtime half): the SDK's public version constant
 * must equal the single version source
 * (apps/atlas-android/gradle.properties), and the source values themselves
 * must be valid. The Gradle-side agreement of the resolved app / SDK
 * publication / sample-consumer versions is asserted by the
 * :verifyVersionContract task, which runs with every unit-test task.
 */
class VersionContractTest {

    private fun singleSource(): Properties {
        // Gradle Test tasks run with the module project dir as working dir.
        val propsFile = File("../gradle.properties")
        assertTrue(
            "Single version source not found: ${propsFile.absolutePath}",
            propsFile.isFile,
        )
        return Properties().also { props ->
            propsFile.inputStream().use { props.load(it) }
        }
    }

    @Test
    fun sdkVersionConstantMatchesSingleSource() {
        val props = singleSource()
        val name = props.getProperty("atlasVersionName")?.trim()
        assertTrue(
            "atlasVersionName must be SemVer X.Y.Z, got '$name'",
            name != null && name.matches(Regex("\\d+\\.\\d+\\.\\d+")),
        )
        assertEquals(
            "AtlasSdk.VERSION drifted from the single source (atlasVersionName)",
            name,
            AtlasSdk.VERSION,
        )
    }

    @Test
    fun singleSourceVersionCodeIsValid() {
        val props = singleSource()
        val rawCode = props.getProperty("atlasVersionCode")?.trim()
        val code = rawCode?.toIntOrNull()
        assertTrue(
            "atlasVersionCode must be a positive integer in 1..2100000000, got '$rawCode'",
            code != null && code in 1..2100000000,
        )
    }
}
