package com.psiphon3.azadi

import java.util.Locale

/**
 * Identifies Iranian domains and user-configured bypass domains whose DNS queries should resolve
 * directly via local/Iranian DNS (outside the VPN tunnel) and stay on IPv4 when Bypass Iran is ON.
 *
 * Resolving `.ir` and Iranian services through a foreign Psiphon exit often fails (banks and
 * Iranian authoritative DNS servers geo-block non-Iranian IPs) or returns foreign CDN edge IPs
 * that miss Iran's IPv4 excluded routes.
 */
object IranBypassDomains {
    /** Major non-`.ir` domains hosted/operated for Iranian users. */
    val nonIrIranianDomains: Set<String> = setOf(
        // E-commerce, marketplaces & delivery
        "digikala.com",
        "digistyle.com",
        "fidibo.com",
        "okala.com",
        "basalam.com",
        "torob.com",
        "sheypoor.com",
        "alopeyk.com",
        "snapp.market",
        "snapp.doctor",
        "snapp.cab",
        "snapp.express",
        "snapp.trip",
        "snappfood.com",
        "snapptrip.com",
        "jabama.com",
        "mrbilit.com",
        "flightio.com",
        "timcheh.com",
        "esam.ir",
        "banimode.com",
        "khanoumi.com",
        "kalatik.com",
        "mobit.ir",
        "meghdadit.com",

        // Media, streaming, sports & news
        "aparat.com",
        "filimo.com",
        "telewebion.com",
        "varzesh3.com",
        "tarafdari.com",
        "tasnimnews.com",
        "mehrnews.com",
        "asriran.com",
        "entekhab.ir",
        "digiato.com",
        "downloadha.com",
        "yasdl.com",
        "sarzamindownload.com",
        "virgool.io",
        "namasha.com",
        "tamasha.com",
        "anten.ir",

        // Banking, payment gateways & fintech
        "zarinpal.com",
        "blubank.com",
        "behpardakht.com",
        "sb24.com",
        "mydigipay.com",
        "asanpardakht.com",
        "nextpay.org",
        "vandar.io",
        "ramzinex.com",
        "exir.io",
        "tabdeal.org",
        "ompfinex.com",
        "aban.io",
        "abantether.com",
        "bankino.digital",
        "abplus.ir",

        // Iranian apps, maps, cloud, jobs & education
        "bale.ai",
        "eitaa.com",
        "gap.im",
        "igap.net",
        "neshan.org",
        "arvancloud.com",
        "abrnoc.com",
        "parspack.com",
        "iran.host",
        "karboom.io",
        "quera.org",
        "maktabkhooneh.org",
        "faradars.org",
        "toplearn.com",
        "ghasedak.me",
        "kavenegar.com",
        "raychat.io",
        "goftino.com",
        "sibapp.com",
        "sibche.com",
        "anardoni.com",
        "pishkhan24.com",
        "bimebazar.com",
        "bimeh.com",
        "azki.com"
    )

    /** Global/foreign domains that must ALWAYS resolve inside the VPN tunnel. */
    private val neverBypassSuffixes: Set<String> = setOf(
        "google.com",
        "googleapis.com",
        "gstatic.com",
        "youtube.com",
        "youtu.be",
        "googlevideo.com",
        "instagram.com",
        "cdninstagram.com",
        "facebook.com",
        "fbcdn.net",
        "twitter.com",
        "x.com",
        "twimg.com",
        "tiktok.com",
        "telegram.org",
        "t.me",
        "whatsapp.com",
        "whatsapp.net",
        "signal.org",
        "apple.com",
        "icloud.com",
        "github.com",
        "psiphon3.com",
        "s3.amazonaws.com"
    )

    fun shouldBypassDns(
        rawDomain: String,
        bypassIranIPsEnabled: Boolean,
        customBypassDomainsBlob: String = ""
    ): Boolean {
        if (!bypassIranIPsEnabled) return false

        val domain = normalize(rawDomain)
        if (domain.isEmpty()) return false

        if (matchesAnySuffix(domain, neverBypassSuffixes)) {
            return false
        }

        // 1. All `.ir` domains (banks, gov, Shaparak, Snapp, Divar, Irancell, MCI, etc.)
        if (domain == "ir" || domain.endsWith(".ir")) {
            return true
        }

        // 2. Curated major non-`.ir` Iranian domains (exact or subdomain)
        if (matchesAnySuffix(domain, nonIrIranianDomains)) {
            return true
        }

        // 3. User-configured custom bypass domains (exact or subdomain)
        if (customBypassDomainsBlob.isNotBlank()) {
            val custom = parsedCustomBypassDomains(customBypassDomainsBlob)
            if (custom.isNotEmpty() && matchesAnySuffix(domain, custom)) {
                return true
            }
        }

        return false
    }

    fun parsedCustomBypassDomains(blob: String): Set<String> {
        val out = HashSet<String>()
        for (token in BypassRoutes.tokenize(blob)) {
            val norm = normalize(token)
            if (norm.isNotEmpty() && !norm.contains('/') && norm.contains('.') && BypassRoutes.parse(norm) == null) {
                out.add(norm)
            }
        }
        return out
    }

    private fun normalize(raw: String): String {
        var s = raw.trim().lowercase(Locale.US)
        if (s.startsWith("https://")) s = s.substring(8)
        else if (s.startsWith("http://")) s = s.substring(7)
        val slash = s.indexOf('/')
        if (slash >= 0) s = s.substring(0, slash)
        val colon = s.indexOf(':')
        if (colon >= 0) s = s.substring(0, colon)
        if (s.startsWith("*.")) s = s.substring(2)
        while (s.startsWith(".")) s = s.substring(1)
        while (s.endsWith(".")) s = s.substring(0, s.length - 1)
        return s
    }

    private fun matchesAnySuffix(domain: String, set: Set<String>): Boolean {
        var start = 0
        while (start < domain.length) {
            val sub = if (start == 0) domain else domain.substring(start)
            if (set.contains(sub)) return true
            val dot = domain.indexOf('.', start)
            if (dot < 0) break
            start = dot + 1
        }
        return false
    }
}
