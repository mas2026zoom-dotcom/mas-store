package com.mas.store.developer

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Supabase client for the developer app. TEST environment: project ndstcrrizqomokxxrymc. */
object Api {
    const val BASE = "https://ndstcrrizqomokxxrymc.supabase.co"
    const val KEY = "sb_publishable_4FnzS0o1aLOOT3ZlORvVOg_zqvVYQ9p"
    var access = ""
    var refresh = ""
    var email = ""
    var uid = ""
    private var expiresAt = 0L
    private var prefs: android.content.SharedPreferences? = null

    /** Restore a saved session on app start; call once from the Activity. */
    fun init(ctx: android.content.Context) {
        prefs = ctx.applicationContext.getSharedPreferences("masdev_session", android.content.Context.MODE_PRIVATE)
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
            saveSession(s)
            true
        } else {
            if (code != -1) signOut() // refresh token rejected: session is dead
            false
        }
    }

    private fun callAuthed(method: String, path: String, body: JSONObject?): Pair<Int, String> {
        if (access.isNotBlank() && System.currentTimeMillis() / 1000 >= expiresAt - 60) ensureFresh()
        var r = call(method, path, body, access)
        if (r.first == 401 && refresh.isNotBlank() && ensureFresh()) r = call(method, path, body, access)
        return r
    }

    private fun call(method: String, path: String, body: JSONObject?, token: String?): Pair<Int, String> = try {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("apikey", KEY)
        c.setRequestProperty("Content-Type", "application/json")
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token)
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toString().toByteArray()) } }
        val code = c.responseCode
        val s = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        code to s
    } catch (e: Exception) { -1 to (e.message ?: "") }

    private fun err(s: String, fallback: String): String {
        val m = try { JSONObject(s).optString("msg").ifBlank { JSONObject(s).optString("message") } } catch (e: Exception) { "" }
        return if (m.isBlank()) fallback else m
    }

    private fun saveSession(s: String) {
        val j = JSONObject(s)
        access = j.optString("access_token")
        refresh = j.optString("refresh_token")
        expiresAt = System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600)
        val u = j.optJSONObject("user")
        if (u != null) { uid = u.optString("id"); email = u.optString("email") }
        persist()
    }

    fun signUp(em: String, pw: String): String? {
        val (code, s) = call("POST", "/auth/v1/signup", JSONObject().put("email", em.trim()).put("password", pw), null)
        if (code !in 200..299) return if (code == -1) "No connection" else err(s, "Sign-up failed")
        email = em.trim()
        val j = JSONObject(s)
        // If the project ever auto-confirms, a session arrives directly.
        if (j.optString("access_token").isNotBlank()) saveSession(s)
        return null
    }

    /** Confirm sign-up with the 6-digit code from the email. */
    fun verifySignup(em: String, token: String): String? {
        val (code, s) = call("POST", "/auth/v1/verify",
            JSONObject().put("type", "signup").put("email", em.trim()).put("token", token.trim()), null)
        if (code !in 200..299) return if (code == -1) "No connection" else "Wrong or expired code"
        saveSession(s)
        return null
    }

    fun resendCode(em: String): String? {
        val (code, s) = call("POST", "/auth/v1/resend", JSONObject().put("type", "signup").put("email", em.trim()), null)
        if (code !in 200..299) return if (code == -1) "No connection" else err(s, "Could not resend")
        return null
    }

    fun login(em: String, pw: String): String? {
        val (code, s) = call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", em.trim()).put("password", pw), null)
        if (code !in 200..299) return if (code == -1) "No connection" else err(s, "Wrong email or password")
        saveSession(s)
        return null
    }

    fun rpc(fn: String, args: JSONObject = JSONObject()): Pair<Int, String> = callAuthed("POST", "/rest/v1/rpc/" + fn, args)

    /** Raw REST read (plans etc.). */
    fun get(path: String): Pair<Int, String> = callAuthed("GET", path, null)

    fun status(): JSONObject? {
        val (code, s) = rpc("dev_my_status")
        if (code !in 200..299) return null
        return try { JSONObject(s) } catch (e: Exception) { null }
    }

    fun myApps(): List<JSONObject> {
        val (code, s) = rpc("dev_my_apps")
        if (code !in 200..299) return emptyList()
        val a = try { JSONArray(s) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    fun plans(): List<JSONObject> {
        val (code, s) = get("/rest/v1/plans?select=*&order=price_egp.asc")
        if (code !in 200..299) return emptyList()
        val a = try { JSONArray(s) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    /** Upload bytes into the developer's own folder in dev-uploads. Returns the storage path or null. */
    fun uploadApk(path: String, bytes: ByteArray): Boolean = try {
        if (access.isNotBlank() && System.currentTimeMillis() / 1000 >= expiresAt - 60) ensureFresh()
        val c = URL("$BASE/storage/v1/object/dev-uploads/$path").openConnection() as HttpURLConnection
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

    /** Upload image bytes into the developer's own folder in the public dev-assets bucket. Returns the public URL or null. */
    fun uploadAsset(path: String, bytes: ByteArray): String? = try {
        if (access.isNotBlank() && System.currentTimeMillis() / 1000 >= expiresAt - 60) ensureFresh()
        val c = URL("$BASE/storage/v1/object/dev-assets/$path").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("apikey", KEY)
        c.setRequestProperty("Authorization", "Bearer " + access)
        c.setRequestProperty("Content-Type", "image/png")
        c.setRequestProperty("x-upsert", "true")
        c.doOutput = true
        c.outputStream.use { it.write(bytes) }
        if (c.responseCode in 200..299) "$BASE/storage/v1/object/public/dev-assets/$path" else null
    } catch (e: Exception) { null }
}
