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

    /** Called when the store comes back to the foreground: the previous installer is closed, so open the next one. */
    fun onResumed(ctx: Context) {
        installerOpen = false
        settlePending(ctx)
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
        states.remove(id)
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
            }
        }
        if (changed) p.edit().putStringSet("pending", set).apply()
    }

    fun updateAll(ctx: Context, list: List<AppItem>) {
        list.forEach { start(ctx, it) }
    }

    fun start(ctx: Context, app: AppItem) {
        if (states[app.id] is Dl.Prog) return
        val appCtx = ctx.applicationContext
        states[app.id] = Dl.Prog(0, app.size)
        names[app.id] = app.name.en.ifBlank { app.id }
        try { DownloadService.begin(appCtx) } catch (e: Exception) {}
        cancelled.remove(app.id)
        jobs[app.id] = scope.launch {
            try {
                val dir = File(appCtx.cacheDir, "apks")
                dir.mkdirs()
                val part = File(dir, app.id + ".apk.part")
                val out = File(dir, app.id + ".apk")
                val c = URL(app.apk).openConnection() as HttpURLConnection
                conns[app.id] = c
                c.connectTimeout = 20000
                c.readTimeout = 30000
                c.instanceFollowRedirects = true
                val code = c.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val total = if (c.contentLengthLong > 0) c.contentLengthLong else app.size
                val md = MessageDigest.getInstance("SHA-256")
                var done = 0L
                var lastEmit = 0L
                c.inputStream.use { input ->
                    part.outputStream().use { o ->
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
