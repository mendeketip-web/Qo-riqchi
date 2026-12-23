package uz.qoriqchi

import android.content.Context
import android.os.Environment
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Finding(val name: String, val detail: String, val danger: Boolean, val pkg: String? = null, val file: File? = null,
                   val safe: Boolean = false)
data class Report(val items: List<Finding>, val summary: String, val safety: Int)

/** Antiviruslarni sinash uchun xalqaro zararsiz EICAR faylining barmoq izi. */
private const val EICAR = "275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f"
private const val CLOUD_LIMIT = 8

private const val BASE_URL = "https://github.com/mendeketip-web/Qo-riqchi/releases/download/baza/apk-hashes.txt"

/** Virus bazasini kuniga bir marta yuklaydi. Internet bo‘lmasa, eski nusxa ishlatiladi. */
private fun loadBase(context: Context): Set<String> {
    val cache = File(context.filesDir, "apk-hashes.txt")
    if (System.currentTimeMillis() - cache.lastModified() > 24 * 60 * 60 * 1000L) {
        runCatching {
            val c = URL(BASE_URL).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 30000
            try {
                check(c.responseCode == 200)
                val temp = File(context.filesDir, "apk-hashes.tmp")
                c.inputStream.use { input -> temp.outputStream().use { input.copyTo(it) } }
                check(temp.renameTo(cache))
            } finally {
                c.disconnect()
            }
        }
    }
    return if (cache.exists()) cache.readLines().toHashSet() else emptySet()
}

private class Target(val name: String, val path: String, val score: Int, val reasons: List<String>,
                     val pkg: String? = null, val file: File? = null)

@Suppress("DEPRECATION")
fun virusScan(context: Context, key: String, includeFiles: Boolean, progress: (Int, String) -> Unit): Report {
    val localEnd = if (key.isEmpty()) 100 else 40
    val apps = checkApps(context) { progress(it * localEnd / 200, "Ilovalar tekshirilmoqda...") }
        .map { Target(it.name, it.apk, it.score, it.reasons, pkg = it.pkg) }

    val findings = mutableListOf<Finding>()
    val apks = mutableListOf<Target>()
    var fileCount = 0
    if (includeFiles) {
        val files = Environment.getExternalStorageDirectory().walkTopDown()
            .onEnter { it.name != "Android" }
            .filter { it.isFile && (it.extension.lowercase() in setOf("apk", "com", "txt") && (it.extension.lowercase() == "apk" || it.length() < 200)) }
            .toList()
        files.forEachIndexed { i, f ->
            progress(localEnd / 2 + (i + 1) * (localEnd / 2) / files.size, "Fayllar tekshirilmoqda...")
            fileCount++
            if (f.extension.lowercase() == "apk") {
                val info = context.packageManager.getPackageArchiveInfo(f.path, SCAN_FLAGS)
                if (info != null) {
                    val (score, reasons) = rate(info)
                    apks.add(Target(f.name, f.path, score, reasons, file = f))
                }
            } else if (runCatching { sha256(f) }.getOrNull() == EICAR) {
                findings.add(Finding(f.name, "EICAR sinov fayli aniqlandi (zararsiz sinov)", true, file = f))
            }
        }
    }

    val all = apps + apks
    val infected = mutableSetOf<String>()
    val notes = mutableMapOf<String, String>()
    var checked = 0
    var failed = 0
    progress(localEnd / 2, "Virus bazasi yuklanmoqda...")
    val base = loadBase(context)
    if (base.isNotEmpty()) {
        all.forEachIndexed { i, t ->
            progress(localEnd / 2 + (i + 1) * (localEnd / 2) / all.size, "Bazadan tekshirilmoqda...")
            if (runCatching { sha256(File(t.path)) }.getOrNull() in base) {
                infected.add(t.path)
                findings.add(Finding(t.name, "Virus bazasida topildi (MalwareBazaar)", true, t.pkg, t.file))
            }
        }
    }
    if (key.isNotEmpty()) {
        // Bepul kalit daqiqasiga 4 ta so‘rov qabul qiladi.
        val queue = all.filter { it.score > 0 && it.path !in infected }.sortedByDescending { it.score }.take(CLOUD_LIMIT)
        queue.forEachIndexed { i, t ->
            progress(localEnd + i * (100 - localEnd) / queue.size, "Virus bazasi: ${i + 1} / ${queue.size}")
            if (i > 0) Thread.sleep(16000)
            runCatching { virusTotal(sha256(File(t.path)), key) }
                .onSuccess { bad ->
                    notes[t.path] = if (bad == null) "VirusTotal bazasida yo‘q" else "VirusTotal: tahdid topilmadi"
                    if (bad != null) checked++
                    if (bad != null && bad > 0) {
                        infected.add(t.path)
                        findings.add(Finding(t.name, "$bad ta antivirus xavfli deb topdi", true, t.pkg, t.file))
                    }
                }
                .onFailure { failed++ }
        }
    }
    progress(100, "Yakunlanmoqda...")

    all.filter { it.score >= RISKY && it.path !in infected }.forEach {
        findings.add(Finding(it.name, it.reasons.joinToString(", "), false, it.pkg, it.file))
    }
    val dangers = findings.count { it.danger }
    val warnings = findings.size - dangers
    var summary = "${apps.size} ta ilova, $fileCount ta fayl tekshirildi.\nXavfli: $dangers, shubhali: $warnings"
    summary += when {
        key.isEmpty() -> ""
        failed > 0 -> "\nVirus bazasida $failed ta so‘rov bajarilmadi. Internet va kalitni tekshiring."
        else -> "\nVirus bazasida $checked ta ilova/fayl topildi va tekshirildi."
    }
    summary += if (base.isEmpty()) "\nAvtomatik virus bazasi hali yuklanmagan."
        else "\nBazadagi ${base.size} ta virus bilan solishtirildi."
    if (!includeFiles) summary += "\nAPK fayllar tekshirilmadi: ruxsat berilmagan."
    val safety = (100 - dangers * 35 - warnings * 6).coerceIn(5, 100)
    // Ro‘yxat: avval xavfli, keyin shubhali, so‘ng qolgan ilova va fayllar.
    val listed = findings.map { it.pkg ?: it.file?.path }.toHashSet()
    val rest = all.filter { (it.pkg ?: it.file?.path) !in listed }.map {
        Finding(it.name, notes[it.path] ?: "Xavf belgisi topilmadi", false, it.pkg, it.file, safe = true)
    }
    return Report(findings.sortedByDescending { it.danger } + rest, summary, safety)
}
