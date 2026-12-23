package uz.qoriqchi

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.*
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

/** APK fayl Qo‘riqchi orqali ochilsa, o‘rnatishdan oldin tekshiriladi. */
class InstallActivity : Activity() {
    private val action = "uz.qoriqchi.INSTALL_RESULT"
    private val apk by lazy { File(cacheDir, "check.apk") }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { startActivity(it) }
            } else {
                close(if (status == PackageInstaller.STATUS_SUCCESS) "Ilova o‘rnatildi" else "Ilova o‘rnatilmadi")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, IntentFilter(action), RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver, IntentFilter(action))
        val uri = intent.data ?: return close("Fayl topilmadi")
        Toast.makeText(this, "Qo‘riqchi tekshirmoqda...", Toast.LENGTH_SHORT).show()
        val key = getSharedPreferences("q", MODE_PRIVATE).getString("key", "").orEmpty()
        thread {
            val result = runCatching {
                contentResolver.openInputStream(uri)!!.use { input -> apk.outputStream().use { input.copyTo(it) } }
                @Suppress("DEPRECATION")
                val info = packageManager.getPackageArchiveInfo(apk.path, SCAN_FLAGS) ?: error("APK o‘qilmadi")
                val virus = if (key.isEmpty()) null else runCatching { virusTotal(sha256(apk), key) }.getOrNull()
                Triple(info.packageName, rate(info), virus)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { (pkg, rating, virus) -> ask(pkg, rating.first, rating.second, virus) }
                    .onFailure { close("Tekshirib bo‘lmadi: ${it.message}") }
            }
        }
    }

    private fun ask(pkg: String, score: Int, reasons: List<String>, virus: Int?) {
        val blocked = score >= RISKY || (virus ?: 0) > 0
        val lines = reasons.map { "• $it" }.toMutableList()
        if ((virus ?: 0) > 0) lines.add(0, "• $virus ta antivirus xavfli deb topdi")
        if (virus == null) lines.add("• Virus bazasida tekshirilmadi")
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (blocked) "⛔ Xavfli ilova, o‘rnatish to‘xtatildi" else "Tekshiruv natijasi")
            .setMessage("$pkg\n\n${lines.joinToString("\n")}")
            .setNegativeButton("Bekor qilish") { _, _ -> finish() }
            .setOnCancelListener { finish() }
        if (!blocked) dialog.setPositiveButton("O‘rnatish") { _, _ -> install() }
        dialog.show()
    }

    private fun install() {
        runCatching {
            val installer = packageManager.packageInstaller
            val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val callback = PendingIntent.getBroadcast(this, id, Intent(action).setPackage(packageName), flags)
                session.commit(callback.intentSender)
            }
        }.onFailure { close("Xatolik: ${it.message}") }
    }

    private fun close(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }
}
