package id.ravinda.musefullcontrolhp

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Iklan Adsterra musefullcontrolhp — satu tempat konfigurasi.
 *
 * Kebijakan slot ini (sengaja ketat):
 * - Hanya banner 320x50 di layar utama aplikasi ini + satu tombol pendukung
 *   berlabel iklan yang membuka Smartlink di browser eksternal. Tidak ada
 *   overlay di atas aplikasi lain, tidak ada popunder/interstitial, banner
 *   disembunyikan saat agent sedang mengontrol layar.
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

    /** URL Smartlink Adsterra untuk tombol pendukung berlabel iklan. */
    const val SMARTLINK_URL: String =
        "https://ardance.org/4/d7604d41b7903b4e924c8776f2a4b872"

    /** Label yang selalu ditampilkan agar keberadaan iklan terus terang. */
    const val LABEL: String = "Iklan"
}

object Ads {
    /**
     * Slot iklan layar utama: label "Iklan", banner Adsterra 320x50 di
     * WebView terisolasi, dan tombol pendukung berlabel iklan.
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
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
            addView(TextView(ctx).apply {
                text = AdsConfig.LABEL
                textSize = 10f
                setTextColor(Color.parseColor("#9A9AA5"))
                gravity = Gravity.CENTER
            })
            if (web != null) addView(web) else addView(TextView(ctx).apply {
                text = "(banner tidak bisa dimuat di perangkat ini)"
                textSize = 11f
                setTextColor(Color.parseColor("#9A9AA5"))
                gravity = Gravity.CENTER
            })
            addView(Button(ctx).apply {
                text = "Dukung pengembang (iklan)"
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
                setOnClickListener { openExternal(ctx, AdsConfig.SMARTLINK_URL) }
            })
            addView(TextView(ctx).apply {
                text = "Iklan Adsterra untuk semua pengguna. Jangan klik iklan " +
                    "sendiri berulang-ulang."
                textSize = 11f
                setTextColor(Color.parseColor("#9A9AA5"))
                gravity = Gravity.CENTER
            })
        }
    }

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
        val root = view as? LinearLayout ?: return
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child is WebView) try {
                child.stopLoading()
                child.loadUrl("about:blank")
                child.destroy()
            } catch (_: Throwable) {}
        }
    }
}
