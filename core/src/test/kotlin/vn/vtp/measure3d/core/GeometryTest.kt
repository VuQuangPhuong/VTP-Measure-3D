package vn.vtp.measure3d.core

import org.junit.Assert.*
import org.junit.Test
import vn.vtp.measure3d.core.geom.*
import vn.vtp.measure3d.core.model.FaceCheck
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.LengthUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class GeometryTest {
    @Test fun `so do mau AB BC BD va duong cheo`() {
        assertEquals(6.0, Metrics.segment(Fx.A, Fx.B).length3d, EPS)
        val bc = Metrics.segment(Fx.B, Fx.C)
        assertEquals(3.0, bc.length3d, EPS); assertEquals(3.0, bc.dz, EPS); assertEquals(0.0, bc.horizontal, EPS)
        assertTrue(bc.vertical); assertEquals(PI / 2, bc.slope!!, EPS); assertEquals(0.0, bc.offPlumb!!, EPS)
        assertEquals(5.0, Metrics.segment(Fx.B, Fx.D).length3d, EPS)
        assertEquals(-3.0, Metrics.segment(Fx.D, Fx.E).dz, EPS)
        assertEquals(PI / 2, Metrics.cornerAngle(Fx.B, Fx.C, Fx.D)!!, EPS)
    }

    @Test fun `diem trung va doan bang 0 khong sinh goc gia`() {
        val z = Metrics.segment(Fx.B, Fx.B)
        assertTrue(z.degenerate); assertNull(z.slope); assertNull(z.offPlumb); assertEquals(0.0, z.length3d, 0.0)
        assertNull(Metrics.cornerAngle(Fx.B, Fx.B, Fx.C))
    }

    @Test fun `tuyen gap khuc khac khoang cach thang`() {
        val p = Metrics.path(listOf(Fx.A, Fx.B, Fx.C, Fx.D, Fx.E))
        assertEquals(16.0, p.total, EPS); assertEquals(sqrt(52.0), p.straight, EPS)
        assertEquals(0.0, Metrics.path(listOf(Fx.A)).total, 0.0)
    }

    @Test fun `mat BCDE dien tich chu vi va tru o cua`() {
        val r = FaceCheck.check(listOf(Fx.B, Fx.C, Fx.D, Fx.E))
        assertTrue(r.valid); assertEquals(12.0, r.gross, EPS); assertEquals(14.0, r.perimeter, EPS)
        val door = listOf(Vec3(6.0, 1.0, 0.0), Vec3(6.0, 1.9, 0.0), Vec3(6.0, 1.9, 2.1), Vec3(6.0, 1.0, 2.1))
        val d = FaceCheck.check(listOf(Fx.B, Fx.C, Fx.D, Fx.E), listOf(door))
        assertTrue(d.issues.toString(), d.valid); assertEquals(10.11, d.net!!, EPS)
    }

    @Test fun `dien tich mat nghieng tinh tren chinh mat phang`() {
        // Hình chữ nhật 4 × 5 m nghiêng 37°, quay thêm quanh trục đứng.
        val q = Quat.aboutZ(0.7) * Quat.axis(Vec3(1.0, 0.0, 0.0), 37.0.rad())
        val p = listOf(Vec3(0.0, 0.0, 0.0), Vec3(4.0, 0.0, 0.0), Vec3(4.0, 5.0, 0.0), Vec3(0.0, 5.0, 0.0)).map { q.rotate(it) + Vec3(3.0, -2.0, 1.0) }
        assertEquals(20.0, FaceCheck.check(p).gross, 1e-9)
    }

    @Test fun `tu choi mat tu cat, thang hang, trung dinh va canh bao khong dong phang`() {
        assertFalse(FaceCheck.check(listOf(Fx.B, Fx.D, Fx.C, Fx.E)).valid)
        assertFalse(FaceCheck.check(listOf(Fx.A, Fx.B, Vec3(9.0, 0.0, 0.0))).valid)
        assertFalse(FaceCheck.check(listOf(Fx.B, Fx.C, Fx.C, Fx.E)).valid)
        val warped = FaceCheck.check(listOf(Fx.B, Fx.C, Vec3(6.4, 4.0, 3.0), Fx.E))
        assertTrue(warped.valid); assertTrue(warped.issues.any { "đồng phẳng" in it.text })
    }

    @Test fun `o cua ngoai tuong hoac chong nhau bi bao loi`() {
        fun r(y: Double, z: Double, w: Double, h: Double) = listOf(Vec3(6.0, y, z), Vec3(6.0, y + w, z), Vec3(6.0, y + w, z + h), Vec3(6.0, y, z + h))
        val wall = listOf(Fx.B, Fx.C, Fx.D, Fx.E)
        assertFalse(FaceCheck.check(wall, listOf(r(3.5, 0.0, 0.9, 2.1))).valid)
        assertFalse(FaceCheck.check(wall, listOf(r(5.0, 0.0, 0.9, 2.1))).valid)
        assertFalse(FaceCheck.check(wall, listOf(r(1.0, 0.0, 0.9, 2.1), r(1.5, 1.0, 1.0, 1.0))).valid)
        assertFalse("trùng khít", FaceCheck.check(wall, listOf(r(1.0, 1.0, 1.0, 1.0), r(1.0, 1.0, 1.0, 1.0))).valid)
        assertTrue("kề cạnh nhau", FaceCheck.check(wall, listOf(r(1.0, 1.0, 1.0, 1.0), r(2.0, 1.0, 1.0, 1.0))).valid)
        assertNull(FaceCheck.check(wall, listOf(r(3.5, 0.0, 0.9, 2.1))).net)
    }

    @Test fun `chia tam giac giu dung dien tich ca khi co lo`() {
        val rnd = Random(7)
        repeat(300) {
            val n = rnd.nextInt(3, 12)
            val outer = List(n) { i -> val a = 2 * PI * i / n; val r = rnd.nextDouble(4.0, 9.0); Vec2(r * kotlin.math.cos(a), r * kotlin.math.sin(a)) }
            val holes = if (n < 6) emptyList() else listOf(-1.2, 0.0, 1.2).take(rnd.nextInt(0, 4)).map { x -> listOf(Vec2(x - .4, -.5), Vec2(x + .4, -.5), Vec2(x + .4, .5), Vec2(x - .4, .5)) }
            val want = Poly.area(outer) - holes.sumOf(Poly::area)
            assertEquals("lần $it", want, Poly.triangulate(outer, holes).sumOf(Poly::area), 1e-9)
        }
        // Cửa đi có chân trùng chân tường.
        val wall = listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(4.0, 3.0), Vec2(0.0, 3.0))
        val door = listOf(Vec2(1.0, 0.0), Vec2(1.9, 0.0), Vec2(1.9, 2.1), Vec2(1.0, 2.1))
        assertEquals(10.11, Poly.triangulate(wall, listOf(door)).sumOf(Poly::area), 1e-9)
        fun r(x: Double, y: Double, w: Double, h: Double) = listOf(Vec2(x, y), Vec2(x + w, y), Vec2(x + w, y + h), Vec2(x, y + h))
        val cases = mapOf(
            "cửa cao hết tường" to listOf(r(1.0, 0.0, 1.0, 3.0)), "cửa sát góc" to listOf(r(0.0, 0.0, 1.0, 2.0)),
            "hai cửa sổ kề cạnh" to listOf(r(1.0, 1.0, 1.0, 1.0), r(2.0, 1.0, 1.0, 1.0)), "kề cạnh lệch cao" to listOf(r(1.0, 1.0, 1.0, 1.0), r(2.0, 1.5, 1.0, 1.0)),
            "hai cửa đi" to listOf(r(0.5, 0.0, 0.9, 2.1), r(2.5, 0.0, 0.9, 2.1)), "cửa đi và cửa sổ" to listOf(r(0.5, 0.0, 0.9, 2.1), r(2.0, 1.0, 1.2, 1.2)),
            "bề ngang bằng tường" to listOf(r(0.0, 1.0, 4.0, 1.0)), "bốn ô" to listOf(r(0.2, 0.2, 1.0, 1.0), r(0.2, 1.6, 1.0, 1.0), r(2.0, 0.2, 1.0, 1.0), r(2.0, 1.6, 1.0, 1.0)),
        )
        for ((name, h) in cases) {
            val t = Poly.triangulate(wall, h)
            assertEquals(name, 12.0 - h.sumOf(Poly::area), t.sumOf(Poly::area), 1e-9)
            // Không tam giác nào lấp vào ô mở.
            for (tri in t) for (o in h) assertTrue("$name bị lấp", Poly.locate((tri[0] + tri[1] + tri[2]) * (1.0 / 3), o) <= 0)
        }
    }

    @Test fun `doi truc ARCore giu do dai va dua truc dung ve Z`() {
        assertEquals(Vec3(0.0, 0.0, 2.5), ArAxes.point(0.0, 2.5, 0.0).let { Vec3(it.x, it.y + 0.0, it.z) })
        val a = ArAxes.point(1.0, 2.0, 3.0); val b = ArAxes.point(-2.0, 0.5, 1.0)
        assertEquals(sqrt(9.0 + 2.25 + 4.0), a.dist(b), EPS)
        // Hệ vẫn thuận tay phải.
        val x = ArAxes.point(1.0, 0.0, 0.0); val y = ArAxes.point(0.0, 1.0, 0.0); val z = ArAxes.point(0.0, 0.0, 1.0)
        assertTrue(((x cross y) - z).len < EPS)
        // Camera nhìn theo −Z của AR (tư thế đơn vị) sẽ nhìn theo +Y của công trình.
        val cam = ArAxes.pose(0.0, 1.5, 0.0, 0.0, 0.0, 0.0, 1.0)
        assertTrue((cam.rotate(Vec3(0.0, 0.0, -1.0)) - Vec3(0.0, 1.0, 0.0)).len < EPS)
        assertTrue((cam.rotate(Vec3(0.0, 1.0, 0.0)) - Vec3.UP).len < EPS)
    }

    @Test fun `phep bien doi cung nghich dao va khoa trong luc`() {
        val r = Rigid(Quat.axis(Vec3(1.0, 2.0, 0.5), 0.8), Vec3(1.0, -4.0, 2.0)); val p = Vec3(3.0, 1.0, -2.0)
        assertTrue((r.inverse().apply(r.apply(p)) - p).len < EPS)
        val tilted = Rigid(Quat.aboutZ(0.6) * Quat.axis(Vec3(1.0, 0.0, 0.0), 0.02), Vec3(1.0, 1.0, 1.0)).gravityLocked(p)
        assertTrue((tilted.rotate(Vec3.UP) - Vec3.UP).len < EPS)
    }

    @Test fun `dinh dang so Viet Nam va doi don vi`() {
        assertEquals("3,00 m", Fmt.length(3.0)); assertEquals("300 cm", Fmt.length(3.0, LengthUnit.CM)); assertEquals("3.000 mm", Fmt.length(3.0, LengthUnit.MM))
        // Số AR không hiển thị chi tiết giả tạo dưới 1 cm.
        assertEquals("2.350 mm", Fmt.length(2.3468, LengthUnit.MM)); assertEquals("2.347 mm", Fmt.length(2.3468, LengthUnit.MM, precise = true))
        assertEquals("10,11 m²", Fmt.area(10.11)); assertEquals("1.234.567,90 m²", Fmt.area(1234567.9)); assertEquals("−0,50 m", Fmt.length(-0.5)); assertEquals("0,00 m", Fmt.length(-0.0001))
        assertEquals(3.25, Fmt.parse("3,25")!!, 0.0); assertEquals(3.25, Fmt.parse("3.25")!!, 0.0); assertEquals(1234.5, Fmt.parse("1.234,5")!!, 0.0)
        for (bad in listOf("", "abc", "1,2,3", "NaN", "Infinity", "1.2.3")) assertNull(bad, Fmt.parse(bad))
        for (u in LengthUnit.entries) assertEquals(2.1, Fmt.parseLength(Fmt.number(2.1 * u.perMeter, 3), u)!!, 1e-9)
        assertTrue(abs(Fmt.parseLength("90", LengthUnit.CM)!! - 0.9) < EPS)
    }
}
