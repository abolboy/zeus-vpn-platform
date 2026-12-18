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
    private const val CHANNEL_ID = "zeus_traffic_stats"
    private const val NOTIF_ID = 7701

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        mgr.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "آمار اتصال ZEUS",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "سرعت دانلود و آپلود هنگام اتصال"
                setShowBadge(false)
                setSound(null, null)
            },
        )
    }

    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun update(
        context: Context,
        downloadBps: Double?,
        uploadBps: Double?,
        receivedBytes: Long,
        sentBytes: Long,
    ) {
        if (!canPost(context)) return
        ensureChannel(context)
        val launch = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val down = formatMbps(downloadBps)
        val up = formatMbps(uploadBps)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("ZEUS متصل")
            .setContentText("↓ $down  ·  ↑ $up")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "دانلود: $down\nآپلود: $up\nحجم ↓ ${formatBytes(receivedBytes)}  ↑ ${formatBytes(sentBytes)}",
                ),
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(launch)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID, notification)
        }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID)
    }

    private fun formatMbps(bytesPerSecond: Double?): String {
        if (bytesPerSecond == null || bytesPerSecond < 0.0) return "— Mbps"
        return String.format(Locale.US, "%.2f Mbps", bytesPerSecond * 8.0 / 1_000_000.0)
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
