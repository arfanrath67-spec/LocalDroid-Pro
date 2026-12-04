package id.localdroid.pro

import android.graphics.Bitmap
import android.media.Image
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * Converts an RGBA_8888 ImageReader frame into a bounded JPEG payload.
 *
 * The caller owns and must close [image]. The returned byte array is in-memory
 * only; callers must send it only through an authenticated, encrypted session.
 */
internal class ScreenFrameEncoder(
    private val maxDimension: Int = 1280,
    private val jpegQuality: Int = 65,
) {
    init {
        require(maxDimension > 0)
        require(jpegQuality in 1..100)
    }

    data class EncodedFrame(
        val jpeg: ByteArray,
        val width: Int,
        val height: Int,
    )

    fun encode(image: Image): EncodedFrame? {
        if (image.format != android.graphics.PixelFormat.RGBA_8888) return null
        val plane = image.planes.firstOrNull() ?: return null
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride < 4 || rowStride < image.width * pixelStride) return null

        val paddedWidth = rowStride / pixelStride
        val source = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        try {
            val buffer: ByteBuffer = plane.buffer
            buffer.rewind()
            source.copyPixelsFromBuffer(buffer)

            val scale = minOf(1f, maxDimension.toFloat() / max(image.width, image.height))
            val outputWidth = (image.width * scale).toInt().coerceAtLeast(1)
            val outputHeight = (image.height * scale).toInt().coerceAtLeast(1)
            val cropped = Bitmap.createBitmap(source, 0, 0, image.width, image.height)
            val output = if (outputWidth != image.width || outputHeight != image.height) {
                Bitmap.createScaledBitmap(cropped, outputWidth, outputHeight, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else cropped

            return try {
                val bytes = ByteArrayOutputStream().use { stream ->
                    check(output.compress(Bitmap.CompressFormat.JPEG, jpegQuality, stream)) {
                        "JPEG encoding failed"
                    }
                    stream.toByteArray()
                }
                EncodedFrame(bytes, outputWidth, outputHeight)
            } finally {
                output.recycle()
            }
        } finally {
            source.recycle()
        }
    }
}
