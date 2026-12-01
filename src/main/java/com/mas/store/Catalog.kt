package com.mas.store

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class L(val en: String, val ar: String) {
    fun get(isAr: Boolean): String = if (isAr && ar.isNotBlank()) ar else en
}

data class AppItem(
    val id: String,
    val pkg: String,
    val name: L,
    val subtitle: L,
    val category: String,
    val icon: String,
    val color: Long,
    val screenshots: List<String>,
    val apk: String,
    val version: String,
    val versionCode: Long,
    val size: Long,
    val sha256: String,
    val description: L,
    val whatsNew: L,
    val featured: Boolean,
)

data class StoreInfo(
    val version: String,
    val versionCode: Long,
    val apk: String,
    val size: Long,
    val sha256: String,
    val force: Boolean,
    val minVersionCode: Long,
    val notes: L,
)

object Meta {
    var store by mutableStateOf<StoreInfo?>(null)
}

fun parseStore(json: String): StoreInfo? = try {
    val o = JSONObject(json).optJSONObject("store")
    if (o == null || o.optString("apk").isBlank()) null else {
        val n = o.optJSONObject("notes")
        StoreInfo(
            o.optString("version"), o.optLong("versionCode", 0), o.optString("apk"), o.optLong("size", 0),
            o.optString("sha256"), o.optBoolean("force", false), o.optLong("minVersionCode", 0),
            L(n?.optString("en") ?: "", n?.optString("ar") ?: "")
        )
    }
} catch (e: Exception) {
    null
}

private fun JSONObject.l(key: String): L {
    val o = optJSONObject(key) ?: return L("", "")
    return L(o.optString("en"), o.optString("ar"))
}

private fun parseColor(s: String): Long = try {
    java.lang.Long.parseLong(s.trim().removePrefix("#"), 16) or 0xFF000000L
} catch (e: Exception) {
    0xFF4F8BFFL
}

fun parseCatalog(json: String): List<AppItem> {
    val arr = JSONObject(json).optJSONArray("apps") ?: return emptyList()
    val out = ArrayList<AppItem>()
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val shots = ArrayList<String>()
        val sa = o.optJSONArray("screenshots")
        if (sa != null) for (j in 0 until sa.length()) shots.add(sa.getString(j))
        out.add(
            AppItem(
                id = o.optString("id"),
                pkg = o.optString("package"),
                name = o.l("name"),
                subtitle = o.l("subtitle"),
                category = o.optString("category", "app"),
                icon = o.optString("icon"),
                color = parseColor(o.optString("color", "#4F8BFF")),
                screenshots = shots,
                apk = o.optString("apk"),
                version = o.optString("version"),
                versionCode = o.optLong("versionCode", 0),
                size = o.optLong("size", 0),
                sha256 = o.optString("sha256"),
                description = o.l("description"),
                whatsNew = o.l("whatsNew"),
                featured = o.optBoolean("featured", false),
            )
        )
    }
    return out
}

object CatalogRepo {
    const val REMOTE = "https://raw.githubusercontent.com/mas2026zoom-dotcom/mas-store/main/catalog/apps.json"
    const val DEV_URL = "https://ndstcrrizqomokxxrymc.supabase.co"
    const val DEV_KEY = "sb_publishable_4FnzS0o1aLOOT3ZlORvVOg_zqvVYQ9p"

    /** Published developer apps from the developer backend. Empty on any failure. */
    fun fetchDevApps(): List<AppItem> = try {
        val c = URL(DEV_URL + "/rest/v1/rpc/store_catalog").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("apikey", DEV_KEY)
        c.setRequestProperty("Content-Type", "application/json")
        c.doOutput = true
        c.outputStream.use { it.write("{}".toByteArray()) }
        if (c.responseCode !in 200..299) emptyList() else {
            val text = c.inputStream.bufferedReader().use { it.readText() }
            parseCatalog("{\"apps\":" + text + "}")
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun bundled(ctx: Context): List<AppItem> = try {
        parseCatalog(ctx.assets.open("apps.json").bufferedReader().use { it.readText() })
    } catch (e: Exception) {
        emptyList()
    }

    fun cached(ctx: Context): List<AppItem>? = try {
        val f = File(ctx.filesDir, "apps.json")
        if (f.exists()) { val t = f.readText(); Meta.store = parseStore(t); parseCatalog(t) } else null
    } catch (e: Exception) {
        null
    }

    /** Returns null when offline or the file is invalid. */
    fun fetchRemote(ctx: Context): List<AppItem>? = try {
        val c = URL(REMOTE + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        val text = c.inputStream.bufferedReader().use { it.readText() }
        val own = parseCatalog(text)
        Meta.store = parseStore(text)
        File(ctx.filesDir, "apps.json").writeText(text)
        val ownIds = own.map { it.id }.toSet()
        own + fetchDevApps().filter { it.id !in ownIds }
    } catch (e: Exception) {
        null
    }
}
