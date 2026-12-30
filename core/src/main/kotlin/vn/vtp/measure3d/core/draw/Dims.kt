package vn.vtp.measure3d.core.draw

import vn.vtp.measure3d.core.geom.Poly
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.DimRole
import kotlin.math.abs
import kotlin.math.max

/**
 * Hình học 3D của một đường kích thước. Với chiều cao và chiều rộng ngang, đường kích thước song song
 * phương đo chứ không nối chéo hai điểm, nên đỉnh lệch khỏi chân vẫn đọc đúng đại lượng.
 */
data class Dim3(val a: Vec3, val b: Vec3, val lineA: Vec3, val lineB: Vec3) {
    companion object {
        fun of(role: DimRole, a: Vec3, b: Vec3): Dim3 = when (role.measure) {
            DimRole.Measure.LENGTH_3D -> Dim3(a, b, a, b)
            DimRole.Measure.HEIGHT -> if (a.z <= b.z) Dim3(a, b, a, Vec3(a.x, a.y, b.z)) else Dim3(a, b, Vec3(b.x, b.y, a.z), b)
            DimRole.Measure.HORIZONTAL -> Dim3(a, b, a, Vec3(b.x, b.y, a.z))
        }
    }
}

/** Đầu vào đã chiếu lên mặt phẳng ảnh. [a], [b] là hai đầu đo, cố định tuyệt đối. */
data class DimSpec(
    val id: String, val a: Vec2, val b: Vec2, val lineA: Vec2, val lineB: Vec2, val text: String,
    val shift: Vec2? = null, val highlight: Boolean = false, val warn: Boolean = false, val priority: Int = 0,
    /** Vẽ đường kích thước ngay trên cạnh (mô hình 3D) thay vì tách ra ngoài. */
    val inline: Boolean = false,
)

data class PlacedDim(val spec: DimSpec, val d1: Vec2, val d2: Vec2, val label: DoubleArray) {
    val center get() = Vec2((label[0] + label[2]) / 2, (label[1] + label[3]) / 2)
}

data class DimStyle(
    val line: Int, val lineHalo: Int?, val box: Int, val text: Int, val warnLine: Int, val highlight: Int, val font: Double, val stroke: Double, val offset: Double,
) {
    companion object {
        /** Trên ảnh thật: nét vàng viền tối, nhãn nền tối để đọc được ngoài nắng. */
        fun photo(longSide: Double) = DimStyle(rgb(255, 199, 0), rgb(16, 24, 32, 200), rgb(16, 24, 32, 225), rgb(255, 255, 255), rgb(255, 122, 69), rgb(64, 224, 208), longSide * 0.021, longSide * 0.0028, longSide * 0.045)

        /** Trên bản vẽ nền sáng. */
        fun paper(scale: Double) = DimStyle(rgb(0, 92, 128), null, rgb(255, 255, 255, 235), rgb(18, 28, 38), rgb(196, 68, 0), rgb(0, 150, 136), 9.0 * scale, 0.9 * scale, 16.0 * scale)
    }
}

object Dims {
    private fun box(c: Vec2, t: String, f: Double) = (Font.bold.width(t, f) / 2 + f * 0.45).let { doubleArrayOf(c.x - it, c.y - f * 0.78, c.x + it, c.y + f * 0.78) }

    /**
     * Xếp nhãn tham lam: thử nhiều khoảng dóng hai bên, chọn chỗ ít chồng nhãn khác, ít che đầu đo và không ra ngoài khung.
     * [dropOverlap] bỏ nhãn không còn chỗ (xem mô hình 3D) thay vì để chồng chữ.
     */
    fun place(specs: List<DimSpec>, w: Double, h: Double, st: DimStyle, dropOverlap: Boolean = false, avoid: List<DoubleArray> = emptyList()): List<PlacedDim> {
        val out = ArrayList<PlacedDim>()
        val ends = specs.flatMap { listOf(it.a, it.b) }
        for (s in specs.sortedWith(compareByDescending<DimSpec> { it.highlight }.thenByDescending { it.priority }.thenByDescending { (it.b - it.a).len })) {
            val dir = (s.lineB - s.lineA).unit()
            val n = dir.perp()
            var best: PlacedDim? = null; var bestCost = Double.MAX_VALUE
            val steps = if (s.inline) listOf(0.0) else listOf(1.0, -1.0, 1.9, -1.9, 2.8, -2.8, 0.45, -0.45)
            val slides = listOf(0.5, 0.35, 0.65, 0.22, 0.78)
            for ((si, k) in steps.withIndex()) for ((ti, t) in slides.withIndex()) for (side in if (s.inline) listOf(1.0, -1.0) else listOf(0.0)) {
                val d1 = s.lineA + n * (k * st.offset); val d2 = s.lineB + n * (k * st.offset)
                var c = d1 + (d2 - d1) * t
                if (s.inline) { val bw = Font.bold.width(s.text, st.font) / 2; c += n * (side * (st.font * 1.05 + abs(n.x) * bw)) }
                val r = box(c, s.text, st.font)
                val area = (r[2] - r[0]) * (r[3] - r[1])
                var cost = (if (s.inline) 0.0 else si * 0.06) + ti * 0.04 + if (side < 0) 0.02 else 0.0
                cost += (out.sumOf { Poly.rectsOverlap(it.label, r) } + avoid.sumOf { Poly.rectsOverlap(it, r) }) / area * 6
                cost += ends.count { it.x in r[0]..r[2] && it.y in r[1]..r[3] } * 1.5
                cost += (area - Poly.rectsOverlap(r, doubleArrayOf(0.0, 0.0, w, h))) / area * 8
                if (!s.inline) cost += listOf(d1, d2).count { it.x < 0 || it.y < 0 || it.x > w || it.y > h } * 1.2
                if (cost < bestCost) { bestCost = cost; best = PlacedDim(s, d1, d2, r) }
            }
            var p = best!!
            if (s.shift != null) { val m = (p.d1 + p.d2) * 0.5 + s.shift * max(w, h); p = p.copy(label = box(m, s.text, st.font)) }
            if (dropOverlap && !s.highlight && bestCost > 0.9) continue
            out += p
        }
        return out
    }

    fun ops(placed: List<PlacedDim>, st: DimStyle): List<Op> {
        val out = ArrayList<Op>()
        for (p in placed) {
            val s = p.spec
            val col = if (s.highlight) st.highlight else if (s.warn) st.warnLine else st.line
            val lines = ArrayList<Triple<Vec2, Vec2, Double>>()
            if (!s.inline) {
                // Đường dóng chạm đúng đầu đo và vượt qua đường kích thước một chút.
                for ((e, d) in listOf(s.a to p.d1, s.b to p.d2)) { val v = d - e; if (v.len > st.stroke) lines += Triple(e, d + v.unit() * (st.stroke * 3), st.stroke * 0.7) }
            }
            lines += Triple(p.d1, p.d2, st.stroke * if (s.highlight) 1.6 else 1.0)
            val dir = (p.d2 - p.d1).unit(); val n = dir.perp(); val len = (p.d2 - p.d1).len
            val ah = minOf(st.stroke * 5, len / 3)
            val arrows = if (s.inline || len < st.stroke * 6) emptyList() else listOf(p.d1 to dir, p.d2 to dir * -1.0).map { (q, d) -> listOf(q, q + d * ah + n * (ah * 0.36), q + d * ah - n * (ah * 0.36)) }
            if (s.shift != null) lines += Triple((p.d1 + p.d2) * 0.5, p.center, st.stroke * 0.6)
            st.lineHalo?.let { hc -> lines.forEach { out += Op.Line(it.first, it.second, hc, it.third + st.stroke * 1.6) }; arrows.forEach { out += Op.Shape(listOf(it), hc, hc, st.stroke * 1.6) } }
            lines.forEach { out += Op.Line(it.first, it.second, col, it.third) }
            arrows.forEach { out += Op.Shape(listOf(it), col) }
            if (!s.inline) for (e in listOf(s.a, s.b)) out += Op.Dot(e, st.stroke * 2.2, col, st.lineHalo ?: rgb(255, 255, 255), st.stroke * 0.8)
        }
        // Nhãn vẽ sau cùng để nét của kích thước khác không cắt qua chữ.
        for (p in placed) {
            val r = p.label; val s = p.spec
            val col = if (s.highlight) st.highlight else if (s.warn) st.warnLine else st.line
            out += Op.Shape(listOf(rect(r[0], r[1], r[2] - r[0], r[3] - r[1], st.font * 0.3)), st.box, col, st.stroke * 0.5)
            out += Op.Text(p.center, s.text, st.font, st.text, true, 0.5)
        }
        return out
    }
}
