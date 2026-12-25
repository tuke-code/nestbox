package org.nestbox.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun hwMode(on: Boolean): String = if (on) "宿主真实" else "虚拟数据"

@Composable
private fun HwChip(label: String) {
    Text(
        label, fontSize = 11.sp, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** The device-mapping card of the settings screen: the current modes plus the entry to edit them. */
@Composable
fun DeviceMappingSummary(microphone: Boolean, sensors: Boolean, clipboard: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("设备映射", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "此虚拟机使用独立的设备映射",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HwChip("麦克风 · " + hwMode(microphone))
            HwChip("传感器 · " + hwMode(sensors))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HwChip("电量 · 宿主真实")
            HwChip("剪贴板 · " + hwMode(clipboard))
        }
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("配置设备映射", fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HwRow(
    title: String, detail: String, mode: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(mode, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

/** 0.8.5's device-mapping page, for the mappings this runtime has: mic, sensors, clipboard, battery. */
@Composable
fun DeviceMappingScreen(
    microphone: Boolean, sensors: Boolean, clipboard: Boolean,
    onMicrophone: (Boolean) -> Unit, onSensors: (Boolean) -> Unit, onClipboard: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(topBar = { BackTopBar("设备映射", onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "此虚拟机使用独立的设备映射。点一项切换宿主真实与虚拟数据。",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HwRow(
                "麦克风", "宿主真实：用手机的麦克风录音；虚拟数据：客户机只录到静音", hwMode(microphone),
            ) { onMicrophone(!microphone) }
            HwRow(
                "传感器", "宿主真实：手机的重力、陀螺仪、指南针；虚拟数据：客户机没有传感器", hwMode(sensors),
            ) { onSensors(!sensors) }
            HwRow(
                "剪贴板", "宿主真实：与手机共用剪贴板；虚拟数据：各自独立", hwMode(clipboard),
            ) { onClipboard(!clipboard) }
            HwRow("电量与电池状态", "宿主真实：用手机的电量与充电状态", "宿主真实")
            Text(
                "Wi-Fi、蓝牙、摄像头、GPS、基站、震动在 0.5.0 的运行时里还没有设备桥，暂时不列。",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
