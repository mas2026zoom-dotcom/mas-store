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
    var refresh = ""
    private var expiresAt = 0L
    private var prefs: android.content.SharedPreferences? = null

    /** Restore a saved session on app start; call once from the Activity. */
    fun init(ctx: android.content.Context) {
        prefs = ctx.applicationContext.getSharedPreferences("masadmin_session", android.content.Context.MODE_PRIVATE)
        val p = prefs ?: return
        access = p.getString("access", "") ?: ""
        refresh = p.getString("refresh", "") ?: ""
        email = p.getString("email", "") ?: ""
        uid = p.getString("uid", "") ?: ""
        expiresAt = p.getLong("expires_at", 0L)
    }

    private fun persist() {
        prefs?.edit()
            ?.putString("access", access)?.putString("refresh", refresh)
            ?.putString("email", email)?.putString("uid", uid)
            ?.putLong("expires_at", expiresAt)?.apply()
    }

    fun signOut() {
        access = ""; refresh = ""; uid = ""; expiresAt = 0L
        prefs?.edit()?.clear()?.apply()
    }

    /** Refresh the access token when it is expired or about to expire. Keeps the session on network errors. */
    @Synchronized
    fun ensureFresh(): Boolean {
        if (access.isBlank()) return false
        if (System.currentTimeMillis() / 1000 < expiresAt - 60) return true
        if (refresh.isBlank()) return false
        val (code, s) = call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh), null)
        return if (code in 200..299 && JSONObject(s).optString("access_token").isNotBlank()) {
            saveSession(s, email)
            true
        } else {
            if (code != -1) signOut() // refresh token rejected: session is dead
            false
        }
    }

    private fun saveSession(s: String, em: String) {
        val j = JSONObject(s)
        access = j.optString("access_token")
        refresh = j.optString("refresh_token")
        expiresAt = System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600)
        uid = j.optJSONObject("user")?.optString("id") ?: uid
        if (em.isNotBlank()) email = em
        persist()
    }

    private fun callAuthed(method: String, path: String, body: JSONObject?): Pair<Int, String> {
        if (access.isNotBlank() && System.currentTimeMillis() / 1000 >= expiresAt - 60) ensureFresh()
        var r = call(method, path, body, access)
        if (r.first == 401 && refresh.isNotBlank() && ensureFresh()) r = call(method, path, body, access)
        return r
    }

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
        if (j.optString("access_token").isNotBlank()) saveSession(s, em.trim())
        return null
    }

    fun verifySignup(em: String, token: String): String? {
        val (code, s) = call("POST", "/auth/v1/verify",
            JSONObject().put("type", "signup").put("email", em.trim()).put("token", token.trim()), null)
        if (code !in 200..299) return if (code == -1) "No connection" else "Wrong or expired code"
        saveSession(s, em.trim())
        return null
    }

    fun resendCode(em: String): String? {
        val (code, _) = call("POST", "/auth/v1/resend", JSONObject().put("type", "signup").put("email", em.trim()), null)
        return if (code !in 200..299) "Could not resend" else null
    }

    fun login(em: String, pw: String): String? {
        val (code, s) = call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", em.trim()).put("password", pw), null)
        if (code !in 200..299) return if (code == -1) "No connection" else "Wrong email or password"
        saveSession(s, em.trim())
        val (c2, s2) = rpc("admin_whoami")
        if (c2 !in 200..299 || s2.trim() != "true") { signOut(); return "This account is not an admin" }
        return null
    }

    fun rpc(fn: String, args: JSONObject = JSONObject()): Pair<Int, String> = callAuthed("POST", "/rest/v1/rpc/" + fn, args)

    var uid = ""

    fun plans(): List<JSONObject> {
        val (code, s) = call("GET", "/rest/v1/plans?select=*&order=price_egp.asc", null, access)
        if (code !in 200..299) return emptyList()
        val a = try { JSONArray(s) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    fun uploadApk(path: String, bytes: ByteArray): Boolean = try {
        if (access.isNotBlank() && System.currentTimeMillis() / 1000 >= expiresAt - 60) ensureFresh()
        val c = URL("$base/storage/v1/object/dev-uploads/$path").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 120000
        c.setRequestProperty("apikey", KEY)
        c.setRequestProperty("Authorization", "Bearer " + access)
        c.setRequestProperty("Content-Type", "application/vnd.android.package-archive")
        c.setRequestProperty("x-upsert", "true")
        c.doOutput = true
        c.outputStream.use { it.write(bytes) }
        c.responseCode in 200..299
    } catch (e: Exception) { false }

    /** Upload image bytes into the admin's folder in the public dev-assets bucket. Returns the public URL or null. */
    fun uploadAsset(path: String, bytes: ByteArray): String? = try {
        if (access.isNotBlank() && System.currentTimeMillis() / 1000 >= expiresAt - 60) ensureFresh()
        val c = URL("$base/storage/v1/object/dev-assets/$path").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("apikey", KEY)
        c.setRequestProperty("Authorization", "Bearer " + access)
        c.setRequestProperty("Content-Type", "image/png")
        c.setRequestProperty("x-upsert", "true")
        c.doOutput = true
        c.outputStream.use { it.write(bytes) }
        if (c.responseCode in 200..299) "$base/storage/v1/object/public/dev-assets/$path" else null
    } catch (e: Exception) { null }

    fun list(fn: String): List<JSONObject> {
        val (code, s) = rpc(fn)
        if (code !in 200..299) return emptyList()
        val a = try { JSONArray(s) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).map { a.getJSONObject(it) }
    }
}
