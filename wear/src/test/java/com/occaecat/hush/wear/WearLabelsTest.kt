package com.occaecat.hush.wear

import com.occaecat.hush.Phase
import com.occaecat.hush.link.NoiseMode
import com.occaecat.hush.link.Snapshot
import com.occaecat.hush.wear.hub.Label
import com.occaecat.hush.wear.hub.Route
import com.occaecat.hush.wear.hub.RoutePref
import com.occaecat.hush.wear.hub.WearLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearLabelsTest {
    private fun res(id: Int, vararg args: Any) = Label.Res(id, *args)

    @Test fun aConnectedHeadsetShowsItsBatteryAndWhoDrivesIt() {
        val s = Snapshot(phase = Phase.CONNECTED, battery = 80)
        assertEquals(
            res(R.string.joined, res(R.string.battery_percent, 80), res(R.string.via_phone)),
            WearLabels.status(s, Route.PHONE, phoneReachable = true),
        )
        assertEquals(
            res(R.string.joined, res(R.string.battery_percent_charging, 80), res(R.string.on_watch)),
            WearLabels.status(s.copy(charging = true), Route.WATCH, phoneReachable = false),
        )
        assertEquals(res(R.string.on_watch), WearLabels.status(s.copy(battery = null), Route.WATCH, phoneReachable = false))
    }

    @Test fun otherPhasesSayWhatIsGoingOn() {
        fun status(phase: Phase, route: Route = Route.PHONE, reachable: Boolean = true, reason: String? = null) =
            WearLabels.status(Snapshot(phase = phase, reconnectReason = reason), route, reachable)
        assertEquals(res(R.string.connecting), status(Phase.CONNECTING))
        assertEquals(res(R.string.reconnecting), status(Phase.RECONNECTING))
        assertEquals(Label.Plain("Switching codec"), status(Phase.RECONNECTING, reason = "Switching codec"))
        assertEquals(res(R.string.couldn_t_connect), status(Phase.FAILED))
        assertEquals(res(R.string.disconnected), status(Phase.IDLE))
        assertEquals(res(R.string.phone_not_reachable), status(Phase.IDLE, reachable = false))
        assertEquals(res(R.string.disconnected), status(Phase.IDLE, Route.WATCH, reachable = false))
    }

    @Test fun onlyAConnectedHeadsetsBatteryIsShown() {
        assertEquals(40, WearLabels.shownBattery(Snapshot(phase = Phase.CONNECTED, battery = 40)))
        assertNull(WearLabels.shownBattery(Snapshot(phase = Phase.IDLE, battery = 40)))
        assertNull(WearLabels.shownBattery(Snapshot(phase = Phase.CONNECTED)))
        assertTrue(WearLabels.isLow(15))
        assertFalse(WearLabels.isLow(16))
    }

    @Test fun theOngoingActivityAddsTheModeWhileConnected() {
        val s = Snapshot(phase = Phase.CONNECTED, mode = NoiseMode.AMBIENT)
        assertEquals(res(R.string.joined, res(R.string.on_watch), res(R.string.mode_short_ambient)), WearLabels.session(s))
        assertEquals(res(R.string.connecting), WearLabels.session(s.copy(phase = Phase.CONNECTING)))
        assertEquals(res(R.string.on_watch), WearLabels.session(s.copy(mode = null)))
    }

    @Test fun namesModesAndRoutes() {
        assertEquals(Label.Plain("Buds"), WearLabels.name(Snapshot(name = "Buds")))
        assertEquals(res(R.string.headphones), WearLabels.name(Snapshot()))
        assertEquals(Label.Plain(WearLabels.NONE), WearLabels.mode(null))
        assertEquals(res(R.string.noise_cancelling), WearLabels.mode(NoiseMode.NOISE_CANCELLING))
        assertEquals(R.drawable.ic_w_disconnected, WearLabels.modeIcon(null))
        assertEquals(
            res(R.string.joined, res(R.string.route_auto), res(R.string.via_phone)),
            WearLabels.routeSummary(RoutePref.AUTO, Route.PHONE),
        )
        assertEquals(
            res(R.string.joined, res(R.string.route_watch_only), res(R.string.on_watch)),
            WearLabels.routeSummary(RoutePref.WATCH, Route.WATCH),
        )
    }
}
