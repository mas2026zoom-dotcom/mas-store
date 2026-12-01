package com.mas.store

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Cfg {
    const val URL = "https://sbbnsgfnkejkzferjkxh.supabase.co"
    const val KEY = "sb_publishable_PWjlGEYQ818z_LN-b9vXJg_rym1AglX"
    const val REDIRECT = "com.mas.store://auth"
    const val GOOGLE_ON = false
}

data class AppStat(val downloads: Long, val avg: Double, val count: Long)
data class Cm(val id: Long, val name: String, val body: String, val date: String, val mine: Boolean)

object Account {
    var email by mutableStateOf<String?>(null)
    var name by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var version by mutableStateOf(0)
    val signedIn: Boolean get() = email != null

    private var access = ""
    private var refresh = ""
    private var exp = 0L
    private var prefs: SharedPreferences? = null
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("mas_acct", Context.MODE_PRIVATE)
        prefs = p
        refresh = p.getString("r", "") ?: ""
        email = p.getString("e", null)
        name = p.getString("n", null)
        if (refresh.isNotEmpty()) scope.launch {
            if (ensure()) loadName()
        }
    }

    private fun http(method: String, path: String, body: JSONObject?, token: String?): Pair<Int, String> {
        return try {
            val c = URL(Cfg.URL + path).openConnection() as HttpURLConnection
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("apikey", Cfg.KEY)
            c.setRequestProperty("Content-Type", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer " + token)
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val s = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            code to s
        } catch (e: Exception) {
            -1 to ""
        }
    }

    private fun adopt(j: JSONObject): Boolean {
        val a = j.optString("access_token")
        if (a.isEmpty()) return false
        access = a
        refresh = j.optString("refresh_token", refresh)
        exp = System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600)
        val u = j.optJSONObject("user")
        val em = u?.optString("email") ?: ""
        if (em.isNotEmpty()) email = em
        if (email == null) email = "account"
        prefs?.edit()?.putString("r", refresh)?.putString("e", email)?.apply()
        return true
    }

    private fun localOut() {
        access = ""; refresh = ""; exp = 0
        email = null; name = null
        prefs?.edit()?.clear()?.apply()
        version++
    }

    private fun ensure(): Boolean {
        if (refresh.isEmpty()) return false
        val now = System.currentTimeMillis() / 1000
        if (access.isNotEmpty() && now < exp - 60) return true
        val (code, s) = http("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh), null)
        if (code in 200..299) {
            return try { adopt(JSONObject(s)) } catch (e: Exception) { false }
        }
        if (code == 400 || code == 401 || code == 403) localOut()
        return false
    }

    /** Current access token (refreshed when needed), or null when signed out. Call off the main thread. */
    fun token(): String? = if (refresh.isNotEmpty() && ensure()) access else null

    fun rpc(fn: String, args: JSONObject = JSONObject()): Pair<Int, String> {
        val tok = if (refresh.isNotEmpty() && ensure()) access else null
        return http("POST", "/rest/v1/rpc/" + fn, args, tok)
    }

    private fun parseErr(code: Int, s: String, ar: Boolean): String {
        if (code == -1) return if (ar) "مفيش اتصال بالإنترنت." else "No internet connection."
        val m = try {
            val j = JSONObject(s)
            j.optString("msg").ifEmpty { j.optString("message") }.ifEmpty { j.optString("error_description") }
        } catch (e: Exception) { "" }
        val l = m.lowercase()
        return when {
            l.contains("invalid login") -> if (ar) "الإيميل أو كلمة السر غلط." else "Wrong email or password."
            l.contains("already") -> if (ar) "الإيميل ده متسجل قبل كده، سجّل دخول." else "This email is already registered. Sign in."
            l.contains("password") && l.contains("least") -> if (ar) "كلمة السر لازم تكون 6 حروف على الأقل." else "Password must be at least 6 characters."
            l.contains("too many") -> if (ar) "محاولات كتير، جرّب بعد شوية." else "Too many attempts, try again later."
            l.contains("sign in required") -> if (ar) "لازم تسجّل دخول الأول." else "Sign in first."
            l.contains("display name") -> if (ar) "اكتب اسم العرض الأول." else "Set a display name first."
            l.contains("2-30") -> if (ar) "الاسم لازم يكون من 2 لـ 30 حرف." else "Name must be 2-30 characters."
            m.isNotEmpty() -> m
            else -> if (ar) "حصلت مشكلة، حاول تاني." else "Something went wrong, try again."
        }
    }

    private fun loadName() {
        val (code, s) = rpc("store_my_name")
        if (code in 200..299) {
            val t = s.trim()
            val n = if (t.isEmpty() || t == "null") null else try { JSONArray("[" + t + "]").getString(0) } catch (e: Exception) { null }
            name = n
            prefs?.edit()?.putString("n", n)?.apply()
        }
        version++
    }

    private fun fetchUser() {
        val (code, s) = http("GET", "/auth/v1/user", null, access)
        if (code in 200..299) try {
            val em = JSONObject(s).optString("email")
            if (em.isNotEmpty()) { email = em; prefs?.edit()?.putString("e", em)?.apply() }
        } catch (e: Exception) { }
    }

    fun signIn(em: String, pw: String, ar: Boolean) {
        busy = true; error = null
        scope.launch {
            val (code, s) = http("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", em.trim()).put("password", pw), null)
            val ok = code in 200..299 && (try { adopt(JSONObject(s)) } catch (e: Exception) { false })
            if (ok) loadName()
            else error = parseErr(code, s, ar)
            busy = false
        }
    }

    fun signUp(em: String, pw: String, nm: String, ar: Boolean) {
        val n = nm.trim()
        if (n.length < 2 || n.length > 30) { error = if (ar) "الاسم لازم يكون من 2 لـ 30 حرف." else "Name must be 2-30 characters."; return }
        busy = true; error = null
        scope.launch {
            val body = JSONObject().put("email", em.trim()).put("password", pw).put("data", JSONObject().put("app", "store"))
            val (code, s) = http("POST", "/auth/v1/signup", body, null)
            if (code in 200..299) {
                val ok = try { adopt(JSONObject(s)) } catch (e: Exception) { false }
                if (ok) setName(n, ar)
                else error = if (ar) "اتبعتلك إيميل تأكيد، أكّده وبعدين سجّل دخول." else "Check your email to confirm, then sign in."
            } else error = parseErr(code, s, ar)
            busy = false
        }
    }

    fun setName(n: String, ar: Boolean) {
        val (code, s) = rpc("store_set_name", JSONObject().put("p_name", n.trim()))
        if (code in 200..299) { name = n.trim(); prefs?.edit()?.putString("n", name)?.apply(); version++ }
        else error = parseErr(code, s, ar)
    }

    fun saveName(n: String, ar: Boolean) {
        busy = true; error = null
        scope.launch { setName(n, ar); busy = false }
    }

    fun google(ctx: Context) {
        val u = Uri.parse(Cfg.URL + "/auth/v1/authorize?provider=google&redirect_to=" + Uri.encode(Cfg.REDIRECT))
        val i = Intent(Intent.ACTION_VIEW, u)
        if (ctx !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (e: Exception) { error = "No browser" }
    }

    fun handleCallback(uri: Uri?, ar: Boolean) {
        if (uri == null || uri.scheme != "com.mas.store") return
        val frag = uri.fragment ?: uri.query ?: return
        val m = frag.split("&").associate {
            val p = it.split("=", limit = 2)
            p[0] to Uri.decode(p.getOrElse(1) { "" }.replace("+", " "))
        }
        if (m["access_token"].isNullOrEmpty()) {
            val d = m["error_description"]
            if (!d.isNullOrEmpty()) error = d
            return
        }
        busy = true; error = null
        scope.launch {
            access = m["access_token"] ?: ""
            refresh = m["refresh_token"] ?: ""
            exp = System.currentTimeMillis() / 1000 + (m["expires_in"]?.toLongOrNull() ?: 3600L)
            if (email == null) email = "account"
            fetchUser()
            prefs?.edit()?.putString("r", refresh)?.putString("e", email)?.apply()
            loadName()
            busy = false
        }
    }

    fun signOut() {
        val t = access
        scope.launch { if (t.isNotEmpty()) http("POST", "/auth/v1/logout", JSONObject(), t) }
        localOut()
    }

    fun deleteAccount(ar: Boolean) {
        busy = true; error = null
        scope.launch {
            val (code, s) = rpc("store_delete_account")
            if (code in 200..299) localOut() else error = parseErr(code, s, ar)
            busy = false
        }
    }

    fun recordDownload(appId: String) {
        if (!signedIn) return
        scope.launch {
            rpc("store_record_download", JSONObject().put("p_app", appId))
            Social.refreshStats()
        }
    }

    fun errText(code: Int, s: String, ar: Boolean) = parseErr(code, s, ar)
}

object Social {
    var stats by mutableStateOf<Map<String, AppStat>>(emptyMap())

    fun refreshStats() {
        Account.scope.launch {
            val (code, s) = Account.rpc("store_stats")
            if (code in 200..299) try {
                val a = JSONArray(s)
                val m = HashMap<String, AppStat>()
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    m[o.optString("app_id")] = AppStat(o.optLong("downloads"), o.optDouble("rating_avg", 0.0), o.optLong("rating_count"))
                }
                stats = m
            } catch (e: Exception) { }
        }
    }
}

private val Gold = Color(0xFFFFC857)

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false, email: Boolean = false, single: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(textColor().copy(alpha = 0.07f)).border(BorderStroke(0.6.dp, hairline()), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) Text(hint, color = subColor().copy(alpha = 0.7f), fontSize = 14.5.sp)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = single,
            textStyle = TextStyle(color = textColor(), fontSize = 14.5.sp),
            cursorBrush = SolidColor(accent()),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else if (email) KeyboardType.Email else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun PrimaryBtn(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF22C7EA), Color(0xFF4F8CFF), Color(0xFF9B6BFF))), alpha = if (enabled) 1f else 0.4f)
            .pressScale { if (enabled) onClick() }.padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp) }
}

@Composable
fun AccountForm() {
    val ctx = LocalContext.current
    val ar = LocalAr.current
    var signup by remember { mutableStateOf(false) }
    var em by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var nm by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (signup) Field(nm, { nm = it }, tr("Display name (public)", "اسم العرض (بيظهر للناس)"))
        Field(em, { em = it }, tr("Email", "الإيميل"), email = true)
        Field(pw, { pw = it }, tr("Password", "كلمة السر"), secret = true)
        PrimaryBtn(
            if (Account.busy) tr("Please wait...", "استنى شوية...") else if (signup) tr("Create account", "إنشاء حساب") else tr("Sign in", "تسجيل دخول"),
            enabled = !Account.busy && em.contains("@") && pw.length >= 6
        ) { if (signup) Account.signUp(em, pw, nm, ar) else Account.signIn(em, pw, ar) }
        if (Cfg.GOOGLE_ON) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).border(BorderStroke(0.8.dp, hairline()), RoundedCornerShape(50))
                .pressScale { Account.google(ctx) }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) { Text(tr("Continue with Google", "المتابعة بحساب Google"), color = textColor(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
        Text(
            if (signup) tr("Have an account? Sign in", "عندك حساب؟ سجّل دخول") else tr("New here? Create an account", "جديد؟ أنشئ حساب"),
            color = accent(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.pressScale { signup = !signup; Account.error = null }.padding(vertical = 4.dp)
        )
        Account.error?.let { Text(it, color = Color(0xFFFF7A8A), fontSize = 12.5.sp) }
    }
}

@Composable
private fun NameForm() {
    val ar = LocalAr.current
    var nm by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("Choose a display name. It is the only thing shown publicly.", "اختار اسم عرض. هو الحاجة الوحيدة اللي بتظهر للناس."), color = subColor(), fontSize = 13.sp)
        Field(nm, { nm = it }, tr("Display name", "اسم العرض"))
        PrimaryBtn(tr("Save", "حفظ"), enabled = !Account.busy && nm.trim().length >= 2) { Account.saveName(nm, ar) }
        Account.error?.let { Text(it, color = Color(0xFFFF7A8A), fontSize = 12.5.sp) }
    }
}

@Composable
fun AccountCard() {
    val ar = LocalAr.current
    var confirmDel by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().glass(26).padding(18.dp)) {
        Text(tr("Account", "الحساب"), color = textColor(), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(10.dp))
        if (!Account.signedIn) {
            Text(
                tr("Sign in to rate apps, comment and count your downloads. Browsing and downloading work without an account.", "سجّل دخول عشان تقيّم وتعلّق وتتحسب تحميلاتك. التصفح والتحميل شغالين من غير حساب."),
                color = subColor(), fontSize = 13.sp
            )
            Spacer(Modifier.height(12.dp))
            AccountForm()
        } else if (Account.name == null) {
            NameForm()
        } else {
            Text(Account.name ?: "", color = textColor(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(Account.email ?: "", color = subColor(), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton(tr("Sign out", "تسجيل خروج")) { Account.signOut() }
                SmallButton(if (confirmDel) tr("Tap again to delete", "اضغط تاني للحذف") else tr("Delete account", "حذف الحساب")) {
                    if (confirmDel) { confirmDel = false; Account.deleteAccount(ar) } else confirmDel = true
                }
            }
            if (confirmDel) Text(
                tr("This deletes your ratings, comments and download counts.", "ده بيمسح تقييماتك وتعليقاتك وعدّاد تحميلاتك."),
                color = subColor(), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
            )
            Account.error?.let { Text(it, color = Color(0xFFFF7A8A), fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
    }
}

@Composable
fun ReviewsSection(app: AppItem) {
    val ar = LocalAr.current
    val scope = rememberCoroutineScope()
    val list = remember { mutableStateListOf<Cm>() }
    var mine by remember { mutableStateOf(0) }
    var text by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    val st = Social.stats[app.id]
    val ver = Account.version
    val signed = Account.signedIn

    LaunchedEffect(app.id, signed, ver, reload) {
        Social.refreshStats()
        val (c, s) = withContext(Dispatchers.IO) { Account.rpc("store_comments_list", JSONObject().put("p_app", app.id)) }
        if (c in 200..299) try {
            val a = JSONArray(s)
            list.clear()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                list.add(Cm(o.optLong("id"), o.optString("name"), o.optString("body"), o.optString("created_at").take(10), o.optBoolean("mine")))
            }
        } catch (e: Exception) { }
        if (signed) {
            val (c2, s2) = withContext(Dispatchers.IO) { Account.rpc("store_my_rating", JSONObject().put("p_app", app.id)) }
            if (c2 in 200..299) mine = s2.trim().toIntOrNull() ?: 0
        } else mine = 0
    }

    SectionTitle(tr("Ratings & reviews", "التقييمات والتعليقات"))
    Column(Modifier.padding(horizontal = 18.dp).fillMaxWidth().glass(20).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (st != null && st.count > 0) String.format("%.1f", st.avg) else "-", color = textColor(), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Column(Modifier.padding(horizontal = 14.dp)) {
                val r = if (st != null) Math.round(st.avg).toInt() else 0
                Row { for (i in 1..5) Text("★", color = if (i <= r) Gold else subColor().copy(alpha = 0.4f), fontSize = 18.sp) }
                Text(
                    (st?.count ?: 0L).toString() + tr(" ratings", " تقييم") + "  ·  " + (st?.downloads ?: 0L).toString() + tr(" downloads", " تحميل"),
                    color = subColor(), fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (!signed) {
            Text(tr("Sign in to rate and comment", "سجّل دخول عشان تقيّم وتعلّق"), color = textColor(), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            AccountForm()
        } else if (Account.name == null) {
            NameForm()
        } else {
            Text(tr("Your rating", "تقييمك"), color = subColor(), fontSize = 12.sp)
            Row(Modifier.padding(vertical = 4.dp)) {
                for (i in 1..5) Text(
                    "★", color = if (i <= mine) Gold else subColor().copy(alpha = 0.4f), fontSize = 32.sp,
                    modifier = Modifier.padding(end = 6.dp).pressScale {
                        mine = i
                        scope.launch {
                            val (c, s) = withContext(Dispatchers.IO) { Account.rpc("store_rate", JSONObject().put("p_app", app.id).put("p_stars", i)) }
                            if (c !in 200..299) msg = Account.errText(c, s, ar)
                            reload++
                        }
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            Field(text, { if (it.length <= 600) text = it }, tr("Write a comment...", "اكتب تعليق..."), single = false)
            Spacer(Modifier.height(8.dp))
            PrimaryBtn(tr("Post comment", "نشر التعليق"), enabled = text.isNotBlank()) {
                val t = text
                scope.launch {
                    val (c, s) = withContext(Dispatchers.IO) { Account.rpc("store_comment", JSONObject().put("p_app", app.id).put("p_body", t)) }
                    if (c in 200..299) { text = ""; msg = null; reload++ } else msg = Account.errText(c, s, ar)
                }
            }
        }
        msg?.let { Text(it, color = Color(0xFFFF7A8A), fontSize = 12.5.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
    Spacer(Modifier.height(12.dp))
    if (list.isEmpty()) {
        Text(tr("No comments yet. Be the first.", "مفيش تعليقات لسه. كن أول واحد."), color = subColor(), fontSize = 13.5.sp, modifier = Modifier.padding(horizontal = 22.dp))
    }
    for (c in list) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 5.dp).fillMaxWidth().glass(18).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, color = textColor(), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(c.date, color = subColor(), fontSize = 11.5.sp)
            }
            Text(c.body, color = textColor().copy(alpha = 0.88f), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
            if (signed) {
                Spacer(Modifier.height(6.dp))
                if (c.mine) Text(tr("Delete", "حذف"), color = accent(), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.pressScale {
                    scope.launch {
                        withContext(Dispatchers.IO) { Account.rpc("store_delete_comment", JSONObject().put("p_id", c.id)) }
                        reload++
                    }
                })
                else Text(tr("Report", "إبلاغ"), color = subColor(), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.pressScale {
                    scope.launch {
                        withContext(Dispatchers.IO) { Account.rpc("store_report", JSONObject().put("p_id", c.id)) }
                        msg = if (ar) "تم الإبلاغ. شكراً." else "Reported. Thank you."
                        reload++
                    }
                })
            }
        }
    }
}
