package org.nestbox.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.concurrent.thread

/** One virtual phone's settings (cards K7, K8) and its log export (K7). */
class SettingsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_CONTAINER = "container"
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageStore.wrap(newBase))
    }

    override fun onResume() {
        super.onResume()
        recreateIfLanguageChanged()
    }

    private lateinit var id: String
    private var state by mutableStateOf<SettingsState?>(null)

    /** A save waiting for the answer to the microphone permission. */
    private var pendingSave: (() -> Unit)? = null

    private val askMicrophone = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingSave?.invoke()
        pendingSave = null
    }

    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) export(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.getStringExtra(EXTRA_CONTAINER) ?: Vm.DEFAULT_CONTAINER
        setContent {
            NestboxTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    state?.let { SettingsScreen(it, actions, Modifier.safeDrawingPadding()) }
                }
            }
        }
        reload(null)
    }

    private fun reload(message: String?) {
        thread(name = "nb-settings") {
            val c = Library.containers(filesDir).firstOrNull { it.id == id }
            val running = Vm.isRunning(this, id)
            runOnUiThread {
                if (c == null) {
                    finish()
                } else {
                    state = SettingsState(
                        c, running, message = message, hostScreen = Library.Screen.host(this),
                        host32Bit = Vm.host32Bit, canTranslate32 = Vm.canTranslate32(this),
                        language = AppLanguageStore.get(this),
                    )
                }
            }
        }
    }

    private fun export(uri: Uri) {
        state = state?.copy(exporting = true, message = null)
        thread(name = "nb-log-export") {
            val message = try {
                val out = contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException(appString(R.string.settings_cannot_open_file))
                val names = LogExport.write(this, id, out)
                appString(R.string.settings_message_export_saved, names.size)
            } catch (e: Exception) {
                appString(R.string.settings_message_not_saved, e.message.orEmpty())
            }
            runOnUiThread { state = state?.copy(exporting = false, message = message) }
        }
    }

    private val actions = object : SettingsActions {
        override fun save(name: String, settings: Library.Settings, screen: Library.Screen) {
            // The microphone needs the permission; Android asks the user.
            if (settings.microphone && !Vm.mayRecord(this@SettingsActivity)) {
                pendingSave = {
                    if (Vm.mayRecord(this@SettingsActivity)) {
                        store(name, settings, screen, appString(R.string.settings_message_saved))
                    } else {
                        store(
                            name, settings.copy(microphone = false), screen,
                            appString(R.string.settings_message_saved_no_mic),
                        )
                    }
                }
                askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
            store(name, settings, screen, appString(R.string.settings_message_saved))
        }

        private fun store(name: String, settings: Library.Settings, screen: Library.Screen, ok: String) {
            val message = try {
                Library.updateContainer(Vm.containerDir(this@SettingsActivity, id), name, settings, screen)
                ok
            } catch (e: Exception) {
                appString(R.string.settings_message_not_saved, e.message.orEmpty())
            }
            reload(message)
        }

        override fun changeLanguage(language: AppLanguage) {
            AppLanguageStore.set(this@SettingsActivity, language)
            recreate()
        }

        override fun exportLogs() = createZip.launch(LogExport.fileName(id))

        override fun close() = finish()
    }
}
