package com.occaecat.hush.sony

import com.occaecat.hush.HeadphonesState
import com.occaecat.hush.devices.Contract
import com.occaecat.hush.mdr.GeneralSetting
import com.occaecat.hush.mdr.PeerDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The headset's source list mapped onto the brand-agnostic Multipoint capability. */
class SonyMultipointTest {
    private val phone = PeerDevice("00:00:5E:00:53:01", "Pixel", 1)
    private val laptop = PeerDevice("00:00:5E:00:53:02", "Laptop", 2)
    private val tablet = PeerDevice("00:00:5E:00:53:03", "", 0)
    private val multipoint = mapOf(1 to GeneralSetting(1, "MULTIPOINT_SETTING", true))

    private fun state(on: Boolean?, vararg peers: PeerDevice, playing: Int = 0, limits: Pair<Int, Int>? = null) = HeadphonesState(
        peers = peers.toList(), peerPlayback = playing, peerLimits = limits, phoneName = "Pixel",
        generalSettings = multipoint, generalValues = if (on == null) emptyMap() else mapOf(1 to on),
    )

    @Test
    fun noListMeansNoCapabilityState() = assertNull(sonyHosts(HeadphonesState()))

    @Test
    fun twoHostsOneOfThemThisPhone() {
        val m = sonyHosts(state(true, phone, laptop, tablet, playing = 2, limits = 8 to 2))!!
        assertEquals(emptyList<String>(), Contract.check(m))
        assertEquals(listOf("Pixel", "Laptop"), m.connected.map { it.name })
        assertTrue(m.hosts[0].thisPhone)
        assertFalse(m.hosts[1].thisPhone)
        assertTrue("the laptop plays", m.hosts[1].playing)
        assertEquals("a nameless source shows its address", "00:00:5E:00:53:03", m.hosts[2].name)
        assertEquals(2, m.maxConnected)
        assertEquals(8, m.maxPaired)
        assertTrue(m.full)
        assertNull("the only other host is playing: nobody to ask to let go", m.canLetGo)
    }

    @Test
    fun anIdleOtherHostCanLetGo() {
        val m = sonyHosts(state(true, phone, laptop, playing = 1, limits = 8 to 2))!!
        assertEquals("Laptop", m.canLetGo?.name)
    }

    @Test
    fun multipointOffFitsOne() {
        val m = sonyHosts(state(false, phone, tablet, limits = 8 to 2))!!
        assertEquals(1, m.maxConnected)
        assertEquals(0, m.freeSlots)
        assertTrue(m.note!!.contains("one connection"))
    }

    @Test
    fun unknownLimitsStayUnknownAndNeverContradictTheList() {
        assertNull(sonyHosts(state(null, phone))!!.maxConnected)
        assertEquals(2, sonyHosts(state(true, phone, laptop))!!.maxConnected)
        // Mid-change the headset may still list two while the switch already reads off.
        val m = sonyHosts(state(false, phone, laptop))!!
        assertEquals(2, m.maxConnected)
        assertEquals(emptyList<String>(), Contract.check(m))
    }
}
