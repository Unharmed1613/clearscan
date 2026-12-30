package eu.clearscan.app.imaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val MAX_PIXELS = 24_000_000L
private const val QUALITY = 95

/** Makes [photo] a JPEG of at most [MAX_PIXELS] that OpenCV can read, in place. Throws an IOException if it is no readable picture. */
fun makeReadable(photo: File) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(photo.path, bounds)
    // A JPEG keeps its quality and its EXIF rotation, which the renderer knows how to read.
    if (isJpeg(photo) && bounds.outWidth > 0 && bounds.outWidth.toLong() * bounds.outHeight <= MAX_PIXELS) return
    val jpeg = try {
        val image = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decode(photo) else decodeOld(photo, bounds)
        // JPEG has no transparency, and what shows through would turn black.
        Canvas(image).drawColor(Color.WHITE, PorterDuff.Mode.DST_OVER)
        ByteArrayOutputStream().also { if (!image.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) throw IOException("JPEG encoding failed") }.also { image.recycle() }
    } catch (e: OutOfMemoryError) {
        throw IOException("Photo is too large", e)
    }
    val temp = File(photo.path + ".tmp")
    try {
        temp.outputStream().use { jpeg.writeTo(it) }
        Files.move(temp.toPath(), photo.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } finally {
        temp.delete()
    }
}

private fun isJpeg(file: File) = file.inputStream().use { it.read() == 0xFF && it.read() == 0xD8 && it.read() == 0xFF }

/** The smallest whole reduction that stays within [MAX_PIXELS]. */
private fun reduction(width: Int, height: Int) = generateSequence(1) { it + 1 }.first { (width / it).toLong() * (height / it) <= MAX_PIXELS }

/** Turns the picture upright by itself. */
@RequiresApi(Build.VERSION_CODES.P)
private fun decode(photo: File): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(photo)) { decoder, info, _ ->
    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    decoder.isMutableRequired = true
    decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
    decoder.setTargetSampleSize(reduction(info.size.width, info.size.height))
}

private fun decodeOld(photo: File, bounds: BitmapFactory.Options): Bitmap {
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Photo cannot be read")
    // This decoder rounds down to a power of two.
    val sample = Integer.highestOneBit(reduction(bounds.outWidth, bounds.outHeight) * 2 - 1)
    val image = BitmapFactory.decodeFile(photo.path, BitmapFactory.Options().apply { inSampleSize = sample; inMutable = true }) ?: throw IOException("Photo cannot be read")
    val degrees = ExifInterface(photo).rotationDegrees
    if (degrees == 0) return image
    return Bitmap.createBitmap(image, 0, 0, image.width, image.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}
