package vn.vtp.measure3d.core

import org.junit.Assert.*
import org.junit.Test
import vn.vtp.measure3d.core.Fx.id
import vn.vtp.measure3d.core.Fx.put
import vn.vtp.measure3d.core.geom.*
import vn.vtp.measure3d.core.measure.*
import vn.vtp.measure3d.core.model.*
import kotlin.random.Random

/** Mô phỏng ca người dùng báo trên HONOR 400 Pro: chốt bốn góc gạch, quay đi, quay lại thì nét lệch khỏi ô. Dữ liệu giả lập. */
class AnchorMapTest {
    private val tile = mapOf("A" to Vec3(0.0, 0.0, 0.0), "B" to Vec3(0.6, 0.0, 0.0), "C" to Vec3(0.6, 0.6, 0.0), "D" to Vec3(0.0, 0.6, 0.0))
    private fun at(p: Vec3) = Rigid(Quat.ID, p)
    private fun map(surface: Boolean = true) = AnchorMap().apply { add("may", MarkKind.TECHNICAL, at(Vec3(0.3, -0.4, 1.1))); if (surface) tile.forEach { (k, p) -> assertTrue(add(k, MarkKind.SURFACE, at(p), p)) } }
    /** Độ lệch lớn nhất giữa nét vẽ và góc gạch thật khi góc thật đang ở [real] trong hệ world. */
    private fun AnchorMap.err(real: (Vec3) -> Vec3) = fit(real(Vec3(0.3, 0.3, 0.0)))!!.toFrame.inverse().let { w -> tile.values.maxOf { w.apply(it).dist(real(it)) } }

    @Test fun `nen duoc hieu lai cao hon 15 cm thi net di theo nen, cach cu thi lech dung 15 cm`() {
        val real = { p: Vec3 -> p + Vec3(0.02, -0.03, 0.15) }
        // Mốc trên nền đi theo nền; mốc treo ở chỗ điện thoại đứng yên.
        val m = map(); tile.forEach { (k, p) -> m.update(k, at(real(p)), true) }; assertTrue("${m.err(real)}", m.err(real) < 0.005)
        assertEquals("chỉ có mốc treo như bản 0.1.1", 0.154, map(false).err(real), 0.002)
    }

    @Test fun `ca he world xoay va troi thi net van khop`() {
        val d = Rigid(Quat.aboutZ(4.0.rad()), Vec3(0.3, -0.2, 0.05)); val m = map(); m.update("may", d * at(Vec3(0.3, -0.4, 1.1)), true); tile.forEach { (k, p) -> m.update(k, d * at(p), true) }
        assertTrue(m.err(d::apply) < 1e-6); val f = m.fit(d.apply(Vec3.ZERO))!!; assertTrue(f.residual < 1e-6); assertEquals("phép đổi hệ không co giãn", 0.6, f.toFrame.apply(d.apply(tile["A"]!!)).dist(f.toFrame.apply(d.apply(tile["B"]!!))), 1e-9)
    }

    @Test fun `mot moc lac han khong keo lech ca bo net`() {
        val m = map(); m.update("C", at(Vec3(1.4, 0.1, 0.3)), true); assertTrue("${m.err { it }}", m.err { it } < 0.03)
        m.update("C", at(Vec3(1.4, 0.1, 0.3)), false); assertTrue("mốc mất bám bị bỏ hẳn", m.err { it } < 1e-6)
        for (k in listOf("may", "A", "B", "C", "D")) m.update(k, Rigid.ID, false); assertNull("mọi mốc mất bám thì không đo", m.fit(Vec3.ZERO))
    }

    @Test fun `nhieu moc nhieu nho cho ket qua tot hon mot moc`() {
        val r = Random(3); var one = 0.0; var many = 0.0
        repeat(200) { val n = { Vec3(r.nextDouble(-.02, .02), r.nextDouble(-.02, .02), r.nextDouble(-.02, .02)) }; val m = map(); tile.forEach { (k, p) -> m.update(k, at(p + n()), true) }; many += m.err { it }; val s = map(false); s.add("A", MarkKind.SURFACE, at(Vec3.ZERO), Vec3.ZERO); s.update("A", at(n()), true); one += s.err { it } }
        assertTrue("nhiều mốc ${many / 200}, một mốc ${one / 200}", many < one)
    }

    @Test fun `can lai mot dinh sua vi tri, hai dinh sua ca huong, so do giu nguyen`() {
        val drift = Rigid(Quat.aboutZ(6.0.rad()), Vec3(0.10, -0.04, 0.12)); val m = map(false); val real = { p: Vec3 -> drift.apply(p) }; assertTrue(m.err(real) > 0.12); val rs = Reseat()
        val (d1, off) = rs.add("A", tile["A"]!!, real(tile["A"]!!), m.fit(Vec3.ZERO)!!.toFrame); assertTrue(off > 0.1); m.correct(d1); assertTrue(m.fit(Vec3.ZERO)!!.toFrame.apply(real(tile["A"]!!)).dist(tile["A"]!!) < 1e-9)
        val before = m.err(real); val (d2, _) = rs.add("C", tile["C"]!!, real(tile["C"]!!), m.fit(Vec3.ZERO)!!.toFrame); m.correct(d2); assertTrue("trước $before sau ${m.err(real)}", m.err(real) < 1e-6 && before > 0.03)
    }

    @Test fun `gan lai moc duy nhat khong lam mat huong, moc cu sau khi can lai khong con keo net`() {
        val turned = Rigid(Quat.aboutZ(1.0), Vec3(2.0, 1.0, 0.0)); val m = AnchorMap(); m.add("A", MarkKind.SURFACE, at(Vec3.ZERO)); m.update("A", turned, true); val f = m.fit(turned.t)!!.toFrame
        m.remove("A"); m.add("A", MarkKind.SURFACE, at(turned.t), Vec3.ZERO, f); assertTrue(m.fit(turned.t)!!.toFrame.apply(turned.apply(Vec3(1.0, 0.0, 0.0))).dist(Vec3(1.0, 0.0, 0.0)) < 1e-9)
        // Ba mốc cũ vẫn chỉ sai 10 cm sau khi người dùng đã căn lại A bằng tay.
        val n = map(); n.demote(); for (k in listOf("B", "C", "D")) n.update(k, at(tile[k]!! + Vec3(0.1, 0.0, 0.0)), true); n.add("A", MarkKind.SURFACE, at(Vec3.ZERO), Vec3.ZERO, Rigid.ID); assertTrue("${n.err { it }}", n.err { it } < 0.02); assertTrue(n.refined(tile.keys).isEmpty())
    }

    @Test fun `phat hien net lech khoi nen, khong bao nham bac them hay dang ngam ngoai o`() {
        val p = tile.values.toList(); fun hit(x: Double, y: Double, z: Double, k: PlaneKind = PlaneKind.HORIZONTAL) = Hit(Vec3(x, y, z), 1.0, HitKind.PLANE, k)
        assertEquals("đúng ca trong ảnh", 0.15, DriftCheck.floorOffset(p, hit(0.3, 0.2, 0.15))!!, 1e-9); assertNull(DriftCheck.floorOffset(p, hit(0.3, 0.3, 0.02))); assertNull("mặt bàn", DriftCheck.floorOffset(p, hit(0.3, 0.3, 0.7)))
        assertNull("bậc thềm bên cạnh", DriftCheck.floorOffset(p, hit(1.5, 0.3, 0.15))); assertNull(DriftCheck.floorOffset(p, hit(0.3, 0.3, 0.15, PlaneKind.VERTICAL))); assertNull(DriftCheck.floorOffset(p.take(2), hit(0.3, 0.0, 0.15))); assertNull(DriftCheck.floorOffset(p, null))
    }

    @Test fun `tinh chinh chi la de xuat, nhan roi moi doi so do va hoan tac duoc`() {
        // Lúc đầu tỷ lệ còn sai 6 %: cạnh 0,60 m bị đo thành 0,564 m. Mốc sau đó về đúng chỗ.
        val e = Fx.editor(); val m = AnchorMap(); m.add("may", MarkKind.TECHNICAL, at(Vec3(0.0, 0.0, 1.1))); tile.values.forEach { e.put(it * 0.94) }; tile.keys.forEach { k -> val p = e.geo.point(e.id(k))!!; m.add(p.id, MarkKind.SURFACE, at(p.pos), p.pos) }
        e.continueFrom(e.id("B")); e.place(Placement(Vec3(0.564, 0.0, 2.0), PointSource.CONSTRAINED, constraint = ConstraintKind.VERTICAL)); val g = e.geo; tile.forEach { (k, p) -> m.update(e.id(k), at(p), true) }
        val r = m.refined(g.points.map { it.id }.toSet()); assertEquals("chưa xác nhận thì chưa đổi", g, e.geo); assertEquals(0.6, r.getValue(e.id("A")).dist(r.getValue(e.id("B"))), 1e-9)
        e.refinePoints(r); m.accept(r); assertEquals(0.6, e.geo.metrics(e.geo.edges[0])!!.length3d, 1e-9); val top = e.geo.points.last(); assertEquals("đỉnh cột vẫn thẳng đứng trên B", 0.0, kotlin.math.hypot(top.pos.x - e.geo.point(e.id("B"))!!.pos.x, top.pos.y - e.geo.point(e.id("B"))!!.pos.y), 1e-9)
        assertTrue(m.refined(g.points.map { it.id }.toSet()).all { (id, p) -> p.dist(e.geo.point(id)!!.pos) < 1e-9 }); e.undo(); assertEquals(0.564, e.geo.metrics(e.geo.edges[0])!!.length3d, 1e-9)
    }

    @Test fun `xoay may tai cho chua du de tin ty le`() {
        val m = MapMaturity(); for (i in 0..300) m.push(Vec3(kotlin.math.sin(i * .3) * .001, 0.0, 1.4), i * 33L); assertFalse(m.ready); assertFalse(m.waived(9900)); assertTrue("chỗ chật thì không khóa mãi", m.waived(21_000))
        val w = MapMaturity(); for (i in 0..60) w.push(Vec3(i * .008, 0.0, 1.4), i * 33L); assertTrue(w.ready); assertEquals(1f, w.progress)
    }

    @Test fun `ngam nen thi tin mat phang, ngam mep thi khong, va bao khi hai nguon lech nhau`() {
        val depth = Hit(Vec3(1.0, 0.0, 0.1), 1.0, HitKind.DEPTH); val floor = Hit(Vec3(1.0, 0.0, 0.0), 1.1, HitKind.PLANE, PlaneKind.HORIZONTAL); val l = listOf(depth, floor)
        assertEquals(floor, HitPicker.pick(l, AimTarget.FLOOR)); assertEquals(depth, HitPicker.pick(l, AimTarget.CORNER)); assertEquals(depth, HitPicker.pick(l, AimTarget.AUTO)); assertTrue(HitPicker.disagree(l))
        assertFalse(HitPicker.disagree(listOf(depth, floor.copy(distance = 1.01)))); assertFalse("nền xa phía sau không phải bất đồng", HitPicker.disagree(listOf(depth, floor.copy(distance = 3.0))))
    }
}
