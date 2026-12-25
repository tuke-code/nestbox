package org.nestbox.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** What the virtual phone's menu shows (display-input.md section 13). */
data class DisplayMenuState(
    /** The virtual phone's name and Android version, once read. */
    val name: String = "",
    val androidApi: Int = 0,
    val screen: Library.Screen? = null,
    /** Whether the Trinity FPS HUD is drawn over the guest. */
    val fpsHud: Boolean = false,
    /** The guest's live frame rate (the HUD sampler), or -1. */
    val fps: Int = -1,
    /** The phone's GPU draws the guest (the GPU renderer, ANGLE on Mali). */
    val gpu: Boolean = false,
    /** The host renderer draws the guest (the GPU or SwiftShader). */
    val rendered: Boolean = false,
    /** The container, for the 应用 / 文件 tabs. */
    val containerId: String = "",
) {
    /**
     * The guest's key layout maps a key to Recent apps: from Android 5.0;
     * 4.4's `Generic.kl` has no APP_SWITCH. Unknown versions get the button.
     */
    val hasRecentsKey: Boolean get() = androidApi == 0 || androidApi >= 21
}

/** What the menu asks for; DisplayActivity does it. */
interface DisplayMenuActions {
    /** Presses and releases a guest key (an evdev code, KeyMap). */
    fun guestKey(code: Int)
    fun installApp()
    fun screenshot()
    /** Memory, processor and storage (VmStatsDialog). */
    fun stats()
    fun openSettings()
    /** Shows or hides the Trinity FPS HUD over the guest. */
    fun toggleFpsHud()
    /** The home screen; the virtual phone keeps running. */
    fun backToNestbox()
    /** Stops the virtual phone (asked first). */
    fun stop()
}

/** Guest keys the menu presses (Linux input codes, as KeyMap maps them). */
object GuestKeys {
    const val BACK = 158
    const val HOME = 172
    const val APP_SWITCH = 580
}

/**
 * The virtual phone's menu, over its screen: a small handle on the left
 * edge, which can be dragged up and down, and the panel it slides in.
 * Where there is neither, touches go through to the guest.
 */
@Composable
fun DisplayMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    state: DisplayMenuState,
    actions: DisplayMenuActions,
) {
    var stopping by remember { mutableStateOf(false) }
    // The card sits in the middle of the screen, not at the top.
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        if (!open) MenuHandle(onOpen = { onOpenChange(true) })

        AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onOpenChange(false)
                    }
                    .testTag("menu-scrim"),
            )
        }
        AnimatedVisibility(
            open,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
        ) {
            HoverMenuPanel(state, actions, close = { onOpenChange(false) }, askStop = { stopping = true })
        }
    }
    if (stopping) {
        AlertDialog(
            onDismissRequest = { stopping = false },
            title = { Text(stringResource(R.string.menu_stop_title, state.name.ifEmpty { stringResource(R.string.menu_virtual_phone) })) },
            text = { Text(stringResource(R.string.menu_stop_text)) },
            confirmButton = {
                TextButton(onClick = { stopping = false; onOpenChange(false); actions.stop() }, modifier = Modifier.testTag("confirm-stop")) {
                    Text(stringResource(R.string.action_stop))
                }
            },
            dismissButton = { TextButton(onClick = { stopping = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** The tab on the left edge that opens the menu. Faint once left alone. */
@Composable
private fun MenuHandle(onOpen: () -> Unit) {
    // Where it is, as a fraction of the height; kept while the activity lives.
    var fraction by rememberSaveable { mutableFloatStateOf(0.35f) }
    var touched by remember { mutableStateOf(0) }
    var faint by remember { mutableStateOf(false) }
    LaunchedEffect(touched) {
        faint = false
        delay(3000)
        faint = true
    }
    val alpha by animateFloatAsState(if (faint) 0.35f else 0.9f, label = "handle")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heightPx = constraints.maxHeight.toFloat()
        val handle = with(LocalDensity.current) { 72.dp.toPx() }
        val y = ((heightPx - handle) * fraction).roundToInt()
        Box(
            Modifier
                .offset { IntOffset(0, y) }
                .size(width = 22.dp, height = 72.dp)
                .alpha(alpha)
                .background(Color(0xE61C242C), RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                .pointerInput(heightPx) {
                    detectVerticalDragGestures(
                        onDragStart = { touched++ },
                        onDragEnd = { touched++ },
                    ) { change, dy ->
                        change.consume()
                        fraction = (fraction + dy / (heightPx - handle)).coerceIn(0.02f, 0.98f)
                    }
                }
                .clickable(onClick = onOpen)
                .semantics { contentDescription = "Nestbox" }
                .testTag("menu-handle"),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(width = 4.dp, height = 28.dp).background(Color(0xFF8FE0D5), RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun MenuPanel(state: DisplayMenuState, actions: DisplayMenuActions, close: () -> Unit, askStop: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxHeight().width(300.dp).testTag("menu-panel"),
    ) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(painterResource(R.drawable.nestbox_logo), contentDescription = null, modifier = Modifier.size(40.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.name.ifEmpty { stringResource(R.string.menu_virtual_phone) },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Library.androidVersion(state.androidApi)?.let {
                        Text(stringResource(R.string.home_android_version, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // The guest's own buttons, for apps that hide them.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.menu_back)) { close(); actions.guestKey(GuestKeys.BACK) }
                KeyButton(Icons.Filled.Home, stringResource(R.string.menu_home)) { close(); actions.guestKey(GuestKeys.HOME) }
                if (state.hasRecentsKey) {
                    KeyButton(NbIcons.Recents, stringResource(R.string.menu_recents)) { close(); actions.guestKey(GuestKeys.APP_SWITCH) }
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            MenuItem(NbIcons.Download, stringResource(R.string.home_install_app)) { close(); actions.installApp() }
            MenuItem(NbIcons.Screenshot, stringResource(R.string.menu_screenshot)) { close(); actions.screenshot() }
            MenuItem(NbIcons.Stats, stringResource(R.string.menu_stats)) { close(); actions.stats() }
            MenuItem(
                NbIcons.Speed,
                stringResource(R.string.menu_fps_hud),
                stringResource(if (state.fpsHud) R.string.menu_fps_hud_on else R.string.menu_fps_hud_off),
            ) { close(); actions.toggleFpsHud() }
            MenuItem(Icons.Filled.Settings, stringResource(R.string.action_settings)) { close(); actions.openSettings() }
            HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            MenuItem(NbIcons.Leave, stringResource(R.string.menu_back_to_nestbox), stringResource(R.string.menu_keeps_running)) { close(); actions.backToNestbox() }
            MenuItem(NbIcons.Stop, stringResource(R.string.menu_stop), color = MaterialTheme.colorScheme.error, onClick = askStop)
        }
    }
}

@Composable
private fun KeyButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(52.dp).testTag("key-$label")) {
            Icon(icon, contentDescription = label)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun MenuItem(
    icon: ImageVector,
    label: String,
    detail: String? = null,
    color: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    NavigationDrawerItem(
        icon = { Icon(icon, contentDescription = null) },
        label = {
            Column {
                Text(label)
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        selected = false,
        onClick = onClick,
        colors = if (color == Color.Unspecified) NavigationDrawerItemDefaults.colors()
        else NavigationDrawerItemDefaults.colors(unselectedIconColor = color, unselectedTextColor = color),
        modifier = Modifier.testTag("menu-$label"),
    )
}

/** Why an app from Install app… did not go in ([ApkCheck]); long, so a dialog, not a toast. */
@Composable
fun InstallFailedDialog(reason: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_install_failed_title)) },
        text = { Text(reason, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_ok)) } },
        modifier = Modifier.testTag("install-failed"),
    )
}
