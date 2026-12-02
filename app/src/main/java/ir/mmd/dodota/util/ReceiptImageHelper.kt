package ir.mmd.dodota.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object ReceiptImageHelper {

    private const val TAG = "ReceiptImageHelper"

    private fun getReceiptsDir(context: Context): File {
        val dir = File(context.filesDir, "receipts")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Copies and compresses a selected gallery image Uri into internal app storage
     * so it persists permanently across reboots and gallery deletions.
     */
    fun saveGalleryUriToInternalStorage(context: Context, uri: Uri): String? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: return null

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(boundsOptions, 1280, 1280)
            }
            val originalBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val scaledBitmap = scaleBitmapDown(originalBitmap, 1280)
            val destFile = File(getReceiptsDir(context), "receipt_${System.currentTimeMillis()}_${(100..999).random()}.jpg")
            FileOutputStream(destFile).use { out ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (scaledBitmap !== originalBitmap) {
                originalBitmap.recycle()
            }
            scaledBitmap.recycle()
            destFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving gallery receipt image to internal storage", e)
            null
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    fun loadReceiptBitmap(context: Context, pathOrUri: String?): Bitmap? {
        if (pathOrUri.isNullOrBlank()) return null
        return try {
            val file = File(pathOrUri)
            if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)
            } else {
                val uri = Uri.parse(pathOrUri)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading receipt bitmap from $pathOrUri", e)
            null
        }
    }

    /**
     * Encodes a saved receipt image into Base64 string so it can be embedded inside JSON backups.
     */
    fun encodeReceiptToBase64(context: Context, pathOrUri: String?): String? {
        if (pathOrUri.isNullOrBlank()) return null
        return try {
            val file = File(pathOrUri)
            val bytes = if (file.exists()) {
                file.readBytes()
            } else {
                val bitmap = loadReceiptBitmap(context, pathOrUri) ?: return null
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                out.toByteArray()
            }
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.w(TAG, "Failed encoding receipt image to Base64", e)
            null
        }
    }

    /**
     * Restores a Base64-encoded receipt image from JSON backup back into internal storage
     * and returns its new local file path.
     */
    fun restoreBase64ToInternalFile(context: Context, base64Data: String?): String? {
        if (base64Data.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64Data, Base64.DEFAULT)
            val destFile = File(getReceiptsDir(context), "receipt_restored_${System.currentTimeMillis()}_${(100..999).random()}.jpg")
            destFile.writeBytes(bytes)
            destFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Failed restoring receipt Base64 image to file", e)
            null
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val ratio = width.toFloat() / height.toFloat()
        val newWidth: Int
        val newHeight: Int
        if (width > height) {
            newWidth = maxDimension
            newHeight = (maxDimension / ratio).toInt().coerceAtLeast(1)
        } else {
            newHeight = maxDimension
            newWidth = (maxDimension * ratio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    fun saveReceiptImageToInternalStorage(context: Context, uri: Uri): String? =
        saveGalleryUriToInternalStorage(context, uri)

    fun loadBitmap(context: Context, pathOrUri: String?): Bitmap? =
        loadReceiptBitmap(context, pathOrUri)

    fun encodeFileToBase64(context: Context, pathOrUri: String?): String? =
        encodeReceiptToBase64(context, pathOrUri)

    fun saveBase64ImageToInternalStorage(context: Context, base64Data: String?): String? =
        restoreBase64ToInternalFile(context, base64Data)

    fun deleteReceiptImage(pathOrUri: String?) {
        if (pathOrUri.isNullOrBlank()) return
        try {
            val file = File(pathOrUri)
            if (file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed deleting receipt image at $pathOrUri", e)
        }
    }
}
