package ir.mmd.dodota.ui.screens.accounts.scan

import kotlin.math.abs
import kotlin.math.max

/**
 * Pure Kotlin, Android-independent OCR parser for Iranian bank cards.
 * Handles Persian/Arabic digits, common OCR character confusions,
 * horizontal and vertical 4-block card layouts, Luhn verification,
 * ISO 7064 mod-97 Sheba validation, Jalali YY/MM expiry, CVV2, and optional account numbers.
 */
object CardTextParser {

    private val FALLBACK_BIN_PREFIXES_2 = setOf("62", "50", "58", "60", "63", "61", "99")

    private val CVV_LABEL_REGEX = Regex(
        pattern = """(?i)\b(?:cvv2|cwv2|cvvz|cvv|cvc2|cvc|ccv2)\b\s*[:\-]?\s*([0-9OoIl|SsBb]{3,4})?"""
    )

    private val EXP_LABEL_REGEX = Regex(
        pattern = """(?i)(?:exp\.?|valid(?:\s*thru)?|تاریخ(?:\s*انقضا)?|انقضا|الغاء|انتضا|اتقضا)"""
    )

    private val EXP_PAIR_REGEX = Regex(
        pattern = """([0-9OoIl|SsBb]{2,4})\s*[/\-\\.\s:]\s*([0-9OoIl|SsBb]{2,4})"""
    )

    private val EXP_SLASH_REGEX = Regex(
        pattern = """([0-9OoIl|SsBb]{2,4})\s*[/\-\\.]\s*([0-9OoIl|SsBb]{2,4})"""
    )

    private val SHEBA_CANDIDATE_REGEX = Regex(
        pattern = """(?i)\b([IiLl1|][Rr])\s*([0-9OoIl|SsBb\s\-]{24,36})"""
    )

    private val ACCOUNT_LABEL_REGEX = Regex(
        pattern = """(?:شماره\s*حساب|حساب)\s*[:\-]?\s*([0-9۰-۹٠-٩OoIl|SsBb.\-\s]{9,22})?"""
    )

    fun parse(
        blocks: List<OcrBlock>,
        knownBinPrefixes: Set<String> = emptySet(),
        rotationDegrees: Int = 0
    ): ScannedCard {
        if (blocks.isEmpty()) return ScannedCard()

        val allLines = blocks.flatMap { block ->
            if (block.lines.isNotEmpty()) block.lines
            else listOf(OcrLine(block.text, block.box))
        }

        val normalizedLines = allLines.map { line ->
            line.copy(text = normalizeDigits(line.text).replace('\u200C', ' ').trim())
        }.filter { it.text.isNotBlank() }

        val cardNumber = extractCardNumber(normalizedLines, blocks, knownBinPrefixes, rotationDegrees)
        val sheba = extractSheba(normalizedLines)
        val expiry = extractExpiry(normalizedLines, cardNumber, sheba)
        val cvv2 = extractCvv2(normalizedLines, cardNumber, sheba, expiry)
        val accountNumber = extractAccountNumber(normalizedLines, cardNumber, sheba)

        val confidence = buildConfidence(cardNumber, expiry, cvv2, sheba)

        return ScannedCard(
            cardNumber = cardNumber,
            expiryYear = expiry?.first.orEmpty(),
            expiryMonth = expiry?.second.orEmpty(),
            cvv2 = cvv2,
            sheba = sheba,
            accountNumber = accountNumber,
            confidence = confidence
        )
    }

    /**
     * Quick check whether a frame contains card-like digit groups even if Luhn didn't pass,
     * used to show a helpful hint after repeated failed reads.
     */
    fun containsPartialCardDigits(blocks: List<OcrBlock>): Boolean {
        val digitGroups = blocks.flatMap { block ->
            if (block.lines.isNotEmpty()) block.lines.map { it.text } else listOf(block.text)
        }.sumOf { raw ->
            Regex("""[0-9۰-۹٠-٩]{4}""").findAll(raw).count()
        }
        return digitGroups >= 2
    }

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun normalizeNumericToken(input: String): String {
        val digitsNormalized = normalizeDigits(input)
        val sb = StringBuilder(digitsNormalized.length)
        for (ch in digitsNormalized) {
            when (ch) {
                'O', 'o', 'Q', 'D' -> sb.append('0')
                'I', 'i', 'l', '|', '!' -> sb.append('1')
                'S', 's' -> sb.append('5')
                'B' -> sb.append('8')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun isValidLuhn(cardNumber: String): Boolean {
        if (cardNumber.length != 16 || !cardNumber.all { it.isDigit() }) return false
        var sum = 0
        var doubleDigit = false
        for (i in cardNumber.lastIndex downTo 0) {
            var digit = cardNumber[i] - '0'
            if (doubleDigit) {
                digit *= 2
                if (digit > 9) digit -= 9
            }
            sum += digit
            doubleDigit = !doubleDigit
        }
        return sum % 10 == 0
    }

    fun isValidSheba(sheba: String): Boolean {
        if (sheba.length != 26 || !sheba.startsWith("IR")) return false
        if (!sheba.drop(2).all { it.isDigit() }) return false
        val rearranged = sheba.drop(4) + sheba.take(4)
        var remainder = 0
        for (ch in rearranged) {
            val numeric = when {
                ch.isDigit() -> ch.toString()
                ch in 'A'..'Z' -> (ch - 'A' + 10).toString()
                else -> return false
            }
            for (d in numeric) {
                remainder = (remainder * 10 + (d - '0')) % 97
            }
        }
        return remainder == 1
    }

    private data class FourDigitToken(
        val digits: String,
        val box: OcrBox
    )

    private fun extractCardNumber(
        lines: List<OcrLine>,
        blocks: List<OcrBlock>,
        knownBinPrefixes: Set<String>,
        rotationDegrees: Int
    ): String {
        val candidates = linkedSetOf<String>()

        // 1. Single-line 16-digit matches (with or without spaces/dashes)
        for (line in lines) {
            val numeric = extractNumericCandidate(line.text)
            if (numeric.length == 16) {
                candidates.add(numeric)
            } else if (numeric.length > 16) {
                // Sliding window for noisy single line (skip Sheba lines that start with IR)
                if (!line.text.uppercase().contains("IR")) {
                    for (start in 0..(numeric.length - 16)) {
                        candidates.add(numeric.substring(start, start + 16))
                    }
                }
            }
        }

        // 2. Adjacent lines inside same block (e.g., vertical 4x4 card inside one OCR block)
        for (block in blocks) {
            if (block.lines.size >= 4) {
                val blockFourGroups = block.lines.mapNotNull { line ->
                    val clean = extractNumericCandidate(normalizeDigits(line.text))
                    if (clean.length == 4) clean else null
                }
                if (blockFourGroups.size >= 4) {
                    for (i in 0..(blockFourGroups.size - 4)) {
                        val joined = blockFourGroups.subList(i, i + 4).joinToString("")
                        candidates.add(joined)
                        if (rotationDegrees == 180 || rotationDegrees == 270) {
                            candidates.add(blockFourGroups.subList(i, i + 4).reversed().joinToString(""))
                        }
                    }
                }
            }
        }

        // 3. Geometric 4-digit token grouping across all lines/elements
        val tokens = collectFourDigitTokens(lines)
        if (tokens.size >= 4) {
            candidates.addAll(findHorizontalGroups(tokens, rotationDegrees))
            candidates.addAll(findVerticalGroups(tokens, rotationDegrees))
        }

        val luhnValid = candidates.filter { isValidLuhn(it) }
        if (luhnValid.isEmpty()) return ""

        // Rank: known BIN (8-digit then 6-digit) > fallback 2-digit prefix
        val bestKnown = luhnValid.firstOrNull { matchesKnownBin(it, knownBinPrefixes) }
        if (bestKnown != null) return bestKnown

        val bestFallback = luhnValid.firstOrNull { candidate ->
            FALLBACK_BIN_PREFIXES_2.any { candidate.startsWith(it) }
        }
        return bestFallback.orEmpty()
    }

    private fun extractNumericCandidate(raw: String): String {
        val compact = raw.replace(Regex("""[\s\-–—.]"""), "")
        if (compact.isEmpty()) return ""
        // Only apply letter->digit normalization when token is predominantly numeric/card-like
        val digitCount = compact.count { it.isDigit() }
        val confusableCount = compact.count { it in "OoQDIil|!SsB" }
        if (digitCount + confusableCount != compact.length) {
            // Try matching a 16-char numeric-like substring inside the line
            val match = Regex("""(?:[0-9OoQDIil|!SsB][\s\-–—.]*){16}""").find(raw)
                ?: return compact.filter { it.isDigit() }
            val sub = match.value.replace(Regex("""[\s\-–—.]"""), "")
            val subDigits = sub.count { it.isDigit() }
            return if (subDigits >= 12) normalizeNumericToken(sub).filter { it.isDigit() } else ""
        }
        return if (digitCount >= (compact.length * 0.7)) {
            normalizeNumericToken(compact).filter { it.isDigit() }
        } else {
            ""
        }
    }

    private fun collectFourDigitTokens(lines: List<OcrLine>): List<FourDigitToken> {
        val tokens = mutableListOf<FourDigitToken>()
        for (line in lines) {
            val fromElements = if (line.elements.isNotEmpty()) {
                line.elements.mapNotNull { elem ->
                    val cleaned = normalizeFourDigitToken(normalizeDigits(elem.text))
                    if (cleaned != null) FourDigitToken(cleaned, elem.box) else null
                }
            } else {
                emptyList()
            }

            if (fromElements.isNotEmpty()) {
                tokens.addAll(fromElements)
            } else {
                val cleanedLine = normalizeFourDigitToken(line.text)
                if (cleanedLine != null) {
                    tokens.add(FourDigitToken(cleanedLine, line.box))
                }
            }
        }
        return tokens
    }

    private fun normalizeFourDigitToken(raw: String): String? {
        val stripped = raw.trim().replace(Regex("""[\s\-–—]"""), "")
        if (stripped.length != 4) return null
        val digitCount = stripped.count { it.isDigit() }
        if (digitCount < 3) return null
        val normalized = normalizeNumericToken(stripped)
        return if (normalized.length == 4 && normalized.all { it.isDigit() }) normalized else null
    }

    private fun findHorizontalGroups(
        tokens: List<FourDigitToken>,
        rotationDegrees: Int
    ): List<String> {
        val results = mutableListOf<String>()
        val used = mutableSetOf<Int>()
        for (i in tokens.indices) {
            if (i in used || tokens[i].box.isEmpty) continue
            val seed = tokens[i]
            val toleranceY = max(18f, seed.box.height * 0.9f)
            val row = tokens.filter { token ->
                !token.box.isEmpty && abs(token.box.centerY - seed.box.centerY) <= toleranceY
            }.sortedBy { it.box.centerX }

            if (row.size >= 4) {
                for (start in 0..(row.size - 4)) {
                    val slice = row.subList(start, start + 4)
                    results.add(slice.joinToString("") { it.digits })
                    if (rotationDegrees == 180 || rotationDegrees == 270) {
                        results.add(slice.reversed().joinToString("") { it.digits })
                    }
                }
            }
            used.add(i)
        }
        return results
    }

    private fun findVerticalGroups(
        tokens: List<FourDigitToken>,
        rotationDegrees: Int
    ): List<String> {
        val results = mutableListOf<String>()
        val used = mutableSetOf<Int>()
        for (i in tokens.indices) {
            if (i in used || tokens[i].box.isEmpty) continue
            val seed = tokens[i]
            val toleranceX = max(28f, seed.box.width * 0.85f)
            val col = tokens.filter { token ->
                !token.box.isEmpty && abs(token.box.centerX - seed.box.centerX) <= toleranceX
            }.sortedBy { it.box.centerY }

            if (col.size >= 4) {
                for (start in 0..(col.size - 4)) {
                    val slice = col.subList(start, start + 4)
                    results.add(slice.joinToString("") { it.digits })
                    if (rotationDegrees == 180 || rotationDegrees == 270) {
                        results.add(slice.reversed().joinToString("") { it.digits })
                    }
                }
            }
            used.add(i)
        }
        return results
    }

    private fun matchesKnownBin(cardNumber: String, knownBinPrefixes: Set<String>): Boolean {
        if (knownBinPrefixes.isEmpty()) return false
        val p8 = cardNumber.take(8)
        val p6 = cardNumber.take(6)
        return p8 in knownBinPrefixes || p6 in knownBinPrefixes
    }

    private fun extractSheba(lines: List<OcrLine>): String {
        // Check single lines first, then concatenated pairs of adjacent lines
        val searchPool = buildList {
            lines.forEach { add(it.text) }
            for (i in 0 until lines.size - 1) {
                add(lines[i].text + lines[i + 1].text)
            }
        }

        for (raw in searchPool) {
            val cleanedSpace = raw.replace("شبا", " ").replace(":", " ")
            for (match in SHEBA_CANDIDATE_REGEX.findAll(cleanedSpace)) {
                val tailRaw = match.groupValues[2].replace(Regex("""[\s\-–—]"""), "")
                val normalizedTail = normalizeNumericToken(tailRaw).filter { it.isDigit() }
                if (normalizedTail.length >= 24) {
                    val candidate = "IR" + normalizedTail.take(24)
                    if (isValidSheba(candidate)) return candidate
                }
            }

            // Fallback: compact check where IR is attached to digits with zero spaces
            val compact = raw.replace(Regex("""[\s\-–—:]"""), "")
            val irIdx = Regex("""(?i)(?:IR|lR|1R|\|R)""").find(compact)
            if (irIdx != null && compact.length - irIdx.range.first >= 26) {
                val afterPrefix = compact.substring(irIdx.range.first + 2)
                val normalizedTail = normalizeNumericToken(afterPrefix).take(24)
                if (normalizedTail.length == 24 && normalizedTail.all { it.isDigit() }) {
                    val candidate = "IR$normalizedTail"
                    if (isValidSheba(candidate)) return candidate
                }
            }
        }
        return ""
    }

    private fun extractExpiry(
        lines: List<OcrLine>,
        cardNumber: String,
        sheba: String
    ): Pair<String, String>? {
        // 1. Labeled lines (same line or immediately following line)
        for (i in lines.indices) {
            val lineText = lines[i].text
            if (EXP_LABEL_REGEX.containsMatchIn(lineText)) {
                parseExpiryFromText(lineText, requireSlash = false)?.let { return it }
                if (i + 1 < lines.size) {
                    parseExpiryFromText(lines[i + 1].text, requireSlash = false)?.let { return it }
                }
            }
        }

        // 2. Unlabeled slash/dash pattern (strictly excludes card & Sheba digits)
        for (line in lines) {
            val text = line.text
            if (text.uppercase().contains("IR")) continue
            val compactDigits = normalizeNumericToken(text).filter { it.isDigit() }
            if (cardNumber.isNotEmpty() && compactDigits.contains(cardNumber)) continue
            if (sheba.isNotEmpty() && compactDigits.length >= 16 && sheba.contains(compactDigits)) continue

            for (match in EXP_SLASH_REGEX.findAll(text)) {
                val pair = validateJalaliExpiry(match.groupValues[1], match.groupValues[2])
                if (pair != null) return pair
            }
        }
        return null
    }

    private fun parseExpiryFromText(text: String, requireSlash: Boolean): Pair<String, String>? {
        val regex = if (requireSlash) EXP_SLASH_REGEX else EXP_PAIR_REGEX
        for (match in regex.findAll(text)) {
            validateJalaliExpiry(match.groupValues[1], match.groupValues[2])?.let { return it }
        }
        return null
    }

    /**
     * Validates a Jalali year/month pair.
     * Supports 4-digit year (1400..1420) or 2-digit year (00..20), month 01..12.
     * When both numbers are <= 12, follows Iranian card order YY/MM (first = year, second = month).
     * Returns (expiryYear2Digits, expiryMonth2Digits).
     */
    private fun validateJalaliExpiry(firstRaw: String, secondRaw: String): Pair<String, String>? {
        val firstStr = normalizeNumericToken(firstRaw).filter { it.isDigit() }
        val secondStr = normalizeNumericToken(secondRaw).filter { it.isDigit() }
        if (firstStr.isEmpty() || secondStr.isEmpty()) return null

        val first = firstStr.toIntOrNull() ?: return null
        val second = secondStr.toIntOrNull() ?: return null

        val isFirstFullYear = first in 1400..1420
        val isSecondFullYear = second in 1400..1420

        val (year2, month) = when {
            isFirstFullYear && second in 1..12 -> (first % 100) to second
            isSecondFullYear && first in 1..12 -> (second % 100) to first
            firstStr.length == 2 && secondStr.length == 2 -> {
                when {
                    first > 12 && first in 0..20 && second in 1..12 -> first to second
                    second > 12 && second in 0..20 && first in 1..12 -> second to first
                    first in 0..12 && second in 1..12 -> first to second // Iranian default YY/MM
                    else -> return null
                }
            }
            else -> return null
        }

        if (year2 !in 0..20 || month !in 1..12) return null
        return year2.toString().padStart(2, '0') to month.toString().padStart(2, '0')
    }

    private fun extractCvv2(
        lines: List<OcrLine>,
        cardNumber: String,
        sheba: String,
        expiry: Pair<String, String>?
    ): String {
        val forbiddenStrings = buildSet {
            if (cardNumber.length == 16) {
                add(cardNumber)
                cardNumber.chunked(4).forEach { add(it) }
            }
            if (sheba.length == 26) add(sheba.drop(2))
            if (expiry != null) {
                add(expiry.first + expiry.second)
                add(expiry.second + expiry.first)
            }
        }

        for (i in lines.indices) {
            val lineText = lines[i].text
            val match = CVV_LABEL_REGEX.find(lineText) ?: continue

            val inlineCandidate = match.groupValues.getOrNull(1).orEmpty()
            if (inlineCandidate.isNotEmpty()) {
                val cleaned = normalizeNumericToken(inlineCandidate).filter { it.isDigit() }
                if (isAcceptableCvv2(cleaned, forbiddenStrings, cardNumber, sheba)) {
                    return cleaned
                }
            }

            // Look for 3-4 digits elsewhere on the same line after removing the label itself
            val remainder = lineText.removeRange(match.range)
            Regex("""[0-9OoIl|SsBb]{3,4}""").findAll(remainder).forEach { numMatch ->
                val cleaned = normalizeNumericToken(numMatch.value).filter { it.isDigit() }
                if (isAcceptableCvv2(cleaned, forbiddenStrings, cardNumber, sheba)) {
                    return cleaned
                }
            }

            // Look on the next line (common when label sits above digits)
            if (i + 1 < lines.size) {
                val nextLine = lines[i + 1].text
                if (!nextLine.uppercase().contains("IR")) {
                    Regex("""\b([0-9OoIl|SsBb]{3,4})\b""").findAll(nextLine).forEach { numMatch ->
                        val cleaned = normalizeNumericToken(numMatch.value).filter { it.isDigit() }
                        if (isAcceptableCvv2(cleaned, forbiddenStrings, cardNumber, sheba)) {
                            return cleaned
                        }
                    }
                }
            }
        }
        return ""
    }

    private fun isAcceptableCvv2(
        candidate: String,
        forbiddenExact: Set<String>,
        cardNumber: String,
        sheba: String
    ): Boolean {
        if (candidate.length !in 3..4 || !candidate.all { it.isDigit() }) return false
        if (candidate in forbiddenExact) return false
        if (cardNumber.isNotEmpty() && cardNumber.contains(candidate) && candidate.length == 4) return false
        if (sheba.isNotEmpty() && candidate.length == 4 && sheba.contains(candidate)) return false
        return true
    }

    private fun extractAccountNumber(
        lines: List<OcrLine>,
        cardNumber: String,
        sheba: String
    ): String? {
        for (i in lines.indices) {
            val lineText = lines[i].text
            val match = ACCOUNT_LABEL_REGEX.find(lineText) ?: continue

            val searchTexts = buildList {
                match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { add(it) }
                add(lineText.removeRange(match.range))
                if (i + 1 < lines.size) add(lines[i + 1].text)
            }

            for (text in searchTexts) {
                if (text.uppercase().contains("IR")) continue
                val digits = normalizeNumericToken(text).filter { it.isDigit() }
                if (digits.length in 9..13 &&
                    (cardNumber.isEmpty() || !cardNumber.contains(digits)) &&
                    (sheba.isEmpty() || digits != sheba.drop(2))
                ) {
                    return digits
                }
            }
        }
        return null
    }

    private fun buildConfidence(
        cardNumber: String,
        expiry: Pair<String, String>?,
        cvv2: String,
        sheba: String
    ): Float {
        var score = 0f
        if (cardNumber.length == 16) score += 0.55f
        if (expiry != null) score += 0.20f
        if (cvv2.length in 3..4) score += 0.15f
        if (sheba.length == 26) score += 0.10f
        return score.coerceIn(0f, 1f)
    }
}
