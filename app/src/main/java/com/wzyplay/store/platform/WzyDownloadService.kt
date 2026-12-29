package com.wzyplay.store.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.wzyplay.store.MainActivity
import com.wzyplay.store.data.DownloadRecord
import com.wzyplay.store.data.LocalPrefs
import com.wzyplay.store.ui.ActiveDownload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class WzyDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueStore by lazy { DownloadQueueStore(applicationContext) }
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        if (jobs.isEmpty()) restorePendingTasks()
        when (intent?.action) {
            ACTION_CANCEL -> {
                val appId = intent.getStringExtra(EXTRA_APP_ID).orEmpty()
                cancelInternal(appId)
                return START_NOT_STICKY
            }
            ACTION_ENQUEUE -> {
                val appId = intent.getStringExtra(EXTRA_APP_ID) ?: return START_NOT_STICKY
                val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: appId
                val versionName = intent.getStringExtra(EXTRA_VERSION) ?: ""
                val url = intent.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
                val fileName = intent.getStringExtra(EXTRA_FILENAME) ?: "$appId.apk"
                val wifiOnly = intent.getBooleanExtra(EXTRA_WIFI_ONLY, false)

                startForegroundSafe(buildForegroundNotification("Preparando $appName...", 0))
                enqueueTask(appId, appName, versionName, url, fileName, wifiOnly)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundSafe(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(FG_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(FG_ID, notification)
            }
        }
    }

    private fun enqueueTask(
        appId: String,
        appName: String,
        versionName: String,
        url: String,
        fileName: String,
        wifiOnly: Boolean,
    ) {
        updateList { it.filterNot { d -> d.appId == appId } + ActiveDownload(appId, appName, fileName, 0f, "Na fila") }

        var lastPersistedProgress = -1f
        val job = serviceScope.launch(start = CoroutineStart.LAZY) {
            val taskJob = coroutineContext[Job] ?: error("Download job context missing")
            gate.runQueued(
                onQueued = {
                    updateItem(appId) { it.copy(status = "Aguardando na fila") }
                },
            ) {
                updateItem(appId) { it.copy(status = "Baixando") }
                ApkInstaller.downloadApk(
                    context = applicationContext,
                    client = client,
                    url = url,
                    fileName = fileName,
                    wifiOnly = wifiOnly,
                    onProgress = { prog ->
                        val ownsTask = synchronized(jobLock) { jobs[appId] === taskJob }
                        if (ownsTask) updateItem(appId) { it.copy(progress = prog, status = "Baixando") }
                        if (ownsTask && (prog >= 1f || prog - lastPersistedProgress >= 0.05f)) {
                            synchronized(jobLock) {
                                if (jobs[appId] === taskJob) {
                                    runCatching {
                                        queueStore.put(PendingDownload(appId, appName, versionName, url, fileName, wifiOnly, "Baixando", prog))
                                    }
                                }
                            }
                            lastPersistedProgress = prog
                        }
                        val pct = (prog.coerceIn(0f, 1f) * 100).toInt()
                        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        runCatching { mgr.notify(FG_ID, buildForegroundNotification("Baixando $appName ($pct%)", pct)) }
                    },
                ).onSuccess { dl ->
                    val ownsCompletion = synchronized(jobLock) {
                        if (jobs[appId] !== taskJob) {
                            false
                        } else {
                            queueStore.remove(appId)
                            jobs.remove(appId, taskJob)
                            true
                        }
                    }
                    if (ownsCompletion) {
                        WzySounds.success()
                        WzyDownloadNotifier.showComplete(applicationContext, appId, appName)
                        LocalPrefs(applicationContext).addHistory(
                            DownloadRecord(appId, appName, versionName, fileName, dl.sha256, System.currentTimeMillis()),
                        )
                        updateList { it.filterNot { d -> d.appId == appId } }
                        BundleInstaller.installPackageOrBundle(applicationContext, dl.file)
                    } else {
                        runCatching { dl.file.delete() }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    val ownsFailure = synchronized(jobLock) {
                        if (jobs[appId] !== taskJob) false else {
                            queueStore.remove(appId)
                            jobs.remove(appId, taskJob)
                            true
                        }
                    }
                    if (ownsFailure) {
                        WzyDownloadNotifier.dismiss(applicationContext, appId)
                        updateItem(appId) { it.copy(status = err.message ?: "Erro") }
                    }
                }
            }
            synchronized(jobLock) { jobs.remove(appId, taskJob) }
            if (jobs.isEmpty()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        synchronized(jobLock) {
            val previous = jobs.put(appId, job)
            queueStore.put(PendingDownload(appId, appName, versionName, url, fileName, wifiOnly))
            previous?.cancel()
        }
        job.start()
    }

    private fun restorePendingTasks() {
        queueStore.all().forEach { item ->
            enqueueTask(
                item.appId, item.appName, item.versionName, item.url,
                item.fileName, item.wifiOnly,
            )
        }
    }

    private fun cancelInternal(appId: String) {
        synchronized(jobLock) {
            jobs.remove(appId)?.cancel()
            queueStore.remove(appId)
        }
        WzyDownloadNotifier.dismiss(applicationContext, appId)
        updateList { it.filterNot { d -> d.appId == appId } }
        if (jobs.isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Downloads em segundo plano",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Mantém os downloads do WzyPlay ativos mesmo com o app minimizado."
            }
            mgr.createNotificationChannel(ch)
        }
    }

    private fun buildForegroundNotification(text: String, pct: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(this, 202, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("WzyPlay")
            .setContentText(text)
            .setProgress(100, pct, pct == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        jobs.clear()
        super.onDestroy()
    }

    companion object {
        private const val FG_ID = 7701
        private const val CHANNEL_ID = "wzyplay_fg_downloads"
        private const val ACTION_ENQUEUE = "com.wzyplay.store.ACTION_ENQUEUE_DL"
        private const val ACTION_CANCEL = "com.wzyplay.store.ACTION_CANCEL_DL"
        private const val EXTRA_APP_ID = "app_id"
        private const val EXTRA_APP_NAME = "app_name"
        private const val EXTRA_VERSION = "version"
        private const val EXTRA_URL = "url"
        private const val EXTRA_FILENAME = "filename"
        private const val EXTRA_WIFI_ONLY = "wifi_only"

        private val jobs = ConcurrentHashMap<String, Job>()
        private val jobLock = Any()
        private val gate = DownloadQueueGate(2)
        private val _downloads = MutableStateFlow<List<ActiveDownload>>(emptyList())
        val downloads: StateFlow<List<ActiveDownload>> = _downloads.asStateFlow()

        fun setMaxConcurrent(limit: Int) {
            gate.maxConcurrent = limit
        }

        private fun updateList(transform: (List<ActiveDownload>) -> List<ActiveDownload>) {
            _downloads.value = transform(_downloads.value)
        }

        private fun updateItem(appId: String, transform: (ActiveDownload) -> ActiveDownload) {
            _downloads.value = _downloads.value.map { if (it.appId == appId) transform(it) else it }
        }

        fun enqueue(
            context: Context,
            appId: String,
            appName: String,
            versionName: String,
            url: String,
            fileName: String,
            wifiOnly: Boolean,
        ) {
            val intent = Intent(context, WzyDownloadService::class.java).apply {
                action = ACTION_ENQUEUE
                putExtra(EXTRA_APP_ID, appId)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_VERSION, versionName)
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_FILENAME, fileName)
                putExtra(EXTRA_WIFI_ONLY, wifiOnly)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancel(context: Context, appId: String) {
            val intent = Intent(context, WzyDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_APP_ID, appId)
            }
            runCatching { context.startService(intent) }
        }
    }
}
