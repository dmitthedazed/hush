@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.ui.R as Res
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** One line of an authenticity check: passed (true), failed (false) or couldn't be read (null). */
data class AuthItem(val title: String, val detail: String, val passed: Boolean?)

/** How the device came out: every check passed, nothing failed but some weren't read, or something failed. */
enum class AuthVerdict { GENUINE, LIKELY, SUSPICIOUS }

/**
 * A device's authenticity check as every brand reports it: the verdict in a few words, a sentence on it, the
 * individual checks and a footnote on what the check can and can't prove. [actions] sit under the verdict
 * (e.g. "Allow USB access").
 */
class AuthCheck(
    val verdict: AuthVerdict,
    val title: String,
    val body: String,
    val items: List<AuthItem>,
    val footnote: String,
    val actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val passed: Int get() = items.count { it.passed == true }

    val icon: ImageVector get() = when (verdict) {
        AuthVerdict.GENUINE -> Icons.Outlined.VerifiedUser
        AuthVerdict.LIKELY -> Icons.Outlined.GppGood
        AuthVerdict.SUSPICIOUS -> Icons.Outlined.GppMaybe
    }
}

/**
 * The check in full, as a sheet: the verdict card, every check behind it and the footnote. The Device tab shows only
 * a row for it (in About), so a result nobody has to act on doesn't take a screen of the tab.
 */
@Composable
fun AuthenticitySheet(check: AuthCheck, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val good = check.verdict != AuthVerdict.SUSPICIOUS
    val onContainer = if (good) colors.onPrimaryContainer else colors.onErrorContainer
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.m).padding(bottom = Space.l).navigationBarsPadding()) {
            Text(
                stringResource(Res.string.authenticity), style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(start = Space.s, bottom = Space.m).semantics { heading() },
            )
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                    .background(if (good) colors.primaryContainer else colors.errorContainer).padding(Space.m),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShapeBadge(check.icon, size = 56.dp, polygon = if (good) MaterialShapes.Cookie9Sided else MaterialShapes.Burst,
                        container = if (good) colors.primary else colors.error, content = if (good) colors.onPrimary else colors.onError)
                    Spacer(Modifier.width(Space.m))
                    Column(Modifier.weight(1f)) {
                        Text(check.title, style = MaterialTheme.typography.titleLargeEmphasized, color = onContainer)
                        Text(stringResource(Res.string.of_checks_passed, check.passed, check.items.size),
                            style = MaterialTheme.typography.bodyMedium, color = onContainer)
                    }
                }
                Spacer(Modifier.height(Space.s))
                Text(check.body, style = MaterialTheme.typography.bodyMedium, color = onContainer)
                check.actions?.let { Row(Modifier.padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s), content = it) }
            }
            Spacer(Modifier.height(Space.m))
            SegmentedGroup {
                check.items.forEachIndexed { i, item ->
                    InfoRow(i, check.items.size, when (item.passed) {
                        true -> Icons.Outlined.CheckCircle
                        false -> Icons.Outlined.Cancel
                        null -> Icons.Outlined.HelpOutline
                    }, item.title, item.detail)
                }
            }
            Note(check.footnote)
        }
    }
}
