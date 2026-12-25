package com.mrboora.plate.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads the words in a shared picture on the phone, with Google's text reader. The picture isn't saved or sent by Plate. */
object OrderReader {
    class Read(val lines: List<OrderShot.Line>, val bill: Boolean)

    /** Enough for small print on a bill without filling the phone's memory. */
    private const val MAX_PIXELS = 12_000_000L

    suspend fun read(context: Context, uri: Uri): Read {
        val bill = withContext(Dispatchers.IO) { fromCamera(context, uri) }
        val image = withContext(Dispatchers.IO) { load(context, uri) }
        return Read(words(image), bill)
    }

    /** The words on a photo taken in the app. */
    suspend fun words(picture: Bitmap): List<OrderShot.Line> = words(InputImage.fromBitmap(picture, 0))

    private suspend fun words(image: InputImage): List<OrderShot.Line> {
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            return suspendCancellableCoroutine { go ->
                reader.process(image)
                    .addOnSuccessListener { text ->
                        if (go.isActive) go.resume(text.textBlocks.flatMap { it.lines }.mapNotNull { l -> l.boundingBox?.let { OrderShot.Line(l.text, it.left, it.top, it.bottom) } })
                    }
                    .addOnFailureListener { if (go.isActive) go.resumeWithException(it) }
            }
        } finally {
            reader.close()
        }
    }

    /** A photo carries its camera's name; a screenshot doesn't. */
    private fun fromCamera(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { !android.media.ExifInterface(it).getAttribute(android.media.ExifInterface.TAG_MAKE).isNullOrBlank() }
    }.getOrNull() == true

    private fun load(context: Context, uri: Uri): InputImage {
        if (Build.VERSION.SDK_INT < 28) return InputImage.fromFilePath(context, uri)
        // Turns a sideways photo upright by itself.
        val bitmap: Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            var by = 1
            while (info.size.width.toLong() * info.size.height / (by.toLong() * by) > MAX_PIXELS) by++
            decoder.setTargetSampleSize(by)
        }
        return InputImage.fromBitmap(bitmap, 0)
    }
}
