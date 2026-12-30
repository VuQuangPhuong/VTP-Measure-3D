package vn.vtp.measure3d.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import vn.vtp.measure3d.core.draw.ImageCodec
import vn.vtp.measure3d.core.draw.Raster
import java.io.ByteArrayOutputStream
import kotlin.math.max

fun Raster.toBitmap(): Bitmap = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
fun Bitmap.toRaster() = Raster(width, height).also { getPixels(it.px, 0, width, 0, 0, width, height) }

/** Ảnh luôn được giải mã rồi nén lại từ điểm ảnh, nên tệp xuất không mang theo EXIF hay GPS. */
object AndroidCodec : ImageCodec {
    override fun decode(bytes: ByteArray, maxSide: Int): Raster = bitmap(bytes, maxSide).let { b -> b.toRaster().also { b.recycle() } }

    fun bitmap(bytes: ByteArray, maxSide: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        require(o.outWidth > 0) { "Không đọc được ảnh" }
        var s = 1
        while (max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: throw IllegalArgumentException("Không đọc được ảnh")
        val k = maxSide.toDouble() / max(b.width, b.height)
        return if (k >= 1) b else Bitmap.createScaledBitmap(b, max(1, (b.width * k).toInt()), max(1, (b.height * k).toInt()), true)
    }

    private fun Raster.pack(f: Bitmap.CompressFormat, q: Int): ByteArray { val b = toBitmap(); return ByteArrayOutputStream().also { b.compress(f, q, it) }.toByteArray().also { b.recycle() } }
    override fun jpeg(r: Raster, quality: Int) = r.pack(Bitmap.CompressFormat.JPEG, quality)
    override fun png(r: Raster) = r.pack(Bitmap.CompressFormat.PNG, 100)
}
