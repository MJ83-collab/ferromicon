package it.ferromicon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/**
 * Tiene l'app "in primo piano" con una notifica mentre scarica i cedolini, così Android la ferma meno
 * facilmente quando lo schermo si spegne o si cambia app.
 */
class ScaricoServizio : Service() {

    private var blocco: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CANALE, "Scaricamento cedolini", NotificationManager.IMPORTANCE_LOW))
        val notifica = Notification.Builder(this, CANALE)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Ferromicon: scarico cedolini in corso")
            .setContentText("Tieni aperta la pagina del portale finché non compare \"Finito\".")
            .setOngoing(true)
            .setContentIntent(android.app.PendingIntent.getActivity(this, 0,
                Intent(this, ScaricaCedoliniActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                android.app.PendingIntent.FLAG_IMMUTABLE))
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, notifica, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, notifica)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (blocco == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            blocco = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ferromicon:scarico").apply {
                acquire(3 * 60 * 60 * 1000L)   // al massimo 3 ore
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try { blocco?.takeIf { it.isHeld }?.release() } catch (_: Exception) { }
        blocco = null
        super.onDestroy()
    }

    companion object {
        private const val CANALE = "scarico_cedolini"
        private const val ID = 4107

        fun avvia(ctx: Context) {
            try { ctx.startForegroundService(Intent(ctx, ScaricoServizio::class.java)) } catch (_: Exception) { }
        }

        fun ferma(ctx: Context) {
            try { ctx.stopService(Intent(ctx, ScaricoServizio::class.java)) } catch (_: Exception) { }
        }
    }
}
