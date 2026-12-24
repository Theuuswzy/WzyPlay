package com.wzyplay.store.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.wzyplay.store.MainActivity

object WzyDownloadNotifier {
    private const val CHANNEL_ID = "wzyplay_downloads"

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Downloads do WzyPlay",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Exibe o progresso dos downloads de aplicativos."
            }
            mgr.createNotificationChannel(ch)
        }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun showProgress(context: Context, key: String, appName: String, progress: Float) {
        ensureChannel(context)
        val pct = (progress.coerceIn(0f, 1f) * 100).toInt()
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val note = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Baixando $appName")
            .setContentText("$pct% concluído")
            .setProgress(100, pct, pct == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(context))
            .build()
        runCatching { mgr.notify(key.hashCode(), note) }
    }

    fun showComplete(context: Context, key: String, appName: String) {
        ensureChannel(context)
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val note = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("$appName pronto para instalar")
            .setContentText("Download verificado com sucesso.")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        runCatching { mgr.notify(key.hashCode(), note) }
    }

    fun dismiss(context: Context, key: String) {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { mgr.cancel(key.hashCode()) }
    }
}
