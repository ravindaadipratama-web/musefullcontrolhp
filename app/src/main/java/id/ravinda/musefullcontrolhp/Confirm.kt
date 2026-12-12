package id.ravinda.musefullcontrolhp

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Dialog konfirmasi di HP lewat jendela overlay. Dipakai untuk aksi sensitif,
 * perintah shell, dan perubahan allowlist. Timeout 60 detik = tolak.
 * Mengembalikan: "once", "session", atau "deny".
 */
object Confirm {

    fun ask(ctx: Context, title: String, body: String, allowSessionOption: Boolean): String {
        if (!Settings.canDrawOverlays(ctx)) return "deny"
        val latch = CountDownLatch(1)
        val answer = AtomicReference("deny")
        val handler = Handler(Looper.getMainLooper())
        handler.post {
            try {
                show(ctx, title, body, allowSessionOption) { result ->
                    answer.set(result)
                    latch.countDown()
                }
            } catch (_: Exception) {
                latch.countDown()
            }
        }
        latch.await(60, TimeUnit.SECONDS)
        return answer.get()
    }

    private fun show(
        ctx: Context, title: String, body: String,
        allowSessionOption: Boolean, done: (String) -> Unit
    ) {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1E1E24"))
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        root.addView(TextView(ctx).apply {
            text = title
            textSize = 18f
            setTextColor(Color.WHITE)
        })
        val scroll = ScrollView(ctx)
        scroll.addView(TextView(ctx).apply {
            text = body
            textSize = 14f
            setTextColor(Color.parseColor("#D8D8E0"))
            setPadding(0, dp(12), 0, dp(12))
        })
        root.addView(scroll, LinearLayout.LayoutParams(-1, dp(220)))

        val type = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            (ctx.resources.displayMetrics.widthPixels * 0.92).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.6f
        }

        var finished = false
        fun finish(result: String) {
            if (finished) return
            finished = true
            try { wm.removeView(root) } catch (_: Exception) {}
            done(result)
        }

        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(ctx).apply {
            text = "Tolak"
            setOnClickListener { finish("deny") }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (allowSessionOption) {
            row.addView(Button(ctx).apply {
                text = "Izinkan sesi ini"
                setOnClickListener { finish("session") }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        row.addView(Button(ctx).apply {
            text = "Izinkan sekali"
            setOnClickListener { finish("once") }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row)

        wm.addView(root, params)
        Handler(Looper.getMainLooper()).postDelayed({ finish("deny") }, 60_000)
    }
}
