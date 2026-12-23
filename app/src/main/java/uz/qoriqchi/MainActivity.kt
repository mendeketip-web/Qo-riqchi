package uz.qoriqchi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.InputType
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val SCAN = 2
    private val pages = mutableListOf<View>()
    private val tabs = mutableListOf<LinearLayout>()
    private var current = 0

    private lateinit var circle: ScanCircle
    private lateinit var riskTitle: TextView
    private lateinit var riskList: LinearLayout
    private lateinit var appList: LinearLayout
    private var risks: List<Risk> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = CARD

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            fitsSystemWindows = true
        }
        val content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        for (page in listOf(cleanPage(), cachePage(), scanPage(), appsPage(), virusPage())) {
            page.visibility = View.GONE
            pages.add(page)
            content.addView(page)
        }

        val bar = LinearLayout(this).apply {
            setBackgroundColor(CARD)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        val items = listOf(
            R.drawable.ic_clean to "Tozalash", R.drawable.ic_cache to "Kesh",
            R.drawable.ic_scan to "Skaner", R.drawable.ic_apps to "Ilovalar", R.drawable.ic_virus to "Virus"
        )
        items.forEachIndexed { i, (icon, name) ->
            val tab = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(6))
                val middle = i == SCAN
                val image = ImageView(context).apply {
                    setImageResource(icon)
                    if (middle) {
                        background = rounded(0xFF0891B2.toInt(), VIOLET, radius = 34)
                        setPadding(dp(16), dp(16), dp(16), dp(16))
                        elevation = dp(6).toFloat()
                    }
                }
                val box = if (middle) dp(68) else dp(26)
                addView(image, LinearLayout.LayoutParams(box, box))
                addView(label(name, 12f).apply { gravity = Gravity.CENTER; maxLines = 1 },
                    LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                setOnClickListener { show(i) }
                pressAnimation()
            }
            tabs.add(tab)
            bar.addView(tab, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        bar.gravity = Gravity.BOTTOM
        root.addView(bar)
        setContentView(root)
        show(SCAN)
    }

    private fun show(index: Int) {
        current = index
        pages.forEachIndexed { i, page ->
            page.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        pages[index].apply {
            alpha = 0f
            translationY = dp(24).toFloat()
            animate().alpha(1f).translationY(0f).setDuration(280).start()
        }
        tabs.forEachIndexed { i, tab ->
            val color = if (i == index) CYAN else MUTED
            val middle = i == SCAN
            tab.background = if (i == index && !middle) rounded(0x2222D3EE, radius = 16) else null
            (tab.getChildAt(0) as ImageView).imageTintList = ColorStateList.valueOf(if (middle) TEXT else color)
            (tab.getChildAt(1) as TextView).setTextColor(color)
        }
    }

    // ---------- Umumiy qismlar ----------

    private fun page(title: String, subtitle: String, build: LinearLayout.() -> Unit): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        box.addView(label(title, 28f).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD })
        box.addView(label(subtitle, 14f, MUTED).apply { setPadding(0, dp(4), 0, dp(16)) })
        box.build()
        return ScrollView(this).apply { addView(box) }
    }

    private fun button(title: String, action: (TextView) -> Unit) = label(title, 16f).apply {
        gravity = Gravity.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = rounded(0xFF0891B2.toInt(), VIOLET, radius = 28)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setOnClickListener { action(this) }
        pressAnimation()
    }

    private fun card() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(CARD)
        setPadding(dp(14), dp(14), dp(14), dp(14))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) }
    }

    private fun appRow(r: Risk): View = card().apply {
        val icon = runCatching { packageManager.getApplicationIcon(r.pkg) }.getOrNull()
        addView(ImageView(context).apply { setImageDrawable(icon) }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val color = if (r.score >= RISKY) CORAL else if (r.score >= 4) AMBER else MINT
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
            addView(label(r.name, 16f))
            addView(label(r.reasons.firstOrNull() ?: "Xavfli ruxsat topilmadi", 12f, MUTED))
        }
        addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(label(if (r.score >= RISKY) "Xavfli" else if (r.score >= 4) "Diqqat" else "Yaxshi", 13f, color))
        setOnClickListener { details(r) }
        pressAnimation()
    }

    private fun fill(box: LinearLayout, list: List<Risk>) {
        box.removeAllViews()
        list.forEachIndexed { i, r ->
            val row = appRow(r)
            box.addView(row)
            row.alpha = 0f
            row.translationX = dp(40).toFloat()
            row.animate().alpha(1f).translationX(0f).setStartDelay(minOf(i, 10) * 60L).setDuration(250).start()
        }
    }

    private fun details(r: Risk) {
        AlertDialog.Builder(this)
            .setTitle(r.name)
            .setMessage(if (r.reasons.isEmpty()) "Xavfli ruxsat topilmadi." else r.reasons.joinToString("\n") { "• $it" })
            .setPositiveButton("O‘chirish") { _, _ ->
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${r.pkg}")))
            }
            .setNegativeButton("Yopish", null)
            .show()
    }

    private fun <T> background(work: () -> T, fail: (String) -> Unit, done: (T) -> Unit) {
        thread {
            val result = runCatching(work)
            runOnUiThread {
                if (!isDestroyed) result.onSuccess(done).onFailure { fail("Xatolik: ${it.message}") }
            }
        }
    }

    // ---------- 1. Skaner ----------

    private fun scanPage() = page("Qo‘riqchi Pro", "Telefoningiz himoyasi") {
        circle = ScanCircle(context)
        circle.setOnClickListener { if (!circle.scanning) scanApps() }
        circle.pressAnimation()
        addView(circle, LinearLayout.LayoutParams(MATCH_PARENT, dp(390)).apply {
            leftMargin = -dp(20); rightMargin = -dp(20)
            bottomMargin = dp(12)
        })

        val guard = Switch(context).apply {
            text = "Yangi ilovalardan himoya"
            textSize = 15f
            setTextColor(TEXT)
            background = rounded(CARD)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            isChecked = prefs().getBoolean("guard", false)
            setOnCheckedChangeListener { _, on -> setGuard(on) }
        }
        addView(guard)

        riskTitle = label("", 18f).apply { setPadding(0, dp(20), 0, 0) }
        addView(riskTitle)
        riskList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(riskList)
    }

    private fun scanApps() {
        circle.start()
        riskTitle.text = ""
        riskList.removeAllViews()
        var shown = 0
        background({
            val list = checkApps(this) { p ->
                if (p != shown) {
                    shown = p
                    runOnUiThread { circle.update(p) }
                    Thread.sleep(20) // foiz ko‘zga ko‘rinishi uchun
                }
            }
            list
        }, { circle.finish(null); riskTitle.text = it }) { list ->
            risks = list
            showRisks()
        }
    }

    private fun showRisks() {
        val bad = risks.filter { it.score >= RISKY }
        circle.finish(safety(risks))
        riskTitle.text = if (bad.isEmpty()) "✅ Xavfli ilova topilmadi" else "Xavfli ilovalar: ${bad.size}"
        fill(riskList, bad)
    }

    private fun prefs() = getSharedPreferences("q", MODE_PRIVATE)

    private fun setGuard(on: Boolean) {
        prefs().edit().putBoolean("guard", on).apply()
        val service = Intent(this, GuardService::class.java)
        if (!on) { stopService(service); return }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        startForegroundService(service)
    }

    override fun onResume() {
        super.onResume()
        removable.filter { runCatching { packageManager.getPackageInfo(it.first, 0) }.isFailure }
            .forEach { (it.second.parent as? LinearLayout)?.removeView(it.second) }
        // O‘chirilgan ilovalarni ro‘yxatdan olib tashlash
        val left = risks.filter { runCatching { packageManager.getPackageInfo(it.pkg, 0) }.isSuccess }
        if (left.size != risks.size) {
            risks = left
            showRisks()
            appList.removeAllViews()
        }
    }

    // ---------- 2. Tozalash ----------

    private fun cleanPage() = page("Tozalash", "Keraksiz, takroriy va katta fayllar") {
        val status = label("", 15f, MUTED).apply { setPadding(0, dp(14), 0, 0) }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val selected = mutableSetOf<Junk>()
        val delete = button("Tanlanganlarni o‘chirish") {
            if (selected.isEmpty()) { status.text = "Avval fayllarni belgilang."; return@button }
            AlertDialog.Builder(context)
                .setMessage("${selected.size} ta fayl butunlay o‘chiriladi. Davom etasizmi?")
                .setPositiveButton("Ha") { _, _ ->
                    var freed = 0L
                    var count = 0
                    selected.toList().forEach { junk ->
                        val s = junk.file.length()
                        if (junk.file.delete()) {
                            freed += s; count++
                            list.findViewWithTag<View>(junk)?.let { list.removeView(it) }
                            selected.remove(junk)
                        }
                    }
                    status.text = "$count ta fayl o‘chirildi, ${size(freed)} bo‘shadi."
                }
                .setNegativeButton("Yo‘q", null)
                .show()
        }.apply { visibility = View.GONE }

        addView(button("Keraksiz fayllarni topish") { find ->
            if (!hasStorage()) { status.text = "Ruxsat bering, keyin tugmani qayta bosing."; return@button }
            find.isEnabled = false
            status.text = "Fayllar qidirilmoqda..."
            list.removeAllViews()
            selected.clear()
            delete.visibility = View.GONE
            @Suppress("DEPRECATION")
            val folder = Environment.getExternalStorageDirectory()
            background({ findJunk(folder) }, { status.text = it; find.isEnabled = true }) { found ->
                find.isEnabled = true
                status.text = if (found.isEmpty()) "Keraksiz fayl topilmadi." else "${found.size} ta fayl topildi."
                delete.visibility = if (found.isEmpty()) View.GONE else View.VISIBLE
                found.take(200).forEach { junk ->
                    val row = card().apply { tag = junk }
                    row.addView(CheckBox(context).apply {
                        text = "${junk.file.name}\n${size(junk.file.length())} — ${junk.reason}"
                        setTextColor(TEXT)
                        setOnCheckedChangeListener { _, on -> if (on) selected.add(junk) else selected.remove(junk) }
                    })
                    list.addView(row)
                }
            }
        })
        addView(status)
        addView(delete, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        addView(list)
    }

    private fun size(bytes: Long) = Formatter.formatFileSize(this, bytes)

    private fun hasStorage(): Boolean {
        if (Build.VERSION.SDK_INT >= 30) {
            if (Environment.isExternalStorageManager()) return true
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return true
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
        return false
    }

    // ---------- 3. Kesh ----------

    private fun cachePage() = page("Kesh", "Android boshqa ilovalar keshini faqat sozlamalar orqali tozalashga ruxsat beradi") {
        addView(button("Xotira sozlamalarini ochish") {
            startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        })
    }

    // ---------- 4. Ilovalar ----------

    private fun appsPage() = page("Ilovalar", "O‘rnatilgan ilovalar ruxsatlarini tekshirish") {
        val status = label("", 15f, MUTED).apply { setPadding(0, dp(14), 0, 0) }
        appList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(button("Ilovalarni tekshirish") {
            status.text = "Tekshirilmoqda..."
            background({ checkApps(context) }, { status.text = it }) { found ->
                status.text = "${found.size} ta ilova tekshirildi. Yuqori ball virus degani emas."
                fill(appList, found)
            }
        })
        addView(status)
        addView(appList)
    }

    // ---------- 5. Virus ----------

    private fun virusPage() = page("Antivirus", "Ilovalar va APK fayllarni tekshirish") {
        val ring = ScanCircle(context)
        val status = label("", 15f, MUTED).apply { gravity = Gravity.CENTER }
        val results = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val input = EditText(context).apply {
            hint = "Qo‘shimcha: VirusTotal kaliti (shart emas)"
            setText(prefs().getString("key", ""))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            textSize = 14f
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            background = rounded(CARD)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        ring.setOnClickListener {
            if (ring.scanning) return@setOnClickListener
            val key = input.text.toString().trim()
            prefs().edit().putString("key", key).apply()
            ring.start()
            results.removeAllViews()
            status.text = "Tekshirilmoqda. Ilovani yopmang..."
            val files = canReadFiles()
            background({
                virusScan(context, key, files) { percent, text ->
                    runOnUiThread { ring.update(percent); status.text = text }
                }
            }, { ring.finish(null); status.text = it }) { report ->
                ring.finish(report.safety)
                status.text = report.summary
                report.items.forEach { f -> results.addView(resultRow(f)) }
            }
        }
        ring.pressAnimation()
        addView(ring, LinearLayout.LayoutParams(MATCH_PARENT, dp(330)))
        addView(status)
        addView(results)
        addView(button("APK fayllarni ham tekshirishga ruxsat") {
            if (hasStorage()) status.text = "Ruxsat berilgan."
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(16) })
        addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        addView(label("Virus bazasi avtomatik yangilanadi. VirusTotal kaliti faqat qo‘shimcha tekshiruv uchun.", 12f, MUTED))
    }

    private fun canReadFiles() =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    private val removable = mutableListOf<Pair<String, View>>()

    private fun resultRow(f: Finding): View = card().apply {
        val icon = f.pkg?.let { runCatching { packageManager.getApplicationIcon(it) }.getOrNull() }
        val image = ImageView(context)
        if (icon != null) image.setImageDrawable(icon) else image.setImageResource(R.drawable.ic_apps)
        addView(image, LinearLayout.LayoutParams(dp(44), dp(44)))
        val color = if (f.danger) CORAL else if (f.safe) MINT else AMBER
        val state = if (f.danger) "Xavfli" else if (f.safe) "Toza ko‘rinadi" else "Shubhali"
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            addView(label(f.name, 15f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(label(state, 12f, color))
        }
        addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val clean = label("Virusdan\ntozalash", 12f).apply {
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = if (f.safe) rounded(0xFF2A3560.toInt(), radius = 18) else rounded(CORAL, VIOLET, radius = 18)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            pressAnimation()
        }
        val row = this
        clean.setOnClickListener { clean(f, row) }
        addView(clean)
        setOnClickListener {
            AlertDialog.Builder(context).setTitle(f.name).setMessage(f.detail).setPositiveButton("Yopish", null).show()
        }
        f.pkg?.let { removable.add(it to row) }
    }

    private fun clean(f: Finding, row: View) {
        val what = if (f.pkg != null) "ilovani" else "faylni"
        val warning = if (f.safe) "Bunda virus belgisi topilmadi. " else ""
        AlertDialog.Builder(this)
            .setTitle(f.name)
            .setMessage("${warning}Tozalash $what butunlay o‘chiradi, ichidagi ma’lumotlar yo‘qolishi mumkin. Davom etasizmi?")
            .setPositiveButton("O‘chirish") { _, _ ->
                if (f.pkg != null) {
                    startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${f.pkg}")))
                } else if (f.file?.delete() == true) {
                    (row.parent as? LinearLayout)?.removeView(row)
                } else {
                    Toast.makeText(this, "O‘chirib bo‘lmadi", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Bekor qilish", null)
            .show()
    }
}
