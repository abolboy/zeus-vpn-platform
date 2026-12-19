package com.zeusvpn.app.vpn

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zeusvpn.app.MainActivity
import java.util.Locale

object ZeusStatsNotifier {
    private const val CHANNEL_ID = "zeus_traffic_stats_v2"
    private const val NOTIF_ID = 7701

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "وضعیت تونل ZEUS", NotificationManager.IMPORTANCE_LOW).apply {
                description = "سرعت، پینگ و وضعیت اتصال"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun update(
        context: Context,
        downloadBps: Double?,
        uploadBps: Double?,
        receivedBytes: Long,
        sentBytes: Long,
        latencyMs: Long? = null,
    ) {
        if (!canPost(context)) return
        ensureChannel(context)
        val launch = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val down = formatMbps(downloadBps)
        val up = formatMbps(uploadBps)
        val ping = latencyMs?.let { "$it ms" } ?: "—"
        val text = "↓ $down   ↑ $up   ·   پینگ $ping"
        val big = "وضعیت: تونل فعال\nدانلود: $down\nآپلود: $up\nپینگ: $ping\nحجم ↓ ${formatBytes(receivedBytes)}  ↑ ${formatBytes(sentBytes)}"
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("ZEUS · متصل و امن")
            .setContentText(text)
            .setSubText("Secure Layer")
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setContentIntent(launch)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFF27CFFF.toInt())
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID, n) }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID)
    }

    private fun formatMbps(bps: Double?): String {
        if (bps == null || bps < 0.0) return "— Mbps"
        return String.format(Locale.US, "%.2f Mbps", bps * 8.0 / 1_000_000.0)
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}
