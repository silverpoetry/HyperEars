package dev.hyperears.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NativePresentationDecisionTest {
    @Test
    fun unrelatedNearbyRegistrationCannotBlockAHeadset() {
        for (manual in listOf(false, true)) {
            assertNull(NativeFlowState().busyReason(manual))
            assertEquals("own-window", NativeFlowState().busyReason(manual, ownWindow = true))
            assertEquals("native-window", NativeFlowState(showing = true).busyReason(manual))
            assertEquals("connecting", NativeFlowState(connecting = true).busyReason(manual))
        }
    }

    @Test
    fun freshLocalConfirmationCannotBypassCanonicalStateOrSystemOwnership() {
        assertEquals(NativePresentationResult.SYNC_PENDING,
            previewAdmissionResult(NativeAdmission.HYPEREARS, NativeAdmission.UNKNOWN))
        assertEquals(NativePresentationResult.OWNERSHIP_UNAVAILABLE,
            previewAdmissionResult(NativeAdmission.UNKNOWN, NativeAdmission.HYPEREARS))
        for (other in NativeAdmission.entries) {
            assertEquals(NativePresentationResult.SYSTEM_DEVICE, previewAdmissionResult(NativeAdmission.SYSTEM, other))
            assertEquals(NativePresentationResult.SYSTEM_DEVICE, previewAdmissionResult(other, NativeAdmission.SYSTEM))
        }
        assertNull(previewAdmissionResult(NativeAdmission.HYPEREARS, NativeAdmission.HYPEREARS))
    }

    @Test
    fun closingANativeWindowAllowsManualPreviewButStillSuppressesAutomaticDuplicates() {
        val visible = NativeFlowState(showing = true, shownBefore = true)
        assertTrue(visible.busyReason(manual = true) != null)
        assertTrue(visible.busyReason(manual = false) != null)
        val closed = visible.copy(showing = false)
        assertFalse(closed.busyReason(manual = true) != null)
        assertTrue(closed.busyReason(manual = false) != null)
    }

    @Test
    fun manualPreviewDoesNotInterruptAnActiveCirculationRequest() {
        for (shownBefore in listOf(false, true)) {
            val pending = NativeFlowState(connecting = true, shownBefore = shownBefore)
            assertTrue(pending.busyReason(manual = true) != null)
            assertTrue(pending.busyReason(manual = false) != null)
            assertFalse(pending.copy(connecting = false).busyReason(manual = true) != null)
        }
    }
}
