package vn.vtp.measure3d.core.draw

import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Poly
import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.geom.centroid
import vn.vtp.measure3d.core.model.Edge
import vn.vtp.measure3d.core.model.EdgeStatus
import vn.vtp.measure3d.core.model.FaceCheck
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.Geo
import vn.vtp.measure3d.core.model.LengthUnit
import vn.vtp.measure3d.core.model.Photo
import vn.vtp.measure3d.core.photo.segDist
import kotlin.math.max

fun Patch.moved(t: Rigid) = Patch(tris.map { a -> Array(3) { t.apply(a[it]) } }, uv, t.rotate(normal), opaque, paint)

/** Ảnh bề mặt đã nắn phẳng, phủ khung [x0], [y0]–[x1], [y1] trong hệ trục của mặt. */
class FaceImage(val raster: Raster, val x0: Double, val y0: Double, val x1: Double, val y1: Double, val coverage: Double) {
    fun colorAt(u: Double, v: Double) = raster.sample((u - x0) / (x1 - x0) * raster.w, (y1 - v) / (y1 - y0) * raster.h)
}

class SceneFace(val id: String, val code: String, val name: String, val plane: PlaneFrame, val outer: List<Vec3>, val holes: List<List<Vec3>>, val tris2: List<List<Vec2>>, val valid: Boolean, val image: FaceImage? = null) {
    fun patch(opaque: Boolean, paint: (Double, Double) -> Int) =
        Patch(tris2.map { t -> Array(3) { plane.to3d(t[it]) } }, tris2.map { t -> Array(3) { t[it] } }, plane.n, opaque, paint)
}

class SceneEdge(val id: String, val edge: Edge, val code: String, val a: Vec3, val b: Vec3, val text: String, val status: EdgeStatus, val derived: Boolean)
class ScenePoint(val id: String, val code: String, val pos: Vec3, val opening: Boolean)

/** Mô hình để xem và xuất. Chỉ gồm phần đã đo; vùng chưa đo để trống. */
class Scene(val points: List<ScenePoint>, val edges: List<SceneEdge>, val faces: List<SceneFace>) {
    val all get() = points.map { it.pos }
    val center get() = if (points.isEmpty()) Vec3.ZERO else Vec3(points.minOf { it.pos.x } + points.maxOf { it.pos.x }, points.minOf { it.pos.y } + points.maxOf { it.pos.y }, points.minOf { it.pos.z } + points.maxOf { it.pos.z }) * 0.5
    val radius get() = max(0.5, points.maxOfOrNull { it.pos.dist(center) } ?: 1.0)

    companion object {
        /** [frameId] null: mọi khu vực đã căn chỉnh, trong hệ công trình. Ngược lại: riêng một khu vực chưa căn chỉnh. */
        fun build(geo: Geo, unit: LengthUnit = LengthUnit.M, frameId: String? = null, hiddenZones: Set<String?> = emptySet(), images: Map<String, FaceImage> = emptyMap()): Scene {
            val pos = geo.points.mapNotNull { p -> (if (frameId == null) geo.site(p) else p.pos.takeIf { _ -> p.frameId == frameId })?.let { p.id to it } }.toMap()
            val openPts = geo.faces.flatMap { f -> f.openings.flatMap { it.loop } }.toSet()
            val outerPts = geo.faces.flatMap { it.outer }.toSet()
            return Scene(
                geo.points.filter { it.id in pos && it.zoneId !in hiddenZones }.map { ScenePoint(it.id, it.code, pos.getValue(it.id), it.id in openPts && it.id !in outerPts) },
                geo.edges.filter { it.a in pos && it.b in pos && it.zoneId !in hiddenZones }.map { e ->
                    SceneEdge(e.id, e, geo.code(e), pos.getValue(e.a), pos.getValue(e.b), geo.code(e) + " " + (geo.value(e)?.let { Fmt.length(it, unit, geo.precise(e)) } ?: ""), geo.edgeStatus(e), e.derived)
                },
                geo.faces.filter { f -> f.zoneId !in hiddenZones && f.outer.all { it in pos } }.mapNotNull { f ->
                    val o = f.outer.map { pos.getValue(it) }; val holes = f.openings.map { op -> op.loop.mapNotNull { pos[it] } }.filter { it.size >= 3 }
                    val r = FaceCheck.check(o, holes); val pl = r.plane ?: return@mapNotNull null
                    // Mặt không hợp lệ chỉ hiện khung dây, không tô để tránh hiểu nhầm.
                    val tris = if (r.valid) Poly.triangulate(r.outer, r.holes) else emptyList()
                    SceneFace(f.id, f.code, f.name, pl, o, holes, tris, r.valid, images[f.id])
                },
            )
        }
    }
}

data class ViewOptions(
    val photosOnFaces: Boolean = true, val wire: Boolean = true, val labels: Boolean = true, val points: Boolean = true, val markers: Boolean = true,
    val fill: Boolean = true, val opaqueFill: Boolean = false, val highlight: Set<String> = emptySet(), val onlyEdges: Set<String>? = null, val scale: Double = 1.0,
    val background: Int = rgb(247, 249, 250), val dimensioned: Boolean = false,
)

class RenderedView(val drawing: Drawing, val view: View, val scene: Scene, private val markers: Map<String, Vec2>) {
    /** Chạm: vị trí chụp, rồi điểm, đoạn, cuối cùng là mặt. */
    fun pick(at: Vec2, radius: Double): Pair<String, String>? {
        markers.minByOrNull { (it.value - at).len }?.takeIf { (it.value - at).len < radius }?.let { return "photo" to it.key }
        scene.points.mapNotNull { p -> view.px(p.pos)?.let { p.id to (it - at).len } }.minByOrNull { it.second }?.takeIf { it.second < radius * 0.6 }?.let { return "point" to it.first }
        scene.edges.mapNotNull { e -> val a = view.px(e.a); val b = view.px(e.b); if (a == null || b == null) null else e.id to segDist(at, a, b) }.minByOrNull { it.second }?.takeIf { it.second < radius }?.let { return "edge" to it.first }
        val (o, d) = view.ray(at)
        return scene.faces.mapNotNull { f ->
            val p = f.plane.intersect(o, d) ?: return@mapNotNull null
            if (f.tris2.any { Poly.locate(f.plane.to2d(p), it) >= 0 }) f.id to p.dist(o) else null
        }.minByOrNull { it.second }?.let { "face" to it.first }
    }
}

object ModelRenderer {
    private val FACE = rgb(120, 170, 190); private val FACE_HI = rgb(0, 168, 150)

    fun render(scene: Scene, view: View, o: ViewOptions = ViewOptions(), photos: List<Pair<Photo, Rigid>> = emptyList()): RenderedView {
        val ops = ArrayList<Op>()
        val img = Raster(view.w, view.h).fill(o.background)
        val rz = Rasterizer(view, img)
        if (o.fill) rz.draw(scene.faces.map { f ->
            val hi = f.id in o.highlight
            val im = f.image.takeIf { o.photosOnFaces }
            if (im != null) f.patch(true) { u, v -> im.colorAt(u, v) }
            else f.patch(o.opaqueFill) { _, _ -> (if (hi) FACE_HI else FACE).withAlpha(if (o.opaqueFill) 255 else if (hi) 130 else 82) }
        })
        ops += Op.Image(0.0, 0.0, view.w.toDouble(), view.h.toDouble(), null, img)
        val s = o.scale
        if (o.wire) for (e in scene.edges) {
            if (o.onlyEdges != null && e.id !in o.onlyEdges) continue
            val hi = e.id in o.highlight
            val col = if (hi) rgb(0, 150, 136) else if (e.status.needsCheck) rgb(214, 90, 0) else if (e.derived) rgb(92, 110, 122) else rgb(22, 50, 66)
            segments(rz, e.a, e.b).forEach { (a, b, hidden) -> ops += Op.Line(a, b, if (hidden) col.withAlpha(110) else col, (if (hi) 3.4 else if (e.derived) 1.3 else 1.9) * s * if (hidden) 0.7 else 1.0, if (hidden) 4 * s else 0.0) }
        }
        val avoid = ArrayList<DoubleArray>()
        if (o.points) {
            // Đỉnh trùng nhau trên góc nhìn này (ví dụ chân và đỉnh cột trên mặt bằng) dùng chung một nhãn.
            val groups = ArrayList<Pair<Vec2, MutableList<ScenePoint>>>()
            for (p in scene.points) {
                if (p.opening && p.id !in o.highlight) continue
                val q = view.px(p.pos) ?: continue
                if (q.x < 0 || q.y < 0 || q.x > view.w || q.y > view.h) continue
                groups.firstOrNull { (it.first - q).len < 5 * s }?.second?.add(p) ?: groups.add(q to mutableListOf(p))
            }
            for ((c, ps) in groups) {
                val hidden = ps.all { rz.hidden(it.pos) }; val text = ps.joinToString(", ") { it.code }
                ops += Op.Dot(c, (if (ps.any { it.id in o.highlight }) 5.0 else 3.0) * s, if (hidden) rgb(255, 255, 255) else rgb(22, 50, 66), rgb(22, 50, 66), 1.0 * s)
                val t = c + Vec2(6 * s, -9 * s)
                ops += Op.Text(t, text, 9.5 * s, rgb(22, 50, 66), true)
                avoid += doubleArrayOf(t.x, t.y - 6 * s, t.x + Font.bold.width(text, 9.5 * s), t.y + 6 * s)
            }
        }
        if (o.labels) {
            val st = DimStyle.paper(s)
            val specs = scene.edges.filter { (o.onlyEdges == null || it.id in o.onlyEdges) && (!it.derived || o.dimensioned || it.id in o.highlight) }.mapNotNull { e ->
                val a = view.px(e.a) ?: return@mapNotNull null; val b = view.px(e.b) ?: return@mapNotNull null
                val hi = e.id in o.highlight; val len = (b - a).len
                // Chỉ ghi nhãn cho cạnh đủ dài trên góc nhìn này và không khuất hoàn toàn.
                if (!hi && len < 26 * s) return@mapNotNull null
                if (!hi && listOf(0.2, 0.5, 0.8).all { rz.hidden(e.a + (e.b - e.a) * it) }) return@mapNotNull null
                val g = Dim3.of(e.edge.role, e.a, e.b); val la = view.px(g.lineA) ?: a; val lb = view.px(g.lineB) ?: b
                DimSpec(e.id, a, b, if (o.dimensioned) la else a, if (o.dimensioned) lb else b, e.text, null, hi, e.status.needsCheck, if (e.derived) 0 else 1, inline = !o.dimensioned)
            }
            ops += Dims.ops(Dims.place(specs, view.w.toDouble(), view.h.toDouble(), st, dropOverlap = !o.dimensioned, avoid = avoid), st).filterNot { !o.dimensioned && it is Op.Line }
        }
        val marks = HashMap<String, Vec2>()
        if (o.markers) for ((ph, toSite) in photos) {
            val cam = ph.camera ?: continue
            val pose = toSite * cam.pose
            val c = view.px(pose.t) ?: continue
            val tip = view.px(pose.t + pose.rotate(Vec3(0.0, 0.0, -1.0)) * (scene.radius * 0.12)) ?: continue
            if (c.x < 0 || c.y < 0 || c.x > view.w || c.y > view.h) continue
            marks[ph.id] = c
            val hi = ph.id in o.highlight; val col = if (hi) rgb(0, 150, 136) else rgb(170, 40, 90)
            val v = tip - c; val dir = if (v.len < 1e-6) Vec2(0.0, -1.0) else v.unit(); val n = dir.perp(); val far = c + dir * (22 * s)
            ops += Op.Shape(listOf(listOf(c + n * (3 * s), far - dir * (7 * s) + n * (3 * s), far - dir * (7 * s) + n * (7 * s), far, far - dir * (7 * s) - n * (7 * s), far - dir * (7 * s) - n * (3 * s), c - n * (3 * s))), col.withAlpha(210))
            ops += Op.Dot(c, 8.5 * s, col, rgb(255, 255, 255), 1.5 * s)
            ops += Op.Shape(listOf(rect(c.x - 4.4 * s, c.y - 2.6 * s, 8.8 * s, 6.2 * s, 1.2 * s)), rgb(255, 255, 255))
            ops += Op.Dot(c + Vec2(0.0, 0.5 * s), 1.9 * s, col)
            val t = c - dir * (16 * s)
            ops += Op.Text(t, ph.code, 8.5 * s, col, true, 0.5)
        }
        return RenderedView(Drawing(view.w.toDouble(), view.h.toDouble(), ops), view, scene, marks)
    }

    /** Tách cạnh thành đoạn thấy và đoạn khuất. */
    private fun segments(rz: Rasterizer, a: Vec3, b: Vec3): List<Triple<Vec2, Vec2, Boolean>> {
        val v = rz.view; val n = 24
        val out = ArrayList<Triple<Vec2, Vec2, Boolean>>()
        var start: Vec2? = null; var prev: Vec2? = null; var state = false
        for (i in 0 until n) {
            val p = v.px(a + (b - a) * (i.toDouble() / n)); val q = v.px(a + (b - a) * ((i + 1.0) / n))
            if (p == null || q == null) { if (start != null) out += Triple(start, prev!!, state); start = null; continue }
            val h = rz.hidden(a + (b - a) * ((i + 0.5) / n))
            if (start != null && h != state) { out += Triple(start, p, state); start = null }
            if (start == null) { start = p; state = h }
            prev = q
        }
        if (start != null) out += Triple(start, prev!!, state)
        return out
    }

    fun perspective(scene: Scene, w: Int, h: Int, yaw: Double = -140.0, pitch: Double = 28.0, zoom: Double = 1.0, target: Vec3 = scene.center): View =
        View.orbit(target, yaw, pitch, scene.radius / zoom / kotlin.math.sin(Math.toRadians(20.0)) * max(1.0, h.toDouble() / w) * 0.86, w, h)

    fun plan(scene: Scene, w: Int, h: Int, margin: Double, extra: List<Vec3> = emptyList()): View = View.orthoFit(scene.all + extra, -Vec3.UP, Vec3(0.0, 1.0, 0.0), w, h, margin)

    /** Mặt đứng nhìn vuông góc vào mặt được chọn, từ phía [from] nếu có (phía đã chụp ảnh). */
    fun elevation(f: SceneFace, w: Int, h: Int, margin: Double, from: Vec3? = null): View {
        val n = if (from != null && f.plane.signedDist(from) < 0) -f.plane.n else f.plane.n
        return View.orthoFit(f.outer, -n, f.plane.v, w, h, margin)
    }

    /** Khi vẽ mặt đứng: chỉ các mặt và cạnh nằm trên mặt phẳng đó. */
    fun onlyFace(scene: Scene, geo: Geo, faceId: String): Scene {
        val f = geo.face(faceId) ?: return scene
        val ids = (f.outer + f.openings.flatMap { it.loop }).toSet()
        return Scene(scene.points.filter { it.id in ids }, scene.edges.filter { it.edge.a in ids && it.edge.b in ids }, scene.faces.filter { it.id == faceId })
    }

    fun centerOf(scene: Scene, edgeIds: Set<String>): Vec3? = scene.edges.filter { it.id in edgeIds }.flatMap { listOf(it.a, it.b) }.takeIf { it.isNotEmpty() }?.centroid()
}
