// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the G2 legacy-pack migration ([migrateLegacyPackFiles],
 * audit finding B2): `.mbtiles` files in the legacy internal journal
 * directory are copied into the canonical external pack directory.
 */
final class PackDirectoryMigrationTest {
    private fun dirWith(vararg namesAndBytes: Pair<String, ByteArray>): File {
        val dir = Files.createTempDirectory("atlas-migrate").toFile()
        for ((name, bytes) in namesAndBytes) {
            val file = File(dir, name)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
        return dir
    }

    @Test
    fun copiesLegacyPackIntoCanonicalDirectory() {
        val legacy = dirWith("survey.mbtiles" to byteArrayOf(1, 2, 3, 4))
        val canonical = Files.createTempDirectory("atlas-canonical").toFile()

        val result = migrateLegacyPackFiles(legacy, canonical)

        assertEquals(listOf("survey.mbtiles"), result.copied)
        assertTrue(result.failed.isEmpty())
        val copied = File(canonical, "survey.mbtiles")
        assertTrue(copied.isFile)
        assertTrue(copied.readBytes().contentEquals(byteArrayOf(1, 2, 3, 4)))
        // Copy, never move: the legacy original stays in place.
        assertTrue(File(legacy, "survey.mbtiles").isFile)
    }

    @Test
    fun secondRunIsANoOp() {
        val legacy = dirWith("survey.mbtiles" to byteArrayOf(1, 2, 3, 4))
        val canonical = Files.createTempDirectory("atlas-canonical").toFile()

        val first = migrateLegacyPackFiles(legacy, canonical)
        assertEquals(listOf("survey.mbtiles"), first.copied)

        val second = migrateLegacyPackFiles(legacy, canonical)
        assertTrue(second.copied.isEmpty())
        assertEquals(listOf("survey.mbtiles"), second.skippedAlreadyPresent)
        assertTrue(second.failed.isEmpty())
    }

    @Test
    fun neverOverwritesAnExistingCanonicalPack() {
        val legacy = dirWith("survey.mbtiles" to byteArrayOf(9, 9, 9, 9, 9))
        val canonical = dirWith("survey.mbtiles" to byteArrayOf(1, 2, 3))

        val result = migrateLegacyPackFiles(legacy, canonical)

        assertTrue(result.copied.isEmpty())
        assertEquals(listOf("survey.mbtiles"), result.skippedConflicts)
        // The user's canonical copy wins, byte for byte.
        assertTrue(File(canonical, "survey.mbtiles").readBytes().contentEquals(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun onlyTopLevelMbtilesFilesMove() {
        val legacy = dirWith(
            "survey.mbtiles" to byteArrayOf(1),
            "index.json" to byteArrayOf(2),
            "notes.txt" to byteArrayOf(3),
            "pack-000001/0/0/0.png" to byteArrayOf(4),
        )
        val canonical = Files.createTempDirectory("atlas-canonical").toFile()

        val result = migrateLegacyPackFiles(legacy, canonical)

        assertEquals(listOf("survey.mbtiles"), result.copied)
        assertFalse(File(canonical, "index.json").exists())
        assertFalse(File(canonical, "notes.txt").exists())
        assertFalse(File(canonical, "pack-000001").exists())
    }

    @Test
    fun missingLegacyDirectoryIsANoOp() {
        val legacy = File(System.getProperty("java.io.tmpdir"), "atlas-absent-legacy-xyz")
        val canonical = Files.createTempDirectory("atlas-canonical").toFile()

        val result = migrateLegacyPackFiles(legacy, canonical)

        assertTrue(result.copied.isEmpty())
        assertTrue(result.failed.isEmpty())
        assertFalse(result.canonicalUnavailable)
    }

    @Test
    fun missingCanonicalDirectoryIsCreated() {
        val legacy = dirWith("survey.mbtiles" to byteArrayOf(1, 2, 3))
        val canonical = File(Files.createTempDirectory("atlas-parent").toFile(), "mbtiles")

        assertFalse(canonical.exists())
        val result = migrateLegacyPackFiles(legacy, canonical)

        assertEquals(listOf("survey.mbtiles"), result.copied)
        assertTrue(File(canonical, "survey.mbtiles").isFile)
    }

    @Test
    fun unusableCanonicalDirectoryIsReportedNotThrown() {
        val legacy = dirWith("survey.mbtiles" to byteArrayOf(1, 2, 3))
        // A regular file where the canonical directory should be: mkdirs fails.
        val canonical = Files.createTempFile("atlas-blocker", ".tmp").toFile()

        val result = migrateLegacyPackFiles(legacy, canonical)

        assertTrue(result.canonicalUnavailable)
        assertEquals(listOf("survey.mbtiles"), result.failed)
        assertTrue(File(legacy, "survey.mbtiles").isFile)
    }

    @Test
    fun noPartialFilesAreLeftBehind() {
        val legacy = dirWith(
            "a.mbtiles" to byteArrayOf(1),
            "b.mbtiles" to byteArrayOf(2),
        )
        val canonical = Files.createTempDirectory("atlas-canonical").toFile()

        migrateLegacyPackFiles(legacy, canonical)

        val leftovers = canonical.listFiles { file ->
            file.name.contains(".migrating-")
        } ?: emptyArray()
        assertEquals(0, leftovers.size)
        assertTrue(File(canonical, "a.mbtiles").isFile)
        assertTrue(File(canonical, "b.mbtiles").isFile)
    }

    @Test
    fun sameDirectoryIsANoOp() {
        val dir = dirWith("survey.mbtiles" to byteArrayOf(1, 2, 3))

        val result = migrateLegacyPackFiles(dir, dir)

        assertTrue(result.copied.isEmpty())
        assertTrue(result.failed.isEmpty())
    }
}
