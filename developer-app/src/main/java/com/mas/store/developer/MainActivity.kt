package com.mas.store.developer

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Api.init(this)
        Demo.on = intent.getBooleanExtra("demo", false)
        Demo.tab = intent.getStringExtra("tab")?.toIntOrNull() ?: -1
        val demoScr = intent.getStringExtra("scr")
        setContent {
            val dark = isSystemInDarkTheme()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDark provides dark) {
                Box(Modifier.fillMaxSize().background(bgColor())) { App(demoScr) }
            }
        }
    }
}

object Demo {
    var on = false
    var tab = -1
    val plans = listOf(
        JSONObject("""{"id":"normal","price_egp":300,"max_apps":5,"max_games":5,"max_app_mb":40,"max_game_mb":80,"needs_approval":true}"""),
        JSONObject("""{"id":"pro","price_egp":600,"max_apps":10,"max_games":5,"max_app_mb":90,"max_game_mb":80,"needs_approval":false}"""),
        JSONObject("""{"id":"promax","price_egp":1200,"max_apps":15,"max_games":10,"max_app_mb":90,"max_game_mb":90,"needs_approval":false}"""))
    val apps = listOf(
        JSONObject("""{"id":"demo1","name_en":"لعبة المدينة","category":"game","version":"1.2.0","status":"published","downloads":1540,"rating":4.6,"comments":23}"""),
        JSONObject("""{"id":"demo2","name_en":"محرر الصور","category":"app","version":"2.0.1","status":"pending","downloads":0,"rating":0.0,"comments":0}"""))
}

private enum class Scr { Auth, Wait, Otp, Register, Plans, Pending, Pin, Home }

private fun planAr(id: String) = when (id) { "normal" -> "العادية"; "pro" -> "برو"; "promax" -> "برو ماكس"; else -> id }
private fun statusAr(s: String) = when (s) {
    "pending" -> "قيد المراجعة"; "published" -> "منشور"; "unlisted" -> "مخفي"; "rejected" -> "مرفوض"
    "active" -> "نشطة"; "none" -> "بدون باقة"; else -> s
}
private fun statusColor(s: String) = when (s) {
    "published" -> Good; "rejected" -> Bad; "pending" -> Warn; else -> Color(0xFF5CD6FF)
}

@Composable
fun App(demoScr: String? = null) {
    var scr by remember {
        mutableStateOf(when (demoScr) {
            "wait" -> Scr.Wait; "register" -> Scr.Register; "plans" -> Scr.Plans
            "pending" -> Scr.Pending; "pin" -> Scr.Pin; "home" -> Scr.Home
            else -> Scr.Auth
        })
    }
    var status by remember { mutableStateOf<JSONObject?>(null) }
    var unlocked by remember { mutableStateOf(false) }
    var startSignup by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    fun route() {
        scope.launch {
            val st = withContext(Dispatchers.IO) { Api.status() }
            status = st
            scr = when {
                Api.access.isBlank() -> Scr.Auth
                st == null -> Scr.Auth
                !st.optBoolean("registered") -> Scr.Register
                st.optString("plan_status") != "active" ->
                    if (st.optString("payment") == "pending") Scr.Pending else Scr.Plans
                !unlocked -> Scr.Pin
                else -> Scr.Home
            }
        }
    }
    LaunchedEffect(Unit) { if (!Demo.on) route() }

    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        when (scr) {
            Scr.Auth -> AuthScreen(startSignup = startSignup, onWaiting = { scr = Scr.Wait }, onDone = { route() })
            Scr.Wait -> WaitScreen(onSignIn = { startSignup = false; scr = Scr.Auth }, onCode = { scr = Scr.Otp })
            Scr.Otp -> OtpScreen(onDone = { route() }, onBack = { scr = Scr.Auth })
            Scr.Register -> RegisterScreen(onDone = { route() })
            Scr.Plans -> PlansScreen(onDone = { route() })
            Scr.Pending -> PendingScreen(onRefresh = { route() }, onLogout = { Api.signOut(); route() })
            Scr.Pin -> PinScreen(onOk = { unlocked = true; scr = Scr.Home }, onLogout = { Api.signOut(); unlocked = false; route() })
            Scr.Home -> HomeScreen(status, onLogout = { Api.signOut(); unlocked = false; route() })
        }
    }
}

@Composable
private fun ErrBox(msg: String?) {
    if (!msg.isNullOrBlank()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bad.copy(alpha = 0.12f)).padding(12.dp)) {
            Text(msg, color = Bad, fontSize = 13.sp)
        }
    }
}

@Composable
fun AuthScreen(startSignup: Boolean = true, onWaiting: () -> Unit, onDone: () -> Unit) {
    var signup by remember { mutableStateOf(startSignup) }
    var em by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "المطورون", "انشر تطبيقاتك وألعابك على MAS STORE")
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (LocalDark.current) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)).padding(4.dp)) {
                    listOf(true to "حساب جديد", false to "تسجيل الدخول").forEach { (m, t) ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                            .background(if (signup == m) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                            .pressScale { signup = m; err = null }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
                GField(em, { em = it }, "✉️  البريد الإلكتروني")
                GField(pw, { pw = it }, "🔒  كلمة المرور", secret = true)
                if (signup) GField(pw2, { pw2 = it }, "🔒  تأكيد كلمة المرور", secret = true)
                ErrBox(err)
                GButton(if (busy) "..." else if (signup) "إنشاء الحساب" else "تسجيل الدخول", Modifier.fillMaxWidth(), enabled = !busy) {
                    if (signup && pw != pw2) { err = "كلمتا المرور غير متطابقتين"; return@GButton }
                    if (signup && pw.length < 6) { err = "كلمة المرور 6 أحرف على الأقل"; return@GButton }
                    busy = true; err = null
                    scope.launch {
                        val e = withContext(Dispatchers.IO) { if (signup) Api.signUp(em, pw) else Api.login(em, pw) }
                        busy = false
                        if (e != null) err = if (e == "No connection") "لا يوجد اتصال بالإنترنت" else "بيانات الدخول غير صحيحة"
                        else if (signup && Api.access.isBlank()) onWaiting() else onDone()
                    }
                }
            }
        }
    }
}

@Composable
fun WaitScreen(onSignIn: () -> Unit, onCode: () -> Unit) {
    var info by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "تأكيد البريد الإلكتروني", "أرسلنا رابط تأكيد إلى " + Api.email)
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("📩", "خطوة أخيرة", "افتح بريدك واضغط رابط التأكيد")
                Text("بعد الضغط على الرابط عد هنا وسجل الدخول.", color = textColor(), fontSize = 14.sp)
                ErrBox(err)
                if (info != null) Text(info!!, color = accent(), fontSize = 13.sp)
                GButton("تم التأكيد - تسجيل الدخول", Modifier.fillMaxWidth()) { onSignIn() }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GChip("إعادة إرسال البريد") {
                        scope.launch {
                            val e = withContext(Dispatchers.IO) { Api.resendCode(Api.email) }
                            if (e != null) err = "تعذر الإرسال، حاول لاحقاً" else info = "تم إرسال البريد مرة أخرى"
                        }
                    }
                    GChip("إدخال رمز بدلاً من ذلك", subColor()) { onCode() }
                }
            }
        }
    }
}

@Composable
fun OtpScreen(onDone: () -> Unit, onBack: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "تأكيد البريد الإلكتروني", "أدخل الرمز المرسل إلى " + Api.email)
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GField(code, { code = it.filter(Char::isDigit).take(6) }, "🔢  الرمز (6 أرقام)", num = true)
                ErrBox(err)
                if (info != null) Text(info!!, color = accent(), fontSize = 13.sp)
                GButton(if (busy) "..." else "تأكيد", Modifier.fillMaxWidth(), enabled = !busy && code.length == 6) {
                    busy = true; err = null
                    scope.launch {
                        val e = withContext(Dispatchers.IO) { Api.verifySignup(Api.email, code) }
                        busy = false
                        if (e != null) err = "الرمز غير صحيح أو منتهي" else onDone()
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GChip("إعادة إرسال الرمز") {
                        scope.launch {
                            val e = withContext(Dispatchers.IO) { Api.resendCode(Api.email) }
                            if (e != null) err = "تعذر الإرسال" else info = "تم إرسال الرمز مرة أخرى"
                        }
                    }
                    GChip("رجوع", subColor()) { onBack() }
                }
            }
        }
    }
}

@Composable
fun RegisterScreen(onDone: () -> Unit) {
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "ملف المطور", "يظهر هذا الاسم على تطبيقاتك في المتجر")
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("👤", "بياناتك")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { GField(first, { first = it }, "الاسم الأول") }
                    Box(Modifier.weight(1f)) { GField(last, { last = it }, "الاسم الثاني") }
                }
                GField(age, { age = it.filter(Char::isDigit).take(2) }, "🎂  العمر (12 سنة فأكثر)", num = true)
                SectionTitle("🔐", "رمز PIN الخاص بك", "يقفل منطقة المطور - 6 أرقام تختارها")
                GField(pin, { pin = it.filter(Char::isDigit).take(6) }, "اختر الرمز", secret = true, num = true)
                GField(pin2, { pin2 = it.filter(Char::isDigit).take(6) }, "تأكيد الرمز", secret = true, num = true)
                ErrBox(err)
                GButton(if (busy) "..." else "حفظ والمتابعة", Modifier.fillMaxWidth(), enabled = !busy) {
                    when {
                        first.isBlank() || last.isBlank() -> err = "أدخل اسمك"
                        (age.toIntOrNull() ?: 0) < 12 -> err = "يجب أن يكون عمرك 12 سنة فأكثر"
                        pin.length != 6 -> err = "الرمز يجب أن يكون 6 أرقام"
                        pin != pin2 -> err = "الرمزان غير متطابقين"
                        else -> {
                            busy = true; err = null
                            scope.launch {
                                val (code, _) = withContext(Dispatchers.IO) {
                                    Api.rpc("dev_register", JSONObject()
                                        .put("p_first", first).put("p_last", last)
                                        .put("p_age", age.toInt()).put("p_pin", pin))
                                }
                                busy = false
                                if (code !in 200..299) err = "تعذر الحفظ، حاول مرة أخرى" else onDone()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlansScreen(onDone: () -> Unit) {
    var plans by remember { mutableStateOf(listOf<JSONObject>()) }
    var settings by remember { mutableStateOf(JSONObject()) }
    var picked by remember { mutableStateOf<JSONObject?>(null) }
    var txn by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        plans = if (Demo.on) Demo.plans else withContext(Dispatchers.IO) { Api.plans() }
        settings = if (Demo.on) JSONObject().put("vodafone_cash_number", "01012345678") else withContext(Dispatchers.IO) {
            val (c, s) = Api.get("/rest/v1/store_settings?select=key,value")
            val o = JSONObject()
            if (c in 200..299) { val a = org.json.JSONArray(s); for (i in 0 until a.length()) { val r = a.getJSONObject(i); o.put(r.getString("key"), r.getString("value")) } }
            o
        }
    }
    val vcash = settings.optString("vodafone_cash_number").ifBlank { "اسأل إدارة المتجر" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "اختر باقتك", "ادفع بفودافون كاش وسيفعل المشرف باقتك")
        plans.forEachIndexed { i, p ->
            val sel = picked?.optString("id") == p.optString("id")
            Reveal(i) {
                Column(
                    Modifier.fillMaxWidth()
                        .glass(22)
                        .border(if (sel) 2.dp else 0.dp, if (sel) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)), RoundedCornerShape(22.dp))
                        .pressScale { picked = p }.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (sel) { Text("✓", color = accent(), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp); Spacer(Modifier.width(6.dp)) }
                            Text(planAr(p.optString("id")), color = textColor(), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Box(Modifier.clip(RoundedCornerShape(50)).background(Grad).padding(horizontal = 12.dp, vertical = 5.dp)) {
                            Text("${p.optInt("price_egp")} جنيه/شهر", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("📱 ${p.optInt("max_apps")} تطبيقات", color = subColor(), fontSize = 13.sp)
                        Text("🎮 ${p.optInt("max_games")} ألعاب", color = subColor(), fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("حتى ${p.optInt("max_app_mb")} م.ب للتطبيق", color = subColor(), fontSize = 12.sp)
                        Text("حتى ${p.optInt("max_game_mb")} م.ب للعبة", color = subColor(), fontSize = 12.sp)
                    }
                    Text(if (p.optBoolean("needs_approval")) "⏳ كل نشر يحتاج موافقة المشرف" else "⚡ النشر مباشر بعد الفحص الآلي",
                        color = if (p.optBoolean("needs_approval")) Warn else Good, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        picked?.let { p ->
            Reveal(3) {
                Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle("💳", "الدفع بفودافون كاش", "حول ${p.optInt("price_egp")} جنيه إلى هذا الرقم")
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(accent().copy(alpha = 0.10f)).padding(14.dp), contentAlignment = Alignment.Center) {
                        Text(vcash, color = accent(), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                    }
                    GField(txn, { txn = it.filter(Char::isDigit) }, "🧾  رقم العملية", num = true)
                    GField(phone, { phone = it.filter(Char::isDigit).take(11) }, "📞  رقم فودافون الذي حولت منه (اختياري)", num = true)
                    ErrBox(err)
                    GButton(if (busy) "..." else "إرسال الدفع", Modifier.fillMaxWidth(), enabled = !busy && txn.isNotBlank()) {
                        busy = true; err = null
                        scope.launch {
                            val (code, _) = withContext(Dispatchers.IO) {
                                Api.rpc("dev_submit_payment", JSONObject()
                                    .put("p_plan", p.optString("id")).put("p_txn", txn).put("p_sender_phone", phone))
                            }
                            busy = false
                            if (code !in 200..299) err = "تعذر الإرسال، حاول مرة أخرى" else onDone()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PendingScreen(onRefresh: () -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "الدفع قيد المراجعة", "المشرف يراجع تحويل فودافون كاش")
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("⏳", "قريباً", "التفعيل يستغرق عادة حتى 30 دقيقة")
                Text("ستظهر لوحة التحكم هنا فور تفعيل باقتك.", color = subColor(), fontSize = 13.sp)
                GButton("تحديث", Modifier.fillMaxWidth()) { onRefresh() }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    GChip("تسجيل الخروج", subColor()) { onLogout() }
                }
            }
        }
    }
}

@Composable
fun PinScreen(onOk: () -> Unit, onLogout: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "أدخل رمز PIN", "منطقة المطور الخاصة بك مقفلة")
        Reveal(0) {
            Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GField(pin, { pin = it.filter(Char::isDigit).take(6) }, "🔐  الرمز (6 أرقام)", secret = true, num = true)
                ErrBox(err)
                GButton(if (busy) "..." else "فتح", Modifier.fillMaxWidth(), enabled = !busy && pin.length == 6) {
                    busy = true; err = null
                    scope.launch {
                        val (code, s) = withContext(Dispatchers.IO) { Api.rpc("dev_check_pin", JSONObject().put("p_pin", pin)) }
                        busy = false
                        if (code !in 200..299) err = "مقفل مؤقتاً، حاول لاحقاً" else if (s.trim() == "true") onOk() else err = "الرمز غير صحيح"
                    }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    GChip("تسجيل الخروج", subColor()) { onLogout() }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(status: JSONObject?, onLogout: () -> Unit) {
    var tab by remember { mutableStateOf(if (Demo.tab in 0..2) Demo.tab else 0) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> MyAppsTab()
                1 -> PublishWizard()
                else -> StatsTab()
            }
        }
        DockBar(listOf("🗂" to "تطبيقاتي", "🚀" to "نشر", "📊" to "الإحصائيات"), tab) { tab = it }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            GChip("تسجيل الخروج", subColor().copy(alpha = 0.6f)) { onLogout() }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun MyAppsTab() {
    var apps by remember { mutableStateOf(listOf<JSONObject>()) }
    LaunchedEffect(Unit) { apps = if (Demo.on) Demo.apps else withContext(Dispatchers.IO) { Api.myApps() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "تطبيقاتي", "كل ما نشرته")
        if (apps.isEmpty()) Reveal(0) {
            Column(Modifier.glass(22).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🚀", fontSize = 34.sp)
                Text("لا توجد تطبيقات بعد", color = textColor(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("انشر أول تطبيق من تبويب نشر.", color = subColor(), fontSize = 13.sp)
            }
        }
        apps.forEachIndexed { i, a ->
            Reveal(i) {
                Row(Modifier.fillMaxWidth().glass(20).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Grad), contentAlignment = Alignment.Center) {
                        Text(a.optString("name_en").take(1), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.optString("name_en"), color = textColor(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("الإصدار " + a.optString("version") + " · " + (if (a.optString("category") == "game") "لعبة" else "تطبيق"), color = subColor(), fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 2.dp)) {
                            Text("⬇️ ${a.optInt("downloads")}", color = subColor(), fontSize = 11.sp)
                            Text("⭐ ${a.optDouble("rating")}", color = subColor(), fontSize = 11.sp)
                            Text("💬 ${a.optInt("comments")}", color = subColor(), fontSize = 11.sp)
                        }
                    }
                    Pill(statusAr(a.optString("status")), statusColor(a.optString("status")))
                }
            }
        }
    }
}

@Composable
fun PublishWizard() {
    val ctx = LocalContext.current
    var step by remember { mutableStateOf(0) }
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
    val scope = rememberCoroutineScope()

    val pickApk = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { apk = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }; apkName = uri.lastPathSegment ?: "app.apk" }
    }
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) icon = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }
    val pickShots = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val add = uris.take(8 - shots.size).mapNotNull { ctx.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } }
        shots = shots + add
    }

    val steps = listOf("المعلومات", "الملف", "الصور", "مراجعة")
    Column(Modifier.fillMaxSize()) {
        PageHeader("MAS STORE", "نشر تطبيق", "خطوة ${step + 1} من 4: " + steps[step])
        Row(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, s ->
                val active = i == step; val passed = i < step
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (active) Grad else Brush.horizontalGradient(listOf(if (passed) accent().copy(alpha = 0.25f) else (if (LocalDark.current) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)), if (passed) accent().copy(alpha = 0.25f) else (if (LocalDark.current) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)))))
                        .pressScale { if (passed) step = i }
                        .padding(vertical = 7.dp), contentAlignment = Alignment.Center
                ) { Text(s, color = if (active) Color.White else if (passed) accent() else subColor(), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (step) {
                0 -> Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    GField(descEn, { descEn = it }, "الوصف الكامل (إنجليزي، اختياري)")
                    GField(descAr, { descAr = it }, "الوصف الكامل (عربي، اختياري)")
                }
                1 -> Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle("📦", "ملف APK", "الحد الأقصى حسب باقتك")
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (apk == null) (if (LocalDark.current) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f)) else accent().copy(alpha = 0.10f))
                            .border(1.dp, if (apk == null) hairline() else accent().copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .pressScale { pickApk.launch("*/*") }.padding(22.dp),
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
                2 -> Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle("🖼", "أيقونة التطبيق", "مطلوبة - تظهر في المتجر")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(84.dp).clip(RoundedCornerShape(20.dp))
                                .background(if (LocalDark.current) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
                                .border(1.dp, if (icon == null) hairline() else accent().copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                .pressScale { pickIcon.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            val b = remember(icon) { icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                            if (b != null) Image(bitmap = b.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Text("+", color = subColor(), fontSize = 28.sp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(if (icon == null) "اضغط لاختيار الأيقونة" else "اضغط للتغيير", color = textColor(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
                                    .pressScale { shots = shots.filterIndexed { i, _ -> i != idx } }, contentAlignment = Alignment.Center) {
                                    Text("×", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (shots.size < 8) {
                            Box(
                                Modifier.height(140.dp).width(76.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (LocalDark.current) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f))
                                    .border(1.dp, hairline(), RoundedCornerShape(12.dp))
                                    .pressScale { pickShots.launch("image/*") },
                                contentAlignment = Alignment.Center
                            ) { Text("+", color = subColor(), fontSize = 24.sp) }
                        }
                    }
                }
                else -> Column(Modifier.glass(22).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle("✅", "مراجعة قبل النشر")
                    ReviewRow("الاسم", nameEn + if (nameAr.isNotBlank()) " / $nameAr" else "")
                    ReviewRow("النوع", if (cat == "game") "لعبة" else "تطبيق")
                    ReviewRow("الحزمة", pkg)
                    ReviewRow("الإصدار", version)
                    ReviewRow("الملف", if (apk != null) "$apkName (${apk!!.size / 1048576} م.ب)" else "لم يختر")
                    ReviewRow("الأيقونة", if (icon != null) "تم اختيارها" else "لم تختر (مطلوبة)")
                    ReviewRow("اللقطات", "${shots.size}")
                    ErrBox(err)
                    if (done) {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Good.copy(alpha = 0.12f)).padding(12.dp)) {
                            Text("تم الإرسال بنجاح. تابع حالته في تطبيقاتي.", color = Good, fontSize = 13.sp)
                        }
                    }
                    GButton(if (busy) "جار الرفع..." else "🚀 نشر الآن", Modifier.fillMaxWidth(), enabled = !busy && !done) {
                        when {
                            nameEn.isBlank() || pkg.isBlank() || version.isBlank() -> { err = "الاسم والحزمة والإصدار مطلوبة"; step = 0 }
                            apk == null -> { err = "اختر ملف APK"; step = 1 }
                            icon == null -> { err = "الأيقونة مطلوبة"; step = 2 }
                            else -> {
                                busy = true; err = null; done = false
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) {
                                        val bytes = apk!!
                                        val (c0, chk) = Api.rpc("dev_can_publish", JSONObject().put("p_category", cat).put("p_size_bytes", bytes.size))
                                        if (c0 !in 200..299 || chk.trim() != "\"ok\"") return@withContext "غير مسموح: تجاوزت حدود باقتك أو حجم الملف"
                                        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                                        val appId = pkg.trim().replace(".", "-")
                                        if (!Api.uploadApk(Api.uid + "/" + appId + ".apk", bytes)) return@withContext "فشل رفع الملف، حاول مرة أخرى"
                                        val (c1, _) = Api.rpc("dev_register_app", JSONObject()
                                            .put("p_id", appId).put("p_package", pkg.trim()).put("p_category", cat)
                                            .put("p_name_en", nameEn).put("p_name_ar", nameAr.ifBlank { nameEn })
                                            .put("p_subtitle_en", subEn).put("p_subtitle_ar", subAr)
                                            .put("p_description_en", descEn).put("p_description_ar", descAr)
                                            .put("p_version", version).put("p_version_code", 1)
                                            .put("p_size", bytes.size).put("p_sha256", sha))
                                        if (c1 !in 200..299) return@withContext "تعذر الحفظ، حاول مرة أخرى"
                                        Api.rpc("dev_set_apk_path", JSONObject().put("p_app", appId).put("p_path", Api.uid + "/" + appId + ".apk"))
                                        // images
                                        val iconUrl = Api.uploadAsset(Api.uid + "/" + appId + "/icon.png", icon!!) ?: return@withContext "فشل رفع الأيقونة"
                                        val shotUrls = shots.mapIndexedNotNull { i, bts -> Api.uploadAsset(Api.uid + "/" + appId + "/shot-" + (i + 1) + ".png", bts) }
                                        val arr = org.json.JSONArray(); shotUrls.forEach { arr.put(it) }
                                        Api.rpc("dev_set_assets", JSONObject().put("p_app", appId).put("p_icon", iconUrl).put("p_shots", arr))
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
            if (step < 3) {
                GButton("التالي: " + steps[step + 1], Modifier.fillMaxWidth()) {
                    if (step == 0 && (nameEn.isBlank() || pkg.isBlank() || version.isBlank())) err = "أكمل الاسم والحزمة والإصدار أولاً"
                    else if (step == 1 && apk == null) err = "اختر ملف APK أولاً"
                    else { err = null; step++ }
                }
            }
        }
    }
}

@Composable
private fun ReviewRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = subColor(), fontSize = 13.sp)
        Text(v, color = textColor(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun StatsTab() {
    var apps by remember { mutableStateOf(listOf<JSONObject>()) }
    LaunchedEffect(Unit) { apps = if (Demo.on) Demo.apps else withContext(Dispatchers.IO) { Api.myApps() } }
    val dl = apps.sumOf { it.optInt("downloads") }
    val cm = apps.sumOf { it.optInt("comments") }
    val avg = apps.map { it.optDouble("rating") }.filter { it > 0 }.let { if (it.isEmpty()) 0.0 else it.sum() / it.size }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("MAS STORE", "الإحصائيات", "أداء تطبيقاتك")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("⬇️", "$dl", "التحميلات", Modifier.weight(1f))
            StatCard("⭐", "%.1f".format(avg), "متوسط التقييم", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("💬", "$cm", "التعليقات", Modifier.weight(1f))
            StatCard("📦", "${apps.size}", "التطبيقات", Modifier.weight(1f))
        }
        Column(Modifier.glass(22).padding(18.dp)) {
            SectionTitle("📈", "التقييمات والتعليقات")
            Text("ستظهر الأرقام الحية هنا فور ربط المتجر بتطبيقاتك.", color = subColor(), fontSize = 13.sp)
        }
    }
}
