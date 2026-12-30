package vn.vtp.measure3d.core.photo

import vn.vtp.measure3d.core.draw.Raster

/** Bản sao ba mặt phẳng YUV_420_888 của một khung hình, để trả ảnh lại cho ARCore ngay. */
class Yuv(val w: Int, val h: Int, val y: ByteArray, val u: ByteArray, val v: ByteArray, val yRow: Int, val uvRow: Int, val uvPixel: Int) {
    /** Đổi sang RGB (JFIF, dải đầy đủ) và quay thuận chiều kim đồng hồ, khớp với [SensorTransform.rotate]. */
    fun toRaster(deg: Int): Raster {
        val d = ((deg % 360) + 360) % 360
        val out = if (d % 180 == 0) Raster(w, h) else Raster(h, w)
        for (sy in 0 until h) for (sx in 0 until w) {
            val yy = y[sy * yRow + sx].toInt() and 255
            val ci = (sy shr 1) * uvRow + (sx shr 1) * uvPixel
            val cb = (u[ci].toInt() and 255) - 128; val cr = (v[ci].toInt() and 255) - 128
            val r = yy + ((91881 * cr) shr 16); val g = yy - ((22554 * cb + 46802 * cr) shr 16); val b = yy + ((116130 * cb) shr 16)
            val c = (255 shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
            when (d) { 0 -> out.px[sy * out.w + sx] = c; 90 -> out.px[sx * out.w + (h - 1 - sy)] = c; 180 -> out.px[(h - 1 - sy) * out.w + (w - 1 - sx)] = c; else -> out.px[(w - 1 - sx) * out.w + sy] = c }
        }
        return out
    }
}

/** Độ sâu 16 bit (mm) kèm phép đổi từ điểm ảnh cảm biến sang điểm ảnh độ sâu, sao chép ngay trong khung hình chụp. */
class DepthCopy(private val w: Int, private val h: Int, private val mm: ShortArray, private val fromImage: vn.vtp.measure3d.core.model.Affine) {
    fun atSensor(p: vn.vtp.measure3d.core.geom.Vec2): Double? {
        val q = fromImage.apply(p); val x = q.x.toInt(); val y = q.y.toInt()
        // Lấy giá trị gần nhất trong ô 3×3 để không bỏ sót vật che mảnh ở rìa điểm đo.
        val v = (-1..1).flatMap { dy -> (-1..1).mapNotNull { dx -> if (x + dx in 0 until w && y + dy in 0 until h) (mm[(y + dy) * w + x + dx].toInt() and 0xFFFF).takeIf { it > 0 } else null } }.sorted()
        return if (v.isEmpty()) null else v[v.size / 2] / 1000.0
    }
}
