package uz.qoriqchi

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class Junk(val file: File, val reason: String)
data class Risk(val name: String, val pkg: String, val apk: String, val score: Int, val reasons: List<String>)

fun sha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(65536)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun findJunk(root: File): List<Junk> {
    val files = root.walkTopDown()
        .onEnter { it.name != "Android" }
        .filter { it.isFile }
        .toList()
    val result = mutableListOf<Junk>()
    for (f in files) {
        val ext = f.extension.lowercase()
        when {
            ext == "apk" -> result.add(Junk(f, "O‘rnatuvchi fayl"))
            ext == "tmp" || ext == "log" -> result.add(Junk(f, "Vaqtinchalik fayl"))
            f.length() > 200L * 1024 * 1024 -> result.add(Junk(f, "Katta fayl"))
        }
    }
    // Takroriy fayllar: avval hajm, keyin mazmun solishtiriladi. Bittasi saqlab qolinadi.
    val listed = result.map { it.file }.toHashSet()
    files.filter { it.length() > 100 * 1024 }
        .groupBy { it.length() }
        .values.filter { it.size > 1 }
        .forEach { group ->
            group.groupBy { runCatching { sha256(it) }.getOrNull() }
                .filterKeys { it != null }
                .values.forEach { same ->
                    same.sortedBy { it.lastModified() }.drop(1)
                        .filter { it !in listed }
                        .forEach { result.add(Junk(it, "Nusxasi bor: ${same.minBy { s -> s.lastModified() }.name}")) }
                }
        }
    return result.sortedByDescending { it.file.length() }
}

private val DANGEROUS = mapOf(
    "android.permission.READ_SMS" to ("SMS o‘qiydi" to 3),
    "android.permission.RECEIVE_SMS" to ("SMS qabul qiladi" to 3),
    "android.permission.SEND_SMS" to ("SMS yuboradi" to 3),
    "android.permission.SYSTEM_ALERT_WINDOW" to ("Boshqa oynalar ustida chiqa oladi" to 2),
    "android.permission.REQUEST_INSTALL_PACKAGES" to ("Boshqa ilova o‘rnata oladi" to 2),
    "android.permission.READ_CONTACTS" to ("Kontaktlarni o‘qiydi" to 1),
    "android.permission.RECORD_AUDIO" to ("Ovoz yozadi" to 1)
)

private val STORES = setOf(
    "com.android.vending", "com.huawei.appmarket",
    "com.sec.android.app.samsungapps", "com.xiaomi.mipicks"
)

@Suppress("DEPRECATION")
private fun installer(pm: PackageManager, pkg: String): String? = runCatching {
    if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName
    else pm.getInstallerPackageName(pkg)
}.getOrNull()

/** Ruxsatlar va xizmatlar bo‘yicha xavf balli. */
fun rate(p: PackageInfo): Pair<Int, MutableList<String>> {
    var score = 0
    val reasons = mutableListOf<String>()
    p.requestedPermissions?.forEach { perm ->
        DANGEROUS[perm]?.let { (text, points) -> reasons.add(text); score += points }
    }
    if (p.services?.any { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" } == true) {
        reasons.add("Maxsus imkoniyatlar xizmati bor (ekranni boshqara oladi)"); score += 4
    }
    return score to reasons
}

const val SCAN_FLAGS = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES
const val RISKY = 7

fun checkApp(context: Context, p: PackageInfo): Risk? {
    val pm = context.packageManager
    val app = p.applicationInfo ?: return null
    if (app.flags and ApplicationInfo.FLAG_SYSTEM != 0 || p.packageName == context.packageName) return null
    var (score, reasons) = rate(p)
    if (installer(pm, p.packageName) !in STORES) {
        reasons.add("Rasmiy do‘kondan o‘rnatilmagan"); score += 3
    }
    return Risk(app.loadLabel(pm).toString(), p.packageName, app.sourceDir, score, reasons)
}

@Suppress("DEPRECATION")
fun checkApps(context: Context, progress: (Int) -> Unit = {}): List<Risk> {
    val all = context.packageManager.getInstalledPackages(SCAN_FLAGS)
    return all.mapIndexedNotNull { i, p ->
        progress((i + 1) * 100 / all.size)
        checkApp(context, p)
    }.sortedByDescending { it.score }
}

/** Taxminiy baho: har bir shubhali ilova foizni kamaytiradi. */
fun safety(list: List<Risk>): Int =
    (100 - list.filter { it.score >= RISKY }.sumOf { minOf(it.score, 12) }).coerceAtLeast(10)

/** Faqat faylning hash qiymati yuboriladi. null = bazada yo‘q. */
fun virusTotal(hash: String, key: String): Int? {
    val c = URL("https://www.virustotal.com/api/v3/files/$hash").openConnection() as HttpURLConnection
    c.setRequestProperty("x-apikey", key)
    c.connectTimeout = 15000
    c.readTimeout = 15000
    try {
        if (c.responseCode == 404) return null
        if (c.responseCode != 200) error("VirusTotal xatosi: ${c.responseCode}")
        val stats = JSONObject(c.inputStream.bufferedReader().readText())
            .getJSONObject("data").getJSONObject("attributes").getJSONObject("last_analysis_stats")
        return stats.getInt("malicious")
    } finally {
        c.disconnect()
    }
}
