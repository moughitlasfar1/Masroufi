package com.example.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.masroufi.importer.data.ReceiptFileHelper
import com.masroufi.importer.domain.ParsedReceipt
import com.masroufi.importer.domain.ReceiptParser
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Play distribution implementation of [PlatformReceiptOcrBridge] using bundled offline ML Kit Latin OCR.
 *
 * Phase 2 (Memory Vitals): Downsamples oversized camera/gallery receipt URIs to at most 2048px on the
 * longest side before handing off to ML Kit and recycles the temporary bitmap immediately in `finally`.
 */
object PlatformReceiptOcrBridge {

    const val isReceiptOcrSupported: Boolean = true
    private const val MAX_OCR_IMAGE_DIMENSION = 2048

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }

    suspend fun scanReceiptFromUri(
        context: Context,
        uri: Uri,
        tempFileToDelete: File? = null
    ): ParsedReceipt = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        var decodedBitmap: Bitmap? = null
        try {
            val rotationDegrees = readExifRotationDegrees(appContext, uri)
            decodedBitmap = decodeDownsampledReceiptBitmap(appContext, uri, MAX_OCR_IMAGE_DIMENSION)
            val image = if (decodedBitmap != null) {
                InputImage.fromBitmap(decodedBitmap, rotationDegrees)
            } else {
                InputImage.fromFilePath(appContext, uri)
            }
            val result = recognizer.process(image).awaitResult()
            ReceiptParser.parse(result.text)
        } finally {
            runCatching {
                if (decodedBitmap != null && !decodedBitmap.isRecycled) {
                    decodedBitmap.recycle()
                }
            }
            runCatching { recognizer.close() }
            ReceiptFileHelper.deleteQuietly(tempFileToDelete)
        }
    }

    suspend fun recognizeTextFromBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(image).awaitResult()
            result.text
        } finally {
            runCatching { recognizer.close() }
        }
    }

    private fun decodeDownsampledReceiptBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int
    ): Bitmap? {
        return runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / (sampleSize * 2) >= maxDimension) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }
}
