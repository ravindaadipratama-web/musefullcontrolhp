package id.ravinda.musefullcontrolhp

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Iklan Adsterra musefullcontrolhp — satu tempat konfigurasi.
 *
 * Kebijakan slot ini (sengaja ketat) — iklan hanya dua tempat:
 * - Banner kotak 320x50 di bawah layar utama aplikasi ini, dan satu
 *   iklan layar penuh (Social Bar, subformat Interstitial) yang tampil
 *   sekali sebelum tugas yang dimulai dari UI jalan. Setelah iklan itu
 *   ditutup tugas langsung jalan dan tidak ada iklan lagi selama tugas.
 *   Tidak ada iklan di tempat lain, tidak ada overlay di atas aplikasi
 *   lain, tidak ada popunder, banner disembunyikan saat agent sedang
 *   mengontrol layar, dan STOP darurat tidak pernah tertutup iklan.
 * - WebView iklan terisolasi: JavaScript hanya untuk slot ini, tanpa akses
 *   file, tanpa bridge JavaScript ke aplikasi, tanpa data layar/tugas/log.
 *   Klik iklan selalu dibuka di browser eksternal, bukan di dalam aplikasi.
 * - Iklan untuk semua pengguna, tidak ada tingkatan berbayar. Iklan dewasa
 *   dimatikan di dashboard Adsterra pemilik; dashboard tidak menyediakan
 *   filter kategori lain, jadi kategori iklan lain bisa saja tampil.
 * - Matikan total: ubah [ENABLED] menjadi false lalu build ulang.
 */
object AdsConfig {
    /** Saklar utama iklan. false = tidak ada slot iklan sama sekali. */
    const val ENABLED: Boolean = true

    /** Key placement banner Adsterra milik pemilik aplikasi. */
    const val BANNER_KEY: String = "44d577ca3bc3dff41177831897e9f2c1"

    /** Script banner Adsterra (invoke.js placement di atas). */
    const val BANNER_SCRIPT_URL: String =
        "https://bellnewyork.org/22/44d577ca3bc3dff41177831897e9f2c1"

    /** Saklar iklan layar penuh sebelum tugas dari UI. */
    const val INTERSTITIAL_ENABLED: Boolean = true

    /** Script Social Bar Adsterra (subformat Interstitial layar penuh). */
    const val SOCIALBAR_SCRIPT_URL: String =
        "https://bellnewyork.org/14/a463fa91cb559e51911e8a57776e2c94"

    /** Detik hitung mundur sebelum tombol tutup iklan layar penuh aktif. */
    const val INTERSTITIAL_COUNTDOWN_SECONDS: Int = 5

    /** Label yang selalu ditampilkan agar keberadaan iklan terus terang. */
    const val LABEL: String = "Iklan"
}

object Ads {
    /**
     * Slot banner bawah layar utama: label "Iklan" dan banner Adsterra
     * 320x50 di WebView terisolasi.
     * Mengembalikan null bila iklan dimatikan total di [AdsConfig].
     */
    fun bannerView(ctx: Context): LinearLayout? {
        if (!AdsConfig.ENABLED) return null
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        // WebView bisa melempar Error (bukan Exception) di sebagian perangkat
        // Android lama bila provider WebView bermasalah/nonaktif. Iklan tidak
        // boleh menjatuhkan aplikasi: bila WebView gagal dibuat, slot tetap
        // tampil berlabel tanpa banner.
        val web: WebView? = try {
            WebView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(320), dp(50)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            // Banner 320x50 diskalakan 80% agar slot bawah ramping (40dp).
            pivotX = 0f
            pivotY = 0f
            scaleX = 0.8f
            scaleY = 0.8f
            setBackgroundColor(Color.TRANSPARENT)
            isHorizontalScrollBarEnabled = false
            isVerticalScrollBarEnabled = false
            settings.apply {
                javaScriptEnabled = true // hanya untuk slot iklan ini
                domStorageEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false
                loadsImagesAutomatically = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
            }
            // Tanpa addJavascriptInterface: tidak ada bridge ke aplikasi.
            // Navigasi apa pun (klik iklan) dibuka di browser eksternal.
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?, request: WebResourceRequest?
                ): Boolean {
                    val url = request?.url?.toString() ?: return true
                    openExternal(ctx, url)
                    return true
                }

                @Deprecated("dipakai WebView lama")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    if (!url.isNullOrBlank()) openExternal(ctx, url)
                    return true
                }
            }
            loadDataWithBaseURL(
                "https://bellnewyork.org/",
                bannerHtml(),
                "text/html",
                "UTF-8",
                null
            )
            }
        } catch (_: Throwable) {
            null
        }

        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#26262E"))
            setPadding(dp(4), dp(2), dp(4), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            )
            // Placeholder selalu ada di belakang WebView: slot iklan tetap
            // ketahuan walau banner gagal dimuat / belum ada isian iklan.
            // Slot ramping 256x40dp; banner 320x50 diskalakan 80% di dalamnya.
            addView(FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(256), dp(40)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                clipChildren = true
                addView(TextView(ctx).apply {
                    text = if (web != null) "Iklan — memuat banner…" else "Iklan — banner tidak bisa dimuat di perangkat ini"
                    textSize = 10f
                    setTextColor(Color.parseColor("#9A9AA5"))
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                })
                if (web != null) addView(web)
                addView(TextView(ctx).apply {
                    text = AdsConfig.LABEL
                    textSize = 8f
                    setTextColor(Color.parseColor("#C9C9D1"))
                    setBackgroundColor(Color.parseColor("#66000000"))
                    setPadding(dp(3), 0, dp(3), 0)
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP or Gravity.START
                    )
                })
            })
        }
    }

    /**
     * Iklan layar penuh sekali sebelum tugas yang dimulai dari UI.
     * [onClosed] dipanggil tepat sekali setelah iklan ditutup; tugas yang
     * diminta pengguna jalan dari situ. Bila iklan dimatikan, [onClosed]
     * langsung dipanggil. Bila iklan gagal dimuat/offline/WebView bermasalah,
     * dialog tetap tampil dengan placeholder dan tombol tutup tetap aktif
     * setelah hitung mundur, jadi pengguna tidak terkunci.
     */
    fun showBeforeTask(activity: Activity, onClosed: () -> Unit) {
        if (!AdsConfig.ENABLED || !AdsConfig.INTERSTITIAL_ENABLED ||
            activity.isFinishing || activity.isDestroyed
        ) {
            onClosed()
            return
        }
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        var finished = false
        val handler = Handler(Looper.getMainLooper())

        val web: WebView? = try {
            WebView(activity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.TRANSPARENT)
                settings.apply {
                    javaScriptEnabled = true // hanya untuk slot iklan ini
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    allowFileAccessFromFileURLs = false
                    allowUniversalAccessFromFileURLs = false
                    loadsImagesAutomatically = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    setSupportMultipleWindows(false)
                    javaScriptCanOpenWindowsAutomatically = false
                }
                // Tanpa addJavascriptInterface: tidak ada bridge ke aplikasi.
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?, request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString() ?: return true
                        openExternal(activity, url)
                        return true
                    }

                    @Deprecated("dipakai WebView lama")
                    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                        if (!url.isNullOrBlank()) openExternal(activity, url)
                        return true
                    }
                }
                loadDataWithBaseURL(
                    "https://bellnewyork.org/",
                    socialBarHtml(),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        } catch (_: Throwable) {
            null
        }

        val dialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val closeButton = Button(activity).apply {
            isEnabled = false
            text = "Tutup iklan (${AdsConfig.INTERSTITIAL_COUNTDOWN_SECONDS})"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        fun finish() {
            if (finished) return
            finished = true
            handler.removeCallbacksAndMessages(null)
            try { dialog.dismiss() } catch (_: Throwable) {}
            destroy(web)
            onClosed()
        }
        closeButton.setOnClickListener { finish() }

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101014"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(TextView(activity).apply {
                text = AdsConfig.LABEL
                textSize = 12f
                setTextColor(Color.parseColor("#9A9AA5"))
                gravity = Gravity.CENTER
            })
            addView(TextView(activity).apply {
                text = "Tugas jalan setelah iklan ditutup. " +
                    "Selama tugas berjalan tidak ada iklan lagi."
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(8))
            })
            addView(FrameLayout(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
                addView(TextView(activity).apply {
                    text = if (web != null) "Iklan — memuat…"
                    else "Iklan tidak bisa dimuat di perangkat ini. " +
                        "Tugas tetap bisa jalan setelah hitung mundur."
                    textSize = 13f
                    setTextColor(Color.parseColor("#9A9AA5"))
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                })
                if (web != null) addView(web)
            })
            addView(closeButton)
        }
        dialog.setContentView(root)
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        try {
            dialog.show()
        } catch (_: Throwable) {
            // Dialog gagal tampil: jangan kunci tugas pengguna.
            destroy(web)
            if (!finished) {
                finished = true
                onClosed()
            }
            return
        }
        var remaining = AdsConfig.INTERSTITIAL_COUNTDOWN_SECONDS
        fun tick() {
            if (finished) return
            if (remaining <= 0) {
                closeButton.isEnabled = true
                closeButton.text = "Tutup iklan — jalankan tugas"
                return
            }
            closeButton.text = "Tutup iklan ($remaining)"
            remaining--
            handler.postDelayed({ tick() }, 1000L)
        }
        tick()
    }

    /** HTML kecil berisi kode Social Bar Adsterra dari dashboard pemilik. */
    private fun socialBarHtml(): String = """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1, user-scalable=no">
        <style>html,body{margin:0;padding:0;background:transparent}</style>
        </head><body>
        <script data-cfasync="false" src="${AdsConfig.SOCIALBAR_SCRIPT_URL}"></script>
        </body></html>
    """.trimIndent()

    /** HTML kecil berisi kode banner Adsterra 320x50 dari dashboard pemilik. */
    private fun bannerHtml(): String = """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8">
        <meta name="viewport" content="width=320, initial-scale=1, user-scalable=no">
        <style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}</style>
        </head><body>
        <script type="text/javascript">
          atOptions = {
            'key' : '${AdsConfig.BANNER_KEY}',
            'format' : 'iframe',
            'height' : 50,
            'width' : 320,
            'params' : {}
          };
        </script>
        <script type="text/javascript" src="${AdsConfig.BANNER_SCRIPT_URL}"></script>
        </body></html>
    """.trimIndent()

    private fun openExternal(ctx: Context, url: String) {
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Throwable) {
            // Tidak ada browser: abaikan, jangan crash karena iklan.
        }
    }

    /** Dipanggil saat view iklan dilepas agar WebView tidak bocor. */
    fun destroy(view: View?) {
        fun walk(v: View) {
            if (v is WebView) try {
                v.stopLoading(); v.loadUrl("about:blank"); v.destroy()
            } catch (_: Throwable) {}
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        if (view != null) walk(view)
    }
}
