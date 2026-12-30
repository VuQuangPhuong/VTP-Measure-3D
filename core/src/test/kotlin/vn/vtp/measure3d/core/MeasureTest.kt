package vn.vtp.measure3d.core

import org.junit.Assert.*
import org.junit.Test
import vn.vtp.measure3d.core.geom.*
import vn.vtp.measure3d.core.measure.*
import vn.vtp.measure3d.core.model.*
import kotlin.random.Random

class MeasureTest {
    private val cam = Vec3(0.0, 0.0, 1.5)
    private fun frame(i: Int, p: Vec3?, kind: HitKind = HitKind.DEPTH, around: List<Double> = emptyList(), block: String? = null) =
        AimFrame(i * 33_000_000L, cam, Vec3(1.0, 0.0, 0.0), p?.let { Hit(it, cam.dist(it), kind) }, around, block)

    @Test fun `can nhieu khung hinh on dinh moi cho chot`() {
        val s = AimStabilizer(); val p = Vec3(2.0, 0.0, 1.0); val r = Random(1)
        var last: AimState? = null
        for (i in 0 until 20) {
            last = s.push(frame(i, p + Vec3(r.nextDouble(-.002, .002), r.nextDouble(-.002, .002), 0.0)))
            if (i < 7) assertNull(last.placement)
        }
        assertEquals(AimLevel.STABLE, last!!.level); assertTrue(last.placement!!.pos.dist(p) < 0.003)
    }

    @Test fun `mat bam thi khoa nut va khong giu diem cu`() {
        val s = AimStabilizer(); repeat(20) { s.push(frame(it, Vec3(2.0, 0.0, 1.0))) }
        val b = s.push(frame(20, null, block = "Mất bám vị trí"))
        assertEquals(AimLevel.BLOCKED, b.level); assertNull(b.placement)
        assertNull("phải gom mẫu lại từ đầu", s.push(frame(21, Vec3(2.0, 0.0, 1.0))).placement)
        assertNull(s.push(frame(22, null)).placement)
    }

    @Test fun `nhay ra nen phia sau thi bo mau cu, khong lay trung binh hai vi tri`() {
        val s = AimStabilizer(); repeat(20) { s.push(frame(it, Vec3(2.0, 0.0, 1.0))) }
        assertNull(s.push(frame(20, Vec3(6.0, 0.0, 1.0))).placement)
    }

    @Test fun `canh bao ngam xa, sat mep, thieu mat phang`() {
        fun flags(p: Vec3, k: HitKind = HitKind.DEPTH, ar: List<Double> = emptyList()) = AimStabilizer().let { s -> var r: AimState? = null; repeat(20) { r = s.push(frame(it, p, k, ar)) }; r!!.also { assertEquals(AimLevel.CHECK, it.level) }.placement!!.flags }
        assertTrue(Flag.FAR in flags(Vec3(7.0, 0.0, 1.5)))
        assertTrue(Flag.EDGE_JUMP in flags(Vec3(2.0, 0.0, 1.5), ar = listOf(2.0, 2.01, 4.5)))
        assertTrue(Flag.FEATURE_ONLY in flags(Vec3(2.0, 0.0, 1.5), HitKind.FEATURE))
    }

    @Test fun `chon mat phang dung muc tieu va bo nen phia sau mep cot`() {
        val depth = Hit(Vec3(2.0, 0.0, 1.0), 2.0, HitKind.DEPTH); val back = Hit(Vec3(5.0, 0.0, 0.0), 5.0, HitKind.PLANE, PlaneKind.HORIZONTAL)
        for (t in AimTarget.entries) assertEquals(t.name, depth, HitPicker.pick(listOf(back, depth), t))
        val floor = Hit(Vec3(2.0, 0.0, 0.0), 2.02, HitKind.PLANE, PlaneKind.HORIZONTAL)
        assertEquals(floor, HitPicker.pick(listOf(depth, floor), AimTarget.FLOOR)); assertEquals(depth, HitPicker.pick(listOf(depth, floor), AimTarget.CORNER))
        assertNull(HitPicker.pick(emptyList(), AimTarget.AUTO)); assertNull(HitPicker.pick(listOf(floor.copy(insidePolygon = false)), AimTarget.FLOOR))
    }

    @Test fun `phuong dung lay cao do theo tia ngam va giu diem tho`() {
        val base = Vec3(3.0, 0.0, 0.0); val top = Vec3(3.0, 0.0, 3.0)
        val r = Constraints.vertical(base, cam, top - cam, null)!!
        assertTrue(r.placement.pos.dist(top) < EPS); assertEquals(PointSource.CONSTRAINED, r.placement.source); assertNull(r.shiftM)
        val raw = Placement(Vec3(3.04, 0.02, 2.98)); val s = Constraints.vertical(base, cam, raw.pos - cam, raw)!!
        assertEquals(raw.pos, s.placement.rawPos); assertTrue(s.shiftM!! > 0); assertEquals(3.0, s.placement.pos.x, EPS)
        assertNull("ngắm lệch hẳn khỏi đường đứng", Constraints.vertical(base, cam, Vec3(3.0, 1.0, 0.0), null))
        assertNull("nhìn dọc theo đường đứng", Constraints.vertical(base, cam, Vec3(0.0, 0.0, 1.0), null))
    }

    @Test fun `phuong ngang va bam mat phang`() {
        val h = Constraints.horizontal(Vec3(0.0, 0.0, 3.0), cam, Vec3(1.0, 0.0, 0.5), Placement(Vec3(4.0, 1.0, 2.95)))!!
        assertEquals(Vec3(4.0, 1.0, 3.0), h.placement.pos)
        val wall = PlaneFrame.of(Vec3(6.0, 0.0, 0.0), Vec3(-1.0, 0.0, 0.0))
        assertTrue((Constraints.plane(wall, cam, Vec3(6.0, 2.0, 0.0), null)!!.placement.pos - Vec3(6.0, 2.0, 1.5)).len < EPS)
        assertNull(Constraints.plane(wall, cam, Vec3(0.0, 1.0, 0.0), null))
    }

    @Test fun `bat dinh theo ban kinh man hinh`() {
        val pr = mapOf("a" to Vec2(100.0, 100.0), "b" to Vec2(130.0, 100.0))
        assertEquals("a", Snapper.find(Vec2(105.0, 100.0), pr, 40.0)); assertEquals("b", Snapper.find(Vec2(105.0, 100.0), pr, 40.0, setOf("a"))); assertNull(Snapper.find(Vec2(300.0, 100.0), pr, 40.0))
    }

    @Test fun `cum neo bu troi he world, toa do cong trinh khong doi`() {
        val c = AnchorClusters(); val real = Vec3(1.0, 2.0, 0.0)
        assertNull(c.frameFromWorld(real)); c.add("n1", Rigid(Quat.aboutZ(0.3), Vec3(1.0, 1.0, 0.0)))
        val before = c.frameFromWorld(real)!!.apply(real)
        // ARCore dời cả hệ world 20 cm và xoay 2°: neo và vật thật cùng dời theo.
        val drift = Rigid(Quat.aboutZ(2.0.rad()), Vec3(0.2, -0.1, 0.02))
        c.update("n1", drift * Rigid(Quat.aboutZ(0.3), Vec3(1.0, 1.0, 0.0)), true)
        val now = drift.apply(real); assertTrue(c.frameFromWorld(now)!!.apply(now).dist(before) < 1e-9)
        // Neo mới tạo sau khi trôi vẫn nằm trong cùng khu vực đo.
        val far = drift.apply(Vec3(8.0, 1.0, 0.0)); assertTrue(c.needsNew(far)); assertTrue(c.add("n2", Rigid(Quat.ID, far)))
        c.update("n1", Rigid.ID, false); assertTrue(c.frameFromWorld(far)!!.apply(far).dist(Vec3(8.0, 1.0, 0.0)) < 1e-9)
        c.update("n2", Rigid.ID, false); assertNull("mọi neo mất bám thì không đo", c.frameFromWorld(far))
    }

    @Test fun `can chinh lai bang ba moc va moc kiem tra doc lap`() {
        val t = Rigid(Quat.aboutZ(-1.1), Vec3(4.0, 2.0, -0.7)); val inv = t.inverse()
        fun m(id: String, p: Vec3, n: Vec3 = Vec3.ZERO) = MarkPair(id, id, p, inv.apply(p) + n)
        val r = Alignment.solve(listOf(m("B", Fx.B), m("C", Fx.C), m("E", Fx.E)), m("D", Fx.D, Vec3(0.0, 0.02, 0.0)))
        assertTrue(r.max < 1e-9); assertEquals(0.02, r.checkDeviation!!, 1e-9); assertTrue(r.tiltRad!! < 1e-6); assertEquals(1.0, r.scaleHint, 1e-9)
        assertTrue(r.toSite.apply(inv.apply(Fx.A)).dist(Fx.A) < 1e-9)
        val noisy = Alignment.solve(listOf(m("B", Fx.B, Vec3(.01, 0.0, 0.0)), m("C", Fx.C), m("E", Fx.E, Vec3(0.0, .01, 0.0)))); assertTrue(noisy.rms in 1e-4..0.02)
    }

    @Test fun `tu choi ghep khi moc khong du co so`() {
        fun m(id: String, p: Vec3) = MarkPair(id, id, p, p)
        assertTrue("ít nhất 3" in Alignment.problem(listOf(m("A", Fx.A), m("B", Fx.B)))!!)
        assertTrue("thẳng hàng" in Alignment.problem(listOf(m("A", Fx.A), m("B", Fx.B), m("X", Vec3(3.0, 0.01, 0.0))))!!)
        assertTrue("hai lần" in Alignment.problem(listOf(m("A", Fx.A), m("A", Fx.B), m("C", Fx.C)))!!)
        assertTrue("gần nhau" in Alignment.problem(listOf(m("A", Fx.A), m("B", Vec3(.1, 0.0, 0.0)), m("C", Vec3(0.0, .1, 0.0))))!!)
        assertNull(Alignment.problem(listOf(m("B", Fx.B), m("C", Fx.C), m("E", Fx.E))))
    }
}

class PipelineTest {
    private val cam = Vec3(0.0, 0.0, 1.5); private val base = Vec3(3.0, 0.0, 0.0); private val top = Vec3(3.0, 0.0, 3.0)
    private fun f(i: Int, hit: Vec3?, ray: Vec3 = top - cam, block: String? = null) = AimFrame(i * 33_000_000L, cam, ray, hit?.let { Hit(it, cam.dist(it), HitKind.DEPTH) }, blockReason = block)

    @Test fun `dinh cot khong co be mat van do duoc theo phuong dung va ghi ro la diem chieu`() {
        val p = AimPipeline(); var r: AimResult? = null; repeat(20) { r = p.step(f(it, null), ConstraintKind.VERTICAL, base, null) }
        val pl = r!!.state.placement!!; assertTrue(pl.pos.dist(top) < 1e-9); assertEquals(PointSource.CONSTRAINED, pl.source); assertEquals(HitKind.NONE, pl.hit); assertNull(r.shiftM)
    }

    @Test fun `tia lot ra nen xa thi khong luu diem tho sai`() {
        val far = cam + (top - cam) * 4.0; val p = AimPipeline(); var r: AimResult? = null; repeat(20) { r = p.step(f(it, far), ConstraintKind.VERTICAL, base, null) }
        val pl = r!!.state.placement!!; assertEquals(pl.pos, pl.rawPos); assertNull(r.shiftM)
        val near = AimPipeline(); repeat(20) { r = near.step(f(it, top + Vec3(0.03, 0.0, 0.0)), ConstraintKind.VERTICAL, base, null) }; assertEquals(0.03, r!!.shiftM!!, 1e-6); assertEquals(3.03, r.state.placement!!.rawPos.x, 1e-9)
    }

    @Test fun `mat bam hoac ngam lech thi khong co diem du kien`() {
        val p = AimPipeline(); repeat(20) { p.step(f(it, top), ConstraintKind.VERTICAL, base, null) }
        assertNull(p.step(f(20, top, block = "Mất bám vị trí"), ConstraintKind.VERTICAL, base, null).state.placement)
        assertNull(p.step(f(21, top, Vec3(3.0, 2.0, 0.0)), ConstraintKind.VERTICAL, base, null).state.placement); assertNull(p.step(f(22, top), ConstraintKind.VERTICAL, base, null).state.placement)
    }

    @Test fun `doi YUV va xoay khop phep bien doi diem anh`() {
        val w = 8; val h = 6; val y = ByteArray(w * h) { (it * 5).toByte() }; val uv = ByteArray(4 * 3) { 128.toByte() }
        val im = vn.vtp.measure3d.core.photo.Yuv(w, h, y, uv, uv, w, 4, 1)
        for (deg in listOf(0, 90, 180, 270)) {
            val r = im.toRaster(deg); val (t, nw, nh) = vn.vtp.measure3d.core.photo.SensorTransform.rotate(deg, w, h); assertEquals(nw to nh, r.w to r.h)
            for (sy in 0 until h) for (sx in 0 until w) { val q = t.apply(Vec2(sx + 0.5, sy + 0.5)); assertEquals("$deg", sy * w * 5 + sx * 5 and 255, r[q.x.toInt(), q.y.toInt()] and 255) }
        }
        val red = vn.vtp.measure3d.core.photo.Yuv(2, 2, ByteArray(4) { 76 }, byteArrayOf(85), byteArrayOf(255.toByte()), 2, 1, 1).toRaster(0)[0, 0]; assertTrue(((red shr 16) and 255) > 250 && ((red shr 8) and 255) < 5 && (red and 255) < 5)
    }
}
