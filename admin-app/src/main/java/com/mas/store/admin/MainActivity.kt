package com.mas.store.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest

private val Bg = Color.Black
private val Glass = Color(0xFFBFD2FF).copy(alpha = 0.10f)
private val Edge = Color.White.copy(alpha = 0.22f)
private val Accent = Color(0xFF5CD6FF)
private val Sub = Color(0xFF9FB0D8)
private val Green = Color(0xFF4ADE80)
private val Red = Color(0xFFFF6B6B)
private val Amber = Color(0xFFFFB84D)

object Demo {
    var on = false
    var tab = -1
    val payments = listOf(
        JSONObject("""{"id":1,"developer":"أحمد محمد","plan_id":"pro","amount_egp":600,"txn_number":"88341290","sender_phone":"01098765432","status":"pending","created_at":"2026-12-01T20:14"}"""),
        JSONObject("""{"id":2,"developer":"سارة علي","plan_id":"normal","amount_egp":300,"txn_number":"77120554","sender_phone":"","status":"approved","created_at":"2026-11-30T15:02"}"""))
    val developers = listOf(
        JSONObject("""{"user_id":"u1","first_name":"أحمد","last_name":"محمد","age":24,"email":"ahmed@example.com","plan_id":"pro","plan_status":"active"}"""),
        JSONObject("""{"user_id":"u2","first_name":"سارة","last_name":"علي","age":19,"email":"sara@example.com","plan_id":"normal","plan_status":"suspended"}"""))
    val apps = listOf(
        JSONObject("""{"id":"city-game","name_en":"لعبة المدينة","name_ar":"لعبة المدينة","subtitle_en":"","subtitle_ar":"","description_en":"","description_ar":"","category":"game","version":"1.2.0","version_code":3,"size_bytes":44000000,"package":"com.demo.city","status":"pending","developer":"أحمد محمد"}"""),
        JSONObject("""{"id":"photo-edit","name_en":"محرر الصور","name_ar":"محرر الصور","subtitle_en":"","subtitle_ar":"","description_en":"","description_ar":"","category":"app","version":"2.0.1","version_code":8,"size_bytes":21000000,"package":"com.demo.photo","status":"published","developer":"سارة علي"}"""))
    val stats = JSONObject("""{"developers":2,"active_developers":1,"pending_payments":1,"apps_total":2,"apps_published":1,"apps_pending":1}""")
    val plans = listOf(
        JSONObject("""{"id":"normal","name_en":"Normal","name_ar":"العادية","price_egp":300,"max_apps":5,"max_games":5,"max_app_mb":40,"max_game_mb":80,"needs_approval":true}"""),
        JSONObject("""{"id":"pro","name_en":"Pro","name_ar":"برو","price_egp":600,"max_apps":10,"max_games":5,"max_app_mb":90,"max_game_mb":80,"needs_approval":false}"""),
        JSONObject("""{"id":"promax","name_en":"Pro Max","name_ar":"برو ماكس","price_egp":1200,"max_apps":15,"max_games":10,"max_app_mb":90,"max_game_mb":90,"needs_approval":false}"""))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Demo.on = intent.getBooleanExtra("demo", false)
        Demo.tab = intent.getStringExtra("tab")?.toIntOrNull() ?: -1
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AdminApp()
            }
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Glass).border(1.dp, Edge, shape).padding(14.dp), content = content)
}

@Composable
fun Btn(label: String, color: Color = Accent, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(Modifier.clip(shape).background(color.copy(alpha = 0.18f)).border(0.8.dp, color.copy(alpha = 0.6f), shape).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun Input(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false, num: Boolean = false) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.07f)).border(0.6.dp, Edge, shape).padding(14.dp)) {
        if (value.isEmpty()) Text(hint, color = Sub, fontSize = 14.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = if (num) KeyboardType.Number else KeyboardType.Text),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
    }
}

private fun statusAr(s: String) = when (s) {
    "pending" -> "قيد المراجعة"; "published" -> "منشور"; "unlisted" -> "مخفي"; "rejected" -> "مرفوض"
    "active" -> "نشط"; "suspended" -> "موقوف"; "banned" -> "محظور"; "approved" -> "مقبول"; "none" -> "بدون باقة"
    else -> s
}

private fun planAr(id: String) = when (id) { "normal" -> "العادية"; "pro" -> "برو"; "promax" -> "برو ماكس"; else -> id }

@Composable
fun AdminApp() {
    var signed by remember { mutableStateOf(Demo.on) }
    var waitEmail by remember { mutableStateOf<String?>(null) }
    var codeMode by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Bg)
        .windowInsetsPadding(WindowInsets.systemBars)) {
        if (waitEmail != null && codeMode) Otp(waitEmail!!, { waitEmail = null; codeMode = false; signed = true }, { codeMode = false })
        else if (waitEmail != null) WaitConfirm(waitEmail!!, { waitEmail = null }, { codeMode = true })
        else if (!signed) Login({ signed = true }, { waitEmail = it }) else Home()
    }
}

@Composable
fun Login(onOk: () -> Unit, onWait: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var em by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("إدارة MAS", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Text("لوحة تحكم المتجر (نسخة تجريبية)", color = Sub, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Card {
            Input(em, { em = it }, "البريد الإلكتروني")
            Spacer(Modifier.height(10.dp))
            Input(pw, { pw = it }, "كلمة المرور", secret = true)
            err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Red, fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Btn(if (busy) "..." else "تسجيل الدخول") {
                if (!busy) { busy = true; err = null
                    scope.launch { val r = withContext(Dispatchers.IO) { Api.login(em, pw) }; busy = false
                        if (r == null) onOk() else err = if (r == "This account is not an admin") "هذا الحساب ليس حساب المشرف" else "بيانات الدخول غير صحيحة" } }
            }
            Spacer(Modifier.height(8.dp))
            Btn(if (busy) "..." else "أول مرة: إنشاء حساب المشرف", color = Sub) {
                if (!busy) { busy = true; err = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Api.signUp(em, pw) }
                        busy = false
                        if (r != null) err = "تعذر إنشاء الحساب" else onWait(em.trim())
                    } }
            }
        }
    }
}

@Composable
fun WaitConfirm(em: String, onSignIn: () -> Unit, onCode: () -> Unit) {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("تأكيد البريد الإلكتروني", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("أرسلنا رابط تأكيد إلى $em", color = Sub, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Card {
            Text("افتح البريد واضغط على رابط التأكيد، ثم عد هنا وسجل الدخول. صلاحيات المشرف تعمل فقط مع بريد المشرف المعتمد.", color = Color.White, fontSize = 14.sp)
            info?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Accent, fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Btn("تم التأكيد - تسجيل الدخول") { onSignIn() }
            Spacer(Modifier.height(8.dp))
            Btn("إعادة إرسال البريد", color = Sub) { scope.launch { val e = withContext(Dispatchers.IO) { Api.resendCode(em) }; info = if (e == null) "تم إرسال البريد مرة أخرى" else "تعذر الإرسال" } }
            Spacer(Modifier.height(4.dp))
            Btn("إدخال رمز بدلاً من ذلك", color = Sub) { onCode() }
        }
    }
}

@Composable
fun Otp(em: String, onOk: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("تأكيد البريد الإلكتروني", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("أدخل الرمز المكون من 6 أرقام المرسل إلى $em", color = Sub, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Card {
            Input(code, { code = it.filter(Char::isDigit).take(6) }, "الرمز (6 أرقام)", num = true)
            err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Red, fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Btn(if (busy) "..." else "تأكيد") {
                if (!busy && code.length == 6) { busy = true; err = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Api.verifySignup(em, code) }
                        if (r != null) { busy = false; err = "الرمز غير صحيح أو منتهي"; return@launch }
                        val (_, s) = withContext(Dispatchers.IO) { Api.rpc("admin_whoami") }
                        busy = false
                        if (s.trim() == "true") onOk() else err = "هذا البريد ليس بريد المشرف"
                    } }
            }
            Spacer(Modifier.height(8.dp))
            Btn("إعادة إرسال", color = Sub) { scope.launch { withContext(Dispatchers.IO) { Api.resendCode(em) } } }
            Spacer(Modifier.height(4.dp))
            Btn("رجوع", color = Sub) { onBack() }
        }
    }
}

@Composable
fun Home() {
    var tab by remember { mutableIntStateOf(if (Demo.tab in 0..6) Demo.tab else 0) }
    val tabs = listOf("الرئيسية", "المدفوعات", "المطورون", "التطبيقات", "نشر", "الباقات", "الإعدادات")
    Column(Modifier.fillMaxSize()) {
        Text("إدارة MAS", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(20.dp, 16.dp, 20.dp, 8.dp))
        Row(Modifier.padding(horizontal = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t -> Btn(t, if (tab == i) Accent else Sub) { tab = i } }
        }
        Spacer(Modifier.height(10.dp))
        when (tab) {
            0 -> Overview { tab = it }
            1 -> Payments()
            2 -> Developers()
            3 -> AppsTab()
            4 -> PublishTab()
            5 -> PlansTab()
            else -> SettingsTab()
        }
    }
}

@Composable
fun Overview(go: (Int) -> Unit) {
    var st by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(Unit) { st = if (Demo.on) Demo.stats else withContext(Dispatchers.IO) { val (c, s) = Api.rpc("admin_stats"); if (c in 200..299) try { JSONObject(s) } catch (e: Exception) { null } else null } }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Text("نظرة عامة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                val s = st
                if (s == null) Text("جار التحميل...", color = Sub) else {
                    Text("المطورون: ${s.optInt("developers")} (النشطون: ${s.optInt("active_developers")})", color = Sub, fontSize = 13.sp)
                    Text("التطبيقات: ${s.optInt("apps_total")} (منشور: ${s.optInt("apps_published")}، قيد المراجعة: ${s.optInt("apps_pending")})", color = Sub, fontSize = 13.sp)
                    Text("مدفوعات بانتظار القرار: ${s.optInt("pending_payments")}", color = if (s.optInt("pending_payments") > 0) Amber else Sub, fontSize = 13.sp)
                }
            }
        }
        item {
            Card {
                Text("إجراءات سريعة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("المدفوعات") { go(1) }
                    Btn("مراجعة التطبيقات") { go(3) }
                    Btn("نشر تطبيق") { go(4) }
                }
            }
        }
    }
}

@Composable
fun Payments() {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var v by remember { mutableIntStateOf(0) }
    LaunchedEffect(v) { rows = if (Demo.on) Demo.payments else withContext(Dispatchers.IO) { Api.list("admin_list_payments") } }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rows.isEmpty()) item { Text("لا توجد مدفوعات بعد.", color = Sub) }
        items(rows) { p ->
            Card {
                Text(p.optString("developer") + "  ·  " + planAr(p.optString("plan_id")) + "  ·  " + p.optInt("amount_egp") + " جنيه", color = Color.White, fontWeight = FontWeight.Bold)
                Text("رقم التحويل: " + p.optString("txn_number") + (p.optString("sender_phone").takeIf { it.isNotBlank() && it != "null" }?.let { "  ·  من $it" } ?: ""), color = Sub, fontSize = 12.sp)
                Text("الحالة: " + statusAr(p.optString("status")) + "  ·  " + p.optString("created_at").take(16), color = Sub, fontSize = 12.sp)
                if (p.optString("status") == "pending") {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("قبول وتفعيل", Green) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_decide_payment", JSONObject().put("p_id", p.optLong("id")).put("p_ok", true)) }; v++ } }
                        Btn("رفض", Red) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_decide_payment", JSONObject().put("p_id", p.optLong("id")).put("p_ok", false)) }; v++ } }
                    }
                }
            }
        }
    }
}

@Composable
fun Developers() {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var v by remember { mutableIntStateOf(0) }
    LaunchedEffect(v) { rows = if (Demo.on) Demo.developers else withContext(Dispatchers.IO) { Api.list("admin_list_developers") } }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rows.isEmpty()) item { Text("لا يوجد مطورون بعد.", color = Sub) }
        items(rows) { d ->
            Card {
                Text(d.optString("first_name") + " " + d.optString("last_name") + "  ·  " + d.optInt("age") + " سنة", color = Color.White, fontWeight = FontWeight.Bold)
                Text(d.optString("email") + "  ·  باقة " + planAr(d.optString("plan_id")) + " (" + statusAr(d.optString("plan_status")) + ")", color = Sub, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("تفعيل", Green) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "active")) }; v++ } }
                    Btn("إيقاف", Amber) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "suspended")) }; v++ } }
                    Btn("حظر", Red) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "banned")) }; v++ } }
                }
            }
        }
    }
}

@Composable
fun AppsTab() {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var v by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(v) { rows = if (Demo.on) Demo.apps else withContext(Dispatchers.IO) { Api.list("admin_list_apps") } }
    val ed = editing
    if (ed != null) {
        EditApp(ed, onDone = { editing = null; v++ }, onBack = { editing = null })
        return
    }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rows.isEmpty()) item { Text("لا توجد تطبيقات بعد.", color = Sub) }
        items(rows) { a ->
            Card {
                Text(a.optString("name_en") + "  ·  " + (if (a.optString("category") == "game") "لعبة" else "تطبيق") + "  ·  v" + a.optString("version"), color = Color.White, fontWeight = FontWeight.Bold)
                Text(a.optString("package") + "  ·  " + statusAr(a.optString("status")) + "  ·  " + a.optString("developer"), color = Sub, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (a.optString("status") == "pending") Btn("نشر", Green) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_publish", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                    if (a.optString("status") != "unlisted") Btn("إخفاء", Amber) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_unlist", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                    if (a.optString("status") == "unlisted") Btn("إعادة نشر", Green) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_publish", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                    Btn("تعديل") { editing = a }
                    Btn("حذف", Red) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_delete_app", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                }
            }
        }
    }
}

@Composable
fun EditApp(a: JSONObject, onDone: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var nameEn by remember { mutableStateOf(a.optString("name_en")) }
    var nameAr by remember { mutableStateOf(a.optString("name_ar")) }
    var subEn by remember { mutableStateOf(a.optString("subtitle_en")) }
    var subAr by remember { mutableStateOf(a.optString("subtitle_ar")) }
    var descEn by remember { mutableStateOf(a.optString("description_en")) }
    var descAr by remember { mutableStateOf(a.optString("description_ar")) }
    var version by remember { mutableStateOf(a.optString("version")) }
    var cat by remember { mutableStateOf(a.optString("category").ifBlank { "app" }) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("تعديل: " + a.optString("name_en"), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("تطبيق", if (cat == "app") Accent else Sub) { cat = "app" }
                Btn("لعبة", if (cat == "game") Accent else Sub) { cat = "game" }
            }
            Spacer(Modifier.height(10.dp))
            Input(nameEn, { nameEn = it }, "الاسم (إنجليزي)")
            Spacer(Modifier.height(8.dp))
            Input(nameAr, { nameAr = it }, "الاسم (عربي)")
            Spacer(Modifier.height(8.dp))
            Input(subEn, { subEn = it }, "الوصف المختصر (إنجليزي)")
            Spacer(Modifier.height(8.dp))
            Input(subAr, { subAr = it }, "الوصف المختصر (عربي)")
            Spacer(Modifier.height(8.dp))
            Input(descEn, { descEn = it }, "الوصف (إنجليزي)")
            Spacer(Modifier.height(8.dp))
            Input(descAr, { descAr = it }, "الوصف (عربي)")
            Spacer(Modifier.height(8.dp))
            Input(version, { version = it }, "الإصدار")
            err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Red, fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(if (busy) "..." else "حفظ", Green) {
                    if (!busy) { busy = true; err = null
                        scope.launch {
                            val (c, _) = withContext(Dispatchers.IO) {
                                Api.rpc("admin_update_app", JSONObject()
                                    .put("p_app", a.optString("id")).put("p_name_en", nameEn).put("p_name_ar", nameAr)
                                    .put("p_subtitle_en", subEn).put("p_subtitle_ar", subAr)
                                    .put("p_description_en", descEn).put("p_description_ar", descAr)
                                    .put("p_version", version).put("p_category", cat))
                            }
                            busy = false
                            if (c in 200..299) onDone() else err = "تعذر الحفظ"
                        } }
                }
                Btn("رجوع", Sub) { onBack() }
            }
        }
    }
}

@Composable
fun PublishTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pkg by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var nameAr by remember { mutableStateOf("") }
    var subEn by remember { mutableStateOf("") }
    var subAr by remember { mutableStateOf("") }
    var descEn by remember { mutableStateOf("") }
    var descAr by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("app") }
    var apk by remember { mutableStateOf<ByteArray?>(null) }
    var apkName by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            apk = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            apkName = uri.lastPathSegment ?: "app.apk"
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("نشر تطبيق أو لعبة مباشرة", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Text("ينشر فوراً في المتجر بدون حدود باقات.", color = Sub, fontSize = 12.sp)
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("تطبيق", if (cat == "app") Accent else Sub) { cat = "app" }
                Btn("لعبة", if (cat == "game") Accent else Sub) { cat = "game" }
            }
            Spacer(Modifier.height(10.dp))
            Input(nameEn, { nameEn = it }, "الاسم (إنجليزي)")
            Spacer(Modifier.height(8.dp))
            Input(nameAr, { nameAr = it }, "الاسم (عربي)")
            Spacer(Modifier.height(8.dp))
            Input(pkg, { pkg = it }, "اسم الحزمة (com.example.app)")
            Spacer(Modifier.height(8.dp))
            Input(version, { version = it }, "الإصدار (1.0.0)")
            Spacer(Modifier.height(8.dp))
            Input(subEn, { subEn = it }, "الوصف المختصر (إنجليزي، اختياري)")
            Spacer(Modifier.height(8.dp))
            Input(subAr, { subAr = it }, "الوصف المختصر (عربي، اختياري)")
            Spacer(Modifier.height(8.dp))
            Input(descEn, { descEn = it }, "الوصف (إنجليزي، اختياري)")
            Spacer(Modifier.height(8.dp))
            Input(descAr, { descAr = it }, "الوصف (عربي، اختياري)")
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.07f))
                .border(0.6.dp, Edge, RoundedCornerShape(14.dp)).clickable { pick.launch("*/*") }.padding(14.dp)) {
                Text(if (apk == null) "اختر ملف APK" else "$apkName (${apk!!.size / 1048576} م.ب)", color = if (apk == null) Sub else Accent, fontSize = 14.sp)
            }
            err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Red, fontSize = 13.sp) }
            if (done) { Spacer(Modifier.height(8.dp)); Text("تم النشر في المتجر.", color = Green, fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Btn(if (busy) "جار الرفع..." else "نشر الآن", Green) {
                val bytes = apk
                if (busy || bytes == null) return@Btn
                if (nameEn.isBlank() || pkg.isBlank() || version.isBlank()) { err = "الاسم والحزمة والإصدار مطلوبة"; return@Btn }
                busy = true; err = null; done = false
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        val appId = pkg.trim().replace(".", "-")
                        val path = Api.uid + "/" + appId + ".apk"
                        if (!Api.uploadApk(path, bytes)) return@withContext "فشل رفع الملف، حاول مرة أخرى"
                        val (c1, _) = Api.rpc("admin_publish_direct", JSONObject()
                            .put("p_id", appId).put("p_package", pkg.trim()).put("p_category", cat)
                            .put("p_name_en", nameEn).put("p_name_ar", nameAr.ifBlank { nameEn })
                            .put("p_subtitle_en", subEn).put("p_subtitle_ar", subAr)
                            .put("p_description_en", descEn).put("p_description_ar", descAr)
                            .put("p_version", version).put("p_version_code", 1)
                            .put("p_size", bytes.size).put("p_sha256", sha))
                        if (c1 !in 200..299) "تعذر الحفظ، حاول مرة أخرى"
                        else { Api.rpc("admin_set_apk_path", JSONObject().put("p_app", appId).put("p_path", path)); null }
                    }
                    busy = false
                    if (r != null) err = r else done = true
                }
            }
        }
    }
}

@Composable
fun PlansTab() {
    val scope = rememberCoroutineScope()
    var plans by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var v by remember { mutableIntStateOf(0) }
    LaunchedEffect(v) { plans = if (Demo.on) Demo.plans else withContext(Dispatchers.IO) { Api.plans() } }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (plans.isEmpty()) item { Text("جار التحميل...", color = Sub) }
        items(plans) { p -> PlanCard(p) { v++ } }
    }
}

@Composable
fun PlanCard(p: JSONObject, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var price by remember(p.toString()) { mutableStateOf(p.optInt("price_egp").toString()) }
    var maxApps by remember(p.toString()) { mutableStateOf(p.optInt("max_apps").toString()) }
    var maxGames by remember(p.toString()) { mutableStateOf(p.optInt("max_games").toString()) }
    var maxAppMb by remember(p.toString()) { mutableStateOf(p.optInt("max_app_mb").toString()) }
    var maxGameMb by remember(p.toString()) { mutableStateOf(p.optInt("max_game_mb").toString()) }
    var approval by remember(p.toString()) { mutableStateOf(p.optBoolean("needs_approval")) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Card {
        Text(planAr(p.optString("id")) + " (" + p.optString("id") + ")", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Input(price, { price = it.filter(Char::isDigit) }, "السعر بالجنيه شهرياً", num = true)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Input(maxApps, { maxApps = it.filter(Char::isDigit) }, "عدد التطبيقات", num = true) }
            Box(Modifier.weight(1f)) { Input(maxGames, { maxGames = it.filter(Char::isDigit) }, "عدد الألعاب", num = true) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Input(maxAppMb, { maxAppMb = it.filter(Char::isDigit) }, "حجم التطبيق (م.ب)", num = true) }
            Box(Modifier.weight(1f)) { Input(maxGameMb, { maxGameMb = it.filter(Char::isDigit) }, "حجم اللعبة (م.ب)", num = true) }
        }
        Spacer(Modifier.height(8.dp))
        Btn(if (approval) "النشر يحتاج موافقتك" else "النشر مباشر بعد الفحص", if (approval) Amber else Green) { approval = !approval }
        msg?.let { Spacer(Modifier.height(6.dp)); Text(it, color = Green, fontSize = 12.sp) }
        Spacer(Modifier.height(10.dp))
        Btn(if (busy) "..." else "حفظ الباقة") {
            if (!busy) { busy = true; msg = null
                scope.launch {
                    val (c, _) = withContext(Dispatchers.IO) {
                        Api.rpc("admin_upsert_plan", JSONObject()
                            .put("p_id", p.optString("id")).put("p_name_en", p.optString("name_en")).put("p_name_ar", p.optString("name_ar"))
                            .put("p_price", price.toIntOrNull() ?: 0).put("p_max_apps", maxApps.toIntOrNull() ?: 0)
                            .put("p_max_games", maxGames.toIntOrNull() ?: 0).put("p_max_app_mb", maxAppMb.toIntOrNull() ?: 0)
                            .put("p_max_game_mb", maxGameMb.toIntOrNull() ?: 0).put("p_needs_approval", approval))
                    }
                    busy = false
                    if (c in 200..299) { msg = "تم الحفظ"; onSaved() } else msg = "تعذر الحفظ"
                } }
        }
    }
}

@Composable
fun SettingsTab() {
    val scope = rememberCoroutineScope()
    var num by remember { mutableStateOf("") }
    var mail by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val rows = withContext(Dispatchers.IO) { Api.list("admin_get_settings") }
        rows.forEach { if (it.optString("key") == "vodafone_cash_number") num = it.optString("value"); if (it.optString("key") == "admin_email") mail = it.optString("value") }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            Text("رقم فودافون كاش", color = Color.White, fontWeight = FontWeight.Bold)
            Text("يظهر للمطورين في صفحة الاشتراك.", color = Sub, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Input(num, { num = it.filter(Char::isDigit).take(11) }, "01xxxxxxxxx", num = true)
            Spacer(Modifier.height(10.dp))
            Btn("حفظ الرقم") { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_setting", JSONObject().put("p_key", "vodafone_cash_number").put("p_value", num)) }; msg = "تم الحفظ" } }
        }
        Card {
            Text("بريد المشرف", color = Color.White, fontWeight = FontWeight.Bold)
            Text("مرجع إداري فقط. تغيير المشرف الفعلي يحتاج تغيير جدول المشرفين.", color = Sub, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Input(mail, { mail = it }, "admin@example.com")
            Spacer(Modifier.height(10.dp))
            Btn("حفظ البريد") { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_setting", JSONObject().put("p_key", "admin_email").put("p_value", mail)) }; msg = "تم الحفظ" } }
        }
        if (msg.isNotBlank()) Text(msg, color = Green, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
    }
}
