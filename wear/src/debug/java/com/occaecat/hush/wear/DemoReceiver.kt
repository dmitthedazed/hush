package com.occaecat.hush.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.occaecat.hush.Phase
import com.occaecat.hush.link.HushLink
import com.occaecat.hush.link.NoiseMode
import com.occaecat.hush.link.Snapshot
import com.occaecat.hush.wear.hub.HushHub

/** Debug builds: fakes a connected headset (relayed by a phone) so the UI, tiles and complications can be checked on an emulator. */
class DemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val hub = HushHub.get(context)
        if (intent.getStringExtra("demo") == "off") return hub.setDemo(null)
        hub.setDemo(
            Snapshot(
                phase = Phase.CONNECTED,
                name = "WH-1000XM4",
                battery = intent.getIntExtra("battery", 80),
                mode = runCatching { NoiseMode.valueOf(intent.getStringExtra("mode") ?: "") }
                    .getOrDefault(NoiseMode.NOISE_CANCELLING),
                ambientLevel = 14,
                voiceFocus = false,
                toggles = listOf(Snapshot.Toggle(HushLink.TOGGLE_SPEAK_TO_CHAT, "Speak-to-Chat", false), Snapshot.Toggle(HushLink.TOGGLE_UPSCALING, "DSEE Extreme", true)),
                eqPreset = "bass",
                eqPresets = listOf("off" to "Off", "bright" to "Bright", "mellow" to "Mellow", "vocal" to "Vocal", "bass" to "Bass Boost", "custom" to "Custom")
                    .map { (id, name) -> Snapshot.Preset(id, name) },
                hasAddress = true,
            )
        )
    }
}
