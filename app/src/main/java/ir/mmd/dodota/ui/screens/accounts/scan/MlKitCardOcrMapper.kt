package ir.mmd.dodota.ui.screens.accounts.scan

import android.content.Context
import android.graphics.Rect
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import ir.mmd.dodota.ui.screens.accounts.IranianBanksCatalog

object MlKitCardOcrMapper {

    val knownBinPrefixes: Set<String> by lazy {
        IranianBanksCatalog.banks.flatMap { it.binPrefixes }.toSet()
    }

    /**
     * Converts ML Kit [Text] to Android-independent [OcrBlock] models.
     * Optionally filters lines to those whose center falls inside [roiBox].
     * Never logs or persists recognized text.
     */
    fun toOcrBlocks(visionText: Text, roiBox: OcrBox? = null): List<OcrBlock> {
        return visionText.textBlocks.mapNotNull { block ->
            val lines = block.lines.mapNotNull { line ->
                val lineBox = line.boundingBox?.toOcrBox() ?: OcrBox(0, 0, 0, 0)
                if (roiBox != null && !roiBox.isEmpty && !lineBox.isEmpty && !roiBox.containsCenter(lineBox)) {
                    return@mapNotNull null
                }
                val elements = line.elements.map { element ->
                    OcrElement(
                        text = element.text,
                        box = element.boundingBox?.toOcrBox() ?: OcrBox(0, 0, 0, 0)
                    )
                }
                OcrLine(
                    text = line.text,
                    box = lineBox,
                    elements = elements
                )
            }
            if (lines.isEmpty()) return@mapNotNull null
            val blockBox = block.boundingBox?.toOcrBox() ?: OcrBox(0, 0, 0, 0)
            OcrBlock(
                text = lines.joinToString("\n") { it.text },
                box = blockBox,
                lines = lines
            )
        }
    }

    /**
     * Computes a generous card-proportioned ROI rectangle centered in the analyzed image.
     */
    fun computeCardRoi(imageWidth: Int, imageHeight: Int): OcrBox {
        if (imageWidth <= 0 || imageHeight <= 0) return OcrBox(0, 0, 0, 0)
        // Use a slightly expanded region around the centered frame so users don't fight millimeter alignment
        val padX = (imageWidth * 0.05f).toInt()
        val targetW = (imageWidth - padX * 2).coerceAtLeast(1)
        val isPortrait = imageHeight > imageWidth
        val targetH = if (isPortrait) {
            (targetW * 0.85f).toInt().coerceAtMost((imageHeight * 0.72f).toInt())
        } else {
            (imageHeight * 0.88f).toInt()
        }
        val top = ((imageHeight - targetH) / 2).coerceAtLeast(0)
        return OcrBox(
            left = padX,
            top = top,
            right = padX + targetW,
            bottom = (top + targetH).coerceAtMost(imageHeight)
        )
    }

    /**
     * Processes a single still image selected via the zero-permission Android Photo Picker.
     * Nothing is copied or saved to disk.
     */
    fun recognizeFromUri(
        context: Context,
        uri: Uri,
        onResult: (ScannedCard) -> Unit,
        onError: () -> Unit
    ) {
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (_: Throwable) {
            onError()
            return
        }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { text ->
                val blocks = toOcrBlocks(text, roiBox = null)
                val parsed = CardTextParser.parse(
                    blocks = blocks,
                    knownBinPrefixes = knownBinPrefixes,
                    rotationDegrees = 0
                )
                onResult(parsed)
            }
            .addOnFailureListener {
                onError()
            }
            .addOnCompleteListener {
                try {
                    recognizer.close()
                } catch (_: Throwable) {
                    // Safe cleanup
                }
            }
    }

    private fun Rect.toOcrBox(): OcrBox = OcrBox(left, top, right, bottom)
}
