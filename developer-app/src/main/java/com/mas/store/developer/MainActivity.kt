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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

private fun Modifier.glass(shape: RoundedCornerShape = RoundedCornerShape(22.dp)) = this
    .clip(shape)
    .background(CardTint.copy(alpha = 0.66f))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Accent.copy(alpha = 0.10f), Accent2.copy(alpha = 0.16f))), shape)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

private enum class Scr { Auth, Wait, Otp, Register, Plans, Pending, Pin, Home }

@Composable
fun App() {
    var scr by remember { mutableStateOf(Scr.Auth) }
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
    LaunchedEffect(Unit) { route() }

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
private fun Field(v: String, on: (String) -> Unit, label: String, pass: Boolean = false, num: Boolean = false) {
    OutlinedTextField(
        value = v, onValueChange = on, label = { Text(label) }, singleLine = true,
        visualTransformation = if (pass) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (num) KeyboardType.NumberPassword else KeyboardType.Text),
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
    if (!msg.isNullOrBlank()) Text(msg, color = Color(0xFFFF8A80), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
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
        Header("Developer", "Publish your apps and games on MAS STORE")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))) {
                listOf(true to "Sign up", false to "Sign in").forEach { (m, t) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (signup == m) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable { signup = m; err = null }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            Field(em, { em = it }, "Store email")
            Field(pw, { pw = it }, "Password", pass = true)
            if (signup) Field(pw2, { pw2 = it }, "Repeat password", pass = true)
            Err(err)
            Primary(if (busy) "..." else if (signup) "Create account" else "Sign in", enabled = !busy) {
                if (signup && pw != pw2) { err = "Passwords do not match"; return@Primary }
                if (signup && pw.length < 6) { err = "Password must be at least 6 characters"; return@Primary }
                busy = true; err = null
                scope.launch {
                    val e = withContext(Dispatchers.IO) { if (signup) Api.signUp(em, pw) else Api.login(em, pw) }
                    busy = false
                    if (e != null) err = e
                    else if (signup && Api.access.isBlank()) onWaiting() else onDone()
                }
            }
        }
        Text("Test environment - no real payments yet", color = Sub.copy(alpha = 0.6f), fontSize = 11.sp)
    }
}

@Composable
fun WaitScreen(onSignIn: () -> Unit, onCode: () -> Unit) {
    var info by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("Confirm your email", "We sent a confirmation link to " + Api.email)
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Open the email and tap the confirmation link. Then come back here and sign in.", color = Txt, fontSize = 14.sp)
            Err(err)
            if (info != null) Text(info!!, color = Accent, fontSize = 13.sp)
            Primary("I confirmed - sign in") { onSignIn() }
            Text("Resend email", color = Accent, fontSize = 13.sp, modifier = Modifier.clickable {
                scope.launch {
                    val e = withContext(Dispatchers.IO) { Api.resendCode(Api.email) }
                    if (e != null) err = e else info = "Email sent again"
                }
            })
            Text("Enter a code instead", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onCode() })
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
        Header("Confirm your email", "Enter the 6-digit code sent to " + Api.email)
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(code, { code = it.filter(Char::isDigit).take(6) }, "6-digit code", num = true)
            Err(err)
            if (info != null) Text(info!!, color = Accent, fontSize = 13.sp)
            Primary(if (busy) "..." else "Confirm", enabled = !busy && code.length == 6) {
                busy = true; err = null
                scope.launch {
                    val e = withContext(Dispatchers.IO) { Api.verifySignup(Api.email, code) }
                    busy = false
                    if (e != null) err = e else onDone()
                }
            }
            Text("Resend code", color = Accent, fontSize = 13.sp, modifier = Modifier.clickable {
                scope.launch {
                    val e = withContext(Dispatchers.IO) { Api.resendCode(Api.email) }
                    if (e != null) err = e else info = "Code sent again"
                }
            })
            Text("Back", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onBack() })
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
        Header("Developer profile", "This appears on your apps in the store")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(first, { first = it }, "First name")
            Field(last, { last = it }, "Second name")
            Field(age, { age = it.filter(Char::isDigit).take(2) }, "Age (12+)", num = true)
            Field(pin, { pin = it.filter(Char::isDigit).take(6) }, "Choose a 6-digit PIN", pass = true, num = true)
            Field(pin2, { pin2 = it.filter(Char::isDigit).take(6) }, "Repeat PIN", pass = true, num = true)
            Err(err)
            Primary(if (busy) "..." else "Save", enabled = !busy) {
                when {
                    first.isBlank() || last.isBlank() -> err = "Enter your name"
                    (age.toIntOrNull() ?: 0) < 12 -> err = "You must be 12 or older"
                    pin.length != 6 -> err = "PIN must be 6 digits"
                    pin != pin2 -> err = "PINs do not match"
                    else -> {
                        busy = true; err = null
                        scope.launch {
                            val (code, s) = withContext(Dispatchers.IO) {
                                Api.rpc("dev_register", JSONObject()
                                    .put("p_first", first).put("p_last", last)
                                    .put("p_age", age.toInt()).put("p_pin", pin))
                            }
                            busy = false
                            if (code !in 200..299) err = "Could not save, try again" else onDone()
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
        plans = withContext(Dispatchers.IO) { Api.plans() }
        settings = withContext(Dispatchers.IO) {
            val (c, s) = Api.get("/rest/v1/store_settings?select=key,value")
            val o = JSONObject()
            if (c in 200..299) { val a = org.json.JSONArray(s); for (i in 0 until a.length()) { val r = a.getJSONObject(i); o.put(r.getString("key"), r.getString("value")) } }
            o
        }
    }
    val vcash = settings.optString("vodafone_cash_number").ifBlank { "ask the store admin" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("Choose your plan", "Pay with Vodafone Cash, then the admin activates your plan")
        plans.forEach { p ->
            val sel = picked?.optString("id") == p.optString("id")
            Column(Modifier.glass().border(if (sel) 2.dp else 0.dp, if (sel) Brush.horizontalGradient(listOf(Accent, Accent2)) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)), RoundedCornerShape(22.dp))
                .clickable { picked = p }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(p.optString("name_en"), color = Txt, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text(p.optInt("price_egp").toString() + " EGP/mo", color = Accent, fontWeight = FontWeight.Bold)
                }
                Text("${p.optInt("max_apps")} apps + ${p.optInt("max_games")} games - up to ${p.optInt("max_app_mb")} MB per app, ${p.optInt("max_game_mb")} MB per game", color = Sub, fontSize = 13.sp)
                Text(if (p.optBoolean("needs_approval")) "Each publish needs admin approval" else "Publishes directly after automated checks", color = Sub.copy(alpha = 0.8f), fontSize = 12.sp)
            }
        }
        if (picked != null) {
            Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Send ${picked!!.optInt("price_egp")} EGP to Vodafone Cash:", color = Sub, fontSize = 13.sp)
                Text(vcash, color = Txt, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Field(txn, { txn = it.filter(Char::isDigit) }, "Transaction number", num = true)
                Field(phone, { phone = it.filter(Char::isDigit).take(11) }, "Your Vodafone number (optional)", num = true)
                Err(err)
                Primary(if (busy) "..." else "Submit payment", enabled = !busy && txn.isNotBlank()) {
                    busy = true; err = null
                    scope.launch {
                        val (code, s) = withContext(Dispatchers.IO) {
                            Api.rpc("dev_submit_payment", JSONObject()
                                .put("p_plan", picked!!.optString("id")).put("p_txn", txn).put("p_sender_phone", phone))
                        }
                        busy = false
                        if (code !in 200..299) err = "Could not submit, try again" else onDone()
                    }
                }
            }
        }
    }
}

@Composable
fun PendingScreen(onRefresh: () -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("Payment under review", "The admin is checking your Vodafone Cash transfer")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Activation usually takes up to 30 minutes.", color = Txt, fontSize = 15.sp)
            Text("You will see your dashboard here as soon as your plan is active.", color = Sub, fontSize = 13.sp)
        }
        Primary("Refresh") { onRefresh() }
        Text("Sign out", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onLogout() })
    }
}

@Composable
fun PinScreen(onOk: () -> Unit, onLogout: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("Enter your PIN", "Your developer area is locked")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(pin, { pin = it.filter(Char::isDigit).take(6) }, "6-digit PIN", pass = true, num = true)
            Err(err)
            Primary(if (busy) "..." else "Unlock", enabled = !busy && pin.length == 6) {
                busy = true; err = null
                scope.launch {
                    val (code, s) = withContext(Dispatchers.IO) { Api.rpc("dev_check_pin", JSONObject().put("p_pin", pin)) }
                    busy = false
                    if (code !in 200..299) err = "Locked, try later" else if (s.trim() == "true") onOk() else err = "Wrong PIN"
                }
            }
            Text("Sign out", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { onLogout() })
        }
    }
}

@Composable
fun HomeScreen(status: JSONObject?, onLogout: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> MyAppsTab()
                1 -> PublishTab()
                else -> StatsTab()
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.dp).glass(RoundedCornerShape(26.dp)).padding(6.dp)) {
            listOf("My apps", "Publish", "Stats").forEachIndexed { i, t ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                    .background(if (tab == i) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { tab = i }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Text("Sign out", color = Sub.copy(alpha = 0.6f), fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { onLogout() }.padding(bottom = 6.dp))
    }
}

@Composable
fun MyAppsTab() {
    var apps by remember { mutableStateOf(listOf<JSONObject>()) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { Api.myApps() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("My apps", "Everything you published")
        if (apps.isEmpty()) Text("No apps yet. Publish your first one from the Publish tab.", color = Sub, fontSize = 13.sp)
        apps.forEach { a ->
            Column(Modifier.glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(a.optString("name_en"), color = Txt, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(a.optString("status"), color = when (a.optString("status")) {
                        "published" -> Color(0xFF6BFFB0); "rejected" -> Color(0xFFFF8A80); else -> Accent }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text("v" + a.optString("version") + " - " + a.optString("category"), color = Sub, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("${a.optInt("downloads")} downloads", color = Sub, fontSize = 12.sp)
                    Text("${a.optDouble("rating")} rating", color = Sub, fontSize = 12.sp)
                    Text("${a.optInt("comments")} comments", color = Sub, fontSize = 12.sp)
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
        Header("Publish", "Upload a new app or game")
        Column(Modifier.glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))) {
                listOf("app" to "App", "game" to "Game").forEach { (m, t) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (cat == m) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable { cat = m }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            Field(nameEn, { nameEn = it }, "Name (English)")
            Field(nameAr, { nameAr = it }, "Name (Arabic)")
            Field(pkg, { pkg = it }, "Package (com.example.app)")
            Field(version, { version = it }, "Version (1.0.0)")
            Field(subEn, { subEn = it }, "Subtitle (English, optional)")
            Field(subAr, { subAr = it }, "Subtitle (Arabic, optional)")
            Field(descEn, { descEn = it }, "Description (English, optional)")
            Field(descAr, { descAr = it }, "Description (Arabic, optional)")
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f))
                .clickable { pick.launch("*/*") }.padding(14.dp)) {
                Text(if (apk == null) "Pick APK file" else "$apkName (${apk!!.size / 1048576} MB)", color = if (apk == null) Sub else Accent, fontSize = 14.sp)
            }
            Err(err)
            if (done) Text("Submitted. Track it in My apps.", color = Color(0xFF6BFFB0), fontSize = 13.sp)
            Primary(if (busy) "Uploading..." else "Publish", enabled = !busy && apk != null) {
                val bytes = apk ?: return@Primary
                if (nameEn.isBlank() || pkg.isBlank() || version.isBlank()) { err = "Name, package and version are required"; return@Primary }
                busy = true; err = null; done = false
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        val (c0, chk) = Api.rpc("dev_can_publish", JSONObject().put("p_category", cat).put("p_size_bytes", bytes.size))
                        if (c0 !in 200..299 || chk.trim() != "\"ok\"") return@withContext "Not allowed: " + chk.trim().removeSurrounding("\"")
                        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        val appId = pkg.trim().replace(".", "-")
                        val path = Api.uid + "/" + appId + ".apk"
                        if (!Api.uploadApk(path, bytes)) return@withContext "Upload failed, try again"
                        val (c1, s1) = Api.rpc("dev_register_app", JSONObject()
                            .put("p_id", appId).put("p_package", pkg.trim()).put("p_category", cat)
                            .put("p_name_en", nameEn).put("p_name_ar", nameAr.ifBlank { nameEn })
                            .put("p_subtitle_en", subEn).put("p_subtitle_ar", subAr)
                            .put("p_description_en", descEn).put("p_description_ar", descAr)
                            .put("p_version", version).put("p_version_code", 1)
                            .put("p_size", bytes.size).put("p_sha256", sha))
                        if (c1 !in 200..299) "Save failed, try again"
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
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { Api.myApps() } }
    val dl = apps.sumOf { it.optInt("downloads") }
    val cm = apps.sumOf { it.optInt("comments") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("Stats", "How your apps are doing")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).glass().padding(16.dp)) { Text("$dl", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); Text("Downloads", color = Sub, fontSize = 12.sp) }
            Column(Modifier.weight(1f).glass().padding(16.dp)) { Text("$cm", color = Accent2, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); Text("Comments", color = Sub, fontSize = 12.sp) }
        }
        Column(Modifier.glass().padding(16.dp)) {
            Text("Ratings and comments", color = Txt, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Live numbers appear here once the store catalog is connected to your apps.", color = Sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
