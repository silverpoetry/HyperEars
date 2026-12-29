package dev.hyperears.protocol.bluetrum

/** Three-component power record shared by devices with different frame and fragment formats. */
data class BluetrumPower(val left: Component, val right: Component, val case: Component) {
    data class Component(val percent: Int, val charging: Boolean)

    companion object {
        const val TAG = 0x01

        fun singleRecord(payload: ByteArray, chargingFlag: Boolean): BluetrumPower? {
            if (payload.size != 5 || payload[0].toInt() != TAG || payload[1].toInt() != 3) return null
            return decode(payload, 2, chargingFlag)
        }

        fun fromValue(value: ByteArray): BluetrumPower? =
            if (value.size == 3) decode(value, 0, chargingFlag = true) else null

        private fun decode(bytes: ByteArray, start: Int, chargingFlag: Boolean): BluetrumPower? {
            fun component(index: Int): Component? {
                val raw = bytes[start + index].toInt() and 0xFF
                val percent = if (chargingFlag) raw and 0x7F else raw
                if (percent > 100) return null
                return Component(percent, raw and 0x80 != 0)
            }
            return BluetrumPower(component(0) ?: return null, component(1) ?: return null, component(2) ?: return null)
        }
    }
}
