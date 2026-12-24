package com.wzyplay.store.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.wzyplay.store.BuildConfig
import com.wzyplay.store.MainActivity
import com.wzyplay.store.data.CatalogRepository
import com.wzyplay.store.data.isNewerVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object UpdateScheduler {
    private const val JOB_ID = 4201
    private const val STORE_UPDATE_NOTE_ID = 4202
    private const val CHANNEL_ID = "wzyplay_updates"
    private const val PREF_KEY = "auto_check_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
            .getBoolean(PREF_KEY, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean(PREF_KEY, enabled).apply()
        if (enabled) schedule(context) else cancel(context)
    }

    fun schedule(context: Context) {
        ensureChannel(context)
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        val info = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateCheckJobService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(12L * 60L * 60L * 1000L)
            .setPersisted(true)
            .build()
        scheduler.schedule(info)
    }

    fun cancel(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        scheduler.cancel(JOB_ID)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Atualizações do WzyPlay",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avisa quando há novas versões do WzyPlay ou dos seus aplicativos."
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
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun notifyStoreUpdate(context: Context, versionName: String) {
        ensureChannel(context)
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val note = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("WzyPlay $versionName disponível")
            .setContentText("Toque para abrir o WzyPlay e atualizar automaticamente.")
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        runCatching { mgr.notify(STORE_UPDATE_NOTE_ID, note) }
    }

    fun notifyUpdates(context: Context, count: Int) {
        ensureChannel(context)
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val note = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("WzyPlay • Atualizações disponíveis")
            .setContentText("$count aplicativo(s) têm nova versão pronta para instalar.")
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        runCatching { mgr.notify(JOB_ID, note) }
    }
}

class UpdateCheckJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        scope.launch {
            runCatching {
                val repo = CatalogRepository(applicationContext)
                val cfg = repo.loadConfig()
                val selfUpdate = repo.checkSelfUpdate(cfg, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
                if (selfUpdate != null) {
                    UpdateScheduler.notifyStoreUpdate(applicationContext, selfUpdate.versionName)
                }

                val catalog = repo.loadCatalog(forceRefresh = true).getOrDefault(emptyList())
                val installed = repo.getInstalledAppsMap(catalog.map { it.packageName })
                val updates = catalog.count { app ->
                    val inst = installed[app.packageName] ?: return@count false
                    (app.versionCode > 0 && inst.versionCode > 0 && app.versionCode > inst.versionCode) ||
                        isNewerVersion(inst.versionName, app.displayVersion)
                }
                if (updates > 0) {
                    UpdateScheduler.notifyUpdates(applicationContext, updates)
                }
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        scope.cancel()
        return true
    }
}
