package com.example.util

import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

data class ParsedQrAttendancePayload(
    val sessionId: String,
    val token: String
)

object ArabicNormalizer {

    private val ARABIC_DIACRITICS = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val WHITESPACE = Regex("\\s+")
    private val NON_CODE_CHARS = Regex("[^A-Za-z0-9_-]")

    fun normalizeArabicDigits(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes Arabic & Latin student names for deterministic roster comparison:
     * - Strips tashkeel / tatweel diacritics
     * - Unifies أ/إ/آ/ٱ -> ا, ة -> ه, ى -> ي, ؤ -> و, ئ -> ي
     * - Collapses consecutive whitespace and trims
     * - Converts Arabic-Indic digits to ASCII and lowercases Latin chars
     */
    fun normalizeArabicName(raw: String): String {
        if (raw.isBlank()) return ""
        val noMarks = ARABIC_DIACRITICS.replace(raw, "")
        val sb = StringBuilder(noMarks.length)
        for (ch in noMarks) {
            val mapped = when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
                in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
                else -> ch.lowercaseChar()
            }
            sb.append(mapped)
        }
        return WHITESPACE.replace(sb.toString(), " ").trim()
    }

    /**
     * Normalizes a university student code so it matches Firestore doc ID rules [a-zA-Z0-9_-]{2,40}.
     */
    fun normalizeStudentCode(raw: String): String {
        val digitsNormalized = normalizeArabicDigits(raw).trim().uppercase(Locale.US)
        return NON_CODE_CHARS.replace(digitsNormalized, "").take(40)
    }

    private val SECTION_PREFIX_REGEX = Regex(
        "^(?:سيكشن|سكشن|فصل|مجموعه|مجموعة|section|sec|group|grp)[\\s\\-_#:]*([a-z0-9\\u0621-\\u064A]+)$",
        RegexOption.IGNORE_CASE
    )
    private val NON_SECTION_CHARS = Regex("[^a-z0-9\\u0621-\\u064A_-]")

    fun normalizeSectionKey(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return "ALL"
        val normalized = normalizeArabicName(trimmed)
        if (normalized in setOf("all", "الكل", "كل", "عام", "جميع السكاشن", "كل السكاشن")) {
            return "ALL"
        }
        val prefixMatch = SECTION_PREFIX_REGEX.matchEntire(normalized)
        if (prefixMatch != null) {
            val token = NON_SECTION_CHARS.replace(prefixMatch.groupValues[1], "")
            if (token.isNotBlank()) return "sec_$token".take(40)
        }
        val cleaned = NON_SECTION_CHARS.replace(normalized.replace(' ', '_'), "")
            .trim('_')
        if (cleaned.all { it.isDigit() } && cleaned.isNotEmpty()) {
            return "sec_$cleaned".take(40)
        }
        return cleaned.ifBlank { "ALL" }.take(40)
    }

    fun sectionsMatch(studentSection: String?, itemSection: String?): Boolean {
        val itemKey = normalizeSectionKey(itemSection)
        if (itemKey == "ALL") return true
        val studentKey = normalizeSectionKey(studentSection)
        if (studentKey == "ALL") return false
        return studentKey == itemKey
    }

    fun sha256Hex(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun buildQrPayloadString(sessionId: String, token: String, seq: Long): String {
        return JSONObject().apply {
            put("unicoreQr", 1)
            put("sid", sessionId)
            put("tok", token)
            put("seq", seq)
        }.toString()
    }

    fun encodeQrPayload(sessionId: String, token: String, expiresAtMillis: Long): String =
        buildQrPayloadString(sessionId = sessionId, token = token, seq = expiresAtMillis)

    fun parseQrAttendancePayload(raw: String?): ParsedQrAttendancePayload? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            val sid = obj.optString("sid").trim()
            val tok = obj.optString("tok").trim()
            if (sid.isNotBlank() && tok.isNotBlank()) {
                return ParsedQrAttendancePayload(sid, tok)
            }
        }
        if (trimmed.startsWith("UCQR1|", ignoreCase = true)) {
            val parts = trimmed.split("|")
            if (parts.size >= 3 && parts[1].isNotBlank() && parts[2].isNotBlank()) {
                return ParsedQrAttendancePayload(parts[1].trim(), parts[2].trim())
            }
        }
        if (trimmed.startsWith("unicore://", ignoreCase = true)) {
            val uri = runCatching { android.net.Uri.parse(trimmed) }.getOrNull()
            val sid = uri?.getQueryParameter("sid")?.trim().orEmpty()
            val tok = uri?.getQueryParameter("tok")?.trim().orEmpty()
            if (sid.isNotBlank() && tok.isNotBlank()) {
                return ParsedQrAttendancePayload(sid, tok)
            }
        }
        return null
    }
}
