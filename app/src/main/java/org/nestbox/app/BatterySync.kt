package org.nestbox.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import java.io.File
import java.io.IOException

/**
 * Gives the guest the phone's battery (docs/specs/container-layout.md
 * section 2.3). The supervisor serves the container's `power_supply`
 * directory as the guest's `/sys/class/power_supply`, which the guest's
 * healthd polls every minute; this keeps its files at the phone's values,
 * from the phone's battery broadcasts. Runs in the `:vm` process while a
 * guest runs.
 */
object BatterySync {
    private const val TAG = "NestboxBattery"

    private var receiver: BroadcastReceiver? = null
    /** The last host battery broadcast; also the value used while the mapping is "host". */
    @Volatile private var lastIntent: Intent? = null
    /** Polls hardware.json while a guest runs, so a device-mapping change reaches it without a reboot. */
    private var poller: Thread? = null
    @Volatile private var polling = false

    /** Writes the current values, then follows changes. Main thread. */
    fun connect(context: Context, containerDir: File) {
        disconnect(context)
        val dir = File(containerDir, "power_supply")
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                lastIntent = intent
                write(dir, containerDir, intent)
            }
        }
        // The broadcast is sticky: the current state comes back at once.
        val now = context.applicationContext.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        receiver = r
        lastIntent = now
        if (now != null) write(dir, containerDir, now)
        else write(dir, containerDir, null)
        polling = true
        poller = Thread({
            while (polling) {
                try {
                    Thread.sleep(2_000)
                } catch (_: InterruptedException) {
                    break
                }
                if (polling) write(dir, containerDir, lastIntent)
            }
        }, "nb-battery").apply { isDaemon = true; start() }
    }

    /** Main thread. The files keep the last values. */
    fun disconnect(context: Context) {
        polling = false
        poller?.interrupt()
        poller = null
        lastIntent = null
        val r = receiver ?: return
        receiver = null
        try {
            context.applicationContext.unregisterReceiver(r)
        } catch (_: IllegalArgumentException) {
        }
    }

    @Synchronized
    private fun write(dir: File, containerDir: File, intent: Intent?) {
        // The device mapping (设备映射 → 电量与电池状态): host = the phone's battery,
        // simulated = the fixed level/charging from hardware.json, off = no battery.
        val hw = HardwareStore.load(containerDir)
        val files = when (hw.batteryMode) {
            "simulated" -> simulatedFiles(hw)
            "off" -> offFiles()
            else -> if (intent != null) files(intent) else return
        }
        for ((supply, map) in files) {
            val d = File(dir, supply)
            d.mkdirs()
            for ((name, value) in map) put(File(d, name), value)
        }
    }

    private fun simulatedFiles(hw: HardwareProfile): Map<String, Map<String, String>> = mapOf(
        "ac" to mapOf("type" to "Mains", "online" to "1"),
        "usb" to mapOf("type" to "USB", "online" to "0"),
        "battery" to mapOf(
            "type" to "Battery", "present" to "1",
            "status" to if (hw.batteryCharging) "Charging" else "Discharging",
            "health" to "Good", "capacity" to hw.batteryLevel.toString(),
            "technology" to "Li-ion", "voltage_now" to "3800000", "temp" to "250",
        ),
    )

    private fun offFiles(): Map<String, Map<String, String>> = mapOf(
        "ac" to mapOf("type" to "Mains", "online" to "1"),
        "usb" to mapOf("type" to "USB", "online" to "0"),
        "battery" to mapOf(
            "type" to "Battery", "present" to "0",
            "status" to "Unknown", "health" to "Unknown", "capacity" to "0",
            "technology" to "Li-ion", "voltage_now" to "0", "temp" to "250",
        ),
    )

    /** The kernel's power supply files for the phone's state [intent]. */
    internal fun files(intent: Intent): Map<String, Map<String, String>> {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val capacity = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else 100
        // The guest is always on mains power (the phone powers it): its
        // screen then stays on like an emulator's (Settings' "stay awake
        // while plugged in", which the images set), where on battery it would
        // turn off after a minute and not wake on touch. A discharging
        // phone is a plugged-in battery that does not charge.
        val status = when (intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING,
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
            else -> "Unknown"
        }
        val health = when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Unspecified failure"
            else -> "Unknown"
        }
        val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) // mV
        val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) // 0.1 degree C
        val technology = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() } ?: "Li-ion"
        return mapOf(
            "ac" to mapOf("type" to "Mains", "online" to "1"),
            "usb" to mapOf("type" to "USB", "online" to "0"),
            "battery" to mapOf(
                "type" to "Battery",
                "present" to if (intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) "1" else "0",
                "status" to status,
                "health" to health,
                "capacity" to capacity.toString(),
                "technology" to technology,
                "voltage_now" to (voltage * 1000L).toString(),
                "temp" to temp.toString(),
            ),
        )
    }

    /** Replaces [f] whole, so the guest never reads half a value. */
    private fun put(f: File, value: String) {
        val text = value + "\n"
        try {
            if (f.exists() && f.readText() == text) return
            val tmp = File(f.parentFile, ".${f.name}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(f)) throw IOException("rename to $f failed")
        } catch (e: IOException) {
            Log.w(TAG, "cannot write $f: $e")
        }
    }
}
