package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.RenewableEnergyTimetablePreset
import com.example.data.model.ScheduleItemType
import com.example.data.model.ScheduleTimetable
import com.example.data.model.TimetableSlot
import com.example.security.UserValidationException
import org.json.JSONArray
import org.json.JSONObject
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import javax.xml.parsers.SAXParser
import javax.xml.parsers.SAXParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportedRosterRow(
    val studentCode: String,
    val studentName: String,
    val normalizedName: String,
    val departmentName: String?,
    val academicYear: String?,
    val sectionName: String?
)

data class RosterParseResult(
    val rows: List<ImportedRosterRow>,
    val rejectedCorruptedRows: Int,
    val headerDetected: Boolean
)

data class ImportedScheduleRow(
    val title: String,
    val itemType: ScheduleItemType,
    val dayOfWeek: Int,
    val startTimeText: String,
    val endTimeText: String,
    val locationOrMode: String,
    val instructorName: String?,
    val departmentName: String?,
    val academicYear: String?,
    val sectionName: String?,
    val videoUrl: String?
)

data class ParsedTimetablePayload(
    val title: String,
    val universitySubtitle: String,
    val departmentName: String,
    val academicYear: String,
    val academicSeason: String,
    val sectionScope: String,
    val entries: List<TimetableSlot>
)

object XlsxHelper {

    fun sanitizeImportUrl(rawUrl: String): String {
        val cleaned = rawUrl
            .replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\\u00A0]"), "")
            .trim()
        if (cleaned.isBlank()) return ""
        return when {
            cleaned.startsWith("http://docs.google.com/", ignoreCase = true) ->
                "https://" + cleaned.substring("http://".length)
            cleaned.startsWith("http://drive.google.com/", ignoreCase = true) ->
                "https://" + cleaned.substring("http://".length)
            cleaned.startsWith("docs.google.com/", ignoreCase = true) ||
                cleaned.startsWith("drive.google.com/", ignoreCase = true) ->
                "https://$cleaned"
            cleaned.startsWith("HTTPS://") -> "https://" + cleaned.substring(8)
            else -> cleaned
        }
    }

    fun buildScheduleImportCandidates(rawUrl: String): List<String> {
        val cleaned = sanitizeImportUrl(rawUrl)
        if (cleaned.isBlank()) return emptyList()

        // 1. Google Sheets "Publish to web" link: /spreadsheets/(a/domain/)?(u/N/)?d/e/<PUB_ID>/pubhtml
        val pubMatch = Regex(
            "^https://docs\\.google\\.com/spreadsheets/(?:a/[^/]+/)?(?:u/\\d+/)?d/e/([a-zA-Z0-9_-]+)(/.*|\\?.*)?$",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        if (pubMatch != null) {
            val pubId = pubMatch.groupValues[1]
            val gidMatch = Regex("[?&#]gid=(\\d+)").find(cleaned)
            val gidQuery = if (gidMatch != null) "&gid=${gidMatch.groupValues[1]}&single=true" else ""
            if (cleaned.contains("output=csv", ignoreCase = true) || cleaned.contains("output=xlsx", ignoreCase = true)) {
                return listOf(cleaned)
            }
            return listOf(
                "https://docs.google.com/spreadsheets/d/e/$pubId/pub?output=csv$gidQuery",
                "https://docs.google.com/spreadsheets/d/e/$pubId/pub?output=xlsx$gidQuery"
            )
        }

        // 2. Standard Google Sheets link: /spreadsheets/(a/domain/)?(u/N/)?d/<SHEET_ID>/...
        val sheetMatch = Regex(
            "^https://docs\\.google\\.com/spreadsheets/(?:a/[^/]+/)?(?:u/\\d+/)?d/([a-zA-Z0-9_-]{10,128})([/?#].*)?$",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        if (sheetMatch != null) {
            val id = sheetMatch.groupValues[1]
            val gidMatch = Regex("[?&#]gid=(\\d+)").find(cleaned)
            val gidParam = if (gidMatch != null) "&gid=${gidMatch.groupValues[1]}" else ""
            val exportCsv = "https://docs.google.com/spreadsheets/d/$id/export?format=csv$gidParam"
            val gvizCsv = "https://docs.google.com/spreadsheets/d/$id/gviz/tq?tqx=out:csv$gidParam"
            val exportXlsx = "https://docs.google.com/spreadsheets/d/$id/export?format=xlsx$gidParam"
            return if (cleaned.contains("format=csv", ignoreCase = true) ||
                cleaned.contains("tqx=out:csv", ignoreCase = true) ||
                cleaned.contains("format=xlsx", ignoreCase = true) ||
                cleaned.contains("output=csv", ignoreCase = true) ||
                cleaned.contains("output=xlsx", ignoreCase = true)
            ) {
                listOf(cleaned, gvizCsv, exportCsv, exportXlsx).distinct()
            } else {
                listOf(exportCsv, gvizCsv, exportXlsx)
            }
        }

        // 3. Google Drive shared file link: /file/d/<ID>/view or open?id=<ID> or uc?id=<ID>
        val driveFileMatch = Regex(
            "^https://drive\\.google\\.com/(?:file/(?:u/\\d+/)?d/|open\\?.*\\bid=|uc\\?.*\\bid=)([a-zA-Z0-9_-]{10,128}).*$",
            RegexOption.IGNORE_CASE
        ).matchEntire(cleaned)
        if (driveFileMatch != null) {
            val fileId = driveFileMatch.groupValues[1]
            return listOf(
                "https://drive.usercontent.google.com/download?id=$fileId&export=download",
                "https://drive.google.com/uc?export=download&id=$fileId"
            )
        }

        return listOf(cleaned)
    }

    fun normalizeScheduleImportUrl(rawUrl: String): String {
        return buildScheduleImportCandidates(rawUrl).firstOrNull().orEmpty()
    }

    private const val MAX_SPREADSHEET_BYTES = 15 * 1024 * 1024

    fun readSpreadsheetRows(context: Context, uri: Uri): List<List<String>> {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        val displayName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull().orEmpty().lowercase(Locale.ROOT)
        val pathHint = displayName.ifBlank { uri.lastPathSegment.orEmpty().lowercase(Locale.ROOT) }
        val combinedHint = listOf(mime, pathHint).filter { it.isNotBlank() }.joinToString("|")
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            readSpreadsheetStream(stream, combinedHint)
        } ?: throw UserValidationException("تعذر فتح الملف المختار.")
    }

    fun readSpreadsheetStream(input: InputStream, hint: String): List<List<String>> {
        val bytes = BufferedInputStream(input).readBytes()
        if (bytes.isEmpty()) {
            throw UserValidationException("الملف المختار فارغ.")
        }
        if (bytes.size > MAX_SPREADSHEET_BYTES) {
            throw UserValidationException("حجم الملف كبير جداً (الحد الأقصى 15 ميجابايت).")
        }

        val isZipMagic = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())
        val isLegacyOle2Xls = bytes.size >= 8 &&
            bytes[0] == 0xD0.toByte() &&
            bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() &&
            bytes[3] == 0xE0.toByte() &&
            bytes[4] == 0xA1.toByte() &&
            bytes[5] == 0xB1.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0xE1.toByte()

        if (isLegacyOle2Xls || (hint.endsWith(".xls") && !isZipMagic)) {
            throw UserValidationException(
                "صيغة Excel القديمة (.xls) أو الملف المحمي بكلمة مرور غير مدعومة. افتح الملف في Excel أو Google Sheets واحفظه بصيغة (.xlsx) أو (CSV UTF-8)."
            )
        }

        if (isBinaryNonSpreadsheetMagic(bytes)) {
            throw UserValidationException(
                "نوع الملف غير متوافق مع جداول البيانات. يرجى اختيار ملف Excel (.xlsx) أو CSV صالح."
            )
        }

        val lowerHint = hint.lowercase(Locale.ROOT)
        val expectsXlsx = lowerHint.contains("spreadsheetml") || lowerHint.endsWith(".xlsx")
        return when {
            isZipMagic -> parseXlsxBytes(bytes)
            expectsXlsx -> {
                val headText = bytes.copyOfRange(0, minOf(256, bytes.size)).toString(Charsets.UTF_8).trimStart()
                if (headText.startsWith("<!doctype", ignoreCase = true) ||
                    headText.startsWith("<html", ignoreCase = true)
                ) {
                    throw UserValidationException(
                        "الملف عبارة عن صفحة ويب (HTML) وليس جدول Excel (.xlsx) حقيقي."
                    )
                }
                throw UserValidationException(
                    "ملف .xlsx تالف أو غير صالح. أعد حفظه من Excel بصيغة Excel Workbook (.xlsx) أو CSV UTF-8."
                )
            }
            else -> parseCsvBytes(bytes)
        }
    }

    private fun isBinaryNonSpreadsheetMagic(bytes: ByteArray): Boolean {
        if (bytes.size >= 4 &&
            bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte()
        ) return true // %PDF
        if (bytes.size >= 4 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return true // PNG
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        ) return true // JPEG
        if (bytes.size >= 4 &&
            bytes[0] == 0x52.toByte() && bytes[1] == 0x61.toByte() &&
            bytes[2] == 0x72.toByte() && bytes[3] == 0x21.toByte()
        ) return true // RAR
        if (bytes.size >= 6 &&
            bytes[0] == 0x37.toByte() && bytes[1] == 0x7A.toByte() &&
            bytes[2] == 0xBC.toByte() && bytes[3] == 0xAF.toByte()
        ) return true // 7z
        if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) return true // GZIP
        return false
    }

    private fun createSaxParser(): SAXParser {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        return factory.newSAXParser()
    }

    private fun parseXlsxBytes(bytes: ByteArray): List<List<String>> {
        val entries = mutableMapOf<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val lower = entry.name.lowercase(Locale.ROOT)
                        if (lower == "xl/sharedstrings.xml" || lower.startsWith("xl/worksheets/sheet")) {
                            entries[lower] = zis.readBytes()
                        }
                    }
                    entry = zis.nextEntry
                }
            }
        } catch (e: ZipException) {
            throw UserValidationException("ملف Excel (.xlsx) تالف أو مضغوط بشكل غير قياسي.")
        } catch (e: Exception) {
            throw UserValidationException("تعذر فتح ملف Excel (.xlsx). أعد تصديره بصيغة .xlsx أو CSV UTF-8.")
        }
        val sheetBytes = entries["xl/worksheets/sheet1.xml"]
            ?: entries.entries.sortedBy { it.key }.firstOrNull { it.key.startsWith("xl/worksheets/sheet") }?.value
            ?: throw UserValidationException("الملف المختار ليس جدول Excel (.xlsx) صالحاً.")
        val sharedStrings = entries["xl/sharedstrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        return parseWorksheetXml(sheetBytes, sharedStrings)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val handler = object : DefaultHandler() {
            var inSi = false
            var inT = false
            var inRPh = false
            var current = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = (qName?.takeIf { it.isNotEmpty() } ?: localName.orEmpty()).substringAfter(':')
                when (tag) {
                    "si" -> {
                        inSi = true
                        current = StringBuilder()
                    }
                    "rPh" -> inRPh = true
                    "t" -> if (inSi && !inRPh) inT = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inSi && inT && !inRPh) {
                    current.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = (qName?.takeIf { it.isNotEmpty() } ?: localName.orEmpty()).substringAfter(':')
                when (tag) {
                    "t" -> inT = false
                    "rPh" -> inRPh = false
                    "si" -> {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
        }
        try {
            createSaxParser().parse(ByteArrayInputStream(bytes), handler)
        } catch (_: Exception) {
            throw UserValidationException("ملف Excel (.xlsx) يحتوي على نصوص XML تالفة (sharedStrings).")
        }
        return list
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val handler = object : DefaultHandler() {
            var currentRow: MutableMap<Int, String>? = null
            var currentColIdx = 0
            var currentCellType = ""
            var inV = false
            var inT = false
            var inF = false
            var cellText = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = (qName?.takeIf { it.isNotEmpty() } ?: localName.orEmpty()).substringAfter(':')
                when (tag) {
                    "row" -> {
                        currentRow = sortedMapOf()
                        currentColIdx = 0
                    }
                    "c" -> {
                        val ref = attributes?.getValue("r")
                        currentColIdx = if (!ref.isNullOrBlank()) colLettersToIndex(ref) else currentColIdx
                        currentCellType = attributes?.getValue("t").orEmpty()
                        cellText = StringBuilder()
                    }
                    "f" -> inF = true
                    "v" -> if (!inF) inV = true
                    "t" -> if (!inF) inT = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if ((inV || inT) && !inF) {
                    cellText.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = (qName?.takeIf { it.isNotEmpty() } ?: localName.orEmpty()).substringAfter(':')
                when (tag) {
                    "f" -> inF = false
                    "v" -> inV = false
                    "t" -> inT = false
                    "c" -> {
                        val raw = cellText.toString().trim()
                        val resolved = resolveWorksheetCellValue(raw, currentCellType, sharedStrings)
                        if (resolved.isNotBlank()) {
                            currentRow?.put(currentColIdx, resolved.trim())
                        }
                        currentColIdx++
                    }
                    "row" -> {
                        val map = currentRow
                        if (map != null && map.isNotEmpty()) {
                            val maxCol = map.keys.maxOrNull() ?: 0
                            val list = (0..maxCol).map { map[it].orEmpty() }
                            if (list.any { it.isNotBlank() }) {
                                rows.add(list)
                            }
                        }
                        currentRow = null
                    }
                }
            }
        }
        try {
            createSaxParser().parse(ByteArrayInputStream(bytes), handler)
        } catch (_: Exception) {
            throw UserValidationException("ملف Excel (.xlsx) يحتوي على ورقة عمل تالفة أو غير صالحة.")
        }
        return rows
    }

    private fun resolveWorksheetCellValue(
        raw: String,
        cellType: String,
        sharedStrings: List<String>
    ): String {
        return when (cellType) {
            "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: ""
            "b" -> if (raw == "1") "TRUE" else "FALSE"
            "inlineStr", "str", "e" -> raw
            else -> {
                if (Regex("^-?\\d+\\.0+$").matches(raw)) {
                    raw.substringBefore('.')
                } else if (Regex("^-?\\d+(?:\\.\\d+)?[eE][+-]?\\d+$").matches(raw)) {
                    runCatching {
                        val bd = BigDecimal(raw).stripTrailingZeros()
                        if (bd.scale() <= 0) bd.toPlainString() else raw
                    }.getOrDefault(raw)
                } else {
                    raw
                }
            }
        }
    }

    private fun colLettersToIndex(cellRef: String): Int {
        var idx = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch.code - 'A'.code + 1)
            } else if (ch in 'a'..'z') {
                idx = idx * 26 + (ch.code - 'a'.code + 1)
            } else {
                break
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun decodeStrictCharset(bytes: ByteArray, offset: Int, charset: Charset): String? {
        return try {
            val decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeCsvBytesSafely(bytes: ByteArray): String {
        // 1. BOM detection
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            val text = decodeStrictCharset(bytes, 3, Charsets.UTF_8)
                ?: throw UserValidationException(
                    "ملف CSV يحتوي على بايتات UTF-8 تالفة. أعد حفظه بصيغة Excel (.xlsx) أو CSV UTF-8."
                )
            validateDecodedCsvText(text)
            return text
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            val text = decodeStrictCharset(bytes, 2, Charsets.UTF_16LE)
                ?: throw UserValidationException("ملف CSV بترميز UTF-16LE تالف. أعد حفظه بصيغة (.xlsx) أو CSV UTF-8.")
            validateDecodedCsvText(text)
            return text
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            val text = decodeStrictCharset(bytes, 2, Charsets.UTF_16BE)
                ?: throw UserValidationException("ملف CSV بترميز UTF-16BE تالف. أعد حفظه بصيغة (.xlsx) أو CSV UTF-8.")
            validateDecodedCsvText(text)
            return text
        }

        // 2. Check NUL bytes without BOM (detect UTF-16 without BOM vs binary file)
        val probeLen = minOf(bytes.size, 4096)
        var evenNuls = 0
        var oddNuls = 0
        for (idx in 0 until probeLen) {
            if (bytes[idx] == 0.toByte()) {
                if (idx % 2 == 0) evenNuls++ else oddNuls++
            }
        }
        if (evenNuls > 0 || oddNuls > 0) {
            val utf16NoBom = when {
                oddNuls >= 3 && evenNuls == 0 && bytes.size % 2 == 0 ->
                    decodeStrictCharset(bytes, 0, Charsets.UTF_16LE)
                evenNuls >= 3 && oddNuls == 0 && bytes.size % 2 == 0 ->
                    decodeStrictCharset(bytes, 0, Charsets.UTF_16BE)
                else -> null
            }
            if (utf16NoBom != null && !containsControlCharsOrReplacement(utf16NoBom)) {
                validateDecodedCsvText(utf16NoBom)
                return utf16NoBom
            }
            throw UserValidationException(
                "الملف المختار يحتوي على بيانات ثنائية غير نصية ولا يصلح كملف CSV. استخدم ملف Excel (.xlsx) أو CSV UTF-8."
            )
        }

        // 3. Strict UTF-8 first
        val utf8Text = decodeStrictCharset(bytes, 0, Charsets.UTF_8)
        if (utf8Text != null) {
            validateDecodedCsvText(utf8Text)
            return utf8Text
        }

        // 4. Fallback for Arabic Windows Excel CSV (Windows-1256 / CP1256)
        val cp1256 = runCatching { Charset.forName("windows-1256") }.getOrNull()
        if (cp1256 != null) {
            val winText = decodeStrictCharset(bytes, 0, cp1256)
            if (winText != null &&
                !containsControlCharsOrReplacement(winText) &&
                looksLikeArabicOrAsciiCsv(winText)
            ) {
                validateDecodedCsvText(winText)
                return winText
            }
        }

        throw UserValidationException(
            "ترميز الملف غير مدعوم أو الملف تالف (ليس UTF-8). افتح الملف في Excel واحفظه بصيغة Excel (.xlsx) أو CSV UTF-8 ثم أعد المحاولة."
        )
    }

    private fun containsControlCharsOrReplacement(text: String): Boolean {
        for (ch in text) {
            if (ch == '\uFFFD') return true
            val code = ch.code
            if (code in 0x00..0x08 || code in 0x0E..0x1F || code == 0x7F || code in 0x80..0x9F) {
                return true
            }
            if (code in 0xE000..0xF8FF) return true
        }
        return false
    }

    private fun looksLikeArabicOrAsciiCsv(text: String): Boolean {
        val sample = text.take(4096)
        if (!sample.contains(',') && !sample.contains(';') && !sample.contains('\t')) return false
        var readable = 0
        var weird = 0
        for (ch in sample) {
            if (ch.isWhitespace() || ch in ",;.\"-_/:()0123456789") {
                readable++
            } else if (ch in '\u0600'..'\u06FF' || ch in 'A'..'Z' || ch in 'a'..'z') {
                readable++
            } else {
                weird++
            }
        }
        return readable > 0 && weird * 5 <= readable
    }

    private fun validateDecodedCsvText(text: String) {
        if (text.contains('\uFFFD')) {
            throw UserValidationException(
                "يحتوي الملف على رموز تالفة () نتيجة ترميز غير مدعوم. أعد حفظ الجدول من Excel بصيغة (.xlsx) أو (CSV UTF-8)."
            )
        }
        if (containsControlCharsOrReplacement(text)) {
            throw UserValidationException(
                "الملف يحتوي على رموز تحكم تالفة أو بيانات غير نصية. احفظ الجدول بصيغة Excel (.xlsx) أو CSV UTF-8."
            )
        }
        if (looksLikeLatin1Utf8Mojibake(text)) {
            throw UserValidationException(
                "نص الملف مشوه بسبب خطأ في الترميز. افتح الملف في Excel واحفظه بصيغة Excel (.xlsx) أو CSV UTF-8."
            )
        }
    }

    private fun looksLikeLatin1Utf8Mojibake(raw: String): Boolean {
        val sample = raw.take(4096)
        val mojibakePairs = Regex("[ØÙÚÛÃÂÐ][\u0080-\u00FF£©±«»§¶¤¦]")
        return mojibakePairs.findAll(sample).take(3).count() >= 2
    }

    private fun detectCsvDelimiter(text: String): Char {
        val sampleLines = text.lineSequence().filter { it.isNotBlank() }.take(5).toList()
        var commas = 0
        var semicolons = 0
        var tabs = 0
        for (line in sampleLines) {
            var inQuotes = false
            for (ch in line) {
                when (ch) {
                    '"' -> inQuotes = !inQuotes
                    ',' -> if (!inQuotes) commas++
                    ';' -> if (!inQuotes) semicolons++
                    '\t' -> if (!inQuotes) tabs++
                }
            }
        }
        return when {
            tabs > commas && tabs > semicolons -> '\t'
            semicolons > commas -> ';'
            else -> ','
        }
    }

    private fun parseCsvBytes(bytes: ByteArray): List<List<String>> {
        var text = decodeCsvBytesSafely(bytes)
        if (text.startsWith("\uFEFF")) text = text.substring(1)
        val delimiter = detectCsvDelimiter(text)

        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        row.add(field.toString().trim())
                        field.clear()
                    }
                    '\n' -> {
                        row.add(field.toString().trim())
                        field.clear()
                        if (row.any { it.isNotBlank() }) rows.add(row)
                        row = mutableListOf()
                    }
                    '\r' -> Unit
                    else -> field.append(ch)
                }
            }
            i++
        }
        row.add(field.toString().trim())
        if (row.any { it.isNotBlank() }) rows.add(row)
        return rows
    }

    private fun stripInvisibleMarks(raw: String): String {
        val stripped = raw
            .replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\u2066-\\u2069\\uFEFF]"), "")
            .replace('\u00A0', ' ')
        return Regex("\\s+").replace(stripped, " ").trim()
    }

    fun isCorruptedOrGarbledText(raw: String): Boolean {
        if (raw.isEmpty()) return false
        if (containsControlCharsOrReplacement(raw)) return true
        val lower = raw.lowercase(Locale.ROOT)
        if (lower.contains("<?xml") ||
            lower.contains("<worksheet") ||
            lower.contains("<sheetdata") ||
            lower.contains("[content_types]") ||
            lower.contains("xl/worksheets") ||
            Regex("</?[a-z]{1,12}\\b[^>]*>").containsMatchIn(lower)
        ) {
            return true
        }
        if (Regex("[ØÙÚÛÃÂÐ][\u0080-\u00FF£©±«»§¶¤¦]").containsMatchIn(raw)) {
            return true
        }
        return false
    }

    private fun isValidArabicOrEnglishLetter(ch: Char): Boolean {
        return ch in '\u0621'..'\u064A' ||
            ch in '\u0671'..'\u06D3' ||
            ch in 'A'..'Z' ||
            ch in 'a'..'z'
    }

    private fun isAllowedNameChar(ch: Char): Boolean {
        return isValidArabicOrEnglishLetter(ch) ||
            ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640' ||
            ch in '0'..'9' || ch in '\u0660'..'\u0669' || ch in '\u06F0'..'\u06F9' ||
            ch == ' ' || ch in ".-'’()/"
    }

    private fun isAllowedRosterMetadataChar(ch: Char): Boolean {
        return isAllowedNameChar(ch) || ch in "_&,:+[]"
    }

    fun cleanAndValidateStudentCode(rawCode: String): String? {
        val cleaned = stripInvisibleMarks(rawCode)
        if (cleaned.isBlank() || isCorruptedOrGarbledText(cleaned)) return null
        val allowedCodeInput = cleaned.all { ch ->
            ch in 'A'..'Z' || ch in 'a'..'z' ||
                ch in '0'..'9' || ch in '٠'..'٩' || ch in '۰'..'۹' ||
                ch in "-_/#. "
        }
        if (!allowedCodeInput) return null
        val normalized = ArabicNormalizer.normalizeStudentCode(cleaned)
        if (normalized.length < 2 || normalized.length > 40) return null
        if (!normalized.any { it.isLetterOrDigit() }) return null
        if (normalized in setOf("XML", "UTF-8", "UTF8", "NULL", "TRUE", "FALSE", "PK")) return null
        return normalized
    }

    fun cleanAndValidateStudentName(rawName: String): String? {
        val cleaned = stripInvisibleMarks(rawName)
        if (cleaned.length < 2 || isCorruptedOrGarbledText(cleaned)) return null
        if (!cleaned.all { isAllowedNameChar(it) }) return null
        val letterCount = cleaned.count { isValidArabicOrEnglishLetter(it) }
        if (letterCount < 2) return null
        val norm = ArabicNormalizer.normalizeArabicName(cleaned)
        if (norm.length < 2) return null
        return cleaned.take(80)
    }

    fun cleanAndValidateRosterMetadataField(rawField: String?, maxLen: Int): Pair<String?, Boolean> {
        if (rawField.isNullOrBlank()) return null to false
        val cleaned = stripInvisibleMarks(rawField)
        if (cleaned.isBlank()) return null to false
        if (isCorruptedOrGarbledText(cleaned)) return null to true
        if (!cleaned.all { isAllowedRosterMetadataChar(it) }) return null to true
        val alnumCount = cleaned.count { isValidArabicOrEnglishLetter(it) || it.isDigit() }
        if (alnumCount == 0) return null to true
        return cleaned.take(maxLen) to false
    }

    private fun findRosterHeaderRowIndex(rawRows: List<List<String>>): Int {
        val scanLimit = minOf(6, rawRows.size)
        for (idx in 0 until scanLimit) {
            val cols = rawRows[idx].map { ArabicNormalizer.normalizeArabicName(stripInvisibleMarks(it)) }
            val hasCode = cols.any { col ->
                col == "كود" || col == "code" || col == "id" ||
                    col.contains("كود الطالب") || col.contains("الرقم الجامعي") ||
                    col.contains("studentcode") || col.contains("student code") || col.contains("student id")
            }
            val hasName = cols.any { col ->
                col == "الاسم" || col == "name" ||
                    col.contains("اسم الطالب") || col.contains("الاسم الكامل") ||
                    col.contains("studentname") || col.contains("student name") || col.contains("full name")
            }
            val hasSec = cols.any { col ->
                col.contains("السكشن") || col.contains("السيكشن") || col.contains("الشعبه") || col.contains("section")
            }
            val hasDept = cols.any { col ->
                col.contains("القسم") || col.contains("التخصص") || col.contains("department")
            }
            val score = listOf(hasCode, hasName, hasSec, hasDept).count { it }
            if (hasCode && hasName) return idx
            if (score >= 2) return idx
        }
        return -1
    }

    fun parseRosterRowsDetailed(rawRows: List<List<String>>): RosterParseResult {
        if (rawRows.isEmpty()) {
            return RosterParseResult(rows = emptyList(), rejectedCorruptedRows = 0, headerDetected = false)
        }
        val headerRowIdx = findRosterHeaderRowIndex(rawRows)
        val hasHeader = headerRowIdx >= 0
        val header = if (hasHeader) {
            rawRows[headerRowIdx].map { ArabicNormalizer.normalizeArabicName(stripInvisibleMarks(it)) }
        } else {
            emptyList()
        }

        fun findCol(excluded: Set<Int>, exactAliases: List<String>, containsAliases: List<String>): Int {
            val exact = header.indices.firstOrNull { i ->
                i !in excluded && exactAliases.any { alias -> header[i] == alias }
            }
            if (exact != null) return exact
            return header.indices.firstOrNull { i ->
                i !in excluded && containsAliases.any { alias -> header[i].contains(alias) }
            } ?: -1
        }

        val used = mutableSetOf<Int>()
        val codeIdx = if (hasHeader) {
            findCol(
                used,
                exactAliases = listOf("كود الطالب", "الكود", "كود", "الرقم الجامعي", "studentcode", "student code", "student id", "code", "id"),
                containsAliases = listOf("كود الطالب", "الرقم الجامعي", "studentcode", "student code", "student id", "كود", "code")
            ).also { if (it >= 0) used.add(it) }
        } else -1
        val nameIdx = if (hasHeader) {
            findCol(
                used,
                exactAliases = listOf("اسم الطالب", "الاسم الكامل", "الاسم", "studentname", "student name", "full name", "name"),
                containsAliases = listOf("اسم الطالب", "الاسم الكامل", "studentname", "student name", "full name", "الاسم", "name")
            ).also { if (it >= 0) used.add(it) }
        } else -1
        val secIdx = if (hasHeader) {
            findCol(
                used,
                exactAliases = listOf("السكشن", "السيكشن", "الشعبه", "section", "sec"),
                containsAliases = listOf("السكشن", "السيكشن", "الشعبه", "section")
            ).also { if (it >= 0) used.add(it) }
        } else -1
        val deptIdx = if (hasHeader) {
            findCol(
                used,
                exactAliases = listOf("القسم", "التخصص", "department", "dept"),
                containsAliases = listOf("القسم", "التخصص", "department", "dept")
            ).also { if (it >= 0) used.add(it) }
        } else -1
        val yearIdx = if (hasHeader) {
            findCol(
                used,
                exactAliases = listOf("الفرقه", "السنه", "academicyear", "academic year", "year"),
                containsAliases = listOf("الفرقه", "السنه", "academicyear", "academic year", "year")
            ).also { if (it >= 0) used.add(it) }
        } else -1

        val startIndex = if (hasHeader) headerRowIdx + 1 else 0
        val effCodeIdx = if (codeIdx >= 0) codeIdx else 0
        val effNameIdx = if (nameIdx >= 0) nameIdx else if (effCodeIdx == 0) 1 else 0

        val out = mutableListOf<ImportedRosterRow>()
        var rejectedCorrupted = 0
        for (i in startIndex until rawRows.size) {
            val r = rawRows[i]
            if (r.all { it.isBlank() }) continue

            val rawCode = r.getOrNull(effCodeIdx).orEmpty()
            val rawName = r.getOrNull(effNameIdx).orEmpty()

            if (r.any { isCorruptedOrGarbledText(it) }) {
                rejectedCorrupted++
                continue
            }

            val cleanCode = cleanAndValidateStudentCode(rawCode)
            val cleanName = cleanAndValidateStudentName(rawName)
            if (cleanCode == null || cleanName == null) {
                if (rawCode.isNotBlank() || rawName.isNotBlank()) {
                    rejectedCorrupted++
                }
                continue
            }

            val effDeptIdx: Int
            val effYearIdx: Int
            val effSecIdx: Int
            if (hasHeader) {
                effDeptIdx = deptIdx
                effYearIdx = yearIdx
                effSecIdx = secIdx
            } else if (r.size == 3) {
                val thirdNorm = ArabicNormalizer.normalizeArabicName(r[2])
                val thirdLooksLikeSec = thirdNorm.contains("سكشن") ||
                    thirdNorm.contains("سيكشن") ||
                    thirdNorm.contains("sec") ||
                    Regex("^\\d{1,2}$").matches(thirdNorm)
                if (thirdLooksLikeSec) {
                    effDeptIdx = -1
                    effYearIdx = -1
                    effSecIdx = 2
                } else {
                    effDeptIdx = 2
                    effYearIdx = -1
                    effSecIdx = -1
                }
            } else {
                effDeptIdx = 2
                effYearIdx = 3
                effSecIdx = 4
            }

            val (deptClean, deptCorrupt) = if (effDeptIdx >= 0) {
                cleanAndValidateRosterMetadataField(r.getOrNull(effDeptIdx), 80)
            } else null to false
            val (yearClean, yearCorrupt) = if (effYearIdx >= 0) {
                cleanAndValidateRosterMetadataField(r.getOrNull(effYearIdx), 40)
            } else null to false
            val (secClean, secCorrupt) = if (effSecIdx >= 0) {
                cleanAndValidateRosterMetadataField(r.getOrNull(effSecIdx), 40)
            } else null to false

            if (deptCorrupt || yearCorrupt || secCorrupt) {
                rejectedCorrupted++
                continue
            }

            val normName = ArabicNormalizer.normalizeArabicName(cleanName).take(80)
            out.add(
                ImportedRosterRow(
                    studentCode = cleanCode,
                    studentName = cleanName,
                    normalizedName = normName,
                    departmentName = deptClean,
                    academicYear = yearClean,
                    sectionName = secClean
                )
            )
        }
        return RosterParseResult(
            rows = out.distinctBy { it.studentCode },
            rejectedCorruptedRows = rejectedCorrupted,
            headerDetected = hasHeader
        )
    }

    fun parseRosterRows(rawRows: List<List<String>>): List<ImportedRosterRow> {
        return parseRosterRowsDetailed(rawRows).rows
    }

    private fun findScheduleHeaderRowIndex(rawRows: List<List<String>>): Int {
        val scanLimit = minOf(10, rawRows.size)
        for (idx in 0 until scanLimit) {
            val cols = rawRows[idx].map { ArabicNormalizer.normalizeArabicName(it) }
            val hasDay = cols.any { it.contains("اليوم") || it == "day" || it.contains("day") }
            val hasSubject = cols.any {
                it.contains("الماده") || it.contains("المقرر") || it.contains("title") ||
                    it.contains("course") || it.contains("subject")
            }
            val hasSection = cols.any { it.contains("السكشن") || it.contains("النطاق") || it.contains("section") }
            val hasLocation = cols.any { it.contains("القاعه") || it.contains("المدرج") || it.contains("room") || it.contains("hall") }
            val hasInstructor = cols.any { it.contains("المحاضر") || it.contains("الدكتور") || it.contains("المعيد") || it.contains("instructor") }
            val score = listOf(hasDay, hasSubject, hasSection, hasLocation, hasInstructor).count { it }
            if (score >= 2) return idx
        }
        return -1
    }

    private fun isSummaryOrFooterRow(row: List<String>): Boolean {
        val joined = ArabicNormalizer.normalizeArabicName(row.joinToString(" "))
        return joined.contains("اجمالي الفترات") ||
            joined.contains("اجمالي الحصص") ||
            joined.contains("total periods") ||
            joined.contains("فتره دراسيه")
    }

    fun parseScheduleRows(rawRows: List<List<String>>): List<ImportedScheduleRow> {
        if (rawRows.isEmpty()) return emptyList()
        val headerRowIdx = findScheduleHeaderRowIndex(rawRows)
        val hasHeader = headerRowIdx >= 0
        val header = if (hasHeader) rawRows[headerRowIdx].map { ArabicNormalizer.normalizeArabicName(it) } else emptyList()

        fun findColExcluding(excluded: Set<Int>, vararg aliases: String): Int {
            return header.indexOfFirst { col ->
                aliases.any { alias -> col == alias || col.contains(alias) }
            }.takeIf { it !in excluded } ?: header.indices.firstOrNull { i ->
                i !in excluded && aliases.any { alias -> header[i] == alias || header[i].contains(alias) }
            } ?: -1
        }

        val dayIdx = if (hasHeader) findColExcluding(emptySet(), "اليوم", "day") else -1
        val secIdx = if (hasHeader) findColExcluding(setOf(dayIdx), "السكشن", "النطاق", "الشعبه", "section", "scope") else -1
        val titleIdx = if (hasHeader) findColExcluding(setOf(dayIdx, secIdx), "الماده", "العنوان", "المقرر", "title", "course", "subject") else -1
        val typeIdx = if (hasHeader) findColExcluding(setOf(dayIdx, secIdx, titleIdx), "النوع", "نوع الحصه", "type") else -1
        val instIdx = if (hasHeader) findColExcluding(setOf(dayIdx, secIdx, titleIdx, typeIdx), "الدكتور", "المحاضر", "المعيد", "instructor", "doctor", "lecturer", "ta") else -1
        val locIdx = if (hasHeader) findColExcluding(setOf(dayIdx, secIdx, titleIdx, typeIdx, instIdx), "القاعه", "المدرج", "المعمل", "المكان", "location", "hall", "room", "lab") else -1
        val startIdx = if (hasHeader) findColExcluding(setOf(dayIdx, secIdx, titleIdx), "من", "البدايه", "وقت البدء", "start") else -1
        val endIdx = if (hasHeader) findColExcluding(setOf(dayIdx, secIdx, titleIdx), "الي", "النهايه", "وقت الانتهاء", "end") else -1
        val deptIdx = if (hasHeader) findColExcluding(setOf(titleIdx), "القسم", "التخصص", "department", "dept") else -1
        val yearIdx = if (hasHeader) findColExcluding(setOf(titleIdx), "الفرقه", "السنه", "year", "academicyear") else -1
        val urlIdx = if (hasHeader) findColExcluding(emptySet(), "الرابط", "رابط", "link", "url") else -1

        val startRow = if (hasHeader) headerRowIdx + 1 else 0
        val cTitle = if (titleIdx >= 0) titleIdx else 0
        val cType = if (typeIdx >= 0) typeIdx else if (hasHeader) -1 else 1
        val cDay = if (dayIdx >= 0) dayIdx else 2
        val cStart = if (startIdx >= 0) startIdx else if (hasHeader) -1 else 3
        val cEnd = if (endIdx >= 0) endIdx else if (hasHeader) -1 else 4
        val cLoc = if (locIdx >= 0) locIdx else if (hasHeader) -1 else 5
        val cInst = if (instIdx >= 0) instIdx else if (hasHeader) -1 else 6
        val cDept = if (deptIdx >= 0) deptIdx else if (hasHeader) -1 else 7
        val cYear = if (yearIdx >= 0) yearIdx else if (hasHeader) -1 else 8
        val cSec = if (secIdx >= 0) secIdx else if (hasHeader) -1 else 9
        val cUrl = if (urlIdx >= 0) urlIdx else -1

        var lastDayOfWeek: Int? = null
        val out = mutableListOf<ImportedScheduleRow>()
        for (i in startRow until rawRows.size) {
            val r = rawRows[i]
            if (isSummaryOrFooterRow(r)) continue
            val title = r.getOrNull(cTitle).orEmpty().trim()
            if (title.length < 2) continue
            val rawDay = r.getOrNull(cDay).orEmpty().trim()
            val explicitDay = if (rawDay.isNotBlank()) parseDayOfWeekOrNull(rawDay) else null
            if (explicitDay != null) {
                lastDayOfWeek = explicitDay
            } else if (rawDay.isNotBlank() && hasHeader) {
                continue
            }
            val dayOfWeek = explicitDay ?: lastDayOfWeek ?: if (hasHeader) continue else 0
            val sec = if (cSec >= 0) r.getOrNull(cSec)?.trim()?.takeIf { it.isNotBlank() }?.take(60) else null
            val rawType = if (cType >= 0) r.getOrNull(cType).orEmpty() else ""
            val locRaw = if (cLoc >= 0) r.getOrNull(cLoc).orEmpty().trim() else ""
            val itemType = if (rawType.isNotBlank()) {
                parseScheduleType(rawType)
            } else {
                inferSlotType(sec, title, locRaw)
            }
            val startTime = if (cStart >= 0) ArabicNormalizer.normalizeArabicDigits(r.getOrNull(cStart).orEmpty()).trim() else ""
            val endTime = if (cEnd >= 0) ArabicNormalizer.normalizeArabicDigits(r.getOrNull(cEnd).orEmpty()).trim() else ""
            val loc = locRaw.ifBlank { if (itemType == ScheduleItemType.SECTION) "معمل / سكشن" else "مدرج" }
            val inst = if (cInst >= 0) r.getOrNull(cInst)?.trim()?.takeIf { it.isNotBlank() }?.take(100) else null
            val dept = if (cDept >= 0) r.getOrNull(cDept)?.trim()?.takeIf { it.isNotBlank() }?.take(80) else null
            val year = if (cYear >= 0) r.getOrNull(cYear)?.trim()?.takeIf { it.isNotBlank() }?.take(40) else null
            val url = if (cUrl >= 0) r.getOrNull(cUrl)?.trim()?.takeIf { it.startsWith("https://") } else null
            out.add(
                ImportedScheduleRow(
                    title = title.take(120),
                    itemType = itemType,
                    dayOfWeek = dayOfWeek,
                    startTimeText = startTime.take(30),
                    endTimeText = endTime.take(30),
                    locationOrMode = loc.take(100),
                    instructorName = inst,
                    departmentName = dept,
                    academicYear = year,
                    sectionName = sec,
                    videoUrl = url
                )
            )
        }
        return out
    }

    fun parseTimetableInput(
        rawText: String,
        defaultDepartment: String = RenewableEnergyTimetablePreset.DEPARTMENT_NAME,
        defaultYear: String = RenewableEnergyTimetablePreset.ACADEMIC_YEAR,
        defaultSeason: String = RenewableEnergyTimetablePreset.ACADEMIC_SEASON,
        defaultSectionScope: String = RenewableEnergyTimetablePreset.SECTION_SCOPE
    ): ParsedTimetablePayload {
        val trimmed = rawText.trim().removePrefix("\uFEFF")
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseTimetableJsonText(trimmed, defaultDepartment, defaultYear, defaultSeason, defaultSectionScope)
        }
        val rows = parseCsvBytes(trimmed.toByteArray(Charsets.UTF_8))
        return parseTimetableFromRows(rows, defaultDepartment, defaultYear, defaultSeason, defaultSectionScope)
    }

    fun parseTimetableFromRows(
        rawRows: List<List<String>>,
        defaultDepartment: String = RenewableEnergyTimetablePreset.DEPARTMENT_NAME,
        defaultYear: String = RenewableEnergyTimetablePreset.ACADEMIC_YEAR,
        defaultSeason: String = RenewableEnergyTimetablePreset.ACADEMIC_SEASON,
        defaultSectionScope: String = RenewableEnergyTimetablePreset.SECTION_SCOPE
    ): ParsedTimetablePayload {
        val headerIdx = findScheduleHeaderRowIndex(rawRows)
        val bannerLines = if (headerIdx > 0) {
            rawRows.take(headerIdx).mapNotNull { row ->
                row.firstOrNull { it.isNotBlank() }?.trim()
            }
        } else {
            emptyList()
        }
        val parsedTitle = bannerLines.getOrNull(0)?.takeIf { it.length >= 4 }
            ?: "الجدول الدراسي — $defaultYear ($defaultDepartment)"
        val parsedSubtitle = bannerLines.getOrNull(1).orEmpty()

        val parsedRows = parseScheduleRows(rawRows).take(120)
        val inferredDept = parsedRows.firstNotNullOfOrNull { it.departmentName } ?: defaultDepartment
        val inferredYear = parsedRows.firstNotNullOfOrNull { it.academicYear } ?: defaultYear
        val nonAllScopes = parsedRows.mapNotNull { it.sectionName }
            .filter { ArabicNormalizer.normalizeSectionKey(it) != "ALL" }
            .distinct()
        val inferredSectionScope = when {
            nonAllScopes.size == 1 -> nonAllScopes.first()
            nonAllScopes.isNotEmpty() -> nonAllScopes.first()
            else -> defaultSectionScope
        }

        val slots = parsedRows.mapIndexed { idx, item ->
            val scopeText = item.sectionName?.takeIf { it.isNotBlank() } ?: "ALL"
            TimetableSlot(
                academicYear = item.academicYear ?: inferredYear,
                departmentName = item.departmentName ?: inferredDept,
                sectionScope = scopeText,
                sectionKey = ArabicNormalizer.normalizeSectionKey(scopeText),
                dayOfWeek = item.dayOfWeek,
                dayName = dayNameEnglish(item.dayOfWeek),
                slotType = item.itemType.name,
                subject = item.title,
                instructorName = item.instructorName.orEmpty().ifBlank { "-" },
                roomOrLab = item.locationOrMode.ifBlank { "-" },
                startTimeText = item.startTimeText,
                endTimeText = item.endTimeText,
                orderIndex = idx
            )
        }
        return ParsedTimetablePayload(
            title = parsedTitle.take(160),
            universitySubtitle = parsedSubtitle.take(180),
            departmentName = inferredDept.take(80),
            academicYear = inferredYear.take(40),
            academicSeason = defaultSeason.take(30),
            sectionScope = inferredSectionScope.take(60),
            entries = slots
        )
    }

    fun parseTimetableJsonText(
        rawJson: String,
        defaultDepartment: String = RenewableEnergyTimetablePreset.DEPARTMENT_NAME,
        defaultYear: String = RenewableEnergyTimetablePreset.ACADEMIC_YEAR,
        defaultSeason: String = RenewableEnergyTimetablePreset.ACADEMIC_SEASON,
        defaultSectionScope: String = RenewableEnergyTimetablePreset.SECTION_SCOPE
    ): ParsedTimetablePayload {
        val trimmed = rawJson.trim().removePrefix("\uFEFF")
        val rootObj: JSONObject?
        val arr: JSONArray
        if (trimmed.startsWith("[")) {
            rootObj = null
            arr = JSONArray(trimmed)
        } else {
            rootObj = JSONObject(trimmed)
            arr = rootObj.optJSONArray("entries")
                ?: rootObj.optJSONArray("periods")
                ?: rootObj.optJSONArray("slots")
                ?: rootObj.optJSONArray("schedule")
                ?: JSONArray()
        }
        val dept = rootObj?.optString("departmentName")?.takeIf { it.isNotBlank() } ?: defaultDepartment
        val year = rootObj?.optString("academicYear")?.takeIf { it.isNotBlank() } ?: defaultYear
        val season = rootObj?.optString("academicSeason")?.takeIf { it.isNotBlank() } ?: defaultSeason
        val rootSectionScope = rootObj?.optString("sectionScope")?.takeIf { it.isNotBlank() } ?: defaultSectionScope
        val title = rootObj?.optString("title")?.takeIf { it.isNotBlank() }
            ?: "الجدول الدراسي — $year ($dept)"
        val subtitle = rootObj?.optString("universitySubtitle").orEmpty()

        val slots = mutableListOf<TimetableSlot>()
        for (i in 0 until minOf(arr.length(), 120)) {
            val obj = arr.optJSONObject(i) ?: continue
            val subject = obj.optString("subject")
                .ifBlank { obj.optString("title") }
                .ifBlank { obj.optString("course") }
                .trim()
            if (subject.length < 2) continue
            val dayRaw = obj.opt("dayOfWeek")?.toString()
                ?.takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("dayName").ifBlank { obj.optString("day") }
            val dayIdx = parseDayOfWeek(dayRaw)
            val secScope = obj.optString("sectionScope")
                .ifBlank { obj.optString("sectionName") }
                .ifBlank { obj.optString("section") }
                .ifBlank { "ALL" }
                .trim()
            val instructor = obj.optString("instructorName")
                .ifBlank { obj.optString("instructor") }
                .ifBlank { obj.optString("doctor") }
                .trim()
                .ifBlank { "-" }
            val room = obj.optString("roomOrLab")
                .ifBlank { obj.optString("locationOrMode") }
                .ifBlank { obj.optString("room") }
                .ifBlank { obj.optString("hall") }
                .trim()
                .ifBlank { "-" }
            val rawType = obj.optString("slotType").ifBlank { obj.optString("type") }
            val slotType = if (rawType.isNotBlank()) parseScheduleType(rawType) else inferSlotType(secScope, subject, room)
            slots.add(
                TimetableSlot(
                    academicYear = obj.optString("academicYear").ifBlank { year }.take(40),
                    departmentName = obj.optString("departmentName").ifBlank { dept }.take(80),
                    sectionScope = secScope.take(60),
                    sectionKey = ArabicNormalizer.normalizeSectionKey(secScope),
                    dayOfWeek = dayIdx,
                    dayName = dayNameEnglish(dayIdx),
                    slotType = slotType.name,
                    subject = subject.take(120),
                    instructorName = instructor.take(100),
                    roomOrLab = room.take(100),
                    startTimeText = obj.optString("startTimeText").ifBlank { obj.optString("start") }.take(30),
                    endTimeText = obj.optString("endTimeText").ifBlank { obj.optString("end") }.take(30),
                    orderIndex = obj.optInt("orderIndex", i)
                )
            )
        }
        return ParsedTimetablePayload(
            title = title.take(160),
            universitySubtitle = subtitle.take(180),
            departmentName = dept.take(80),
            academicYear = year.take(40),
            academicSeason = season.take(30),
            sectionScope = rootSectionScope.take(60),
            entries = slots
        )
    }

    fun serializeTimetableToJson(timetable: ScheduleTimetable): String {
        fun esc(s: String): String = buildString(s.length + 8) {
            append('"')
            for (ch in s) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
            append('"')
        }
        return buildString {
            appendLine("{")
            appendLine("  \"title\": ${esc(timetable.title)},")
            if (timetable.universitySubtitle.isNotBlank()) {
                appendLine("  \"universitySubtitle\": ${esc(timetable.universitySubtitle)},")
            }
            appendLine("  \"departmentName\": ${esc(timetable.departmentName)},")
            appendLine("  \"academicYear\": ${esc(timetable.academicYear)},")
            appendLine("  \"academicSeason\": ${esc(timetable.academicSeason)},")
            appendLine("  \"sectionScope\": ${esc(timetable.sectionScope)},")
            appendLine("  \"entries\": [")
            timetable.entries.forEachIndexed { idx, slot ->
                appendLine("    {")
                appendLine("      \"academicYear\": ${esc(slot.academicYear)},")
                appendLine("      \"departmentName\": ${esc(slot.departmentName)},")
                appendLine("      \"sectionScope\": ${esc(slot.sectionScope)},")
                appendLine("      \"dayOfWeek\": ${slot.dayOfWeek},")
                appendLine("      \"dayName\": ${esc(slot.dayName)},")
                appendLine("      \"slotType\": ${esc(slot.slotType)},")
                appendLine("      \"subject\": ${esc(slot.subject)},")
                appendLine("      \"instructorName\": ${esc(slot.instructorName)},")
                append("      \"roomOrLab\": ${esc(slot.roomOrLab)}")
                if (slot.startTimeText.isNotBlank()) {
                    appendLine(",")
                    append("      \"startTimeText\": ${esc(slot.startTimeText)}")
                }
                if (slot.endTimeText.isNotBlank()) {
                    appendLine(",")
                    append("      \"endTimeText\": ${esc(slot.endTimeText)}")
                }
                appendLine()
                append("    }")
                if (idx < timetable.entries.lastIndex) append(",")
                appendLine()
            }
            appendLine("  ]")
            append("}")
        }
    }

    fun serializeTimetableToCsv(timetable: ScheduleTimetable): String = buildString {
        fun q(v: String): String = if (v.contains(',') || v.contains('"') || v.contains('\n')) {
            "\"${v.replace("\"", "\"\"")}\""
        } else {
            v
        }
        appendLine("${q(timetable.title)},,,,")
        if (timetable.universitySubtitle.isNotBlank()) {
            appendLine("${q(timetable.universitySubtitle)},,,,")
        }
        appendLine("اليوم,السكشن / النطاق,المادة / المعمل,المحاضر / المعيد,القاعة / المعمل")
        timetable.entries.forEach { slot ->
            appendLine("${q(slot.dayName)},${q(slot.sectionScope)},${q(slot.subject)},${q(slot.instructorName)},${q(slot.roomOrLab)}")
        }
        append("إجمالي الفترات الدراسية,,,,${timetable.entries.size} فترة دراسية")
    }

    private fun inferSlotType(sectionScope: String?, subject: String, location: String): ScheduleItemType {
        val secKey = ArabicNormalizer.normalizeSectionKey(sectionScope)
        val combined = ArabicNormalizer.normalizeArabicName("$subject $location")
        return when {
            secKey == "ALL" -> ScheduleItemType.LECTURE
            ArabicNormalizer.parseSectionRange(sectionScope) != null || secKey.startsWith("sec_") -> ScheduleItemType.SECTION
            combined.contains("lab") || combined.contains("معمل") -> ScheduleItemType.SECTION
            else -> ScheduleItemType.LECTURE
        }
    }

    private fun dayNameEnglish(dayOfWeek: Int): String = when (dayOfWeek) {
        0 -> "Saturday"
        1 -> "Sunday"
        2 -> "Monday"
        3 -> "Tuesday"
        4 -> "Wednesday"
        5 -> "Thursday"
        else -> "Friday"
    }

    private fun parseScheduleType(raw: String): ScheduleItemType {
        val norm = ArabicNormalizer.normalizeArabicName(raw)
        return when {
            norm.contains("سكشن") || norm.contains("معمل") || norm.contains("section") || norm.contains("lab") -> ScheduleItemType.SECTION
            norm.contains("اسينمنت") || norm.contains("تكليف") || norm.contains("واجب") || norm.contains("assignment") -> ScheduleItemType.ASSIGNMENT
            norm.contains("امتحان") || norm.contains("اختبار") || norm.contains("exam") || norm.contains("quiz") -> ScheduleItemType.EXAM
            else -> ScheduleItemType.LECTURE
        }
    }

    private fun parseDayOfWeekOrNull(raw: String): Int? {
        val norm = ArabicNormalizer.normalizeArabicName(raw)
        norm.toIntOrNull()?.let { if (it in 0..6) return it }
        return when {
            norm.contains("سبت") || norm.contains("sat") -> 0
            norm.contains("احد") || norm.contains("sun") -> 1
            norm.contains("اثنين") || norm.contains("mon") -> 2
            norm.contains("ثلاث") || norm.contains("tue") -> 3
            norm.contains("اربع") || norm.contains("wed") -> 4
            norm.contains("خميس") || norm.contains("thu") -> 5
            norm.contains("جمع") || norm.contains("fri") -> 6
            else -> null
        }
    }

    private fun parseDayOfWeek(raw: String): Int = parseDayOfWeekOrNull(raw) ?: 0

    fun writeXlsxFile(
        targetFile: File,
        sheetName: String,
        headers: List<String>,
        rows: List<List<String>>
    ): File {
        targetFile.parentFile?.mkdirs()
        val safeSheet = sheetName.replace(Regex("[\\\\/*?:\\[\\]]"), " ").trim().take(28).ifBlank { "Sheet1" }

        fun neutralizeFormula(raw: String): String {
            val trimmed = raw.trimStart()
            return if (trimmed.isNotEmpty() && trimmed[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                "'$raw"
            } else {
                raw
            }
        }

        fun escXml(raw: String): String = raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        fun colName(zeroBased: Int): String {
            var n = zeroBased + 1
            val sb = StringBuilder()
            while (n > 0) {
                val rem = (n - 1) % 26
                sb.append(('A'.code + rem).toChar())
                n = (n - 1) / 26
            }
            return sb.reverse().toString()
        }

        val allRows = listOf(headers) + rows
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("""<sheetData>""")
            allRows.forEachIndexed { rIdx, cols ->
                val rowNum = rIdx + 1
                val styleAttr = if (rIdx == 0) """ s="1"""" else ""
                append("""<row r="$rowNum">""")
                cols.forEachIndexed { cIdx, value ->
                    val ref = "${colName(cIdx)}$rowNum"
                    val safeVal = if (rIdx == 0) value else neutralizeFormula(value)
                    append("""<c r="$ref" t="inlineStr"$styleAttr><is><t xml:space="preserve">${escXml(safeVal)}</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="${escXml(safeSheet)}" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val workbookRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font></fonts>
<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF13172A"/></patternFill></fill></fills>
<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs>
</styleSheet>"""

        ZipOutputStream(FileOutputStream(targetFile)).use { zos ->
            fun addEntry(name: String, xml: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypesXml)
            addEntry("_rels/.rels", rootRelsXml)
            addEntry("xl/workbook.xml", workbookXml)
            addEntry("xl/_rels/workbook.xml.rels", workbookRelsXml)
            addEntry("xl/styles.xml", stylesXml)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        return targetFile
    }

    fun generateScheduleTemplateXlsx(context: Context): File {
        val dir = File(context.cacheDir, "shared_attachments").apply { mkdirs() }
        val file = File(dir, "unicore_schedule_template.xlsx")
        val headers = listOf("المادة", "النوع", "اليوم", "من", "إلى", "المدرج / المعمل", "المحاضر / المعيد", "القسم", "الفرقة", "السكشن")
        val rows = listOf(
            listOf("طاقة شمسية", "محاضرة", "السبت", "09:00", "11:00", "مدرج 1", "د. أحمد علي", "طاقة متجددة", "الفرقة الثالثة", "ALL"),
            listOf("تطبيقات دوائر قوى", "سكشن", "الأحد", "11:30", "01:00", "معمل 3", "م. سارة محمود", "طاقة متجددة", "الفرقة الثالثة", "سكشن 1")
        )
        writeXlsxFile(file, "Schedule", headers, rows)
        saveToDownloads(context, file)
        return file
    }

    fun generateRosterTemplateXlsx(context: Context): File {
        val dir = File(context.cacheDir, "shared_attachments").apply { mkdirs() }
        val file = File(dir, "unicore_student_roster_template.xlsx")
        val headers = listOf("كود الطالب", "اسم الطالب", "القسم", "الفرقة", "السكشن")
        val rows = listOf(
            listOf("2023001", "أحمد محمد علي", "طاقة متجددة", "الفرقة الثالثة", "سكشن 1"),
            listOf("2023002", "فاطمة حسن إبراهيم", "طاقة متجددة", "الفرقة الثالثة", "سكشن 2")
        )
        writeXlsxFile(file, "Roster", headers, rows)
        saveToDownloads(context, file)
        return file
    }

    fun generateAttendanceReportXlsx(
        context: Context,
        session: AttendanceSession,
        records: List<AttendanceRecord>,
        isArabic: Boolean
    ): File {
        val dir = File(context.cacheDir, "shared_attachments").apply { mkdirs() }
        val safeCourse = session.courseName.replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF_-]"), "_").take(24).ifBlank { "attendance" }
        val dateStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(session.startedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()))
        val file = File(dir, "UniCore_Attendance_${safeCourse}_$dateStamp.xlsx")

        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        val headers = if (isArabic) {
            listOf("كود الطالب", "اسم الطالب", "القسم", "السكشن", "المادة", "التاريخ", "وقت الحضور", "الحالة")
        } else {
            listOf("Student Code", "Student Name", "Department", "Section", "Course", "Date", "Check-in Time", "Status")
        }
        val rows = records.sortedBy { it.checkInMillis }.map { rec ->
            val ms = rec.checkInMillis.takeIf { it > 0L } ?: session.startedAtMillis
            val statusLabel = when (rec.status.uppercase(Locale.US)) {
                "LATE" -> if (isArabic) "متأخر" else "Late"
                "EXCUSED" -> if (isArabic) "بعذر" else "Excused"
                else -> if (isArabic) "حاضر" else "Present"
            }
            listOf(
                rec.studentCode.ifBlank { "-" },
                rec.studentName,
                rec.departmentName?.takeIf { it.isNotBlank() } ?: session.departmentName.orEmpty().ifBlank { "-" },
                rec.sectionName.ifBlank { session.sectionName.ifBlank { "-" } },
                session.courseName,
                dateFmt.format(Date(ms)),
                timeFmt.format(Date(ms)),
                statusLabel
            )
        }
        writeXlsxFile(file, "Attendance", headers, rows)
        saveToDownloads(context, file)
        return file
    }

    fun saveToDownloads(context: Context, sourceFile: File) {
        val xlsxMime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.Downloads.MIME_TYPE, xlsxMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/UniCore")
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { it.copyTo(out) }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val dl = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "UniCore")
                dl.mkdirs()
                sourceFile.copyTo(File(dl, sourceFile.name), overwrite = true)
            }
        }
    }

    fun launchEmailWithAttachment(
        context: Context,
        recipientEmail: String?,
        subject: String,
        body: String,
        attachmentFile: File
    ): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            attachmentFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            if (!recipientEmail.isNullOrBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
            }
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, subject).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun shareOrOpenXlsxFile(context: Context, file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
