package org.nestbox.app

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Everything the home screen shows (cards K4, K5). */
data class HomeState(
    val containers: List<Library.Container> = emptyList(),
    /** Bytes each container takes, by id, once counted. */
    val sizes: Map<String, Long> = emptyMap(),
    val roms: List<Library.Rom> = emptyList(),
    val status: VmStateMachine.Status = VmStateMachine.Status(),
    val job: VmClient.Job = VmClient.Job(),
    /** The job's end message has been read. */
    val jobDismissed: Boolean = false,
    val installStatus: String? = null,
    /** The phone check found a problem (card K6): what it is. */
    val checkProblem: String? = null,
    /** This phone's screen, if a guest can have it (card K8): the recommended one. */
    val hostScreen: Library.Screen? = null,
    /** The update check (card R8): running, or what it found. */
    val updateChecking: Boolean = false,
    val update: Updates.Result? = null,
    /** This phone runs 32-bit code ([Library.Rom.needs32Bit] needs it). */
    val host32Bit: Boolean = true,
    /** The APK has `nb-a32`, so 32-bit code runs translated where the phone cannot run it ([Vm.canTranslate32]). */
    val canTranslate32: Boolean = false,
    /** Containers with a last screen to show ([LastScreen]). */
    val lastScreens: Set<String> = emptySet(),
) {
    /** Guests whose system has 32-bit code can start. */
    val canRun32: Boolean get() = Vm.canRun32(canTranslate32, host32Bit)

    /** They start, but their 32-bit code runs translated (slower). */
    val translates32: Boolean get() = !host32Bit && canTranslate32
}

/** What the home screen asks for; the activity does it. */
interface HomeActions {
    fun start(containerId: String)
    fun stop()
    fun open()
    fun installApp()
    fun create(romId: String, name: String, screen: Library.Screen)
    fun delete(containerId: String)
    fun importFile()
    fun importUrl(url: String)
    fun deleteRom(romId: String)
    /** Import the unsigned ROM after all. */
    fun confirmUnsigned()
    fun dismissJob()
    fun openChecks()
    fun openSettings(containerId: String)
    fun openLicences()
    /** Asks GitHub for the latest release (the user's request only). */
    fun checkUpdates()
    fun dismissUpdate()
    fun openPage(url: String)
}

/** A downward chevron, for showing and hiding a card's screen. */
private val Chevron: ImageVector = ImageVector.Builder("Chevron", 24.dp, 24.dp, 24f, 24f).apply {
    path(
        stroke = SolidColor(androidx.compose.ui.graphics.Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(6f, 9f)
        lineTo(12f, 15f)
        lineTo(18f, 9f)
    }
}.build()

fun formatBytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%d MB".format(b shr 20)
    else -> "%d KB".format(b shr 10)
}

/**
 * [preview]: the running guest's screen on its card (GuestPreview);
 * [lastScreen]: a stopped one's screen when last seen, by container id
 * (LastScreenImage). The activity gives them; tests leave them out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: HomeState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit = {},
    lastScreen: @Composable (String) -> Unit = {},
) {
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Library.Container?>(null) }
    var deletingRom by remember { mutableStateOf<Library.Rom?>(null) }
    var askingUrl by remember { mutableStateOf(false) }
    var choosingLanguage by remember { mutableStateOf(false) }
    val busy = state.job.state == VmJobs.RUNNING
    val s = state.status
    // The running one first.
    val running = s.containerId.takeIf { s.state != VmState.STOPPED }
    // Cards whose screen the user opened or closed, by id: otherwise a
    // running guest's is open and a stopped one's closed. A guest that
    // starts or stops goes back to that, so stopping one closes its card.
    val screenOpen = remember { mutableStateMapOf<String, Boolean>() }
    var lastRunning by remember { mutableStateOf(running) }
    if (running != lastRunning) {
        lastRunning?.let { screenOpen.remove(it) }
        running?.let { screenOpen.remove(it) }
        lastRunning = running
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Nestbox", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp)) }
        state.checkProblem?.let { problem ->
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("check-problem")) {
                    Text(problem, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = actions::openChecks) { Text(stringResource(R.string.home_fix)) }
                }
            }
        }
        item { JobBanner(state, actions) }
        s.error?.takeIf { s.state == VmState.STOPPED }?.let { err ->
            item { Text(err, color = MaterialTheme.colorScheme.error) }
        }

        item { Text(stringResource(R.string.home_virtual_phones), style = MaterialTheme.typography.titleMedium) }
        if (state.containers.isEmpty()) {
            item {
                Text(
                    stringResource(if (state.roms.isEmpty()) R.string.home_none_with_rom else R.string.home_none),
                )
            }
        }
        val containers = state.containers.sortedByDescending { it.id == running }
        items(containers, key = { it.id }) { c ->
            val mine = s.containerId == c.id && s.state != VmState.STOPPED
            val other = s.state != VmState.STOPPED && !mine
            Card(modifier = Modifier.fillMaxWidth().testTag("container-${c.id}")) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val live = mine && s.state == VmState.RUNNING
                    val hasScreen = live || (!mine && c.id in state.lastScreens)
                    val open = hasScreen && (screenOpen[c.id] ?: live)
                    if (open) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (live) preview() else lastScreen(c.id)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AndroidBadge(c.androidApi)
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            val rom = state.roms.firstOrNull { it.id == c.romId }?.name ?: c.romId
                            val size = state.sizes[c.id]?.let { formatBytes(it) }
                            Text(
                                listOfNotNull(
                                    when {
                                        !mine -> stringResource(R.string.home_status_stopped)
                                        s.state == VmState.STARTING -> stringResource(R.string.home_status_starting)
                                        s.state == VmState.RUNNING -> stringResource(R.string.home_status_running)
                                        else -> stringResource(R.string.home_status_stopping)
                                    },
                                    rom,
                                    "${c.screen.width} × ${c.screen.height}",
                                    size,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (hasScreen) {
                            IconButton(
                                onClick = { screenOpen[c.id] = !open },
                                modifier = Modifier.testTag("screen-toggle-${c.id}"),
                            ) {
                                Icon(
                                    Chevron,
                                    contentDescription = if (open) stringResource(R.string.home_hide_screen) else stringResource(R.string.home_show_screen),
                                    modifier = Modifier.rotate(if (open) 180f else 0f),
                                )
                            }
                        }
                    }
                    val cannotRun = c.needs32Bit && !state.canRun32
                    if (cannotRun) {
                        Text(
                            stringResource(R.string.home_cannot_start_32),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (c.needs32Bit && (state.translates32 || (state.canTranslate32 && c.settings.translate32))) {
                        Text(
                            stringResource(R.string.home_translated_32),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("container-${c.id}-translated"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (mine) {
                            Button(onClick = actions::open) { Text(stringResource(R.string.action_open)) }
                            OutlinedButton(onClick = actions::stop, enabled = s.state != VmState.STOPPING) { Text(stringResource(R.string.action_stop)) }
                        } else {
                            Button(onClick = { actions.start(c.id) }, enabled = !other && !busy && !cannotRun) { Text(stringResource(R.string.action_start)) }
                            OutlinedButton(onClick = { deleting = c }, enabled = !busy) { Text(stringResource(R.string.action_delete)) }
                        }
                        TextButton(onClick = { actions.openSettings(c.id) }) { Text(stringResource(R.string.action_settings)) }
                    }
                    if (mine && s.state == VmState.RUNNING) {
                        OutlinedButton(onClick = actions::installApp) { Text(stringResource(R.string.home_install_app)) }
                        state.installStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
        item {
            Button(onClick = { creating = true }, enabled = state.roms.isNotEmpty() && !busy) {
                Text(stringResource(R.string.home_new_virtual_phone))
            }
        }

        item { Text(stringResource(R.string.home_roms), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
        if (state.roms.isEmpty()) item { Text(stringResource(R.string.home_no_rom)) }
        items(state.roms, key = { "rom-" + it.id }) { r ->
            Row(
                modifier = Modifier.fillMaxWidth().testTag("rom-${r.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AndroidBadge(r.androidApi)
                Column(Modifier.weight(1f)) {
                    Text(r.name)
                    Text(
                        listOfNotNull(
                            Library.androidVersion(r.androidApi)?.let { stringResource(R.string.home_android_version, it) },
                            stringResource(R.string.home_api, r.androidApi),
                            stringResource(if (r.verified) R.string.home_verified else R.string.home_unverified),
                            formatBytes(r.bytes),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (r.verified) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    )
                    if (r.needs32Bit && !state.host32Bit) {
                        Text(
                            stringResource(if (state.canRun32) R.string.rom_translated_32bit else R.string.rom_no_32bit),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.canRun32) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("rom-${r.id}-32bit"),
                        )
                    }
                }
                TextButton(onClick = { deletingRom = r }, enabled = !busy) { Text(stringResource(R.string.action_delete)) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions::importFile, enabled = !busy) { Text(stringResource(R.string.home_import_rom)) }
                OutlinedButton(onClick = { askingUrl = true }, enabled = !busy) { Text(stringResource(R.string.home_download_rom)) }
            }
        }
        item {
            val compact = PaddingValues(horizontal = 6.dp)
            FlowRow(modifier = Modifier.padding(bottom = 24.dp)) {
                TextButton(onClick = actions::openChecks, contentPadding = compact) { Text(stringResource(R.string.home_phone_check)) }
                TextButton(onClick = actions::openLicences, contentPadding = compact) { Text(stringResource(R.string.home_licences)) }
                TextButton(onClick = { choosingLanguage = true }, contentPadding = compact) { Text(stringResource(R.string.home_language)) }
                TextButton(onClick = actions::checkUpdates, enabled = !state.updateChecking, contentPadding = compact) {
                    Text(stringResource(if (state.updateChecking) R.string.home_checking_updates else R.string.home_check_updates))
                }
            }
        }
    }

    if (creating) {
        CreateDialog(state.roms, state.hostScreen, state.canRun32, onDismiss = { creating = false }) { romId, name, screen ->
            creating = false
            actions.create(romId, name, screen)
        }
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.home_delete_container_title, c.name)) },
            text = { Text(stringResource(R.string.home_delete_container_text)) },
            confirmButton = {
                TextButton(onClick = { deleting = null; actions.delete(c.id) }, modifier = Modifier.testTag("confirm-delete")) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    deletingRom?.let { r ->
        AlertDialog(
            onDismissRequest = { deletingRom = null },
            title = { Text(stringResource(R.string.home_delete_rom_title, r.name)) },
            text = { Text(stringResource(R.string.home_delete_rom_text)) },
            confirmButton = {
                TextButton(onClick = { deletingRom = null; actions.deleteRom(r.id) }, modifier = Modifier.testTag("confirm-delete")) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = { TextButton(onClick = { deletingRom = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (askingUrl) {
        // The latest release's ROM (card R8); any other https address works.
        var url by remember { mutableStateOf(Updates.ROM_URL) }
        AlertDialog(
            onDismissRequest = { askingUrl = false },
            title = { Text(stringResource(R.string.home_download_rom_title)) },
            text = {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = { Text(stringResource(R.string.home_package_address)) },
                    singleLine = true,
                    modifier = Modifier.testTag("rom-url"),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = url.startsWith("https://") && url.length > 8,
                    onClick = { askingUrl = false; actions.importUrl(url) },
                ) { Text(stringResource(R.string.home_download)) }
            },
            dismissButton = { TextButton(onClick = { askingUrl = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (choosingLanguage) AppLanguageDialog(onDismiss = { choosingLanguage = false })
    state.update?.let { UpdateDialog(it, busy, actions) }
    if (state.job.state == VmJobs.NEEDS_CONFIRMATION && !state.jobDismissed) {
        AlertDialog(
            onDismissRequest = actions::dismissJob,
            title = { Text(stringResource(R.string.home_unsigned_title)) },
            text = { Text(state.job.message ?: stringResource(R.string.home_unsigned_text)) },
            confirmButton = { TextButton(onClick = actions::confirmUnsigned) { Text(stringResource(R.string.home_import_anyway)) } },
            dismissButton = { TextButton(onClick = actions::dismissJob) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** The app language, next to the phone check and updates on the home screen. */
@Composable
private fun AppLanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = AppLanguageStore.get(context)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_language_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.app_language_summary), style = MaterialTheme.typography.bodySmall)
                AppLanguage.entries.forEach { language ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = language == current,
                            onClick = {
                                if (language == current) {
                                    onDismiss()
                                } else {
                                    AppLanguageStore.set(context, language)
                                    onDismiss()
                                    (context as? Activity)?.recreate()
                                }
                            },
                        ).testTag("app-language-${language.name}"),
                    ) {
                        RadioButton(
                            selected = language == current,
                            onClick = {
                                if (language == current) {
                                    onDismiss()
                                } else {
                                    AppLanguageStore.set(context, language)
                                    onDismiss()
                                    (context as? Activity)?.recreate()
                                }
                            },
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
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

/** What the update check found, with the next step it offers. */
@Composable
private fun UpdateDialog(r: Updates.Result, busy: Boolean, actions: HomeActions) {
    AlertDialog(
        onDismissRequest = actions::dismissUpdate,
        title = { Text(stringResource(R.string.updates_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("update-result")) {
                when (r) {
                    is Updates.Result.Found -> {
                        Text(
                            stringResource(
                                if (r.appUpdate) R.string.updates_app_available else R.string.updates_up_to_date,
                                r.release.version,
                            ),
                        )
                        if (r.romUpdate) {
                            Text(
                                stringResource(
                                    if (r.romVersion != null) R.string.updates_rom_newer_build else R.string.updates_rom_newer,
                                    r.romVersion.orEmpty(),
                                ),
                            )
                        } else if (r.romVersion != null) {
                            Text(stringResource(R.string.updates_installed_latest, r.romVersion))
                        }
                    }
                    Updates.Result.NoRelease -> Text(stringResource(R.string.updates_none))
                    is Updates.Result.Failed -> Text(stringResource(R.string.updates_failed, r.reason))
                }
                Text(
                    stringResource(R.string.updates_source_note, Updates.REPO),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Row {
                if (r is Updates.Result.Found && r.appUpdate) {
                    TextButton(onClick = { actions.openPage(r.release.page) }) { Text(stringResource(R.string.updates_release_page)) }
                }
                val rom = (r as? Updates.Result.Found)?.takeIf { it.romUpdate }?.release?.romUrl
                if (rom != null) {
                    TextButton(enabled = !busy, onClick = { actions.dismissUpdate(); actions.importUrl(rom) }) {
                        Text(stringResource(R.string.updates_download_rom))
                    }
                }
                TextButton(onClick = actions::dismissUpdate) { Text(stringResource(R.string.action_close)) }
            }
        },
    )
}

@Composable
private fun JobBanner(state: HomeState, actions: HomeActions) {
    val j = state.job
    when (j.state) {
        VmJobs.RUNNING -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(
                    when (j.kind) {
                        VmJobs.IMPORT_ROM -> R.string.jobs_importing_rom
                        VmJobs.CREATE_CONTAINER -> R.string.jobs_creating_virtual_phone
                        VmJobs.DELETE_CONTAINER -> R.string.jobs_deleting_virtual_phone
                        else -> R.string.jobs_deleting_rom
                    },
                ),
            )
            if (j.total > 0) {
                LinearProgressIndicator(progress = { j.done.toFloat() / j.total }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        VmJobs.DONE, VmJobs.FAILED -> if (!state.jobDismissed && j.message != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    j.message,
                    color = if (j.state == VmJobs.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = actions::dismissJob) { Text(stringResource(R.string.common_ok)) }
            }
        }
    }
}

/**
 * The screens as radio buttons (card K8), tagged `screen-WxH@DPI`: this
 * phone's own screen first, marked recommended, when the guest can have
 * it ([host]), then the presets. A screen that is neither (set by hand in
 * `container.json`) is listed too, so that it stays selected.
 */
@Composable
fun ScreenChoice(selected: Library.Screen, host: Library.Screen?, onSelect: (Library.Screen) -> Unit) {
    Column {
        Text(stringResource(R.string.home_screen_title), style = MaterialTheme.typography.labelLarge)
        val options = (listOfNotNull(host) + Library.Screen.PRESETS + selected).distinct()
        for (o in options) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .selectable(selected = o == selected, onClick = { onSelect(o) })
                    .testTag("screen-${o.arg}"),
            ) {
                RadioButton(selected = o == selected, onClick = { onSelect(o) })
                Text(if (o == host) stringResource(R.string.home_recommended_screen, o.label) else o.label)
            }
        }
        Text(
            stringResource(R.string.home_screen_larger_note),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun CreateDialog(
    roms: List<Library.Rom>,
    host: Library.Screen?,
    /** Guests with 32-bit code can start here ([HomeState.canRun32]). */
    canRun32: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String, Library.Screen) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    // A ROM this phone can run first.
    var romId by remember {
        mutableStateOf((roms.firstOrNull { canRun32 || !it.needs32Bit } ?: roms.firstOrNull())?.id)
    }
    // The phone's own screen when the guest can have it.
    var screen by remember { mutableStateOf(host ?: Library.Screen.DEFAULT) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.create_name)) },
                    singleLine = true,
                    modifier = Modifier.testTag("new-name"),
                )
                Text(stringResource(R.string.create_system), style = MaterialTheme.typography.labelLarge)
                for (r in roms) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().selectable(selected = romId == r.id, onClick = { romId = r.id }),
                    ) {
                        RadioButton(selected = romId == r.id, onClick = { romId = r.id })
                        Text(
                            r.name +
                                (if (r.verified) "" else stringResource(R.string.home_unverified_suffix)) +
                                if (r.needs32Bit && !canRun32) stringResource(R.string.home_needs32_suffix) else "",
                        )
                    }
                }
                ScreenChoice(screen, host) { screen = it }
            }
        },
        confirmButton = {
            TextButton(enabled = romId != null, onClick = { onCreate(romId!!, name.trim(), screen) }) { Text(stringResource(R.string.create_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
