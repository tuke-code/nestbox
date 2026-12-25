package org.nestbox.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.nestbox.app.adb.PairState

/** Everything the phone check shows (card K6). */
data class ChecksState(
    val checks: List<DeviceChecks.Check> = emptyList(),
    /** A `su` binary exists. */
    val root: Boolean = false,
    val shizuku: ShizukuShell.State = ShizukuShell.State.NOT_INSTALLED,
    /** A root or Shizuku command is running. */
    val busy: Boolean = false,
    /** The outcome of the last fix, or why it failed. */
    val message: String? = null,
    /** Opened by itself on the app's first start. */
    val firstRun: Boolean = false,
    /** Wireless-debugging pairing progress (background process limit). */
    val pair: org.nestbox.app.adb.PairState = org.nestbox.app.adb.PairState.Idle,
    /** The pairing dialog is open. */
    val pairing: Boolean = false,
)

enum class Via { ROOT, SHIZUKU }

/** What the phone check asks for; the activity does it. */
interface ChecksActions {
    /** Read the setting behind [check] through [via]; also change it when [fix]. */
    fun shell(check: DeviceChecks.Id, via: Via, fix: Boolean)
    fun copyCommands(text: String)
    /** Opens Wireless debugging and starts looking for its pairing dialog. */
    fun startPairing()
    /** Pairs with the 6-digit code shown by Settings. */
    fun submitPairingCode(code: String)
    fun cancelPairing()
    fun requestBatteryExemption()
    fun recheck()
    fun done()
}

/** The words for a state; also what the UI tests look for. */
fun stateLabel(s: DeviceChecks.State, language: AppLanguage = AppLanguage.English) = when (s) {
    DeviceChecks.State.PASS -> if (language == AppLanguage.Chinese) "正常" else "OK"
    DeviceChecks.State.WARN -> if (language == AppLanguage.Chinese) "建议" else "Advice"
    DeviceChecks.State.FAIL -> if (language == AppLanguage.Chinese) "问题" else "Problem"
    DeviceChecks.State.UNKNOWN -> if (language == AppLanguage.Chinese) "未知" else "Not known"
}

@Composable
fun ChecksScreen(state: ChecksState, actions: ChecksActions, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier, topBar = { BackTopBar(stringResource(R.string.checks_title), onBack = actions::done) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val failing = state.checks.count { it.state == DeviceChecks.State.FAIL }
                val ok = state.checks.isNotEmpty() && failing == 0
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (failing > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            if (failing > 0) Icons.Filled.Warning else if (ok) Icons.Filled.CheckCircle else Icons.Filled.Info,
                            contentDescription = null,
                        )
                        Text(
                            when {
                                state.checks.isEmpty() -> stringResource(R.string.checks_checking)
                                failing > 0 -> stringResource(
                                    if (failing == 1) R.string.checks_summary_one else R.string.checks_summary_many
                                )
                                else -> stringResource(R.string.checks_summary_ok)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.testTag("checks-summary"),
                        )
                    }
                }
            }
            if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.message?.let { item { Text(it, modifier = Modifier.testTag("checks-message")) } }
            items(state.checks, key = { it.id.name }) { c -> CheckCard(c, state, actions) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = actions::done) { Text(stringResource(if (state.firstRun) R.string.common_continue else R.string.common_done)) }
                    OutlinedButton(onClick = actions::recheck, enabled = !state.busy) { Text(stringResource(R.string.common_check_again)) }
                }
            }
        }
        if (state.pairing) PairingDialog(state, actions)
    }
}

@Composable
private fun CheckCard(c: DeviceChecks.Check, state: ChecksState, actions: ChecksActions) {
    val context = LocalContext.current
    val color = when (c.state) {
        DeviceChecks.State.PASS -> StatusColors.ok()
        DeviceChecks.State.WARN, DeviceChecks.State.UNKNOWN -> StatusColors.warn()
        DeviceChecks.State.FAIL -> MaterialTheme.colorScheme.error
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth().testTag("check-${c.id.name}"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when (c.state) {
                        DeviceChecks.State.PASS -> Icons.Filled.CheckCircle
                        DeviceChecks.State.FAIL -> Icons.Filled.Warning
                        else -> Icons.Filled.Info
                    },
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp),
                )
                Text(c.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(stateLabel(c.state, AppLanguageStore.effective(context)), color = color, fontWeight = FontWeight.Bold)
            }
            Text(c.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when (c.fix) {
                DeviceChecks.Fix.SHELL -> ShellFix(c, state, actions)
                DeviceChecks.Fix.BATTERY_DIALOG -> OutlinedButton(onClick = actions::requestBatteryExemption) {
                    Text(stringResource(R.string.checks_allow))
                }
                null -> {}
            }
        }
    }
}

@Composable
private fun ShellFix(c: DeviceChecks.Check, state: ChecksState, actions: ChecksActions) {
    // Unknown: read it first; it may already be fine. A problem: change it.
    val fix = c.state == DeviceChecks.State.FAIL
    val verb = stringResource(if (fix) R.string.common_fix else R.string.common_check)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = actions::startPairing, enabled = !state.busy) {
            Text(stringResource(R.string.checks_with_wireless, verb))
        }
        if (state.root) {
            Button(onClick = { actions.shell(c.id, Via.ROOT, fix) }, enabled = !state.busy) { Text(stringResource(R.string.checks_with_root, verb)) }
        }
        if (state.shizuku != ShizukuShell.State.NOT_INSTALLED) {
            Button(onClick = { actions.shell(c.id, Via.SHIZUKU, fix) }, enabled = !state.busy) { Text(stringResource(R.string.checks_with_shizuku, verb)) }
        }
    }
    val adb = c.commands.joinToString("\n") { "adb shell $it" }
    Text(
        if (state.root || state.shizuku != ShizukuShell.State.NOT_INSTALLED) stringResource(R.string.checks_from_computer)
        else stringResource(R.string.checks_from_computer_adb),
        style = MaterialTheme.typography.bodySmall,
    )
    SelectionContainer {
        Text(
            adb,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("adb-${c.id.name}"),
        )
    }
    TextButton(onClick = { actions.copyCommands(adb) }) { Text(stringResource(R.string.checks_copy_commands)) }
}

/** Wireless debugging pairing: the code is typed here (split screen) or in the notification. */
@Composable
private fun PairingDialog(state: ChecksState, actions: ChecksActions) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = actions::cancelPairing,
        title = { Text(stringResource(R.string.setup_pairing_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.setup_pairing_body))
                listOf(
                    stringResource(R.string.setup_step_wifi),
                    stringResource(R.string.setup_step_pair),
                    stringResource(R.string.setup_step_code),
                ).forEachIndexed { i, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${i + 1}", fontWeight = FontWeight.Bold)
                        Text(step)
                    }
                }
                val status = when (val s = state.pair) {
                    PairState.Idle -> null
                    PairState.Searching -> stringResource(R.string.setup_waiting)
                    is PairState.Ready -> stringResource(R.string.setup_pairing_found, s.port)
                    is PairState.Working -> s.step
                    PairState.Done -> stringResource(R.string.setup_pairing_done)
                    is PairState.Failed -> s.message
                }
                status?.let { Text(it, color = if (state.pair is PairState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                when (state.pair) {
                    PairState.Done -> {}
                    is PairState.Ready, is PairState.Failed -> {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.filter(Char::isDigit).take(6) },
                            singleLine = true,
                            label = { Text(stringResource(R.string.setup_pairing_code)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        )
                    }
                    else -> {}
                }
            }
        },
        confirmButton = {
            when (state.pair) {
                PairState.Done -> TextButton(onClick = actions::cancelPairing) { Text(stringResource(R.string.action_close)) }
                is PairState.Ready, is PairState.Failed -> Button(
                    onClick = { if (code.length == 6) actions.submitPairingCode(code) },
                    enabled = code.length == 6,
                ) { Text(stringResource(R.string.setup_pair)) }
                is PairState.Working -> {}
                else -> Button(onClick = actions::startPairing) { Text(stringResource(R.string.setup_open_wireless)) }
            }
        },
        dismissButton = {
            if (state.pair !is PairState.Done) {
                TextButton(onClick = actions::cancelPairing) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}
