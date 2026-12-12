package id.ravinda.musefullcontrolhp

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Menjalankan satu tool yang diminta model agent lokal. Semua pengaman
 * Guard/Session/Confirm ditegakkan di sini. Model tidak bisa mengubah
 * allowlist atau pengaturan — itu hanya lewat UI pengguna.
 */
object Executor {

    /** Jalankan satu tool lokal; melempar exception berpesan jelas bila gagal/ditolak. */
    fun runTool(ctx: Context, op: String, args: JSONObject): JSONObject {
        return try {
            dispatch(ctx, op, args)
        } catch (e: Exception) {
            Store.audit(ctx, "GAGAL $op: ${e.message}")
            throw e
        }
    }

    private fun requireSession(ctx: Context) {
        if (!Session.checkAlive(ctx)) throw IllegalStateException(
            "sesi tidak aktif. Aktifkan sesi di aplikasi musefullcontrolhp di HP dulu."
        )
        Session.touch()
    }

    private fun control(): ControlService = ControlService.instance
        ?: throw IllegalStateException("aksesibilitas musefullcontrolhp belum aktif. Aktifkan di Pengaturan > Aksesibilitas.")

    private fun requireOperable(ctx: Context) {
        val pkg = control().activePackage()
        Guard.mayOperate(ctx, pkg)?.let { throw IllegalStateException(it) }
    }

    /** Konfirmasi bila teks sasaran terlihat sensitif. */
    private fun confirmIfSensitive(ctx: Context, label: String?) {
        if (!Guard.looksSensitive(label)) return
        val key = label!!.lowercase().take(60)
        if (Session.sensitiveAllowedForSession(key)) return
        Store.audit(ctx, "KONFIRMASI aksi sensitif: $label")
        when (Confirm.ask(ctx, "Aksi sensitif", "Muse mau menekan:\n\n\"$label\"\n\nIzinkan?", true)) {
            "once" -> Store.audit(ctx, "diizinkan sekali: $label")
            "session" -> {
                Session.allowSensitiveForSession(key)
                Store.audit(ctx, "diizinkan sesi ini: $label")
            }
            else -> throw IllegalStateException("ditolak pengguna di HP: $label")
        }
    }

    private fun dispatch(ctx: Context, op: String, args: JSONObject): JSONObject {
        if (op == "status") return status(ctx)
        requireSession(ctx)
        Store.audit(ctx, "OP $op ${args.toString().take(160)}")
        return when (op) {
            "snap" -> {
                requireOperable(ctx)
                control().snap()
            }
            "tap", "longpress" -> tap(ctx, args, long = op == "longpress")
            "swipe" -> {
                requireOperable(ctx)
                val ok = control().gesture(
                    listOf(
                        args.getDouble("x1").toFloat() to args.getDouble("y1").toFloat(),
                        args.getDouble("x2").toFloat() to args.getDouble("y2").toFloat()
                    ), args.optLong("ms", 300)
                )
                JSONObject().put("done", ok)
            }
            "scroll" -> scroll(ctx, args)
            "text" -> text(ctx, args)
            "open" -> open(ctx, args.getString("package"))
            "apps" -> apps(ctx)
            "global" -> {
                val action = args.getString("action")
                if (action != "home" && action != "back") requireOperable(ctx)
                JSONObject().put("done", control().global(action))
            }
            "screenshot" -> screenshot(ctx)
            "notifications" -> JSONObject()
                .put("listenerActive", NotifService.instance != null)
                .put("items", NotifService.list())
            "shell" -> shell(ctx, args)
            "file_list" -> FileTools.list(ctx, args.optString("path", ""))
            "file_read" -> FileTools.read(ctx, args.getString("path"))
            "file_write" -> FileTools.write(ctx, args.getString("path"),
                args.getString("content"), args.optBoolean("append", false))
            "file_download" -> {
                confirmIfSensitive(ctx, "unduh file")
                FileTools.download(ctx, args.getString("url"), args.getString("path"))
            }
            "file_open" -> FileTools.openDoc(ctx, args.getString("path"))
            "clipboard_get" -> FileTools.clipboardGet(ctx)
            "clipboard_set" -> FileTools.clipboardSet(ctx, args.getString("text"))
            "intent" -> intent(ctx, args)
            "memory_get" -> JSONObject().put("package", args.getString("package"))
                .put("note", DataStore.memoryFor(ctx, args.getString("package")))
            "memory_set" -> memorySet(ctx, args)
            "memory_list" -> JSONObject().put("memory", DataStore.appMemory(ctx))
            else -> throw IllegalArgumentException("op tidak dikenal: $op")
        }
    }

    private fun status(ctx: Context): JSONObject = JSONObject().apply {
        put("sessionActive", Session.checkAlive(ctx))
        put("accessibility", ControlService.instance != null)
        put("activePackage", ControlService.instance?.activePackage() ?: JSONObject.NULL)
        put("notificationListener", NotifService.instance != null)
        put("shizukuAlive", ShellClient.binderAlive())
        put("shizukuPermission", ShellClient.permissionGranted())
        put("shellEnabled", Store.shellEnabled(ctx))
        put("androidSdk", Build.VERSION.SDK_INT)
        put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
        put("allowlist", JSONArray(Store.allowlist(ctx).sorted()))
        put("modelConfigured", Store.model(ctx).isNotEmpty() && Store.hasApiKey(ctx))
    }

    private fun tap(ctx: Context, args: JSONObject, long: Boolean): JSONObject {
        requireOperable(ctx)
        var label: String? = null
        val x: Int
        val y: Int
        if (args.has("text")) {
            val found = control().findByText(args.getString("text"))
                ?: throw IllegalStateException("teks tidak ditemukan di layar: ${args.getString("text")}")
            x = found.first; y = found.second; label = found.third
        } else {
            x = args.getInt("x"); y = args.getInt("y")
            label = control().labelAt(x, y)
        }
        confirmIfSensitive(ctx, label)
        val ok = control().gesture(listOf(x.toFloat() to y.toFloat()), if (long) 700 else 80)
        return JSONObject().put("done", ok).put("x", x).put("y", y)
            .put("label", label ?: JSONObject.NULL)
    }

    private fun scroll(ctx: Context, args: JSONObject): JSONObject {
        requireOperable(ctx)
        val m = ctx.resources.displayMetrics
        val cx = m.widthPixels / 2f
        val cy = m.heightPixels / 2f
        val dx = m.widthPixels * 0.35f
        val dy = m.heightPixels * 0.35f
        val (from, to) = when (args.optString("dir", "down")) {
            "up" -> (cx to cy - dy) to (cx to cy + dy)
            "left" -> (cx - dx to cy) to (cx + dx to cy)
            "right" -> (cx + dx to cy) to (cx - dx to cy)
            else -> (cx to cy + dy) to (cx to cy - dy)
        }
        val ok = control().gesture(listOf(from, to), 350)
        return JSONObject().put("done", ok)
    }

    private fun text(ctx: Context, args: JSONObject): JSONObject {
        requireOperable(ctx)
        val node = control().focusedNode()
            ?: throw IllegalStateException("tidak ada field teks yang fokus. Tap field-nya dulu.")
        if (node.isPassword) throw IllegalStateException("field password/PIN/OTP selalu ditolak")
        val value = args.getString("value")
        val bundle = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value
            )
        }
        var ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
        if (!ok) {
            // Fallback: tempel lewat clipboard tidak dipakai (privasi); coba fokus + set ulang.
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
        }
        if (args.optBoolean("submit", false) && Build.VERSION.SDK_INT >= 30) {
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return JSONObject().put("done", ok)
    }

    private fun open(ctx: Context, pkg: String): JSONObject {
        Guard.mayOperate(ctx, pkg)?.let { throw IllegalStateException(it) }
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)
            ?: throw IllegalStateException("aplikasi tidak ditemukan / tidak punya launcher: $pkg")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        Store.audit(ctx, "buka aplikasi $pkg")
        return JSONObject().put("opened", pkg)
    }

    private fun apps(ctx: Context): JSONObject {
        val pm = ctx.packageManager
        val arr = JSONArray()
        val installed = pm.getInstalledApplications(0)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
        for (app in installed.take(400)) {
            arr.put(JSONObject().apply {
                put("package", app.packageName)
                put("label", pm.getApplicationLabel(app).toString())
                put("financeBlocked", Guard.isFinance(app.packageName))
                put("allowlisted", app.packageName in Store.allowlist(ctx))
            })
        }
        return JSONObject().put("apps", arr)
    }

    /** Screenshot -> JPEG terkompres (lebar maks 720, kualitas 70) hemat token/RAM. */
    private fun toJpeg(png: ByteArray): ByteArray {
        val bmp = BitmapFactory.decodeByteArray(png, 0, png.size) ?: return png
        val maxW = 720
        val scaled = if (bmp.width > maxW) {
            val h = (bmp.height * maxW.toFloat() / bmp.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bmp, maxW, h, true)
        } else bmp
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, baos)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun screenshot(ctx: Context): JSONObject {
        requireOperable(ctx)
        control().screenshotPng()?.let { png ->
            val jpg = toJpeg(png)
            return JSONObject()
                .put("jpegBase64", Base64.encodeToString(jpg, Base64.NO_WRAP))
                .put("mime", "image/jpeg")
                .put("via", "accessibility")
        }
        // Android 10: fallback screencap lewat shell Shizuku bila channel aktif.
        if (Store.shellEnabled(ctx) && ShellClient.permissionGranted()) {
            val path = "/sdcard/mfch-shot.png"
            ShellClient.exec(ctx, "screencap -p $path", 15)
            val b64 = ShellClient.exec(ctx, "base64 -w 0 $path; rm -f $path", 20)
                .substringBefore("\n[exit").trim()
            if (b64.isNotEmpty()) {
                val png = Base64.decode(b64, Base64.DEFAULT)
                val jpg = toJpeg(png)
                return JSONObject()
                    .put("jpegBase64", Base64.encodeToString(jpg, Base64.NO_WRAP))
                    .put("mime", "image/jpeg")
                    .put("via", "shizuku-screencap")
            }
        }
        throw IllegalStateException(
            "screenshot tidak tersedia di Android 10 tanpa shell Shizuku aktif. " +
                "Aktifkan shell channel di aplikasi, atau pakai snap (teks layar)."
        )
    }

    private fun intent(ctx: Context, args: JSONObject): JSONObject {
        val uriStr = args.getString("uri")
        val uri = Uri.parse(uriStr)
        val pkgArg = args.optString("package", "").trim()
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val targetPkg: String? = when {
            pkgArg.isNotEmpty() -> pkgArg
            uri.scheme in listOf("http", "https") -> null // browser, dicek setelah resolve
            else -> ctx.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        }
        if (targetPkg != null) {
            Guard.mayOperate(ctx, targetPkg)?.let { throw IllegalStateException(it) }
            intent.setPackage(targetPkg)
        } else {
            // Deep link web: resolve dulu, package hasil resolve tetap kena Guard.
            val resolved = ctx.packageManager.resolveActivity(intent, 0)
                ?.activityInfo?.packageName
                ?: throw IllegalStateException("tidak ada aplikasi untuk membuka: $uriStr")
            Guard.mayOperate(ctx, resolved)?.let { throw IllegalStateException(it) }
        }
        confirmIfSensitive(ctx, uriStr)
        ctx.startActivity(intent)
        Store.audit(ctx, "intent dibuka: ${uriStr.take(160)}")
        return JSONObject().put("opened", uriStr).put("package", targetPkg ?: JSONObject.NULL)
    }

    private fun memorySet(ctx: Context, args: JSONObject): JSONObject {
        val pkg = args.getString("package")
        val note = args.getString("note").take(2000)
        val mem = DataStore.appMemory(ctx)
        if (note.isBlank()) mem.remove(pkg) else mem.put(pkg, note)
        DataStore.saveAppMemory(ctx, mem)
        Store.audit(ctx, "memori aplikasi $pkg ${if (note.isBlank()) "dihapus" else "disimpan"}")
        return JSONObject().put("package", pkg).put("saved", note.isNotBlank())
    }

    private fun shell(ctx: Context, args: JSONObject): JSONObject {
        if (!Store.shellEnabled(ctx)) throw IllegalStateException(
            "shell channel mati. Aktifkan saklar shell di aplikasi musefullcontrolhp dulu."
        )
        val cmd = args.getString("cmd")
        Guard.shellDenyReason(cmd)?.let { throw IllegalStateException(it) }
        Store.audit(ctx, "KONFIRMASI shell: ${cmd.take(200)}")
        val answer = Confirm.ask(
            ctx, "Perintah shell",
            "Muse mau menjalankan perintah shell ini di HP:\n\n$cmd\n\nIzinkan?", false
        )
        if (answer == "deny") throw IllegalStateException("ditolak pengguna di HP")
        Store.audit(ctx, "shell dijalankan: ${cmd.take(200)}")
        val out = ShellClient.exec(ctx, cmd, args.optInt("timeoutSec", 30))
        return JSONObject().put("output", out.take(64 * 1024))
    }
}
