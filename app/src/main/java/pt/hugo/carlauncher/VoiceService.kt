package pt.hugo.carlauncher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder

/** Mantém o "Oi Mercedes" a ouvir mesmo com outras apps à frente (Waze, Spotify, ...). */
class VoiceService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("voz", "Oi Mercedes", NotificationManager.IMPORTANCE_MIN))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "voz") else Notification.Builder(this)
        startForeground(7, b.setSmallIcon(R.drawable.ic_mic).setContentTitle("Oi Mercedes")
            .setContentText("A ouvir. Desliga nas Definições do Carlauncher.").setContentIntent(open).build())
        Hey.start(this)
        return START_STICKY
    }

    override fun onDestroy() { Hey.stop(); super.onDestroy() }

    companion object {
        fun canRun(ctx: Context) = !Hey.crashedLastTime() && Prefs.wakeWord && Hey.hasModel(ctx) &&
            ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        /** Liga ou desliga conforme as Definições. */
        fun sync(ctx: Context) {
            val i = Intent(ctx, VoiceService::class.java)
            if (canRun(ctx)) {
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            } else ctx.stopService(i)
        }
    }
}
