package vn.vtp.measure3d.core.export

import vn.vtp.measure3d.core.draw.DimStyle
import vn.vtp.measure3d.core.draw.Drawing
import vn.vtp.measure3d.core.draw.FaceImage
import vn.vtp.measure3d.core.draw.Font
import vn.vtp.measure3d.core.draw.ImageCodec
import vn.vtp.measure3d.core.draw.ModelRenderer
import vn.vtp.measure3d.core.draw.Op
import vn.vtp.measure3d.core.draw.Scene
import vn.vtp.measure3d.core.draw.View
import vn.vtp.measure3d.core.draw.ViewOptions
import vn.vtp.measure3d.core.draw.placed
import vn.vtp.measure3d.core.draw.rect
import vn.vtp.measure3d.core.draw.rgb
import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.geom.centroid
import vn.vtp.measure3d.core.model.FaceCheck
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.Photo
import vn.vtp.measure3d.core.model.Project
import vn.vtp.measure3d.core.model.SolidCheck
import vn.vtp.measure3d.core.model.Stats
import vn.vtp.measure3d.core.photo.PhotoDims
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ReportKind(val label: String) { FIELD("Hiện trường kèm kích thước"), SUMMARY("Tổng hợp kích thước") }

/** Ảnh đã che vùng riêng tư và nén lại, sẵn sàng nhúng. */
class PreparedPhoto(val jpeg: ByteArray, val w: Int, val h: Int)

object SharedDrawings {
    /** Nhãn mã đối tượng, dùng giống nhau trên ảnh và trên mô hình. */
    fun tags(p: Project, project: (Vec3) -> Vec2?, w: Double, h: Double, size: Double, only: Set<String>? = null): List<Op> {
        val out = ArrayList<Op>(); val used = ArrayList<DoubleArray>()
        for (o in p.geo.objects) {
            if (only != null && o.id !in only) continue
            val ids = (o.edgeIds.mapNotNull { p.geo.edge(it) }.flatMap { listOf(it.a, it.b) } + o.faceIds.mapNotNull { p.geo.face(it) }.flatMap { it.outer } + o.pointIds).distinct()
            val pts = ids.mapNotNull { p.geo.site(it) }; if (pts.isEmpty()) continue
            val c = project(pts.centroid()) ?: continue
            if (c.x < 0 || c.y < 0 || c.x > w || c.y > h) continue
            val bw = Font.bold.width(o.code, size) + size; val bh = size * 1.7
            var y = c.y; var r: DoubleArray
            do { r = doubleArrayOf(c.x - bw / 2, y - bh / 2, c.x + bw / 2, y + bh / 2); y += bh * 1.1 } while (used.any { r[0] < it[2] && it[0] < r[2] && r[1] < it[3] && it[1] < r[3] })
            used += r
            out += Op.Shape(listOf(rect(r[0], r[1], bw, bh, bh / 2)), rgb(170, 40, 90), rgb(255, 255, 255), size * 0.12)
            out += Op.Text(Vec2((r[0] + r[2]) / 2, (r[1] + r[3]) / 2), o.code, size, rgb(255, 255, 255), true, 0.5)
        }
        return out
    }

    fun photoSiteView(p: Project, ph: Photo, scale: Double = 1.0): View? = ph.camera?.let { c -> p.geo.frameMap[ph.frameId]?.toSite?.let { View.ofPhoto(c, it, ph.width, ph.height, scale) } }

    fun photoWithDims(p: Project, ph: Photo, im: PreparedPhoto, mode: PhotoDims.Mode, highlight: String? = null, dims: Boolean = true): Drawing {
        val ops = ArrayList<Op>(); ops += Op.Image(0.0, 0.0, ph.width.toDouble(), ph.height.toDouble(), im.jpeg, null)
        if (dims) ops += PhotoDims.overlay(p, ph, mode, highlight)
        if (ph.synthetic) ops += badge(ph.width.toDouble(), ph.height.toDouble())
        return Drawing(ph.width.toDouble(), ph.height.toDouble(), ops)
    }

    private fun badge(w: Double, h: Double): List<Op> { val s = max(w, h) * 0.014; val t = "ẢNH GIẢ LẬP"; return listOf(Op.Shape(listOf(rect(s, h - s * 3, Font.bold.width(t, s) + s * 1.4, s * 2, s * 0.4)), rgb(150, 30, 30, 220)), Op.Text(Vec2(s * 1.7, h - s * 2), t, s, rgb(255, 255, 255), true)) }

    /** Mô hình nhìn đúng từ vị trí camera lúc chụp. */
    fun sameView(p: Project, scene: Scene, ph: Photo, maxSide: Int, o: ViewOptions): Drawing? {
        val k = maxSide.toDouble() / max(ph.width, ph.height)
        return photoSiteView(p, ph, k)?.let { ModelRenderer.render(scene, it, o.copy(scale = maxSide / 700.0)).drawing }
    }

    /** Ảnh ghép so sánh hiện trường và mô hình cùng góc nhìn. */
    fun compare(p: Project, scene: Scene, ph: Photo, im: PreparedPhoto, mode: PhotoDims.Mode): Drawing? {
        val left = photoWithDims(p, ph, im, mode); val m = sameView(p, scene, ph, max(ph.width, ph.height), ViewOptions(markers = false)) ?: return null
        val gap = ph.width * 0.02; val head = max(ph.width, ph.height) * 0.05; val w = ph.width * 2 + gap
        val ops = listOf(Op.Shape(listOf(rect(0.0, 0.0, w, ph.height + head)), rgb(255, 255, 255)), Op.Text(Vec2(gap, head / 2), "${ph.code} · Ảnh hiện trường", head * 0.45, rgb(18, 28, 38), true), Op.Text(Vec2(ph.width + 2 * gap, head / 2), "Mô hình cùng góc nhìn", head * 0.45, rgb(18, 28, 38), true))
        return Drawing(w, ph.height + head, ops + left.ops.placed(1.0, 0.0, head) + listOf(Op.Clip(ph.width + gap, head, ph.width.toDouble(), ph.height.toDouble(), m.ops.placed(ph.width / m.w, ph.width + gap, head))))
    }

    /** Hình chiếu kỹ thuật của các đoạn ghi trên ảnh, nhìn vuông góc vào mặt chứa chúng, cùng phía với người chụp. */
    fun projection(p: Project, ph: Photo, w: Int, h: Int, scale: Double): Drawing? {
        val ids = ph.dims.filter(PhotoDims::drawable).map { it.edgeId }.filter { p.geo.edge(it) != null }.toSet(); if (ids.isEmpty()) return null
        val pts = ids.mapNotNull { p.geo.edge(it) }.flatMap { listOf(it.a, it.b) }.distinct().mapNotNull { p.geo.site(it) }; if (pts.isEmpty()) return null
        val fwd = photoSiteView(p, ph)?.forward?.let { Vec3(it.x, it.y, 0.0) }?.takeIf { it.len > 0.1 }?.unit() ?: Vec3(0.0, 1.0, 0.0)
        val n = pts.takeIf { it.size >= 3 }?.let(PlaneFrame::fit)?.n?.takeIf { abs(it.z) < 0.3 && abs(it dot fwd) > 0.35 }
        val dir = if (n == null) fwd else if (n dot fwd > 0) n else -n
        val scene = Scene.build(p.geo, p.unit)
        val keep = scene.faces.filter { f -> p.geo.face(f.id)!!.let { x -> p.geo.faceEdges(x).any { it.id in ids } } }
        val sub = Scene(scene.points.filter { q -> ids.any { p.geo.edge(it)!!.has(q.id) } }, scene.edges.filter { e -> e.id in ids || keep.any { f -> p.geo.faceEdges(p.geo.face(f.id)!!).any { it.id == e.id } } }, keep)
        val v = View.orthoFit(sub.edges.flatMap { listOf(it.a, it.b) }, dir, Vec3.UP, w, h, 46 * scale)
        val dimmed = ModelRenderer.render(Scene(sub.points, sub.edges.filter { it.id in ids }, emptyList()), v, ViewOptions(scale = scale, dimensioned = true, background = 0xFFFFFFFF.toInt())).drawing.ops.drop(1)
        return Drawing(w.toDouble(), h.toDouble(), ModelRenderer.render(sub, v, ViewOptions(scale = scale, labels = false, points = false, background = 0xFFFFFFFF.toInt())).drawing.ops + dimmed)
    }
}

class ReportBuilder(private val p: Project, private val kind: ReportKind, private val codec: ImageCodec, private val images: Map<String, FaceImage>, private val zone: ZoneId = ZoneId.systemDefault(), private val photo: (String) -> PreparedPhoto?) {
    private val ink = rgb(18, 28, 38); private val soft = rgb(92, 106, 118); private val accent = rgb(0, 92, 128); private val hair = rgb(208, 216, 222); private val pale = rgb(238, 243, 246)
    private val margin = 40.0; private val width = Pdf.A4W - 2 * margin; private val bottom = Pdf.A4H - 58
    private val g = p.geo; private val scene = Scene.build(g, p.unit, images = images)
    private val frames = g.frameMap
    private val placedPhotos = p.photos.mapNotNull { ph -> frames[ph.frameId]?.toSite?.takeIf { ph.camera != null }?.let { ph to it } }
    private lateinit var pdf: Pdf; private lateinit var page: Pdf.Page; private var y = 0.0
    private var refs: Map<String, Int> = emptyMap(); private val found = HashMap<String, Int>()
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private fun time(ms: Long) = fmt.format(Instant.ofEpochMilli(ms).atZone(zone))

    /** Dựng hai lượt: lượt đầu để biết ảnh nằm ở trang nào, lượt sau ghi số trang vào bảng. */
    fun build(): Pdf {
        compose(); refs = found.toMap(); compose()
        pdf.pages.forEachIndexed { i, pg -> footer(pg, i + 1, pdf.pages.size) }
        return pdf
    }

    private fun compose() {
        pdf = Pdf(codec, "Báo cáo khảo sát: ${p.name}"); found.clear()
        cover(); if (scene.points.isNotEmpty()) plan(); tables()
        if (kind == ReportKind.FIELD) photos()
        elevations(); warnings()
    }

    private fun newPage(mark: String? = null) {
        page = pdf.page(bookmark = mark); y = margin
        if (p.synthetic) { page.ops += Op.Shape(listOf(rect(0.0, 0.0, Pdf.A4W, 17.0)), rgb(150, 30, 30)); text(SYNTHETIC_TAG, Pdf.A4W / 2, 8.5, 7.5, rgb(255, 255, 255), true, 0.5) }
    }
    private fun text(s: String, x: Double, yy: Double, size: Double, c: Int = ink, bold: Boolean = false, align: Double = 0.0) { page.ops += Op.Text(Vec2(x, yy), s, size, c, bold, align) }
    private fun para(s: String, size: Double = 9.0, c: Int = ink, bold: Boolean = false, x: Double = margin, w: Double = width) { for (l in Font.wrap(s, size, w, bold)) { need(size * 1.5); text(l, x, y + size * 0.7, size, c, bold); y += size * 1.5 } }
    private fun need(h: Double) { if (y + h > bottom) newPage() }
    private fun heading(s: String, room: Double = 60.0) { need(room); if (y > margin + 1) y += 10; text(s, margin, y + 7, 13.0, accent, true); y += 18; page.ops += Op.Line(Vec2(margin, y), Vec2(margin + width, y), hair, 0.8); y += 8 }
    private fun framed(d: Drawing, x: Double, yy: Double, w: Double, h: Double) {
        val k = min(w / d.w, h / d.h); val dx = x + (w - d.w * k) / 2; val dy = yy + (h - d.h * k) / 2
        page.ops += Op.Clip(dx, dy, d.w * k, d.h * k, d.ops.placed(k, dx, dy))
        page.ops += Op.Shape(listOf(rect(dx, dy, d.w * k, d.h * k)), null, hair, 0.7)
    }
    private fun footer(pg: Pdf.Page, i: Int, n: Int) {
        page = pg; pg.ops += Op.Line(Vec2(margin, Pdf.A4H - 46), Vec2(margin + width, Pdf.A4H - 46), hair, 0.6)
        text(DISCLAIMER, margin, Pdf.A4H - 36, 7.2, soft); text("Trang $i/$n", margin + width, Pdf.A4H - 36, 8.0, ink, true, 1.0)
        text("${p.name} · VTP Measure 3D", margin, Pdf.A4H - 25, 7.2, soft)
    }

    private fun model(w: Double, h: Double, o: ViewOptions = ViewOptions()) = 2.6.let { k ->
        val wi = (w * k).toInt(); val hi = (h * k).toInt()
        ModelRenderer.render(scene, ModelRenderer.perspective(scene, wi, hi, *bestAngle()), o.copy(scale = k * 0.8), placedPhotos)
    }
    private fun ModelRenderer.perspective(s: Scene, w: Int, h: Int, vararg a: Double) = perspective(s, w, h, a[0], a[1])

    /** Nhìn từ phía các ảnh đã chụp để phối cảnh cùng chiều với hiện trường. */
    private fun bestAngle(): DoubleArray {
        val c = scene.center
        val d = placedPhotos.map { (ph, t) -> (t * ph.camera!!.pose).t - c }.fold(Vec3.ZERO) { a, v -> a + Vec3(v.x, v.y, 0.0).unit() }
        return if (d.len < 0.3) doubleArrayOf(-140.0, 28.0) else doubleArrayOf(Math.toDegrees(kotlin.math.atan2(d.y, d.x)) + 28, 26.0)
    }

    private fun cover() {
        newPage("Tổng quan"); y += 8
        text("BÁO CÁO KHẢO SÁT · ${kind.label.uppercase()}", margin, y + 4, 9.0, accent, true); y += 18
        for (l in Font.wrap(p.name, 22.0, width, true)) { text(l, margin, y + 11, 22.0, ink, true); y += 28 }
        y += 2
        val info = listOf("Ngày đo" to p.surveyDate.ifBlank { time(p.createdAt).take(10) }, "Người đo" to p.surveyor.ifBlank { "Chưa nhập" }, "Thiết bị" to p.device.ifBlank { "Chưa ghi nhận" }, "Chế độ đo" to p.measureMode.ifBlank { "Chưa ghi nhận" },
            "Phiên bản số liệu" to g.rev.toString(), "Đơn vị" to p.unit.label, "Đối tượng" to g.objects.size.toString(), "Đoạn đo / mặt" to "${g.edges.size} / ${g.faces.size}")
        for ((i, kv) in info.withIndex()) { val x = margin + (i % 4) * width / 4; val yy = y + (i / 4) * 27; text(kv.first, x, yy + 4, 7.2, soft); text(Font.wrap(kv.second, 9.0, width / 4 - 8, true).first(), x, yy + 15, 9.0, ink, true) }
        y += 62
        val cover = (p.photo(p.coverPhotoId) ?: p.photos.firstOrNull { it.mode.name == "OVERVIEW" })?.takeIf { kind == ReportKind.FIELD }
        val im = cover?.let { photo(it.id) }
        if (cover != null && im != null) {
            val land = cover.width >= cover.height
            val w = (width - 10) / 2; val h = if (land) w * cover.height / cover.width else w * 1.25
            val sv = SharedDrawings.photoSiteView(p, cover)
            val ph = SharedDrawings.photoWithDims(p, cover, im, PhotoDims.Mode.AT_CAPTURE, dims = false)
            val tag = max(ph.w, ph.h) * 0.026
            framed(Drawing(ph.w, ph.h, ph.ops + if (sv != null) SharedDrawings.tags(p, sv::px, ph.w, ph.h, tag) else emptyList()), margin, y, w, h)
            val md = SharedDrawings.sameView(p, scene, cover, 1100, ViewOptions(labels = false, points = false, markers = false))
            if (md != null) { val v2 = SharedDrawings.photoSiteView(p, cover, 1100.0 / max(cover.width, cover.height))!!; framed(Drawing(md.w, md.h, md.ops + SharedDrawings.tags(p, v2::px, md.w, md.h, max(md.w, md.h) * 0.026)), margin + w + 10, y, w, h) }
            y += h + 10
            text("${cover.code} · Ảnh toàn cảnh", margin, y, 8.0, ink, true); text("Mô hình 3D cùng góc nhìn, cùng mã đối tượng", margin + w + 10, y, 8.0, ink, true); y += 16
        }
        val h = min(bottom - y - 118, 300.0)
        if (scene.points.isEmpty()) { para("Chưa có hình học đã căn chỉnh để dựng mô hình."); return }
        val r = model(width, h); framed(r.drawing, margin, y, width, h); y += h + 10
        text("Phối cảnh 3D. Không theo tỷ lệ. Nét cam: cần kiểm tra. Biểu tượng tím: vị trí và hướng chụp.", margin, y, 8.0, soft); y += 16
        legend()
    }

    private fun legend() {
        val objs = g.objects.take(12); if (objs.isEmpty()) return
        val cw = width / 3
        for ((i, o) in objs.withIndex()) {
            val x = margin + (i % 3) * cw; val yy = y + (i / 3) * 24; if (yy + 22 > bottom) break
            text(o.title + if (o.name.isNotBlank()) " · ${o.name}" else "", x, yy + 5, 8.5, ink, true)
            val v = o.edgeIds.mapNotNull { g.edge(it) }.mapNotNull { e -> g.value(e)?.let { "${e.role.short} ${Fmt.length(it, p.unit, g.precise(e))}" } }.joinToString(", ").ifEmpty { o.faceIds.mapNotNull { f -> g.face(f)?.let { FaceCheck.check(g, it)?.net }?.let(Fmt::area) }.joinToString(", ") }
            text(Font.wrap(v, 7.8, cw - 8).first(), x, yy + 16, 7.8, soft)
        }
    }

    private fun plan() {
        newPage("Mặt bằng"); heading("Mặt bằng")
        val h = 470.0; val k = 2.4
        val v = ModelRenderer.plan(scene, (width * k).toInt(), (h * k).toInt(), 34 * k, placedPhotos.map { (ph, t) -> (t * ph.camera!!.pose).t })
        val d = ModelRenderer.render(scene, v, ViewOptions(scale = k * 0.9, photosOnFaces = false), placedPhotos)
        framed(d.drawing, margin, y, width, h); y += h + 10
        val x0 = margin + 8; val yy = y + 16
        page.ops += Op.Line(Vec2(x0, yy), Vec2(x0 + 26, yy), rgb(190, 40, 40), 1.4); text("X", x0 + 30, yy, 8.0, rgb(190, 40, 40), true)
        page.ops += Op.Line(Vec2(x0, yy), Vec2(x0, yy - 20), rgb(30, 130, 60), 1.4); text("Y", x0 - 3, yy - 26, 8.0, rgb(30, 130, 60), true)
        val o = g.point(g.originPoint ?: "")?.code; val ax = g.xAxisEdge?.let { g.edge(it) }?.let { g.code(it) }
        para("Nhìn từ trên xuống. Không theo tỷ lệ. Gốc tọa độ: ${o?.let { "điểm $it" } ?: "gốc phiên đo đầu"}. Hướng X: ${ax?.let { "theo cạnh $it" } ?: "theo phiên đo đầu"}. Z hướng lên theo trọng lực.", 8.0, soft, x = margin + 62, w = width - 62)
        g.frames.filter { f -> f.toSite == null && g.points.any { it.frameId == f.id } }.forEach { para("${it.name}: chưa căn chỉnh nên không vẽ trên mặt bằng này.", 8.0, rgb(196, 68, 0), true, margin + 62, width - 62) }
    }

    private class Col(val title: String, val w: Double, val right: Boolean = false)

    /** Bảng tự ngắt trang và lặp lại tiêu đề. */
    private fun table(cols: List<Col>, rows: List<List<String>>, link: (Int, Int) -> Int? = { _, _ -> null }, linkCol: Int = -1) {
        val fs = 7.6; val tot = cols.sumOf { it.w }; val ws = cols.map { it.w / tot * width }
        fun head() {
            val lines = cols.mapIndexed { i, c -> Font.wrap(c.title, fs, ws[i] - 6, true) }; val h = lines.maxOf { it.size } * fs * 1.3 + 7
            need(h + 20); page.ops += Op.Shape(listOf(rect(margin, y, width, h)), accent)
            var x = margin; for ((i, l) in lines.withIndex()) { l.forEachIndexed { k, t -> text(t, if (cols[i].right) x + ws[i] - 3 else x + 3, y + 8 + k * fs * 1.3, fs, rgb(255, 255, 255), true, if (cols[i].right) 1.0 else 0.0) }; x += ws[i] }
            y += h
        }
        head()
        for ((ri, r) in rows.withIndex()) {
            val lines = r.mapIndexed { i, c -> Font.wrap(c, fs, ws[i] - 6) }; val h = lines.maxOf { it.size } * fs * 1.35 + 6
            if (y + h > bottom) { newPage(); head() }
            if (ri % 2 == 1) page.ops += Op.Shape(listOf(rect(margin, y, width, h)), pale)
            var x = margin
            for ((i, l) in lines.withIndex()) {
                l.forEachIndexed { k, t ->
                    val target = if (i == linkCol) link(ri, k) else null
                    if (target != null) page.links += Pdf.Link(x, y + 3 + k * fs * 1.35, ws[i], fs * 1.35, target)
                    text(t, if (cols[i].right) x + ws[i] - 3 else x + 3, y + 8 + k * fs * 1.35, fs, if (target != null) accent else ink, i == 0 || target != null, if (cols[i].right) 1.0 else 0.0)
                }
                x += ws[i]
            }
            y += h; page.ops += Op.Line(Vec2(margin, y), Vec2(margin + width, y), hair, 0.4)
        }
        y += 8
    }

    private fun len(v: Double?, precise: Boolean = false) = v?.let { Fmt.length(it, p.unit, precise).substringBeforeLast(' ') } ?: "–"

    private fun tables() {
        newPage("Bảng kích thước"); heading("Bảng kích thước theo khu vực")
        para("Đơn vị chiều dài: ${p.unit.label}. Số đo AR hiển thị tới 1 cm. Cột “Ảnh, trang” dẫn tới ảnh hiện trường tương ứng.", 8.0, soft); y += 4
        if (g.edges.isEmpty()) para("Chưa có đoạn đo nào.")
        for ((z, es) in g.edges.groupBy { it.zoneId }) {
            need(70.0); para(Tables.zoneName(p, z), 10.0, ink, true); y += 2
            val ph = es.map { e -> Tables.photosOf(p, e.id) }
            table(listOf(Col("Mã", 34.0), Col("Đối tượng", 62.0), Col("Loại", 66.0), Col("Giá trị", 42.0, true), Col("Dài 3D", 42.0, true), Col("Ngang", 42.0, true), Col("Chênh cao", 44.0, true), Col("Đối chứng", 46.0, true), Col("Nguồn", 74.0), Col("Trạng thái", 66.0), Col("Ảnh, trang", 56.0)),
                es.map { e ->
                    val m = g.metrics(e); val pr = g.precise(e); val phs = Tables.photosOf(p, e.id)
                    listOf(g.code(e), g.objectOfEdge(e.id)?.title.orEmpty(), e.role.label, len(m?.let { e.role.value(it) }, pr), len(m?.length3d, pr), len(m?.horizontal, pr), len(m?.dz, pr), len(e.reference?.valueM, true).takeIf { e.reference != null } ?: "–", g.edgeSource(e), g.edgeStatus(e).label,
                        phs.joinToString("\n") { x -> x.code + (refs[x.id]?.let { ", tr. ${it + 1}" } ?: "") }.ifEmpty { "–" })
                }, { i, k -> ph[i].getOrNull(k)?.let { refs[it.id] } }, 10)
        }
        para("Tổng chiều dài các cạnh duy nhất: ${Fmt.length(Stats.uniqueEdgeTotal(g), p.unit)}. Mỗi cạnh dùng chung chỉ tính một lần.", 8.5)
        for (c in g.chains.filter { it.points.size > 2 }) Stats.chain(g, c)?.let { m -> para("Tuyến ${c.points.joinToString("–") { g.point(it)!!.code }}: dài ${Fmt.length(m.total, p.unit)}, khoảng cách thẳng đầu–cuối ${Fmt.length(m.straight, p.unit)}.", 8.5) }
        if (g.faces.isNotEmpty()) {
            heading("Diện tích mặt", 90.0)
            table(listOf(Col("Mã", 30.0), Col("Khu vực", 90.0), Col("Các đỉnh", 70.0), Col("Chu vi", 45.0, true), Col("Gộp (m²)", 50.0, true), Col("Ô mở (m²)", 50.0, true), Col("Còn lại (m²)", 55.0, true), Col("Lưu ý", 130.0)), g.faces.map { f ->
                val r = FaceCheck.check(g, f)
                listOf(f.code, Tables.zoneName(p, f.zoneId), f.outer.joinToString("–") { g.point(it)!!.code }, len(r?.perimeter), r?.let { Fmt.number(it.gross, 2) } ?: "–", r?.let { Fmt.number(it.openingArea, 2) } ?: "–", r?.net?.let { Fmt.number(it, 2) } ?: "–", r?.issues?.joinToString(". ") { it.text }?.ifEmpty { "–" } ?: "Chưa căn chỉnh")
            })
        }
        for (s in g.solids) SolidCheck.check(g, s.faceIds.mapNotNull { g.face(it) }).let { r -> para("Khối ${s.code}: " + (r.volume?.let { "thể tích ${Fmt.volume(it)}, tính từ khối khép kín." } ?: "không kín. ${r.issues.joinToString(". ")}"), 8.5) }
    }

    private fun photos() {
        for ((i, ph) in p.photos.withIndex()) {
            val im = photo(ph.id) ?: continue
            newPage(if (i == 0) "Ảnh hiện trường" else null); found[ph.id] = pdf.pages.lastIndex
            heading("${ph.code} · ${ph.kind.label}" + if (ph.objectIds.isNotEmpty()) " · " + ph.objectIds.mapNotNull { g.obj(it)?.code }.joinToString(", ") else "")
            val d = SharedDrawings.photoWithDims(p, ph, im, PhotoDims.Mode.AT_CAPTURE); val land = ph.width >= ph.height
            val sideW: Double; val sideH: Double; val sx: Double; val sy1: Double; val sx2: Double; val sy2: Double; val after: Double
            if (land) { val h = min(width * ph.height / ph.width, 330.0); framed(d, margin, y, width, h); sideW = (width - 10) / 2; sideH = 170.0; sx = margin; sy1 = y + h + 20; sx2 = margin + sideW + 10; sy2 = sy1; after = sy1 + sideH + 8 }
            else { val w = width * 0.58; val h = min(w * ph.height / ph.width, 430.0); framed(d, margin, y, w, h); sideW = width - w - 10; sideH = (h - 28) / 2; sx = margin + w + 10; sy1 = y + 12; sx2 = sx; sy2 = sy1 + sideH + 16; after = y + h + 8 }
            text("Hình chiếu kỹ thuật. Không theo tỷ lệ", sx, sy1 - 7, 7.4, soft); text("Vị trí và hướng chụp trên mặt bằng", sx2, sy2 - 7, 7.4, soft)
            val k = 2.6
            SharedDrawings.projection(p, ph, (sideW * k).toInt(), (sideH * k).toInt(), k * 0.85)?.let { framed(it, sx, sy1, sideW, sideH) } ?: run { page.ops += Op.Shape(listOf(rect(sx, sy1, sideW, sideH)), pale); text("Không có đoạn đo đủ điều kiện vẽ", sx + sideW / 2, sy1 + sideH / 2, 8.0, soft, false, 0.5) }
            val me = placedPhotos.firstOrNull { it.first.id == ph.id }
            if (me != null && scene.points.isNotEmpty()) {
                val v = ModelRenderer.plan(scene, (sideW * k).toInt(), (sideH * k).toInt(), 26 * k, listOf((me.second * ph.camera!!.pose).t))
                framed(ModelRenderer.render(scene, v, ViewOptions(scale = k * 0.8, labels = false, photosOnFaces = false, highlight = setOf(ph.id)), listOf(me)).drawing, sx2, sy2, sideW, sideH)
            } else { page.ops += Op.Shape(listOf(rect(sx2, sy2, sideW, sideH)), pale); text("Ảnh chưa định vị được", sx2 + sideW / 2, sy2 + sideH / 2, 8.0, soft, false, 0.5) }
            y = after + 4
            para("Chụp lúc ${time(ph.takenAt)}. Khu vực: ${Tables.zoneName(p, ph.zoneId)}. Tình trạng bám vị trí: ${ph.tracking.ifBlank { "không ghi nhận" }}. Số liệu trên ảnh là số tại lúc chụp.", 8.0, soft); if (ph.note.isNotBlank()) para("Ghi chú: ${ph.note}", 8.5)
            y += 4
            if (ph.dims.isNotEmpty()) {
                val now = PhotoDims.shown(p, ph, PhotoDims.Mode.UPDATED)
                table(listOf(Col("Mã ảnh", 34.0), Col("Mã đối tượng", 62.0), Col("Đoạn", 34.0), Col("Loại", 80.0), Col("Số đo", 44.0, true), Col("Đơn vị", 34.0), Col("Nguồn", 90.0), Col("Kiểm tra", 70.0), Col("Hiện nay", 78.0)), ph.dims.mapIndexed { j, x ->
                    listOf(ph.code, x.objectTitle.ifEmpty { "–" }, x.edgeCode, x.role.label, len(x.valueM, x.precise), p.unit.label, x.source + if (x.addedLater) " (bổ sung)" else "", if (PhotoDims.drawable(x)) x.status else "Không vẽ: " + listOf(x.a, x.b).first { !(it.state.name == "VISIBLE" || it.state.name == "UNCHECKED") }.let { "${it.code} ${it.state.label.lowercase()}" },
                        now[j].let { n -> if (n.missing) "Đoạn đã xóa" else if (n.changed) "Đã sửa: ${len(n.dim.valueM, n.dim.precise)}" else "Không đổi" })
                })
            }
        }
    }

    private fun elevations() {
        val fs = scene.faces.filter { it.valid && abs(it.plane.n.z) < 0.95 }; if (fs.isEmpty()) return
        newPage("Mặt đứng"); heading("Mặt đứng các tường và mặt đã đo")
        val eyes = placedPhotos.map { (ph, t) -> ph to (t * ph.camera!!.pose).t }
        for (f in fs) {
            val h = 290.0; need(h + 46)
            val face = g.face(f.id)!!; val r = FaceCheck.check(g, face)!!
            text("Mặt ${f.code}" + (g.objectOfFace(f.id)?.let { " · ${it.title}" } ?: ""), margin, y + 6, 10.0, ink, true)
            text("Gộp ${Fmt.area(r.gross)} · Ô mở ${Fmt.area(r.openingArea)} · Còn lại ${r.net?.let(Fmt::area) ?: "chưa xác định"}", margin + width, y + 6, 8.5, ink, false, 1.0); y += 16
            // Nhìn từ phía đã chụp mặt này: ưu tiên ảnh đang phủ lên mặt, rồi tới ảnh có cùng đối tượng.
            val obj = g.objectOfFace(f.id)?.id
            val from = (eyes.firstOrNull { (ph, _) -> face.textures.any { it.photoId == ph.id } } ?: eyes.firstOrNull { (ph, _) -> obj != null && obj in ph.objectIds } ?: eyes.minByOrNull { it.second.dist(f.outer.centroid()) })?.second
            val k = 2.4; val sub = ModelRenderer.onlyFace(scene, g, f.id)
            val v = ModelRenderer.elevation(f, (width * k).toInt(), (h * k).toInt(), 58 * k, from)
            framed(ModelRenderer.render(sub, v, ViewOptions(scale = k, dimensioned = true, background = 0xFFFFFFFF.toInt())).drawing, margin, y, width, h); y += h + 8
            text(if (f.image != null) "Ảnh thật đã nắn theo mặt phẳng, phủ ${Fmt.number(f.image.coverage * 100, 0)} %. Vùng xám: chưa có ảnh. Không theo tỷ lệ." else "Không theo tỷ lệ.", margin, y, 7.6, soft); y += 14
        }
    }

    private fun warnings() {
        newPage("Cảnh báo"); heading("Danh sách cần kiểm tra")
        val w = Stats.warnings(p)
        if (w.isEmpty()) para("Không có cảnh báo tự động. Điều này không thay cho đo đối chứng.") else w.forEachIndexed { i, s -> para("${i + 1}. $s", 9.0) }
        y += 6; heading("Cách đọc số liệu")
        listOf("“Đo AR”: điểm lấy từ bề mặt thật do camera nhận ra. “Chiếu theo ràng buộc”: điểm đưa về phương đứng, phương ngang hoặc mặt phẳng do người đo chọn. “Nhập tay”: người đo gõ số.",
            "“Chưa đối chứng”: chưa so với thước hoặc máy laser. Báo cáo không ghi sai số ± vì chưa có dữ liệu kiểm chứng cho thiết bị và điều kiện đo này.",
            "Chiều cao là chênh cao theo trọng lực. Chiều dài 3D là khoảng cách thẳng giữa hai điểm. Chiều rộng thông thủy đo giữa hai mép trong, khác với rộng phủ bì.",
            if (listOfNotNull(p.acceptance.lengthM, p.acceptance.heightM, p.acceptance.clearM, p.acceptance.areaM2).isEmpty()) "Người đo chưa đặt ngưỡng nghiệm thu, nên báo cáo không kết luận đạt hay không đạt." else "Cảnh báo vượt mức dựa trên ngưỡng do người đo tự đặt.").forEach { para("• $it", 8.5); y += 2 }
    }
}
