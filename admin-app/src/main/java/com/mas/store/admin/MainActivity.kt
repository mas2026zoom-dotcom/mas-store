package com.mas.store.admin

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest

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
        Api.init(this)
        Demo.on = intent.getBooleanExtra("demo", false)
        Demo.tab = intent.getStringExtra("tab")?.toIntOrNull() ?: -1
        setContent {
            val dark = isSystemInDarkTheme()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDark provides dark) {
                Box(Modifier.fillMaxSize().background(bgColor()).windowInsetsPadding(WindowInsets.systemBars)) { AdminApp() }
            }
        }
    }
}

private fun statusAr(s: String) = when (s) {
    "pending" -> "قيد المراجعة"; "published" -> "منشور"; "unlisted" -> "مخفي"; "rejected" -> "مرفوض"
    "active" -> "نشط"; "suspended" -> "موقوف"; "banned" -> "محظور"; "approved" -> "مقبول"; "none" -> "بدون باقة"
    else -> s
}
private fun statusColor(s: String) = when (s) {
    "published" -> Good; "rejected" -> Bad; "pending" -> Warn; "active" -> Good
    "suspended" -> Warn; "banned" -> Bad; else -> Color(0xFF5CD6FF)
}
private fun planAr(id: String) = when (id) { "normal" -> "العادية"; "pro" -> "برو"; "promax" -> "برو ماكس"; else -> id }

@Composable
private fun ErrBox(msg: String?) {
    if (!msg.isNullOrBlank()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bad.copy(alpha = 0.12f)).padding(12.dp)) {
            Text(msg, color = Bad, fontSize = 13.sp)
        }
    }
}

@Composable
fun AdminApp() {
    var signed by remember { mutableStateOf(Demo.on || Api.access.isNotBlank()) }
    LaunchedEffect(Unit) {
        if (!Demo.on && Api.access.isNotBlank()) {
            withContext(kotlinx.coroutines.Dispatchers.IO) { Api.ensureFresh() }
            if (Api.access.isBlank()) signed = false
        }
    }
    var waitEmail by remember { mutableStateOf<String?>(null) }
    var codeMode by remember { mutableStateOf(false) }
    if (waitEmail != null && codeMode) Otp(waitEmail!!, { waitEmail = null; codeMode = false; signed = true }, { codeMode = false })
    else if (waitEmail != null) WaitConfirm(waitEmail!!, { waitEmail = null }, { codeMode = true })
    else if (!signed) Login({ signed = true }, { waitEmail = it }) else Home(onLogout = { Api.signOut(); signed = false })
}

@Composable
fun Login(onOk: () -> Unit, onWait: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var em by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "لوحة تحكم المتجر", "إدارة التطبيقات والمطورين والمدفوعات")
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("🛡", "دخول المشرف")
                GField(em, { em = it }, "✉️  البريد الإلكتروني")
                GField(pw, { pw = it }, "🔒  كلمة المرور", secret = true)
                ErrBox(err)
                GButton(if (busy) "..." else "تسجيل الدخول", Modifier.fillMaxWidth(), enabled = !busy) {
                    busy = true; err = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Api.login(em, pw) }
                        busy = false
                        if (r == null) onOk() else err = if (r == "This account is not an admin") "هذا الحساب ليس حساب المشرف" else "بيانات الدخول غير صحيحة"
                    }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    GChip("أول مرة: إنشاء حساب المشرف", subColor()) {
                        if (!busy) {
                            busy = true; err = null
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { Api.signUp(em, pw) }
                                busy = false
                                if (r != null) err = "تعذر إنشاء الحساب" else onWait(em.trim())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WaitConfirm(em: String, onSignIn: () -> Unit, onCode: () -> Unit) {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "تأكيد البريد الإلكتروني", "أرسلنا رابط تأكيد إلى $em")
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("📩", "خطوة أخيرة", "افتح بريدك واضغط رابط التأكيد")
                Text("بعد الضغط على الرابط عد هنا وسجل الدخول. صلاحيات المشرف تعمل فقط مع بريد المشرف المعتمد.", color = textColor(), fontSize = 14.sp)
                if (info != null) Text(info!!, color = accent(), fontSize = 13.sp)
                GButton("تم التأكيد - تسجيل الدخول", Modifier.fillMaxWidth()) { onSignIn() }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GChip("إعادة إرسال البريد") {
                        scope.launch {
                            val e = withContext(Dispatchers.IO) { Api.resendCode(em) }
                            info = if (e == null) "تم إرسال البريد مرة أخرى" else "تعذر الإرسال"
                        }
                    }
                    GChip("إدخال رمز بدلاً من ذلك", subColor()) { onCode() }
                }
            }
        }
    }
}

@Composable
fun Otp(em: String, onOk: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "تأكيد البريد الإلكتروني", "أدخل الرمز المرسل إلى $em")
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GField(code, { code = it.filter(Char::isDigit).take(6) }, "🔢  الرمز (6 أرقام)", num = true)
                ErrBox(err)
                GButton(if (busy) "..." else "تأكيد", Modifier.fillMaxWidth(), enabled = !busy && code.length == 6) {
                    busy = true; err = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Api.verifySignup(em, code) }
                        if (r != null) { busy = false; err = "الرمز غير صحيح أو منتهي"; return@launch }
                        val (_, s) = withContext(Dispatchers.IO) { Api.rpc("admin_whoami") }
                        busy = false
                        if (s.trim() == "true") onOk() else err = "هذا البريد ليس بريد المشرف"
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GChip("إعادة إرسال") { scope.launch { withContext(Dispatchers.IO) { Api.resendCode(em) } } }
                    GChip("رجوع", subColor()) { onBack() }
                }
            }
        }
    }
}

@Composable
fun Home(onLogout: () -> Unit = {}) {
    var tab by remember { mutableIntStateOf(if (Demo.tab in 0..6) Demo.tab else 0) }
    val tabs = listOf("🏠" to "الرئيسية", "💳" to "المدفوعات", "👥" to "المطورون", "🗂" to "التطبيقات", "🚀" to "نشر", "💎" to "الباقات", "⚙️" to "الإعدادات")
    Column(Modifier.fillMaxSize()) {
        Text("إدارة MAS STORE", color = textColor(), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(22.dp, 16.dp, 22.dp, 10.dp))
        Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, (ic, t) -> GChip("$ic $t", if (tab == i) accent() else subColor()) { tab = i } }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> Overview { tab = it }
                1 -> Payments()
                2 -> Developers()
                3 -> AppsTab()
                4 -> PublishTab()
                5 -> PlansTab()
                else -> SettingsTab(onLogout)
            }
        }
    }
}

@Composable
fun Overview(go: (Int) -> Unit) {
    var st by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(Unit) {
        st = if (Demo.on) Demo.stats else withContext(Dispatchers.IO) {
            val (c, s) = Api.rpc("admin_stats")
            if (c in 200..299) try { JSONObject(s) } catch (e: Exception) { null } else null
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "نظرة عامة", "حالة المتجر الآن")
        val s = st
        Reveal(0) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("👥", s?.optInt("developers")?.toString() ?: "…", "المطورون", Modifier.weight(1f))
                StatCard("✅", s?.optInt("active_developers")?.toString() ?: "…", "النشطون", Modifier.weight(1f))
            }
        }
        Reveal(1) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("🗂", s?.optInt("apps_total")?.toString() ?: "…", "التطبيقات", Modifier.weight(1f))
                StatCard("⏳", s?.optInt("pending_payments")?.toString() ?: "…", "مدفوعات تنتظر", Modifier.weight(1f))
            }
        }
        Reveal(2) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("📊", "التطبيقات", "منشور: ${s?.optInt("apps_published") ?: "…"} · قيد المراجعة: ${s?.optInt("apps_pending") ?: "…"}")
                if (s != null && s.optInt("pending_payments") > 0) {
                    Text("لديك مدفوعات بانتظار القرار.", color = Warn, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Reveal(3) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("⚡", "إجراءات سريعة")
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GChip("المدفوعات") { go(1) }
                    GChip("مراجعة التطبيقات") { go(3) }
                    GChip("نشر تطبيق") { go(4) }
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
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "المدفوعات", "راجع تحويلات فودافون كاش وفعّل الباقات")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rows.isEmpty()) item {
                Column(Modifier.glass(22).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("💳", fontSize = 30.sp)
                    Text("لا توجد مدفوعات بعد", color = textColor(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
            items(rows) { p ->
                Column(Modifier.glass(20).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(p.optString("developer"), color = textColor(), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        Pill(statusAr(p.optString("status")), statusColor(p.optString("status")))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("باقة " + planAr(p.optString("plan_id")), color = subColor(), fontSize = 13.sp)
                        Text("${p.optInt("amount_egp")} جنيه", color = accent(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("رقم التحويل: " + p.optString("txn_number") + (p.optString("sender_phone").takeIf { it.isNotBlank() && it != "null" }?.let { "  ·  من $it" } ?: ""), color = subColor(), fontSize = 12.sp)
                    Text(p.optString("created_at").take(16), color = subColor(), fontSize = 11.sp)
                    if (p.optString("status") == "pending") {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            GChip("قبول وتفعيل", Good) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_decide_payment", JSONObject().put("p_id", p.optLong("id")).put("p_ok", true)) }; v++ } }
                            GChip("رفض", Bad) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_decide_payment", JSONObject().put("p_id", p.optLong("id")).put("p_ok", false)) }; v++ } }
                        }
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
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "المطورون", "إدارة حسابات المطورين وباقاتهم")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rows.isEmpty()) item {
                Column(Modifier.glass(22).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("👥", fontSize = 30.sp)
                    Text("لا يوجد مطورون بعد", color = textColor(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
            items(rows) { d ->
                Column(Modifier.glass(20).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Grad), contentAlignment = Alignment.Center) {
                                Text(d.optString("first_name").take(1), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(d.optString("first_name") + " " + d.optString("last_name"), color = textColor(), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text(d.optString("email") + " · " + d.optInt("age") + " سنة", color = subColor(), fontSize = 12.sp)
                            }
                        }
                        Pill(statusAr(d.optString("plan_status")), statusColor(d.optString("plan_status")))
                    }
                    Text("باقة " + planAr(d.optString("plan_id")), color = subColor(), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        GChip("تفعيل", Good) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "active")) }; v++ } }
                        GChip("إيقاف", Warn) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "suspended")) }; v++ } }
                        GChip("حظر", Bad) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "banned")) }; v++ } }
                    }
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
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "التطبيقات", "انشر أو أخفِ أو عدّل أي تطبيق")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (rows.isEmpty()) item {
                Column(Modifier.glass(22).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🗂", fontSize = 30.sp)
                    Text("لا توجد تطبيقات بعد", color = textColor(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
            items(rows) { a ->
                Column(Modifier.glass(20).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Grad), contentAlignment = Alignment.Center) {
                                Text(a.optString("name_en").take(1), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(a.optString("name_en"), color = textColor(), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text((if (a.optString("category") == "game") "لعبة" else "تطبيق") + " · v" + a.optString("version"), color = subColor(), fontSize = 12.sp)
                            }
                        }
                        Pill(statusAr(a.optString("status")), statusColor(a.optString("status")))
                    }
                    Text(a.optString("package") + " · " + a.optString("developer"), color = subColor(), fontSize = 11.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (a.optString("status") == "pending") GChip("نشر", Good) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_publish", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                        if (a.optString("status") != "unlisted") GChip("إخفاء", Warn) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_unlist", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                        if (a.optString("status") == "unlisted") GChip("إعادة نشر", Good) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_publish", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                        GChip("تعديل") { editing = a }
                        GChip("حذف", Bad) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_delete_app", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                    }
                }
            }
        }
    }
}

@Composable
fun ImagePickerCard(
    icon: ByteArray?, iconUrl: String, onPickIcon: () -> Unit,
    shots: List<ByteArray>, onPickShots: () -> Unit, onRemoveShot: (Int) -> Unit,
    title: String, sub: String? = null
) {
    Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("🖼", title, sub)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(84.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (LocalDark.current) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
                    .border(1.dp, if (icon == null) hairline() else accent().copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .pressScale { onPickIcon() },
                contentAlignment = Alignment.Center
            ) {
                val b = remember(icon) { icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                if (b != null) Image(bitmap = b.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else if (iconUrl.isNotBlank()) Text("✓", color = accent(), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                else Text("+", color = subColor(), fontSize = 28.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    if (icon != null) "ستستبدل الأيقونة الحالية" else if (iconUrl.isNotBlank()) "الأيقونة الحالية محفوظة - اضغط للاستبدال" else "اضغط لاختيار الأيقونة",
                    color = textColor(), fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
                Text("مربعة، PNG أو JPG", color = subColor(), fontSize = 12.sp)
            }
        }
        SectionTitle("📸", "لقطات الشاشة", "${shots.size} من 8")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            shots.forEachIndexed { idx, bytes ->
                Box {
                    val b = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                    if (b != null) Image(bitmap = b.asImageBitmap(), contentDescription = null,
                        modifier = Modifier.height(140.dp).width(76.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(RoundedCornerShape(50)).background(Bad)
                        .pressScale { onRemoveShot(idx) }, contentAlignment = Alignment.Center) {
                        Text("×", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (shots.size < 8) {
                Box(
                    Modifier.height(140.dp).width(76.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (LocalDark.current) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f))
                        .border(1.dp, hairline(), RoundedCornerShape(12.dp))
                        .pressScale { onPickShots() },
                    contentAlignment = Alignment.Center
                ) { Text("+", color = subColor(), fontSize = 24.sp) }
            }
        }
    }
}

@Composable
fun EditApp(a: JSONObject, onDone: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var nameEn by remember { mutableStateOf(a.optString("name_en")) }
    var nameAr by remember { mutableStateOf(a.optString("name_ar")) }
    var subEn by remember { mutableStateOf(a.optString("subtitle_en")) }
    var subAr by remember { mutableStateOf(a.optString("subtitle_ar")) }
    var descEn by remember { mutableStateOf(a.optString("description_en")) }
    var descAr by remember { mutableStateOf(a.optString("description_ar")) }
    var version by remember { mutableStateOf(a.optString("version")) }
    var cat by remember { mutableStateOf(a.optString("category").ifBlank { "app" }) }
    var icon by remember { mutableStateOf<ByteArray?>(null) }
    var shots by remember { mutableStateOf(listOf<ByteArray>()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val appId = a.optString("id")

    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) icon = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }
    val pickShots = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val add = uris.take(8 - shots.size).mapNotNull { ctx.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } }
        shots = shots + add
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "تعديل التطبيق", a.optString("name_en"))
        Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("📝", "المعلومات")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (LocalDark.current) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)).padding(4.dp)) {
                listOf("app" to "📱 تطبيق", "game" to "🎮 لعبة").forEach { (m, t) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                        .background(if (cat == m) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .pressScale { cat = m }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            GField(nameEn, { nameEn = it }, "الاسم (إنجليزي)")
            GField(nameAr, { nameAr = it }, "الاسم (عربي)")
            GField(subEn, { subEn = it }, "الوصف المختصر (إنجليزي)")
            GField(subAr, { subAr = it }, "الوصف المختصر (عربي)")
            GField(descEn, { descEn = it }, "الوصف (إنجليزي)")
            GField(descAr, { descAr = it }, "الوصف (عربي)")
            GField(version, { version = it }, "الإصدار")
        }
        ImagePickerCard(
            icon = icon, iconUrl = a.optString("icon_url"), onPickIcon = { pickIcon.launch("image/*") },
            shots = shots, onPickShots = { pickShots.launch("image/*") }, onRemoveShot = { idx -> shots = shots.filterIndexed { i, _ -> i != idx } },
            title = "صور التطبيق", sub = "استبدل الأيقونة أو أضف لقطات جديدة"
        )
        ErrBox(err)
        GButton(if (busy) "جار الحفظ..." else "حفظ التعديلات", Modifier.fillMaxWidth(), enabled = !busy) {
            busy = true; err = null
            scope.launch {
                val r = withContext(Dispatchers.IO) {
                    val (c, _) = Api.rpc("admin_update_app", JSONObject()
                        .put("p_app", appId).put("p_name_en", nameEn).put("p_name_ar", nameAr)
                        .put("p_subtitle_en", subEn).put("p_subtitle_ar", subAr)
                        .put("p_description_en", descEn).put("p_description_ar", descAr)
                        .put("p_version", version).put("p_category", cat))
                    if (c !in 200..299) return@withContext "تعذر الحفظ"
                    val iconUp = icon
                    if (iconUp != null || shots.isNotEmpty()) {
                        val iconUrl = if (iconUp != null) {
                            Api.uploadAsset("admin/$appId/icon.png", iconUp) ?: return@withContext "فشل رفع الأيقونة"
                        } else a.optString("icon_url")
                        if (shots.isNotEmpty()) {
                            val shotUrls = shots.mapIndexedNotNull { i, bts -> Api.uploadAsset("admin/$appId/shot-" + (i + 1) + ".png", bts) }
                            val arr = org.json.JSONArray(); shotUrls.forEach { arr.put(it) }
                            Api.rpc("admin_set_assets", JSONObject().put("p_app", appId).put("p_icon", iconUrl).put("p_shots", arr))
                        } else {
                            Api.rpc("admin_set_assets", JSONObject().put("p_app", appId).put("p_icon", iconUrl))
                        }
                    }
                    null
                }
                busy = false
                if (r != null) err = r else onDone()
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            GChip("رجوع", subColor()) { onBack() }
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
    var icon by remember { mutableStateOf<ByteArray?>(null) }
    var shots by remember { mutableStateOf(listOf<ByteArray>()) }
    var err by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            apk = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            apkName = uri.lastPathSegment ?: "app.apk"
        }
    }
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) icon = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }
    val pickShots = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val add = uris.take(8 - shots.size).mapNotNull { ctx.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } }
        shots = shots + add
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "نشر مباشر", "ينشر فوراً في المتجر بدون حدود باقات")
        Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("📝", "معلومات التطبيق")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (LocalDark.current) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)).padding(4.dp)) {
                listOf("app" to "📱 تطبيق", "game" to "🎮 لعبة").forEach { (m, t) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                        .background(if (cat == m) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .pressScale { cat = m }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            GField(nameEn, { nameEn = it }, "الاسم (إنجليزي)")
            GField(nameAr, { nameAr = it }, "الاسم (عربي)")
            GField(pkg, { pkg = it }, "اسم الحزمة (com.example.app)")
            GField(version, { version = it }, "الإصدار (1.0.0)")
            GField(subEn, { subEn = it }, "الوصف المختصر (إنجليزي، اختياري)")
            GField(subAr, { subAr = it }, "الوصف المختصر (عربي، اختياري)")
            GField(descEn, { descEn = it }, "الوصف (إنجليزي، اختياري)")
            GField(descAr, { descAr = it }, "الوصف (عربي، اختياري)")
        }
        Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("📦", "ملف APK")
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if (apk == null) (if (LocalDark.current) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f)) else accent().copy(alpha = 0.10f))
                    .border(1.dp, if (apk == null) hairline() else accent().copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .pressScale { pick.launch("*/*") }.padding(22.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (apk == null) "⬆️" else "✅", fontSize = 30.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(if (apk == null) "اضغط لاختيار ملف APK" else "$apkName", color = textColor(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    if (apk != null) Text("${apk!!.size / 1048576} م.ب", color = subColor(), fontSize = 12.sp)
                }
            }
        }
        ImagePickerCard(
            icon = icon, iconUrl = "", onPickIcon = { pickIcon.launch("image/*") },
            shots = shots, onPickShots = { pickShots.launch("image/*") }, onRemoveShot = { idx -> shots = shots.filterIndexed { i, _ -> i != idx } },
            title = "أيقونة التطبيق", sub = "مطلوبة - تظهر في المتجر"
        )
        ErrBox(err)
        if (done) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Good.copy(alpha = 0.12f)).padding(12.dp)) {
                Text("تم النشر في المتجر.", color = Good, fontSize = 13.sp)
            }
        }
        GButton(if (busy) "جار الرفع..." else "🚀 نشر الآن", Modifier.fillMaxWidth(), enabled = !busy && !done) {
            val bytes = apk
            when {
                bytes == null -> err = "اختر ملف APK أولاً"
                nameEn.isBlank() || pkg.isBlank() || version.isBlank() -> err = "الاسم والحزمة والإصدار مطلوبة"
                icon == null -> err = "الأيقونة مطلوبة"
                else -> {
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
                            if (c1 !in 200..299) return@withContext "تعذر الحفظ، حاول مرة أخرى"
                            Api.rpc("admin_set_apk_path", JSONObject().put("p_app", appId).put("p_path", path))
                            val iconUrl = Api.uploadAsset(Api.uid + "/" + appId + "/icon.png", icon!!) ?: return@withContext "فشل رفع الأيقونة"
                            val shotUrls = shots.mapIndexedNotNull { i, bts -> Api.uploadAsset(Api.uid + "/" + appId + "/shot-" + (i + 1) + ".png", bts) }
                            val arr = org.json.JSONArray(); shotUrls.forEach { arr.put(it) }
                            Api.rpc("admin_set_assets", JSONObject().put("p_app", appId).put("p_icon", iconUrl).put("p_shots", arr))
                            null
                        }
                        busy = false
                        if (r != null) err = r else done = true
                    }
                }
            }
        }
    }
}

@Composable
fun PlansTab() {
    var plans by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var v by remember { mutableIntStateOf(0) }
    LaunchedEffect(v) { plans = if (Demo.on) Demo.plans else withContext(Dispatchers.IO) { Api.plans() } }
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "الباقات", "الأسعار والحدود لكل باقة")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (plans.isEmpty()) item { Text("جار التحميل...", color = subColor()) }
            items(plans) { p -> PlanCard(p) { v++ } }
        }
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
    Column(Modifier.glass(20).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(planAr(p.optString("id")), color = textColor(), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Box(Modifier.clip(RoundedCornerShape(50)).background(Grad).padding(horizontal = 12.dp, vertical = 5.dp)) {
                Text(p.optString("id"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
        GField(price, { price = it.filter(Char::isDigit) }, "السعر بالجنيه شهرياً", num = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { GField(maxApps, { maxApps = it.filter(Char::isDigit) }, "عدد التطبيقات", num = true) }
            Box(Modifier.weight(1f)) { GField(maxGames, { maxGames = it.filter(Char::isDigit) }, "عدد الألعاب", num = true) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { GField(maxAppMb, { maxAppMb = it.filter(Char::isDigit) }, "حجم التطبيق (م.ب)", num = true) }
            Box(Modifier.weight(1f)) { GField(maxGameMb, { maxGameMb = it.filter(Char::isDigit) }, "حجم اللعبة (م.ب)", num = true) }
        }
        GChip(if (approval) "⏳ النشر يحتاج موافقتك" else "⚡ النشر مباشر بعد الفحص", if (approval) Warn else Good) { approval = !approval }
        if (msg != null) Text(msg!!, color = if (msg == "تم الحفظ") Good else Bad, fontSize = 12.sp)
        GButton(if (busy) "..." else "حفظ الباقة", Modifier.fillMaxWidth(), enabled = !busy) {
            busy = true; msg = null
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
            }
        }
    }
}

@Composable
fun SettingsTab(onLogout: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var num by remember { mutableStateOf("") }
    var mail by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val rows = withContext(Dispatchers.IO) { Api.list("admin_get_settings") }
        rows.forEach { if (it.optString("key") == "vodafone_cash_number") num = it.optString("value"); if (it.optString("key") == "admin_email") mail = it.optString("value") }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "الإعدادات", "إعدادات المتجر العامة")
        Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("💳", "رقم فودافون كاش", "يظهر للمطورين في صفحة الاشتراك")
            GField(num, { num = it.filter(Char::isDigit).take(11) }, "01xxxxxxxxx", num = true)
            GButton("حفظ الرقم", Modifier.fillMaxWidth()) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_setting", JSONObject().put("p_key", "vodafone_cash_number").put("p_value", num)) }; msg = "تم الحفظ" } }
        }
        Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("✉️", "بريد المشرف", "مرجع إداري فقط. تغيير المشرف الفعلي يحتاج تغيير جدول المشرفين.")
            GField(mail, { mail = it }, "admin@example.com")
            GButton("حفظ البريد", Modifier.fillMaxWidth()) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_setting", JSONObject().put("p_key", "admin_email").put("p_value", mail)) }; msg = "تم الحفظ" } }
        }
        if (msg.isNotBlank()) Text(msg, color = Good, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
        Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("🚪", "الجلسة", "تبقى مسجلاً على هذا الجهاز حتى تسجل الخروج")
            GButton("تسجيل الخروج", Modifier.fillMaxWidth()) { onLogout() }
        }
    }
}
