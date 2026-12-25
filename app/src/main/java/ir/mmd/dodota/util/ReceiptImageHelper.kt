package ir.mmd.dodota.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

object ReceiptImageHelper {

    private const val TAG = "ReceiptImageHelper"
    private const val MAX_IMAGE_DIM = 1280
    private const val JPEG_QUALITY = 85

    private fun getReceiptsDir(context: Context): File {
        val dir = File(context.filesDir, "receipts")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Copies a selected gallery image Uri once into a temporary cache file and decodes it
     * reliably across Photo Picker, cloud providers, and HEIC/WebP/JPEG/PNG formats.
     * Persists a compressed JPEG inside internal app storage.
     */
    fun saveGalleryUriToInternalStorage(context: Context, uri: Uri): String? {
        val tempFile = File(context.cacheDir, "receipt_tmp_${System.currentTimeMillis()}_${(1000..9999).random()}.bin")
        var originalBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null
        return try {
            val copied = copyUriToFile(context, uri, tempFile)
            if (!copied || !tempFile.exists() || tempFile.length() == 0L) {
                Log.e(TAG, "Failed copying uri stream to temp file: $uri")
                return null
            }

            originalBitmap = decodeFileSafely(tempFile, MAX_IMAGE_DIM)
            if (originalBitmap == null) {
                Log.e(TAG, "Failed decoding receipt bitmap from temp file (size=${tempFile.length()}): $uri")
                return null
            }

            val decoded = originalBitmap
            scaledBitmap = scaleBitmapDown(decoded, MAX_IMAGE_DIM)
            val destDir = getReceiptsDir(context)
            val destFile = File(destDir, "receipt_${System.currentTimeMillis()}_${(100..999).random()}.jpg")
            FileOutputStream(destFile).use { out ->
                val ok = scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
                if (!ok) {
                    Log.e(TAG, "Bitmap.compress returned false for $destFile")
                    return null
                }
            }
            if (!destFile.exists() || destFile.length() == 0L) {
                Log.e(TAG, "Saved receipt file is empty or missing: $destFile")
                return null
            }
            destFile.absolutePath
        } catch (t: Throwable) {
            Log.e(TAG, "Failed saving gallery receipt image to internal storage", t)
            null
        } finally {
            if (scaledBitmap != null && scaledBitmap !== originalBitmap) {
                scaledBitmap.recycle()
            }
            originalBitmap?.recycle()
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun copyUriToFile(context: Context, uri: Uri, dest: File): Boolean {
        val resolver = context.contentResolver
        val copiedFromStream = try {
            resolver.openInputStream(uri)?.use { input ->
                writeStreamToFile(input, dest)
                true
            } ?: false
        } catch (e: Exception) {
            Log.w(TAG, "openInputStream failed for $uri, trying file descriptor fallback", e)
            false
        }
        if (copiedFromStream && dest.exists() && dest.length() > 0L) return true

        // Fallback: openFileDescriptor handles certain document/photo providers where openInputStream fails
        return try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    writeStreamToFile(input, dest)
                }
                dest.exists() && dest.length() > 0L
            } ?: false
        } catch (e: Exception) {
            Log.w(TAG, "openFileDescriptor fallback failed for $uri", e)
            false
        }
    }

    private fun writeStreamToFile(input: InputStream, dest: File) {
        dest.parentFile?.let { if (!it.exists()) it.mkdirs() }
        FileOutputStream(dest).use { out ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
            out.flush()
        }
    }

    private fun decodeFileSafely(file: File, maxDim: Int): Bitmap? {
        // API 28+ ImageDecoder handles HEIC/HEIF/WebP/PNG/JPEG + automatic EXIF orientation
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(file)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > maxDim || h > maxDim) {
                        val ratio = w.toFloat() / h.toFloat().coerceAtLeast(1f)
                        val targetW: Int
                        val targetH: Int
                        if (w >= h) {
                            targetW = maxDim
                            targetH = (maxDim / ratio).toInt().coerceAtLeast(1)
                        } else {
                            targetH = maxDim
                            targetW = (maxDim * ratio).toInt().coerceAtLeast(1)
                        }
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory", t)
            }
        }

        // Fallback for API 24-27 or unusual image streams
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
            val sampleSize = if (boundsOptions.outWidth > 0 && boundsOptions.outHeight > 0) {
                calculateInSampleSize(boundsOptions, maxDim, maxDim)
            } else {
                1
            }
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
        } catch (t: Throwable) {
            Log.e(TAG, "BitmapFactory fallback failed for ${file.absolutePath}", t)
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
                decodeFileSafely(file, MAX_IMAGE_DIM)
            } else {
                val uri = Uri.parse(pathOrUri)
                val tempFile = File(context.cacheDir, "receipt_load_${System.currentTimeMillis()}_${(100..999).random()}.bin")
                try {
                    if (copyUriToFile(context, uri, tempFile)) {
                        decodeFileSafely(tempFile, MAX_IMAGE_DIM)
                    } else null
                } finally {
                    if (tempFile.exists()) tempFile.delete()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading receipt bitmap from $pathOrUri", e)
            null
        }
    }

    /**
     * Shares the saved receipt image via Android Sharesheet using FileProvider.
     * Returns true if the share chooser was launched successfully.
     */
    fun shareReceiptImage(context: Context, pathOrUri: String?, chooserTitle: String): Boolean {
        if (pathOrUri.isNullOrBlank()) return false
        return try {
            val file = File(pathOrUri)
            val shareUri: Uri = if (file.exists()) {
                // Ensure the file is inside filesDir/receipts so FileProvider can grant access
                val targetFile = if (file.canonicalPath.startsWith(getReceiptsDir(context).canonicalPath)) {
                    file
                } else {
                    val copy = File(getReceiptsDir(context), "receipt_share_${System.currentTimeMillis()}.jpg")
                    file.copyTo(copy, overwrite = true)
                    copy
                }
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.provider",
                    targetFile
                )
            } else {
                Uri.parse(pathOrUri)
            }

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed sharing receipt image from $pathOrUri", e)
            false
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
