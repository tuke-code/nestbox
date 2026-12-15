package org.nestbox.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
    /** The language Nestbox's own interface uses. */
    val language: AppLanguage = AppLanguage.System,
)

interface SettingsActions {
    fun save(name: String, settings: Library.Settings, screen: Library.Screen)
    fun exportLogs()
    fun close()
    /** An app-wide setting, not part of this virtual phone's saved settings. */
    fun changeLanguage(language: AppLanguage) {}
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions, modifier: Modifier = Modifier) {
    val c = state.container
    var name by remember(c.id) { mutableStateOf(c.name) }
    var gpu by remember(c.id) { mutableStateOf(c.settings.gpu) }
    var clipboard by remember(c.id) { mutableStateOf(c.settings.clipboard) }
    var microphone by remember(c.id, c.settings.microphone) { mutableStateOf(c.settings.microphone) }
    var sensors by remember(c.id) { mutableStateOf(c.settings.sensors) }
    var rootForApps by remember(c.id) { mutableStateOf(c.settings.rootForApps) }
    var blockAds by remember(c.id) { mutableStateOf(c.settings.blockAds) }
    var translate32 by remember(c.id) { mutableStateOf(c.settings.translate32) }
    var screen by remember(c.id) { mutableStateOf(c.screen) }
    val settings = Library.Settings(
        gpu = gpu, clipboard = clipboard, microphone = microphone, sensors = sensors, rootForApps = rootForApps,
        blockAds = blockAds,
        translate32 = translate32,
    )
    val changed = name.trim() != c.name || settings != c.settings || screen != c.screen

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(c.name, style = MaterialTheme.typography.headlineMedium)
        AppLanguageChoice(state.language, actions::changeLanguage)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text(stringResource(R.string.settings_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings-name"),
        )
        SwitchRow(
            stringResource(R.string.settings_gpu_title),
            stringResource(R.string.settings_gpu_detail),
            gpu, "settings-gpu",
        ) { gpu = it }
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
            stringResource(R.string.settings_sensors_title),
            stringResource(R.string.settings_sensors_detail),
            sensors, "settings-sensors",
        ) { sensors = it }
        SwitchRow(
            stringResource(R.string.settings_root_title),
            stringResource(R.string.settings_root_detail),
            rootForApps, "settings-root",
        ) { rootForApps = it }
        SwitchRow(
            stringResource(R.string.settings_block_ads_title),
            stringResource(R.string.settings_block_ads_detail),
            blockAds, "settings-block-ads",
        ) { blockAds = it }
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
                modifier = Modifier.testTag("settings-translated"),
            )
        }
        // Android lays its apps out again for a new size; nothing is lost.
        ScreenChoice(screen, state.hostScreen) { screen = it }
        if (state.running) {
            Text(stringResource(R.string.settings_changes_next), style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = changed && name.isNotBlank(),
                onClick = { actions.save(name.trim(), settings, screen) },
            ) { Text(stringResource(R.string.action_save)) }
            OutlinedButton(onClick = actions::close) { Text(stringResource(R.string.action_close)) }
        }

        Text(stringResource(R.string.settings_logs_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
        Text(
            stringResource(R.string.settings_logs_note),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = actions::exportLogs, enabled = !state.exporting) { Text(stringResource(R.string.settings_export_logs)) }
        if (state.exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let { Text(it, modifier = Modifier.testTag("settings-message")) }
    }
}

@Composable
private fun AppLanguageChoice(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.app_language_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.app_language_summary), style = MaterialTheme.typography.bodySmall)
        for (language in AppLanguage.entries) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().selectable(
                    selected = language == selected,
                    onClick = { if (language != selected) onSelect(language) },
                ).testTag("app-language-${language.name}"),
            ) {
                RadioButton(
                    selected = language == selected,
                    onClick = { if (language != selected) onSelect(language) },
                )
                Text(
                    stringResource(
                        when (language) {
                            AppLanguage.System -> R.string.app_language_system
                            AppLanguage.Chinese -> R.string.app_language_chinese
                            AppLanguage.English -> R.string.app_language_english
                        }
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Text(stringResource(R.string.app_language_note), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
}
