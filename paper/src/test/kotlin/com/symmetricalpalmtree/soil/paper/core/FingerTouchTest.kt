package com.symmetricalpalmtree.soil.paper.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerTouchTest {

    @Test fun `only the Mini is without finger touch`() {
        assertTrue(FingerTouch.isAbsentOn("HANVON", "N10mini"))
        assertTrue(FingerTouch.isAbsentOn("Hanvon", "N10mini"))
        assertFalse(FingerTouch.isAbsentOn("HANVON", "N10"))
        assertFalse(FingerTouch.isAbsentOn("Supernote", "N10mini"))
        assertFalse(FingerTouch.isAbsentOn(null, null))
    }

    @Test fun `a Supernote keeps its side menu and everything else has the quick menu`() {
        assertFalse(QuickMenu.isOfferedOn("Supernote"))
        assertFalse(QuickMenu.isOfferedOn("SUPERNOTE"))
        assertTrue(QuickMenu.isOfferedOn("HANVON"))
        assertTrue(QuickMenu.isOfferedOn("ONYX"))
        assertTrue(QuickMenu.isOfferedOn(null))
    }

    @Test fun `each button has its own code and Back is not one of them`() {
        assertEquals(DeviceButton.PREVIOUS, DeviceButton.of(24))
        assertEquals(DeviceButton.NEXT, DeviceButton.of(25))
        assertEquals(DeviceButton.TOOLBARS, DeviceButton.of(531))
        assertEquals(DeviceButton.CONTENTS, DeviceButton.of(529))
        assertNull(DeviceButton.of(4))
        assertEquals(4, DeviceButton.values().map { it.keyCode }.toSet().size)
    }
}
