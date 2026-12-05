package com.occaecat.hush.wear

import com.occaecat.hush.Phase
import com.occaecat.hush.link.Command
import com.occaecat.hush.link.NoiseMode
import com.occaecat.hush.link.Snapshot
import com.occaecat.hush.wear.hub.Route
import com.occaecat.hush.wear.hub.RoutePref
import com.occaecat.hush.wear.hub.chooseRoute
import com.occaecat.hush.wear.hub.connectFallsBackToWatch
import com.occaecat.hush.wear.hub.live
import com.occaecat.hush.wear.hub.nextMode
import com.occaecat.hush.wear.hub.optimistic
import com.occaecat.hush.wear.hub.phoneView
import com.occaecat.hush.wear.hub.watchMayReconnect
import com.occaecat.hush.wear.tile.modeClickId
import com.occaecat.hush.wear.tile.tileCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingTest {
    @Test fun theUsersChoiceIsFinal() {
        for (live in listOf(true, false)) for (phone in listOf(true, false)) for (own in listOf(true, false)) {
            assertEquals(Route.WATCH, chooseRoute(RoutePref.WATCH, live, phone, own))
            assertEquals(Route.PHONE, chooseRoute(RoutePref.PHONE, live, phone, own))
        }
    }

    @Test fun autoPrefersALiveWatchSessionThenThePhoneThenTheWatchsOwnPair() {
        assertEquals(Route.WATCH, chooseRoute(RoutePref.AUTO, watchLive = true, phoneReachable = true, watchHasHeadset = true))
        assertEquals(Route.PHONE, chooseRoute(RoutePref.AUTO, watchLive = false, phoneReachable = true, watchHasHeadset = true))
        assertEquals(Route.WATCH, chooseRoute(RoutePref.AUTO, watchLive = false, phoneReachable = false, watchHasHeadset = true))
        assertEquals(Route.PHONE, chooseRoute(RoutePref.AUTO, watchLive = false, phoneReachable = false, watchHasHeadset = false))
    }

    @Test fun aSessionIsLiveWhileItIsUpOrComingUp() {
        assertEquals(
            listOf(Phase.CONNECTING, Phase.CONNECTED, Phase.RECONNECTING),
            Phase.entries.filter { Snapshot(phase = it).live },
        )
    }

    @Test fun anUnreachablePhoneKeepsOnlyTheName() {
        val last = Snapshot(phase = Phase.CONNECTED, name = "Buds", battery = 70, hasAddress = true)
        assertEquals(last, phoneView(reachable = true, last = last))
        assertEquals(Snapshot(), phoneView(reachable = true, last = null))
        assertEquals(Snapshot(name = "Buds", hasAddress = true), phoneView(reachable = false, last = last))
        assertEquals(Snapshot(), phoneView(reachable = false, last = null))
    }

    @Test fun theWatchNeverReconnectsBehindAPhoneInCharge() {
        assertTrue(watchMayReconnect(RoutePref.WATCH, phoneReachable = true))
        assertTrue(watchMayReconnect(RoutePref.AUTO, phoneReachable = false))
        assertFalse(watchMayReconnect(RoutePref.AUTO, phoneReachable = true))
        assertFalse(watchMayReconnect(RoutePref.PHONE, phoneReachable = false))
    }

    @Test fun onlyAnAutoConnectWithThePhoneAwayFallsBackToTheWatch() {
        assertTrue(connectFallsBackToWatch(RoutePref.AUTO, phoneReachable = false, watchHasHeadset = true, command = Command.Connect))
        assertFalse(connectFallsBackToWatch(RoutePref.AUTO, phoneReachable = true, watchHasHeadset = true, command = Command.Connect))
        assertFalse(connectFallsBackToWatch(RoutePref.PHONE, phoneReachable = false, watchHasHeadset = true, command = Command.Connect))
        assertFalse(connectFallsBackToWatch(RoutePref.AUTO, phoneReachable = false, watchHasHeadset = false, command = Command.Connect))
        assertFalse(connectFallsBackToWatch(RoutePref.AUTO, phoneReachable = false, watchHasHeadset = true, command = Command.CycleNoise))
    }

    @Test fun tapsAreAnsweredBeforeThePhoneDoes() {
        val s = Snapshot(
            phase = Phase.CONNECTED, mode = NoiseMode.NOISE_CANCELLING, ambientLevel = 4, voiceFocus = false,
            toggles = listOf(Snapshot.Toggle("a", "A", false), Snapshot.Toggle("b", "B", false)), eqPreset = "1",
        )
        assertEquals(NoiseMode.OFF, s.optimistic(Command.SetMode(NoiseMode.OFF)).mode)
        s.optimistic(Command.SetAmbientLevel(9)).let { assertEquals(NoiseMode.AMBIENT to 9, it.mode to it.ambientLevel) }
        assertEquals(true, s.optimistic(Command.SetVoiceFocus(true)).voiceFocus)
        assertEquals(listOf(false, true), s.optimistic(Command.SetToggle("b", true)).toggles.map { it.on })
        assertEquals("7", s.optimistic(Command.SetEqPreset("7")).eqPreset)
        assertEquals(NoiseMode.AMBIENT, s.optimistic(Command.CycleNoise).mode)
        assertEquals(Phase.IDLE, s.optimistic(Command.Disconnect).phase)
        assertEquals(s, s.optimistic(Command.Connect))
        assertEquals(Phase.CONNECTING, Snapshot().optimistic(Command.Connect).phase)
        assertEquals(s, s.optimistic(Command.Refresh))
    }

    @Test fun cyclingFollowsTheDevicesOwnModes() {
        val two = listOf(NoiseMode.NOISE_CANCELLING, NoiseMode.OFF)
        assertEquals(NoiseMode.OFF, nextMode(two, NoiseMode.NOISE_CANCELLING))
        assertEquals(NoiseMode.NOISE_CANCELLING, nextMode(two, NoiseMode.OFF))
        // A mode the device doesn't list (or none yet) starts from its first.
        assertEquals(NoiseMode.NOISE_CANCELLING, nextMode(two, NoiseMode.AMBIENT))
        assertEquals(NoiseMode.NOISE_CANCELLING, nextMode(two, null))
        assertEquals(NoiseMode.AMBIENT, nextMode(emptyList(), NoiseMode.AMBIENT))
    }

    @Test fun tileButtonsNameTheirCommand() {
        assertEquals(Command.Connect, tileCommand("connect"))
        for (m in NoiseMode.entries) assertEquals(Command.SetMode(m), tileCommand(modeClickId(m)))
        assertNull(tileCommand(""))
        assertNull(tileCommand("mode:LOUD"))
        assertNull(tileCommand("something else"))
    }
}
