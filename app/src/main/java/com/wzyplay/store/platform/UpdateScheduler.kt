package com.wzyplay.store.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.wzyplay.store.data.CatalogRepository
import com.wzyplay.store.data.isNewerVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object UpdateScheduler {
    private const val JOB_ID = 4201
    private const val CHANNEL_ID = "wzyplay_updates"
    private const val PREF_KEY = "auto_check_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
            .getBoolean(PREF_KEY, false)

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
                description = "Avisa quando há novas versões dos seus aplicativos."
            }
            mgr.createNotificationChannel(ch)
        }
    }

    fun notifyUpdates(context: Context, count: Int) {
        ensureChannel(context)
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val note = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("WzyPlay • Atualizações disponíveis")
            .setContentText("$count aplicativo(s) têm nova versão pronta para instalar.")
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
                val catalog = repo.loadCatalog(forceRefresh = true).getOrDefault(emptyList())
                val expanded = repo.loadExpandedIndex(forceRefresh = false).getOrDefault(emptyList())
                val all = repo.mergeWithExpanded(catalog, expanded)
                val installed = repo.getInstalledAppsMap(all.map { it.packageName })
                val updates = all.count { app ->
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
