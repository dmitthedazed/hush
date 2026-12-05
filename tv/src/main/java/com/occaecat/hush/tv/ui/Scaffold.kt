package com.occaecat.hush.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HearingDisabled
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.occaecat.hush.devices.DeviceState
import com.occaecat.hush.tv.R

/** Title plus a vertically scrolling list, with the overscan-safe top/bottom margins. */
@Composable
fun SectionScaffold(title: String, content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text(
            title,
            Modifier.padding(top = Tv.TopMargin, start = 4.dp, bottom = Tv.Small),
            style = MaterialTheme.typography.headlineSmall,
        )
        // Entering a section lands on its first item (a fresh restorer falls back to it); coming back from
        // the drawer to the same section restores the last focused row.
        val first = remember { FocusRequester() }
        Box(Modifier.fillMaxSize().focusRestorer(first)) {
            LazyColumn(
                Modifier.fillMaxSize().focusRequester(first),
                // Room for the focus scale so the focused row is never clipped at the edges.
                contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = Tv.TopMargin),
                verticalArrangement = Arrangement.spacedBy(Tv.Small),
                content = content,
            )
        }
    }
}

/** What a section can do about a session that isn't there. */
class SessionActions(val retry: () -> Unit, val choose: () -> Unit)

/** Connecting / failed / reconnecting states shared by every section. Returns true if the section has a session. */
fun LazyListScope.sessionBanner(state: DeviceState, actions: SessionActions): Boolean {
    when (sessionNotice(state)) {
        SessionNotice.NONE -> {}
        SessionNotice.RECONNECTING -> item {
            Banner(
                Icons.Outlined.Sync, stringResource(R.string.reconnecting_title),
                stringResource(R.string.this_takes_a_few_seconds, state.banner ?: stringResource(R.string.connection_lost)),
            )
        }
        SessionNotice.CONNECTING -> item {
            Banner(Icons.Outlined.Sync, stringResource(R.string.connecting_title), stringResource(R.string.opening_the_headphone_channel))
        }
        SessionNotice.DISCONNECTED -> item {
            Column {
                Banner(
                    Icons.Outlined.HearingDisabled, stringResource(R.string.not_connected),
                    state.failure ?: stringResource(R.string.the_headphones_are_not_connected),
                )
                Spacer(Modifier.height(Tv.Gap))
                Row(horizontalArrangement = Arrangement.spacedBy(Tv.Gap)) {
                    Button(onClick = actions.retry) { Text(stringResource(R.string.try_again)) }
                    OutlinedButton(onClick = actions.choose) { Text(stringResource(R.string.choose_headphones)) }
                }
            }
        }
    }
    return state.connected
}

@Composable
private fun Banner(icon: ImageVector, title: String, text: String) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = SurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(Modifier.padding(Tv.RowPadding), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(24.dp))
            Spacer(Modifier.width(Tv.RowPadding))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
