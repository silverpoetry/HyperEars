package dev.hyperears.integration

/**
 * Headsets deliberately reserved for platform-native integrations.
 *
 * This policy runs before the Adapter registry, including before the standard Bluetooth fallback.
 * Strong Apple AAP UUID evidence is preferred; the AirPods name marker is a conservative fallback
 * for devices whose SDP UUID cache is not populated when A2DP first connects.
 */
object PlatformReservedHeadsetPolicy {
    fun reserves(identity: EarbudIdentity): Boolean {
        if (identity.nativeSystemEarbud) return true
        val appleName = APPLE_NAME_MARKERS.any(identity.normalizedName::contains)
        val appleService = identity.serviceUuids.any { uuid ->
            AAP_SERVICE_UUIDS.any {
                it.equals(uuid, ignoreCase = true)
            }
        }
        return appleName || appleService
    }

    internal const val AAP_SERVICE_UUID = "74ec2172-0bad-4d01-8f77-997b2be0722a"
    internal val AAP_SERVICE_UUIDS = setOf(AAP_SERVICE_UUID, "2a72e02b-7b99-778f-014d-ad0b7221ec74")
    private val APPLE_NAME_MARKERS = setOf("airpods")
}
