package dev.hyperears.protocol.simgot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vectors are the application-level frames of the official SIMGOT Control app, taken from the
 * 2026-12-10 HCI capture (`eh500_repair_hci.log`) after stripping the RFCOMM framing that the
 * Bluetooth stack adds around every write.
 */
class SimgotEh500RcspCodecTest {
    private fun hex(s: String) = s.filterNot(Char::isWhitespace).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun ba(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    // ---- Auth handshake ---------------------------------------------------------------------

    @Test
    fun authRandomMatchesCapturedHostFrame() {
        // pkt 6721: RFCOMM UIH info = 00 <random16> (len 17, credit 03, fcs 86 stripped).
        val random = hex("4aec29cdbaabf2fbe3467cc254f81be8")
        assertEquals(
            "004aec29cdbaabf2fbe3467cc254f81be8",
            ba(SimgotEh500RcspCodec.authRandom(random)),
        )
    }

    @Test
    fun authPassMatchesCapturedHostFrame() {
        // pkt 6730: info = 02 70 61 73 73 = getAuthOkData().
        assertEquals("0270617373", ba(SimgotEh500RcspCodec.authPass))
    }

    @Test
    fun authFinalMatchesCapturedHostFrame() {
        // pkt 6734: info = 01 <E1(confirm16)> where E1(3d58...) = 367627c9...
        val enc = hex("367627c97bfed613bb32fb992a0c4a35")
        assertEquals(
            "01367627c97bfed613bb32fb992a0c4a35",
            ba(SimgotEh500RcspCodec.authFinal(enc)),
        )
    }

    @Test
    fun parseAuthChallenge() {
        // pkt 6726: info = 01 <challenge16>.
        val frame = hex("01b3833f209534f73681c0febecb85466d")
        val parsed = SimgotEh500RcspCodec.parseResponse(frame) as? SimgotEh500RcspCodec.ParsedFrame.Auth
        assertNotNull(parsed)
        assertEquals(1, parsed!!.response.stage)
        assertEquals("b3833f209534f73681c0febecb85466d", ba(parsed.response.data16))
    }

    @Test
    fun parseAuthConfirm() {
        // pkt 6732: info = 00 <confirm16>.
        val frame = hex("003d58d9399bf4d117439e9d773fe9163e")
        val parsed = SimgotEh500RcspCodec.parseResponse(frame) as? SimgotEh500RcspCodec.ParsedFrame.Auth
        assertNotNull(parsed)
        assertEquals(0, parsed!!.response.stage)
        assertEquals("3d58d9399bf4d117439e9d773fe9163e", ba(parsed.response.data16))
    }

    @Test
    fun parseAuthOk() {
        // pkt 6738: info = 02 70 61 73 73.
        assertEquals(
            SimgotEh500RcspCodec.ParsedFrame.AuthOk,
            SimgotEh500RcspCodec.parseResponse(hex("0270617373")),
        )
    }

    // ---- Inner RCSP frames ------------------------------------------------------------------

    @Test
    fun infoQueryMatchesCapturedHostFrame() {
        // pkt 6748: fe dc ba c0 c1 00 05 9f 00 00 00 01 ef
        assertEquals(
            "fedcbac0c100059f00000001ef",
            ba(SimgotEh500RcspCodec.queryInfo(SimgotEh500RcspCodec.MASK_BATTERY, 0x9F)),
        )
    }

    @Test
    fun workModeQueryMatchesCapturedHostFrame() {
        // pkt 6824: fe dc ba c0 c1 00 05 a6 00 00 00 20 ef
        assertEquals(
            "fedcbac0c10005a600000020ef",
            ba(SimgotEh500RcspCodec.queryInfo(SimgotEh500RcspCodec.MASK_WORK_MODE, 0xA6)),
        )
    }

    @Test
    fun ancQueryMatchesCapturedHostFrame() {
        // pkt 6810: fe dc ba c0 ff 00 03 a3 0d ff ef
        assertEquals(
            "fedcbac0ff0003a30dffef",
            ba(SimgotEh500RcspCodec.queryAncMode(0xA3)),
        )
    }

    @Test
    fun ancSetMatchesCapturedHostFrame() {
        // pkt 6930: fe dc ba c0 ff 00 03 ab 0d 01 ef (ANC mode 1).
        assertEquals(
            "fedcbac0ff0003ab0d01ef",
            ba(SimgotEh500RcspCodec.setAncMode(1, 0xAB)),
        )
    }

    @Test
    fun workModeSetUsesSettingsOpcodeAndLtv() {
        // CMD_ADV_SETTINGS (C0) + LTV [02, 05, raw]; raw 2 = game on current EH500.
        assertEquals(
            "fedcbac0c00004a6020502ef",
            ba(SimgotEh500RcspCodec.setWorkMode(2, 0xA6)),
        )
    }

    @Test
    fun parseBatteryResponse() {
        // pkt 6762: fe dc ba 00 c1 00 07 00 9f 04 00 5a 00 00 ef -> 90% on left slot.
        val parsed = SimgotEh500RcspCodec.parseResponse(
            hex("fedcba00c10007009f04005a0000ef"),
        ) as? SimgotEh500RcspCodec.ParsedFrame.Info
        assertNotNull(parsed)
        val battery = parsed!!.info.battery
        assertNotNull(battery)
        assertEquals(0x5A, battery!!.leftPercent)
        assertEquals(false, battery.leftCharging)
        assertNull(parsed.info.rawWorkMode)
    }

    @Test
    fun parseWorkModeResponse() {
        // pkt 6838: fe dc ba 00 c1 00 05 00 a6 02 05 01 ef -> TLV work mode raw 1.
        val parsed = SimgotEh500RcspCodec.parseResponse(
            hex("fedcba00c1000500a6020501ef"),
        ) as? SimgotEh500RcspCodec.ParsedFrame.Info
        assertNotNull(parsed)
        assertEquals(1, parsed!!.info.rawWorkMode)
    }

    @Test
    fun parseAncNotification() {
        // pkt 6841: fe dc ba c0 ff 00 03 2a 0d 00 ef -> SN 2A, payload 0D 00 (off).
        val parsed = SimgotEh500RcspCodec.parseResponse(
            hex("fedcbac0ff00032a0d00ef"),
        ) as? SimgotEh500RcspCodec.ParsedFrame.Anc
        assertNotNull(parsed)
        assertEquals(0, parsed!!.mode)
    }

    @Test
    fun parseInfoTlvWithPid() {
        val payload = hex("0400d164640205020706000100020005")
        val info = SimgotEh500RcspCodec.parseInfo(payload)
        assertNotNull(info.battery)
        assertEquals(81, info.battery!!.leftPercent)
        assertTrue(info.battery.leftCharging)
        assertEquals(2, info.rawWorkMode)
        assertEquals(SimgotEh500RcspCodec.PID_EH500, info.productId)
    }

    @Test
    fun decoderReassemblesSplitAndCoalescedReads() {
        val decoder = SimgotEh500RcspCodec.Decoder()
        val battery = hex("fedcba00c10007009f04005a0000ef")
        val anc = hex("fedcbac0ff00032a0d00ef")
        // Split the battery frame across two reads and append the ANC frame to the second one.
        assertTrue(decoder.offer(battery.copyOfRange(0, 5)).isEmpty())
        val frames = decoder.offer(battery.copyOfRange(5, battery.size) + anc)
        assertEquals(2, frames.size)
        assertEquals(ba(battery), ba(frames[0]))
        assertEquals(ba(anc), ba(frames[1]))
    }

    @Test
    fun decoderHandlesAuthFrames() {
        val decoder = SimgotEh500RcspCodec.Decoder()
        val challenge = hex("01b3833f209534f73681c0febecb85466d")
        val ok = hex("0270617373")
        assertTrue(decoder.offer(challenge.copyOfRange(0, 10)).isEmpty())
        val frames = decoder.offer(challenge.copyOfRange(10, challenge.size) + ok)
        assertEquals(2, frames.size)
        assertEquals(ba(challenge), ba(frames[0]))
        assertEquals(ba(ok), ba(frames[1]))
    }
}
