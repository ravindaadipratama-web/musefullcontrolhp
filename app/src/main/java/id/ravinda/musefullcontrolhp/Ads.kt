package id.ravinda.musefullcontrolhp

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Slot iklan musefullcontrolhp — satu tempat konfigurasi.
 *
 * Kebijakan slot ini (sengaja ketat):
 * - Hanya banner di layar utama aplikasi ini. Tidak ada overlay di atas
 *   aplikasi lain, tidak ada popunder/interstitial, tidak tampil mengganggu
 *   saat agent sedang mengontrol layar.
 * - Tidak ada data layar, isi tugas, atau log agent yang dikirim ke jaringan iklan.
 * - Tanpa SDK iklan berat: aplikasi tetap ringan di Galaxy J6+. Untuk iklan
 *   sungguhan, pasang SDK jaringan pilihanmu (mis. AdMob) menggantikan
 *   placeholder di [bannerView] dan isi [AD_UNIT_ID] dengan ID milikmu.
 * - Matikan total: ubah [ENABLED] menjadi false lalu build ulang.
 */
object AdsConfig {
    /** Saklar utama iklan. false = tidak ada slot iklan sama sekali. */
    const val ENABLED: Boolean = true

    /** ID unit iklan milik pemilik aplikasi. Ganti dengan ID aslimu. */
    const val AD_UNIT_ID: String = "ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX"

    /** Label yang selalu ditampilkan agar keberadaan iklan terus terang. */
    const val LABEL: String = "Iklan"
}

object Ads {
    /** Banner placeholder berlabel jelas. Ganti isi fungsi ini dengan SDK pilihanmu. */
    fun bannerView(ctx: Context): LinearLayout? {
        if (!AdsConfig.ENABLED) return null
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#26262E"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64)
            ).apply { topMargin = dp(16) }
            addView(TextView(ctx).apply {
                text = AdsConfig.LABEL
                textSize = 10f
                setTextColor(Color.parseColor("#9A9AA5"))
                gravity = Gravity.CENTER
            })
            addView(TextView(ctx).apply {
                text = "Ruang iklan musefullcontrolhp"
                textSize = 13f
                setTextColor(Color.parseColor("#D8D8E0"))
                gravity = Gravity.CENTER
            })
        }
    }
}
