package com.mas.store.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val Bg = Color(0xFF080D1F)
private val Glass = Color(0xFFBFD2FF).copy(alpha = 0.10f)
private val Edge = Color.White.copy(alpha = 0.22f)
private val Accent = Color(0xFF5CD6FF)
private val Sub = Color(0xFF9FB0D8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AdminApp() }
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
fun Input(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.07f)).border(0.6.dp, Edge, shape).padding(14.dp)) {
        if (value.isEmpty()) Text(hint, color = Sub, fontSize = 14.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
    }
}

@Composable
fun AdminApp() {
    var signed by remember { mutableStateOf(false) }
    var waitEmail by remember { mutableStateOf<String?>(null) }
    var codeMode by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Bg).background(Brush.radialGradient(listOf(Color(0xFF4F8CFF).copy(alpha = 0.30f), Color.Transparent), radius = 1200f))
        .windowInsetsPadding(WindowInsets.systemBars)) {
        if (waitEmail != null && codeMode) Otp(waitEmail!!, { waitEmail = null; codeMode = false; signed = true }, { codeMode = false })
        else if (waitEmail != null) WaitConfirm(waitEmail!!, { waitEmail = null }, { codeMode = true })
        else if (!signed) Login({ signed = true }, { waitEmail = it }) else Home()
    }
}

@Composable
fun WaitConfirm(em: String, onSignIn: () -> Unit, onCode: () -> Unit) {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Confirm your email", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("We sent a confirmation link to " + em, color = Sub, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Card {
            Text("Open the email and tap the confirmation link. Then come back and sign in. Admin rights apply only if this is the store admin email.", color = Color.White, fontSize = 14.sp)
            info?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Accent, fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Btn("I confirmed - sign in") { onSignIn() }
            Spacer(Modifier.height(8.dp))
            Btn("Resend email", color = Sub) { scope.launch { val e = withContext(Dispatchers.IO) { Api.resendCode(em) }; info = if (e == null) "Email sent again" else e } }
            Spacer(Modifier.height(4.dp))
            Btn("Enter a code instead", color = Sub) { onCode() }
        }
    }
}

@Composable
fun Login(onOk: () -> Unit, onNeedOtp: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var signup by remember { mutableStateOf(false) }
    var em by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("MAS Admin", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Text("Store administration (test build)", color = Sub, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Card {
            Input(em, { em = it }, "Admin email")
            Spacer(Modifier.height(10.dp))
            Input(pw, { pw = it }, "Password", secret = true)
            err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Btn(if (busy) "..." else "Sign in") {
                if (!busy) { busy = true; err = null
                    scope.launch { val r = withContext(Dispatchers.IO) { Api.login(em, pw) }; busy = false; if (r == null) onOk() else err = r } }
            }
            Spacer(Modifier.height(8.dp))
            Btn(if (busy) "..." else "First time: claim admin", color = Sub) {
                if (!busy) { busy = true; err = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Api.signUp(em, pw) }
                        busy = false
                        if (r != null) err = r else onNeedOtp(em.trim())
                    } }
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
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Confirm your email", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("Enter the 6-digit code sent to " + em, color = Sub, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Card {
            Input(code, { code = it.filter(Char::isDigit).take(6) }, "6-digit code")
            err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Btn(if (busy) "..." else "Confirm") {
                if (!busy && code.length == 6) { busy = true; err = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Api.verifySignup(em, code) }
                        if (r != null) { busy = false; err = r; return@launch }
                        val (_, s) = withContext(Dispatchers.IO) { Api.rpc("admin_whoami") }
                        busy = false
                        if (s.trim() == "true") onOk() else err = "This email is not the store admin"
                    } }
            }
            Spacer(Modifier.height(8.dp))
            Btn("Resend code", color = Sub) { scope.launch { withContext(Dispatchers.IO) { Api.resendCode(em) } } }
            Spacer(Modifier.height(4.dp))
            Btn("Back", color = Sub) { onBack() }
        }
    }
}

@Composable
fun Home() {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Payments", "Developers", "Apps", "Settings")
    Column(Modifier.fillMaxSize()) {
        Text("MAS Admin", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(20.dp, 16.dp, 20.dp, 8.dp))
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t -> Btn(t, if (tab == i) Accent else Sub) { tab = i } }
        }
        Spacer(Modifier.height(10.dp))
        when (tab) {
            0 -> Payments()
            1 -> Developers()
            2 -> AppsTab()
            else -> SettingsTab()
        }
    }
}

@Composable
fun Payments() {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var v by remember { mutableIntStateOf(0) }
    LaunchedEffect(v) { rows = withContext(Dispatchers.IO) { Api.list("admin_list_payments") } }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rows.isEmpty()) item { Text("No payments yet.", color = Sub) }
        items(rows) { p ->
            Card {
                Text(p.optString("developer") + "  ·  " + p.optString("plan_id") + "  ·  " + p.optInt("amount_egp") + " EGP", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Txn " + p.optString("txn_number") + (p.optString("sender_phone").takeIf { it.isNotBlank() && it != "null" }?.let { "  ·  from $it" } ?: ""), color = Sub, fontSize = 12.sp)
                Text("Status: " + p.optString("status") + "  ·  " + p.optString("created_at").take(16), color = Sub, fontSize = 12.sp)
                if (p.optString("status") == "pending") {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("Approve", Color(0xFF4ADE80)) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_decide_payment", JSONObject().put("p_id", p.optLong("id")).put("p_ok", true)) }; v++ } }
                        Btn("Reject", Color(0xFFFF6B6B)) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_decide_payment", JSONObject().put("p_id", p.optLong("id")).put("p_ok", false)) }; v++ } }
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
    LaunchedEffect(v) { rows = withContext(Dispatchers.IO) { Api.list("admin_list_developers") } }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rows.isEmpty()) item { Text("No developers yet.", color = Sub) }
        items(rows) { d ->
            Card {
                Text(d.optString("first_name") + " " + d.optString("last_name") + "  ·  age " + d.optInt("age"), color = Color.White, fontWeight = FontWeight.Bold)
                Text(d.optString("email") + "  ·  plan " + d.optString("plan_id") + " (" + d.optString("plan_status") + ")", color = Sub, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Suspend", Color(0xFFFFB84D)) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "suspended")) }; v++ } }
                    Btn("Ban", Color(0xFFFF6B6B)) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "banned")) }; v++ } }
                    Btn("Restore", Color(0xFF4ADE80)) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_set_developer", JSONObject().put("p_user", d.optString("user_id")).put("p_status", "active")) }; v++ } }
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
    LaunchedEffect(v) { rows = withContext(Dispatchers.IO) { Api.list("admin_list_apps") } }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rows.isEmpty()) item { Text("No developer apps yet.", color = Sub) }
        items(rows) { a ->
            Card {
                Text(a.optString("name_en") + "  ·  " + a.optString("category") + "  ·  v" + a.optString("version"), color = Color.White, fontWeight = FontWeight.Bold)
                Text(a.optString("package") + "  ·  " + a.optString("status"), color = Sub, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (a.optString("status") == "pending") Btn("Publish", Color(0xFF4ADE80)) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_publish", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                    if (a.optString("status") != "unlisted") Btn("Unlist", Color(0xFFFF6B6B)) { scope.launch { withContext(Dispatchers.IO) { Api.rpc("admin_unlist", JSONObject().put("p_app", a.optString("id"))) }; v++ } }
                }
            }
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
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            Text("Vodafone Cash number that receives payments", color = Sub, fontSize = 12.sp)
            Input(num, { num = it }, "01xxxxxxxxx")
            Spacer(Modifier.height(10.dp))
            Text("Admin email", color = Sub, fontSize = 12.sp)
            Input(mail, { mail = it }, "admin@example.com")
            Spacer(Modifier.height(12.dp))
            Btn("Save") {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        Api.rpc("admin_set_setting", JSONObject().put("p_key", "vodafone_cash_number").put("p_value", num.trim()))
                        Api.rpc("admin_set_setting", JSONObject().put("p_key", "admin_email").put("p_value", mail.trim()))
                    }
                    msg = "Saved"
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = Color(0xFF4ADE80), fontSize = 12.sp)
        }
    }
}
