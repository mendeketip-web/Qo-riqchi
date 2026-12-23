package uz.qoriqchi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val buttons = mutableListOf<Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 96)
        }
        fun button(title: String, action: () -> Unit) {
            val b = Button(this).apply { text = title; setOnClickListener { action() } }
            buttons.add(b)
            box.addView(b)
        }
        button("🧹 Keraksiz fayllarni topish") { clean() }
        button("📦 Ilovalar keshi (sozlamalar)") {
            startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        }
        button("🔍 Ilovalarni tekshirish") { apps() }
        button("🛡 Virus skaneri") { askKey() }
        status = TextView(this).apply { textSize = 16f; setPadding(0, 48, 0, 0) }
        box.addView(status)
        setContentView(ScrollView(this).apply { addView(box) })
    }

    private fun hasStorage(): Boolean {
        if (Build.VERSION.SDK_INT >= 30) {
            if (Environment.isExternalStorageManager()) return true
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return true
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
        status.text = "Ruxsat bering, keyin tugmani qayta bosing."
        return false
    }

    private fun <T> background(message: String, work: () -> T, done: (T) -> Unit) {
        status.text = message
        buttons.forEach { it.isEnabled = false }
        thread {
            val result = runCatching(work)
            runOnUiThread {
                buttons.forEach { it.isEnabled = true }
                if (!isDestroyed) result.onSuccess(done).onFailure { status.text = "Xatolik: ${it.message}" }
            }
        }
    }

    private fun size(bytes: Long) = Formatter.formatFileSize(this, bytes)

    @Suppress("DEPRECATION")
    private fun clean() {
        if (!hasStorage()) return
        background("Fayllar qidirilmoqda...", { findJunk(Environment.getExternalStorageDirectory()) }) { list ->
            if (list.isEmpty()) { status.text = "Keraksiz fayl topilmadi."; return@background }
            status.text = "${list.size} ta fayl topildi."
            val labels = list.map { "${it.file.name}\n${size(it.file.length())} — ${it.reason}" }.toTypedArray<CharSequence>()
            val checked = BooleanArray(list.size)
            AlertDialog.Builder(this)
                .setTitle("O‘chiriladiganlarni belgilang")
                .setMultiChoiceItems(labels, checked) { _, i, value -> checked[i] = value }
                .setPositiveButton("O‘chirish") { _, _ -> confirmDelete(list.filterIndexed { i, _ -> checked[i] }) }
                .setNegativeButton("Bekor qilish", null)
                .show()
        }
    }

    private fun confirmDelete(selected: List<Junk>) {
        if (selected.isEmpty()) return
        AlertDialog.Builder(this)
            .setMessage("${selected.size} ta fayl butunlay o‘chiriladi. Davom etasizmi?")
            .setPositiveButton("Ha") { _, _ ->
                var freed = 0L
                var count = 0
                selected.forEach { val s = it.file.length(); if (it.file.delete()) { freed += s; count++ } }
                status.text = "$count ta fayl o‘chirildi, ${size(freed)} bo‘shadi."
            }
            .setNegativeButton("Yo‘q", null)
            .show()
    }

    private fun apps() {
        background("Ilovalar tekshirilmoqda...", { checkApps(this).filter { it.score >= 5 } }) { list ->
            status.text = "${list.size} ta ilovaga e’tibor bering. Bu virus degani emas."
            if (list.isEmpty()) return@background
            val names = list.map { "${it.name} (xavf balli: ${it.score})" }.toTypedArray<CharSequence>()
            AlertDialog.Builder(this)
                .setTitle("Shubhali ruxsatli ilovalar")
                .setItems(names) { _, i -> details(list[i]) }
                .setNegativeButton("Yopish", null)
                .show()
        }
    }

    private fun details(r: Risk) {
        AlertDialog.Builder(this)
            .setTitle(r.name)
            .setMessage(r.reasons.joinToString("\n") { "• $it" })
            .setPositiveButton("O‘chirish") { _, _ ->
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${r.pkg}")))
            }
            .setNegativeButton("Yopish", null)
            .show()
    }

    private fun askKey() {
        val prefs = getSharedPreferences("q", MODE_PRIVATE)
        val input = EditText(this).apply { setText(prefs.getString("key", "")); hint = "VirusTotal API kaliti" }
        AlertDialog.Builder(this)
            .setTitle("Virus skaneri")
            .setMessage("virustotal.com saytida bepul ro‘yxatdan o‘tib, API kalit oling.")
            .setView(input)
            .setPositiveButton("Boshlash") { _, _ ->
                val key = input.text.toString().trim()
                if (key.isNotEmpty()) {
                    prefs.edit().putString("key", key).apply()
                    scan(key)
                }
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }

    private fun scan(key: String) {
        // Bepul kalit daqiqasiga 4 ta so‘rovga ruxsat beradi, shuning uchun eng shubhali 8 tasi tekshiriladi.
        background("Tekshirilmoqda, taxminan 2 daqiqa. Ilovani yopmang...", {
            val list = checkApps(this).filter { it.score > 0 }.take(8)
            list.mapIndexed { i, r ->
                if (i > 0) Thread.sleep(16000)
                val bad = virusTotal(sha256(java.io.File(r.apk)), key)
                when {
                    bad == null -> "❔ ${r.name}: bazada yo‘q"
                    bad == 0 -> "✅ ${r.name}: tahdid topilmadi"
                    else -> "⚠️ ${r.name}: $bad ta antivirus xavfli deb topdi"
                }
            }
        }) { lines ->
            status.text = if (lines.isEmpty()) "Tekshiriladigan ilova yo‘q." else lines.joinToString("\n\n")
        }
    }
}
