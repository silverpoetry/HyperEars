package dev.hyperears.runtime

import dev.hyperears.settings.ModuleSettings
import org.junit.Assert.*
import org.junit.Test

class PresenceQueriesTest {
    @Test
    fun queryRunningAppsOnStartupOrEnableOnly() {
        val off = ModuleSettings()
        val on = off.copy(yieldToVendorControlApp = true)
        val queries = PresenceQueries()
        assertFalse(queries.onSettings(off))
        assertTrue(queries.onSettings(on))
        assertFalse(queries.onSettings(on.copy(diagnosticLogging = true)))
        assertFalse(queries.onSettings(on.copy(modulePaused = true)))
        assertTrue(queries.onSettings(on))
        assertFalse(queries.onSettings(off))
        assertTrue(queries.onSettings(on))
        assertTrue(PresenceQueries().onSettings(on))
    }
}
