package com.mas.store

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Developer account (TEST ONLY). Hidden unless Cfg-level flag DEV_ON is true or the build is opened with demo=dev,
 * because the backend (backend/schema.sql) is not live yet.
 */
object DevCfg {
    const val DEV_ON = false
}

data class Plan(val id: String, val en: String, val ar: String, val price: Int, val apps: Int, val games: Int, val appMb: Int, val gameMb: Int, val approval: Boolean)

val PLANS = listOf(
    Plan("normal", "Normal", "العادية", 300, 5, 5, 40, 80, true),
    Plan("pro", "Pro", "برو", 600, 10, 5, 90, 80, false),
    Plan("promax", "Pro Max", "برو ماكس", 1200, 15, 10, 90, 90, false),
)

data class DevStatus(val registered: Boolean, val planId: String?, val planStatus: String, val payment: String?, val userId: String? = null)

object DevApi {
    suspend fun status(): DevStatus? = withContext(Dispatchers.IO) {
        val (code, s) = Account.rpc("dev_my_status")
        if (code !in 200..299) return@withContext null
        try {
            val o = JSONObject(s)
            DevStatus(o.optBoolean("registered"), o.optString("plan_id").ifEmpty { null }, o.optString("plan_status", "none"), o.optString("payment").ifEmpty { null }, o.optString("user_id").ifEmpty { null })
        } catch (e: Exception) { null }
    }

    /** Returns null on success or an error text. */
    suspend fun register(first: String, last: String, age: Int, pin: String): String? = withContext(Dispatchers.IO) {
        val (code, s) = Account.rpc("dev_register", JSONObject().put("p_first", first).put("p_last", last).put("p_age", age).put("p_pin", pin))
        if (code in 200..299) null else msg(s)
    }

    suspend fun pay(plan: String, txn: String, phone: String): String? = withContext(Dispatchers.IO) {
        val (code, s) = Account.rpc("dev_submit_payment", JSONObject().put("p_plan", plan).put("p_txn", txn).put("p_sender_phone", phone))
        if (code in 200..299) null else msg(s)
    }

    private fun msg(s: String): String = try { JSONObject(s).optString("message").ifEmpty { "Error" } } catch (e: Exception) { "Error" }
}

@Composable
fun DeveloperCard(forceShow: Boolean = false) {
    if (!DevCfg.DEV_ON && !forceShow) return
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var st by remember { mutableStateOf<DevStatus?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf("normal") }
    var txn by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val signed = Account.signedIn
    LaunchedEffect(signed, Account.version) { if (signed) { st = DevApi.status(); loaded = true } }

    Column(
        Modifier.padding(horizontal = 18.dp).padding(bottom = 14.dp).fillMaxWidth().glass(26).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(tr("Developer account", "حساب مطوّر"), color = textColor(), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        if (!signed) {
            Text(tr("Sign in to the store account first, then create a developer account with the same email.", "سجّل دخول بحساب المتجر الأول، وبعدها اعمل حساب مطوّر بنفس الإيميل."), color = subColor(), fontSize = 13.5.sp)
            return@Column
        }
        val s = st
        if (!loaded) { Text(tr("Loading…", "جاري التحميل…"), color = subColor(), fontSize = 13.5.sp); return@Column }
        if (s == null) {
            Text(tr("Developer accounts are not available yet.", "حسابات المطوّرين مش متاحة لسه."), color = subColor(), fontSize = 13.5.sp)
            return@Column
        }
        if (!s.registered) {
            Text(tr("Email: ", "الإيميل: ") + (Account.email ?: ""), color = subColor(), fontSize = 13.sp)
            Field(first, { first = it }, tr("First name", "الاسم الأول"))
            Field(last, { last = it }, tr("Second name", "الاسم الثاني"))
            Field(age, { age = it.filter { c -> c.isDigit() }.take(3) }, tr("Age (12 or older)", "السن (12 سنة فما فوق)"))
            Field(pin, { pin = it.filter { c -> c.isDigit() }.take(6) }, tr("6-digit developer PIN", "رمز المطوّر (6 أرقام)"), secret = true)
            Field(pin2, { pin2 = it.filter { c -> c.isDigit() }.take(6) }, tr("Repeat the PIN", "أعد كتابة الرمز"), secret = true)
            val a = age.toIntOrNull() ?: 0
            val ok = first.trim().length >= 2 && last.trim().length >= 2 && a >= 12 && pin.length == 6 && pin == pin2
            if (a in 1..11) Text(tr("You must be 12 or older.", "لازم السن 12 سنة أو أكتر."), color = Color(0xFFFF6B6B), fontSize = 12.5.sp)
            err?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 12.5.sp) }
            PrimaryBtn(if (busy) "…" else tr("Create developer account", "إنشاء حساب مطوّر"), ok && !busy) {
                busy = true; err = null
                scope.launch { err = DevApi.register(first, last, a, pin); if (err == null) st = DevApi.status(); busy = false }
            }
            return@Column
        }
        // Registered: plan and payment
        Text(
            when (s.planStatus) {
                "active" -> tr("Plan active: ", "الباقة شغّالة: ") + (PLANS.firstOrNull { it.id == s.planId }?.let { if (LocalAr.current) it.ar else it.en } ?: "")
                "pending" -> tr("Payment received, waiting for confirmation (usually within 30 minutes).", "استلمنا الدفع، في انتظار التأكيد (غالبًا خلال 30 دقيقة).")
                "suspended", "banned" -> tr("This developer account is suspended.", "حساب المطوّر ده موقوف.")
                else -> tr("Choose a plan, pay by Vodafone Cash, then enter the transaction number.", "اختار باقة، ادفع بفودافون كاش، وبعدها اكتب رقم العملية.")
            },
            color = textColor(), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold
        )
        if (s.planStatus == "active") { DevDashboard(s); return@Column }
        if (s.planStatus == "none" || s.planStatus == "pending") {
            PLANS.forEach { p ->
                val on = plan == p.id
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).border(BorderStroke(if (on) 1.2.dp else 0.6.dp, if (on) accent() else hairline()), shape)
                        .pressScale { plan = p.id }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text((if (LocalAr.current) p.ar else p.en) + " · " + p.price + " " + tr("EGP", "جنيه"), color = textColor(), fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        Text(
                            tr("${p.apps} apps · ${p.games} games · app ${p.appMb} MB · game ${p.gameMb} MB", "${p.apps} تطبيقات · ${p.games} ألعاب · التطبيق ${p.appMb} ميجا · اللعبة ${p.gameMb} ميجا") +
                                if (p.approval) tr(" · each release is reviewed", " · كل نشر بيتراجع") else "",
                            color = subColor(), fontSize = 12.sp
                        )
                    }
                }
            }
            Field(txn, { txn = it.trim() }, tr("Vodafone Cash transaction number", "رقم عملية فودافون كاش"))
            Field(phone, { phone = it.filter { c -> c.isDigit() }.take(15) }, tr("Sender phone (optional)", "رقم المحوّل (اختياري)"))
            err?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 12.5.sp) }
            PrimaryBtn(if (busy) "…" else tr("Submit payment", "إرسال الدفع"), txn.length >= 6 && !busy) {
                busy = true; err = null
                scope.launch { err = DevApi.pay(plan, txn, phone); if (err == null) { txn = ""; st = DevApi.status() }; busy = false }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
