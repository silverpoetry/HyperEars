package dev.hyperears.protocol.simgot

import org.junit.Assert.assertEquals
import org.junit.Test

class SimgotEh500E1Test {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun e1MatchesCapturedEh500AuthVectors() {
        // EH500 HCI capture 2026-12-10 (challenge-response pairs)
        assertEquals(
            "b3833f209534f73681c0febecb85466d",
            SimgotEh500E1.e1(hex("4aec29cdbaabf2fbe3467cc254f81be8")).joinToString("") { "%02x".format(it) },
        )
        assertEquals(
            "367627c97bfed613bb32fb992a0c4a35",
            SimgotEh500E1.e1(hex("3d58d9399bf4d117439e9d773fe9163e")).joinToString("") { "%02x".format(it) },
        )
    }

    @Test
    fun e1MatchesPublicSaferPlusTestVectors() {
        // From the validated e1_e87.py implementation (2 real-device vectors)
        assertEquals(
            "01024767f9cd4bc12513740315d5fccc8f",
            SimgotEh500E1.getEncryptedAuthData(hex("00a0a7cdb366d01ff8e3b4d0157423ce73"))
                .joinToString("") { "%02x".format(it) },
        )
        assertEquals(
            "01418aecb43bceb2bc4fe763c61ce20b16",
            SimgotEh500E1.getEncryptedAuthData(hex("00ab8b759428aa824de5cd668a276393c8"))
                .joinToString("") { "%02x".format(it) },
        )
    }
}
