package com.occaecat.hush

import android.content.ContextWrapper
import com.occaecat.hush.devices.Connection
import com.occaecat.hush.devices.Contract
import com.occaecat.hush.devices.Device
import com.occaecat.hush.devices.demoCandidate
import com.occaecat.hush.kit.KitController
import com.occaecat.hush.kit.KitModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * Every model of every driver-based brand, opened as a demo: the real driver talks to its fake headset through the
 * kit's controller, and what the shared pages read from the controller keeps the contract. This is what runs of
 * those brands without hardware or a phone.
 */
class KitDemosTest {
    private val kits = Brands.all.filterIsInstance<KitModule>()

    @Test fun everyDriverBrandIsListed() =
        assertEquals(listOf("bose", "huawei", "nothing", "oneplus", "oppo", "realme", "samsung", "sennheiser", "soundcore"), kits.map { it.id }.sorted())

    @Test fun everyDemoConnectsAndKeepsTheContract() = runBlocking {
        val problems = mutableListOf<String>()
        for (module in kits) {
            module.attach(ContextWrapper(null))
            for (model in module.models.filter(module::hasDemo)) {
                val c = demoCandidate(module.id, model)
                val device = Device(c.key, module.id, c.name, c.transport, active = true, modelId = model.id, address = c.address)
                val controller = module.demoController(device) as KitController
                val at = "${module.id}/${model.id}"
                try {
                    withTimeout(5_000) { controller.state.first { it.connection == Connection.CONNECTED && it.batteries.isNotEmpty() } }
                    // The opening reads come back one by one; give the last of them time to land.
                    withTimeout(5_000) { while (controller.noise?.let { it.state.value == null } == true) delay(20) }
                    delay(150)
                } catch (e: Exception) {
                    problems += "$at: never settled (${controller.state.value.connection}, ${controller.state.value.failure})"
                    continue
                } finally {
                    Unit
                }
                Contract.check(controller).forEach { problems += "$at: $it" }
                val noise = controller.noise
                if (noise != null) {
                    // Switch to the last mode and expect the fake headset to report it back.
                    val target = noise.modes.last().id
                    noise.setMode(target)
                    try { withTimeout(5_000) { noise.state.first { it?.active == target } } }
                    catch (e: Exception) { problems += "$at: mode $target never took (${noise.state.value?.active})" }
                    Contract.check(controller).forEach { problems += "$at after a switch: $it" }
                }
                controller.disconnect()
            }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test fun everyModuleHasDemosForEveryModel() = kits.forEach { m ->
        assertTrue(m.id, m.models.all(m::hasDemo))
    }

    companion object {
        @OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.DelicateCoroutinesApi::class)
        private val main = newSingleThreadContext("test-main")

        /** Controllers run on the main thread; a real thread here, so the demos' small delays pass in real time. */
        @OptIn(ExperimentalCoroutinesApi::class)
        @BeforeClass @JvmStatic
        fun mainThread() = Dispatchers.setMain(main)

        @OptIn(ExperimentalCoroutinesApi::class)
        @AfterClass @JvmStatic
        fun done() { Dispatchers.resetMain(); main.close() }
    }
}
