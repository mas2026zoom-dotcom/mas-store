package com.mas.store

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A developer app row as returned by dev_my_apps. */
data class DevApp(val id: String, val name: String, val category: String, val version: String, val status: String, val downloads: Long, val rating: Double, val comments: Long)

/** A picked APK that was checked on the phone. */
data class PickedApk(val file: File, val pkg: String, val vc: Long, val vn: String, val size: Long, val sha: String)

object DevApi2 {
    suspend fun checkPin(pin: String): Boolean? = withContext(Dispatchers.IO) {
        val (code, s) = Account.rpc("dev_check_pin", JSONObject().put("p_pin", pin))
        if (code !in 200..299) null else s.trim() == "true"
    }

    suspend fun myApps(): List<DevApp> = withContext(Dispatchers.IO) {
        val (code, s) = Account.rpc("dev_my_apps")
        if (code !in 200..299) return@withContext emptyList()
        try {
            val a = JSONArray(s)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                DevApp(o.optString("id"), o.optString("name_en"), o.optString("category"), o.optString("version"), o.optString("status"),
                    o.optLong("downloads"), o.optDouble("rating", 0.0), o.optLong("comments"))
            }
        } catch (e: Exception) { emptyList() }
    }

    /** Copy the chosen file to cache while hashing it, and read package/version from it. Returns an error text on failure. */
    suspend fun pick(ctx: Context, uri: Uri, maxBytes: Long): Pair<PickedApk?, String?> = withContext(Dispatchers.IO) {
        try {
            val out = File(ctx.cacheDir, "dev-upload.apk")
            val md = MessageDigest.getInstance("SHA-256")
            var n = 0L
            ctx.contentResolver.openInputStream(uri)!!.use { i ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = i.read(buf)
                        if (r < 0) break
                        n += r
                        if (n > maxBytes) { out.delete(); return@withContext null to "File is larger than your plan allows" }
                        o.write(buf, 0, r); md.update(buf, 0, r)
                    }
                }
            }
            @Suppress("DEPRECATION")
            val pi = ctx.packageManager.getPackageArchiveInfo(out.absolutePath, 0) ?: return@withContext null to "This is not a valid APK"
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            PickedApk(out, pi.packageName, androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pi), pi.versionName ?: "", n, sha) to null
        } catch (e: Exception) { null to "Could not read the file" }
    }

    /** Upload to the private dev-uploads bucket (Supabase Storage, up to 50 MB on the free tier). Returns an error text or null. */
    suspend fun upload(apk: PickedApk, uid: String, appId: String): String? = withContext(Dispatchers.IO) {
        if (apk.size > 50L * 1048576) return@withContext "Files above 50 MB use the relay, which is not enabled yet"
        val tok = Account.token() ?: return@withContext "Sign in again"
        try {
            val c = URL(Cfg.URL + "/storage/v1/object/dev-uploads/$uid/$appId-${apk.vc}.apk").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.setFixedLengthStreamingMode(apk.size)
            c.setRequestProperty("apikey", Cfg.KEY)
            c.setRequestProperty("Authorization", "Bearer $tok")
            c.setRequestProperty("Content-Type", "application/vnd.android.package-archive")
            c.setRequestProperty("x-upsert", "true")
            apk.file.inputStream().use { i -> c.outputStream.use { o -> i.copyTo(o) } }
            if (c.responseCode in 200..299) null else "Upload failed (" + c.responseCode + ")"
        } catch (e: Exception) { "No connection" }
    }

    suspend fun register(id: String, apk: PickedApk, category: String, nameEn: String, nameAr: String, subEn: String, subAr: String, descEn: String, descAr: String): String? =
        withContext(Dispatchers.IO) {
            val (code, s) = Account.rpc(
                "dev_register_app",
                JSONObject().put("p_id", id).put("p_package", apk.pkg).put("p_category", category).put("p_name_en", nameEn).put("p_name_ar", nameAr)
                    .put("p_subtitle_en", subEn).put("p_subtitle_ar", subAr).put("p_description_en", descEn).put("p_description_ar", descAr)
                    .put("p_version", apk.vn).put("p_version_code", apk.vc).put("p_size", apk.size).put("p_sha256", apk.sha)
            )
            if (code in 200..299) null else try { JSONObject(s).optString("message").ifEmpty { "Error" } } catch (e: Exception) { "Error" }
        }
}

@Composable
fun DevDashboard(status: DevStatus) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var unlocked by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf<String?>(null) }
    var apps by remember { mutableStateOf<List<DevApp>>(emptyList()) }
    var publishing by remember { mutableStateOf(false) }
    val plan = PLANS.firstOrNull { it.id == status.planId }

    val tNa = tr("Not available right now (maybe locked, try later).", "مش متاح دلوقتي (ممكن اتقفل مؤقتًا).")
    val tWrong = tr("Wrong PIN.", "الرمز غلط.")
    if (!unlocked) {
        Text(tr("Enter your developer PIN", "اكتب رمز المطوّر"), color = textColor(), fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
        Field(pin, { pin = it.filter { c -> c.isDigit() }.take(6) }, "••••••", secret = true)
        pinErr?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 12.5.sp) }
        PrimaryBtn(tr("Open dashboard", "فتح لوحة المطوّر"), pin.length == 6) {
            scope.launch {
                val r = DevApi2.checkPin(pin)
                if (r == true) { unlocked = true; pinErr = null } else pinErr = if (r == null) tNa else tWrong
                pin = ""
            }
        }
        return
    }
    LaunchedEffect(publishing) { if (!publishing) apps = DevApi2.myApps() }
    if (publishing && plan != null) { PublishForm(status, plan) { publishing = false }; return }

    Text(tr("Your apps and games", "تطبيقاتك وألعابك"), color = textColor(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
    if (apps.isEmpty()) Text(tr("Nothing published yet.", "لسه ما نشرتش حاجة."), color = subColor(), fontSize = 13.sp)
    apps.forEach { a ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(a.name + "  ·  v" + a.version, color = textColor(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                a.status + "  ·  " + tr("downloads ", "تحميلات ") + a.downloads + "  ·  " + tr("rating ", "تقييم ") + "%.1f".format(a.rating) + "  ·  " + tr("comments ", "تعليقات ") + a.comments,
                color = subColor(), fontSize = 12.sp
            )
        }
    }
    PrimaryBtn(tr("Publish a new app or game", "نشر تطبيق أو لعبة جديدة")) { publishing = true }
}

@Composable
fun PublishForm(status: DevStatus, plan: Plan, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf("app") }
    var nameEn by remember { mutableStateOf("") }
    var nameAr by remember { mutableStateOf("") }
    var subEn by remember { mutableStateOf("") }
    var subAr by remember { mutableStateOf("") }
    var descEn by remember { mutableStateOf("") }
    var descAr by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<PickedApk?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val maxBytes = (if (category == "game") plan.gameMb else plan.appMb) * 1048576L
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { val (p, e) = DevApi2.pick(ctx, uri, maxBytes); picked = p; msg = e }
    }
    Text(tr("Publish", "نشر"), color = textColor(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(tr("App", "تطبيق"), category == "app") { category = "app"; picked = null }
        Chip(tr("Game", "لعبة"), category == "game") { category = "game"; picked = null }
    }
    Field(nameEn, { nameEn = it }, tr("Name (English)", "الاسم (إنجليزي)"))
    Field(nameAr, { nameAr = it }, tr("Name (Arabic)", "الاسم (عربي)"))
    Field(subEn, { subEn = it }, tr("Short line (English)", "سطر قصير (إنجليزي)"))
    Field(subAr, { subAr = it }, tr("Short line (Arabic)", "سطر قصير (عربي)"))
    Field(descEn, { descEn = it }, tr("Description (English)", "الوصف (إنجليزي)"), single = false)
    Field(descAr, { descAr = it }, tr("Description (Arabic)", "الوصف (عربي)"), single = false)
    SmallButton(tr("Choose APK file", "اختيار ملف APK")) { launcher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }
    picked?.let { Text(it.pkg + "  ·  v" + it.vn + " (" + it.vc + ")  ·  " + sizeText(it.size, LocalAr.current), color = subColor(), fontSize = 12.sp) }
    Text(tr("Max size for your plan: ${maxBytes / 1048576} MB", "أقصى حجم لباقتك: ${maxBytes / 1048576} ميجا"), color = subColor(), fontSize = 12.sp)
    if (plan.approval) Text(tr("Your plan needs admin approval before publishing.", "باقتك محتاجة موافقة الأدمن قبل النشر."), color = subColor(), fontSize = 12.sp)
    msg?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 12.5.sp) }
    val ok = picked != null && nameEn.trim().length >= 2 && nameAr.trim().length >= 2 && !busy
    PrimaryBtn(if (busy) "…" else tr("Upload and submit", "رفع وإرسال"), ok) {
        val p = picked ?: return@PrimaryBtn
        busy = true; msg = null
        scope.launch {
            val id = "dev-" + p.pkg.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
            val up = DevApi2.upload(p, status.userId ?: "", id)
            val reg = if (up == null) DevApi2.register(id, p, category, nameEn.trim(), nameAr.trim(), subEn.trim(), subAr.trim(), descEn.trim(), descAr.trim()) else up
            busy = false
            if (reg == null) onDone() else msg = reg
        }
    }
    SmallButton(tr("Cancel", "إلغاء")) { onDone() }
}
