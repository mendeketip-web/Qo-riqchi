package uz.qoriqchi

import android.app.*
import android.content.*
import android.net.Uri
import android.os.IBinder

/** Yangi o‘rnatilgan ilovani tekshirib, xavfli bo‘lsa ogohlantiradi. */
class GuardService : Service() {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            val pkg = intent.data?.schemeSpecificPart ?: return
            @Suppress("DEPRECATION")
            val risk = runCatching { checkApp(context, packageManager.getPackageInfo(pkg, SCAN_FLAGS)) }.getOrNull() ?: return
            if (risk.score < RISKY) return
            val remove = PendingIntent.getActivity(context, pkg.hashCode(),
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")), PendingIntent.FLAG_IMMUTABLE)
            val note = Notification.Builder(context, "warn")
                .setSmallIcon(R.drawable.ic_scan)
                .setContentTitle("⚠️ Shubhali ilova: ${risk.name}")
                .setContentText("Ochmang. O‘chirish uchun bosing.")
                .setStyle(Notification.BigTextStyle().bigText("Ochmang. O‘chirish uchun bosing.\n" + risk.reasons.joinToString("\n")))
                .setContentIntent(remove)
                .build()
            getSystemService(NotificationManager::class.java).notify(pkg.hashCode(), note)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("guard", "Himoya holati", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel("warn", "Ogohlantirishlar", NotificationManager.IMPORTANCE_HIGH))
        startForeground(1, Notification.Builder(this, "guard")
            .setSmallIcon(R.drawable.ic_scan)
            .setContentTitle("Qo‘riqchi himoyasi yoqilgan")
            .build())
        registerReceiver(receiver, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { unregisterReceiver(receiver); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED &&
            context.getSharedPreferences("q", Context.MODE_PRIVATE).getBoolean("guard", false)) {
            context.startForegroundService(Intent(context, GuardService::class.java))
        }
    }
}
