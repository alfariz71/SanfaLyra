/*
 * Copyright (C) 2026 InterTune
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.settings

import com.dd3boh.outertune.constants.DEFAULT_ENABLED_TABS
import com.dd3boh.outertune.ui.screens.Screens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Verifies legacy Folders (`'F'`) tab migration to the Friends (`'N'`) / Local (`'S'`) layout. */
class LocalMediaFoldersTest {
    @Test
    fun `legacy HSFM tabs migrate cleanly to HNSM without Folders`() {
        assertEquals("HNSM", DEFAULT_ENABLED_TABS)
        assertEquals(DEFAULT_ENABLED_TABS, Screens.normalizeEnabledTabs("HSFM"))
        assertEquals("SHNM", Screens.normalizeEnabledTabs("SHFM"))
        assertFalse('F' in Screens.normalizeEnabledTabs("FHSM"))
    }
}
