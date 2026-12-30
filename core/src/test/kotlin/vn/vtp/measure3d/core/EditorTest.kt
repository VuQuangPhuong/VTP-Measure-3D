package vn.vtp.measure3d.core

import org.junit.Assert.*
import org.junit.Test
import vn.vtp.measure3d.core.Fx.edge
import vn.vtp.measure3d.core.Fx.hasEdge
import vn.vtp.measure3d.core.Fx.id
import vn.vtp.measure3d.core.Fx.put
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.*
import kotlin.math.sqrt

class EditorTest {
    private inline fun fails(part: String, f: () -> Unit) = try { f(); fail("Phải báo lỗi: $part") } catch (e: EditException) { assertTrue(e.message, part in e.message!!) }

    @Test fun `kich ban xuyen suot tu dau ngo toi nhanh BH`() {
        val (e, faceId) = Fx.scenario()
        val face = e.geo.face(faceId)!!
        assertEquals(listOf("B", "C", "D", "E"), face.outer.map { e.geo.point(it)!!.code })
        assertFalse("Mặt không chứa A", e.id("A") in face.outer)
        assertTrue(e.hasEdge("AB")); assertTrue("cạnh khép EB", e.hasEdge("EB")); assertTrue(e.edge("EB").derived)
        val r = FaceCheck.check(e.geo, face)!!
        assertEquals(12.0, r.gross, EPS); assertEquals(14.0, r.perimeter, EPS)
        assertEquals(6.0, e.geo.metrics(e.edge("AB"))!!.length3d, EPS)

        e.addOpeningBySize(faceId, 1.0, 0.0, 0.9, 2.1, "Cửa đi")
        assertEquals(10.11, FaceCheck.check(e.geo, e.geo.face(faceId)!!)!!.net!!, 1e-9)

        val before = e.geo.edges.size
        e.penUp()
        // Mã nối tiếp sau bốn đỉnh ô cửa (F, G, H, I).
        e.put(Vec3(6.0, 8.0, 0.0)); e.put(Vec3(6.0, 8.0, 3.0))
        assertEquals("chỉ thêm một cạnh", before + 1, e.geo.edges.size)
        val fg = e.geo.edges.last(); val f = e.geo.point(fg.a)!!
        for (old in listOf("A", "B", "E")) assertNull(e.geo.edgeBetween(f.id, e.id(old)))

        e.continueFrom(e.id("B")); e.put(Vec3(9.0, 0.0, 0.0))
        assertEquals(3.0, e.geo.metrics(e.geo.edges.last())!!.length3d, EPS)
        assertTrue(e.geo.edges.last().has(e.id("B")))
        assertEquals("cột và tường cũ còn nguyên", 10.11, FaceCheck.check(e.geo, e.geo.face(faceId)!!)!!.net!!, 1e-9)
    }

    @Test fun `ngat net roi FG khong noi voi nhom cu`() {
        val e = Fx.editor()
        listOf(Fx.A, Fx.B).forEach { e.put(it) }
        e.penUp(); e.put(Vec3(10.0, 0.0, 0.0)); e.put(Vec3(10.0, 0.0, 3.0))
        assertEquals(listOf("AB", "CD"), e.geo.edges.map { e.geo.code(it) })
        assertEquals(2, e.geo.chains.size)
    }

    @Test fun `chon lai diem cuoi thi do tiep cung chuoi, chon diem giua thi re nhanh`() {
        val e = Fx.editor()
        listOf(Fx.A, Fx.B, Fx.C).forEach { e.put(it) }
        e.penUp(); e.continueFrom(e.id("C")); e.put(Fx.D)
        assertEquals(1, e.geo.chains.size); assertEquals(4, e.geo.chains[0].points.size)
        e.continueFrom(e.id("B")); e.put(Vec3(9.0, 0.0, 0.0))
        assertEquals(2, e.geo.chains.size); assertEquals(listOf("B", "E"), e.geo.chains[1].points.map { e.geo.point(it)!!.code })
    }

    @Test fun `khep mat qua nhanh di theo canh da do`() {
        val e = Fx.editor()
        listOf(Fx.B, Fx.C, Fx.D).forEach { e.put(it) }
        e.continueFrom(e.id("A")); e.put(Fx.E)
        val p = e.proposeFace(e.id("C"))
        assertEquals(listOf("C", "B", "A", "D"), p.loop.map { e.geo.point(it)!!.code })
        assertTrue(p.report.valid); assertEquals(12.0, p.report.gross, EPS)
        e.confirmFace(p); fails("đã có") { e.confirmFace(p) }
    }

    @Test fun `canh dung chung chi tinh mot lan`() {
        val (e, _) = Fx.scenario()
        // Tường thứ hai dùng chung cạnh DE.
        e.continueFrom(e.id("D")); e.put(Vec3(2.0, 4.0, 3.0)); e.put(Vec3(2.0, 4.0, 0.0)); e.placeExisting(e.id("E"))
        e.confirmFace(e.proposal(listOf("D", "F", "G", "E").map { e.id(it) }))
        val de = e.edge("DE")
        assertEquals(2, e.geo.faces.count { f -> e.geo.faceEdges(f).any { it.id == de.id } })
        assertEquals(1, e.geo.edges.count { it.joins(e.id("D"), e.id("E")) })
        assertEquals(6.0 + 14.0 + 4 + 3 + 4, Stats.uniqueEdgeTotal(e.geo), EPS)
    }

    @Test fun `sua dinh dung chung cap nhat dong bo va co the hoan tac`() {
        val (e, fid) = Fx.scenario()
        val im = e.impact(e.id("C"))
        assertEquals(setOf("BC", "CD"), im.edges.map { e.geo.code(it) }.toSet()); assertEquals(1, im.faces.size); assertTrue(im.shared)
        e.movePoint(e.id("C"), Placement(Vec3(6.0, 0.0, 3.5)), "Đo lại điểm")
        assertEquals(3.5, e.geo.metrics(e.edge("BC"))!!.height, EPS); assertEquals(sqrt(16.25), e.geo.metrics(e.edge("CD"))!!.length3d, EPS)
        assertEquals(13.0, FaceCheck.check(e.geo, e.geo.face(fid)!!)!!.gross, EPS)
        assertEquals(2, e.geo.point(e.id("C"))!!.rev)
        e.undo(); assertEquals(12.0, FaceCheck.check(e.geo, e.geo.face(fid)!!)!!.gross, EPS)
        e.redo(); assertEquals(13.0, FaceCheck.check(e.geo, e.geo.face(fid)!!)!!.gross, EPS)
    }

    @Test fun `hoan tac tung buoc ve trang thai rong va lam lai day du`() {
        val (e, _) = Fx.scenario()
        val full = e.geo
        var n = 0; while (e.undo() != null) n++
        assertEquals(6, n); assertTrue(e.geo.points.isEmpty() && e.geo.edges.isEmpty() && e.geo.faces.isEmpty())
        while (e.redo() != null) Unit
        assertEquals(full.copy(rev = 0), e.geo.copy(rev = 0)); assertTrue(e.geo.rev > full.rev)
        e.undo(); e.put(Vec3(1.0, 1.0, 1.0)); assertFalse("nhánh mới xóa Làm lại", e.canRedo)
    }

    @Test fun `hoan tac khong xoa anh va khong dung lai ma da co trong anh`() {
        val e = Fx.editor()
        listOf(Fx.A, Fx.B).forEach { e.put(it) }
        e.addPhoto(Photo("ph", e.nextPhotoCode(), e.geo.activeFrame, 0, 10, 10, null, PhotoMode.OBJECT, PhotoKind.REFERENCE, snapshot = e.geo.points.map { SnapPoint(it.id, it.code, it.pos, it.rev) }))
        val active = e.geo.activePoint
        assertEquals(e.id("B"), active)
        e.undo()
        assertEquals(1, e.project.photos.size); e.put(Fx.C)
        assertEquals("C", e.geo.points.last().code)
        e.deletePhoto("ph"); assertTrue(e.project.photos.isEmpty()); assertEquals(2, e.geo.points.size)
        assertEquals("mã ảnh không dùng lại", "P02", e.nextPhotoCode())
    }

    @Test fun `xoa diem giua chuoi tach chuoi va go mat`() {
        val (e, _) = Fx.scenario()
        fails("đang thuộc mặt") { e.deleteEdge(e.edge("CD").id) }
        e.deletePoint(e.id("C"))
        assertTrue(e.geo.faces.isEmpty()); assertFalse(e.hasEdge("BC")); assertFalse(e.hasEdge("CD")); assertTrue(e.hasEdge("DE")); assertTrue(e.hasEdge("AB"))
        for (c in e.geo.chains) assertEquals("mọi cặp liên tiếp đều có cạnh", c.points.size - 1, e.geo.chainEdges(c).size)
        e.undo(); assertEquals(1, e.geo.faces.size)
    }

    @Test fun `xoa mat giu nguyen canh va diem`() {
        val (e, f) = Fx.scenario(); val n = e.geo.edges.size
        e.deleteFace(f); assertEquals(n, e.geo.edges.size); assertEquals(5, e.geo.points.size)
    }

    @Test fun `goc toa do A va truc X theo canh chuan giu nguyen chieu dai`() {
        val e = Fx.editor(); val off = Vec3(3.0, -7.0, 1.2)
        // Phiên AR đặt gốc ở chỗ khác và hướng khác: lệch 50° quanh trục đứng.
        val q = vn.vtp.measure3d.core.geom.Quat.aboutZ(0.87)
        listOf(Fx.A, Fx.B, Fx.C, Fx.D, Fx.E).forEach { e.put(q.rotate(it) + off) }
        assertTrue(e.geo.site(e.id("A"))!!.len < EPS)
        e.setXAxis(e.edge("AB").id)
        for ((c, v) in mapOf("A" to Fx.A, "B" to Fx.B, "C" to Fx.C, "D" to Fx.D, "E" to Fx.E)) assertTrue("$c ${e.geo.site(e.id(c))}", (e.geo.site(e.id(c))!! - v).len < 1e-9)
        fails("thẳng đứng") { e.setXAxis(e.edge("BC").id) }
        e.setOrigin(e.id("B")); assertTrue((e.geo.site(e.id("D"))!! - Vec3(0.0, 4.0, 3.0)).len < 1e-9)
    }

    @Test fun `khu vuc chua can chinh khong duoc noi hay khep chung`() {
        val (e, _) = Fx.scenario()
        e.startFrame("Khu vực đo 2"); e.put(Vec3(1.0, 1.0, 0.0)); e.put(Vec3(2.0, 1.0, 0.0))
        assertNull(e.geo.site(e.geo.points.last().id)); assertEquals(1.0, e.geo.metrics(e.geo.edges.last())!!.length3d, EPS)
        fails("chưa căn chỉnh") { e.placeExisting(e.id("B")) }; fails("chưa căn chỉnh") { e.continueFrom(e.id("B")) }
        assertTrue(Stats.warnings(e.project).any { "chưa căn chỉnh" in it })
    }

    @Test fun `so doi chung khong tu doi hinh, chi doi khi xac nhan va giu so goc`() {
        val (e, _) = Fx.scenario(); val bc = e.edge("BC").id
        e.updateEdge(bc) { it.copy(role = DimRole.HEIGHT) }
        e.setReference(bc, 3.04, "Thước thép")
        assertEquals(3.0, e.geo.value(e.geo.edge(bc)!!)!!, EPS); assertEquals(EdgeStatus.REFERENCED, e.geo.edgeStatus(e.geo.edge(bc)!!))
        assertEquals(0.04, Stats.againstReference(e.geo, e.geo.edge(bc)!!)!!.maxAbs!!, 1e-9)
        e.applyReference(bc, e.id("C"))
        val c = e.geo.point(e.id("C"))!!
        assertEquals(3.04, e.geo.value(e.geo.edge(bc)!!)!!, 1e-9); assertEquals(Fx.C, c.rawPos); assertEquals(PointSource.CORRECTED, c.source)
        assertTrue(e.project.history.any { "Hiệu chỉnh" in it.text }); fails("lớn hơn 0") { e.setReference(bc, 0.0, "") }
    }

    @Test fun `khep vong ghi do lech that, khong bat dinh ve 0 va khong doi hinh`() {
        val (e, _) = Fx.scenario(); val g = e.geo
        val c = e.addClosure(e.id("A"), Vec3(0.03, -0.04, 0.0), 20.0)
        assertEquals(0.05, c.deviationM, EPS); assertEquals(0.0025, c.perRoute!!, EPS); assertEquals(g, e.geo)
    }

    @Test fun `do lap va nguong nghiem thu de trong`() {
        val (e, _) = Fx.scenario(); val ab = e.edge("AB").id
        listOf(6.02, 5.98, 6.03, 6.01, 5.99).forEach { e.addRepeat(ab, it) }; e.setReference(ab, 6.0, "Laser")
        val r = Stats.repeats(e.geo.edge(ab)!!)!!; assertEquals(5, r.n); assertEquals(6.006, r.mean, 1e-9)
        val s = Stats.againstReference(e.geo, e.geo.edge(ab)!!)!!; assertEquals(0.018, s.meanAbs!!, 1e-9); assertEquals(0.03, s.maxAbs!!, 1e-9)
        assertTrue("chưa đặt ngưỡng thì không kết luận", Stats.warnings(e.project).none { "vượt mức" in it })
        e.updateInfo("Đặt ngưỡng") { it.copy(acceptance = Acceptance(lengthM = 0.02)) }
        assertTrue(Stats.warnings(e.project).any { "vượt mức bạn đặt" in it })
    }

    @Test fun `khoi kin moi co the tich, thieu mot mat thi khong`() {
        val e = Fx.editor()
        val v = listOf(0, 1, 2, 3).map { Vec3(if (it in 1..2) 4.0 else 0.0, if (it >= 2) 5.0 else 0.0, 0.0) }
        val low = v.map { e.penUp(); e.put(it) }; val up = v.map { e.penUp(); e.put(it + Vec3(0.0, 0.0, 3.0)) }
        val loops = listOf(low, up) + (0..3).map { i -> listOf(low[i], low[(i + 1) % 4], up[(i + 1) % 4], up[i]) }
        val faces = loops.map { e.confirmFace(e.proposal(it)) }
        assertEquals(12, e.geo.edges.size)
        fails("chưa nối kín") { e.addSolid(faces.dropLast(1)) }
        e.addSolid(faces); assertEquals(60.0, SolidCheck.check(e.geo, e.geo.faces).volume!!, 1e-9)
        assertEquals(60.0, SolidCheck.assumedPrism(FaceCheck.check(e.geo, e.geo.face(faces[0])!!)!!, 3.0)!!, 1e-9)
        e.addOpeningBySize(faces[2], 1.0, 0.0, 0.9, 2.1); assertNull(SolidCheck.check(e.geo, e.geo.faces).volume)
    }

    @Test fun `hoan tat khong tu khep duong ho va mo lai duoc`() {
        val e = Fx.editor(); listOf(Fx.A, Fx.B, Fx.C).forEach { e.put(it) }
        val v = e.finalize(); assertEquals(2, v.geo.edges.size); assertTrue(v.geo.faces.isEmpty())
        e.put(Fx.D); e.restoreFinal(1); assertEquals(3, e.geo.points.size); assertEquals(1, e.project.finals.size)
    }

    @Test fun `tu luu goi sau moi thao tac va diem loi khong duoc ghi`() {
        var saves = 0; val e = Fx.editor { saves++ }
        e.put(Fx.A); e.put(Fx.B); assertEquals(2, saves)
        fails("trùng vị trí") { e.put(Fx.B) }; fails("không hợp lệ") { e.put(Vec3(Double.NaN, 0.0, 0.0)) }
        assertEquals(2, saves); assertEquals(2, e.geo.points.size)
    }

    @Test fun `ma diem sau Z`() {
        val e = Fx.editor(); repeat(28) { e.put(Vec3(it.toDouble(), 0.0, 0.0)) }
        assertEquals(listOf("Z", "A1", "B1"), e.geo.points.takeLast(3).map { it.code }); assertEquals("Z-A1", e.geo.code(e.geo.edges[25]))
    }
}
