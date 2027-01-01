package com.pocketdesk.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun comparesVersionsNumerically() {
        assertTrue(isNewer("v0.6.0", "0.5.0"))
        assertTrue(isNewer("0.10.0", "0.9.0"))
        assertFalse(isNewer("v0.6.0", "0.6.0"))
        assertFalse(isNewer("0.5.0", "0.6.0"))
    }
}
