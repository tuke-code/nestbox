package org.nestbox.app

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
private enum class HoverTab(val label: String) { Info("系统"), Apps("应用"), Files("文件"), Tools("工具") }

private val HP_BG = Color(0xF2151922)
private val HP_LINE = Color(0xFF2A3340)
private val HP_ACCENT = Color(0xFF7FD6C2)
private val HP_TEXT = Color(0xFFE8EDF2)
private val HP_DIM = Color(0xFF93A0AD)
private val HP_CHIP = Color(0xFF232D3A)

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
                    state.name.ifEmpty { "虚拟机" },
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
        InfoRow("系统", listOfNotNull(
            if (state.androidApi > 0) "Android ${state.androidApi}" else null,
            state.name.ifEmpty { null },
        ).joinToString(" · ").ifEmpty { "—" })
        InfoRow("显示", if (scr != null) "${scr.width}×${scr.height} · ${scr.dpi} dpi" else "—")
        InfoRow("渲染", when {
            state.gpu -> "手机 GPU"
            state.rendered -> "SwiftShader（CPU）"
            else -> "系统软件渲染"
        })
        InfoRow("CPU · 内存上限", "${Runtime.getRuntime().availableProcessors()} 核 · ${mi.totalMem / 1024 / 1024 / 1024} GB")
        InfoRow("实时 FPS", if (state.fps >= 0) "${state.fps}" else "—")
        InfoRow("虚拟机内存", if (memGb >= 0) String.format(java.util.Locale.US, "%.2f GB", memGb) else "—")
        InfoRow("主机温度", if (tempC >= 0) "${tempC}°C" else "—")
        InfoRow("手机", "${Build.MANUFACTURER} ${Build.MODEL} · ${Build.SOC_MODEL}")
        InfoRow("引擎", "Nestbox 0.5.0")
        Spacer(Modifier.size(2.dp))
        // Order asked for: 返回控制台(返回 NestBox)、返回、主屏幕、最近任务、停止虚拟机，
        // then 音量+、音量−、电源.
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ActionChip("控制台") { close(); actions.backToNestbox() }
            ActionChip("返回") { close(); actions.guestKey(GuestKeys.BACK) }
            ActionChip("主屏幕") { close(); actions.guestKey(GuestKeys.HOME) }
            if (state.hasRecentsKey) {
                ActionChip("最近任务") { close(); actions.guestKey(GuestKeys.APP_SWITCH) }
            }
            ActionChip("停止", fg = Color(0xFFFF8A80)) { askStop() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionChip("音量 ＋", Modifier.weight(1f)) { actions.guestKey(115) }
            ActionChip("音量 −", Modifier.weight(1f)) { actions.guestKey(114) }
            ActionChip("电源", Modifier.weight(1f)) { actions.guestKey(116) }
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

private data class HostAppItem(
    val pkg: String, val name: String, val sizeBytes: Long,
    val icon: androidx.compose.ui.graphics.ImageBitmap?,
)

@Composable
private fun HoverAppsTab(state: DisplayMenuState, actions: DisplayMenuActions, close: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<HostAppItem>?>(null) }
    var query by remember { mutableStateOf("") }
    var installing by remember { mutableStateOf<String?>(null) }
    var installed by remember { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(i, 0).mapNotNull { it.activityInfo?.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != ctx.packageName }
                .map { ai ->
                    HostAppItem(
                        ai.packageName, pm.getApplicationLabel(ai).toString(),
                        File(ai.sourceDir).length(),
                        runCatching { drawableToBitmap(pm.getApplicationIcon(ai)).asImageBitmap() }.getOrNull(),
                    )
                }.sortedBy { it.name.lowercase() }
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
                    if (query.isEmpty()) Text("搜索手机应用…", color = HP_DIM, fontSize = 12.sp)
                    inner()
                }
            },
        )
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            if (apps == null) Text("读取中…", color = HP_DIM, fontSize = 12.sp)
            else if (shown.isEmpty()) Text("（空）", color = HP_DIM, fontSize = 12.sp)
            shown.forEach { a ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B2230))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    if (a.icon != null) Image(a.icon, null, Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)))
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
                                            android.widget.Toast.makeText(ctx, "已安装 " + o.label, android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            android.widget.Toast.makeText(ctx, "安装失败", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                        when {
                            installing == a.pkg -> "安装中…"
                            a.pkg in installed -> "已安装"
                            else -> "安装"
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
private fun HoverFilesTab(state: DisplayMenuState) {
    val ctx = LocalContext.current
    var rel by remember { mutableStateOf("") }
    val root = remember(state.containerId) {
        File(Vm.containerDir(ctx, state.containerId), "root/data/media/0")
    }
    val entries = remember(rel) {
        File(root, rel).listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("/sdcard/${rel}", color = HP_DIM, fontSize = 12.sp, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (rel.isNotEmpty()) Text("上一级", color = HP_ACCENT, fontSize = 12.sp,
                modifier = Modifier.clickable { rel = rel.substringBeforeLast('/', "") }.padding(4.dp))
        }
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            if (entries.isEmpty()) Text("（空）", color = HP_DIM, fontSize = 12.sp)
            entries.forEach { f ->
                Text(
                    (if (f.isDirectory) "[目录] " else "") + f.name +
                        (if (f.isDirectory) "" else "  ${f.length() / 1024} KB"),
                    color = HP_TEXT, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = f.isDirectory) {
                            rel = (if (rel.isEmpty()) f.name else "$rel/${f.name}")
                        }
                        .padding(vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun HoverToolsTab(state: DisplayMenuState, actions: DisplayMenuActions, close: () -> Unit, askStop: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ToolRow("安装应用…") { close(); actions.installApp() }
        ToolRow("截屏") { close(); actions.screenshot() }
        ToolRow("统计") { close(); actions.stats() }
        ToolRow(if (state.fpsHud) "Trinity FPS HUD（覆盖层可见）" else "Trinity FPS HUD") { actions.toggleFpsHud() }
        ToolRow("设置") { close(); actions.openSettings() }
        ToolRow("返回 Nestbox") { close(); actions.backToNestbox() }
        ToolRow("停止", fg = Color(0xFFFF8A80)) { askStop() }
    }
}

@Composable
private fun ToolRow(label: String, fg: Color = HP_TEXT, onClick: () -> Unit) {
    Text(
        label, color = fg, fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
    )
}

private fun drawableToBitmap(d: android.graphics.drawable.Drawable): android.graphics.Bitmap {
    val size = 96
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    d.setBounds(0, 0, size, size)
    d.draw(c)
    return bmp
}
