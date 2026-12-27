package org.fweardroid.receiver

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.fweardroid.core.Issue
import org.fweardroid.shared.Archive
import org.fweardroid.shared.R.string as S

fun Activity.requestInstallAccess(): Boolean = runCatching {
    startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
}.isSuccess

fun Context.startSession(apk: Archive) {
    val installer = packageManager.packageInstaller
    val settings = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(apk.app.id)
        setSize(apk.file.length())
        if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        if (Build.VERSION.SDK_INT >= 33) setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
    }
    val sessionId = installer.createSession(settings)
    try {
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.file.length()).use { destination ->
                apk.file.inputStream().use { it.copyTo(destination, 65536) }
                session.fsync(destination)
            }
            val callback = Intent(this, InstallResultReceiver::class.java).apply {
                action = "$packageName.INSTALL_$sessionId"
            }
            val result = PendingIntent.getBroadcast(this, sessionId, callback,
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
            (applicationContext as ReceiverApp).engine.trackSession(sessionId)
            session.commit(result.intentSender)
        }
    } catch (e: Exception) {
        runCatching { installer.abandonSession(sessionId) }
        throw e
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val engine = (context.applicationContext as ReceiverApp).engine
        if (!engine.matchesSession(intent.action)) return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) engine.confirmation.value = confirm
                else engine.finishInstall(false, Issue.NO_INSTALLER)
            }
            PackageInstaller.STATUS_SUCCESS -> engine.finishInstall(true)
            PackageInstaller.STATUS_FAILURE_ABORTED -> engine.finishInstall(false, Issue.CANCELLED)
            PackageInstaller.STATUS_FAILURE_STORAGE -> engine.finishInstall(false, Issue.NO_SPACE)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> engine.finishInstall(false, Issue.INCOMPATIBLE)
            PackageInstaller.STATUS_FAILURE_BLOCKED -> engine.finishInstall(false, Issue.PERMISSION)
            PackageInstaller.STATUS_FAILURE_CONFLICT -> engine.finishInstall(false, Issue.SIGNATURE)
            else -> engine.finishInstall(false)
        }
    }
}

class ConnectionService : Service() {
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            stopSelf()
            return START_NOT_STICKY
        }
        val channel = NotificationChannel(CHANNEL, getString(S.phones), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val stop = PendingIntent.getService(this, 5, Intent(this, ConnectionService::class.java).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE)
        startForeground(40, notification(this, S.service_active)
            .addAction(Notification.Action.Builder(null, getString(S.stop), stop).build()).build())
        (application as ReceiverApp).engine.keepAlive(true)
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        (application as ReceiverApp).engine.keepAlive(false)
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "fwd-connection"
        private fun notification(context: Context, text: Int) = Notification.Builder(context, CHANNEL)
            .setSmallIcon(org.fweardroid.shared.R.drawable.ic_notification)
            .setContentTitle(context.getString(S.app_name)).setContentText(context.getString(text))
            .setContentIntent(PendingIntent.getActivity(context, 4,
                Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))

        @Suppress("MissingPermission")
        fun notifyReview(context: Context) {
            context.getSystemService(NotificationManager::class.java)
                .notify(41, notification(context, S.review_notification).setAutoCancel(true).build())
        }
    }
}
