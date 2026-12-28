package org.nestbox.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.KeyboardType
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** One virtual phone's settings screen (cards K7, K8). */
data class SettingsState(
    val container: Library.Container,
    val running: Boolean = false,
    /** Exporting the logs. */
    val exporting: Boolean = false,
    /** The outcome of the last save or export. */
    val message: String? = null,
    /** This phone's screen, if a guest can have it (card K8). */
    val hostScreen: Library.Screen? = null,
    /** This phone runs 32-bit code itself ([Vm.host32Bit]). */
    val host32Bit: Boolean = true,
    /** The APK has `nb-a32` ([Vm.canTranslate32]). */
    val canTranslate32: Boolean = false,
)

interface SettingsActions {
    fun save(name: String, settings: Library.Settings, screen: Library.Screen)
    fun exportLogs()
    fun close()
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions, modifier: Modifier = Modifier) {
    val c = state.container
    var name by remember(c.id) { mutableStateOf(c.name) }
    var gpu by remember(c.id) { mutableStateOf(c.settings.gpu) }
    var clipboard by remember(c.id) { mutableStateOf(c.settings.clipboard) }
    var microphone by remember(c.id, c.settings.microphone) { mutableStateOf(c.settings.microphone) }
    var mixSound by remember(c.id) { mutableStateOf(c.settings.mixSound) }
    var sensors by remember(c.id) { mutableStateOf(c.settings.sensors) }
    var rootForApps by remember(c.id) { mutableStateOf(c.settings.rootForApps) }
    var blockAds by remember(c.id) { mutableStateOf(c.settings.blockAds) }
    var translate32 by remember(c.id) { mutableStateOf(c.settings.translate32) }
    var angle by remember(c.id) { mutableStateOf(c.settings.angle) }
    var battery by remember(c.id) { mutableStateOf(c.settings.battery) }
    var batteryLevel by remember(c.id) { mutableStateOf(c.settings.batteryLevel) }
    var batteryCharging by remember(c.id) { mutableStateOf(c.settings.batteryCharging) }
    var screen by remember(c.id) { mutableStateOf(c.screen) }
    val settings = Library.Settings(
        gpu = gpu, clipboard = clipboard, microphone = microphone, mixSound = mixSound, sensors = sensors,
        rootForApps = rootForApps,
        blockAds = blockAds,
        translate32 = translate32,
        angle = angle,
        battery = battery, batteryLevel = batteryLevel, batteryCharging = batteryCharging,
    )
    val changed = name.trim() != c.name || settings != c.settings || screen != c.screen
    var showHardware by remember(c.id) { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cdir = remember(c.id) { Vm.containerDir(ctx, c.id) }
    var hw by remember(c.id) { mutableStateOf(HardwareStore.load(cdir)) }

    if (showHardware) {
        HardwareScreen(
            hw = hw, machineName = c.name,
            onChange = { hw = it; HardwareStore.save(cdir, it) },
            onBack = { showHardware = false },
        )
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            BackTopBar(c.name, onBack = actions::close) {
                TextButton(
                    enabled = changed && name.isNotBlank(),
                    onClick = { actions.save(name.trim(), settings, screen) },
                ) { Text(stringResource(R.string.action_save)) }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (state.running) {
                Notice(stringResource(R.string.settings_changes_next))
            }
            state.message?.let { Notice(it, Modifier.testTag("settings-message")) }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.settings_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("settings-name"),
            )

            SectionHeading(stringResource(R.string.settings_display))
            SwitchRow(
                stringResource(R.string.settings_gpu_title),
                stringResource(R.string.settings_gpu_detail),
                gpu, "settings-gpu",
            ) { gpu = it }
            SwitchRow(
                hs("在 Mali GPU 上使用 ANGLE", "Use ANGLE on a Mali GPU"),
                hs(
                    "对于 Android 12 或更高版本的虚拟机，使用基于 Vulkan 的 ANGLE 修复黑屏或花屏。" +
                        "如果 ANGLE 关闭或不可用，将使用手机自带的 GPU 驱动。更改在虚拟机下次启动时生效。",
                    "For virtual phones running Android 12 or later, use ANGLE on Vulkan to fix black or striped " +
                        "graphics. If ANGLE is off or unavailable, the phone's own driver is used. " +
                        "Takes effect at the virtual phone's next start.",
                ),
                angle, "settings-angle",
            ) { angle = it }
            // Android lays its apps out again for a new size; nothing is lost.
            ScreenChoice(screen, state.hostScreen) { screen = it }

            SectionHeading(hs("设备映射", "Device mapping"))
            DeviceMappingSummary(hw) { showHardware = true }

            SectionHeading(stringResource(R.string.settings_shared))
            SwitchRow(
                stringResource(R.string.settings_clipboard_title),
                stringResource(R.string.settings_clipboard_detail),
                clipboard, "settings-clipboard",
            ) { clipboard = it }
            SwitchRow(
                stringResource(R.string.settings_microphone_title),
                stringResource(R.string.settings_microphone_detail),
                microphone, "settings-microphone",
            ) { microphone = it }
            SwitchRow(
                hs("与其他应用同时播放声音", "Play sound beside other apps"),
                hs(
                    "虚拟机播放声音时，此手机上的音乐继续播放。关闭后，虚拟机较长的声音会像手机上的普通应用一样暂停其他音乐。",
                    "Music on this phone keeps playing while the virtual phone makes sound. " +
                        "Off: longer sound in the virtual phone pauses it, as an app on this phone would.",
                ),
                mixSound, "settings-mix-sound",
            ) { mixSound = it }

            SectionHeading(stringResource(R.string.settings_apps))
            SwitchRow(
                stringResource(R.string.settings_block_ads_title),
                stringResource(R.string.settings_block_ads_detail),
                blockAds, "settings-block-ads",
            ) { blockAds = it }
            SwitchRow(
                stringResource(R.string.settings_root_title),
                stringResource(R.string.settings_root_detail),
                rootForApps, "settings-root",
            ) { rootForApps = it }
            // Only for systems with 32-bit code (arm32-translation.md section 3.8).
            if (c.needs32Bit && state.canTranslate32 && state.host32Bit) {
                SwitchRow(
                    stringResource(R.string.settings_translate32_title),
                    stringResource(R.string.settings_translate32_detail),
                    translate32, "settings-translate32",
                ) { translate32 = it }
            } else if (c.needs32Bit && state.canTranslate32) {
                Text(
                    stringResource(R.string.settings_translated32_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("settings-translated"),
                )
            }

            SectionHeading(stringResource(R.string.settings_logs_title))
            Text(
                stringResource(R.string.settings_logs_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = actions::exportLogs, enabled = !state.exporting, modifier = Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.settings_export_logs))
            }
            if (state.exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

/** A line of news at the top: the outcome of a save, or that it waits for a restart. */
@Composable
private fun Notice(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
}
