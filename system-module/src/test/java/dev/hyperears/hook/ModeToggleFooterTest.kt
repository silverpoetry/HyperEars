package dev.hyperears.hook

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeToggleFooterTest {
    @Test fun twoColumnsWhenBothLabelsFit() {
        assertFalse(stackModeToggles(320, 2, 160))
        assertTrue(stackModeToggles(319, 2, 160))
    }

    @Test fun largeFontOrLongTranslationUsesSeparateRows() {
        assertTrue(stackModeToggles(340, 2, 206))
    }

    @Test fun unsupportedOptionDoesNotReserveAColumn() {
        assertFalse(stackModeToggles(320, 1, 230))
        assertFalse(stackModeToggles(320, 0, 0))
    }
}
