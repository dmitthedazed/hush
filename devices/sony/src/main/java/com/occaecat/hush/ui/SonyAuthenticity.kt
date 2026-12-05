package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.sony.R as Res
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.occaecat.hush.HeadphonesState
import com.occaecat.hush.diag.SonyCheck
import com.occaecat.hush.mdr.v1.FunctionType
import com.occaecat.hush.update.FirmwareCheck

/**
 * Sony's Authenticity section: [SonyCheck] on what the headset reported over MDR, its Bluetooth identity, and what
 * Sony's update server knows about its update service (cached by the firmware check, asked once if not).
 */
@Composable
internal fun sonyAuthenticity(state: HeadphonesState): AuthCheck {
    val context = LocalContext.current
    val category = state.updateInfo[2]
    val service = state.updateInfo[3]
    val server by produceState<SonyCheck.Server>(SonyCheck.Server.NotChecked, category, service, state.modelName, state.firmware) {
        val model = state.modelName
        val fw = state.firmware
        if (category == null || service == null || model == null || fw == null) return@produceState
        value = runCatching { FirmwareCheck.check(context, category, service, model, fw, state.serial) }
            .fold({ SonyCheck.Server.Known(it.models, it.latest) },
                { if (it is FirmwareCheck.NoSuchService) SonyCheck.Server.Unknown else SonyCheck.Server.NotChecked })
    }
    val (name, deviceClass) = bluetoothIdentity(context, state.address)
    val report = SonyCheck.check(SonyCheck.Input(
        model = state.modelName, protocolV2 = state.protocolV2, bluetoothName = name, address = state.address,
        deviceClass = deviceClass, firmware = state.firmware, updates = state.has(FunctionType.FW_UPDATE),
        serial = state.serial, category = category, service = service, color = state.modelColor, server = server,
    ))
    val noun = state.modelName ?: "headphones"
    val (verdict, title, body) = when (report.verdict) {
        SonyCheck.Verdict.GENUINE -> Triple(AuthVerdict.GENUINE, stringResource(Res.string.looks_genuine), stringResource(Res.string.everything_the_report_matches_sony_s, noun))
        SonyCheck.Verdict.LIKELY -> Triple(AuthVerdict.LIKELY, stringResource(Res.string.probably_genuine),
            if (server == SonyCheck.Server.NotChecked && category != null) stringResource(Res.string.nothing_contradicts_it_so_far_sony)
            else stringResource(Res.string.nothing_contradicts_it_so_far_but))
        SonyCheck.Verdict.SUSPICIOUS -> Triple(AuthVerdict.SUSPICIOUS, stringResource(Res.string.might_be_a_fake), stringResource(Res.string.some_of_what_these_headphones_report))
    }
    return AuthCheck(
        verdict, title, body,
        report.items.map { AuthItem(it.title, it.detail, when (it.result) {
            SonyCheck.Result.PASS -> true
            SonyCheck.Result.FAIL -> false
            SonyCheck.Result.UNKNOWN -> null
        }) },
        stringResource(Res.string.this_compares_what_the_headphones_report),
    )
}

/** The name the headset announces (not the phone's alias) and its Bluetooth class. */
@SuppressLint("MissingPermission")
private fun bluetoothIdentity(context: Context, address: String?): Pair<String?, Int?> {
    val device = address?.let { a -> runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.getRemoteDevice(a) }.getOrNull() }
        ?: return null to null
    return runCatching { device.name }.getOrNull() to runCatching { device.bluetoothClass?.deviceClass }.getOrNull()
}
