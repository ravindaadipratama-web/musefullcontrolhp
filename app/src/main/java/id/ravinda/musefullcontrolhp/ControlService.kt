package id.ravinda.musefullcontrolhp

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Layanan aksesibilitas: mata dan tangan kontrol. Instance disimpan statis
 * agar Executor bisa memakainya; null berarti izin aksesibilitas belum aktif.
 */
class ControlService : AccessibilityService() {

    companion object {
        @Volatile var instance: ControlService? = null
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                Session.stop(context, "layar mati")
            }
        }
    }

    override fun onServiceConnected() {
        instance = this
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        Store.audit(this, "aksesibilitas terhubung")
    }

    override fun onDestroy() {
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun activePackage(): String? = rootInActiveWindow?.packageName?.toString()

    /** Potret pohon node jendela aktif sebagai JSON, maks 300 node berteks/berlabel. */
    fun snap(): JSONObject {
        val root = rootInActiveWindow
            ?: return JSONObject().put("package", JSONObject.NULL).put("nodes", JSONArray())
        val nodes = JSONArray()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && nodes.length() < 300 && visited < 3000) {
            val node = queue.removeFirst()
            visited++
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable) {
                val b = Rect()
                node.getBoundsInScreen(b)
                nodes.put(JSONObject().apply {
                    if (text.isNotEmpty()) put("text", text.take(200))
                    if (desc.isNotEmpty()) put("desc", desc.take(200))
                    put("class", node.className?.toString()?.substringAfterLast('.') ?: "")
                    put("bounds", JSONArray(listOf(b.left, b.top, b.right, b.bottom)))
                    put("clickable", node.isClickable)
                    put("editable", node.isEditable)
                    put("password", node.isPassword)
                    if (node.isFocused) put("focused", true)
                })
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return JSONObject()
            .put("package", root.packageName?.toString() ?: JSONObject.NULL)
            .put("nodes", nodes)
    }

    /** Cari node yang teks/deskripsinya mengandung [needle]; kembalikan pusatnya + teksnya. */
    fun findByText(needle: String): Triple<Int, Int, String>? {
        val root = rootInActiveWindow ?: return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        val n = needle.lowercase()
        while (queue.isNotEmpty() && visited < 3000) {
            val node = queue.removeFirst()
            visited++
            val text = (node.text?.toString() ?: "") + " " + (node.contentDescription?.toString() ?: "")
            if (text.lowercase().contains(n)) {
                val b = Rect()
                node.getBoundsInScreen(b)
                if (b.width() > 0 && b.height() > 0) {
                    return Triple(b.centerX(), b.centerY(), text.trim().take(120))
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    /** Teks node terkecil yang memuat titik (x,y), untuk cek aksi sensitif. */
    fun labelAt(x: Int, y: Int): String? {
        val root = rootInActiveWindow ?: return null
        var best: String? = null
        var bestArea = Long.MAX_VALUE
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 3000) {
            val node = queue.removeFirst()
            visited++
            val b = Rect()
            node.getBoundsInScreen(b)
            if (b.contains(x, y)) {
                val text = ((node.text?.toString() ?: "") + " " +
                    (node.contentDescription?.toString() ?: "")).trim()
                val area = b.width().toLong() * b.height()
                if (text.isNotEmpty() && area < bestArea) {
                    best = text.take(120)
                    bestArea = area
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return best
    }

    fun focusedNode(): AccessibilityNodeInfo? =
        rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

    fun gesture(points: List<Pair<Float, Float>>, durationMs: Long): Boolean {
        if (points.isEmpty()) return false
        val path = Path()
        path.moveTo(points[0].first, points[0].second)
        for (p in points.drop(1)) path.lineTo(p.first, p.second)
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(1, 5000))
        val latch = CountDownLatch(1)
        val ok = AtomicReference(false)
        val dispatched = dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) { ok.set(true); latch.countDown() }
                override fun onCancelled(g: GestureDescription?) { latch.countDown() }
            }, null
        )
        if (!dispatched) return false
        latch.await(durationMs + 3000, TimeUnit.MILLISECONDS)
        return ok.get()
    }

    fun global(action: String): Boolean {
        val code = when (action) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quicksettings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "lock" -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_LOCK_SCREEN else return false
            else -> return false
        }
        return performGlobalAction(code)
    }

    /** Screenshot aksesibilitas (API 30+). Di Android 10 mengembalikan null. */
    fun screenshotPng(maxWidth: Int = 720): ByteArray? {
        if (Build.VERSION.SDK_INT < 30) return null
        val latch = CountDownLatch(1)
        val result = AtomicReference<ByteArray?>(null)
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(r: ScreenshotResult) {
                    try {
                        val bmp = Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)
                        if (bmp != null) {
                            val scale = if (bmp.width > maxWidth) maxWidth.toFloat() / bmp.width else 1f
                            val out = if (scale < 1f)
                                Bitmap.createScaledBitmap(bmp, maxWidth, (bmp.height * scale).toInt(), true)
                            else bmp
                            val baos = ByteArrayOutputStream()
                            out.compress(Bitmap.CompressFormat.PNG, 90, baos)
                            result.set(baos.toByteArray())
                        }
                    } catch (_: Exception) {
                    } finally {
                        try { r.hardwareBuffer.close() } catch (_: Exception) {}
                        latch.countDown()
                    }
                }
                override fun onFailure(errorCode: Int) { latch.countDown() }
            })
        latch.await(10, TimeUnit.SECONDS)
        return result.get()
    }
}
