package org.nestbox.app

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File

/**
 * Installs an APK from the phone into the running guest (card X2): copies
 * it into the container and runs the guest's own `pm install`.
 */
object ApkInstaller {
    sealed class Outcome {
        data class Installed(val label: String, val packageName: String) : Outcome()
        data class Failed(val reason: String) : Outcome()
    }

    /** Where the APK waits for `pm`, as the guest sees it. */
    private const val GUEST_TMP = "/data/local/tmp"

    /** Blocks for as long as the installation takes: call it off the main thread. */
    fun install(context: Context, uri: Uri): Outcome {
        val id = Vm.runningContainer(context) ?: return Outcome.Failed(context.appString(R.string.install_no_running))
        val tmpDir = File(Vm.containerDir(context, id), "root$GUEST_TMP")
        if (!tmpDir.isDirectory && !tmpDir.mkdirs()) return Outcome.Failed(context.appString(R.string.install_no_room))
        val name = "nestbox-install-${System.currentTimeMillis()}.apk"
        val apk = File(tmpDir, name)
        try {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return Outcome.Failed(context.appString(R.string.install_file_open_failed))
                input.use { src -> apk.outputStream().use { src.copyTo(it) } }
            } catch (e: Exception) {
                return Outcome.Failed(context.appString(R.string.install_file_read_failed, e.message.orEmpty()))
            }
            // Readable by every guest uid: pm runs as root, but the guest's
            // package manager (uid system) opens the file as well.
            apk.setReadable(true, false)

            // Name it before installing, from the phone's own parser.
            val info = context.packageManager.getPackageArchiveInfo(apk.path, 0)
                ?: return Outcome.Failed(context.appString(R.string.install_not_apk))
            info.applicationInfo?.let {
                it.sourceDir = apk.path
                it.publicSourceDir = apk.path
            }
            val label = info.applicationInfo?.loadLabel(context.packageManager)?.toString() ?: info.packageName

            // -r: replace an installed version; -d: allow downgrades of it.
            // pm is a shell script; the loader starts native programs only.
            val r = GuestShell.run(
                context,
                listOf("/system/bin/sh", "/system/bin/pm", "install", "-r", "-d", "$GUEST_TMP/$name"),
                300,
                id,
            )
            Log.i(Vm.TAG, "pm install ${info.packageName}: exit ${r.exitCode}: ${r.output.trim()}")
            return if (r.output.lineSequence().any { it.trim() == "Success" }) {
                Outcome.Installed(label, info.packageName)
            } else {
                Outcome.Failed(failureText(context, r.output))
            }
        } finally {
            apk.delete()
        }
    }

    /** The reason pm gives, in words where we know it. */
    private fun failureText(context: Context, output: String): String {
        val code = Regex("""Failure \[([A-Z_]+)""").find(output)?.groupValues?.get(1)
        return when (code) {
            null -> output.trim().lines().lastOrNull()?.ifBlank { null } ?: context.appString(R.string.install_guest_no_answer)
            "INSTALL_FAILED_OLDER_SDK" -> context.appString(R.string.install_older_sdk)
            "INSTALL_FAILED_NO_MATCHING_ABIS" -> context.appString(R.string.install_no_matching_abi)
            "INSTALL_FAILED_INSUFFICIENT_STORAGE" -> context.appString(R.string.install_no_storage)
            "INSTALL_PARSE_FAILED_NO_CERTIFICATES", "INSTALL_PARSE_FAILED_UNEXPECTED_EXCEPTION" ->
                context.appString(R.string.install_bad_cert)
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE" -> context.appString(R.string.install_update_incompatible)
            else -> code
        }
    }
}
