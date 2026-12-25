package org.nestbox.app

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The 0.8.5-style floating card: a header, the 系统 / 应用 / 文件 / 工具 tabs and
 * the quick buttons. The virtual phone's own menu (0.5.0) lives in the 工具
 * tab; 系统 is the info panel, 应用 and 文件 browse the guest.
 */
private enum class HoverTab {
    Info, Apps, Files, Tools;

    // A computed label: an enum constructor would evaluate hs() once at class load and
    // never follow a language change.
    val label: String
        get() = when (this) {
            Info -> hs("系统", "System")
            Apps -> hs("应用", "Apps")
            Files -> hs("文件", "Files")
            Tools -> hs("工具", "Tools")
        }
}

private val HP_BG = Color(0xF2151922)
private val HP_LINE = Color(0xFF2A3340)
private val HP_ACCENT = Color(0xFF7FD6C2)
private val HP_TEXT = Color(0xFFE8EDF2)
private val HP_DIM = Color(0xFF93A0AD)
private val HP_CHIP = Color(0xFF232D3A)

private fun hoverIcon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()
private val HoverCopyIcon = hoverIcon("Copy",
    "M16,1H4C2.9,1 2,1.9 2,3v14h2V3h12V1zM19,5H8C6.9,5 6,5.9 6,7v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z")
private val HoverBugIcon = hoverIcon("Bug",
    "M20,8h-2.81c-0.45,-0.78 -1.07,-1.45 -1.82,-1.96L17,4.41 15.59,3l-2.17,2.17C12.96,5.06 12.49,5 12,5s-0.96,0.06 -1.42,0.17L8.41,3 7,4.41l1.62,1.63C7.88,6.55 7.26,7.22 6.81,8H4v2h2.09c-0.05,0.33 -0.09,0.66 -0.09,1v1H4v2h2v1c0,0.34 0.04,0.67 0.09,1H4v2h2.81c1.04,1.79 2.97,3 5.19,3s4.15,-1.21 5.19,-3H20v-2h-2.09c0.05,-0.33 0.09,-0.66 0.09,-1v-1h2v-2h-2v-1c0,-0.34 -0.04,-0.67 -0.09,-1H20V8zM14,14h-4v-2h4v2zM14,18h-4v-2h4v2z")

@Composable
fun HoverMenuPanel(state: DisplayMenuState, actions: DisplayMenuActions, close: () -> Unit, askStop: () -> Unit) {
    var tab by remember { mutableStateOf(HoverTab.Info) }
    Box(
        Modifier
            .width(340.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(HP_BG)
            .border(1.dp, HP_LINE, RoundedCornerShape(24.dp))
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(HP_ACCENT))
                Spacer(Modifier.width(8.dp))
                Text(
                    state.name.ifEmpty { hs("虚拟机", "Virtual phone") },
                    color = HP_TEXT, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("›", color = HP_DIM, fontSize = 20.sp,
                    modifier = Modifier.clickable { close() }.padding(horizontal = 6.dp))
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0xFF1B2230)).padding(3.dp),
            ) {
                HoverTab.entries.forEach { t ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(50))
                            .background(if (tab == t) Color(0xFF2C3644) else Color.Transparent)
                            .clickable { tab = t }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(t.label, color = if (tab == t) HP_TEXT else HP_DIM, fontSize = 12.sp) }
                }
            }
            when (tab) {
                HoverTab.Info -> HoverInfoTab(state, actions, close, askStop)
                HoverTab.Apps -> HoverAppsTab(state, actions, close)
                HoverTab.Files -> HoverFilesTab(state)
                HoverTab.Tools -> HoverToolsTab(state, actions, close, askStop)
            }
        }
    }
}

@Composable
private fun InfoRow(k: String, v: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = HP_DIM, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(v, color = HP_TEXT, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HoverInfoTab(state: DisplayMenuState, actions: DisplayMenuActions, close: () -> Unit, askStop: () -> Unit) {
    val scr = state.screen
    val ctx = LocalContext.current
    var memGb by remember { mutableStateOf(-1.0) }
    var tempC by remember { mutableStateOf(-1) }
    LaunchedEffect(state.containerId) {
        while (true) {
            runCatching {
                val s = VmStats.sample(ctx, VmClient.slotOf(state.containerId) ?: 0)
                memGb = s.guestMemKb / 1024.0 / 1024.0
            }
            runCatching {
                val f = File("/sys/class/thermal/thermal_zone0/temp")
                if (f.exists()) tempC = f.readText().trim().toInt() / 1000
            }
            kotlinx.coroutines.delay(1000)
        }
    }
    val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InfoRow(hs("系统", "System"), listOfNotNull(
            if (state.androidApi > 0) "Android ${state.androidApi}" else null,
            state.name.ifEmpty { null },
        ).joinToString(" · ").ifEmpty { "—" })
        InfoRow(hs("显示", "Display"), if (scr != null) "${scr.width}×${scr.height} · ${scr.dpi} dpi" else "—")
        InfoRow(hs("渲染", "Rendering"), when {
            state.gpu -> hs("手机 GPU", "Phone GPU")
            state.rendered -> "SwiftShader（CPU）"
            else -> hs("系统软件渲染", "Guest software rendering")
        })
        InfoRow(hs("CPU · 内存上限", "CPU · Memory limit"), hs("${Runtime.getRuntime().availableProcessors()} 核 · ${mi.totalMem / 1024 / 1024 / 1024} GB", "${Runtime.getRuntime().availableProcessors()} cores · ${mi.totalMem / 1024 / 1024 / 1024} GB"))
        InfoRow(hs("实时 FPS", "Live FPS"), if (state.fps >= 0) "${state.fps}" else "—")
        InfoRow(hs("虚拟机内存", "Guest memory"), if (memGb >= 0) String.format(java.util.Locale.US, "%.2f GB", memGb) else "—")
        InfoRow(hs("主机温度", "Phone temperature"), if (tempC >= 0) "${tempC}°C" else "—")
        InfoRow(hs("手机", "Phone"), "${Build.MANUFACTURER} ${Build.MODEL} · ${Build.SOC_MODEL}")
        InfoRow(hs("引擎", "Engine"), "Nestbox 0.5.0")
        Spacer(Modifier.size(2.dp))
        // Order asked for: 返回控制台(返回 NestBox)、返回、主屏幕、最近任务、停止虚拟机，
        // then 音量+、音量−、电源.
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ActionChip(hs("控制台", "Console")) { close(); actions.backToNestbox() }
            ActionChip(hs("返回", "Back")) { close(); actions.guestKey(GuestKeys.BACK) }
            ActionChip(hs("主屏幕", "Home")) { close(); actions.guestKey(GuestKeys.HOME) }
            if (state.hasRecentsKey) {
                ActionChip(hs("最近任务", "Recents")) { close(); actions.guestKey(GuestKeys.APP_SWITCH) }
            }
            ActionChip(hs("停止", "Stop"), fg = Color(0xFFFF8A80)) { askStop() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionChip(hs("音量 ＋", "Volume +"), Modifier.weight(1f)) { actions.guestKey(115) }
            ActionChip(hs("音量 −", "Volume −"), Modifier.weight(1f)) { actions.guestKey(114) }
            ActionChip(hs("电源", "Power"), Modifier.weight(1f)) { actions.guestKey(116) }
        }
    }
}

@Composable
private fun RowScope.ActionChip(
    label: String,
    modifier: Modifier = Modifier.weight(1f),
    fg: Color = HP_TEXT,
    onClick: () -> Unit,
) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(HP_CHIP).clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = fg, fontSize = 12.sp, maxLines = 1) }
}

data class HostAppItem(
    val pkg: String, val name: String, val sizeBytes: Long,
    val icon: androidx.compose.ui.graphics.ImageBitmap?,
)

object HoverAppsCache {
    var apps: List<HostAppItem>? = null
    var icons: Map<String, androidx.compose.ui.graphics.ImageBitmap> = emptyMap()

    /** Reads the list early (DisplayActivity.onCreate) so the first 应用 tab opens at once. */
    fun warm(ctx: android.content.Context) {
        if (apps != null) return
        try {
            val pm = ctx.packageManager
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            apps = pm.queryIntentActivities(i, 0).mapNotNull { it.activityInfo?.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != ctx.packageName }
                .map { ai -> HostAppItem(ai.packageName, pm.getApplicationLabel(ai).toString(), java.io.File(ai.sourceDir).length(), null) }
                .sortedBy { it.name.lowercase() }
        } catch (_: Throwable) {}
    }
}

@Composable
private fun HoverAppsTab(state: DisplayMenuState, actions: DisplayMenuActions, close: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf(HoverAppsCache.apps) }
    var icons by remember { mutableStateOf(HoverAppsCache.icons) }
    var query by remember { mutableStateOf("") }
    var installing by remember { mutableStateOf<String?>(null) }
    var installed by remember { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        // Names and sizes first (fast): the cached list is on screen at once, then a
        // fresh query (the phone may have installed an app since) replaces it.
        val l = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(i, 0).mapNotNull { it.activityInfo?.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != ctx.packageName }
                .map { ai -> HostAppItem(ai.packageName, pm.getApplicationLabel(ai).toString(), File(ai.sourceDir).length(), null) }
                .sortedBy { it.name.lowercase() }
        }
        if (l != HoverAppsCache.apps) {
            HoverAppsCache.apps = l
            apps = l
        }
        // No "loading" flag: a language switch recreates the activity and cancels this
        // coroutine, so a flag would stay set and the icons would never come back.
        // Instead: any app without an icon in the cache -> load the missing ones.
        if (HoverAppsCache.apps.orEmpty().any { HoverAppsCache.icons[it.pkg] == null }) {
            withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                var acc = HoverAppsCache.icons
                var n = 0
                for (a in HoverAppsCache.apps.orEmpty()) {
                    if (acc[a.pkg] == null) {
                        val b = runCatching { drawableToBitmap(pm.getApplicationIcon(a.pkg)).asImageBitmap() }.getOrNull()
                        if (b != null) acc = acc + (a.pkg to b)
                    }
                    n++
                    if (n % 8 == 0) withContext(Dispatchers.Main) { HoverAppsCache.icons = acc; icons = acc }
                }
                withContext(Dispatchers.Main) { HoverAppsCache.icons = acc; icons = acc }
            }
        }
    }
    val shown = remember(apps, query) {
        val l = apps.orEmpty()
        if (query.isBlank()) l else l.filter { it.name.contains(query, true) || it.pkg.contains(query, true) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // search box, like 0.8.5's 搜索手机应用…
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = HP_TEXT, fontSize = 12.sp),
            cursorBrush = SolidColor(HP_ACCENT),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HP_CHIP)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) Text(hs("搜索手机应用…", "Search phone apps…"), color = HP_DIM, fontSize = 12.sp)
                    inner()
                }
            },
        )
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            if (apps == null) Text(hs("读取中…", "Loading…"), color = HP_DIM, fontSize = 12.sp)
            else if (shown.isEmpty()) Text(hs("（空）", "(empty)"), color = HP_DIM, fontSize = 12.sp)
            shown.forEach { a ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B2230))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    val ico = icons[a.pkg]
                    if (ico != null) Image(ico, null, Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)))
                    else Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(HP_CHIP))
                    Column(Modifier.weight(1f)) {
                        Text(a.name, color = HP_TEXT, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(String.format(java.util.Locale.US, "%.1f MB", a.sizeBytes / 1024.0 / 1024.0), color = HP_DIM, fontSize = 11.sp)
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(HP_CHIP)
                            .clickable(enabled = installing == null && a.pkg !in installed) {
                                installing = a.pkg
                                // installing is blocking (guest shell, pm): never on the main thread
                                scope.launch(Dispatchers.IO) {
                                    val ai = ctx.packageManager.getApplicationInfo(a.pkg, 0)
                                    val o = ApkInstaller.install(ctx, android.net.Uri.fromFile(File(ai.sourceDir)), state.containerId)
                                    withContext(Dispatchers.Main) {
                                        installing = null
                                        if (o is ApkInstaller.Outcome.Installed) {
                                            installed = installed + a.pkg
                                            android.widget.Toast.makeText(ctx, hs("已安装 ", "Installed ") + o.label, android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            android.widget.Toast.makeText(ctx, hs("安装失败", "Install failed"), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                        when {
                            installing == a.pkg -> hs("安装中…", "Installing…")
                            a.pkg in installed -> hs("已安装", "Installed")
                            else -> hs("安装", "Install")
                        },
                            color = HP_ACCENT, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileBadge(label: String, onClick: () -> Unit) {
    Text(
        label, color = HP_TEXT, fontSize = 11.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(HP_CHIP)
            .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 5.dp),
        maxLines = 1,
    )
}

/** One file in the list; the whole row opens a folder, the badge copies a file. */
@Composable
private fun HoverFileRow(name: String, isDir: Boolean, sizeBytes: Long, onOpen: () -> Unit, onCopy: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B2230))
            .clickable(enabled = isDir) { onOpen() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(if (isDir) "📁" else "📄", fontSize = 16.sp)
        Column(Modifier.weight(1f)) {
            Text(name, color = HP_TEXT, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (isDir) hs("文件夹", "Folder") else String.format(java.util.Locale.US, "%.0f KB", sizeBytes / 1024.0),
                color = HP_DIM, fontSize = 11.sp,
            )
        }
        if (isDir) FileBadge(hs("打开", "Open")) { onOpen() } else FileBadge(hs("复制", "Copy")) { onCopy() }
    }
}

/** 0.8.5's two-way file manager: Host→Guest copies a phone file into the guest, Guest→Host pulls one out. */
@Composable
private fun HoverFilesTab(state: DisplayMenuState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val extRoot = remember { android.os.Environment.getExternalStorageDirectory() }
    var hostToGuest by remember { mutableStateOf(true) }
    var hostDir by remember { mutableStateOf(File(extRoot, "Download").takeIf { it.isDirectory } ?: extRoot) }
    var guestDir by remember { mutableStateOf("/sdcard") }
    var targetGuestDir by remember { mutableStateOf("/sdcard/Download") }
    var targetHostDir by remember { mutableStateOf(File(extRoot, "Download")) }
    var hostEntries by remember { mutableStateOf<List<File>>(emptyList()) }
    var guestEntries by remember { mutableStateOf<List<File>>(emptyList()) }
    var tick by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    // /sdcard has hundreds of entries: read on the IO thread and keep what was read; a folder
    // seen before comes back at once. tick++ (refresh) asks again.
    val cache = remember { mutableMapOf<String, List<File>>() }

    fun guestRoot(): File = File(Vm.containerDir(ctx, state.containerId), "root/data/media/0")
    fun guestFile(path: String): File {
        val rel = path.removePrefix("/sdcard").trimStart('/')
        return if (rel.isEmpty()) guestRoot() else File(guestRoot(), rel)
    }

    LaunchedEffect(hostToGuest, hostDir, guestDir, tick) {
        if (hostToGuest) {
            val key = "h:" + hostDir.absolutePath + ":" + tick
            val c = cache[key]
            if (c != null) hostEntries = c else {
                loading = true
                val l = withContext(Dispatchers.IO) {
                    hostDir.listFiles()?.filter { !it.name.startsWith(".") }
                        ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }) ?: emptyList()
                }
                hostEntries = l
                cache[key] = l
                loading = false
            }
        } else {
            val key = "g:" + guestDir + ":" + tick
            val c = cache[key]
            if (c != null) guestEntries = c else {
                loading = true
                val l = withContext(Dispatchers.IO) {
                    guestFile(guestDir).listFiles()?.filter { !it.name.startsWith(".") && it.name != "Android" }
                        ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }) ?: emptyList()
                }
                guestEntries = l
                cache[key] = l
                loading = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Host → Guest | Guest → Host
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0xFF1B2230)).padding(3.dp)) {
            listOf(true to "Host → Guest", false to "Guest → Host").forEach { (flag, label) ->
                val on = hostToGuest == flag
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (on) HP_ACCENT else Color.Transparent)
                        .clickable { hostToGuest = flag; status = null }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (on) Color(0xFF10231E) else HP_DIM, fontSize = 12.sp) }
            }
        }
        if (hostToGuest && !android.os.Environment.isExternalStorageManager()) {
            Text(
                hs("需要“所有文件访问权限”才能列出文件 — 点此授权", "Needs “All files access” to list files — tap to grant"),
                color = HP_ACCENT, fontSize = 12.sp,
                modifier = Modifier.clickable {
                    ctx.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            android.net.Uri.parse("package:" + ctx.packageName))
                    )
                }.padding(2.dp),
            )
        }
        // up + quick folders
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileBadge(hs("↑ 上级", "↑ Up")) {
                if (hostToGuest) hostDir.parentFile?.takeIf { it.path.startsWith(extRoot.path) }?.let { hostDir = it }
                else {
                    val trimmed = guestDir.trimEnd('/')
                    val p = trimmed.substringBeforeLast('/', "")
                    guestDir = if (trimmed.isEmpty() || p.isEmpty()) "/sdcard" else p
                }
            }
            if (hostToGuest) {
                listOf("Download" to File(extRoot, "Download"), "Pictures" to File(extRoot, "Pictures"),
                    "DCIM" to File(extRoot, "DCIM"), "/sdcard" to extRoot)
                    .forEach { (lbl, dir) -> if (dir.isDirectory) FileBadge(lbl) { hostDir = dir } }
            } else {
                listOf("Download" to "/sdcard/Download", "Pictures" to "/sdcard/Pictures", "/sdcard" to "/sdcard")
                    .forEach { (lbl, path) -> FileBadge(lbl) { guestDir = path } }
            }
            FileBadge("↻") { tick++ }
        }
        // from / to
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (hostToGuest) hs("来自: ${hostDir.path.replace(extRoot.path, "/sdcard")}", "From: ${hostDir.path.replace(extRoot.path, "/sdcard")}") else hs("来自: $guestDir", "From: $guestDir"),
                color = HP_DIM, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (hostToGuest) {
                val alt = if (targetGuestDir == "/sdcard/Download") "/sdcard/Host" else "/sdcard/Download"
                FileBadge(hs("到: ${targetGuestDir.substringAfterLast('/')}", "To: ${targetGuestDir.substringAfterLast('/')}")) { targetGuestDir = alt }
            } else {
                FileBadge(hs("到: ${targetHostDir.name}", "To: ${targetHostDir.name}")) { targetHostDir = File(extRoot, "Download") }
            }
        }
        status?.let { Text(it, color = HP_ACCENT, fontSize = 11.sp) }
        // Lazy: /sdcard holds hundreds of entries; only the visible rows are composed.
        LazyColumn(Modifier.fillMaxWidth().height(250.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (loading) item { Text(hs("读取中…", "Loading…"), color = HP_DIM, fontSize = 12.sp) }
            if (hostToGuest) {
                if (hostEntries.isEmpty() && !loading) item { Text(hs("文件夹为空（或无存储权限）", "Folder is empty (or no storage access)"), color = HP_DIM, fontSize = 12.sp) }
                items(hostEntries, key = { it.absolutePath }) { f ->
                    HoverFileRow(f.name, f.isDirectory, f.length(), onOpen = { hostDir = f }, onCopy = {
                        status = hs("正在复制 ${f.name} → $targetGuestDir…", "Copying ${f.name} → $targetGuestDir…")
                        scope.launch(Dispatchers.IO) {
                            val r = runCatching {
                                val dst = guestFile(targetGuestDir).apply { mkdirs() }
                                f.copyTo(File(dst, f.name), overwrite = true)
                            }
                            withContext(Dispatchers.Main) {
                                status = if (r.isSuccess) hs("已复制 → $targetGuestDir", "Copied → $targetGuestDir") else hs("复制失败：${r.exceptionOrNull()?.message?.take(60)}", "Copy failed: ${r.exceptionOrNull()?.message?.take(60)}")
                                tick++
                            }
                        }
                    })
                }
            } else {
                if (guestEntries.isEmpty() && !loading) item { Text(hs("文件夹为空", "Folder is empty"), color = HP_DIM, fontSize = 12.sp) }
                items(guestEntries, key = { it.absolutePath }) { f ->
                    HoverFileRow(f.name, f.isDirectory, f.length(), onOpen = { guestDir = "/sdcard/" + f.name }, onCopy = {
                        status = hs("正在复制 ${f.name} → 手机 Download…", "Copying ${f.name} → phone Download…")
                        scope.launch(Dispatchers.IO) {
                            val r = runCatching {
                                targetHostDir.mkdirs()
                                f.copyTo(File(targetHostDir, f.name), overwrite = true)
                            }
                            withContext(Dispatchers.Main) {
                                status = if (r.isSuccess) hs("已保存 → ${targetHostDir.path.replace(extRoot.path, "/sdcard")}", "Saved → ${targetHostDir.path.replace(extRoot.path, "/sdcard")}") else hs("复制失败：${r.exceptionOrNull()?.message?.take(60)}", "Copy failed: ${r.exceptionOrNull()?.message?.take(60)}")
                                tick++
                            }
                        }
                    })
                }
            }
        }
    }
}

@Composable
private fun HoverToolRow(icon: ImageVector, accent: Color, title: String, subtitle: String, action: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B2230))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(17.dp), tint = accent)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = HP_TEXT, fontSize = 13.sp)
            Text(subtitle, color = HP_DIM, fontSize = 11.sp)
        }
        Text(action, color = HP_ACCENT, fontSize = 12.sp)
    }
}

private fun readHoverDiagnostics(containerId: String, ctx: android.content.Context): String {
    val dir = Vm.containerDir(ctx, containerId)
    fun tail(f: File, n: Int): String =
        if (!f.exists()) hs("（无）", "(none)") else f.readText().lines().takeLast(n).joinToString("\n")
    fun proc(p: String): String = runCatching { File(p).readText().trim() }.getOrDefault("?")
    val c = Library.containers(ctx.filesDir).firstOrNull { it.id == containerId }
    return buildString {
        appendLine(hs("== Nestbox 诊断 ==", "== Nestbox diagnostics =="))
        appendLine("Android ${c?.androidApi ?: "?"} · ${c?.name ?: containerId}")
        val upMs = android.os.SystemClock.elapsedRealtime()
        appendLine("uptime: ${upMs / 3600000}h ${(upMs % 3600000) / 60000}m")
        appendLine("load: ${proc("/proc/loadavg").let { if (it == "?") "n/a" else it }}")
        appendLine()
        appendLine(hs("== 引擎日志 ==", "== Engine logs =="))
        appendLine("== supervisor.log ==")
        appendLine(tail(File(dir, "log/supervisor.log"), 40))
        appendLine()
        appendLine(hs("== 内核日志 (kmsg.log) ==", "== Kernel log (kmsg.log) =="))
        appendLine(tail(File(dir, "log/kmsg.log"), 80))
    }
}

@Composable
private fun DiagView(
    text: String, ctx: android.content.Context,
    onClose: () -> Unit, onReload: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(hs("客户机诊断", "Guest diagnostics"), color = HP_TEXT, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
            FileBadge(hs("关闭", "Close")) { onClose() }
        }
        Box(
            Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF151A22)).padding(8.dp),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(text, color = HP_TEXT, fontSize = 10.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Color(0xFF3D6AE0))
                    .clickable {
                        ctx.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText(hs("Nestbox 诊断", "Nestbox diagnostics"), text))
                    }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(hs("复制", "Copy"), color = Color.White, fontSize = 13.sp) }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(HP_CHIP)
                    .clickable(onClick = onReload).padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(hs("重新加载", "Reload"), color = HP_TEXT, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun HoverToolsTab(state: DisplayMenuState, actions: DisplayMenuActions, close: () -> Unit, askStop: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var diag by remember { mutableStateOf<String?>(null) }

    fun reloadDiag() {
        scope.launch(Dispatchers.IO) {
            val t = readHoverDiagnostics(state.containerId, ctx)
            withContext(Dispatchers.Main) { diag = t }
        }
    }

    if (diag != null) {
        DiagView(diag!!, ctx, onClose = { diag = null }, onReload = { reloadDiag() })
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HoverToolRow(NbIcons.Screenshot, Color(0xFFFFB74D), hs("截取画面", "Capture screen"), hs("截取客户机画面 → PNG", "Capture the guest screen → PNG"), hs("截图", "Capture")) { close(); actions.screenshot() }
        HoverToolRow(NbIcons.Stats, Color(0xFF7FD6C2), hs("统计", "Stats"), hs("内存、处理器与存储", "Memory, CPU and storage"), hs("查看", "View")) { close(); actions.stats() }
        HoverToolRow(NbIcons.Speed, Color(0xFF7FD6C2), "Trinity FPS HUD", hs("覆盖层可见", "Overlay visible"), if (state.fpsHud) "ON" else "OFF") { actions.toggleFpsHud() }
        HoverToolRow(Icons.Filled.Settings, Color(0xFF93A0AD), hs("设置", "Settings"), hs("虚拟机设置", "Virtual phone settings"), hs("打开", "Open")) { close(); actions.openSettings() }
        HoverToolRow(HoverCopyIcon, Color(0xFF7FD6C2), hs("剪贴板同步", "Clipboard sync"), hs("主机 → 客户机 文本", "Phone → guest text"), hs("发送", "Send")) {
            val text = ctx.getSystemService(android.content.ClipboardManager::class.java)
                ?.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(ctx)?.toString()
            if (text.isNullOrEmpty()) status = hs("手机剪贴板是空的", "Phone clipboard is empty")
            else {
                VmClient.offerClipboard(state.containerId, text)
                status = hs("已发送到客户机剪贴板", "Sent to the guest clipboard")
            }
        }
        HoverToolRow(HoverBugIcon, Color(0xFF8AB4FF), hs("客户机诊断", "Guest diagnostics"), hs("引擎日志与内核日志", "Engine log and kernel log"), hs("查看", "View")) { reloadDiag() }
        status?.let { Text(it, color = HP_ACCENT, fontSize = 11.sp) }
    }
}

private fun drawableToBitmap(d: android.graphics.drawable.Drawable): android.graphics.Bitmap {
    val size = 96
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    d.setBounds(0, 0, size, size)
    d.draw(c)
    return bmp
}
