package dev.hyperears.presentation

import android.os.IBinder
import dev.hyperears.bridge.DeviceStateRegistry
import dev.hyperears.integration.BatteryFeatureState
import dev.hyperears.integration.BatteryReading
import dev.hyperears.integration.BatterySource
import dev.hyperears.integration.DeviceLifecycle
import dev.hyperears.integration.EarbudBattery
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.StandardEarbudAdapter
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.integration.withFeature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.lang.reflect.Proxy

class NativeWindowRequestTest {
    @Test
    fun windowKindsShareAuthorityButCannotReuseEachOthersTickets() {
        val initial = request(70).copy(kind = NativeWindowKind.LEGACY_XIAOMI)
        val newest = request(80, revision = 2).copy(kind = NativeWindowKind.LEGACY_XIAOMI)
        val accepted = requireNotNull(initial.forBinding(newest, producer))
        assertEquals(NativeWindowKind.LEGACY_XIAOMI, accepted.kind)
        assertEquals(2L, accepted.state.revision)
        assertNull(initial.forBinding(newest.copy(kind = NativeWindowKind.AIRPODS), producer))
        assertNull(initial.forBinding(newest.copy(metadata = metadata.copy(admission = NativeAdmission.SYSTEM)), producer))
        assertNull(initial.forBinding(newest.copy(producer = binder()), producer))
    }
    private val producer = binder()
    private val metadata =
        NativePresentationMetadata(
            HeadsetConnection("connection-1", 100),
            NativeAdmission.HYPEREARS,
        )

    private fun request(
        percent: Int?,
        revision: Long = 1,
    ) = NativeWindowRequest(
        id = "window-1",
        state =
            EarbudState(
                adapter = StandardEarbudAdapter().snapshot(),
                address = "02:00:00:00:00:01",
                revision = revision,
                lifecycle = DeviceLifecycle(systemProfile = SystemProfileState.CONNECTED),
            ).withFeature(BatteryFeatureState(EarbudBattery.fromAggregate(percent))),
        session = "session-1",
        metadata = metadata,
        producer = producer,
    )

    @Test
    fun batteryAcceptedAfterLaunchIsUsedBeforeTheFirstHostRead() {
        val launched = request(null)
        val accepted = request(100, revision = 2)

        val bound = requireNotNull(launched.forBinding(accepted, producer))

        assertEquals(100, requireNotNull(NativeHeadsetProjection.from(bound.state)).left.percent)
        assertEquals("100", requireNotNull(NativeHeadsetProjection.from(bound.state)).airPodsStateArray()[0])
        assertEquals(2L, bound.state.revision)
        assertEquals("window-1", bound.id)
    }

    @Test
    fun missingConsumerSnapshotRetainsTheValidatedLaunchRequest() {
        for (percent in listOf(null, 0, 100)) {
            val launched = request(percent)
            assertSame(launched, launched.forBinding(null, null))
            assertSame(launched, launched.forBinding(null, producer))
        }
    }

    @Test
    fun knownLifecycleWithoutAnEligibleRecordCannotReopenTheLaunchSnapshot() {
        val launched = request(100)
        val registry = DeviceStateRegistry()
        registry.accept(launched.state, launched.session)
        registry.accept(launched.state.copy(revision = 2, lifecycle = DeviceLifecycle()), launched.session)

        assertNull(registry.state(launched.state.address!!))
        assertNull(
            launched.forBinding(
                launched.copy(state = registry.knownState(launched.state.address!!)!!),
                producer,
            ),
        )
    }

    @Test
    fun nativeOwnershipWithoutAnEligibleRecordCannotFallBackToTheLaunchSnapshot() {
        val launched = request(100)
        val system = launched.copy(metadata = metadata.copy(admission = NativeAdmission.SYSTEM))
        assertNull(launched.forBinding(system, producer))
    }

    @Test
    fun producerReplacementRejectsAnOldTicketEvenWithoutACachedAddress() {
        val launched = request(100)
        val replacement = binder()
        assertNull(launched.forBinding(null, replacement))
        assertNull(launched.forBinding(launched, replacement))
    }

    @Test
    fun ineligibleLaunchRequestsAreNeverUsedAsFallbacks() {
        val launched = request(100)
        val invalid =
            listOf(
                launched.copy(state = launched.state.copy(lifecycle = DeviceLifecycle())),
                launched.copy(metadata = metadata.copy(admission = NativeAdmission.SYSTEM)),
                launched.copy(metadata = metadata.copy(admission = NativeAdmission.UNKNOWN)),
            )
        for (ticket in invalid) {
            assertNull(ticket.forBinding(null, producer))
        }
    }

    @Test
    fun currentIdentityAndOwnershipChangesRejectBindingAndLiveUpdates() {
        val launched = request(100)
        for (revision in listOf(1L, 2L)) {
            val next = request(0, revision)
            val invalid =
                listOf(
                    next.copy(session = "session-2"),
                    next.copy(producer = binder()),
                    next.copy(state = next.state.copy(address = "02:00:00:00:00:02")),
                    next.copy(metadata = metadata.copy(connection = HeadsetConnection("connection-2", 100))),
                    next.copy(metadata = metadata.copy(connection = HeadsetConnection("connection-1", 200))),
                    next.copy(metadata = metadata.copy(admission = NativeAdmission.SYSTEM)),
                    next.copy(metadata = metadata.copy(admission = NativeAdmission.UNKNOWN)),
                    next.copy(state = next.state.copy(lifecycle = DeviceLifecycle())),
                )
            for (candidate in invalid) {
                assertNull(launched.forBinding(candidate, producer))
                assertNull(
                    launched.updated(
                        candidate.state,
                        candidate.session,
                        candidate.metadata,
                        candidate.producer,
                    ),
                )
            }
        }
    }

    @Test
    fun olderOrEqualRevisionsCannotRollBackAWindowBeforeOrAfterBinding() {
        val latest = request(100, revision = 3)
        for (revision in listOf(1L, 3L)) {
            val old = request(null, revision)
            assertSame(latest, latest.forBinding(old, producer))
            assertSame(latest, latest.updated(old.state, old.session, old.metadata, old.producer))
        }
    }

    @Test
    fun olderUnknownAdmissionCannotRejectANewerAuthorizedLaunch() {
        val launched = request(100, revision = 3)
        val older = request(null, revision = 2).copy(
            metadata = metadata.copy(admission = NativeAdmission.UNKNOWN),
        )
        assertSame(launched, launched.forBinding(older, producer))
        assertSame(launched, launched.updated(older.state, older.session, older.metadata, producer))
    }

    @Test
    fun olderClosedLifecycleCannotBlockANewerReconnectTicket() {
        val closed = request(null, revision = 2).let {
            it.copy(state = it.state.copy(lifecycle = DeviceLifecycle()))
        }
        val reconnected = request(80, revision = 3).copy(
            session = "session-2",
            metadata = metadata.copy(connection = HeadsetConnection("connection-2", 200)),
        )
        assertSame(reconnected, reconnected.forBinding(closed, producer))
        assertNull(closed.forBinding(reconnected, producer))
        assertNull(request(80).forBinding(reconnected, producer))
    }

    @Test
    fun systemOwnershipOfTheSameConnectionRejectsEvenAnOlderSnapshot() {
        val launched = request(100, revision = 3)
        val system = request(null, revision = 2).copy(
            metadata = metadata.copy(admission = NativeAdmission.SYSTEM),
        )
        assertNull(launched.forBinding(system, producer))
        assertNull(launched.updated(system.state, system.session, system.metadata, producer))
    }

    @Test
    fun updatesBeforeAndAfterTheFirstHostReadUseTheSameMonotonicSnapshot() {
        val launched = request(null)
        val accepted = request(100, revision = 2)
        val bound = requireNotNull(launched.forBinding(accepted, producer))
        val beforeCallback = request(0, revision = 3)
        val readable =
            requireNotNull(
                bound.updated(
                    beforeCallback.state,
                    beforeCallback.session,
                    beforeCallback.metadata,
                    beforeCallback.producer,
                ),
            )
        assertEquals("0", readable.airPodsStateArray()[0])

        val afterDisplay = request(75, revision = 4)
        val displayed =
            requireNotNull(
                readable.updated(
                    afterDisplay.state,
                    afterDisplay.session,
                    afterDisplay.metadata,
                    afterDisplay.producer,
                ),
            )
        assertEquals("75", displayed.airPodsStateArray()[0])
        assertSame(
            displayed,
            displayed.updated(
                accepted.state,
                accepted.session,
                accepted.metadata,
                accepted.producer,
            ),
        )
    }

    @Test
    fun consumerAdmissionRejectsOutOfOrderAndRetiredSessionSnapshots() {
        val registry = DeviceStateRegistry()
        val launched = request(null)
        registry.accept(launched.state, launched.session)
        val latest = request(100, revision = 3)
        registry.accept(latest.state, latest.session)
        assertNull(registry.accept(request(0, revision = 2).state, launched.session))
        val bound =
            requireNotNull(
                launched.forBinding(
                    latest.copy(state = registry.state(launched.state.address!!)!!),
                    producer,
                ),
            )
        assertEquals("100", bound.airPodsStateArray()[0])

        val reconnected =
            request(0, revision = 4).copy(
                session = "session-2",
                metadata = metadata.copy(connection = HeadsetConnection("connection-2", 200)),
            )
        registry.accept(reconnected.state, reconnected.session)
        assertNull(registry.accept(request(100, revision = 10).state, launched.session))
        assertNull(bound.forBinding(reconnected, producer))
    }

    @Test
    fun systemAggregate100ZeroAndUnknownRemainSingleBatteryForStandardAdapter() {
        for ((percent, expected) in listOf(100 to "100", 0 to "0", null to "-")) {
            val launched = request(null)
            val latest = request(percent, revision = 2)
            val bound = requireNotNull(launched.forBinding(latest, producer))
            assertEquals(listOf(expected, "-", "-"), bound.airPodsStateArray().take(3))
            assertEquals(listOf("false", "false", "false"), bound.airPodsStateArray().slice(5..7))
            assertEquals(percent != null, requireNotNull(NativeHeadsetProjection.from(bound.state)).canShowConnectionHint)
        }
    }

    @Test
    fun componentUpdatesPreserveIndependentZeroUnknownAndChargingReadings() {
        val launched =
            request(null).let {
                it.copy(
                    state =
                        it.state.copy(
                            adapter =
                                it.state.adapter!!.copy(batterySource = BatterySource.PRIVATE_PROTOCOL),
                        ),
                )
            }
        val battery =
            EarbudBattery(
                left = BatteryReading(0, true),
                right = BatteryReading(100, false),
                case = BatteryReading(null, false),
            )
        val latest =
            launched.copy(
                state =
                    launched.state
                        .copy(revision = 2)
                        .withFeature(BatteryFeatureState(battery)),
                id = "another-ticket",
            )
        val bound = requireNotNull(launched.forBinding(latest, producer))
        assertEquals("window-1", bound.id)
        assertEquals(
            listOf("0", "100", "-", "false", "false", "true", "false", "false"),
            bound.airPodsStateArray().take(8),
        )
        assertEquals(battery, bound.state.battery)

        val caseKnown =
            bound.state
                .copy(revision = 3)
                .withFeature(BatteryFeatureState(battery.copy(case = BatteryReading(0, true))))
        val updated = requireNotNull(bound.updated(caseKnown, bound.session, bound.metadata, producer))
        assertEquals(
            listOf("0", "100", "0", "false", "false", "true", "false", "true"),
            updated.airPodsStateArray().take(8),
        )
    }

    @Test
    fun nativeWindowProjectionPreservesSimultaneousChargingForBothEarsAndCase() {
        val launched = request(null).let {
            it.copy(
                state = it.state.copy(
                    adapter = it.state.adapter!!.copy(batterySource = BatterySource.PRIVATE_PROTOCOL),
                ),
            )
        }
        val battery = EarbudBattery(
            left = BatteryReading(80, charging = true),
            right = BatteryReading(70, charging = true),
            case = BatteryReading(90, charging = true),
        )
        val latest = launched.copy(
            state = launched.state.copy(revision = 2)
                .withFeature(BatteryFeatureState(battery)),
        )
        val projection = requireNotNull(NativeHeadsetProjection.from(
            requireNotNull(launched.forBinding(latest, producer)).state,
        ))

        assertEquals(listOf("80", "70", "90", "false", "false", "true", "true", "true"),
            projection.airPodsStateArray().take(8))
        assertEquals(7, projection.chargingMask())
    }

    @Test
    fun aggregateAndComponentReportsRetainOneWindowAndNeverDuplicateAggregateValues() {
        val launched = request(100)
        val components = launched.copy(state = launched.state.copy(
            adapter = launched.state.adapter!!.copy(batterySource = BatterySource.PRIVATE_PROTOCOL),
            revision = 2,
        ).withFeature(BatteryFeatureState(EarbudBattery(
            left = BatteryReading(92, true), right = BatteryReading(89, false),
            case = BatteryReading(72, true),
        ))))
        // Both the before-bind race and the already-visible path must use the same accepted data.
        val bound = requireNotNull(launched.forBinding(components, producer))
        val updated = requireNotNull(launched.updated(components.state, launched.session, metadata, producer))
        for (window in listOf(bound, updated)) {
            assertEquals(launched.id, window.id)
            assertEquals(listOf("92", "89", "72"), window.airPodsStateArray().take(3))
            assertEquals(false, requireNotNull(NativeHeadsetProjection.from(window.state)).singleBattery)
        }
        val fallback = request(80, revision = 3)
        val restored = requireNotNull(updated.updated(fallback.state, launched.session, metadata, producer))
        assertEquals(launched.id, restored.id)
        assertEquals(listOf("80", "-", "-"), restored.airPodsStateArray().take(3))
    }

    private fun NativeWindowRequest.airPodsStateArray() = requireNotNull(NativeHeadsetProjection.from(state)).airPodsStateArray()

    private fun binder(): IBinder =
        Proxy.newProxyInstance(
            IBinder::class.java.classLoader,
            arrayOf(IBinder::class.java),
        ) { instance, method, args ->
            when (method.name) {
                "equals" -> instance === args?.get(0)
                "hashCode" -> System.identityHashCode(instance)
                "isBinderAlive" -> true
                "toString" -> "TestProducer"
                else -> error("Unexpected Binder operation: ${method.name}")
            }
        } as IBinder
}
