package com.mas.store.developer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest

private val Bg = Color.Black
private val CardTint = Color(0xFF111A35)
private val Accent = Color(0xFF5CD6FF)
private val Accent2 = Color(0xFF9B6BFF)
private val Txt = Color(0xFFF2F6FF)
private val Sub = Color(0xFF9FB0D8)
private val Grad = Brush.horizontalGradient(listOf(Color(0xFF22C7EA), Color(0xFF4F8CFF), Color(0xFF9B6BFF)))
private val Green = Color(0xFF6BFFB0)
private val Red = Color(0xFFFF8A80)

private fun Modifier.glass(shape: RoundedCornerShape = RoundedCornerShape(22.dp)) = this
    .clip(shape)
    .background(CardTint.copy(alpha = 0.66f))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Accent.copy(alpha = 0.10f), Accent2.copy(alpha = 0.16f))), shape)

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Demo.on = intent.getBooleanExtra("demo", false)
        Demo.tab = intent.getStringExtra("tab")?.toIntOrNull() ?: -1
        val demoScr = intent.getStringExtra("scr")
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                App(demoScr)
            }
        }
    }
}

private enum class Scr { Auth, Wait, Otp, Register, Plans, Pending, Pin, Home }

private fun planAr(id: String) = when (id) { "normal" -> "العادية"; "pro" -> "برو"; "promax" -> "برو ماكس"; else -> id }
private fun statusAr(s: String) = when (s) {
    "pending" -> "قيد المراجعة"; "published" -> "منشور"; "unlisted" -> "مخفي"; "rejected" -> "مرفوض"
    "active" -> "نشطة"; "none" -> "بدون باقة"; else -> s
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

    Box(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        when (scr) {
            Scr.Auth -> AuthScreen(startSignup = startSignup, onWaiting = { scr = Scr.Wait }, onDone = { route() })
            Scr.Wait -> WaitScreen(
                onSignIn = { startSignup = false; scr = Scr.Auth },
                onCode = { scr = Scr.Otp })
            Scr.Otp -> OtpScreen(onDone = { route() }, onBack = { scr = Scr.Auth })
            Scr.Register -> RegisterScreen(onDone = { route() })
            Scr.Plans -> PlansScreen(onDone = { route() })
            Scr.Pending -> PendingScreen(onRefresh = { route() }, onLogout = { Api.access = ""; route() })
            Scr.Pin -> PinScreen(onOk = { unlocked = true; scr = Scr.Home }, onLogout = { Api.access = ""; unlocked = false; route() })
            Scr.Home -> HomeScreen(status, onLogout = { Api.access = ""; unlocked = false; route() })
        }
    }
}

@Composable
private fun Header(title: String, sub: String) {
    Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
        Text("MAS STORE", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        Text(title, color = Txt, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text(sub, color = Sub, fontSize = 13.sp)
    }
}

@Composable
private fun Field(v: String, on: (String) -> Unit, label: String, pass: Boolean = false, num: Boolean = false, latin: Boolean = false) {
    OutlinedTextField(
        value = v, onValueChange = on, label = { Text(label) }, singleLine = true,
        visualTransformation = if (pass) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (num) KeyboardType.NumberPassword else if (latin) KeyboardType.Email else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Txt, unfocusedTextColor = Txt,
            focusedBorderColor = Accent, unfocusedBorderColor = Sub.copy(alpha = 0.4f),
            focusedLabelColor = Accent, unfocusedLabelColor = Sub),
        modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Primary(text: String, enabled: Boolean = true, on: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(if (enabled) Grad else Brush.horizontalGradient(listOf(Color.DarkGray, Color.DarkGray)))
        .clickable(enabled = enabled) { on() }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun Err(msg: String?) {
    if (!msg.isNullOrBlank()) Text(msg, color = Red, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("المطورون", "انشر تطبيقاتك وألعابك على MAS STORE")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))) {
                listOf(true to "حساب جديد", false to "تسجيل الدخول").forEach { (m, t) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (signup == m) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable { signup = m; err = null }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            Field(em, { em = it }, "البريد الإلكتروني", latin = true)
            Field(pw, { pw = it }, "كلمة المرور", pass = true)
            if (signup) Field(pw2, { pw2 = it }, "تأكيد كلمة المرور", pass = true)
            Err(err)
            Primary(if (busy) "..." else if (signup) "إنشاء الحساب" else "تسجيل الدخول", enabled = !busy) {
                if (signup && pw != pw2) { err = "كلمتا المرور غير متطابقتين"; return@Primary }
                if (signup && pw.length < 6) { err = "كلمة المرور 6 أحرف على الأقل"; return@Primary }
                busy = true; err = null
                scope.launch {
                    val e = withContext(Dispatchers.IO) { if (signup) Api.signUp(em, pw) else Api.login(em, pw) }
                    busy = false
                    if (e != null) err = if (e == "No connection") "لا يوجد اتصال بالإنترنت" else "بيانات الدخول غير صحيحة"
                    else if (signup && Api.access.isBlank()) onWaiting() else onDone()
                }
            }
        }
        Text("نسخة تجريبية - لا مدفوعات حقيقية بعد", color = Sub.copy(alpha = 0.6f), fontSize = 11.sp)
    }
}

@Composable
fun WaitScreen(onSignIn: () -> Unit, onCode: () -> Unit) {
    var info by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("تأكيد البريد الإلكتروني", "أرسلنا رابط تأكيد إلى " + Api.email)
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("افتح البريد واضغط على رابط التأكيد، ثم عد هنا وسجل الدخول.", color = Txt, fontSize = 14.sp)
            Err(err)
            if (info != null) Text(info!!, color = Accent, fontSize = 13.sp)
            Primary("تم التأكيد - تسجيل الدخول") { onSignIn() }
            Text("إعادة إرسال البريد", color = Accent, fontSize = 13.sp, modifier = Modifier.clickable {
                scope.launch {
                    val e = withContext(Dispatchers.IO) { Api.resendCode(Api.email) }
                    if (e != null) err = "تعذر الإرسال، حاول لاحقاً" else info = "تم إرسال البريد مرة أخرى"
                }
            })
            Text("إدخال رمز بدلاً من ذلك", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onCode() })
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("تأكيد البريد الإلكتروني", "أدخل الرمز المكون من 6 أرقام المرسل إلى " + Api.email)
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(code, { code = it.filter(Char::isDigit).take(6) }, "الرمز (6 أرقام)", num = true)
            Err(err)
            if (info != null) Text(info!!, color = Accent, fontSize = 13.sp)
            Primary(if (busy) "..." else "تأكيد", enabled = !busy && code.length == 6) {
                busy = true; err = null
                scope.launch {
                    val e = withContext(Dispatchers.IO) { Api.verifySignup(Api.email, code) }
                    busy = false
                    if (e != null) err = "الرمز غير صحيح أو منتهي" else onDone()
                }
            }
            Text("إعادة إرسال الرمز", color = Accent, fontSize = 13.sp, modifier = Modifier.clickable {
                scope.launch {
                    val e = withContext(Dispatchers.IO) { Api.resendCode(Api.email) }
                    if (e != null) err = "تعذر الإرسال" else info = "تم إرسال الرمز مرة أخرى"
                }
            })
            Text("رجوع", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onBack() })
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("ملف المطور", "يظهر هذا الاسم على تطبيقاتك في المتجر")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(first, { first = it }, "الاسم الأول")
            Field(last, { last = it }, "الاسم الثاني")
            Field(age, { age = it.filter(Char::isDigit).take(2) }, "العمر (12 سنة فأكثر)", num = true)
            Field(pin, { pin = it.filter(Char::isDigit).take(6) }, "اختر رمز PIN من 6 أرقام", pass = true, num = true)
            Field(pin2, { pin2 = it.filter(Char::isDigit).take(6) }, "تأكيد الرمز", pass = true, num = true)
            Err(err)
            Primary(if (busy) "..." else "حفظ", enabled = !busy) {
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("اختر باقتك", "ادفع بفودافون كاش وسيفعل المشرف باقتك")
        plans.forEach { p ->
            val sel = picked?.optString("id") == p.optString("id")
            Column(Modifier.glass().border(if (sel) 2.dp else 0.dp, if (sel) Brush.horizontalGradient(listOf(Accent, Accent2)) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)), RoundedCornerShape(22.dp))
                .clickable { picked = p }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(planAr(p.optString("id")), color = Txt, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${p.optInt("price_egp")} جنيه/شهر", color = Accent, fontWeight = FontWeight.Bold)
                }
                Text("${p.optInt("max_apps")} تطبيقات + ${p.optInt("max_games")} ألعاب - حتى ${p.optInt("max_app_mb")} م.ب للتطبيق و${p.optInt("max_game_mb")} م.ب للعبة", color = Sub, fontSize = 13.sp)
                Text(if (p.optBoolean("needs_approval")) "كل نشر يحتاج موافقة المشرف" else "النشر مباشر بعد الفحص الآلي", color = Sub.copy(alpha = 0.8f), fontSize = 12.sp)
            }
        }
        if (picked != null) {
            Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("حول ${picked!!.optInt("price_egp")} جنيه إلى فودافون كاش:", color = Sub, fontSize = 13.sp)
                Text(vcash, color = Txt, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Field(txn, { txn = it.filter(Char::isDigit) }, "رقم العملية", num = true)
                Field(phone, { phone = it.filter(Char::isDigit).take(11) }, "رقم فودافون الذي حولت منه (اختياري)", num = true)
                Err(err)
                Primary(if (busy) "..." else "إرسال الدفع", enabled = !busy && txn.isNotBlank()) {
                    busy = true; err = null
                    scope.launch {
                        val (code, _) = withContext(Dispatchers.IO) {
                            Api.rpc("dev_submit_payment", JSONObject()
                                .put("p_plan", picked!!.optString("id")).put("p_txn", txn).put("p_sender_phone", phone))
                        }
                        busy = false
                        if (code !in 200..299) err = "تعذر الإرسال، حاول مرة أخرى" else onDone()
                    }
                }
            }
        }
    }
}

@Composable
fun PendingScreen(onRefresh: () -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("الدفع قيد المراجعة", "المشرف يراجع تحويل فودافون كاش")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("التفعيل يستغرق عادة حتى 30 دقيقة.", color = Txt, fontSize = 15.sp)
            Text("ستظهر لوحة التحكم هنا فور تفعيل باقتك.", color = Sub, fontSize = 13.sp)
        }
        Primary("تحديث") { onRefresh() }
        Text("تسجيل الخروج", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onLogout() })
    }
}

@Composable
fun PinScreen(onOk: () -> Unit, onLogout: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("أدخل رمز PIN", "منطقة المطور الخاصة بك مقفلة")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(pin, { pin = it.filter(Char::isDigit).take(6) }, "الرمز (6 أرقام)", pass = true, num = true)
            Err(err)
            Primary(if (busy) "..." else "فتح", enabled = !busy && pin.length == 6) {
                busy = true; err = null
                scope.launch {
                    val (code, s) = withContext(Dispatchers.IO) { Api.rpc("dev_check_pin", JSONObject().put("p_pin", pin)) }
                    busy = false
                    if (code !in 200..299) err = "مقفل مؤقتاً، حاول لاحقاً" else if (s.trim() == "true") onOk() else err = "الرمز غير صحيح"
                }
            }
            Text("تسجيل الخروج", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onLogout() })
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
                1 -> PublishTab()
                else -> StatsTab()
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.dp).glass(RoundedCornerShape(26.dp)).padding(6.dp)) {
            listOf("تطبيقاتي", "نشر", "الإحصائيات").forEachIndexed { i, t ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                    .background(if (tab == i) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { tab = i }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Text("تسجيل الخروج", color = Sub.copy(alpha = 0.6f), fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { onLogout() }.padding(bottom = 6.dp))
    }
}

@Composable
fun MyAppsTab() {
    var apps by remember { mutableStateOf(listOf<JSONObject>()) }
    LaunchedEffect(Unit) { apps = if (Demo.on) Demo.apps else withContext(Dispatchers.IO) { Api.myApps() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("تطبيقاتي", "كل ما نشرته")
        if (apps.isEmpty()) Text("لا توجد تطبيقات بعد. انشر أول تطبيق من تبويب نشر.", color = Sub, fontSize = 13.sp)
        apps.forEach { a ->
            Column(Modifier.glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(a.optString("name_en"), color = Txt, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(statusAr(a.optString("status")), color = when (a.optString("status")) {
                        "published" -> Green; "rejected" -> Red; else -> Accent }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text("الإصدار " + a.optString("version") + " - " + (if (a.optString("category") == "game") "لعبة" else "تطبيق"), color = Sub, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("${a.optInt("downloads")} تحميل", color = Sub, fontSize = 12.sp)
                    Text("${a.optDouble("rating")} تقييم", color = Sub, fontSize = 12.sp)
                    Text("${a.optInt("comments")} تعليق", color = Sub, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun PublishTab() {
    val ctx = LocalContext.current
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
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            apk = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            apkName = uri.lastPathSegment ?: "app.apk"
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("نشر", "ارفع تطبيقاً أو لعبة جديدة")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))) {
                listOf("app" to "تطبيق", "game" to "لعبة").forEach { (m, t) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (cat == m) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable { cat = m }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            Field(nameEn, { nameEn = it }, "الاسم (إنجليزي)")
            Field(nameAr, { nameAr = it }, "الاسم (عربي)")
            Field(pkg, { pkg = it }, "اسم الحزمة (com.example.app)")
            Field(version, { version = it }, "الإصدار (1.0.0)")
            Field(subEn, { subEn = it }, "الوصف المختصر (إنجليزي، اختياري)")
            Field(subAr, { subAr = it }, "الوصف المختصر (عربي، اختياري)")
            Field(descEn, { descEn = it }, "الوصف (إنجليزي، اختياري)")
            Field(descAr, { descAr = it }, "الوصف (عربي، اختياري)")
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f))
                .clickable { pick.launch("*/*") }.padding(14.dp)) {
                Text(if (apk == null) "اختر ملف APK" else "$apkName (${apk!!.size / 1048576} م.ب)", color = if (apk == null) Sub else Accent, fontSize = 14.sp)
            }
            Err(err)
            if (done) Text("تم الإرسال. تابعه في تطبيقاتي.", color = Green, fontSize = 13.sp)
            Primary(if (busy) "جار الرفع..." else "نشر", enabled = !busy && apk != null) {
                val bytes = apk ?: return@Primary
                if (nameEn.isBlank() || pkg.isBlank() || version.isBlank()) { err = "الاسم والحزمة والإصدار مطلوبة"; return@Primary }
                busy = true; err = null; done = false
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        val (c0, chk) = Api.rpc("dev_can_publish", JSONObject().put("p_category", cat).put("p_size_bytes", bytes.size))
                        if (c0 !in 200..299 || chk.trim() != "\"ok\"") return@withContext "غير مسموح: تجاوزت حدود باقتك أو حجم الملف"
                        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        val appId = pkg.trim().replace(".", "-")
                        val path = Api.uid + "/" + appId + ".apk"
                        if (!Api.uploadApk(path, bytes)) return@withContext "فشل رفع الملف، حاول مرة أخرى"
                        val (c1, _) = Api.rpc("dev_register_app", JSONObject()
                            .put("p_id", appId).put("p_package", pkg.trim()).put("p_category", cat)
                            .put("p_name_en", nameEn).put("p_name_ar", nameAr.ifBlank { nameEn })
                            .put("p_subtitle_en", subEn).put("p_subtitle_ar", subAr)
                            .put("p_description_en", descEn).put("p_description_ar", descAr)
                            .put("p_version", version).put("p_version_code", 1)
                            .put("p_size", bytes.size).put("p_sha256", sha))
                        if (c1 !in 200..299) "تعذر الحفظ، حاول مرة أخرى"
                        else { Api.rpc("dev_set_apk_path", JSONObject().put("p_app", appId).put("p_path", path)); null }
                    }
                    busy = false
                    if (r != null) err = r else done = true
                }
            }
        }
    }
}

@Composable
fun StatsTab() {
    var apps by remember { mutableStateOf(listOf<JSONObject>()) }
    LaunchedEffect(Unit) { apps = if (Demo.on) Demo.apps else withContext(Dispatchers.IO) { Api.myApps() } }
    val dl = apps.sumOf { it.optInt("downloads") }
    val cm = apps.sumOf { it.optInt("comments") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("الإحصائيات", "أداء تطبيقاتك")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).glass().padding(16.dp)) { Text("$dl", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); Text("التحميلات", color = Sub, fontSize = 12.sp) }
            Column(Modifier.weight(1f).glass().padding(16.dp)) { Text("$cm", color = Accent2, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); Text("التعليقات", color = Sub, fontSize = 12.sp) }
        }
        Column(Modifier.glass().padding(16.dp)) {
            Text("التقييمات والتعليقات", color = Txt, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("ستظهر الأرقام الحية هنا فور ربط المتجر بتطبيقاتك.", color = Sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
