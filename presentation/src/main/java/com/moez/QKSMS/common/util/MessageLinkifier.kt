/*
 * Copyright (C) 2026 RLSMS Contributors
 *
 * This file is part of RLSMS.
 *
 * RLSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * RLSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with RLSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.moez.QKSMS.common.util

import android.text.SpannableString
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.URLSpan
import android.text.util.Linkify
import android.widget.TextView
import java.util.Locale
import java.util.regex.Pattern

/**
 * Extracts and applies clickable links (web URLs, email addresses, and phone numbers) for message
 * bodies, avoiding Android's built-in Linkify word-boundary failures when URLs directly follow
 * CJK characters without spaces.
 */
object MessageLinkifier {

    data class WebUrlMatch(
        val start: Int,
        val end: Int,
        val url: String
    )

    private val SUPPORTED_SCHEMES = listOf("http://", "https://", "rtsp://", "ftp://")

    private const val PROTOCOL = "(?i:http|https|rtsp|ftp)://"

    private const val USER_INFO = "(?:[a-zA-Z0-9\\$\\-_\\.\\+!\\*'\\(\\),;\\?&=]|(?:%[a-fA-F0-9]{2})){1,64}" +
            "(?::(?:[a-zA-Z0-9\\$\\-_\\.\\+!\\*'\\(\\),;\\?&=]|(?:%[a-fA-F0-9]{2})){1,25})?@"

    private const val PORT_NUMBER = ":\\d{1,5}"

    private const val PATH_CHARS = "[a-zA-Z0-9\\-\\._~:/\\?#\\[\\]@!\\$&'\\(\\)\\*\\+,;=%]"

    private const val PATH_AND_QUERY = "[/\\?#]$PATH_CHARS*"

    private const val IPV4_OCTET = "(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)"
    private const val IP_ADDRESS = "$IPV4_OCTET\\.$IPV4_OCTET\\.$IPV4_OCTET\\.$IPV4_OCTET"

    private const val DOMAIN_LABEL = "[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?"
    private const val RELAXED_HOST = "(?:(?:$DOMAIN_LABEL\\.)+$DOMAIN_LABEL|localhost|$IP_ADDRESS|\\[[0-9a-fA-F:]+\\])"

    // Common IANA TLDs (matching Android's Patterns.IANA_TOP_LEVEL_DOMAINS plus modern promo/app TLDs)
    // so bare filenames like report.pdf or photo.jpg are not mistakenly turned into web links.
    private const val PUNYCODE_TLD = "xn\\-\\-[a-zA-Z0-9\\-]{0,58}[a-zA-Z0-9]"
    private const val KNOWN_TLD = "(?i:" +
            "(?:aaa|aarp|abb|abbott|abogado|academy|accenture|accountant|accountants|aco|active" +
            "|actor|ads|adult|aeg|aero|afl|agency|aig|airforce|airtel|allfinanz|alsace|amica|amsterdam" +
            "|android|apartments|app|apple|aquarelle|aramco|archi|army|arpa|art|arte|asia|associates" +
            "|attorney|auction|audio|auto|autos|axa|azure|a[cdefgilmoqrstuwxz])" +
            "|(?:band|bank|bar|barcelona|barclaycard|barclays|bargains|bauhaus|bayern|bbc|bbva" +
            "|bcn|beats|beer|bentley|berlin|best|bet|bharti|bible|bid|bike|bing|bingo|bio|biz|black" +
            "|blackfriday|blog|bloomberg|blue|bms|bmw|bnl|bnpparibas|boats|bom|bond|boo|boots|boutique" +
            "|bradesco|bridgestone|broadway|broker|brother|brussels|budapest|build|builders|business" +
            "|buzz|bzh|b[abdefghijmnorstvwyz])" +
            "|(?:cab|cafe|cal|camera|camp|cancerresearch|canon|capetown|capital|car|caravan|cards" +
            "|care|career|careers|cars|cartier|casa|cash|casino|cat|catering|cba|cbn|ceb|center|ceo" +
            "|cern|cfa|cfd|chanel|channel|chat|cheap|chloe|christmas|chrome|church|cipriani|cisco" +
            "|citic|city|cityeats|claims|cleaning|click|clinic|clothing|cloud|club|clubmed|coach" +
            "|codes|coffee|college|cologne|com|commbank|community|company|computer|comsec|condos" +
            "|construction|consulting|contractors|cooking|cool|coop|corsica|country|coupons|courses" +
            "|credit|creditcard|creditunion|cricket|crown|crs|cruises|csc|cuisinella|cymru|cyou|c[acdfghiklmnoruvwxyz])" +
            "|(?:dabur|dad|dance|date|dating|datsun|day|dclk|deals|degree|delivery|dell|delta" +
            "|democrat|dental|dentist|desi|design|dev|diamonds|diet|digital|direct|directory|discount" +
            "|dnp|docs|dog|doha|domains|doosan|download|drive|durban|dvag|d[ejkmoz])" +
            "|(?:earth|eat|edu|education|email|emerck|energy|engineer|engineering|enterprises" +
            "|epson|equipment|erni|esq|estate|eurovision|eus|events|everbank|exchange|expert|exposed" +
            "|express|e[cegrstu])" +
            "|(?:fage|fail|fairwinds|faith|family|fan|fans|farm|fashion|feedback|ferrero|film" +
            "|final|finance|financial|firmdale|fish|fishing|fit|fitness|flights|florist|flowers|flsmidth" +
            "|fly|foo|football|forex|forsale|forum|foundation|frl|frogans|fun|fund|furniture|futbol|fyi" +
            "|f[ijkmor])" +
            "|(?:gal|gallery|game|games|garden|gbiz|gdn|gea|gent|genting|ggee|gift|gifts|gives|giving" +
            "|glass|gle|global|globo|gmail|gmo|gmx|gold|goldpoint|golf|goo|goog|google|gop|gov|grainger" +
            "|graphics|gratis|green|gripe|group|gucci|guge|guide|guitars|guru|g[abdefghilmnpqrstuwy])" +
            "|(?:hamburg|hangout|haus|healthcare|help|here|hermes|hiphop|hitachi|hiv|hockey|holdings" +
            "|holiday|homedepot|homes|honda|horse|host|hosting|hoteles|hotmail|house|how|hsbc|hyundai" +
            "|h[kmnrtu])" +
            "|(?:ibm|icbc|ice|icu|ifm|iinet|immo|immobilien|industries|infiniti|info|ing|ink|institute" +
            "|insure|int|international|investments|ipiranga|irish|ist|istanbul|itau|iwc|i[delmnoqrst])" +
            "|(?:jaguar|java|jcb|jetzt|jewelry|jlc|jll|jobs|joburg|jprs|juegos|j[emop])" +
            "|(?:kaufen|kddi|kia|kim|kinder|kitchen|kiwi|koeln|komatsu|krd|kred|kyoto|k[eghimnprwyz])" +
            "|(?:lacaixa|lancaster|land|landrover|lasalle|lat|latrobe|law|lawyer|lds|lease|leclerc" +
            "|legal|lexus|lgbt|liaison|lidl|life|lifestyle|lighting|limited|limo|linde|link|live" +
            "|lixil|loan|loans|lol|london|lotte|lotto|love|ltd|ltda|lupin|luxe|luxury|l[abcikrstuvy])" +
            "|(?:madrid|maif|maison|man|management|mango|market|marketing|markets|marriott|mba" +
            "|media|meet|melbourne|meme|memorial|men|menu|meo|miami|microsoft|mil|mini|mma|mobi|moda" +
            "|moe|moi|mom|monash|money|montblanc|mormon|mortgage|moscow|motorcycles|mov|movie|movistar" +
            "|mtn|mtpc|mtr|museum|mutuelle|m[acdeghklmnopqrstuvwxyz])" +
            "|(?:nadex|nagoya|name|navy|nec|net|netbank|network|neustar|new|news|nexus|ngo|nhk" +
            "|nico|ninja|nissan|nokia|nra|nrw|ntt|nyc|n[acefgilopruz])" +
            "|(?:obi|office|okinawa|omega|one|ong|onl|online|ooo|oracle|orange|org|organic|osaka" +
            "|otsuka|ovh|om)" +
            "|(?:page|panerai|paris|partners|parts|party|pet|pharmacy|philips|photo|photography" +
            "|photos|physio|piaget|pics|pictet|pictures|ping|pink|pizza|place|play|playstation|plumbing" +
            "|plus|pohl|poker|porn|post|praxi|press|pro|prod|productions|prof|properties|property" +
            "|protection|pub|p[aefghklmnrstwy])" +
            "|(?:qpon|quebec|qa)" +
            "|(?:racing|realtor|realty|recipes|red|redstone|rehab|reise|reisen|reit|ren|rent|rentals" +
            "|repair|report|republican|rest|restaurant|review|reviews|rich|ricoh|rio|rip|rocher|rocks" +
            "|rodeo|rsvp|ruhr|run|rwe|ryukyu|r[eosuw])" +
            "|(?:saarland|sakura|sale|samsung|sandvik|sandvikcoromant|sanofi|sap|sapo|sarl|saxo" +
            "|sbs|sca|scb|schmidt|scholarships|school|schule|schwarz|science|scor|scot|seat|security" +
            "|seek|sener|services|seven|sew|sex|sexy|shiksha|shoes|shop|show|shriram|singles|site|ski" +
            "|sky|skype|sncf|soccer|social|software|sohu|solar|solutions|sony|soy|space|spiegel|spreadbetting" +
            "|srl|stada|starhub|statoil|stc|stcgroup|stockholm|store|studio|study|style|sucks|supplies" +
            "|supply|support|surf|surgery|suzuki|swatch|swiss|sydney|systems|s[abcdeghijklmnortuvxyz])" +
            "|(?:tab|taipei|tatamotors|tatar|tattoo|tax|taxi|team|tech|technology|tel|telefonica" +
            "|temasek|tennis|thd|theater|theatre|tickets|tienda|tips|tires|tirol|today|tokyo|tools" +
            "|top|toray|toshiba|tours|town|toyota|toys|trade|trading|training|travel|trust|tui|t[cdfghjklmnortvwz])" +
            "|(?:ubs|university|uno|uol|u[agksyz])" +
            "|(?:vacations|vana|vegas|ventures|versicherung|vet|viajes|video|villas|vin|vip|virgin" +
            "|vision|vista|vistaprint|viva|vlaanderen|vodka|vote|voting|voto|voyage|v[aceginu])" +
            "|(?:wales|walter|wang|watch|webcam|website|wed|wedding|weir|whoswho|wien|wiki|williamhill" +
            "|win|windows|wine|wme|work|works|world|wtc|wtf|w[fs])" +
            "|(?:xbox|xerox|xin|$PUNYCODE_TLD|xperia|xxx|xyz)" +
            "|(?:yachts|yamaxun|yandex|yodobashi|yoga|yokohama|youtube|y[et])" +
            "|(?:zara|zip|zone|zuerich|z[amw])" +
            ")"

    private const val STRICT_DOMAIN = "(?:(?:$DOMAIN_LABEL\\.)+$KNOWN_TLD|$IP_ADDRESS)"

    private const val WEB_URL_WITH_PROTOCOL = "(?<![a-zA-Z0-9_])" +
            "$PROTOCOL(?:$USER_INFO)?$RELAXED_HOST(?:$PORT_NUMBER)?(?:$PATH_AND_QUERY)?"

    private const val WEB_URL_WITHOUT_PROTOCOL = "(?<![a-zA-Z0-9@._:/\\-])" +
            "$STRICT_DOMAIN(?:$PORT_NUMBER)?(?:$PATH_AND_QUERY)?(?![a-zA-Z0-9_]|\\.[a-zA-Z0-9])"

    private val WEB_URL_PATTERN: Pattern = Pattern.compile(
        "(?:$WEB_URL_WITH_PROTOCOL|$WEB_URL_WITHOUT_PROTOCOL)"
    )

    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', '\'', '"')

    /**
     * Extracts web URLs from [text], properly handling URLs directly adjacent to CJK characters
     * and stripping trailing sentence punctuation while preserving balanced brackets.
     */
    fun extractWebUrls(text: CharSequence): List<WebUrlMatch> {
        if (text.isEmpty()) return emptyList()

        val matches = ArrayList<WebUrlMatch>()
        val matcher = WEB_URL_PATTERN.matcher(text)

        while (matcher.find()) {
            val start = matcher.start()
            val end = trimTrailingPunctuation(text, start, matcher.end())
            if (end <= start) continue

            val raw = text.subSequence(start, end).toString()
            if (raw.endsWith("://")) continue

            matches.add(WebUrlMatch(start, end, normalizeUrl(raw)))
        }

        return matches
    }

    /**
     * Populates [textView] with [text] and applies email, phone, and web URL spans.
     */
    fun applyLinks(textView: TextView, text: CharSequence) {
        if (text.isBlank()) {
            textView.text = text
            return
        }

        val spannable = SpannableString(text)
        val existingSpans = spannable.getSpans(0, spannable.length, URLSpan::class.java)
        for (span in existingSpans) {
            spannable.removeSpan(span)
        }

        Linkify.addLinks(spannable, Linkify.EMAIL_ADDRESSES or Linkify.PHONE_NUMBERS)

        for (match in extractWebUrls(spannable)) {
            if (!shouldApplyWebMatch(spannable, match)) continue
            removeShorterOverlappingSpans(spannable, match)
            spannable.setSpan(URLSpan(match.url), match.start, match.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        textView.text = spannable

        val hasLinks = spannable.getSpans(0, spannable.length, URLSpan::class.java).isNotEmpty()
        if (hasLinks && textView.movementMethod !is LinkMovementMethod) {
            textView.movementMethod = LinkMovementMethod.getInstance()
        }
    }

    private fun shouldApplyWebMatch(spannable: SpannableString, match: WebUrlMatch): Boolean {
        val matchLen = match.end - match.start
        val overlapping = spannable.getSpans(match.start, match.end, URLSpan::class.java)
        for (span in overlapping) {
            val spanStart = spannable.getSpanStart(span)
            val spanEnd = spannable.getSpanEnd(span)
            if (spanStart >= match.end || spanEnd <= match.start) continue

            // Keep mailto: spans if an email overlaps with a bare domain, or any longer/equal existing span.
            if (span.url?.startsWith("mailto:") == true && spanStart <= match.start) {
                return false
            }
            if ((spanEnd - spanStart) >= matchLen) {
                return false
            }
        }
        return true
    }

    private fun removeShorterOverlappingSpans(spannable: SpannableString, match: WebUrlMatch) {
        val matchLen = match.end - match.start
        val overlapping = spannable.getSpans(match.start, match.end, URLSpan::class.java)
        for (span in overlapping) {
            val spanStart = spannable.getSpanStart(span)
            val spanEnd = spannable.getSpanEnd(span)
            if (spanStart >= match.end || spanEnd <= match.start) continue

            if ((spanEnd - spanStart) < matchLen) {
                spannable.removeSpan(span)
            }
        }
    }

    private fun trimTrailingPunctuation(text: CharSequence, start: Int, rawEnd: Int): Int {
        var end = rawEnd
        while (end > start) {
            val last = text[end - 1]
            when {
                last in TRAILING_PUNCTUATION -> end--
                last == ')' && isUnbalancedClosing(text, start, end, '(', ')') -> end--
                last == ']' && isUnbalancedClosing(text, start, end, '[', ']') -> end--
                last == '}' && isUnbalancedClosing(text, start, end, '{', '}') -> end--
                else -> return end
            }
        }
        return end
    }

    private fun isUnbalancedClosing(
        text: CharSequence,
        start: Int,
        end: Int,
        open: Char,
        close: Char
    ): Boolean {
        var balance = 0
        for (i in start until end) {
            when (text[i]) {
                open -> balance++
                close -> balance--
            }
        }
        return balance < 0
    }

    private fun normalizeUrl(raw: String): String {
        for (scheme in SUPPORTED_SCHEMES) {
            if (raw.regionMatches(0, scheme, 0, scheme.length, ignoreCase = true)) {
                return scheme + raw.substring(scheme.length)
            }
        }
        return "http://$raw"
    }
}
