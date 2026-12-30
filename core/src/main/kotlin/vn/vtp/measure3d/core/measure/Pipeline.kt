package vn.vtp.measure3d.core.measure

import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.ConstraintKind
import vn.vtp.measure3d.core.model.HitKind
import vn.vtp.measure3d.core.model.Placement
import vn.vtp.measure3d.core.model.PointSource

data class AimResult(val state: AimState, val shiftM: Double? = null, val note: String = "", val live: Vec3? = null)

/** Nối hit-test, ổn định nhiều khung hình và ràng buộc hình học thành một điểm dự kiến. */
class AimPipeline {
    private val raw = AimStabilizer(); private val con = AimStabilizer()
    private var last: Any? = null
    fun reset() { raw.reset(); con.reset() }

    fun step(f: AimFrame, mode: ConstraintKind, base: Vec3?, plane: PlaneFrame?): AimResult {
        val key = Triple(mode, base, plane)
        if (key != last) { con.reset(); last = key }
        val r = raw.push(f)
        val need = when (mode) { ConstraintKind.VERTICAL, ConstraintKind.HORIZONTAL -> base != null; ConstraintKind.PLANE -> plane != null; else -> false }
        if (!need || f.blockReason != null) { if (f.blockReason != null) con.reset(); return AimResult(r, live = f.hit?.pos.takeIf { f.blockReason == null }) }
        val hit = f.hit?.let { Placement(it.pos, hit = it.kind) }
        val c = when (mode) {
            ConstraintKind.VERTICAL -> Constraints.vertical(base!!, f.cameraPos, f.rayDir, hit)
            ConstraintKind.HORIZONTAL -> Constraints.horizontal(base!!, f.cameraPos, f.rayDir, hit)
            else -> Constraints.plane(plane!!, f.cameraPos, f.rayDir, hit)
        }
        if (c == null) {
            con.reset()
            return AimResult(AimState(AimLevel.BLOCKED, if (mode == ConstraintKind.VERTICAL) "Tâm ngắm chưa nằm trên phương đứng qua điểm trước" else "Hướng ngắm chưa cắt được ràng buộc đã chọn",
                if (mode == ConstraintKind.VERTICAL) "Lia dọc theo cột, đứng lùi ra để góc ngắm bớt dốc" else "Đổi vị trí đứng để nhìn thẳng vào mặt hơn", null, 0f))
        }
        val s = con.push(f.copy(hit = Hit(c.placement.pos, f.cameraPos.dist(c.placement.pos), f.hit?.kind ?: HitKind.NONE)))
        // Điểm thô chỉ có nghĩa khi bề mặt đo được nằm gần điểm chiếu; nếu tia lọt ra nền xa thì không lưu.
        val near = r.placement?.takeIf { p -> s.placement != null && p.pos.dist(s.placement.pos) < 0.3 }
        val p = s.placement?.copy(source = PointSource.CONSTRAINED, constraint = mode, rawPos = near?.pos ?: s.placement.pos, hit = near?.hit ?: HitKind.NONE)
        return AimResult(s.copy(placement = p), near?.pos?.dist(p!!.pos), c.note, c.placement.pos)
    }
}
