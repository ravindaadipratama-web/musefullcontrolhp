package id.ravinda.musefullcontrolhp

import android.content.Context

/**
 * Aturan pengaman. Prinsip: allowlist (hanya aplikasi yang diizinkan pengguna
 * yang boleh dioperasikan), blokir permanen aplikasi keuangan dan keyguard,
 * field password/PIN/OTP tidak pernah disentuh.
 */
object Guard {

    /** Package keuangan Indonesia yang diblokir permanen, di atas allowlist. */
    val FINANCE_PACKAGES = setOf(
        "com.bca", "com.bca.mybca.omni.android", "id.co.bca.blu", "com.blu",
        "id.co.bri.brimo", "com.bri",
        "com.bankmandiri.mandirionline", "com.bmri.livin", "id.co.bankmandiri.livin",
        "id.co.bni.mbanking", "com.bni",
        "com.btpn.jenius", "id.co.btpn.mobilebanking",
        "com.telkomsel.tcash", "id.co.linkaja",
        "ovo.id", "id.dana", "com.gojek.gopay", "com.gojek.app",
        "com.shopeepay.id", "com.shopee.id",
        "com.bnc.neo", "id.co.neobank", "com.seabank.id",
        "com.cimbniaga.mobile.android", "com.ocbc.nisp",
        "id.co.danamon.mobile", "com.danamon",
        "com.permatabank.mobile", "id.co.permatabank.mobile",
        "com.bsi.mobile", "id.co.bankbsi.mobilebanking",
        "id.co.jago", "com.jago",
        "com.allo.bank", "id.co.allobank",
        "com.flip", "id.flip",
        "com.linkaja", "com.ovo", "id.ovo",
        "com.paypal.android.p2pmobile",
        "com.binance.dev", "id.co.indodax", "com.tokocrypto"
    )

    private val FINANCE_HINTS = listOf(
        "bank", "mbanking", "brimo", "livin", "jenius", "linkaja",
        "gopay", "shopeepay", "seabank", "neobank", "wallet"
    )

    /** Aplikasi sistem dasar yang boleh untuk navigasi tanpa allowlist. */
    private val SYSTEM_OK_PREFIXES = listOf(
        "com.android.systemui",
        "com.sec.android.app.launcher",
        "com.android.launcher",
        "com.google.android.apps.nexuslauncher"
    )

    fun isFinance(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        val p = pkg.lowercase()
        if (p in FINANCE_PACKAGES) return true
        return FINANCE_HINTS.any { p.contains(it) }
    }

    fun isKeyguard(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        val p = pkg.lowercase()
        return p.contains("keyguard") || p == "com.android.systemui" && Session.locked
    }

    /** Boleh dioperasikan? Keuangan/keyguard tidak pernah; pihak ketiga harus allowlist. */
    fun mayOperate(ctx: Context, pkg: String?): String? {
        if (pkg.isNullOrBlank()) return "package tidak diketahui"
        if (pkg == ctx.packageName) return "aplikasi musefullcontrolhp sendiri tidak dioperasikan jarak jauh"
        if (isFinance(pkg)) return "aplikasi keuangan diblokir permanen: $pkg"
        if (pkg.lowercase().contains("keyguard")) return "layar kunci diblokir"
        if (SYSTEM_OK_PREFIXES.any { pkg.startsWith(it) }) return null
        if (pkg in Store.allowlist(ctx)) return null
        return "aplikasi belum ada di allowlist: $pkg (pengguna harus menambahkannya di aplikasi musefullcontrolhp)"
    }

    val SENSITIVE_KEYWORDS = listOf(
        "kirim", "bayar", "hapus", "transfer", "tarik", "beli", "checkout",
        "send", "pay", "delete", "remove", "buy", "confirm payment", "place order"
    )

    fun looksSensitive(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val t = text.lowercase()
        return SENSITIVE_KEYWORDS.any { t.contains(it) }
    }

    /** Deny-list shell: kredensial, data privat aplikasi lain, perintah destruktif. */
    private val SHELL_DENY = listOf(
        Regex("""(?i)/data/data/"""),
        Regex("""(?i)/data/user/"""),
        Regex("""(?i)keystore|keychain|password|passwd|credential|token|secret"""),
        Regex("""(?i)\brm\s+(-[a-z]*r[a-z]*f|-[a-z]*f[a-z]*r)\b"""),
        Regex("""(?i)\bmkfs\b|\bdd\s+if=|\bformat\b"""),
        Regex("""(?i)\bsetprop\b|\bsettings\s+put\s+secure\b"""),
        Regex("""(?i)content\s+(query|read).*(sms|contacts|call_log)"""),
        Regex("""(?i)dumpsys\s+(account|notification)"""),
        Regex("""(?i)\bpm\s+(clear|uninstall)\b"""),
        Regex("""(?i)\breboot\b|\bshutdown\b""")
    )

    fun shellDenyReason(cmd: String): String? {
        if (cmd.length > 2048) return "perintah terlalu panjang (maks 2048 karakter)"
        for (re in SHELL_DENY) {
            if (re.containsMatchIn(cmd)) return "perintah ditolak deny-list: ${re.pattern}"
        }
        return null
    }
}
