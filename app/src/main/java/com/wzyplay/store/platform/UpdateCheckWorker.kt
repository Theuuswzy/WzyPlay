package com.wzyplay.store.platform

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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wzyplay.store.MainActivity
import com.wzyplay.store.R
import com.wzyplay.store.data.CatalogRepository
import com.wzyplay.store.data.LocalPrefs
import com.wzyplay.store.data.isNewerVersion
import java.util.concurrent.TimeUnit

/**
 * Worker periódico (WorkManager) que verifica atualizações dos apps instalados
 * e do próprio WzyPlay em segundo plano, enviando notificação limpa quando houver novidade.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = LocalPrefs(ctx)
        if (!prefs.isBgUpdateCheckEnabled()) return Result.success()

        return runCatching {
            val repo = CatalogRepository(ctx)
            val apps = repo.loadCatalog(forceRefresh = true).getOrNull().orEmpty()
            val ignored = prefs.getIgnoredUpdates()
            val pm = ctx.packageManager

            val outdated = apps.filter { app ->
                val pkg = app.packageName
                if (pkg.isBlank() || ignored.contains(app.id) || ignored.contains(pkg)) return@filter false
                val instVer = runCatching { pm.getPackageInfo(pkg, 0).versionName.orEmpty() }.getOrNull()
                    ?: return@filter false
                isNewerVersion(instVer, app.displayVersion)
            }

            if (outdated.isNotEmpty()) {
                postUpdateNotification(ctx, outdated.size, outdated.take(3).joinToString(", ") { it.name })
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    private fun postUpdateNotification(ctx: Context, count: Int, sampleNames: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Atualizações WzyPlay",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avisos automáticos quando seus aplicativos têm nova versão"
            }
            nm.createNotificationChannel(ch)
        }
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            ctx,
            404,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (count == 1) "1 atualização disponível no WzyPlay" else "$count atualizações disponíveis no WzyPlay"
        val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(sampleNames)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, notif) }
    }

    companion object {
        private const val WORK_NAME = "wzyplay_periodic_update_check"
        private const val CHANNEL_ID = "wzyplay_updates"
        private const val NOTIF_ID = 9404

        fun syncSchedule(context: Context, enabled: Boolean, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
