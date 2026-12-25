package org.nestbox.app

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.nestbox.app.adb.PairState
import org.nestbox.app.adb.PairingService
import org.nestbox.app.adb.ProcessLimit
import kotlin.concurrent.thread

/**
 * The phone check (card K6). Opens by itself on the app's first start, and
 * from the home screen afterwards. Root and Shizuku are used only when the
 * user taps their buttons.
 */
class ChecksActivity : ComponentActivity() {
    companion object {
        const val EXTRA_FIRST_RUN = "firstRun"
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageStore.wrap(newBase))
    }

    private var state by mutableStateOf(ChecksState())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        state = state.copy(firstRun = intent.getBooleanExtra(EXTRA_FIRST_RUN, false))
        setContent {
            NestboxTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ChecksScreen(state, actions)
                }
            }
        }
        lifecycleScope.launch {
            ProcessLimit.state.collect { pair ->
                state = state.copy(pair = pair)
                if (pair is PairState.Done) {
                    state = state.copy(message = appString(R.string.checks_limit_lifted))
                    recheck()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (recreateIfLanguageChanged()) return
        // Also after the battery dialog or Shizuku's own screen.
        recheck()
    }

    private fun recheck() {
        thread(name = "nb-checks") {
            val checks = DeviceChecks.evaluate(DeviceProbe.facts(this), AppLanguageStore.effective(this))
            val root = RootShell.available()
            val shizuku = ShizukuShell.state(this)
            runOnUiThread { state = state.copy(checks = checks, root = root, shizuku = shizuku) }
        }
    }

    private val actions = object : ChecksActions {
        override fun shell(check: DeviceChecks.Id, via: Via, fix: Boolean) {
            if (via == Via.SHIZUKU) {
                when (ShizukuShell.state(this@ChecksActivity)) {
                    ShizukuShell.State.NOT_INSTALLED -> return
                    ShizukuShell.State.NOT_RUNNING -> {
                        state = state.copy(message = appString(R.string.checks_shizuku_not_running))
                        packageManager.getLaunchIntentForPackage(ShizukuShell.PACKAGE)?.let { startActivity(it) }
                        return
                    }
                    ShizukuShell.State.NO_PERMISSION -> {
                        ShizukuShell.requestPermission { granted ->
                            if (granted) shell(check, via, fix)
                            else state = state.copy(message = appString(R.string.checks_shizuku_no_permission))
                        }
                        return
                    }
                    ShizukuShell.State.READY -> {}
                }
            }
            state = state.copy(busy = true, message = null)
            thread(name = "nb-checks-shell") {
                val message = runShell(via, fix)
                val checks = DeviceChecks.evaluate(DeviceProbe.facts(this@ChecksActivity), AppLanguageStore.effective(this@ChecksActivity))
                runOnUiThread { state = state.copy(busy = false, message = message, checks = checks) }
            }
        }

        override fun copyCommands(text: String) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb commands", text))
            Toast.makeText(this@ChecksActivity, appString(R.string.checks_copied), Toast.LENGTH_SHORT).show()
        }

        override fun startPairing() {
            if (ProcessLimit.state.value !is PairState.Working) ProcessLimit.reset()
            PairingService.start(this@ChecksActivity)
            state = state.copy(pairing = true)
            // HyperOS: Developer options, pointed at the Wireless debugging switch
            // (same deep link as the 0.8.5 reference's XiaomiIntents.wirelessDebugging).
            val key = "toggle_adb_wireless"
            val wireless = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", key)
                .putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", key) })
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(wireless)
            } catch (_: Exception) {
                try { startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) } catch (_: Exception) {}
            }
        }

        override fun submitPairingCode(code: String) {
            lifecycleScope.launch { ProcessLimit.pairAndFix(this@ChecksActivity, code) }
        }

        override fun cancelPairing() {
            PairingService.stop(this@ChecksActivity)
            ProcessLimit.reset()
            state = state.copy(pairing = false)
        }

        @SuppressLint("BatteryLife") // The guest is a long-running service the user started.
        override fun requestBatteryExemption() {
            val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            try {
                startActivity(ask)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        override fun recheck() = this@ChecksActivity.recheck()

        override fun done() {
            DeviceProbe.markSeen(this@ChecksActivity)
            finish()
        }
    }

    /** Off the main thread. What to tell the user. */
    private fun runShell(via: Via, fix: Boolean): String {
        val shell: PrivilegedShell = when (via) {
            Via.ROOT -> RootShell
            Via.SHIZUKU -> {
                if (!ShizukuShell.connect(this)) return appString(R.string.checks_shizuku_no_helper)
                ShizukuShell
            }
        }
        try {
            if (fix) {
                for (cmd in DeviceChecks.phantomCommands(android.os.Build.VERSION.SDK_INT)) {
                    val r = shell.run(cmd)
                    if (r.exit != 0) {
                        return appString(R.string.checks_command_failed, cmd, r.exit, r.output.trim().take(200))
                    }
                }
            }
            val p = DeviceProbe.readPrivileged(this, shell)
            return when {
                !p.read -> if (via == Via.ROOT) appString(R.string.checks_root_not_granted) else appString(R.string.checks_setting_not_read)
                fix -> appString(R.string.checks_limit_lifted)
                else -> appString(R.string.checks_read)
            }
        } catch (e: Exception) {
            return appString(R.string.checks_did_not_work, e.message.orEmpty())
        } finally {
            if (via == Via.SHIZUKU) ShizukuShell.disconnect()
        }
    }
}
