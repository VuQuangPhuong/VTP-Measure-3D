package vn.vtp.measure3d.core.geom

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Mặt phẳng có hệ trục riêng (u, v) để đo diện tích ngay trên mặt đứng, mặt nghiêng. */
data class PlaneFrame(val o: Vec3, val u: Vec3, val v: Vec3, val n: Vec3) {
    fun to2d(p: Vec3) = (p - o).let { Vec2(it dot u, it dot v) }
    fun to3d(p: Vec2) = o + u * p.x + v * p.y
    fun signedDist(p: Vec3) = (p - o) dot n

    /** Giao của tia với mặt phẳng, null nếu gần song song hoặc nằm sau gốc tia. */
    fun intersect(origin: Vec3, dir: Vec3): Vec3? {
        val k = dir dot n
        if (abs(k) < 1e-6) return null
        val t = ((o - origin) dot n) / k
        return if (t <= 0) null else origin + dir * t
    }

    companion object {
        /**
         * Khớp mặt phẳng theo pháp tuyến Newell và trọng tâm. Trục v hướng lên tối đa để mặt đứng hiển thị đúng chiều.
         * Trả về null nếu các điểm gần như thẳng hàng.
         */
        fun fit(pts: List<Vec3>): PlaneFrame? {
            if (pts.size < 3) return null
            var n = Vec3.ZERO
            for (i in pts.indices) {
                val a = pts[i]; val b = pts[(i + 1) % pts.size]
                n += Vec3((a.y - b.y) * (a.z + b.z), (a.z - b.z) * (a.x + b.x), (a.x - b.x) * (a.y + b.y))
            }
            val size = pts.maxOf { it.dist(pts[0]) }
            if (n.len < 1e-9 * max(size * size, 1e-6)) return null
            return of(pts.centroid(), n)
        }

        fun of(o: Vec3, normal: Vec3): PlaneFrame {
            val n = normal.unit()
            // Mặt ngang: v theo trục Y (Bắc của công trình). Mặt khác: v là hướng dốc lên.
            val ref = if (abs(n.z) > 0.999) Vec3(0.0, 1.0, 0.0) else Vec3.UP
            val v = (ref - n * (ref dot n)).unit()
            return PlaneFrame(o, v cross n, v, n)
        }
    }
}

object Poly {
    fun signedArea(p: List<Vec2>): Double {
        var s = 0.0
        for (i in p.indices) s += p[i] cross p[(i + 1) % p.size]
        return s / 2
    }

    fun area(p: List<Vec2>) = abs(signedArea(p))
    fun perimeter(p: List<Vec3>) = p.indices.sumOf { p[it].dist(p[(it + 1) % p.size]) }

    private fun orient(a: Vec2, b: Vec2, c: Vec2) = (b - a) cross (c - a)

    /** Hai đoạn cắt nhau thật sự (không tính chạm đầu mút trong sai số [eps] mét). */
    fun properCross(a: Vec2, b: Vec2, c: Vec2, d: Vec2, eps: Double = 1e-7): Boolean {
        val l1 = (b - a).len; val l2 = (d - c).len
        if (l1 < eps || l2 < eps) return false
        val o1 = orient(a, b, c) / l1; val o2 = orient(a, b, d) / l1
        val o3 = orient(c, d, a) / l2; val o4 = orient(c, d, b) / l2
        return ((o1 > eps && o2 < -eps) || (o1 < -eps && o2 > eps)) && ((o3 > eps && o4 < -eps) || (o3 < -eps && o4 > eps))
    }

    private fun onSegment(p: Vec2, a: Vec2, b: Vec2, eps: Double): Boolean {
        val ab = b - a
        val t = if (ab.len < 1e-12) 0.0 else (((p - a) dot ab) / (ab dot ab)).coerceIn(0.0, 1.0)
        return (a + ab * t - p).len <= eps
    }

    /** Đường bao tự cắt, kể cả trường hợp một đỉnh nằm đè lên cạnh không kề. */
    fun selfIntersects(p: List<Vec2>): Boolean {
        val n = p.size
        for (i in 0 until n) for (j in i + 1 until n) {
            if ((p[i] - p[j]).len < 1e-7) return true
            if (j == i + 1 || (i == 0 && j == n - 1)) continue
            if (properCross(p[i], p[(i + 1) % n], p[j], p[(j + 1) % n])) return true
        }
        for (i in 0 until n) for (j in 0 until n) {
            if (j == i || j == (i + 1) % n) continue
            if (onSegment(p[j], p[i], p[(i + 1) % n], 1e-7)) return true
        }
        return false
    }

    /** 1 trong, 0 trên biên, −1 ngoài. */
    fun locate(q: Vec2, p: List<Vec2>, eps: Double = 1e-6): Int {
        for (i in p.indices) if (onSegment(q, p[i], p[(i + 1) % p.size], eps)) return 0
        var c = false
        var j = p.size - 1
        for (i in p.indices) {
            if ((p[i].y > q.y) != (p[j].y > q.y) && q.x < (p[j].x - p[i].x) * (q.y - p[i].y) / (p[j].y - p[i].y) + p[i].x) c = !c
            j = i
        }
        return if (c) 1 else -1
    }

    private fun crossesAny(a: List<Vec2>, b: List<Vec2>) = a.indices.any { i ->
        b.indices.any { j -> properCross(a[i], a[(i + 1) % a.size], b[j], b[(j + 1) % b.size]) }
    }

    /** Lỗ mở nằm trọn trong đường bao; được phép chạm biên (ví dụ chân cửa đi trùng chân tường). */
    fun inside(hole: List<Vec2>, outer: List<Vec2>) =
        hole.all { locate(it, outer) >= 0 } && !crossesAny(hole, outer) && locate(interior(hole), outer) > 0

    fun overlap(a: List<Vec2>, b: List<Vec2>) =
        crossesAny(a, b) || a.any { locate(it, b) > 0 } || b.any { locate(it, a) > 0 } ||
            locate(interior(a), b) > 0 || locate(interior(b), a) > 0

    /** Một điểm chắc chắn nằm trong đa giác đơn. */
    fun interior(p: List<Vec2>): Vec2 {
        val t = triangulate(p, emptyList()).maxByOrNull { (a, b, c) -> abs(orient(a, b, c)) } ?: return p[0]
        return (t[0] + t[1] + t[2]) * (1.0 / 3)
    }

    /** Chia tam giác đa giác có lỗ (cắt tai, nối cầu vào lỗ). Kết quả ngược chiều kim đồng hồ. */
    fun triangulate(outer: List<Vec2>, holes: List<List<Vec2>>): List<List<Vec2>> {
        val ring = clean(if (signedArea(outer) < 0) outer.reversed() else outer)
        val hs = holes.map { clean(if (signedArea(it) > 0) it.reversed() else it) }.filter { it.size >= 3 }.sortedByDescending { h -> h.maxOf { it.x } }
        if (hs.isEmpty()) return earClip(ring)
        // Ô mở chạm biên hoặc chạm nhau (chân cửa trùng chân tường): thêm đỉnh chung rồi mới nối.
        // Cửa cao hết tường tách mặt thành nhiều mảnh, nên giữ một danh sách vòng.
        val all = (hs + listOf(ring)).flatten()
        val rings = mutableListOf(withTouching(ring, all))
        val split = hs.map { withTouching(it, all) }
        val links = ArrayList<Pair<Vec2, Vec2>>()
        for ((k, h) in split.withIndex()) {
            val inside = interior(hs[k])
            val i = rings.indexOfFirst { locate(inside, it) >= 0 }
            if (i >= 0) rings += splitRing(clean(bridge(rings.removeAt(i), h, split.drop(k + 1), links)), links)
        }
        return rings.flatMap(::earClip)
    }

    private fun earClip(ring: List<Vec2>): List<List<Vec2>> {
        val out = ArrayList<List<Vec2>>()
        val r = ring.toMutableList()
        var guard = 0
        while (r.size > 3 && guard++ < 10_000) {
            var cut = -1
            var bestScore = -1.0
            for (i in r.indices) {
                val a = r[(i + r.size - 1) % r.size]; val b = r[i]; val c = r[(i + 1) % r.size]
                val o = orient(a, b, c)
                if (o <= 1e-14) continue
                if (r.any { it != a && it != b && it != c && strictlyIn(it, a, b, c) }) continue
                // Ưu tiên tai "béo" để tránh tam giác quá mảnh.
                val score = o / max((a - b).len, max((b - c).len, (a - c).len)).let { it * it }
                if (score > bestScore) { bestScore = score; cut = i }
            }
            if (cut < 0) {
                val flat = r.indices.firstOrNull { i -> abs(orient(r[(i + r.size - 1) % r.size], r[i], r[(i + 1) % r.size])) <= 1e-14 } ?: break
                r.removeAt(flat); continue
            }
            out += listOf(r[(cut + r.size - 1) % r.size], r[cut], r[(cut + 1) % r.size])
            r.removeAt(cut)
        }
        if (r.size == 3 && orient(r[0], r[1], r[2]) > 1e-14) out += r.toList()
        return out
    }

    private fun clean(p: List<Vec2>) = p.filterIndexed { i, v -> (v - p[(i + 1) % p.size]).len > 1e-9 }

    private fun withTouching(p: List<Vec2>, others: List<Vec2>): List<Vec2> = p.indices.flatMap { i ->
        val a = p[i]; val b = p[(i + 1) % p.size]
        listOf(a) + others.filter { (it - a).len > 1e-9 && (it - b).len > 1e-9 && onSegment(it, a, b, 1e-6) }.distinct().sortedBy { (it - a).len }
    }

    /** Bỏ các cạnh biên đi rồi về trùng nhau (không tính cầu nối [links]); vòng có thể tách thành nhiều vòng độc lập. */
    private fun splitRing(p: List<Vec2>, links: List<Pair<Vec2, Vec2>>): List<List<Vec2>> {
        val n = p.size
        if (n < 3) return emptyList()
        fun same(a: Vec2, b: Vec2) = (a - b).len < 1e-9
        for (i in 0 until n) for (j in i + 1 until n) if (same(p[i], p[(j + 1) % n]) && same(p[(i + 1) % n], p[j]) &&
            links.none { (a, b) -> (same(a, p[i]) && same(b, p[(i + 1) % n])) || (same(b, p[i]) && same(a, p[(i + 1) % n])) }) {
            val inner = p.subList(i + 1, j)
            val outer = p.subList(j + 1, n) + p.subList(0, i)
            return splitRing(inner, links) + splitRing(outer, links)
        }
        return listOf(p)
    }

    private fun strictlyIn(p: Vec2, a: Vec2, b: Vec2, c: Vec2): Boolean {
        val e = 1e-12
        return orient(a, b, p) > e && orient(b, c, p) > e && orient(c, a, p) > e ||
            // Đỉnh nằm đúng trên đường chéo sắp cắt cũng chặn tai.
            (orient(a, b, p) > e && orient(b, c, p) > e && abs(orient(c, a, p)) <= e && ((p - a) dot (c - a)) > 0 && ((p - c) dot (a - c)) > 0)
    }

    private fun bridge(ring: List<Vec2>, hole: List<Vec2>, rest: List<List<Vec2>>, links: MutableList<Pair<Vec2, Vec2>>): List<Vec2> {
        var best: Triple<Int, Int, Double>? = null
        for (hi in hole.indices) for (ri in ring.indices) {
            val a = hole[hi]; val b = ring[ri]; val d = (a - b).len
            if (best != null && d >= best.third) continue
            val blocked = (listOf(ring, hole) + rest).any { poly ->
                poly.indices.any { i -> properCross(a, b, poly[i], poly[(i + 1) % poly.size], 1e-9) } ||
                    poly.any { it != a && it != b && d > 1e-9 && onSegment(it, a, b, 1e-9) }
            }
            // Cầu phải đi vào phía trong góc của đường bao tại ri.
            val prev = ring[(ri + ring.size - 1) % ring.size]; val next = ring[(ri + 1) % ring.size]
            val convex = orient(prev, b, next) >= 0
            fun sees(q: Vec2) = if (convex) orient(prev, b, q) >= -1e-12 && orient(b, next, q) >= -1e-12 else !(orient(prev, b, q) < -1e-12 && orient(b, next, q) < -1e-12)
            val inCone = if (d < 1e-9) sees(hole[(hi + 1) % hole.size]) && sees(hole[(hi + hole.size - 1) % hole.size]) else sees(a)
            if (!blocked && inCone) best = Triple(hi, ri, d)
        }
        val (hi, ri, gap) = best ?: return ring
        if (gap > 1e-9) links += hole[hi] to ring[ri]
        val h = hole.drop(hi) + hole.take(hi)
        return ring.take(ri + 1) + h + h.first() + ring.drop(ri)
    }

    fun bounds(p: List<Vec2>): Pair<Vec2, Vec2> =
        Vec2(p.minOf { it.x }, p.minOf { it.y }) to Vec2(p.maxOf { it.x }, p.maxOf { it.y })

    /** Cắt đa giác lồi/lõm bởi hình chữ nhật (Sutherland–Hodgman). */
    fun clipRect(p: List<Vec2>, x0: Double, y0: Double, x1: Double, y1: Double): List<Vec2> {
        fun cut(src: List<Vec2>, inside: (Vec2) -> Double): List<Vec2> {
            val out = ArrayList<Vec2>()
            for (i in src.indices) {
                val a = src[i]; val b = src[(i + 1) % src.size]
                val da = inside(a); val db = inside(b)
                if (da >= 0) out += a
                if ((da >= 0) != (db >= 0)) out += a + (b - a) * (da / (da - db))
            }
            return out
        }
        var r = p
        for (f in listOf<(Vec2) -> Double>({ it.x - x0 }, { x1 - it.x }, { it.y - y0 }, { y1 - it.y })) { if (r.isEmpty()) break; r = cut(r, f) }
        return r
    }

    fun rectsOverlap(a: DoubleArray, b: DoubleArray): Double =
        max(0.0, min(a[2], b[2]) - max(a[0], b[0])) * max(0.0, min(a[3], b[3]) - max(a[1], b[1]))
}
