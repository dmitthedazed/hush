@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.occaecat.hush.apple.earpods

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.apple.R as Res
import com.occaecat.hush.ui.*

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.VerticalSlider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.occaecat.hush.autoeq.AutoEq
import com.occaecat.hush.apple.usb.EarPodsCheck
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.roundToInt

/** Apple's own pages for the EarPods (USB-C), checked 2026-10-19. */
private object AppleLinks {
    const val GUIDE = "https://cdsassets.apple.com/live/6GJYWVAV/user/earpods-usb-c.pdf"
    const val MANUALS = "https://support.apple.com/en-us/docs/iphone/301005"
    const val COVERAGE = "https://checkcoverage.apple.com/"
    const val VERIFYING = "https://support.apple.com/guide/security/verifying-accessories-sec70a4f377d/web"
    const val STORE = "https://www.apple.com/shop/product/myqy3am/a/earpods-usb-c"
    const val WARRANTY = "https://www.apple.com/legal/warranty/"
    const val SOUND = "https://www.apple.com/sound/"
}

// --- Authenticity --------------------------------------------------------------------------------------------------

@Composable
internal fun earPodsAuthenticity(state: EarPods.State): AuthCheck? {
    val report = state.report ?: return null
    val (verdict, title, body) = when (report.verdict) {
        EarPodsCheck.Verdict.GENUINE -> Triple(AuthVerdict.GENUINE, stringResource(Res.string.looks_genuine), stringResource(Res.string.every_check_matches_apple_s_earpods))
        EarPodsCheck.Verdict.LIKELY -> Triple(AuthVerdict.LIKELY, stringResource(Res.string.probably_genuine),
            stringResource(Res.string.nothing_contradicts_it_so_far_allow))
        EarPodsCheck.Verdict.SUSPICIOUS -> Triple(AuthVerdict.SUSPICIOUS, stringResource(Res.string.might_be_a_fake),
            stringResource(Res.string.some_of_what_these_earpods_report))
        EarPodsCheck.Verdict.NOT_EARPODS -> Triple(AuthVerdict.SUSPICIOUS, stringResource(Res.string.not_earpods_usb_c),
            stringResource(Res.string.this_device_doesn_t_identify_itself))
    }
    return AuthCheck(
        verdict, title, body,
        report.items.map { AuthItem(it.title, it.detail, when (it.result) {
            EarPodsCheck.Result.PASS -> true
            EarPodsCheck.Result.FAIL -> false
            EarPodsCheck.Result.UNKNOWN -> null
        }) },
        stringResource(Res.string.this_compares_what_the_earpods_report) +
            stringResource(Res.string.authentication_so_a_perfect_copy_could) +
            stringResource(Res.string.certainty_check_the_serial_number_with),
        actions = if (state.hasAccess) null else ({
            Button(onClick = EarPods::requestAccess) { Text(stringResource(Res.string.allow_usb_access)) }
        }),
    )
}

// --- Details, remote, docs -----------------------------------------------------------------------------------------

@Composable
internal fun Remote() {
    // From Apple's EarPods (USB-C) user guide; Android maps the remote to the same media keys.
    val rows = listOf(
        Triple(Icons.Outlined.PlayArrow, stringResource(Res.string.play_or_pause), stringResource(Res.string.press_the_center_button)),
        Triple(Icons.Outlined.SkipNext, stringResource(Res.string.next_track), stringResource(Res.string.press_twice_press_twice_and_hold)),
        Triple(Icons.Outlined.SkipPrevious, stringResource(Res.string.previous_track), stringResource(Res.string.press_three_times_three_times_and)),
        Triple(Icons.Outlined.Call, stringResource(Res.string.calls), stringResource(Res.string.press_to_answer_or_end_hold)),
        Triple(Icons.Outlined.RecordVoiceOver, stringResource(Res.string.assistant), stringResource(Res.string.press_and_hold)),
    )
    Column(ItemWidth) {
        SectionHeader(stringResource(Res.string.remote))
        SegmentedGroup { rows.forEachIndexed { i, (icon, title, value) -> InfoRow(i, rows.size, icon, title, value) } }
    }
}

@Composable
internal fun AppleDocs(state: EarPods.State) {
    val context = LocalContext.current
    fun open(url: String) = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    data class Doc(val icon: ImageVector, val title: String, val value: String, val url: String, val before: (() -> Unit)? = null)
    val docs = listOf(
        Doc(Icons.Outlined.Description, stringResource(Res.string.user_guide), stringResource(Res.string.pdf_from_apple), AppleLinks.GUIDE),
        Doc(Icons.Outlined.Description, stringResource(Res.string.manuals_and_specs), stringResource(Res.string.apple_support), AppleLinks.MANUALS),
        Doc(Icons.Outlined.Shield, stringResource(Res.string.check_coverage), if (state.serial != null) stringResource(Res.string.copies_the_serial_number) else stringResource(Res.string.needs_the_serial_number),
            AppleLinks.COVERAGE) {
            state.serial?.let {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Serial number", it))
                Toast.makeText(context, "Serial number copied", Toast.LENGTH_SHORT).show()
            }
        },
        Doc(Icons.Outlined.Policy, stringResource(Res.string.how_apple_verifies_accessories), stringResource(Res.string.apple_platform_security), AppleLinks.VERIFYING),
        Doc(Icons.Outlined.Hearing, stringResource(Res.string.hearing_health), stringResource(Res.string.safe_listening_levels), AppleLinks.SOUND),
        Doc(Icons.Outlined.VerifiedUser, stringResource(Res.string.hardware_warranty), stringResource(Res.string.apple_legal), AppleLinks.WARRANTY),
        Doc(Icons.Outlined.ShoppingBag, stringResource(Res.string.apple_store), stringResource(Res.string.earpods_usb_c), AppleLinks.STORE),
    )
    Column(ItemWidth) {
        SectionHeader(stringResource(Res.string.apple))
        SegmentedGroup {
            docs.forEachIndexed { i, d -> ValueRow(i, docs.size, d.icon, d.title, d.value) { d.before?.invoke(); open(d.url) } }
        }
    }
}
