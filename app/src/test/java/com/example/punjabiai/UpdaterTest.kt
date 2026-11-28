package com.example.punjabiai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun newerVersions() {
        assertTrue(Updater.isNewer("v1.1", "1.0"))
        assertTrue(Updater.isNewer("1.10", "1.9"))
        assertTrue(Updater.isNewer("v2", "1.9.9"))
    }

    @Test fun sameOrOlder() {
        assertFalse(Updater.isNewer("v1.0", "1.0"))
        assertFalse(Updater.isNewer("1.0.0", "1.0"))
        assertFalse(Updater.isNewer("v0.9", "1.0"))
    }
}
