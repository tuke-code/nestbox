package org.nestbox.app.adb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import org.nestbox.app.R
import org.nestbox.app.appString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps pairing alive while the user is in Settings. The Settings pairing dialog closes when
 * another app opens, so the code is typed into this notification's reply field instead.
 */
class PairingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var working = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        when (intent?.action) {
            ACTION_CODE -> {
                val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.toString()
                if (code != null) submit(code)
            }
            ACTION_CANCEL -> finish()
            else -> begin()
        }
        return START_NOT_STICKY
    }

    private var begun = false

    private fun begin() {
        val again = begun
        begun = true
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID,
            notification(
                appString(R.string.notification_pair_looking_title),
                appString(R.string.notification_pair_looking_sub), false,
            ),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        ProcessLimit.startDiscovery(this)
        if (again) return
        scope.launch {
            ProcessLimit.state.collect { s ->
                when (s) {
                    is PairState.Ready -> update(
                        appString(R.string.notification_pair_enter_title),
                        appString(R.string.notification_pair_enter_sub), true,
                    )
                    is PairState.Working -> update("${s.step}…", appString(R.string.notification_pair_setting_up), false)
                    PairState.Done -> {
                        update(
                            appString(R.string.notification_pair_limit_off_title),
                            appString(R.string.notification_pair_limit_off_sub), false,
                        )
                        delay(4000)
                        finish()
                    }
                    is PairState.Failed -> if (!working) Unit else update(
                        appString(R.string.notification_pair_failed_title), s.message, true,
                    )
                    else -> Unit
                }
            }
        }
        // Give up after 5 minutes so the notification does not linger.
        scope.launch {
            delay(5 * 60_000)
            if (!working) finish()
        }
    }

    private fun submit(code: String) {
        working = true
        scope.launch { ProcessLimit.pairAndFix(this@PairingService, code) }
    }

    private fun update(title: String, text: String, askCode: Boolean) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(title, text, askCode))
    }

    private fun notification(title: String, text: String, askCode: Boolean): android.app.Notification {
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, PairingService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(!askCode)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, appString(R.string.action_cancel), cancel)
        if (askCode) {
            val reply = PendingIntent.getService(
                this, 2, Intent(this, PairingService::class.java).setAction(ACTION_CODE),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val input = RemoteInput.Builder(KEY_CODE).setLabel(appString(R.string.setup_pairing_code)).build()
            b.addAction(NotificationCompat.Action.Builder(0, appString(R.string.notification_enter_code_action), reply).addRemoteInput(input).build())
        }
        return b.build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, appString(R.string.pair_notification_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun finish() {
        ProcessLimit.stopDiscovery()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "nb-pairing"
        private const val NOTIFICATION_ID = 900
        private const val KEY_CODE = "code"
        private const val ACTION_CODE = "org.nestbox.app.action.PAIR_CODE"
        private const val ACTION_CANCEL = "org.nestbox.app.action.PAIR_CANCEL"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, PairingService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PairingService::class.java))
        }
    }
}
