package org.nestbox.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * The "Trinity FPS HUD" preference. On by default, so every install shows
 * the HUD over the guest's screen; the virtual phone's menu turns it off,
 * and the choice is remembered here (the sidebar's toggle in the 0.8 app).
 */
object FpsHud {
    private const val PREFS = "fps_hud"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled).apply()
    }

    /**
     * Turns successive [VmStats.Sample]s into a CPU percentage for the
     * whole virtual phone (its guest processes and Nestbox's services),
     * as one core's share: 100 is one core busy, 800 all eight.
     */
    class CpuSampler {
        private var before: VmStats.Sample? = null

        /** -1 until two samples are available. */
        fun sample(s: VmStats.Sample): Int {
            val b = before
            before = s
            if (b == null) return -1
            val share = VmStats.cpuPercent(b, s) ?: return -1
            return (share * VmStats.cpus).toInt().coerceIn(0, 999)
        }
    }
}

/** Trinity's HUD green, on either background. */
private val HudGreen = Color(0xFF9FD6A8)

/**
 * Trinity-style FPS HUD: a dark glass pill with a speed icon and
 * "FPS • frame ms • CPU%", as in the 0.8 app's floating overlay. It is
 * drawn over the guest's screen by DisplayActivity while enabled.
 * [fps] is the guest's frames per second (-1 before the first sample);
 * [cpuPercent] is the share of one core the virtual phone and Nestbox's
 * services used in the last second (-1 before the first sample).
 */
@Composable
fun TrinityFpsHud(fps: Int, cpuPercent: Int, modifier: Modifier = Modifier) {
    val cpu = cpuPercent.coerceAtLeast(0)
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC0D0D11))
            .border(1.dp, HudGreen.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(NbIcons.Speed, contentDescription = null, tint = HudGreen, modifier = Modifier.size(14.dp))
        val text = when {
            fps > 0 -> stringResource(R.string.hud_fps, fps, String.format(Locale.US, "%.1f", 1000f / fps), cpu)
            fps == 0 -> stringResource(R.string.hud_fps_zero, cpu)
            else -> stringResource(R.string.hud_connecting, cpu)
        }
        Text(text, color = HudGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * The HUD over the guest's screen, at the top left below the camera
 * cutout. The Box fills the screen but does not take touches: only the
 * pill itself is drawn, the rest goes through to the guest.
 */
@Composable
fun TrinityFpsHudOverlay(fps: Int, cpuPercent: Int) {
    Box(Modifier.fillMaxSize()) {
        TrinityFpsHud(
            fps,
            cpuPercent,
            Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 48.dp),
        )
    }
}
