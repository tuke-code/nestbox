package org.nestbox.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import org.json.JSONObject

/** Per-capability host/simulated/off mapping (0.8.5's HardwareProfile, the fields its page edits). */
data class HardwareProfile(
    val cameraMode: String = "host_both",
    val wifiMode: String = "host_mirror",
    val locationMode: String = "host_gps",
    val sensorMode: String = "host",
    val micMode: String = "host",
    val vibrateMode: String = "host",
    val batteryMode: String = "host",
    val bluetoothMode: String = "host",
    val simMode: String = "host_share",
    val batteryLevel: Int = 75,
    val batteryCharging: Boolean = false,
    val gpsLat: Double = 39.9042,
    val gpsLng: Double = 116.4074,
    val gpsAlt: Double = 43.5,
    val gpsAccuracy: Float = 5.0f,
    val wifiVirtualText: String = "ssid=NestBox-WiFi;bssid=02:00:00:4E:42:58;frequency=5180;rssi=-48;security=WPA2\n" +
        "ssid=NestBox-Guest;bssid=02:00:00:4E:42:59;frequency=2437;rssi=-62;security=OPEN",
    val bluetoothVirtualText: String = "name=NestBox;address=02:41:4E:44:56:42;kind=DUAL;rssi=-42;class=0x240404",
    val cellVirtualText: String = "LTE;mcc=460;mnc=01;operator=China Unicom;short=China Unicom;ci=19088743;tac=9029;pci=123;earfcn=37900;band=40;bandwidth=20000;rsrp=-95;rsrq=-8",
) {
    fun modeOf(key: String): String = when (key) {
        "camera" -> when (cameraMode) { "off" -> "off"; "simulated", "stream" -> "simulated"; else -> "host" }
        "mic" -> micMode
        "gps" -> when (locationMode) { "off" -> "off"; "spoof" -> "simulated"; else -> "host" }
        "wifi" -> if (wifiMode == "host_mirror") "host" else wifiMode
        "bluetooth" -> bluetoothMode
        "cell" -> if (simMode == "host_share") "host" else simMode
        "sensors" -> sensorMode
        "vibrate" -> vibrateMode
        "battery" -> batteryMode
        else -> "off"
    }

    fun withMode(key: String, mode: String): HardwareProfile = when (key) {
        "camera" -> copy(cameraMode = when (mode) { "host" -> "host_both"; "simulated" -> "simulated"; else -> "off" })
        "mic" -> copy(micMode = mode)
        "gps" -> copy(locationMode = when (mode) { "host" -> "host_gps"; "simulated" -> "spoof"; else -> "off" })
        "wifi" -> copy(wifiMode = if (mode == "host") "host_mirror" else mode)
        "bluetooth" -> copy(bluetoothMode = mode)
        "cell" -> copy(simMode = if (mode == "host") "host_share" else mode)
        "sensors" -> copy(sensorMode = mode)
        "vibrate" -> copy(vibrateMode = mode)
        "battery" -> copy(batteryMode = mode)
        else -> this
    }
}

/** Persists the device mapping in the container's `hardware.json`. */
object HardwareStore {
    fun load(dir: File): HardwareProfile {
        return try {
            val f = File(dir, "hardware.json")
            if (!f.exists()) return HardwareProfile()
            val j = JSONObject(f.readText())
            val d = HardwareProfile()
            HardwareProfile(
                cameraMode = j.optString("cameraMode", d.cameraMode),
                wifiMode = j.optString("wifiMode", d.wifiMode),
                locationMode = j.optString("locationMode", d.locationMode),
                sensorMode = j.optString("sensorMode", d.sensorMode),
                micMode = j.optString("micMode", d.micMode),
                vibrateMode = j.optString("vibrateMode", d.vibrateMode),
                batteryMode = j.optString("batteryMode", d.batteryMode),
                bluetoothMode = j.optString("bluetoothMode", d.bluetoothMode),
                simMode = j.optString("simMode", d.simMode),
                batteryLevel = j.optInt("batteryLevel", d.batteryLevel),
                batteryCharging = j.optBoolean("batteryCharging", d.batteryCharging),
                gpsLat = j.optDouble("gpsLat", d.gpsLat),
                gpsLng = j.optDouble("gpsLng", d.gpsLng),
                gpsAlt = j.optDouble("gpsAlt", d.gpsAlt),
                gpsAccuracy = j.optDouble("gpsAccuracy", d.gpsAccuracy.toDouble()).toFloat(),
                wifiVirtualText = j.optString("wifiVirtualText", d.wifiVirtualText),
                bluetoothVirtualText = j.optString("bluetoothVirtualText", d.bluetoothVirtualText),
                cellVirtualText = j.optString("cellVirtualText", d.cellVirtualText),
            )
        } catch (_: Throwable) { HardwareProfile() }
    }

    fun save(dir: File, hw: HardwareProfile) {
        try {
            val j = JSONObject()
            j.put("cameraMode", hw.cameraMode); j.put("wifiMode", hw.wifiMode)
            j.put("locationMode", hw.locationMode); j.put("sensorMode", hw.sensorMode)
            j.put("micMode", hw.micMode); j.put("vibrateMode", hw.vibrateMode)
            j.put("batteryMode", hw.batteryMode); j.put("bluetoothMode", hw.bluetoothMode)
            j.put("simMode", hw.simMode); j.put("batteryLevel", hw.batteryLevel)
            j.put("batteryCharging", hw.batteryCharging); j.put("gpsLat", hw.gpsLat)
            j.put("gpsLng", hw.gpsLng); j.put("gpsAlt", hw.gpsAlt); j.put("gpsAccuracy", hw.gpsAccuracy)
            j.put("wifiVirtualText", hw.wifiVirtualText); j.put("bluetoothVirtualText", hw.bluetoothVirtualText)
            j.put("cellVirtualText", hw.cellVirtualText)
            File(dir, "hardware.json").writeText(j.toString())
        } catch (_: Throwable) {}
    }
}

/** A hardware capability: mapped to the phone, simulated, or off. */
data class HwCap(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val current: (HardwareProfile) -> String,
    val set: (HardwareProfile, String) -> HardwareProfile,
    val desc: String,
    val hintHost: String,
    val hintSim: String,
)

val HW_MODES = listOf("host", "simulated", "off")

@Composable
fun hwCaps(): List<HwCap> = listOf(
    HwCap("camera", Icons.Rounded.PhotoCamera, hs("摄像头", "Camera"),
        { it.modeOf("camera") }, { h, m -> h.withMode("camera", m) },
        hs("宿主模式使用手机真实摄像头的画面；虚拟模式提供测试画面。切换后需重启虚拟机，以更新应用识别到的相机能力。", "Host mode uses the phone’s real camera; simulated mode provides a test pattern. Restart the machine after switching so apps refresh the camera capabilities."),
        hs("虚拟机应用可使用宿主摄像头。", "Guest apps can use the host camera."), hs("虚拟模式由 Nestbox 提供测试画面，无需额外设置。", "Simulated mode provides a test pattern from Nestbox; no extra setup.")),
    HwCap("mic", Icons.Rounded.Mic, hs("麦克风", "Microphone"),
        { it.modeOf("mic") }, { h, m -> h.withMode("mic", m) },
        hs("宿主模式使用手机真实麦克风；虚拟模式提供确定的静音 PCM，均通过客户机音频服务提供。", "Host mode uses the phone’s real microphone; simulated mode provides silent PCM, both through the guest audio service."),
        hs("宿主模式使用 Android 公开 API 采集本机麦克风。", "Host mode captures the phone microphone through public Android APIs."), hs("虚拟模式提供静音音频，不需要宿主麦克风。", "Simulated mode provides silent audio; no host microphone is used.")),
    HwCap("gps", Icons.Rounded.LocationOn, hs("GPS 位置", "GPS location"),
        { it.modeOf("gps") }, { h, m -> h.withMode("gps", m) },
        hs("宿主模式使用手机真实定位；虚拟模式使用伪装配置中的位置。", "Host mode uses the phone’s real location; simulated mode uses the location from the spoof profile."),
        hs("虚拟机应用可使用本机的 GPS 定位。", "Guest apps can use this phone’s GPS location."), hs("虚拟模式使用「伪装」页面中选定的位置。", "Simulated mode uses the place selected on the Spoof page.")),
    HwCap("wifi", Icons.Rounded.Wifi, "Wi-Fi",
        { it.modeOf("wifi") }, { h, m -> h.withMode("wifi", m) },
        hs("宿主模式镜像手机的 Wi-Fi 连接与热点列表；虚拟模式提供虚拟的热点数据。", "Host mode mirrors the phone’s Wi-Fi connection and scan list; simulated mode provides virtual access points."),
        hs("虚拟机应用看到本机当前的 Wi-Fi 连接。", "Guest apps see the phone’s current Wi-Fi connection."), hs("虚拟模式由 Nestbox 提供虚拟热点数据。", "Simulated mode provides virtual access point data from Nestbox.")),
    HwCap("bluetooth", Icons.Rounded.Bluetooth, hs("蓝牙", "Bluetooth"),
        { it.modeOf("bluetooth") }, { h, m -> h.withMode("bluetooth", m) },
        hs("宿主模式把本机蓝牙状态与数据转发给虚拟机；虚拟模式提供模拟的蓝牙适配器。", "Host mode forwards the phone’s Bluetooth state and data; simulated mode provides a simulated adapter."),
        hs("虚拟机应用可使用本机的蓝牙。", "Guest apps can use this phone’s Bluetooth."), hs("虚拟模式提供模拟的蓝牙适配器。", "Simulated mode provides a simulated Bluetooth adapter.")),
    HwCap("cell", Icons.Rounded.CellTower, hs("基站", "Cellular"),
        { it.modeOf("cell") }, { h, m -> h.withMode("cell", m) },
        hs("宿主模式读取本机的 SIM 与运营商信息；虚拟模式使用虚拟的 SIM、运营商与信号数据。", "Host mode reads the phone’s SIM and carrier details; simulated mode uses virtual SIM, carrier and signal data."),
        hs("虚拟机应用看到本机真实的 SIM 与信号。", "Guest apps see the phone’s real SIM and signal."), hs("虚拟模式使用虚拟 SIM、运营商与信号数据。", "Simulated mode uses virtual SIM, carrier and signal data.")),
    HwCap("sensors", Icons.Rounded.Sensors, hs("传感器", "Sensors"),
        { it.modeOf("sensors") }, { h, m -> h.withMode("sensors", m) },
        hs("宿主模式转发手机真实的加速度、陀螺仪与磁力计数据；虚拟模式提供固定的传感器数据。", "Host mode forwards the phone’s accelerometer, gyroscope and magnetometer; simulated mode provides fixed sensor data."),
        hs("虚拟机应用可使用本机传感器。", "Guest apps can use this phone’s sensors."), hs("虚拟模式提供固定的传感器数据。", "Simulated mode provides fixed sensor data.")),
    HwCap("vibrate", Icons.Rounded.Vibration, hs("震动", "Vibration"),
        { it.modeOf("vibrate") }, { h, m -> h.withMode("vibrate", m) },
        hs("宿主模式把虚拟机的震动请求转发到手机；虚拟模式只在虚拟机内部模拟震动。", "Host mode forwards vibration requests from the guest to the phone; simulated mode only simulates vibration inside the guest."),
        hs("虚拟机内的震动会传到这台手机。", "Vibration in the guest reaches this phone."), hs("虚拟模式只在虚拟机内部模拟震动，不震动手机。", "Simulated mode only simulates vibration inside the guest.")),
    HwCap("battery", Icons.Rounded.BatteryStd, hs("电量与电池状态", "Battery"),
        { it.modeOf("battery") }, { h, m -> h.withMode("battery", m) },
        hs("宿主模式同步手机真实电量、温度与充电状态；虚拟模式提供固定的电池数据。", "Host mode syncs the phone’s real level, temperature and charging state; simulated mode provides fixed battery data."),
        hs("虚拟机内的电量与充电状态跟随这台手机。", "Battery level and charging in the guest follow this phone."), hs("虚拟模式提供固定的电量与充电状态。", "Simulated mode provides a fixed battery level and charging state.")),
)

@Composable
fun modeLabel(mode: String): String = when (mode) {
    "host" -> hs("宿主真实", "Host")
    "simulated" -> hs("虚拟数据", "Simulated")
    else -> hs("已禁用", "Off")
}

@Composable
fun modeLabelColor(mode: String): Color = when (mode) {
    "host" -> Color(0xFF1F9D74)
    "simulated" -> Color(0xFF3D6AE0)
    else -> Color(0xFF8A94A6)
}

/** The 0.8.5-style summary card on the settings screen: all nine mappings at a glance. */
@Composable
fun DeviceMappingSummary(hw: HardwareProfile, onClick: () -> Unit) {
    val caps = hwCaps()
    val order = listOf("wifi", "bluetooth", "camera", "mic", "gps", "cell", "vibrate", "sensors", "battery")
    val ordered = order.mapNotNull { k -> caps.firstOrNull { it.key == k } }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(hs("设备映射", "Device mapping"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(hs("此虚拟机使用独立的设备映射", "This machine uses its own device mapping"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (chunk in ordered.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chunk.forEach { cap ->
                    val mode = cap.current(hw)
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        androidx.compose.material3.Icon(
                            cap.icon, null, Modifier.size(14.dp), tint = modeLabelColor(mode),
                        )
                        Text("${cap.title} · ${modeLabel(mode)}", fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    Icons.Rounded.Tune, null, Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(hs("配置设备映射", "Configure device mapping"), fontSize = 14.sp)
                Text(hs("摄像头、麦克风、GPS、Wi-Fi、蓝牙、基站、传感器、震动与电量", "Camera, mic, GPS, Wi-Fi, Bluetooth, cellular, sensors, vibration and battery"), fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HardwareScreen(hw: HardwareProfile, machineName: String, onChange: (HardwareProfile) -> Unit, onBack: () -> Unit) {
    var editing by remember { mutableStateOf<HwCap?>(null) }
    val caps = hwCaps()
    val hostCount = caps.count { it.current(hw) == "host" }
    val simCount = caps.count { it.current(hw) == "simulated" }
    val offCount = caps.count { it.current(hw) == "off" }
    Scaffold(topBar = { BackTopBar(hs("设备映射", "Device mapping"), onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(machineName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(hs("作用范围", "Scope"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(hs("只作用于「$machineName」，不影响其他虚拟机。", "Applies only to \u201c$machineName\u201d; other machines are not affected."), fontSize = 13.sp)
                Text(hs("真实模式使用 Android 公开 API；虚拟模式由 Nestbox 硬件桥提供。", "Real mode uses public Android APIs; virtual mode is provided by the Nestbox hardware bridge."), fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(hs("宿主真实 $hostCount", "Host $hostCount"), fontSize = 12.sp, color = modeLabelColor("host"))
                    Text(hs("虚拟数据 $simCount", "Simulated $simCount"), fontSize = 12.sp, color = modeLabelColor("simulated"))
                    Text(hs("已禁用 $offCount", "Off $offCount"), fontSize = 12.sp, color = modeLabelColor("off"))
                }
                Row(
                    Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(50))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                        .clickable { onChange(HardwareProfile()) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(hs("恢复为默认映射", "Restore default mapping"), fontSize = 14.sp)
                }
            }
            Text(hs("系统数据映射 · 点按卡片调整", "System data mapping · tap a card to adjust"), fontSize = 13.sp)
            for (row in caps.chunked(3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { cap -> HwCard(cap, hw, Modifier.weight(1f)) { editing = cap } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(hs("若未授予 Nestbox 对应权限，将保留原来的模式。", "Without the matching Nestbox permission, the previous mode is kept."), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
    editing?.let { cap ->
        HwModeSheet(cap, hw, onApply = { newHw -> onChange(newHw); editing = null }, onDismiss = { editing = null })
    }
}

@Composable
private fun HwCard(cap: HwCap, hw: HardwareProfile, modifier: Modifier, onClick: () -> Unit) {
    val mode = cap.current(hw)
    val color = modeLabelColor(mode)
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, if (mode == "off") MaterialTheme.colorScheme.outline else color.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(cap.icon, null, Modifier.size(22.dp), tint = color) }
            Text(cap.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.fillMaxWidth())
            Text(modeLabel(mode), fontSize = 11.sp, color = color, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HwModeSheet(cap: HwCap, hw: HardwareProfile, onApply: (HardwareProfile) -> Unit, onDismiss: () -> Unit) {
    var pending by remember(cap.key) { mutableStateOf(cap.current(hw)) }
    var draft by remember(cap.key) { mutableStateOf(hw) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(cap.title, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text(cap.desc, fontSize = 13.sp)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                HW_MODES.forEach { mode ->
                    val selected = mode == pending
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (selected) modeLabelColor(mode) else Color.Transparent)
                            .clickable { pending = mode },
                        contentAlignment = Alignment.Center,
                    ) { Text(modeLabel(mode), fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            if (pending == "simulated") {
                when (cap.key) {
                    "gps" -> GpsFields(draft) { change -> draft = change(draft) }
                    "wifi" -> VirtualTextFields(hs("每行一个 Wi-Fi", "One Wi-Fi per line"), draft.wifiVirtualText,
                        hs("字段以分号分隔：ssid、bssid、frequency、rssi、security（OPEN/WPA2/WPA3）。", "Fields are separated by semicolons: ssid, bssid, frequency, rssi, security (OPEN/WPA2/WPA3).")) { draft = draft.copy(wifiVirtualText = it) }
                    "bluetooth" -> VirtualTextFields(hs("每行一个蓝牙设备", "One Bluetooth device per line"), draft.bluetoothVirtualText,
                        hs("字段：name、address、kind（CLASSIC/LE/DUAL）、rssi、class（十六进制）。", "Fields: name, address, kind (CLASSIC/LE/DUAL), rssi, class (hex).")) { draft = draft.copy(bluetoothVirtualText = it) }
                    "cell" -> VirtualTextFields(hs("每行一个基站", "One cell per line"), draft.cellVirtualText,
                        hs("支持 GSM/WCDMA/TDSCDMA/LTE/NR；字段以分号分隔。", "Supports GSM/WCDMA/TDSCDMA/LTE/NR; fields separated by semicolons.")) { draft = draft.copy(cellVirtualText = it) }
                    "battery" -> BatteryFields(draft) { change -> draft = change(draft) }
                    else -> Text(hs("虚拟模式由 Nestbox 提供确定的数据，无需额外设置。", "Simulated mode provides deterministic data from Nestbox; no extra setup."), fontSize = 12.sp)
                }
            } else {
                Text(if (pending == "host") cap.hintHost else hs("已禁用：虚拟机中的应用看不到这项能力。", "Off: apps in the guest cannot see this capability."), fontSize = 12.sp)
            }
            Box(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { onApply(cap.set(draft, pending)) },
                contentAlignment = Alignment.Center,
            ) { Text(hs("完成", "Done"), color = MaterialTheme.colorScheme.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun HwField(label: String, value: String, onChange: (String) -> Unit, singleLine: Boolean = true, keyboard: KeyboardType = KeyboardType.Text) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(keyboardType = if (singleLine) keyboard else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth().heightIn(min = if (singleLine) 48.dp else 120.dp)
                .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun VirtualTextFields(label: String, value: String, hint: String, onChange: (String) -> Unit) {
    HwField(label, value, onChange, singleLine = false)
    Text(hint, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun GpsFields(hw: HardwareProfile, onChange: ((HardwareProfile) -> HardwareProfile) -> Unit) {
    var lat by remember { mutableStateOf(hw.gpsLat.toString()) }
    var lng by remember { mutableStateOf(hw.gpsLng.toString()) }
    var alt by remember { mutableStateOf(hw.gpsAlt.toString()) }
    var acc by remember { mutableStateOf(hw.gpsAccuracy.toString()) }
    Text(hs("虚拟 GPS 固定位置", "Virtual GPS fixed position"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
    HwField(hs("纬度（-90..90）", "Latitude (-90..90)"), lat, { lat = it; it.toDoubleOrNull()?.takeIf { v -> v in -90.0..90.0 }?.let { v -> onChange { it.copy(gpsLat = v) } } }, keyboard = KeyboardType.Decimal)
    HwField(hs("经度（-180..180）", "Longitude (-180..180)"), lng, { lng = it; it.toDoubleOrNull()?.takeIf { v -> v in -180.0..180.0 }?.let { v -> onChange { it.copy(gpsLng = v) } } }, keyboard = KeyboardType.Decimal)
    HwField(hs("海拔（米）", "Altitude (m)"), alt, { alt = it; it.toDoubleOrNull()?.takeIf { v -> v in -1000.0..10000.0 }?.let { v -> onChange { it.copy(gpsAlt = v) } } }, keyboard = KeyboardType.Decimal)
    HwField(hs("精度半径（米）", "Accuracy radius (m)"), acc, { acc = it; it.toFloatOrNull()?.takeIf { v -> v in 1f..500f }?.let { v -> onChange { it.copy(gpsAccuracy = v) } } }, keyboard = KeyboardType.Decimal)
}

@Composable
private fun BatteryFields(hw: HardwareProfile, onChange: ((HardwareProfile) -> HardwareProfile) -> Unit) {
    Text(hs("虚拟电量", "Virtual battery level"), fontSize = 14.sp, fontWeight = FontWeight.Medium)
    Text("${hw.batteryLevel}%", fontSize = 13.sp)
    Slider(value = hw.batteryLevel.toFloat(),
        onValueChange = { onChange { h -> h.copy(batteryLevel = it.toInt().coerceIn(1, 100)) } },
        valueRange = 1f..100f)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(hs("虚拟充电状态", "Virtual charging state"), fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Switch(checked = hw.batteryCharging, onCheckedChange = { onChange { h -> h.copy(batteryCharging = it) } })
    }
}
