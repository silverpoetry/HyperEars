package dev.hyperears.presentation

import org.junit.Assert.*
import org.junit.Test

class NativeHostAvailabilityTest {
    @Test
    fun stableHostOperationsNeverLoadDexKit() {
        NativeHostScan("unused", javaClass.classLoader!!) { error("Opened cache for stable symbol") }.use { scan ->
            val result = scan.resolve("ownership", { 42 }) { error("Unexpected DEX fallback") }
            assertEquals(42, result.getOrThrow())
            assertFalse(scan.opened)
            assertTrue(scan.timingsMs().getValue("ownership") >= 0L)
        }
    }

    @Test
    fun earlyPluginAndLateNotificationSurviveCoreInitialization() {
        val status = NativeHostAvailability()
        status.record("popup", Result.success(Unit), 4)
        status.complete("sdk=37", mapOf("ownership" to Result.success(Unit)))
        status.record("detail", Result.failure<Unit>(IllegalStateException()), 15)
        val events = mutableListOf<String>()
        status.report(true, "preview") { message, _ -> events += message }
        assertTrue(events.any { "popup ready=true durationMs=4" in it })
        assertTrue(events.any { "detail ready=false durationMs=15" in it })
        assertTrue(events.any { "ownership ready=true" in it })
    }

    @Test
    fun enablingLogsAfterStartupCanReportTheOriginalInitializationFailure() {
        val status = NativeHostAvailability()
        val failure = IllegalStateException("registration reader expected one match, found 0")
        status.complete("sdk=35 unlockedAtInitialization=false", mapOf("ownership" to Result.failure(failure)))
        status.report(false, "initialization") { _, _ -> fail("Diagnostics emitted while disabled") }
        val events = mutableListOf<Pair<String, Throwable?>>()
        status.report(true, "logging-enabled") { message, error -> events += message to error }
        assertTrue(events.first().first.contains("unlockedAtInitialization=false"))
        assertTrue(events.last().first.contains("ownership ready=false"))
        assertSame(failure, events.last().second)
    }

    @Test
    fun failedPreviewCanRecoverDiagnosticContextAfterTheOriginalLogHasRolledOut() {
        val status = NativeHostAvailability()
        val failure = ClassNotFoundException("native operation")
        status.complete("sdk=35", mapOf("ownership" to Result.failure(failure), "circulation" to Result.success(Unit)))
        repeat(2) {
            val events = mutableListOf<Pair<String, Throwable?>>()
            status.report(true, "preview") { message, error -> events += message to error }
            assertEquals(3, events.size)
            assertSame(failure, events[1].second)
            assertEquals("host capability=circulation ready=true", events[2].first)
        }
    }

    @Test
    fun pendingAndCompletedAreDistinguishableAndFailuresDoNotClearOtherCapabilities() {
        val status = NativeHostAvailability()
        val events = mutableListOf<String>()
        status.report(true, "preview") { message, _ -> events += message }
        assertTrue(events.single().contains("not completed"))
        status.complete("sdk=36", mapOf("ownership" to Result.success(Unit)))
        events.clear()
        status.report(true, "preview") { message, _ -> events += message }
        assertTrue(events.last().contains("ownership ready=true"))
    }

    @Test
    fun contractDiagnosticsStillRejectMissingAndAmbiguousMatches() {
        assertEquals("only", listOf("only").singleNativeContract("reader"))
        for (matches in listOf(emptyList(), listOf("one", "two"))) {
            val error = runCatching { matches.singleNativeContract("registration") }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertTrue(error!!.message!!.contains("registration"))
            assertTrue(error.message!!.contains("found ${matches.size}"))
        }
    }
}
