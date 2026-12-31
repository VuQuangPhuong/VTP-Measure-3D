package vn.vtp.measure3d.core.measure

import vn.vtp.measure3d.core.geom.Quat
import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.geom.angleBetween
import vn.vtp.measure3d.core.model.HitKind
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

enum class MarkKind { SURFACE, FREE, TECHNICAL }

/**
 * Bản đồ mốc của một phiên AR: giữ quan hệ giữa khu vực đo và vị trí thật.
 *
 * Mỗi đỉnh đo có một mốc gắn vào chính bề mặt nó nằm trên (nền, tường). Khi ARCore hiểu lại không gian, ví dụ nâng nền
 * lên vài cm sau khi người dùng quay đi rồi quay lại, các mốc bề mặt đi theo bề mặt và kéo cả bộ nét về đúng chỗ.
 * Phép đổi hệ luôn là phép dời cứng (quay quanh trọng lực và tịnh tiến) khớp với mọi mốc còn theo dõi, nên không làm đổi số đo.
 */
class AnchorMap {
    data class Mark(val id: String, val kind: MarkKind, val inFrame: Rigid, val world: Rigid, val tracking: Boolean)

    private val map = LinkedHashMap<String, Mark>()
    val all: Collection<Mark> get() = map.values
    operator fun get(id: String) = map[id]
    fun clear() = map.clear()
    fun remove(id: String) { map.remove(id) }

    /** Mốc đầu tiên định nghĩa khu vực đo. Các mốc sau được gắn theo [known], hoặc theo phép khớp hiện có. */
    fun add(id: String, kind: MarkKind, world: Rigid, inFrame: Vec3? = null, known: Rigid? = null): Boolean {
        val f = known ?: if (map.isEmpty()) Rigid.ID else fit(world.t)?.toFrame ?: return false
        val pose = (f * world).let { if (inFrame == null) it else Rigid(it.q, inFrame) }
        map[id] = Mark(id, kind, pose, world, true); return true
    }

    fun update(id: String, world: Rigid, tracking: Boolean) { map[id]?.let { map[id] = it.copy(world = world, tracking = tracking) } }

    fun nearestDistance(world: Vec3) = map.values.filter { it.tracking }.minOfOrNull { it.world.t.dist(world) } ?: Double.POSITIVE_INFINITY
    fun needsNew(world: Vec3) = map.isNotEmpty() && nearestDistance(world) > NEW_AT_M

    /** [residual]: mức các mốc quanh đây còn vênh nhau sau khi khớp, mét. */
    class Fit(val toFrame: Rigid, val residual: Double, val used: Int)

    /**
     * Khớp hệ quanh [focus]. Mốc gần và mốc gắn bề mặt nặng ký hơn; mốc lạc hẳn khỏi số đông bị giảm trọng số.
     * Mỗi mốc góp thêm bốn điểm phụ theo hướng của nó, nên một mốc duy nhất vẫn xác định được hướng quay.
     */
    fun fit(focus: Vec3): Fit? {
        val ms = map.values.filter { it.tracking }
        if (ms.isEmpty()) return null
        val hasSurface = ms.any { it.kind == MarkKind.SURFACE && it.world.t.dist(focus) < 6 }
        val base = ms.map { m -> val d = m.world.t.dist(focus); (when (m.kind) { MarkKind.SURFACE -> 1.0; MarkKind.FREE -> 0.4; MarkKind.TECHNICAL -> if (hasSurface) 0.02 else 0.4 }) / (0.25 + d * d) }
        var w = base; var t = solve(ms, w)
        if (ms.size >= 3) repeat(4) {
            val r = ms.map { t.apply(it.world.t).dist(it.inFrame.t) }; val cut = maxOf(0.02, weightedMedian(r, w) * 1.5)
            w = base.mapIndexed { i, b -> if (r[i] <= cut) b else b * (cut / r[i]) * (cut / r[i]) }; t = solve(ms, w)
        }
        val sum = w.sum()
        return Fit(t, sqrt(ms.indices.sumOf { val r = t.apply(ms[it].world.t).dist(ms[it].inFrame.t); w[it] * r * r } / sum), ms.size)
    }

    private fun weightedMedian(v: List<Double>, w: List<Double>): Double { val s = v.indices.sortedBy { v[it] }; val half = w.sum() / 2; var a = 0.0; for (i in s) { a += w[i]; if (a >= half) return v[i] }; return v[s.last()] }

    private fun solve(ms: List<Mark>, w: List<Double>): Rigid {
        val a = ArrayList<Vec3>(); val b = ArrayList<Vec3>(); val k = ArrayList<Double>()
        for ((i, m) in ms.withIndex()) for (o in ARMS) { a += m.world.apply(o); b += m.inFrame.apply(o); k += w[i] }
        return fitYaw(a, b, k)
    }

    /** Dời cả bộ nét về đúng chỗ khi người dùng tự căn lại. Số đo trong khu vực giữ nguyên. */
    fun correct(delta: Rigid) { for ((k, m) in map.toMap()) map[k] = m.copy(inFrame = delta * m.inFrame) }

    /** Mốc cũ vẫn giúp giữ hệ, nhưng không còn đại diện cho vị trí thật của đỉnh. */
    fun demote() { for ((k, m) in map.toMap()) map[k] = m.copy(kind = MarkKind.TECHNICAL) }

    /**
     * Vị trí các đỉnh theo hiểu biết mới nhất của ARCore, trong hệ khu vực đo. Chỉ là đề xuất:
     * hình học chỉ đổi khi người dùng xác nhận. Rỗng nếu chưa đủ mốc bề mặt.
     */
    fun refined(ids: Set<String>): Map<String, Vec3> {
        val ms = map.values.filter { it.id in ids && it.tracking && it.kind == MarkKind.SURFACE }
        if (ms.size < 2) return emptyMap()
        val t = solve(ms, ms.map { 1.0 }); return ms.associate { it.id to t.apply(it.world.t) }
    }

    /** Sau khi người dùng nhận vị trí tinh chỉnh, mốc phải nhớ tọa độ mới. */
    fun accept(pos: Map<String, Vec3>) { for ((id, p) in pos) map[id]?.let { map[id] = it.copy(inFrame = Rigid(it.inFrame.q, p)) } }

    companion object {
        const val NEW_AT_M = 5.0
        private val ARMS = listOf(Vec3(0.2, 0.0, 0.0), Vec3(-0.2, 0.0, 0.0), Vec3(0.0, 0.2, 0.0), Vec3(0.0, -0.2, 0.0))

        /** Phép quay quanh trọng lực và tịnh tiến đưa [a] về gần [b] nhất. */
        fun fitYaw(a: List<Vec3>, b: List<Vec3>, w: List<Double>): Rigid {
            val s = w.sum(); fun mean(p: List<Vec3>) = p.indices.fold(Vec3.ZERO) { m, i -> m + p[i] * w[i] } * (1 / s)
            val ca = mean(a); val cb = mean(b); var sin = 0.0; var cos = 0.0
            for (i in a.indices) { val x = a[i] - ca; val y = b[i] - cb; cos += w[i] * (x.x * y.x + x.y * y.y); sin += w[i] * (x.x * y.y - x.y * y.x) }
            val q = Quat.aboutZ(if (hypot(sin, cos) < 1e-12) 0.0 else atan2(sin, cos)); return Rigid(q, cb - q.rotate(ca))
        }
    }
}

/** Người dùng ngắm lại đỉnh cũ để kéo bộ nét về đúng chỗ. Một đỉnh sửa vị trí, hai đỉnh sửa thêm hướng. */
class Reseat {
    /** [stored] tọa độ đã chốt, [world] vị trí thật vừa ngắm. */
    private val pairs = ArrayList<Triple<String, Vec3, Vec3>>()
    fun reset() = pairs.clear()
    val count get() = pairs.size

    /** Trả về phép sửa cần áp lên hệ khu vực đo và độ lệch vừa đo được. */
    fun add(id: String, stored: Vec3, world: Vec3, now: Rigid): Pair<Rigid, Double> {
        pairs.removeAll { it.first == id }; pairs += Triple(id, stored, world); if (pairs.size > 4) pairs.removeAt(0)
        val off = now.apply(world).dist(stored)
        val span = pairs.maxOf { a -> pairs.maxOf { b -> hypot(a.second.x - b.second.x, a.second.y - b.second.y) } }
        val target = if (pairs.size >= 2 && span > 0.25) AnchorMap.fitYaw(pairs.map { it.third }, pairs.map { it.second }, pairs.map { 1.0 }) else Rigid(now.q, stored - now.q.rotate(world))
        return target * now.inverse() to off
    }
}

object DriftCheck {
    /**
     * Tâm đang ngắm vào mặt nằm ngang giữa một nhóm đỉnh cùng cao độ mà cao độ lại khác hẳn: nét vẽ đã lệch khỏi nền.
     * Trả về độ chênh (mét), null nếu không đủ cơ sở kết luận.
     */
    fun floorOffset(points: List<Vec3>, aim: Hit?): Double? {
        if (aim == null || aim.kind != HitKind.PLANE || aim.plane != PlaneKind.HORIZONTAL) return null
        val near = points.filter { hypot(it.x - aim.pos.x, it.y - aim.pos.y) < 2.5 }
        for (p in near) {
            val g = near.filter { kotlin.math.abs(it.z - p.z) < 0.03 }; if (g.size < 3) continue
            if (aim.pos.x !in g.minOf { it.x } - 0.15..g.maxOf { it.x } + 0.15 || aim.pos.y !in g.minOf { it.y } - 0.15..g.maxOf { it.y } + 0.15) continue
            val d = aim.pos.z - g.map { it.z }.average()
            // Dưới 4 cm chưa đủ rõ; trên 35 cm nhiều khả năng là bậc hoặc mặt bàn chứ không phải lệch.
            return d.takeIf { kotlin.math.abs(it) in 0.04..0.35 }
        }
        return null
    }
}

/** Tỷ lệ của bản đồ AR chỉ đáng tin khi máy đã dịch chuyển một đoạn, không chỉ xoay tại chỗ. */
class MapMaturity(private val needM: Double = 0.35, private val maxWaitMs: Long = 20_000) {
    private var travel = 0.0; private var last: Vec3? = null; private var start = 0L
    fun reset() { travel = 0.0; last = null; start = 0L }
    fun push(cam: Vec3, nowMs: Long) { if (start == 0L) start = nowMs; last?.let { val d = it.dist(cam); if (d in 0.004..0.5) { travel += d; last = cam } else if (d >= 0.5) last = cam } ?: run { last = cam } }
    val progress get() = (travel / needM).coerceIn(0.0, 1.0).toFloat()
    val ready get() = travel >= needM
    /** Hết thời gian chờ thì cho đo nhưng gắn cờ, để không khóa người dùng ở chỗ chật. */
    fun waived(nowMs: Long) = !ready && start != 0L && nowMs - start > maxWaitMs
}

data class MarkPair(val pointId: String, val code: String, val site: Vec3, val measured: Vec3)

data class AlignmentResult(
    val toSite: Rigid,
    val residuals: List<Double>,
    /** Lệch tại mốc kiểm tra độc lập, không tham gia tính toán. */
    val checkDeviation: Double?,
    /** Độ nghiêng còn lại giữa hai hệ nếu cho phép quay tự do; lớn bất thường nghĩa là có mốc chọn nhầm. */
    val tiltRad: Double?,
    val scaleHint: Double,
) {
    val rms get() = sqrt(residuals.sumOf { it * it } / residuals.size)
    val max get() = residuals.max()
}

object Alignment {
    /** Lý do các mốc chưa đủ để ghép, null nếu đủ. */
    fun problem(p: List<MarkPair>): String? {
        if (p.size < 3) return "Cần ít nhất 3 mốc chung, hiện có ${p.size}"
        if (p.map { it.pointId }.toSet().size != p.size) return "Có mốc bị chọn hai lần"
        for (sel in listOf<(MarkPair) -> Vec3>({ it.site }, { it.measured })) {
            var best = 0.0; var span = 0.0
            for (i in p.indices) for (j in i + 1 until p.size) {
                span = maxOf(span, sel(p[i]).dist(sel(p[j])))
                for (k in j + 1 until p.size) best = maxOf(best, ((sel(p[j]) - sel(p[i])) cross (sel(p[k]) - sel(p[i]))).len / 2)
            }
            if (span < 0.5) return "Các mốc quá gần nhau, hãy chọn mốc cách nhau từ 0,5 m trở lên"
            if (best < 0.05 * span * span) return "Các mốc gần như thẳng hàng, hãy thêm một mốc lệch hẳn sang bên"
        }
        val hs = p.maxOf { a -> p.maxOf { b -> hypot(a.site.x - b.site.x, a.site.y - b.site.y) } }
        if (hs < 0.3) return "Các mốc nằm trên cùng một đường đứng, không xác định được hướng ngang"
        return null
    }

    /**
     * Ghép theo 4 bậc tự do (quay quanh trọng lực và tịnh tiến) vì cả hai phiên đều biết phương đứng.
     * Không co giãn tỷ lệ, nên chiều dài đã đo không thay đổi.
     */
    fun solve(p: List<MarkPair>, check: MarkPair? = null): AlignmentResult {
        problem(p)?.let { throw IllegalArgumentException(it) }
        val cs = p.fold(Vec3.ZERO) { s, v -> s + v.site } * (1.0 / p.size)
        val cm = p.fold(Vec3.ZERO) { s, v -> s + v.measured } * (1.0 / p.size)
        var sin = 0.0; var cos = 0.0
        for (m in p) { val a = m.measured - cm; val b = m.site - cs; cos += a.x * b.x + a.y * b.y; sin += a.x * b.y - a.y * b.x }
        val q = Quat.aboutZ(atan2(sin, cos))
        val t = Rigid(q, cs - q.rotate(cm))
        fun spread(f: (MarkPair) -> Vec3, c: Vec3) = sqrt(p.sumOf { (f(it) - c).let { d -> d dot d } })
        return AlignmentResult(t, p.map { t.apply(it.measured).dist(it.site) }, check?.let { t.apply(it.measured).dist(it.site) }, tilt(p, t), spread({ it.site }, cs) / spread({ it.measured }, cm))
    }

    private fun tilt(p: List<MarkPair>, t: Rigid): Double? {
        fun n(f: (MarkPair) -> Vec3): Vec3 {
            var best = Vec3.ZERO
            for (i in p.indices) for (j in i + 1 until p.size) for (k in j + 1 until p.size) ((f(p[j]) - f(p[i])) cross (f(p[k]) - f(p[i]))).let { if (it.len > best.len) best = it }
            return best
        }
        // Cùng bộ ba chỉ số nên hai pháp tuyến cùng chiều nếu các mốc khớp.
        val a = angleBetween(n { it.site }, n { t.apply(it.measured) }) ?: return null
        return minOf(a, PI - a)
    }
}
