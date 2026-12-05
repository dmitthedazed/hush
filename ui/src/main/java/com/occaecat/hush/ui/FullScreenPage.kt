@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.occaecat.hush.ui

import androidx.compose.ui.res.stringResource
import com.occaecat.hush.ui.R as Res
import android.Manifest
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.CompositionLocalProvider
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.MotionScheme
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A full-screen page over the app: back arrow, title, scrolling body. Opened as a destination of the app's
 * navigation ([LocalInNav]) it is drawn in place, grows out of the row that opened it ([sharedPage]) and leaves with
 * the navigation's predictive back; anywhere else it is its own window and slides in over the app. A [task] (a test
 * or a wizard the user finishes or abandons) closes with a cross and rises from below instead, as Material's
 * full-screen dialogs do.
 *
 * The body runs to the bottom of the window, behind the gesture bar; the frame adds the room after the last item, so
 * pages end with their content, not with a spacer of their own.
 */
@Composable
fun FullScreenPage(
    title: String,
    onClose: () -> Unit,
    bottomBar: (@Composable () -> Unit)? = null,
    task: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    PageHost(onClose, task) { close ->
        PageFrame(title, close, task, bottomBar) { end ->
            Column(
                Modifier.widthIn(max = PageMaxWidth).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.m),
            ) {
                content()
                Spacer(Modifier.height(end))
            }
        }
    }
}

/** [FullScreenPage] around a lazy list, for long pages (a brand's fifty models): only the rows on screen are built. */
@Composable
fun FullScreenLazyPage(title: String, onClose: () -> Unit, content: LazyListScope.() -> Unit) {
    PageHost(onClose, task = false) { close ->
        PageFrame(title, close, task = false, bottomBar = null) { end ->
            LazyColumn(
                Modifier.widthIn(max = PageMaxWidth).fillMaxSize(),
                contentPadding = PaddingValues(start = Space.m, end = Space.m, bottom = end),
                content = content,
            )
        }
    }
}

/** Where a page is drawn: in place as a navigation destination, or in a window of its own with its own motion. */
@Composable
private fun PageHost(onClose: () -> Unit, task: Boolean, frame: @Composable (close: () -> Unit) -> Unit) {
    if (LocalInNav.current) {
        val key = LocalPageKey.current
        // Pages this one opens itself are windows over it again.
        CompositionLocalProvider(LocalInNav provides false, LocalPageKey provides null) {
            Surface(
                Modifier.fillMaxSize().then(if (key != null) Modifier.sharedPage(key) else Modifier),
                color = MaterialTheme.colorScheme.surface,
            ) { frame(onClose) }
        }
        return
    }
    // Over the app in a window of its own: the window's stock zoom and dim are off, and the page itself comes in on
    // springs and leaves before [onClose] (the predictive back gesture carries it out on its own).
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val dismiss = { shown.targetState = false }
    if (shown.isIdle && !shown.currentState && !shown.targetState) LaunchedEffect(Unit) { onClose() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect {
            window?.setWindowAnimations(0)
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        val page = MotionScheme.standard()
        val motion = MaterialTheme.motionScheme
        AnimatedVisibility(
            shown,
            // A task rises from below; a page slides in from the end, the way the app's own destinations do.
            enter = if (task) slideInVertically(page.defaultSpatialSpec()) { it / 6 } + fadeIn(motion.defaultEffectsSpec())
                else slideInHorizontally(page.defaultSpatialSpec()) { it / 3 } + fadeIn(motion.defaultEffectsSpec()),
            exit = if (task) slideOutVertically(page.fastSpatialSpec()) { it / 6 } + fadeOut(motion.fastEffectsSpec())
                else slideOutHorizontally(page.fastSpatialSpec()) { it / 3 } + fadeOut(motion.fastEffectsSpec()),
        ) {
            Surface(Modifier.fillMaxSize().predictiveBack(onBack = onClose), color = MaterialTheme.colorScheme.surface) {
                frame(dismiss)
            }
        }
    }
}

@Composable
private fun PageFrame(
    title: String,
    onClose: () -> Unit,
    task: Boolean,
    bottomBar: (@Composable () -> Unit)?,
    /** The body; [end] is the room it leaves after its last item (the gesture bar and a margin). */
    body: @Composable (end: Dp) -> Unit,
) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        TopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    if (task) Icon(Icons.Filled.Close, stringResource(Res.string.close))
                    else Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            scrollBehavior = scroll,
        )
        // Pages read as one column: on wide windows it stays at a readable width in the middle.
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            contentAlignment = Alignment.TopCenter,
        ) {
            val bar = if (bottomBar == null) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
            body(Space.l + bar)
        }
        if (bottomBar != null) {
            Box(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(Space.m),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.widthIn(max = PageMaxWidth)) { bottomBar() } }
        }
    }
}

private val PageMaxWidth = 720.dp
