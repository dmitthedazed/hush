package com.occaecat.hush.headset

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How the phone reaches a headset's control channel. */
sealed interface Link {
    /**
     * Bluetooth classic RFCOMM: the service UUIDs to try in order, then fixed [channels] for headsets whose SDP
     * record is missing or wrong.
     */
    data class Rfcomm(val uuids: List<String>, val channels: List<Int> = emptyList()) : Link {
        constructor(uuid: String) : this(listOf(uuid))
    }

    /** Bluetooth LE GATT: writes go to [write], the headset answers with notifications on [notify]. */
    data class Gatt(
        val service: String,
        val write: String,
        val notify: String,
        /** The MTU to ask for; 0 keeps the default 23. */
        val mtu: Int = 0,
        /** Write with response (slower, ordered) instead of without. */
        val acknowledged: Boolean = false,
    ) : Link

    companion object {
        /** The Serial Port Profile, which many headsets use for their vendor channel. */
        const val SPP = "00001101-0000-1000-8000-00805f9b34fb"
    }
}

/**
 * One brand's wire protocol as a state machine over bytes, with no Android and no threads of its own: it says where
 * the control channel is ([link]), what to send when it opens ([start]), takes whatever arrives ([receive]) and turns
 * every user action into frames. What it learns goes into [state].
 *
 * The session that owns a driver calls it from one thread at a time, writes the returned frames in order with
 * [gapMillis] between them, and feeds [receive] the raw bytes as they come (a driver buffers partial frames itself).
 *
 * A setter changes [state] itself when the headset is not known to confirm the change; when it does confirm, the
 * setter only returns the frame and [receive] updates the state from the answer.
 *
 * Drivers never send firmware updates, factory resets or pairing-list changes, even where the protocol has them.
 */
abstract class Driver {
    abstract val link: Link

    protected val live = MutableStateFlow(HeadsetState())
    val state: StateFlow<HeadsetState> get() = live

    /** Milliseconds between two frames, for headsets that drop back-to-back writes. */
    open val gapMillis: Long get() = 40

    /** Seconds between [refresh] calls while connected; 0 = the headset pushes its changes. */
    open val pollSeconds: Int get() = 0

    /** Frames to send as soon as the channel is open. */
    abstract fun start(): List<ByteArray>

    /** Bytes that arrived; returns frames to send back (acknowledgements, the next read of a sequence). */
    abstract fun receive(bytes: ByteArray): List<ByteArray>

    /** Re-read what can change without a push (battery). */
    open fun refresh(): List<ByteArray> = emptyList()

    open fun setNoise(mode: String): List<ByteArray> = emptyList()
    open fun setNoiseLevel(level: Int): List<ByteArray> = emptyList()
    open fun setEqPreset(id: String): List<ByteArray> = emptyList()

    /** The whole editable curve, one level per [Eq.bands] entry, in [Eq.range] units. */
    open fun setEqLevels(levels: List<Int>): List<ByteArray> = emptyList()
    open fun setToggle(id: String, on: Boolean): List<ByteArray> = emptyList()
    open fun setChoice(id: String, value: Int): List<ByteArray> = emptyList()

    protected inline fun update(change: (HeadsetState) -> HeadsetState) { live.value = change(live.value) }

    /** Sets the toggle [id] in the reported controls (null = not known right now); an unknown id is ignored. */
    protected fun toggled(id: String, on: Boolean?) = update { s ->
        s.copy(controls = s.controls.map { if (it is Toggle && it.id == id) it.copy(value = on) else it })
    }

    protected fun chosen(id: String, value: Int?) = update { s ->
        s.copy(controls = s.controls.map { if (it is Choice && it.id == id) it.copy(value = value) else it })
    }
}

/**
 * A headset that is not there: it takes the frames a [Driver] sends and returns what real hardware would answer, so
 * a demo device and the tests run the real driver end to end.
 */
interface FakeHeadset {
    /** What the headset says by itself when the channel opens. */
    fun greeting(): List<ByteArray> = emptyList()

    /** Bytes the driver wrote (whole frames, as written); returns the headset's answers. */
    fun receive(bytes: ByteArray): List<ByteArray>
}

/** Runs [driver] against [fake] until neither has anything left to say; for tests and for seeding a demo. */
fun converse(driver: Driver, fake: FakeHeadset, first: List<ByteArray> = driver.start()) {
    var toHeadset = first
    var toDriver = fake.greeting()
    var rounds = 0
    while (toHeadset.isNotEmpty() || toDriver.isNotEmpty()) {
        check(rounds++ < 500) { "driver and fake headset never stop talking" }
        val answers = toHeadset.flatMap(fake::receive)
        val replies = toDriver.flatMap(driver::receive)
        toDriver = answers
        toHeadset = replies
    }
}
