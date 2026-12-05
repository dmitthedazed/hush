package com.occaecat.hush.devices

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultipointTest {
    private val phone = MultipointHost("a", "Phone", connected = true, thisPhone = true)
    private val laptop = MultipointHost("b", "Laptop", connected = true, playing = true)
    private val tablet = MultipointHost("c", "Tablet", connected = false)

    private class Fake(override val multipoint: Multipoint?) : DeviceController {
        override val state: StateFlow<DeviceState> = MutableStateFlow(DeviceState("Buds", Connection.CONNECTED, subtitle = null))
        @Composable override fun Render(modifier: Modifier, connected: Boolean) {}
    }

    private fun capability(s: MultipointState?) = object : Multipoint {
        val dropped = mutableListOf<String>()
        override val state: StateFlow<MultipointState?> = MutableStateFlow(s)
        override fun disconnect(hostId: String) { dropped += hostId }
    }

    @Test
    fun slots() {
        val m = MultipointState(listOf(phone, laptop, tablet), maxConnected = 2)
        assertEquals(2, m.connected.size)
        assertEquals(0, m.freeSlots)
        assertTrue(m.full)
        assertNull("this phone and the playing host are never offered", m.canLetGo)
        val idle = m.copy(hosts = listOf(phone, laptop.copy(playing = false)))
        assertEquals("b", idle.canLetGo?.id)
        assertNull(MultipointState(listOf(phone)).freeSlots)
        assertFalse(MultipointState(listOf(phone)).full)
        assertEquals(2, MultipointState(listOf(phone), maxConnected = 3).freeSlots)
    }

    @Test
    fun featureFollowsTheCapability() {
        assertFalse(Feature.MULTIPOINT in Fake(null).capabilities)
        assertEquals(Source.DEVICE, Fake(capability(null)).capabilities.source(Feature.MULTIPOINT))
    }

    @Test
    fun contractCatchesBrokenLists() {
        assertEquals(emptyList<String>(), Contract.check(MultipointState(listOf(phone, laptop, tablet), maxConnected = 2)))
        fun problems(m: MultipointState) = Contract.check(m).joinToString()
        assertTrue("twice" in problems(MultipointState(listOf(phone, phone.copy(thisPhone = false)))))
        assertTrue("no name" in problems(MultipointState(listOf(tablet.copy(name = " ")))))
        assertTrue("not connected" in problems(MultipointState(listOf(tablet.copy(playing = true)))))
        assertTrue("only 1 fit" in problems(MultipointState(listOf(phone, laptop), maxConnected = 1)))
        assertTrue("more than one host is playing" in problems(MultipointState(listOf(laptop, laptop.copy(id = "z")))))
        // A controller's live list is checked with the rest of it.
        val broken = Fake(capability(MultipointState(listOf(phone, laptop), maxConnected = 1)))
        assertTrue(Contract.check(broken).any { "only 1 fit" in it })
    }
}
