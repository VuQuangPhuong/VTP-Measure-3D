package vn.vtp.measure3d.core.draw

import vn.vtp.measure3d.core.geom.Vec2

/**
 * Danh sách lệnh vẽ độc lập nền tảng. Cùng một bản vẽ được đưa ra màn hình, PNG và PDF,
 * nên vị trí đường dóng và nhãn luôn giống nhau. Gốc ở góc trên trái, y hướng xuống.
 */
sealed interface Op {
    data class Line(val a: Vec2, val b: Vec2, val color: Int, val width: Double, val dash: Double = 0.0) : Op
    data class Shape(val rings: List<List<Vec2>>, val fill: Int?, val stroke: Int? = null, val width: Double = 1.0, val closed: Boolean = true) : Op
    data class Dot(val c: Vec2, val r: Double, val fill: Int?, val stroke: Int? = null, val width: Double = 1.0) : Op

    /** [at] là điểm giữa theo chiều cao chữ hoa; [align] 0 trái, 0,5 giữa, 1 phải. */
    data class Text(val at: Vec2, val text: String, val size: Double, val color: Int, val bold: Boolean = false, val align: Double = 0.0) : Op

    /** Ảnh nén sẵn ([jpeg]) hoặc ảnh thô vẽ vào khung [x], [y], [w], [h]. */
    class Image(val x: Double, val y: Double, val w: Double, val h: Double, val jpeg: ByteArray?, val raster: Raster?) : Op
    data class Clip(val x: Double, val y: Double, val w: Double, val h: Double, val ops: List<Op>) : Op
}

class Drawing(val w: Double, val h: Double, val ops: List<Op>)

fun rect(x: Double, y: Double, w: Double, h: Double, r: Double = 0.0): List<Vec2> {
    if (r <= 0) return listOf(Vec2(x, y), Vec2(x + w, y), Vec2(x + w, y + h), Vec2(x, y + h))
    val k = minOf(r, w / 2, h / 2)
    return listOf(Triple(x + w - k, y + k, -90), Triple(x + w - k, y + h - k, 0), Triple(x + k, y + h - k, 90), Triple(x + k, y + k, 180)).flatMap { (cx, cy, a) ->
        (0..4).map { val t = Math.toRadians(a + it * 22.5); Vec2(cx + k * kotlin.math.cos(t), cy + k * kotlin.math.sin(t)) }
    }
}

/** Đổi tỷ lệ và dời toàn bộ lệnh vẽ, dùng khi đặt bản vẽ vào trang giấy. */
fun List<Op>.placed(k: Double, dx: Double, dy: Double): List<Op> {
    fun t(p: Vec2) = Vec2(p.x * k + dx, p.y * k + dy)
    return map { o ->
        when (o) {
            is Op.Line -> Op.Line(t(o.a), t(o.b), o.color, o.width * k, o.dash * k)
            is Op.Shape -> Op.Shape(o.rings.map { r -> r.map(::t) }, o.fill, o.stroke, o.width * k, o.closed)
            is Op.Dot -> Op.Dot(t(o.c), o.r * k, o.fill, o.stroke, o.width * k)
            is Op.Text -> o.copy(at = t(o.at), size = o.size * k)
            is Op.Image -> Op.Image(o.x * k + dx, o.y * k + dy, o.w * k, o.h * k, o.jpeg, o.raster)
            is Op.Clip -> Op.Clip(o.x * k + dx, o.y * k + dy, o.w * k, o.h * k, o.ops.placed(k, dx, dy))
        }
    }
}
