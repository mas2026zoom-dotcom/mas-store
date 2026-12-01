package com.mas.store

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface Dl {
    data class Prog(val done: Long, val total: Long) : Dl
    data class Ready(val path: String) : Dl
    data class Err(val msg: String) : Dl
}

object Downloads {
    val states = mutableStateMapOf<String, Dl>()
    val names = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun installedVersion(ctx: Context, pkg: String): Long? = try {
        ctx.packageManager.getPackageInfo(pkg, 0).longVersionCode
    } catch (e: Exception) {
        null
    }

    fun open(ctx: Context, pkg: String) {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    fun install(ctx: Context, path: String) {
        val file = File(path)
        if (!file.exists()) return
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            val s = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(s)
            return
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_VIEW)
        i.setDataAndType(uri, "application/vnd.android.package-archive")
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    private val queue = ArrayDeque<String>()
    private var installerOpen = false

    private fun queueInstall(ctx: Context, path: String) {
        synchronized(queue) { queue.addLast(path) }
        pump(ctx)
    }

    private fun pump(ctx: Context) {
        var next: String? = null
        synchronized(queue) {
            if (!installerOpen && queue.isNotEmpty()) {
                next = queue.removeFirst()
                installerOpen = true
            }
        }
        val p = next ?: return
        try { install(ctx, p) } catch (e: Exception) { installerOpen = false }
    }

    private val prompted = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Called when the store comes back to the foreground: the previous installer is closed, so open the next one. */
    fun onResumed(ctx: Context) {
        installerOpen = false
        settlePending(ctx)
        restore(ctx)
        // Returning with a finished download (e.g. from the notification): offer the installer once per app.
        HashMap(states).forEach { (id, st) ->
            if (st is Dl.Ready && !prompted.contains(id) && File(st.path).exists()) {
                prompted.add(id)
                queueInstall(ctx, st.path)
            }
        }
        pump(ctx)
    }

    private val jobs = HashMap<String, kotlinx.coroutines.Job>()
    private val conns = HashMap<String, HttpURLConnection>()
    private val cancelled = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Stop a running download, delete the partial file. */
    fun cancel(ctx: Context, id: String) {
        cancelled.add(id)
        jobs[id]?.cancel()
        try { conns[id]?.disconnect() } catch (e: Exception) {}
        File(File(ctx.applicationContext.cacheDir, "apks"), "$id.apk.part").delete()
        dropReady(ctx.applicationContext, id)
        states.remove(id)
    }

    private fun readySet(ctx: Context) = HashSet(prefs(ctx).getStringSet("ready", emptySet()) ?: emptySet())

    private fun saveReady(ctx: Context, app: AppItem, path: String) {
        val set = readySet(ctx)
        set.removeAll { it.startsWith(app.id + "|") }
        set.add(app.id + "|" + app.pkg + "|" + app.versionCode + "|" + path + "|" + (names[app.id] ?: app.id))
        prefs(ctx).edit().putStringSet("ready", set).apply()
    }

    private fun dropReady(ctx: Context, id: String, deleteFile: Boolean = false) {
        val set = readySet(ctx)
        set.firstOrNull { it.startsWith(id + "|") }?.let { e ->
            if (deleteFile) {
                val a = e.split("|")
                if (a.size >= 4) File(a[3]).delete()
            }
            set.remove(e)
        }
        prefs(ctx).edit().putStringSet("ready", set).apply()
    }

    /** Restore finished downloads after a process restart, so a completed APK never downloads again. */
    fun restore(ctx: Context) {
        val appCtx = ctx.applicationContext
        for (e in readySet(appCtx)) {
            val a = e.split("|")
            if (a.size < 5) continue
            val id = a[0]; val pkg = a[1]; val vc = a[2].toLongOrNull() ?: continue
            val path = a[3]; val name = a.drop(4).joinToString("|")
            val f = File(path)
            val inst = installedVersion(appCtx, pkg)
            when {
                !f.exists() -> dropReady(appCtx, id)
                inst != null && inst >= vc -> { dropReady(appCtx, id, true); if (states[id] is Dl.Ready) states.remove(id) }
                else -> { if (states[id] !is Dl.Prog) states[id] = Dl.Ready(path); names[id] = name }
            }
        }
    }

    /** After the catalog loads: drop finished files for outdated versions, resume interrupted partial downloads. */
    fun syncWithCatalog(ctx: Context, apps: List<AppItem>) {
        val appCtx = ctx.applicationContext
        val byId = apps.associateBy { it.id }
        for (e in readySet(appCtx)) {
            val a = e.split("|")
            if (a.size < 4) continue
            val app = byId[a[0]] ?: continue
            if (app.versionCode != (a[2].toLongOrNull() ?: -1L) && states[a[0]] !is Dl.Prog) {
                dropReady(appCtx, a[0], true)
                if (states[a[0]] is Dl.Ready) states.remove(a[0])
            }
        }
        val dir = File(appCtx.cacheDir, "apks")
        dir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".apk.part")) {
                val id = f.name.removeSuffix(".apk.part")
                val app = byId[id]
                when {
                    app != null && states[id] == null && f.length() > 0 -> start(appCtx, app)
                    app == null -> f.delete()
                }
            }
        }
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("mas", Context.MODE_PRIVATE)

    private fun addPending(ctx: Context, app: AppItem) {
        val p = prefs(ctx)
        val set = HashSet(p.getStringSet("pending", emptySet()) ?: emptySet())
        set.removeAll { it.startsWith(app.id + "|") }
        set.add(app.id + "|" + app.pkg + "|" + app.versionCode)
        p.edit().putStringSet("pending", set).apply()
    }

    /** Count a download only once the install really finished: the installed version reached the downloaded one. */
    fun settlePending(ctx: Context) {
        val p = prefs(ctx)
        val set = HashSet(p.getStringSet("pending", emptySet()) ?: emptySet())
        if (set.isEmpty()) return
        var changed = false
        for (e in set.toList()) {
            val a = e.split("|")
            if (a.size < 3) { set.remove(e); changed = true; continue }
            val v = installedVersion(ctx, a[1])
            if (v != null && v >= (a[2].toLongOrNull() ?: Long.MAX_VALUE)) {
                Account.recordDownload(a[0])
                set.remove(e); changed = true
                dropReady(ctx, a[0], true)
                if (states[a[0]] is Dl.Ready) states.remove(a[0])
            }
        }
        if (changed) p.edit().putStringSet("pending", set).apply()
    }

    fun updateAll(ctx: Context, list: List<AppItem>) {
        list.forEach { start(ctx, it) }
    }

    private fun verifyFile(f: File, sha256: String): Boolean {
        if (sha256.isBlank()) return f.length() > 0
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { i ->
                val buf = ByteArray(64 * 1024)
                while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            md.digest().joinToString("") { "%02x".format(it) }.equals(sha256.trim(), ignoreCase = true)
        } catch (e: Exception) { false }
    }

    fun start(ctx: Context, app: AppItem) {
        if (states[app.id] is Dl.Prog) return
        val appCtx = ctx.applicationContext
        val dir = File(appCtx.cacheDir, "apks")
        dir.mkdirs()
        val part = File(dir, app.id + ".apk.part")
        val out = File(dir, app.id + ".apk")
        // The file already finished downloading (e.g. the process was killed after it completed): never download it again.
        if (out.exists() && out.length() > 0) {
            if (verifyFile(out, app.sha256)) {
                names[app.id] = app.name.en.ifBlank { app.id }
                states[app.id] = Dl.Ready(out.absolutePath)
                saveReady(appCtx, app, out.absolutePath)
                queueInstall(appCtx, out.absolutePath)
                return
            }
            out.delete()
        }
        states[app.id] = Dl.Prog(0, app.size)
        names[app.id] = app.name.en.ifBlank { app.id }
        try { DownloadService.begin(appCtx) } catch (e: Exception) {}
        cancelled.remove(app.id)
        jobs[app.id] = scope.launch {
            try {
                val md = MessageDigest.getInstance("SHA-256")
                var done = 0L
                var append = false
                var resumeFrom = if (part.exists()) part.length() else 0L
                var c = URL(app.apk).openConnection() as HttpURLConnection
                conns[app.id] = c
                c.connectTimeout = 20000
                c.readTimeout = 30000
                c.instanceFollowRedirects = true
                if (resumeFrom > 0) c.setRequestProperty("Range", "bytes=$resumeFrom-")
                var code = c.responseCode
                if (resumeFrom > 0 && code == 206) {
                    // Resume: seed the hash with the partial bytes, then append.
                    part.inputStream().use { i ->
                        val buf = ByteArray(64 * 1024)
                        while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
                    }
                    done = resumeFrom
                    append = true
                } else {
                    if (code == 416 || (resumeFrom > 0 && code in 200..299)) {
                        // Partial is complete/invalid or the server ignored the range: start fresh.
                        try { c.disconnect() } catch (e: Exception) {}
                        part.delete()
                        resumeFrom = 0
                        c = URL(app.apk).openConnection() as HttpURLConnection
                        conns[app.id] = c
                        c.connectTimeout = 20000
                        c.readTimeout = 30000
                        c.instanceFollowRedirects = true
                        code = c.responseCode
                    }
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                }
                val total = done + (if (c.contentLengthLong > 0) c.contentLengthLong else app.size - done)
                var lastEmit = 0L
                c.inputStream.use { input ->
                    (if (append) java.io.FileOutputStream(part, true) else java.io.FileOutputStream(part)).use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
                            md.update(buf, 0, n)
                            done += n
                            val now = System.nanoTime()
                            if (now - lastEmit > 120_000_000L) {
                                lastEmit = now
                                states[app.id] = Dl.Prog(done, total)
                            }
                        }
                    }
                }
                if (app.sha256.isNotBlank()) {
                    val hex = md.digest().joinToString("") { "%02x".format(it) }
                    if (!hex.equals(app.sha256.trim(), ignoreCase = true)) {
                        part.delete()
                        throw IllegalStateException("sha256 mismatch")
                    }
                }
                if (out.exists()) out.delete()
                part.renameTo(out)
                addPending(appCtx, app)
                saveReady(appCtx, app, out.absolutePath)
                states[app.id] = Dl.Ready(out.absolutePath)
                queueInstall(appCtx, out.absolutePath)
            } catch (e: Exception) {
                if (cancelled.contains(app.id) || e is kotlinx.coroutines.CancellationException) {
                    states.remove(app.id)
                    return@launch
                }
                states[app.id] = Dl.Err(e.javaClass.simpleName + ": " + (e.message ?: ""))
            }
        }
    }
}
