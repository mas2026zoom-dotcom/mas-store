package com.mas.store.admin

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Supabase client for the admin app (TEST ONLY: needs backend/schema.sql on a test project). */
object Api {
    var base = "https://ndstcrrizqomokxxrymc.supabase.co"
    const val KEY = "sb_publishable_4FnzS0o1aLOOT3ZlORvVOg_zqvVYQ9p"
    var access = ""
    var email = ""

    private fun call(method: String, path: String, body: JSONObject?, token: String?): Pair<Int, String> = try {
        val c = URL(base + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("apikey", KEY)
        c.setRequestProperty("Content-Type", "application/json")
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token)
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toString().toByteArray()) } }
        val code = c.responseCode
        val s = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        code to s
    } catch (e: Exception) { -1 to (e.message ?: "") }

    fun signUp(em: String, pw: String): String? {
        val (code, s) = call("POST", "/auth/v1/signup", JSONObject().put("email", em.trim()).put("password", pw), null)
        if (code !in 200..299) return if (code == -1) "No connection" else "Sign-up failed"
        email = em.trim()
        val j = JSONObject(s)
        if (j.optString("access_token").isNotBlank()) access = j.optString("access_token")
        return null
    }

    fun verifySignup(em: String, token: String): String? {
        val (code, s) = call("POST", "/auth/v1/verify",
            JSONObject().put("type", "signup").put("email", em.trim()).put("token", token.trim()), null)
        if (code !in 200..299) return if (code == -1) "No connection" else "Wrong or expired code"
        access = JSONObject(s).optString("access_token"); email = em.trim()
        return null
    }

    fun resendCode(em: String): String? {
        val (code, _) = call("POST", "/auth/v1/resend", JSONObject().put("type", "signup").put("email", em.trim()), null)
        return if (code !in 200..299) "Could not resend" else null
    }

    fun login(em: String, pw: String): String? {
        val (code, s) = call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", em.trim()).put("password", pw), null)
        if (code !in 200..299) return if (code == -1) "No connection" else "Wrong email or password"
        access = JSONObject(s).optString("access_token"); email = em.trim()
        val (c2, s2) = rpc("admin_whoami")
        if (c2 !in 200..299 || s2.trim() != "true") { access = ""; return "This account is not an admin" }
        return null
    }

    fun rpc(fn: String, args: JSONObject = JSONObject()): Pair<Int, String> = call("POST", "/rest/v1/rpc/" + fn, args, access)

    fun list(fn: String): List<JSONObject> {
        val (code, s) = rpc(fn)
        if (code !in 200..299) return emptyList()
        val a = try { JSONArray(s) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).map { a.getJSONObject(it) }
    }
}
