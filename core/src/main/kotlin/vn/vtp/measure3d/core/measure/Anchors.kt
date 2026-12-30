package vn.vtp.measure3d.core.measure

import vn.vtp.measure3d.core.geom.Quat
import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.geom.angleBetween
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Cụm neo kỹ thuật. ARCore có thể dịch hệ "world" khi hiểu thêm về không gian, còn neo bám theo vị trí thật.
 * Mỗi cụm giữ quan hệ cố định giữa neo và khu vực đo; tọa độ mới luôn tính qua cụm gần nhất.
 * Cụm neo không phải đỉnh đo: không tạo đoạn, không làm đổi chiều dài tuyến.
 */
class AnchorClusters {
    /** [anchorInFrame]: tư thế neo trong khu vực đo, cố định từ lúc tạo. */
    data class Cluster(val id: String, val anchorInFrame: Rigid, val worldNow: Rigid, val tracking: Boolean)

    private val map = LinkedHashMap<String, Cluster>()
    val all: Collection<Cluster> get() = map.values
    fun clear() = map.clear()

    /** world → khu vực đo, tính qua cụm gần [worldPos]. Null khi không còn neo nào theo dõi được. */
    fun frameFromWorld(worldPos: Vec3): Rigid? = nearest(worldPos)?.let { c -> (c.anchorInFrame * c.worldNow.inverse()).gravityLocked(worldPos) }

    fun nearest(worldPos: Vec3): Cluster? = map.values.filter { it.tracking }.minByOrNull { it.worldNow.t.dist(worldPos) }
    fun nearestDistance(worldPos: Vec3): Double = nearest(worldPos)?.worldNow?.t?.dist(worldPos) ?: Double.POSITIVE_INFINITY

    /** Neo đầu tiên định nghĩa khu vực đo ([initial] = world lúc bắt đầu). Các neo sau gắn vào hệ sẵn có. */
    fun add(id: String, world: Rigid, initial: Rigid = Rigid.ID): Boolean {
        val f = if (map.isEmpty()) initial else frameFromWorld(world.t) ?: return false
        map[id] = Cluster(id, f * world, world, true)
        return true
    }

    fun update(id: String, world: Rigid, tracking: Boolean) { map[id]?.let { map[id] = it.copy(worldNow = world, tracking = tracking) } }

    /** Khoảng cách tạo neo mới, nhỏ hơn 8 m để vùng đo luôn nằm trong khuyến nghị của ARCore. */
    fun needsNew(worldPos: Vec3) = map.isNotEmpty() && nearestDistance(worldPos) > NEW_AT_M

    companion object { const val NEW_AT_M = 5.0 }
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
