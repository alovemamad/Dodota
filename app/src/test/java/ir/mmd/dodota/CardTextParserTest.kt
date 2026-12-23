package ir.mmd.dodota

import ir.mmd.dodota.ui.screens.accounts.scan.CardScanAccumulator
import ir.mmd.dodota.ui.screens.accounts.scan.CardTextParser
import ir.mmd.dodota.ui.screens.accounts.scan.OcrBlock
import ir.mmd.dodota.ui.screens.accounts.scan.OcrBox
import ir.mmd.dodota.ui.screens.accounts.scan.OcrElement
import ir.mmd.dodota.ui.screens.accounts.scan.OcrLine
import ir.mmd.dodota.ui.screens.accounts.scan.ScannedCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTextParserTest {

    private val testBins = setOf("610433", "589210", "603799", "62198619")

    private fun buildValidDummySheba(bban22: String): String {
        val rearranged = bban22 + "182700" // IR00
        var rem = 0
        for (ch in rearranged) {
            rem = (rem * 10 + (ch - '0')) % 97
        }
        val check = (98 - rem).toString().padStart(2, '0')
        return "IR$check$bban22"
    }

    @Test
    fun parseHorizontalCard_extractsNumberExpiryAndCvv2() {
        val blocks = listOf(
            OcrBlock(
                text = "6104 3398 7654 3210",
                box = OcrBox(20, 100, 420, 140),
                lines = listOf(
                    OcrLine(
                        text = "6104 3398 7654 3210",
                        box = OcrBox(20, 100, 420, 140),
                        elements = listOf(
                            OcrElement("6104", OcrBox(20, 100, 100, 140)),
                            OcrElement("3398", OcrBox(120, 100, 200, 140)),
                            OcrElement("7654", OcrBox(220, 100, 300, 140)),
                            OcrElement("3210", OcrBox(320, 100, 400, 140))
                        )
                    )
                )
            ),
            OcrBlock(
                text = "EXP 08/08\nCVV2: 123",
                box = OcrBox(20, 180, 380, 240),
                lines = listOf(
                    OcrLine("EXP 08/08", OcrBox(20, 180, 160, 210)),
                    OcrLine("CVV2: 123", OcrBox(240, 180, 380, 210))
                )
            )
        )

        val result = CardTextParser.parse(blocks, knownBinPrefixes = testBins)
        assertEquals("6104339876543210", result.cardNumber)
        assertEquals("08", result.expiryYear)
        assertEquals("08", result.expiryMonth)
        assertEquals("123", result.cvv2)
        assertTrue(result.confidence >= 0.85f)
    }

    @Test
    fun parseVerticalFourLineCard_extractsNumberJalali4DigitExpiryAndCvv2() {
        val blocks = listOf(
            OcrBlock(
                text = "5892\n1024\n6813\n5797",
                box = OcrBox(140, 80, 260, 280),
                lines = listOf(
                    OcrLine("5892", OcrBox(140, 80, 260, 120)),
                    OcrLine("1024", OcrBox(140, 130, 260, 170)),
                    OcrLine("6813", OcrBox(140, 180, 260, 220)),
                    OcrLine("5797", OcrBox(140, 230, 260, 270))
                )
            ),
            OcrBlock(
                text = "EXP 1410/01\nCVV2 456",
                box = OcrBox(80, 320, 320, 390),
                lines = listOf(
                    OcrLine("EXP 1410/01", OcrBox(80, 320, 260, 350)),
                    OcrLine("CVV2 456", OcrBox(80, 355, 220, 385))
                )
            )
        )

        val result = CardTextParser.parse(blocks, knownBinPrefixes = testBins)
        assertEquals("5892102468135797", result.cardNumber)
        assertEquals("10", result.expiryYear)
        assertEquals("01", result.expiryMonth)
        assertEquals("456", result.cvv2)
    }

    @Test
    fun parsePersianDigits_normalizesAllFields() {
        val blocks = listOf(
            OcrBlock(
                text = "۶۱۰۴ ۳۳۹۸ ۷۶۵۴ ۳۲۱۰",
                box = OcrBox(10, 100, 410, 140),
                lines = listOf(
                    OcrLine("۶۱۰۴ ۳۳۹۸ ۷۶۵۴ ۳۲۱۰", OcrBox(10, 100, 410, 140)),
                    OcrLine("تاریخ انقضا: ۰۸/۰۵", OcrBox(10, 160, 220, 190)),
                    OcrLine("CVV2: ۴۵۶", OcrBox(250, 160, 390, 190))
                )
            )
        )

        val result = CardTextParser.parse(blocks, knownBinPrefixes = testBins)
        assertEquals("6104339876543210", result.cardNumber)
        assertEquals("08", result.expiryYear)
        assertEquals("05", result.expiryMonth)
        assertEquals("456", result.cvv2)
    }

    @Test
    fun parseOcrErrors_fixesCommonConfusions() {
        val validSheba = buildValidDummySheba("0150000000000000000123")
        val noisySheba = "lR" + validSheba.drop(2).replace('0', 'O')

        val blocks = listOf(
            OcrBlock(
                text = "61O4 3398 7654 321O",
                box = OcrBox(10, 60, 410, 100),
                lines = listOf(
                    OcrLine("61O4 3398 7654 321O", OcrBox(10, 60, 410, 100)),
                    OcrLine(noisySheba, OcrBox(10, 110, 410, 140)),
                    OcrLine("CVVZ: 789", OcrBox(10, 160, 160, 190)),
                    OcrLine("الغاء 1409/03", OcrBox(200, 160, 380, 190))
                )
            )
        )

        val result = CardTextParser.parse(blocks, knownBinPrefixes = testBins)
        assertEquals("6104339876543210", result.cardNumber)
        assertEquals(validSheba, result.sheba)
        assertEquals("789", result.cvv2)
        assertEquals("09", result.expiryYear)
        assertEquals("03", result.expiryMonth)
    }

    @Test
    fun parseInvalidLuhn_rejectsCardNumber() {
        assertFalse(CardTextParser.isValidLuhn("6104339876543211"))

        val blocks = listOf(
            OcrBlock(
                text = "6104 3398 7654 3211",
                box = OcrBox(10, 100, 410, 140),
                lines = listOf(
                    OcrLine("6104 3398 7654 3211", OcrBox(10, 100, 410, 140))
                )
            )
        )

        val result = CardTextParser.parse(blocks, knownBinPrefixes = testBins)
        assertEquals("", result.cardNumber)
        assertFalse(result.hasCardNumber)
    }

    @Test
    fun parseInvalidShebaAndUnlabeledCvv_areRejected() {
        val validSheba = buildValidDummySheba("0150000000000000000123")
        val corruptedCheck = if (validSheba.substring(2, 4) == "00") "99" else "00"
        val invalidSheba = "IR$corruptedCheck${validSheba.drop(4)}"

        assertTrue(CardTextParser.isValidSheba(validSheba))
        assertFalse(CardTextParser.isValidSheba(invalidSheba))

        val blocks = listOf(
            OcrBlock(
                text = invalidSheba,
                box = OcrBox(10, 100, 410, 140),
                lines = listOf(
                    OcrLine(invalidSheba, OcrBox(10, 100, 410, 140)),
                    OcrLine("شعبه 999", OcrBox(10, 150, 200, 180))
                )
            )
        )

        val result = CardTextParser.parse(blocks, knownBinPrefixes = testBins)
        assertEquals("", result.sheba)
        assertEquals("", result.cvv2)
        assertNull(result.accountNumber)
    }

    @Test
    fun parseAccountNumber_onlyWhenLabeled() {
        val blocks = listOf(
            OcrBlock(
                text = "شماره حساب: 1234567890",
                box = OcrBox(10, 100, 380, 140),
                lines = listOf(
                    OcrLine("شماره حساب: 1234567890", OcrBox(10, 100, 380, 140))
                )
            )
        )
        val result = CardTextParser.parse(blocks, knownBinPrefixes = testBins)
        assertEquals("1234567890", result.accountNumber)
    }

    @Test
    fun accumulator_requiresThreeMatchingFramesAndMergesFrontBack() {
        val acc = CardScanAccumulator(windowSize = 5, confirmThreshold = 3)
        val front = ScannedCard(cardNumber = "6104339876543210", expiryYear = "08", expiryMonth = "08")
        val back = ScannedCard(cvv2 = "123", sheba = buildValidDummySheba("0150000000000000000123"))

        assertFalse(acc.addFrame(front).isCardConfirmed)
        assertFalse(acc.addFrame(front).isCardConfirmed)
        val afterFront3 = acc.addFrame(front)
        assertTrue(afterFront3.hasFrontComplete)
        assertEquals("6104339876543210", afterFront3.confirmed.cardNumber)
        assertFalse(afterFront3.isCvv2Confirmed)

        // Flip to back: front fields remain locked while back fields vote in
        acc.addFrame(back)
        acc.addFrame(back)
        val afterBack3 = acc.addFrame(back)
        assertTrue(afterBack3.isCardConfirmed)
        assertTrue(afterBack3.isExpiryConfirmed)
        assertTrue(afterBack3.isCvv2Confirmed)
        assertTrue(afterBack3.isShebaConfirmed)
        assertEquals("6104339876543210", afterBack3.confirmed.cardNumber)
        assertEquals("123", afterBack3.confirmed.cvv2)
        assertEquals(back.sheba, afterBack3.confirmed.sheba)
    }
}
