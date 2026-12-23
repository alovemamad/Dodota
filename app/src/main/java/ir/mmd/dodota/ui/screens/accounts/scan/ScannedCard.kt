package ir.mmd.dodota.ui.screens.accounts.scan

data class OcrBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val isEmpty: Boolean get() = width <= 0 || height <= 0

    fun containsCenter(other: OcrBox): Boolean {
        if (isEmpty || other.isEmpty) return false
        return other.centerX >= left && other.centerX <= right &&
            other.centerY >= top && other.centerY <= bottom
    }
}

data class OcrElement(
    val text: String,
    val box: OcrBox
)

data class OcrLine(
    val text: String,
    val box: OcrBox,
    val elements: List<OcrElement> = emptyList()
)

data class OcrBlock(
    val text: String,
    val box: OcrBox,
    val lines: List<OcrLine> = emptyList()
)

data class ScannedCard(
    val cardNumber: String = "",
    val expiryYear: String = "",
    val expiryMonth: String = "",
    val cvv2: String = "",
    val sheba: String = "",
    val accountNumber: String? = null,
    val holderName: String? = null,
    val confidence: Float = 0f
) {
    val hasCardNumber: Boolean get() = cardNumber.length == 16
    val hasExpiry: Boolean get() = expiryYear.length == 2 && expiryMonth.length == 2
    val hasCvv2: Boolean get() = cvv2.length in 3..4
    val hasSheba: Boolean get() = sheba.length == 26
    val hasAccountNumber: Boolean get() = !accountNumber.isNullOrBlank()
    val hasAnyField: Boolean get() = hasCardNumber || hasExpiry || hasCvv2 || hasSheba || hasAccountNumber
}

data class CardScanProgress(
    val confirmed: ScannedCard = ScannedCard(),
    val isCardConfirmed: Boolean = false,
    val isExpiryConfirmed: Boolean = false,
    val isCvv2Confirmed: Boolean = false,
    val isShebaConfirmed: Boolean = false,
    val isAccountConfirmed: Boolean = false,
    val sawPartialDigits: Boolean = false
) {
    val hasFrontComplete: Boolean get() = isCardConfirmed && isExpiryConfirmed
    val hasAnyConfirmed: Boolean get() = isCardConfirmed || isExpiryConfirmed || isCvv2Confirmed || isShebaConfirmed || isAccountConfirmed
}

/**
 * Multi-frame voting accumulator.
 * Confirms each field independently when the same normalized value appears
 * at least [confirmThreshold] times inside the last [windowSize] frames.
 * Once a field is confirmed, it stays locked so front & back scans merge safely.
 */
class CardScanAccumulator(
    private val windowSize: Int = 5,
    private val confirmThreshold: Int = 3
) {
    private val cardHistory = ArrayDeque<String>()
    private val expiryHistory = ArrayDeque<Pair<String, String>>()
    private val cvv2History = ArrayDeque<String>()
    private val shebaHistory = ArrayDeque<String>()
    private val accountHistory = ArrayDeque<String>()

    private var confirmedCard: String = ""
    private var confirmedExpiryYear: String = ""
    private var confirmedExpiryMonth: String = ""
    private var confirmedCvv2: String = ""
    private var confirmedSheba: String = ""
    private var confirmedAccount: String? = null
    private var confirmedHolder: String? = null
    private var sawPartialDigits: Boolean = false

    fun addFrame(card: ScannedCard, partialDigitsDetected: Boolean = false): CardScanProgress {
        if (partialDigitsDetected) {
            sawPartialDigits = true
        }

        if (confirmedCard.isEmpty() && card.hasCardNumber) {
            pushAndVote(cardHistory, card.cardNumber)?.let { confirmedCard = it }
        }

        if (confirmedExpiryYear.isEmpty() && card.hasExpiry) {
            val pair = card.expiryYear to card.expiryMonth
            pushAndVote(expiryHistory, pair)?.let {
                confirmedExpiryYear = it.first
                confirmedExpiryMonth = it.second
            }
        }

        if (confirmedCvv2.isEmpty() && card.hasCvv2) {
            pushAndVote(cvv2History, card.cvv2)?.let { confirmedCvv2 = it }
        }

        if (confirmedSheba.isEmpty() && card.hasSheba) {
            pushAndVote(shebaHistory, card.sheba)?.let { confirmedSheba = it }
        }

        if (confirmedAccount.isNullOrEmpty() && !card.accountNumber.isNullOrBlank()) {
            pushAndVote(accountHistory, card.accountNumber)?.let { confirmedAccount = it }
        }

        if (confirmedHolder.isNullOrBlank() && !card.holderName.isNullOrBlank()) {
            confirmedHolder = card.holderName
        }

        return currentProgress()
    }

    /**
     * Merges a single still photo (e.g., from the system Photo Picker) where
     * multi-frame voting is not possible. Only already-validated fields are kept.
     */
    fun mergeSingleImage(card: ScannedCard): CardScanProgress {
        if (confirmedCard.isEmpty() && card.hasCardNumber) {
            confirmedCard = card.cardNumber
        }
        if (confirmedExpiryYear.isEmpty() && card.hasExpiry) {
            confirmedExpiryYear = card.expiryYear
            confirmedExpiryMonth = card.expiryMonth
        }
        if (confirmedCvv2.isEmpty() && card.hasCvv2) {
            confirmedCvv2 = card.cvv2
        }
        if (confirmedSheba.isEmpty() && card.hasSheba) {
            confirmedSheba = card.sheba
        }
        if (confirmedAccount.isNullOrEmpty() && !card.accountNumber.isNullOrBlank()) {
            confirmedAccount = card.accountNumber
        }
        if (confirmedHolder.isNullOrBlank() && !card.holderName.isNullOrBlank()) {
            confirmedHolder = card.holderName
        }
        return currentProgress()
    }

    fun currentProgress(): CardScanProgress {
        val card = ScannedCard(
            cardNumber = confirmedCard,
            expiryYear = confirmedExpiryYear,
            expiryMonth = confirmedExpiryMonth,
            cvv2 = confirmedCvv2,
            sheba = confirmedSheba,
            accountNumber = confirmedAccount,
            holderName = confirmedHolder,
            confidence = computeConfidence()
        )
        return CardScanProgress(
            confirmed = card,
            isCardConfirmed = confirmedCard.length == 16,
            isExpiryConfirmed = confirmedExpiryYear.length == 2 && confirmedExpiryMonth.length == 2,
            isCvv2Confirmed = confirmedCvv2.length in 3..4,
            isShebaConfirmed = confirmedSheba.length == 26,
            isAccountConfirmed = !confirmedAccount.isNullOrBlank(),
            sawPartialDigits = sawPartialDigits
        )
    }

    fun reset() {
        cardHistory.clear()
        expiryHistory.clear()
        cvv2History.clear()
        shebaHistory.clear()
        accountHistory.clear()
        confirmedCard = ""
        confirmedExpiryYear = ""
        confirmedExpiryMonth = ""
        confirmedCvv2 = ""
        confirmedSheba = ""
        confirmedAccount = null
        confirmedHolder = null
        sawPartialDigits = false
    }

    private fun <T> pushAndVote(queue: ArrayDeque<T>, value: T): T? {
        queue.addLast(value)
        while (queue.size > windowSize) {
            queue.removeFirst()
        }
        val counts = mutableMapOf<T, Int>()
        for (item in queue) {
            counts[item] = (counts[item] ?: 0) + 1
        }
        return counts.entries.firstOrNull { it.value >= confirmThreshold }?.key
    }

    private fun computeConfidence(): Float {
        var score = 0f
        if (confirmedCard.length == 16) score += 0.55f
        if (confirmedExpiryYear.length == 2 && confirmedExpiryMonth.length == 2) score += 0.20f
        if (confirmedCvv2.length in 3..4) score += 0.15f
        if (confirmedSheba.length == 26) score += 0.10f
        return score.coerceIn(0f, 1f)
    }
}
