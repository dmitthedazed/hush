package com.occaecat.hush.sim

import com.occaecat.hush.HeadphonesController
import com.occaecat.hush.HeadphonesState
import com.occaecat.hush.Phase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.Executors

/** Giving the control channel away, and when the session deserves a foreground service. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReleaseTest {
    private val main = Executors.newSingleThreadExecutor { Thread(it, "sim-main").apply { isDaemon = true } }
    private lateinit var controller: HeadphonesController

    @Before
    fun setUp() {
        Dispatchers.setMain(main.asCoroutineDispatcher())
        controller = HeadphonesController(FakeApp())
    }

    @After
    fun tearDown() {
        controller.disconnect()
        Dispatchers.resetMain()
        main.shutdownNow()
    }

    @Test
    fun releaseClosesTheChannelAndStaysAway() {
        val sim = SimHeadset(Profiles.xm4())
        controller.start("00:00:5E:00:53:00", "Sim", sim)
        assertNotNull(runBlocking { withTimeoutOrNull(10_000) { controller.state.first { it.phase == Phase.CONNECTED && it.modelName != null } } })
        assertFalse(controller.released)
        controller.release()
        assertTrue(controller.released)
        assertEquals(Phase.IDLE, controller.state.value.phase)
        // The saved headset is kept: opening Hush again connects to it.
        assertEquals("00:00:5E:00:53:00", controller.state.value.address)
        // Nothing reopened the channel behind the user's back.
        Thread.sleep(300)
        assertEquals(1, sim.opens)
        assertEquals(Phase.IDLE, controller.state.value.phase)
    }

    @Test
    fun foregroundOnlyWhileThereIsSomethingToHold() {
        fun needs(phase: Phase, elsewhere: String? = null) = HeadphonesState(phase = phase, elsewhere = elsewhere).needsForeground
        assertTrue(needs(Phase.CONNECTING))
        assertTrue(needs(Phase.CONNECTED))
        assertTrue(needs(Phase.RECONNECTING))
        assertFalse(needs(Phase.IDLE))
        // Switched off or out of range: the next Bluetooth connection wakes the app, no service needed until then.
        assertFalse(needs(Phase.FAILED))
        // Stepped back for a laptop: stay alive to take the controls when music starts here.
        assertTrue(needs(Phase.FAILED, elsewhere = "Laptop"))
    }
}
