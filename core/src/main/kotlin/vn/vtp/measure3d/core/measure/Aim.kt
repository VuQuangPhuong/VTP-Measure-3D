package vn.vtp.measure3d.core.measure

import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.ConstraintKind
import vn.vtp.measure3d.core.model.Flag
import vn.vtp.measure3d.core.model.HitKind
import vn.vtp.measure3d.core.model.Placement
import vn.vtp.measure3d.core.model.PointSource
import kotlin.math.abs
import kotlin.math.max

/** Bề mặt người dùng đang nhắm tới, dùng để chọn kết quả hit-test phù hợp. */
enum class AimTarget(val label: String) { AUTO("Tự động"), FLOOR("Nền, chân"), WALL("Mặt đứng"), CORNER("Mép, đỉnh") }

enum class PlaneKind { HORIZONTAL, VERTICAL, NONE }

/** Một kết quả hit-test thật từ ARCore, đã đổi sang hệ Z hướng lên. */
data class Hit(val pos: Vec3, val distance: Double, val kind: HitKind, val plane: PlaneKind = PlaneKind.NONE, val insidePolygon: Boolean = true)

object HitPicker {
    /**
     * Chọn bề mặt phù hợp. Khi bề mặt gần nhất là độ sâu, một mặt phẳng nằm xa hơn hẳn phía sau bị bỏ qua:
     * đó thường là nền lộ ra cạnh mép cột.
     */
    /** Độ sâu và mặt phẳng tại tâm ngắm nói hai vị trí khác nhau: nên đổi góc rồi mới chốt. */
    fun disagree(hits: List<Hit>): Boolean {
        val d = hits.filter { it.kind == HitKind.DEPTH }.minOfOrNull { it.distance } ?: return false; val p = hits.filter { it.kind == HitKind.PLANE && it.insidePolygon }.minOfOrNull { it.distance } ?: return false
        return abs(d - p) in max(0.03, d * 0.03)..max(0.25, d * 0.2)
    }

    fun pick(hits: List<Hit>, target: AimTarget): Hit? {
        val ok = hits.filter { it.pos.finite && it.distance > 0.05 && (it.kind != HitKind.PLANE || it.insidePolygon) }.sortedBy { it.distance }
        val first = ok.firstOrNull() ?: return null
        // Người dùng nói rõ đang ngắm nền hoặc tường thì tin mặt phẳng hơn: nó tổng hợp từ nhiều khung hình,
        // còn độ sâu tức thời trên gạch bóng hay lệch vài cm. Khi không nói rõ thì chỉ bù phần nhiễu nhỏ.
        val gap = when (target) { AimTarget.FLOOR, AimTarget.WALL -> max(0.15, first.distance * 0.12); AimTarget.AUTO -> max(0.06, first.distance * 0.05); AimTarget.CORNER -> max(0.03, first.distance * 0.02) }
        val near = ok.filter { it.distance <= first.distance + gap }
        fun plane(k: PlaneKind) = near.firstOrNull { it.kind == HitKind.PLANE && it.plane == k }
        val depth = near.firstOrNull { it.kind == HitKind.DEPTH }
        val anyPlane = near.firstOrNull { it.kind == HitKind.PLANE }
        return when (target) {
            AimTarget.FLOOR -> plane(PlaneKind.HORIZONTAL) ?: depth ?: anyPlane
            AimTarget.WALL -> plane(PlaneKind.VERTICAL) ?: depth ?: anyPlane
            AimTarget.CORNER -> depth ?: anyPlane
            AimTarget.AUTO -> anyPlane ?: depth
        } ?: first
    }
}

enum class AimLevel(val label: String) { STABLE("Ổn định"), CHECK("Cần kiểm tra"), BLOCKED("Chưa thể đo") }

/** Trạng thái một khung hình. [blockReason] khác null nghĩa là theo dõi không hợp lệ. */
data class AimFrame(
    val timeNs: Long,
    val cameraPos: Vec3,
    val rayDir: Vec3,
    val hit: Hit?,
    /** Khoảng cách đo được tại vài điểm quanh tâm ngắm, để phát hiện mép. */
    val around: List<Double> = emptyList(),
    val blockReason: String? = null,
    val lowLight: Boolean = false,
    val sinceRelocateMs: Long? = null,
    val anchorDistance: Double = 0.0,
    val youngMap: Boolean = false,
    val disagree: Boolean = false,
)

data class AimState(val level: AimLevel, val reason: String, val action: String, val placement: Placement?, val progress: Float)

/**
 * Gom mẫu qua nhiều khung hình khi người dùng giữ tâm trên cùng một mục tiêu.
 * Chỉ dùng mẫu hit-test thật; khi không đủ mẫu thì không trả về điểm nào.
 */
class AimStabilizer(private val minSamples: Int = 8, private val minSpanNs: Long = 350_000_000, private val windowNs: Long = 900_000_000) {
    private val buf = ArrayDeque<AimFrame>()
    fun reset() = buf.clear()

    fun push(f: AimFrame): AimState {
        if (f.blockReason != null) { reset(); return AimState(AimLevel.BLOCKED, f.blockReason, blockAction(f.blockReason), null, 0f) }
        if (f.hit == null) { reset(); return AimState(AimLevel.BLOCKED, "Chưa bắt được bề mặt tại tâm ngắm", "Lia máy chậm qua vùng có vân, hoặc đổi góc nhìn rồi ngắm lại", null, 0f) }
        // Đổi mục tiêu: bỏ mẫu cũ để không trộn hai vị trí.
        buf.lastOrNull()?.hit?.let { if (it.pos.dist(f.hit.pos) > max(0.08, f.hit.distance * 0.06)) reset() }
        buf.addLast(f)
        while (buf.size > 1 && f.timeNs - buf.first().timeNs > windowNs) buf.removeFirst()

        val hits = buf.map { it.hit!! }
        val med = median(hits.map { it.pos })
        val spread = hits.map { it.pos.dist(med) }.sorted().let { it[(it.size * 9 / 10).coerceAtMost(it.lastIndex)] }
        val span = f.timeNs - buf.first().timeNs
        val progress = minOf(1f, buf.size / minSamples.toFloat(), span / minSpanNs.toFloat())
        val dist = f.cameraPos.dist(med)
        // Mẫu dao động nhiều hơn mức này là do tay rung hoặc bề mặt kém; đây là điều kiện chốt điểm, không phải sai số đo.
        val steady = spread <= max(0.010, dist * 0.007)

        val flags = ArrayList<Flag>()
        if (dist > FAR_M) flags += Flag.FAR
        if (!steady) flags += Flag.UNSTABLE
        if (f.around.size >= 2 && f.around.max() - f.around.min() > max(0.10, dist * 0.08)) flags += Flag.EDGE_JUMP
        if (f.youngMap) flags += Flag.YOUNG_MAP
        if (buf.count { it.disagree } * 2 > buf.size) flags += Flag.DISAGREE
        if (hits.all { it.kind == HitKind.FEATURE }) flags += Flag.FEATURE_ONLY
        if (f.lowLight) flags += Flag.LOW_LIGHT
        if (f.sinceRelocateMs != null && f.sinceRelocateMs < 3000) flags += Flag.AFTER_RELOCATE
        if (f.anchorDistance > ANCHOR_M) flags += Flag.FAR_FROM_ANCHOR

        val kind = hits.groupingBy { it.kind }.eachCount().maxBy { it.value }.key
        val pl = Placement(med, PointSource.MEASURED, kind, ConstraintKind.FREE, med, flags, spread, dist)
        if (progress < 1f) return AimState(AimLevel.BLOCKED, "Đang ổn định tâm ngắm", "Giữ máy đứng yên trên mục tiêu", null, progress)
        val top = flags.firstOrNull() ?: return AimState(AimLevel.STABLE, "Bám tốt trên ${kind.label.lowercase()}", "Có thể chốt điểm", pl, 1f)
        return AimState(AimLevel.CHECK, top.label, advice(top), pl, 1f)
    }

    companion object {
        /** ARCore: độ sâu chính xác nhất khoảng 0,5–5 m. Dùng để nhắc lại gần, không chặn đo. */
        const val FAR_M = 5.0

        /** ARCore: tránh đặt vật xa neo quá 8 m. */
        const val ANCHOR_M = 8.0

        fun median(p: List<Vec3>): Vec3 {
            fun m(f: (Vec3) -> Double) = p.map(f).sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
            return Vec3(m { it.x }, m { it.y }, m { it.z })
        }

        fun advice(f: Flag) = when (f) {
            Flag.FAR -> "Đi lại gần mốc còn khoảng 1–4 m rồi chốt"
            Flag.UNSTABLE -> "Tựa tay, giữ máy yên, hoặc đổi sang góc nhìn vuông góc hơn"
            Flag.EDGE_JUMP -> "Dời tâm vào phía trong đối tượng, hoặc lại gần mép rồi ngắm lại"
            Flag.FEATURE_ONLY -> "Lia máy thêm để nhận ra bề mặt trước khi chốt"
            Flag.LOW_LIGHT -> "Bật thêm đèn hoặc chuyển sang chỗ sáng hơn"
            Flag.AFTER_RELOCATE -> "Đợi vài giây, ngắm lại một đỉnh cũ để kiểm tra"
            Flag.YOUNG_MAP -> "Bước qua lại khoảng nửa mét rồi chốt, đừng chỉ xoay máy tại chỗ"
            Flag.DISAGREE -> "Chọn Nền hoặc Mặt đứng trong Công cụ, hoặc đổi góc nhìn rồi ngắm lại"
            Flag.FAR_FROM_ANCHOR -> "Đứng yên một chút để ứng dụng tạo mốc kỹ thuật gần hơn"
        }

        fun blockAction(reason: String) = when {
            "tỷ lệ" in reason -> "Bước hoặc đưa máy qua lại khoảng nửa mét, đừng chỉ xoay tại chỗ"
            "nhận biết" in reason -> "Lia máy chậm qua nền và tường có vân, cách khoảng 1–3 m"
            "sáng" in reason -> "Bật thêm đèn hoặc ra chỗ sáng hơn"
            "nhanh" in reason -> "Di chuyển máy chậm lại"
            "chi tiết" in reason -> "Hướng vào vùng có vân, tránh tường trơn, kính và mặt phản chiếu"
            else -> "Lia máy chậm quanh khu vực vừa đo để ứng dụng bám lại"
        }
    }
}

/** Kết quả áp ràng buộc: luôn kèm điểm thô để người dùng thấy trước độ dời. */
data class Constrained(val placement: Placement, val shiftM: Double?, val note: String)

object Constraints {
    private fun result(p: Vec3, k: ConstraintKind, raw: Placement?, camera: Vec3, extra: List<Flag> = emptyList(), note: String): Constrained {
        val shift = raw?.pos?.dist(p)
        return Constrained(
            Placement(p, PointSource.CONSTRAINED, raw?.hit ?: HitKind.NONE, k, raw?.rawPos ?: p, ((raw?.flags ?: emptyList()) + extra).distinct(), raw?.spreadM, camera.dist(p), raw?.clusterId),
            shift, note,
        )
    }

    /**
     * Đường đứng qua [base]: lấy điểm trên đường gần tia ngắm nhất. Dùng khi đỉnh cột không có bề mặt đo được.
     * Trả về null nếu tia ngắm đi cách đường đứng quá xa so với tầm nhìn, vì khi đó người dùng không ngắm vào đường này.
     */
    fun vertical(base: Vec3, camera: Vec3, ray: Vec3, raw: Placement?): Constrained? {
        val d = ray.unit(); val u = Vec3.UP
        val w = base - camera
        val b = d dot u
        val den = 1 - b * b
        if (den < 0.01) return null
        val t = ((w dot d) - b * (w dot u)) / den
        val s = (b * (w dot d) - (w dot u)) / den
        if (t <= 0) return null
        val p = base + u * s
        val miss = p.dist(camera + d * t)
        if (miss > max(0.05, t * 0.03)) return null
        return result(p, ConstraintKind.VERTICAL, raw, camera, if (t > AimStabilizer.FAR_M) listOf(Flag.FAR) else emptyList(), "Chiếu lên phương đứng qua điểm trước")
    }

    /** Giữ cao độ của [base]. Ưu tiên chiếu điểm đo thật; khi không có thì lấy giao tia ngắm với mặt ngang. */
    fun horizontal(base: Vec3, camera: Vec3, ray: Vec3, raw: Placement?): Constrained? {
        val p = raw?.pos?.let { Vec3(it.x, it.y, base.z) }
            ?: PlaneFrame.of(base, Vec3.UP).intersect(camera, ray.unit())?.takeIf { abs(ray.unit().z) > 0.05 } ?: return null
        return result(p, ConstraintKind.HORIZONTAL, raw, camera, note = "Giữ cùng cao độ với điểm trước")
    }

    fun plane(pl: PlaneFrame, camera: Vec3, ray: Vec3, raw: Placement?): Constrained? {
        val d = ray.unit()
        if (abs(d dot pl.n) < 0.1) return null
        val p = pl.intersect(camera, d) ?: return null
        return result(p, ConstraintKind.PLANE, raw, camera, note = "Giao tia ngắm với mặt phẳng đã chọn")
    }
}

object Snapper {
    /** Đỉnh cũ gần tâm ngắm nhất trên màn hình, trong bán kính [radiusPx]. */
    fun find(center: Vec2, projected: Map<String, Vec2>, radiusPx: Double, exclude: Set<String> = emptySet()): String? =
        projected.filterKeys { it !in exclude }.minByOrNull { (it.value - center).len }?.takeIf { (it.value - center).len <= radiusPx }?.key
}
