package vn.vtp.measure3d.core

import org.junit.Assert.*
import org.junit.Test
import vn.vtp.measure3d.core.Fx.edge
import vn.vtp.measure3d.core.Fx.id
import vn.vtp.measure3d.core.Fx.put
import vn.vtp.measure3d.core.draw.*
import vn.vtp.measure3d.core.geom.*
import vn.vtp.measure3d.core.model.*
import vn.vtp.measure3d.core.photo.*
import vn.vtp.measure3d.core.sample.Sample
import kotlin.math.abs

class PhotoTest {
    /** Đoạn CB được đo từ trên xuống để chắc chắn hướng đo không ảnh hưởng hình vẽ. */
    private fun columnProject(): Pair<Editor, String> {
        val (e, _) = Fx.scenario(); val bc = e.edge("BC").id
        e.updateEdge(bc) { it.copy(role = DimRole.HEIGHT) }; e.addObject(ObjectType.COLUMN, listOf(bc)); return e to bc
    }
    private var n = 0
    private fun shoot(e: Editor, eye: Vec3, at: Vec3, rot: Int, mode: PhotoMode = PhotoMode.OBJECT, ids: List<String> = e.geo.objects.map { it.id }, probe: DepthProbe? = null): CaptureReport {
        val (cam, w, h) = Sample.camera(eye, at, rot, 1600, 1200)
        return PhotoDims.capture(e.project, "ph${n++}", e.nextPhotoCode(), 5, w, h, cam, mode, ids, null, "Ổn định", probe, { "d${n++}" })
    }

    @Test fun `duong dong cham dung chan va dinh cot o moi goc chup va moi chieu xoay may`() {
        val (e, bc) = columnProject()
        val eyes = mapOf("chính diện" to Vec3(1.0, 0.0, 1.5), "xiên trái" to Vec3(2.0, -2.5, 1.2), "xiên phải" to Vec3(3.0, 3.0, 1.8), "gần" to Vec3(3.2, 0.4, 1.5))
        for ((name, eye) in eyes) for (rot in listOf(0, 90, 180, 270)) {
            val ph = shoot(e, eye, Vec3(6.0, 0.2, 1.5), rot).photo
            assertEquals(if (rot % 180 == 0) 1600 to 1200 else 1200 to 1600, ph.width to ph.height)
            val d = ph.dims.single { it.edgeId == bc }
            if (!PhotoDims.drawable(d)) { assertTrue("$name $rot", d.a.state == EndState.OUTSIDE || d.b.state == EndState.OUTSIDE); continue }
            val pl = PhotoDims.place(e.project, ph).single()
            // Kiểm tra độc lập: dựng tia qua điểm ảnh rồi so với điểm 3D thật.
            val v = PhotoDims.view(ph.camera!!, ph.width, ph.height)
            for ((px, p) in listOf(pl.spec.a to Fx.B, pl.spec.b to Fx.C)) { val (o, r) = v.ray(px); assertTrue("$name $rot", ((p - o) cross r).len < 1e-6) }
            assertEquals("Cột C01 · Cao 3,00 m", pl.spec.text)
            assertTrue("đầu đo nằm trong ảnh", listOf(pl.spec.a, pl.spec.b).all { it.x in 0.0..ph.width.toDouble() && it.y in 0.0..ph.height.toDouble() })
            if (rot == 0 || rot == 90) Unit
        }
    }

    @Test fun `may cam doc va ngang cho anh dung chieu, dinh cot nam tren chan cot`() {
        val (e, _) = columnProject()
        for (rot in listOf(0, 90, 180, 270)) { val pl = PhotoDims.place(e.project, shoot(e, Vec3(0.5, 0.0, 1.5), Vec3(6.0, 0.0, 1.5), rot).photo).single(); assertTrue("$rot", pl.spec.b.y < pl.spec.a.y - 300); assertEquals(pl.spec.a.x, pl.spec.b.x, 2.0) }
    }

    @Test fun `anh luon dung thang theo trong luc du cam may kieu nao`() {
        for (rot in listOf(0, 90, 180, 270)) assertEquals(rot, SensorTransform.upright(Sample.camera(Vec3(0.0, 1.0, 1.5), Vec3(6.0, 0.0, 0.8), rot, 1600, 1200).first.pose))
        assertNull(SensorTransform.upright(Sample.camera(Vec3(0.0, 0.0, 1.5), Vec3(0.05, 0.0, 0.0), 0, 1600, 1200).first.pose))
    }

    @Test fun `tu the doc lap voi cong thuc thu cong`() {
        // Camera nhìn +X từ gốc, cao 1,5 m, không xoay ảnh: tính tay vị trí chân cột.
        val (cam, w, h) = Sample.camera(Vec3(0.0, 0.0, 1.5), Vec3(6.0, 0.0, 1.5), 0, 1600, 1200); val k = cam.intrinsics
        val q = PhotoDims.view(cam, w, h).px(Vec3(6.0, 1.0, 0.0))!!
        assertEquals(k.cx + k.fx * (-1.0 / 6.0), q.x, 1e-6); assertEquals(k.cy + k.fy * (1.5 / 6.0), q.y, 1e-6)
    }

    @Test fun `cot nghieng van do chieu cao theo phuong dung`() {
        val e = Fx.editor(); e.put(Vec3(0.0, 0.0, 0.0)); e.put(Vec3(0.4, 0.0, 3.0)); val id = e.geo.edges[0].id; e.updateEdge(id) { it.copy(role = DimRole.HEIGHT) }
        val m = e.geo.metrics(e.geo.edge(id)!!)!!; assertEquals(3.0, e.geo.value(e.geo.edge(id)!!)!!, EPS); assertTrue(m.length3d > 3.02)
        val d = Dim3.of(DimRole.HEIGHT, m.a, m.b); assertEquals(Vec3(0.0, 0.0, 3.0), d.lineB); assertEquals(m.b, d.b)
    }

    @Test fun `thieu mot dau do thi khong ve, thanh anh tham khao va huong dan`() {
        val (e, _) = columnProject()
        val r = shoot(e, Vec3(5.0, 0.0, 1.5), Vec3(6.0, 0.0, 2.6), 0)
        assertEquals(PhotoKind.REFERENCE, r.photo.kind); assertTrue(r.advice.any { "ngoài khung ảnh" in it }); assertTrue(PhotoDims.place(e.project, r.photo).isEmpty())
    }

    @Test fun `dau do bi che khuat khong duoc ve`() {
        val (e, _) = columnProject()
        val r = shoot(e, Vec3(1.0, 0.0, 1.5), Vec3(6.0, 0.0, 1.5), 90, probe = { q -> if (q.y > 800) 1.0 else 9.0 })
        assertEquals(EndState.OCCLUDED, r.photo.dims[0].a.state); assertEquals(EndState.VISIBLE, r.photo.dims[0].b.state); assertTrue(r.advice.any { "che khuất" in it })
        // Đứng sau tường đã đo: chân cột ở phía bên kia tường bị che.
        val e2 = Fx.editor(); listOf(Vec3(3.0, -2.0, 0.0), Vec3(3.0, -2.0, 3.0), Vec3(3.0, 2.0, 3.0), Vec3(3.0, 2.0, 0.0)).forEach { e2.put(it) }; e2.confirmFace(e2.proposeFace(e2.id("A")))
        e2.penUp(); e2.put(Vec3(6.0, 0.0, 0.0)); e2.put(Vec3(6.0, 0.0, 1.0)); val x = e2.geo.edges.last().id; e2.addObject(ObjectType.COLUMN, listOf(x))
        assertTrue(shoot(e2, Vec3(0.0, 0.0, 1.5), Vec3(6.0, 0.0, 0.5), 0).photo.dims.single().let { it.a.state == EndState.OCCLUDED && it.b.state == EndState.OCCLUDED })
    }

    @Test fun `mat bam luc chup van luu anh tham khao`() {
        val (e, _) = columnProject()
        val r = PhotoDims.capture(e.project, "x", "P01", 1, 100, 100, null, PhotoMode.OBJECT, emptyList(), null, "Mất bám", null, { "i" })
        assertEquals(PhotoKind.REFERENCE, r.photo.kind); assertTrue(r.photo.dims.isEmpty())
    }

    @Test fun `chup khong lam doi diem dang chon, sau do do tiep dung net cu`() {
        val (e, _) = columnProject(); val g = e.geo
        e.addPhoto(shoot(e, Vec3(1.0, 0.0, 1.5), Vec3(6.0, 0.0, 1.5), 90).photo); assertEquals(g, e.geo)
        e.put(Vec3(6.0, 7.0, 0.0)); assertTrue(e.geo.edges.last().has(e.id("E")))
    }

    @Test fun `luc chup va da cap nhat tach rieng, sua xong phai xac nhan moi ve lai`() {
        val (e, bc) = columnProject(); e.addPhoto(shoot(e, Vec3(1.0, 0.0, 1.5), Vec3(6.0, 0.0, 1.5), 90).photo); val pid = e.project.photos[0].id
        e.movePoint(e.id("C"), Placement(Vec3(6.0, 0.0, 3.1)), "Đo lại điểm"); val ph = e.project.photos[0]
        assertEquals("Cột C01 · Cao 3,00 m", PhotoDims.place(e.project, ph).single().spec.text)
        val s = PhotoDims.shown(e.project, ph, PhotoDims.Mode.UPDATED).single(); assertTrue(s.changed && s.needsConfirm); assertEquals(3.1, s.dim.valueM, 1e-9); assertTrue(s.movedPx > 5)
        assertTrue("chưa xác nhận thì chưa vẽ", PhotoDims.place(e.project, ph, PhotoDims.Mode.UPDATED).isEmpty())
        e.updatePhoto(pid) { p -> p.copy(dims = p.dims.map { it.copy(confirmedRev = e.geo.edge(bc)!!.rev) }) }
        assertEquals("Cột C01 · Cao 3,10 m (đã sửa)", PhotoDims.place(e.project, e.project.photos[0], PhotoDims.Mode.UPDATED).single().spec.text)
        assertEquals(3.0, e.project.photos[0].dims[0].valueM, 1e-9)
        e.deleteEdge(e.edge("AB").id); e.deleteFace(e.geo.faces[0].id); e.deleteEdge(bc); assertTrue(PhotoDims.shown(e.project, e.project.photos[0], PhotoDims.Mode.UPDATED).single().missing)
    }

    @Test fun `keo nhan khong doi hai dau do`() {
        val (e, _) = columnProject(); val ph = shoot(e, Vec3(1.0, 0.0, 1.5), Vec3(6.0, 0.0, 1.5), 90).photo; val a = PhotoDims.place(e.project, ph).single()
        val b = PhotoDims.place(e.project, ph.copy(dims = ph.dims.map { it.copy(labelShift = Vec2(0.2, -0.1)) })).single()
        assertEquals(a.spec.a, b.spec.a); assertEquals(a.spec.b, b.spec.b); assertTrue((a.center - b.center).len > 50)
    }

    @Test fun `gan them so do ve sau duoc ghi ro bo sung`() {
        val (e, _) = columnProject(); val ph = shoot(e, Vec3(-3.0, 2.0, 1.7), Vec3(6.0, 2.0, 1.5), 0).photo
        val d = PhotoDims.addLater(e.project, ph, e.edge("CD").id, "z")!!; assertTrue(d.addedLater); assertNull(PhotoDims.addLater(e.project, ph.copy(dims = ph.dims + d), e.edge("CD").id, "z2"))
        assertTrue(PhotoDims.place(e.project, ph.copy(dims = ph.dims + d)).any { "(bổ sung)" in it.spec.text })
        e.startFrame("Khu vực đo 2"); e.put(Vec3.ZERO); e.put(Vec3(1.0, 0.0, 0.0)); assertNull("khác hệ tọa độ thì không gắn", PhotoDims.addLater(e.project, ph, e.geo.edges.last().id, "q"))
    }

    @Test fun `nhan khong chong nhau tren anh toan canh`() {
        val s = Sample.build(AwtCodec, 0, longSide = 800); val ph = s.project.photos[0]; val pl = PhotoDims.place(s.project, ph)
        assertTrue(pl.size >= 3); for (i in pl.indices) for (j in i + 1 until pl.size) assertEquals("${pl[i].spec.text} × ${pl[j].spec.text}", 0.0, Poly.rectsOverlap(pl[i].label, pl[j].label), 1.0)
    }

    @Test fun `vung che xoa han diem anh goc`() {
        val r = Raster(100, 50).fill(rgb(200, 10, 10)); val m = Privacy.apply(r, listOf(Mask(0.2, 0.2, 0.5, 0.6)))
        for (y in 10 until 30) for (x in 20 until 50) assertEquals(Privacy.COVER, m[x, y]); assertEquals(rgb(200, 10, 10), m[60, 20]); assertEquals("ảnh gốc giữ nguyên", rgb(200, 10, 10), r[30, 20])
    }

    @Test fun `phep chieu phang di qua cac moc va phat hien anh khong khop`() {
        val src = listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(4.0, 3.0), Vec2(0.0, 3.0)); val dst = listOf(Vec2(100.0, 900.0), Vec2(1400.0, 800.0), Vec2(1300.0, 200.0), Vec2(180.0, 120.0)); val h = Homography.fit(src, dst)!!
        src.zip(dst).forEach { (a, b) -> assertTrue((h.apply(a)!! - b).len < 1e-6) }
        val s = Sample.build(AwtCodec, 0, longSide = 400).project; val f = s.geo.faces[0].id; val c = TextureBaker.candidates(s, f).first()
        assertEquals(0.0, TextureBaker.residual(s, f, c.photo, c.corners)!!, 1e-9)
        val off = TextureBaker.residual(s, f, c.photo, c.corners.map { it + Vec2(30.0, 0.0) })!!; assertEquals(30.0, off, 1e-9); assertFalse(TextureBaker.acceptable(off, c.photo))
    }

    @Test fun `anh nan phang giong hoa van that, khong lat trai phai, lo cua trong`() {
        val s = Sample.build(AwtCodec, 0, longSide = 1200); val p = s.project; val sc = Scene.build(p.geo); val f = p.geo.faces[0]
        val im = TextureBaker.bake(p, sc, f.id, f.textures, { AwtCodec.decode(s.photos.getValue(it)) })!!
        assertTrue("phủ ${im.coverage}", im.coverage > 0.9)
        // Mạch vữa ngang của tường gạch cách nhau 9 cm: so khớp độ sáng tại mạch và giữa viên gạch.
        val pl = sc.faces.first { it.id == f.id }.plane
        fun lum(y: Double, z: Double) = pl.to2d(Vec3(6.0, y, z)).let { im.colorAt(it.x, it.y) }.let { ((it shr 16) and 255) + ((it shr 8) and 255) + (it and 255) }
        val joint = (5..20).map { lum(3.3, it * 0.09 + 0.006) }.average(); val brick = (5..20).map { lum(3.3, it * 0.09 + 0.05) }.average(); assertTrue("mạch $joint, gạch $brick", joint > brick + 60)
        assertTrue("không tam giác nào trong ô cửa", sc.faces.first { it.id == f.id }.tris2.none { t -> pl.to3d((t[0] + t[1] + t[2]) * (1.0 / 3)).let { it.y in 1.0..1.9 && it.z < 2.1 } })
    }

    @Test fun `rasterizer an nut khuat va cat mat sau lung camera`() {
        val v = View.perspective(Vec3.ZERO, Vec3(1.0, 0.0, 0.0), 60.0, 100, 100); val r = Rasterizer(v, Raster(100, 100))
        fun wall(x: Double, c: Int) = PlaneFrame.of(Vec3(x, 0.0, 0.0), Vec3(-1.0, 0.0, 0.0)).let { pl -> Patch(listOf(arrayOf(Vec3(x, -9.0, -9.0), Vec3(x, 9.0, -9.0), Vec3(x, 0.0, 12.0))), listOf(Array(3) { Vec2(0.0, 0.0) }), pl.n, true) { _, _ -> c } }
        r.draw(listOf(wall(2.0, rgb(255, 0, 0)), wall(4.0, rgb(0, 255, 0))), false); assertEquals(rgb(255, 0, 0), r.image[50, 50]); assertTrue(r.hidden(Vec3(4.0, 0.0, 0.0))); assertFalse(r.hidden(Vec3(2.0, 0.0, 0.0))); assertFalse(r.hidden(Vec3(1.0, 0.0, 0.0)))
        val floor = Patch(listOf(arrayOf(Vec3(-50.0, -50.0, -1.0), Vec3(50.0, -50.0, -1.0), Vec3(0.0, 50.0, -1.0))), listOf(Array(3) { Vec2(0.0, 0.0) }), Vec3.UP, true) { _, _ -> rgb(0, 0, 255) }
        val q = Rasterizer(v, Raster(100, 100)); q.draw(listOf(floor), false); assertEquals(rgb(0, 0, 255), q.image[50, 95]); assertEquals(0, q.image[50, 5]); assertTrue(abs(v.px(Vec3(1.0, 0.0, 0.0))!!.x - 50) < 1e-9)
    }
}
