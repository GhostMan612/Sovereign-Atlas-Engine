// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Saver.save is a SaverScope extension, so tests drive it from a scope that
// accepts every value; canBeSaved is a registry concern, not a saver concern.
private val saverScope = object : SaverScope {
    override fun canBeSaved(value: Any): Boolean = true
}

final class WaypointSelectionTest {
    @Test
    fun initialSelectionIsNull() {
        assertNull(WaypointSelection().selectedWaypointId.value)
    }

    @Test
    fun selectAndClearRoundTrip() {
        val selection = WaypointSelection()
        selection.selectWaypoint("wp-1")
        assertEquals("wp-1", selection.selectedWaypointId.value)
        selection.clearWaypointSelection()
        assertNull(selection.selectedWaypointId.value)
    }

    @Test
    fun reselectReplacesPrevious() {
        val selection = WaypointSelection()
        selection.selectWaypoint("wp-1")
        selection.selectWaypoint("wp-2")
        assertEquals("wp-2", selection.selectedWaypointId.value)
    }

    @Test
    fun saverRoundTripsSelectedId() {
        val selection = WaypointSelection().also { it.selectWaypoint("wp-1") }
        val saved = with(saverScope) { WaypointSelectionSaver.save(selection) }
        val restored = WaypointSelectionSaver.restore(saved!!)
        assertEquals("wp-1", restored?.selectedWaypointId?.value)
    }

    @Test
    fun saverNullStaysNull() {
        assertNull(with(saverScope) { WaypointSelectionSaver.save(WaypointSelection()) })
    }
}
