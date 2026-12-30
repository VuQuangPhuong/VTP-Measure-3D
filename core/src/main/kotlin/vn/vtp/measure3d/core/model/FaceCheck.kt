package vn.vtp.measure3d.core.model

import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Poly
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.geom.centroid
import kotlin.math.abs

data class Issue(val blocking: Boolean, val text: String)

/** Kết quả kiểm tra một mặt. Diện tích tính trên mặt phẳng của chính đối tượng. */
data class FaceReport(
    val plane: PlaneFrame?,
    val outer: List<Vec2>,
    val holes: List<List<Vec2>>,
    val perimeter: Double,
    val gross: Double,
    val openings: List<Double>,
    /** Khoảng lệch lớn nhất của đỉnh so với mặt phẳng khớp, mét. */
    val maxOffPlane: Double,
    val issues: List<Issue>,
) {
    val openingArea get() = openings.sum()
    val valid get() = issues.none { it.blocking }

    /** Chỉ có khi mặt và mọi ô mở hợp lệ, để không trừ nhầm. */
    val net: Double? get() = if (valid) gross - openingArea else null
}

object FaceCheck {
    /**
     * Mức lệch phẳng để nhắc người dùng xem lại hình, không phải ngưỡng nghiệm thu:
     * vượt 1 % kích thước mặt và vượt 1 cm (độ mịn hiển thị của số đo AR).
     */
    fun planarityHint(size: Double) = maxOf(0.01, size * 0.01)

    fun check(outer3: List<Vec3>, holes3: List<List<Vec3>> = emptyList(), holeNames: List<String> = emptyList()): FaceReport {
        val issues = ArrayList<Issue>()
        fun fail(text: String) = FaceReport(null, emptyList(), emptyList(), if (outer3.size > 1) Poly.perimeter(outer3) else 0.0, 0.0, emptyList(), 0.0, issues + Issue(true, text))
        if (outer3.size < 3) return fail("Mặt cần ít nhất 3 đỉnh")
        if (outer3.indices.any { i -> outer3.indices.any { j -> j > i && outer3[i].dist(outer3[j]) < 1e-6 } }) return fail("Có hai đỉnh trùng vị trí")
        val plane = PlaneFrame.fit(outer3) ?: return fail("Các đỉnh gần như thẳng hàng, không tạo được mặt")
        val o2 = outer3.map(plane::to2d)
        val size = outer3.maxOf { it.dist(outer3.centroid()) } * 2
        var off = outer3.maxOf { abs(plane.signedDist(it)) }
        if (Poly.selfIntersects(o2)) issues += Issue(true, "Đường bao tự cắt")
        if (off > planarityHint(size)) issues += Issue(false, "Các đỉnh chưa đồng phẳng, lệch tới ${Fmt.length(off, LengthUnit.CM)}; diện tích tính trên mặt phẳng khớp")
        val h2 = holes3.map { it.map(plane::to2d) }
        val bad = HashSet<Int>()
        for ((i, h) in h2.withIndex()) {
            val n = holeNames.getOrElse(i) { "số ${i + 1}" }
            if (h.size < 3 || Poly.area(h) < 1e-9) { issues += Issue(true, "Ô mở $n không đủ đỉnh"); bad += i; continue }
            if (Poly.selfIntersects(h)) { issues += Issue(true, "Ô mở $n tự cắt"); bad += i; continue }
            if (issues.none { it.blocking } && !Poly.inside(h, o2)) issues += Issue(true, "Ô mở $n nằm ngoài đường bao của mặt")
            val d = holes3[i].maxOf { abs(plane.signedDist(it)) }
            if (d > planarityHint(size)) { issues += Issue(false, "Ô mở $n lệch khỏi mặt ${Fmt.length(d, LengthUnit.CM)}"); off = maxOf(off, d) }
        }
        for (i in h2.indices) for (j in i + 1 until h2.size) if (i !in bad && j !in bad && Poly.overlap(h2[i], h2[j]))
            issues += Issue(true, "Ô mở ${holeNames.getOrElse(i) { "${i + 1}" }} và ${holeNames.getOrElse(j) { "${j + 1}" }} chồng nhau")
        return FaceReport(plane, o2, h2, Poly.perimeter(outer3), Poly.area(o2), h2.map(Poly::area), off, issues)
    }

    fun check(geo: Geo, f: Face): FaceReport? {
        val o = geo.commonCoords(f.outer) ?: return null
        val all = geo.commonCoords(f.outer + f.openings.flatMap { it.loop }) ?: return null
        var k = o.size
        val holes = f.openings.map { op -> all.subList(k, k + op.loop.size).also { k += op.loop.size } }
        return check(o, holes, f.openings.map { it.code })
    }
}

data class SolidReport(val closed: Boolean, val volume: Double?, val issues: List<String>)

object SolidCheck {
    /** Khối chỉ có thể tích khi mỗi cạnh thuộc đúng hai mặt, mọi mặt hợp lệ, phẳng và không có ô mở. */
    fun check(geo: Geo, faces: List<Face>): SolidReport {
        val issues = ArrayList<String>()
        if (faces.size < 4) issues += "Khối kín cần ít nhất 4 mặt"
        for (f in faces) {
            val r = FaceCheck.check(geo, f)
            if (r == null) { issues += "Mặt ${f.code} thuộc khu vực chưa căn chỉnh"; continue }
            if (!r.valid) issues += "Mặt ${f.code} chưa hợp lệ"
            if (r.issues.any { !it.blocking }) issues += "Mặt ${f.code} chưa đồng phẳng"
            if (f.openings.isNotEmpty()) issues += "Mặt ${f.code} có ô mở nên khối không kín"
        }
        fun sides(l: List<String>) = l.indices.map { l[it] to l[(it + 1) % l.size] }
        val count = HashMap<Set<String>, Int>()
        faces.forEach { f -> sides(f.outer).forEach { count.merge(setOf(it.first, it.second), 1, Int::plus) } }
        val open = count.filterValues { it != 2 }
        if (open.isNotEmpty()) issues += "Còn ${open.size} cạnh chưa nối kín: " + open.keys.take(6).joinToString { s -> s.toList().let { geo.edgeCode(it[0], it.getOrElse(1) { _ -> it[0] }) } }
        if (issues.isNotEmpty()) return SolidReport(false, null, issues)

        // Định hướng nhất quán: hai mặt kề nhau phải đi ngược chiều trên cạnh chung.
        val loops = faces.map { it.outer }.toMutableList()
        val seen = BooleanArray(loops.size); seen[0] = true
        val queue = ArrayDeque(listOf(0))
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst(); val si = sides(loops[i])
            for (j in loops.indices) if (!seen[j]) {
                val sj = sides(loops[j])
                val same = si.any { it in sj }; val opp = si.any { (it.second to it.first) in sj }
                if (!same && !opp) continue
                if (same) loops[j] = loops[j].reversed()
                seen[j] = true; queue += j
            }
        }
        if (seen.any { !it }) return SolidReport(false, null, listOf("Các mặt không liên thông thành một khối"))
        val ids = loops.flatten().distinct()
        val pos = ids.zip(geo.commonCoords(ids) ?: return SolidReport(false, null, listOf("Khối nằm ở nhiều khu vực chưa căn chỉnh"))).toMap()
        val ref = pos.values.toList().centroid()
        var v6 = 0.0
        for (l in loops) {
            val p = l.map { pos.getValue(it) - ref }
            for (i in 1 until p.size - 1) v6 += p[0] dot (p[i] cross p[i + 1])
        }
        return SolidReport(true, abs(v6) / 6, emptyList())
    }

    /** Thể tích lăng trụ đứng: mặt đáy đã đo nhân chiều cao do người dùng nhập. Luôn là số ước tính. */
    fun assumedPrism(base: FaceReport, heightM: Double): Double? = base.net?.times(heightM)
}
