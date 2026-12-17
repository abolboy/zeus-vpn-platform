package com.zeusvpn.app.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.zeusvpn.app.MainActivity
import com.zeusvpn.app.R
import java.util.Locale

object ZeusStatsNotifier {
    private const val CHANNEL_ID = "zeus_traffic_stats"
    private const val NOTIF_ID = 7701

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "آمار اتصال ZEUS",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "نمایش سرعت دانلود و آپلود هنگام اتصال"
            setShowBadge(false)
        }
        mgr.createNotificationChannel(channel)
    }

    fun update(
        context: Context,
        downloadBps: Double?,
        uploadBps: Double?,
        receivedBytes: Long,
        sentBytes: Long,
    ) {
        ensureChannel(context)
        val launch = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val down = formatMbps(downloadBps)
        val up = formatMbps(uploadBps)
        val title = "ZEUS متصل"
        val text = "↓ $down  ·  ↑ $up"
        val big = "دانلود: $down\nآپلود: $up\nمجموع ↓ ${formatBytes(receivedBytes)}  ↑ ${formatBytes(sentBytes)}"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(launch)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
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
        val mbps = bytesPerSecond * 8.0 / 1_000_000.0
        return String.format(Locale.US, "%.2f Mbps", mbps)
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
