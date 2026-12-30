package vn.vtp.measure3d.core.geom

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Các đại lượng của một đoạn thẳng, tính bằng mét và radian, chưa làm tròn. */
data class SegmentMetrics(val a: Vec3, val b: Vec3) {
    val d = b - a
    val length3d = d.len
    val horizontal = hypot(d.x, d.y)
    val dz = d.z
    val height = abs(dz)

    /** Điểm trùng: không có hướng, mọi góc đều không xác định. */
    val degenerate = length3d < 1e-6
    val vertical = !degenerate && horizontal < 1e-9 * length3d.coerceAtLeast(1.0)

    /** Góc nghiêng so với mặt ngang, −90°…90°. Null khi hai đầu trùng nhau. */
    val slope: Double? = if (degenerate) null else atan2(dz, horizontal)

    /** Độ lệch khỏi phương đứng, 0…90°. */
    val offPlumb: Double? = if (degenerate) null else atan2(horizontal, height)
}

data class PathMetrics(val total: Double, val straight: Double, val horizontalTotal: Double)

object Metrics {
    fun segment(a: Vec3, b: Vec3) = SegmentMetrics(a, b)

    fun path(pts: List<Vec3>): PathMetrics {
        val s = pts.zipWithNext { a, b -> SegmentMetrics(a, b) }
        return PathMetrics(s.sumOf { it.length3d }, if (pts.size < 2) 0.0 else pts.first().dist(pts.last()), s.sumOf { it.horizontal })
    }

    /** Góc tại đỉnh [v] giữa hai cạnh v→a và v→b. */
    fun cornerAngle(a: Vec3, v: Vec3, b: Vec3): Double? = angleBetween(a - v, b - v)
}
