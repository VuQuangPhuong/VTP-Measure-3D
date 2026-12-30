package vn.vtp.measure3d.core.photo

import vn.vtp.measure3d.core.draw.Dim3
import vn.vtp.measure3d.core.draw.DimSpec
import vn.vtp.measure3d.core.draw.DimStyle
import vn.vtp.measure3d.core.draw.Dims
import vn.vtp.measure3d.core.draw.Op
import vn.vtp.measure3d.core.draw.PlacedDim
import vn.vtp.measure3d.core.draw.Raster
import vn.vtp.measure3d.core.draw.Rasterizer
import vn.vtp.measure3d.core.draw.Scene
import vn.vtp.measure3d.core.draw.View
import vn.vtp.measure3d.core.draw.moved
import vn.vtp.measure3d.core.draw.rgb
import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.Affine
import vn.vtp.measure3d.core.model.DimRole
import vn.vtp.measure3d.core.model.EndState
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.Geo
import vn.vtp.measure3d.core.model.Mask
import vn.vtp.measure3d.core.model.Photo
import vn.vtp.measure3d.core.model.PhotoCamera
import vn.vtp.measure3d.core.model.PhotoDim
import vn.vtp.measure3d.core.model.PhotoKind
import vn.vtp.measure3d.core.model.PhotoMode
import vn.vtp.measure3d.core.model.Project
import vn.vtp.measure3d.core.model.SnapPoint
import kotlin.math.max

/** Xoay ảnh cảm biến về đúng chiều nhìn, kèm phép đổi điểm ảnh tương ứng. */
object SensorTransform {
    /** Quay [deg]° theo chiều kim đồng hồ ảnh kích thước [w] × [h]. Trả về biến đổi và kích thước mới. */
    fun rotate(deg: Int, w: Int, h: Int): Triple<Affine, Int, Int> = when (((deg % 360) + 360) % 360) {
        0 -> Triple(Affine.ID, w, h)
        90 -> Triple(Affine(0.0, -1.0, h.toDouble(), 1.0, 0.0, 0.0), h, w)
        180 -> Triple(Affine(-1.0, 0.0, w.toDouble(), 0.0, -1.0, h.toDouble()), w, h)
        270 -> Triple(Affine(0.0, 1.0, 0.0, -1.0, 0.0, w.toDouble()), h, w)
        else -> throw IllegalArgumentException("Góc xoay phải là bội của 90")
    }

    /**
     * Góc quay để ảnh lưu đứng thẳng theo trọng lực, không phụ thuộc việc người dùng có khóa xoay màn hình.
     * Null khi camera chĩa gần thẳng lên hoặc xuống, lúc đó "phía trên" của ảnh không xác định.
     */
    fun upright(cameraInFrame: Rigid): Int? {
        val u = cameraInFrame.q.conj().rotate(Vec3.UP)
        if (kotlin.math.hypot(u.x, u.y) < 0.35) return null
        return mapOf(0 to u.y, 90 to -u.x, 180 to -u.y, 270 to u.x).maxBy { it.value }.key
    }
}

/** Độ sâu thật tại điểm ảnh đã lưu, mét; null khi không có dữ liệu. */
fun interface DepthProbe { fun depthAt(px: Vec2): Double? }

data class CaptureReport(val photo: Photo, val advice: List<String>)

object PhotoDims {
    /** Tọa độ điểm trong khu vực đo của ảnh; null nếu hai khu vực chưa căn chỉnh với nhau. */
    fun inFrame(geo: Geo, pointId: String, frameId: String?): Vec3? {
        val p = geo.point(pointId) ?: return null
        if (p.frameId == frameId) return p.pos
        return geo.frameMap[frameId]?.toSite?.inverse()?.apply(geo.site(p) ?: return null)
    }

    fun view(c: PhotoCamera, w: Int, h: Int) = View.ofPhoto(c, Rigid.ID, w, h)

    private fun state(v: View, p: Vec3, probe: DepthProbe?, occluder: Rasterizer?): EndState {
        val q = v.project(p) ?: return EndState.OUTSIDE
        if (q.x < 0 || q.y < 0 || q.x > v.w || q.y > v.h) return EndState.OUTSIDE
        if (occluder != null) {
            val k = occluder.view.w.toDouble() / v.w
            // Vật che phải gần hơn rõ rệt; các mặt chứa chính điểm này nằm cùng độ sâu nên không tính.
            if (occluder.hidden(p, 0.03) && listOf(-3, 3).all { dx -> listOf(-3, 3).all { dy -> hiddenAt(occluder, q.x * k + dx, q.y * k + dy, q.z) } }) return EndState.OCCLUDED
        }
        val d = probe?.depthAt(Vec2(q.x, q.y)) ?: return EndState.UNCHECKED
        return if (d < q.z - max(0.15, q.z * 0.08)) EndState.OCCLUDED else EndState.VISIBLE
    }

    private fun hiddenAt(r: Rasterizer, x: Double, y: Double, depth: Double): Boolean {
        val xi = x.toInt(); val yi = y.toInt()
        if (xi !in 0 until r.view.w || yi !in 0 until r.view.h) return true
        val z = r.z[yi * r.view.w + xi]
        return z > 0 && 1 / z.toDouble() < depth * 0.97 - 0.02
    }

    /** Dùng các mặt đã đo để biết đầu đo có khuất sau tường không. */
    fun occluder(geo: Geo, frameId: String?, c: PhotoCamera, w: Int, h: Int): Rasterizer? {
        val toSite = geo.frameMap[frameId]?.toSite ?: return null
        val scene = Scene.build(geo)
        if (scene.faces.isEmpty()) return null
        val k = 480.0 / max(w, h)
        val v = View.ofPhoto(c, toSite, w, h, k)
        val r = Rasterizer(View(Rigid(v.pose.q, v.pose.t).let { toSite.inverse() * it }, v.fx, v.fy, v.cx, v.cy, false, v.w, v.h, v.post), Raster(v.w, v.h))
        val inv = toSite.inverse()
        r.draw(scene.faces.map { it.patch(true) { _, _ -> 0 }.moved(inv) }, false)
        return r
    }

    fun dim(geo: Geo, edgeId: String, frameId: String?, v: View, probe: DepthProbe?, occ: Rasterizer?, id: String, later: Boolean = false): PhotoDim? {
        val e = geo.edge(edgeId) ?: return null
        val pa = inFrame(geo, e.a, frameId) ?: return null; val pb = inFrame(geo, e.b, frameId) ?: return null
        val m = geo.metrics(e) ?: return null
        if (m.degenerate) return null
        val o = geo.objectOfEdge(edgeId)
        fun snap(id2: String, p: Vec3) = geo.point(id2)!!.let { SnapPoint(it.id, it.code, p, it.rev, state(v, p, probe, occ)) }
        return PhotoDim(id, e.id, geo.code(e), e.role, o?.id, o?.title.orEmpty(), snap(e.a, pa), snap(e.b, pb), e.role.value(m), geo.precise(e), geo.edgeSource(e), geo.edgeStatus(e).label, e.rev, later)
    }

    fun drawable(d: PhotoDim) = listOf(d.a, d.b).all { it.state == EndState.VISIBLE || it.state == EndState.UNCHECKED }

    fun label(d: PhotoDim, p: Project): String {
        val v = Fmt.length(d.valueM, p.unit, d.precise)
        return if (d.objectTitle.isNotEmpty()) "${d.objectTitle} · ${d.role.short} $v" else "${d.edgeCode} · ${d.role.short} $v"
    }

    /** Các đoạn được ghi lên ảnh theo chế độ chụp. Chỉ gồm số đo đã chốt. */
    fun edgesFor(geo: Geo, mode: PhotoMode, objectIds: List<String>, activeEdge: String?): List<String> = when (mode) {
        PhotoMode.OBJECT -> objectIds.take(1).flatMap { geo.obj(it)?.edgeIds.orEmpty() }.ifEmpty { listOfNotNull(activeEdge) }
        PhotoMode.MULTI -> objectIds.flatMap { geo.obj(it)?.edgeIds.orEmpty() }
        PhotoMode.OVERVIEW -> geo.objects.flatMap { it.edgeIds }.ifEmpty { geo.edges.filter { !it.derived }.map { it.id } }
    }.distinct()

    /** Tạo bản ghi ảnh từ thông số đã sao chép của đúng khung hình chụp. */
    fun capture(
        p: Project, id: String, code: String, at: Long, w: Int, h: Int, cam: PhotoCamera?, mode: PhotoMode, objectIds: List<String>,
        activeEdge: String?, tracking: String, probe: DepthProbe?, newId: () -> String, synthetic: Boolean = false,
    ): CaptureReport {
        val g = p.geo; val frame = g.activeFrame
        val advice = ArrayList<String>()
        val dims = if (cam == null) emptyList() else {
            val v = view(cam, w, h); val occ = occluder(g, frame, cam, w, h)
            edgesFor(g, mode, objectIds, activeEdge).mapNotNull { dim(g, it, frame, v, probe, occ, newId()) }
        }
        if (cam == null) advice += "Chưa bám được vị trí khi chụp. Ảnh lưu dạng tham khảo, chưa vẽ được kích thước."
        // Toàn cảnh chỉ giữ đoạn nằm trong khung, không cảnh báo cho những phần ở nơi khác.
        val kept = if (mode == PhotoMode.OVERVIEW) dims.filter(::drawable) else dims
        for (d in kept.filterNot(::drawable)) for (s in listOf(d.a, d.b)) when (s.state) {
            EndState.OUTSIDE -> advice += "Đoạn ${d.edgeCode}: điểm ${s.code} nằm ngoài khung ảnh. Lùi lại nơi an toàn hoặc xoay máy rồi chụp bổ sung."
            EndState.OCCLUDED -> advice += "Đoạn ${d.edgeCode}: điểm ${s.code} bị che khuất. Đổi góc để thấy cả hai đầu rồi chụp bổ sung."
            else -> Unit
        }
        val ok = kept.any(::drawable)
        if (cam != null && kept.isEmpty()) advice += "Chưa có số đo nào đã chốt nằm trọn trong ảnh. Ảnh lưu dạng tham khảo."
        val snap = if (cam == null) emptyList() else g.points.mapNotNull { q -> inFrame(g, q.id, frame)?.let { SnapPoint(q.id, q.code, it, q.rev) } }
        val objs = (objectIds.takeIf { mode != PhotoMode.OVERVIEW }.orEmpty() + kept.filter(::drawable).mapNotNull { it.objectId }).distinct()
        return CaptureReport(
            Photo(id, code, frame, at, w, h, cam, mode, if (ok) PhotoKind.DIMENSIONED else PhotoKind.REFERENCE, objs, g.activeZone, kept, snap, tracking, geoRev = g.rev, synthetic = synthetic), advice,
        )
    }

    /** Gắn thêm số đo vào ảnh cũ; chỉ làm được khi hệ tọa độ của ảnh còn khớp với điểm đo. */
    fun addLater(p: Project, photo: Photo, edgeId: String, id: String): PhotoDim? {
        val cam = photo.camera ?: return null
        if (photo.dims.any { it.edgeId == edgeId }) return null
        return dim(p.geo, edgeId, photo.frameId, view(cam, photo.width, photo.height), null, occluder(p.geo, photo.frameId, cam, photo.width, photo.height), id, true)
    }

    enum class Mode(val label: String) { AT_CAPTURE("Lúc chụp"), UPDATED("Đã cập nhật") }

    /** Một số đo theo chế độ xem, cùng mức thay đổi so với lúc chụp. */
    data class Shown(val dim: PhotoDim, val changed: Boolean, val oldValue: Double, val movedPx: Double, val needsConfirm: Boolean, val missing: Boolean = false)

    fun shown(p: Project, photo: Photo, mode: Mode): List<Shown> = photo.dims.map { d ->
        val cam = photo.camera
        if (mode == Mode.AT_CAPTURE || cam == null) return@map Shown(d, false, d.valueM, 0.0, false)
        val v = view(cam, photo.width, photo.height)
        val now = dim(p.geo, d.edgeId, photo.frameId, v, null, null, d.id, d.addedLater) ?: return@map Shown(d, true, d.valueM, 0.0, true, missing = true)
        fun move(a: SnapPoint, b: SnapPoint) = v.px(a.pos)?.let { x -> v.px(b.pos)?.let { (it - x).len } } ?: 0.0
        val moved = max(move(d.a, now.a), move(d.b, now.b))
        val changed = moved > 0.5 || kotlin.math.abs(now.valueM - d.valueM) > 1e-6
        val keep = now.copy(labelShift = d.labelShift, confirmedRev = d.confirmedRev,
            a = if (!changed) d.a else now.a, b = if (!changed) d.b else now.b)
        Shown(keep, changed, d.valueM, moved, changed && d.confirmedRev != now.edgeRev)
    }

    /** Lớp chú thích, tọa độ theo điểm ảnh của ảnh đã lưu. Ảnh gốc không bị đụng tới. */
    fun place(p: Project, photo: Photo, mode: Mode = Mode.AT_CAPTURE, highlight: String? = null, onlyObject: String? = null, avoid: List<DoubleArray> = emptyList()): List<PlacedDim> {
        val cam = photo.camera ?: return emptyList()
        val v = view(cam, photo.width, photo.height)
        val specs = shown(p, photo, mode).filter { !it.missing && !it.needsConfirm && drawable(it.dim) && (onlyObject == null || it.dim.objectId == onlyObject) }.mapNotNull { s ->
            val d = s.dim; val g = Dim3.of(d.role, d.a.pos, d.b.pos)
            // Phương đứng của khu vực đo luôn là trục Z nên đường dóng chiều cao đúng cả khi máy nghiêng.
            val q = listOf(g.a, g.b, g.lineA, g.lineB).map { v.px(it) ?: return@mapNotNull null }
            DimSpec(d.id, q[0], q[1], q[2], q[3], label(d, p) + if (s.changed) " (đã sửa)" else if (d.addedLater) " (bổ sung)" else "", d.labelShift, highlight == d.id || (highlight != null && highlight == d.objectId), d.status != "Chưa đối chứng" && d.status != "Đã có số đối chứng", if (d.role == DimRole.LENGTH) 0 else 1)
        }
        return Dims.place(specs, photo.width.toDouble(), photo.height.toDouble(), DimStyle.photo(max(photo.width, photo.height).toDouble()), avoid = avoid)
    }

    fun overlay(p: Project, photo: Photo, mode: Mode = Mode.AT_CAPTURE, highlight: String? = null, onlyObject: String? = null, avoid: List<DoubleArray> = emptyList()): List<Op> =
        Dims.ops(place(p, photo, mode, highlight, onlyObject, avoid), DimStyle.photo(max(photo.width, photo.height).toDouble()))

    /** Đối tượng tại vị trí chạm: ưu tiên nhãn, rồi tới đoạn gần nhất. */
    fun pick(p: Project, photo: Photo, at: Vec2, mode: Mode = Mode.AT_CAPTURE, avoid: List<DoubleArray> = emptyList()): PhotoDim? {
        val pl = place(p, photo, mode, avoid = avoid)
        val hit = pl.firstOrNull { at.x in it.label[0]..it.label[2] && at.y in it.label[1]..it.label[3] }
            ?: pl.map { it to minOf(segDist(at, it.d1, it.d2), segDist(at, it.spec.a, it.spec.b)) }.minByOrNull { it.second }?.takeIf { it.second < max(photo.width, photo.height) * 0.03 }?.first
        return photo.dims.firstOrNull { it.id == hit?.spec?.id }
    }
}

fun segDist(p: Vec2, a: Vec2, b: Vec2): Double {
    val ab = b - a; val l = ab dot ab
    val t = if (l < 1e-12) 0.0 else (((p - a) dot ab) / l).coerceIn(0.0, 1.0)
    return (a + ab * t - p).len
}

object Privacy {
    val COVER = rgb(38, 44, 50)

    /** Tô kín vùng riêng tư ngay trên điểm ảnh. Bản trả về không còn dữ liệu gốc dưới lớp che. */
    fun apply(r: Raster, masks: List<Mask>): Raster {
        if (masks.isEmpty()) return r
        val out = Raster(r.w, r.h, r.px.copyOf())
        for (m in masks) {
            val x0 = (minOf(m.x0, m.x1) * r.w).toInt().coerceIn(0, r.w); val x1 = Math.ceil(maxOf(m.x0, m.x1) * r.w).toInt().coerceIn(0, r.w)
            val y0 = (minOf(m.y0, m.y1) * r.h).toInt().coerceIn(0, r.h); val y1 = Math.ceil(maxOf(m.y0, m.y1) * r.h).toInt().coerceIn(0, r.h)
            for (y in y0 until y1) java.util.Arrays.fill(out.px, y * r.w + x0, y * r.w + x1, COVER)
        }
        return out
    }
}
