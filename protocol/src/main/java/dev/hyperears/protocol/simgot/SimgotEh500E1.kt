package dev.hyperears.protocol.simgot

/**
 * Bluetooth SAFER+/E1 authentication algorithm used by JieLi RCSP devices (SIMGOT EH500).
 *
 * Pure-Kotlin port of the validated Python implementation in `tools/e1_e87.py` (from
 * HachebeDLC/ebadge-e87, MIT, see META-INF/licenses/ebadge-e87-MIT.txt), whose constants match this APK's `libjl_bluetooth.so`:
 *   KEY  @0xa790 = 06 77 5f 87 91 8d d4 23 00 5d f1 d8 cf 0c 14 2b
 *   ADDR @0xa7a0 = 11 22 33 33 22 11
 *
 * Verified against two EH500 HCI auth vectors on 2026-12-10:
 *   E1(4aec29cdbaabf2fbe3467cc254f81be8) = b3833f209534f73681c0febecb85466d
 *   E1(3d58d9399bf4d117439e9d773fe9163e) = 367627c97bfed613bb32fb992a0c4a35
 *
 * `getEncryptedAuthData(17-byte msg)` = `0x01 || E1(msg[1..17])`.
 */
object SimgotEh500E1 {
    private val KEY = hex("06 77 5f 87 91 8d d4 23 00 5d f1 d8 cf 0c 14 2b")
    private val ADDR = hex("11 22 33 33 22 11")

    private val EXP = IntArray(256)
    private val LOG = IntArray(256)

    // SAFER+ XOR positions in the non-linear mixing layer
    private val XOR_IDX = setOf(0, 3, 4, 7, 8, 11, 12, 15)

    // Armenian shuffle permutation
    private val P = intArrayOf(8, 11, 12, 15, 2, 1, 6, 5, 10, 9, 14, 13, 0, 7, 4, 3)

    init {
        var v = 1
        for (i in 0 until 256) {
            EXP[i] = v and 0xFF
            v = (v * 45) % 257
        }
        for (i in 0 until 256) LOG[EXP[i]] = i
    }

    private fun e257(x: Int): Int {
        var r = 1
        repeat(x) { r = (r * 45) % 257 }
        return r and 0xFF
    }

    private fun hex(s: String): ByteArray {
        val c = s.filterNot(Char::isWhitespace)
        return ByteArray(c.length / 2) { c.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    /** SAFER+ key schedule: 16-byte key -> 17 subkeys of 16 bytes (272 bytes). */
    private fun keySchedule(key16: ByteArray): ByteArray {
        val k = IntArray(17)
        for (i in 0 until 16) k[i] = key16[i].toInt() and 0xFF
        var parity = 0
        for (b in key16) parity = parity xor (b.toInt() and 0xFF)
        k[16] = parity

        val out = ByteArray(272)
        for (i in 0 until 16) out[i] = key16[i]
        for (i in 2..17) {
            for (j in 0 until 17) {
                k[j] = ((k[j] shl 3) or (k[j] ushr 5)) and 0xFF
            }
            for (j in 0 until 16) {
                val bias = e257(e257(17 * i + j + 1))
                out[16 * (i - 1) + j] = (k[(i - 1 + j) % 17] + bias).toByte()
            }
        }
        return out
    }

    private fun linearLayer(input: ByteArray): ByteArray {
        var b = input.copyOf()
        for (it in 0 until 4) {
            val o = ByteArray(16)
            for (j in 0 until 8) {
                val x = b[2 * j].toInt() and 0xFF
                val y = b[2 * j + 1].toInt() and 0xFF
                o[2 * j] = ((2 * x + y) and 0xFF).toByte()
                o[2 * j + 1] = ((x + y) and 0xFF).toByte()
            }
            b = if (it < 3) {
                val p = ByteArray(16)
                for (i in 0 until 16) p[i] = o[P[i]]
                p
            } else {
                o
            }
        }
        return b
    }

    private fun mix(b: ByteArray, k1: ByteArray, k2: ByteArray): ByteArray {
        for (j in 0 until 16) {
            val idx = j and 0xFF
            if (j in XOR_IDX) {
                b[idx] = (b[idx].toInt() xor k1[j].toInt()).toByte()
            } else {
                b[idx] = ((b[idx].toInt() and 0xFF) + (k1[j].toInt() and 0xFF)).toByte()
            }
        }
        for (j in 0 until 16) {
            val v = b[j].toInt() and 0xFF
            b[j] = (if (j in XOR_IDX) EXP[v] else LOG[v]).toByte()
        }
        for (j in 0 until 16) {
            if (j in XOR_IDX) {
                b[j] = ((b[j].toInt() and 0xFF) + (k2[j].toInt() and 0xFF)).toByte()
            } else {
                b[j] = (b[j].toInt() xor k2[j].toInt()).toByte()
            }
        }
        return linearLayer(b)
    }

    private fun encrypt(block16: ByteArray, sk: ByteArray, feedForward: Boolean): ByteArray {
        var b = block16.copyOf()
        val saved = block16.copyOf()
        for (r in 0 until 8) {
            if (feedForward && r == 2) {
                for (j in 0 until 16) {
                    b[j] = if (j in XOR_IDX) {
                        (b[j].toInt() xor saved[j].toInt()).toByte()
                    } else {
                        ((b[j].toInt() and 0xFF) + (saved[j].toInt() and 0xFF)).toByte()
                    }
                }
            }
            b = mix(b, sk.copyOfRange(32 * r, 32 * r + 16), sk.copyOfRange(32 * r + 16, 32 * r + 32))
        }
        val k17 = sk.copyOfRange(256, 272)
        for (j in 0 until 16) {
            b[j] = if (j in XOR_IDX) {
                (b[j].toInt() xor k17[j].toInt()).toByte()
            } else {
                ((b[j].toInt() and 0xFF) + (k17[j].toInt() and 0xFF)).toByte()
            }
        }
        return b
    }

    private fun kTilde(k: ByteArray): ByteArray {
        val off = intArrayOf(
            233, 0, 229, 1, 223, 0, 193, 1, 179, 0, 167, 1, 149, 0, 131, 1,
            233, 1, 229, 0, 223, 1, 193, 0, 179, 1, 167, 0, 149, 1, 131, 0,
        )
        val out = ByteArray(16)
        for (i in 0 until 16) {
            val c = off[2 * i]
            val isXor = off[2 * i + 1] != 0
            out[i] = if (isXor) {
                (k[i].toInt() xor c).toByte()
            } else {
                ((k[i].toInt() and 0xFF) + c).toByte()
            }
        }
        return out
    }

    /** Bluetooth E1: two SAFER+ passes with address feedback. */
    fun e1(rand16: ByteArray): ByteArray {
        val aexp = ByteArray(16) { ADDR[it % ADDR.size] }
        val a = encrypt(rand16, keySchedule(KEY), false)
        val tmp = ByteArray(16) { i ->
            (aexp[i].toInt() + ((a[i].toInt() xor rand16[i].toInt()) and 0xFF)).toByte()
        }
        return encrypt(tmp, keySchedule(kTilde(KEY)), true)
    }

    /** Equivalent of native getEncryptedAuthData(17-byte msg) = 0x01 || E1(msg[1..17]). */
    fun getEncryptedAuthData(msg17: ByteArray): ByteArray {
        require(msg17.size == 17) { "auth message must be 17 bytes" }
        val out = ByteArray(17)
        out[0] = 0x01
        val enc = e1(msg17.copyOfRange(1, 17))
        enc.copyInto(out, 1)
        return out
    }
}
