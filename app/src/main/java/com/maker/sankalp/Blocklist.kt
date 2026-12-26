package com.maker.sankalp

/**
 * Keyword matcher. Pure Kotlin (no Android classes) so it can be unit-tested anywhere.
 *
 * - CONTAINS: long, unambiguous terms. Matched inside any word (pornhub, xvideos2...).
 * - WORDS: short/ambiguous terms. Must be a whole word (so "essex" or "chutney" are safe).
 * - PHRASES: multi-word terms, whole-word match.
 * Text is normalised: lowercase, punctuation split, leetspeak (p0rn, s3x),
 * spaced letters (p o r n), repeated letters (pooorn) are all handled.
 */
object Blocklist {

    // Well-known adult-industry names. Phrases match as whole words ("mia khalifa", "mia_khalifa"),
    // handles match inside one token ("miakhalifa", "@miakhalifa", "miakhalifa.com").
    private val NAME_PHRASES = listOf(
        "mia khalifa", "sunny leone", "johnny sins", "riley reid", "lana rhoades", "eva elfie",
        "angela white", "mia malkova", "abella danger", "dani daniels", "kendra lust", "sasha grey",
        "asa akira", "adriana chechik", "elsa jean", "brandi love", "nicole aniston", "kira noir",
        "violet myers", "lexi luna", "gianna dior", "emily willis", "madison ivy", "alexis texas",
        "jenna jameson", "tori black", "stella cox", "lisa ann", "jordi el nino polla"
    )

    private val NAME_HANDLES = listOf(
        "miakhalifa", "sunnyleone", "johnnysins", "rileyreid", "lanarhoades", "evaelfie",
        "miamalkova", "abelladanger", "danidaniels", "kendralust", "sashagrey", "asaakira",
        "adrianachechik", "brandilove", "nicoleaniston", "kiranoir", "jennajameson"
    )

    private val CONTAINS = listOf(
        "porn", "xvideo", "xnxx", "xhamster", "redtube", "brazzers", "hentai", "onlyfans",
        "bangbros", "chaturbate", "stripchat", "spankbang", "livejasmin", "fapello", "rule34",
        "motherless", "eporner", "tnaflix", "thumbzilla", "xxnx", "xxxvideo", "xxxmovie",
        "sexvideo", "sexmovie", "sexstor", "sexchat", "sexcam", "sextape", "sexscene",
        "indiansex", "desisex", "hindisex", "chudai", "chudayi", "antarvasna", "kamukta",
        "mastram", "savitabhabhi", "camgirl", "nudepic", "nudephoto", "nudevideo",
        "blowjob", "handjob", "cumshot", "creampie", "gangbang", "bukkake", "camsex", "freeporn"
    ) + NAME_HANDLES

    private val WORDS = hashSetOf(
        "sex", "sexy", "sexi", "sexx", "nude", "nudes", "naked", "nsfw", "xxx", "milf",
        "boob", "boobs", "tits", "titties", "pussy", "anal", "orgasm", "horny", "cum",
        "erotic", "erotica", "bdsm", "fetish", "stripper", "striptease", "slut", "whore",
        "masturbate", "masturbation", "fap", "fapping", "jerkoff", "camgirls",
        "mms", "nangi", "nanga", "nangee", "chut", "lund", "lauda", "gaand", "randi"
    )

    private val PHRASES = listOf(
        "blue film", "blue films", "adult video", "adult videos", "adult movie", "adult movies",
        "adult film", "adult site", "adult content", "hot video", "hot videos", "hot girl",
        "hot girls", "hot aunty", "hot bhabhi", "desi bhabhi", "desi aunty", "bold scene",
        "bold scenes", "bold video", "bold videos", "live cam", "live cams",
        "bf video", "bf videos", "bf film"
    ) + NAME_PHRASES

    private val LEET = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '@' to 'a', '$' to 's'
    )

    fun builtInCount(): Int = CONTAINS.size + WORDS.size + PHRASES.size

    /** Normalised form used for storing custom keywords. */
    fun normalize(raw: String): String =
        tokens(raw).joinToString(" ") { if (it.any { c -> c.isLetter() }) leet(it) else it }

    fun isBlocked(
        text: String,
        custom: List<String>,
        sites: List<String> = emptyList(),
        extra: List<String> = emptyList()
    ): Boolean = hit(text, custom, sites, extra) != null

    /** "https://www.Reddit.com/r/x?y" -> "reddit.com". Empty string if it is not a hostname. */
    fun normalizeSite(raw: String): String {
        var s = raw.trim().lowercase()
        s = s.removePrefix("https://").removePrefix("http://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        s = s.removePrefix("www.").trim('.')
        if (!s.contains('.')) return ""
        if (!s.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return ""
        return s
    }

    /** Returns the matched term, or null. */
    fun hit(
        text: String,
        custom: List<String>,
        sites: List<String> = emptyList(),
        extra: List<String> = emptyList()
    ): String? {
        // typed URLs / domains: "bongacams.com", "https://reddit.com/r/x"
        for (piece in text.split(' ', '\n', '\t')) {
            if (!piece.contains('.')) continue
            val host = normalizeSite(piece)
            if (host.isEmpty()) continue
            val d = hitDomain(host, custom, sites)
            if (d != null) return d
        }
        val toks = tokens(text)
        if (toks.isEmpty()) return null
        val vs = toks.map { variants(it) }

        for (group in vs) for (v in group) {
            for (k in CONTAINS) if (v.contains(k)) return k
            if (v in WORDS) return v
            if (extra.isNotEmpty() && extra.contains(v)) return v
        }

        val joined = " " + toks.joinToString(" ") + " "
        for (p in PHRASES) if (joined.contains(" $p ")) return p
        for (x in extra) if (x.contains(' ') && joined.contains(" $x ")) return x

        for (c in custom) {
            if (c.isEmpty()) continue
            if (c.contains(' ')) {
                if (joined.contains(" $c ")) return c
            } else {
                for (group in vs) for (v in group) {
                    val ok = if (c.length >= 4) v.contains(c) else v == c
                    if (ok) return c
                }
            }
        }
        return null
    }


    private val DOMAINS = listOf(
        "bongacams.com", "cam4.com", "myfreecams.com", "erome.com", "thothub.to", "javhd.com",
        "eroprofile.com", "luscious.net", "gelbooru.com", "danbooru.donmai.us", "e621.net",
        "sex.com", "literotica.com", "nhentai.net", "e-hentai.org", "desikahani.net", "kamababa.com",
        "tube8.com", "beeg.com", "tnaflix.com", "txxx.com", "hclips.com", "fapello.com"
    )

    /**
     * DNS-level check for a hostname. Stricter-safe than hit(): only long unambiguous terms,
     * known domains and the user's custom single-word keywords (4+ letters), no short words.
     */
    fun hitDomain(host: String, custom: List<String>, sites: List<String> = emptyList()): String? {
        val h = host.lowercase().trimEnd('.')
        if (h.isEmpty()) return null
        for (d in sites) if (h == d || h.endsWith(".$d")) return d
        for (d in DOMAINS) if (h == d || h.endsWith(".$d")) return d
        val toks = tokens(h)
        for (t in toks) for (v in variants(t)) {
            for (k in CONTAINS) if (v.contains(k)) return k
        }
        for (c in custom) {
            if (c.contains(' ') || c.length < 4) continue
            for (t in toks) for (v in variants(t)) if (v.contains(c)) return c
        }
        return null
    }

    fun tokens(text: String): List<String> {
        val raw = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in text.lowercase()) {
            if (ch.isLetterOrDigit() || ch == '@' || ch == '$') {
                sb.append(ch)
            } else if (sb.isNotEmpty()) {
                raw.add(sb.toString())
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) raw.add(sb.toString())

        // "p o r n" -> "porn": merge runs of single letters
        val out = ArrayList<String>()
        val run = StringBuilder()
        for (t in raw) {
            if (t.length == 1 && t[0].isLetter()) {
                run.append(t)
            } else {
                if (run.isNotEmpty()) {
                    out.add(run.toString())
                    run.setLength(0)
                }
                out.add(t)
            }
        }
        if (run.isNotEmpty()) out.add(run.toString())
        return out
    }

    private fun variants(t: String): List<String> {
        val base = ArrayList<String>(2)
        base.add(t)
        if (t.any { it.isLetter() } && t.any { LEET.containsKey(it) }) base.add(leet(t))
        val out = LinkedHashSet<String>()
        for (b in base) {
            out.add(b)
            out.add(squeeze(b, 2))
            out.add(squeeze(b, 1))
            val d = b.trimEnd { it.isDigit() }
            if (d.isNotEmpty()) out.add(d)
        }
        return out.toList()
    }

    private fun leet(s: String): String {
        val sb = StringBuilder()
        for (ch in s) sb.append(LEET[ch] ?: ch)
        return sb.toString()
    }

    /** Runs of 3+ identical chars are cut down to `keep` chars (pooorn -> porn). */
    private fun squeeze(s: String, keep: Int): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            var j = i
            while (j < s.length && s[j] == s[i]) j++
            val len = j - i
            val n = if (len >= 3) keep else len
            for (x in 0 until n) sb.append(s[i])
            i = j
        }
        return sb.toString()
    }
}
