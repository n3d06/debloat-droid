package io.github.n3d06.debloatdroid.pairing

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.Display
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Mirrors the screen and recognises its text on the device. Frames stay in memory.
 * The caller owns [projection] and must have registered its callback.
 */
internal class ScreenReader(context: Context, projection: MediaProjection) {
    private data class Size(val width: Int, val height: Int, val dpi: Int)

    private val defaultDisplay =
        context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val thread = HandlerThread("pairing-capture").apply { start() }
    private val handler = Handler(thread.looper)

    // Guards everything below: images must not be read while their reader closes.
    private val lock = Any()
    private var closed = false
    private var size = targetSize()
    private var images = newImageReader(size)
    private var latest: Image? = null
    private var display: VirtualDisplay? = null

    private var lines = emptyList<TextLine>()

    init {
        try {
            display = projection.createVirtualDisplay(
                "pairing", size.width, size.height, size.dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, images.surface, null, null,
            )
        } catch (e: RuntimeException) {
            close()
            throw e
        }
    }

    /** Text on screen now. A static screen produces no new frames, so the last result is reused. */
    suspend fun read(): List<TextLine> {
        val bitmap = withContext(Dispatchers.Default) {
            synchronized(lock) {
                if (closed) return@synchronized null
                followRotation()
                val image = latest ?: return@synchronized null
                latest = null
                image.use { it.toBitmap() }
            }
        } ?: return lines
        lines = recognize(bitmap)
        return lines
    }

    fun close() = synchronized(lock) {
        if (closed) return@synchronized
        closed = true
        latest?.close()
        latest = null
        display?.release()
        images.close()
        recognizer.close()
        thread.quitSafely()
        Unit
    }

    private suspend fun recognize(bitmap: Bitmap): List<TextLine> =
        suspendCancellableCoroutine { continuation ->
            try {
                recognizer.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { task ->
                    bitmap.recycle()
                    val result = if (task.isSuccessful) {
                        task.result.textBlocks.flatMap { it.lines }
                            .map { TextLine(it.text, it.boundingBox?.height() ?: 0) }
                    } else {
                        emptyList()
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            } catch (_: RuntimeException) { // the recognizer was closed or failed to load
                bitmap.recycle()
                if (continuation.isActive) continuation.resume(emptyList())
            }
        }

    /** The row padding stays as an empty strip on the right, which OCR ignores. */
    private fun Image.toBitmap(): Bitmap {
        val plane = planes[0]
        return Bitmap.createBitmap(plane.rowStride / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
            .apply { copyPixelsFromBuffer(plane.buffer) }
    }

    /** Resizes the one VirtualDisplay, since a projection token allows no second one. */
    private fun followRotation() {
        val newSize = targetSize()
        if (newSize == size) return
        val oldImages = images
        size = newSize
        images = newImageReader(newSize)
        latest?.close()
        latest = null
        display?.resize(newSize.width, newSize.height, newSize.dpi)
        display?.surface = images.surface
        oldImages.close()
    }

    @SuppressLint("WrongConstant") // PixelFormat.RGBA_8888 is valid here
    private fun newImageReader(size: Size): ImageReader =
        ImageReader.newInstance(size.width, size.height, PixelFormat.RGBA_8888, 3).apply {
            // Always drain the queue, or the final frame of a now static screen could be dropped.
            setOnImageAvailableListener({ source ->
                synchronized(lock) {
                    if (!closed && source === images) {
                        source.acquireLatestImage()?.let {
                            latest?.close()
                            latest = it
                        }
                    }
                }
            }, handler)
        }

    /** Two pixels per dp at most: small enough to be fast, large enough for OCR. */
    @Suppress("DEPRECATION")
    private fun targetSize(): Size {
        val metrics = DisplayMetrics().also { defaultDisplay.getRealMetrics(it) }
        val scale = minOf(1f, 320f / metrics.densityDpi)
        return Size(
            (metrics.widthPixels * scale).roundToInt(),
            (metrics.heightPixels * scale).roundToInt(),
            (metrics.densityDpi * scale).roundToInt(),
        )
    }
}
