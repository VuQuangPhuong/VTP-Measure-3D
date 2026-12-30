package vn.vtp.measure3d.core.sample

import vn.vtp.measure3d.core.draw.ImageCodec
import vn.vtp.measure3d.core.draw.Patch
import vn.vtp.measure3d.core.draw.Raster
import vn.vtp.measure3d.core.draw.Rasterizer
import vn.vtp.measure3d.core.draw.View
import vn.vtp.measure3d.core.draw.rgb
import vn.vtp.measure3d.core.draw.shade
import vn.vtp.measure3d.core.geom.Poly
import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.ConstraintKind
import vn.vtp.measure3d.core.model.DimRole
import vn.vtp.measure3d.core.model.Editor
import vn.vtp.measure3d.core.model.Flag
import vn.vtp.measure3d.core.model.HitKind
import vn.vtp.measure3d.core.model.Intrinsics
import vn.vtp.measure3d.core.model.ObjectType
import vn.vtp.measure3d.core.model.PhotoCamera
import vn.vtp.measure3d.core.model.PhotoMode
import vn.vtp.measure3d.core.model.Placement
import vn.vtp.measure3d.core.model.PointSource
import vn.vtp.measure3d.core.model.Project
import vn.vtp.measure3d.core.photo.PhotoDims
import vn.vtp.measure3d.core.photo.SensorTransform
import vn.vtp.measure3d.core.photo.TextureBaker
import vn.vtp.measure3d.core.model.FaceTexture
import java.util.UUID
import kotlin.math.floor

/**
 * Nhà mẫu GIẢ LẬP để kiểm thử và làm quen ứng dụng khi chưa đo thật.
 * Ảnh do máy vẽ từ hình học đã biết, không phải ảnh hiện trường.
 */
object Sample {
    class Result(val project: Project, val photos: Map<String, ByteArray>)

    val gateL = Vec3(2.5, 0.5, 0.0); val gateR = Vec3(2.5, 3.9, 0.0)

    /** Cảnh "thật" để chụp: có độ dày và hoa văn mà mô hình đo không có. */
    private fun world(): List<Patch> {
        val out = ArrayList<Patch>()
        fun quad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, holes: List<List<Vec3>> = emptyList(), paint: (Double, Double) -> Int) {
            val o = listOf(a, b, c, d); val u = (b - a).unit(); val n = (u cross (d - a)).unit(); val pl = PlaneFrame(a, u, n cross u, n)
            val t = Poly.triangulate(o.map(pl::to2d), holes.map { it.map(pl::to2d) })
            out += Patch(t.map { x -> Array(3) { pl.to3d(x[it]) } }, t.map { x -> Array(3) { x[it] } }, n, true, paint)
        }
        fun noise(x: Double, y: Double): Double { val h = (floor(x * 40).toInt() * 73856093) xor (floor(y * 40).toInt() * 19349663); return 0.94 + ((h ushr 8) and 255) / 255.0 * 0.1 }
        fun plaster(c: Int): (Double, Double) -> Int = { u, v -> shade(c, noise(u, v)) }
        fun brick(u: Double, v: Double): Int { val r = floor(v / 0.09).toInt(); val x = u + if (r % 2 == 0) 0.0 else 0.11; val m = v - r * 0.09 < 0.012 || (x - floor(x / 0.22) * 0.22) < 0.012; return if (m) shade(rgb(206, 198, 186), noise(u, v)) else shade(rgb(178, 92, 66), noise(floor(x / 0.22), r.toDouble()) * noise(u, v)) }
        fun tile(u: Double, v: Double): Int { val m = u - floor(u / 0.6) * 0.6 < 0.015 || v - floor(v / 0.6) * 0.6 < 0.015; return if (m) rgb(120, 122, 120) else shade(rgb(178, 176, 168), noise(u, v)) }
        fun box(p: Vec3, q: Vec3, paint: (Double, Double) -> Int) {
            fun v(x: Int, y: Int, z: Int) = Vec3(if (x == 0) p.x else q.x, if (y == 0) p.y else q.y, if (z == 0) p.z else q.z)
            quad(v(0, 1, 0), v(0, 0, 0), v(0, 0, 1), v(0, 1, 1), paint = paint); quad(v(1, 0, 0), v(1, 1, 0), v(1, 1, 1), v(1, 0, 1), paint = paint)
            quad(v(0, 0, 0), v(1, 0, 0), v(1, 0, 1), v(0, 0, 1), paint = paint); quad(v(1, 1, 0), v(0, 1, 0), v(0, 1, 1), v(1, 1, 1), paint = paint)
            quad(v(0, 0, 1), v(1, 0, 1), v(1, 1, 1), v(0, 1, 1), paint = paint); quad(v(0, 1, 0), v(1, 1, 0), v(1, 0, 0), v(0, 0, 0), paint = paint)
        }
        val E = 0.002
        quad(Vec3(-30.0, -30.0, -E), Vec3(40.0, -30.0, -E), Vec3(40.0, 30.0, -E), Vec3(-30.0, 30.0, -E)) { u, v -> val x = u - 30; val y = v - 30; if (x in 2.5..10.0 && y in 0.0..4.0) tile(x, y) else if (x < 2.5 && y in -1.0..5.0) shade(rgb(142, 142, 138), noise(u, v)) else shade(rgb(112, 138, 84), noise(u, v)) }
        val post = plaster(rgb(226, 220, 206))
        box(Vec3(2.5, 0.1, 0.0), Vec3(2.8, 0.5, 2.6), post); box(Vec3(2.5, 3.9, 0.0), Vec3(2.8, 4.3, 2.6), post); box(Vec3(2.5, 0.1, 2.2), Vec3(2.8, 4.3, 2.45), plaster(rgb(196, 128, 72)))
        // Tường mặt tiền x = 6, có cửa đi 0,9 × 2,1 m.
        val door = listOf(Vec3(6.0, 1.0, 0.0), Vec3(6.0, 1.9, 0.0), Vec3(6.0, 1.9, 2.1), Vec3(6.0, 1.0, 2.1))
        quad(Vec3(6.0, 4.0, 0.0), Vec3(6.0, 0.0, 0.0), Vec3(6.0, 0.0, 3.0), Vec3(6.0, 4.0, 3.0), listOf(door), ::brick)
        box(Vec3(6.0 + E, 0.0 - 0.2, 0.0), Vec3(6.2, 0.0, 3.0), plaster(rgb(236, 232, 222)))
        // Phòng khách.
        val room = plaster(rgb(216, 224, 218))
        quad(Vec3(10.0, 4.0, 0.0), Vec3(10.0, 0.0, 0.0), Vec3(10.0, 0.0, 3.0), Vec3(10.0, 4.0, 3.0), paint = { u, v -> if (u in 1.2..2.8 && v in 1.1..2.2) (if (u in 1.26..2.74 && v in 1.16..2.14) shade(rgb(122, 160, 182), 0.85 + v * 0.1) else rgb(96, 70, 48)) else room(u, v) })
        quad(Vec3(6.0, 4.0, 0.0), Vec3(10.0, 4.0, 0.0), Vec3(10.0, 4.0, 3.0), Vec3(6.0, 4.0, 3.0), paint = plaster(rgb(232, 224, 200)))
        quad(Vec3(10.0, 0.0, 0.0), Vec3(6.1, 0.0, 0.0), Vec3(6.1, 0.0, 3.0), Vec3(10.0, 0.0, 3.0), paint = plaster(rgb(204, 214, 222)))
        return out
    }

    /** Camera cảm biến nằm ngang như điện thoại thật; [roll] là góc xoay ảnh khi lưu. */
    fun camera(eye: Vec3, target: Vec3, rotate: Int, sw: Int, sh: Int): Triple<PhotoCamera, Int, Int> {
        val f = sw * 0.72
        val k = Intrinsics(f, f * 1.002, sw / 2.0 + 6, sh / 2.0 - 4, sw, sh)
        val look = View.lookAt(eye, target - eye)
        // Ảnh lưu = ảnh cảm biến quay thuận chiều kim đồng hồ, nên trục cảm biến quay ngược lại quanh hướng nhìn.
        val sensor = vn.vtp.measure3d.core.geom.Rigid((look.q * vn.vtp.measure3d.core.geom.Quat.aboutZ(Math.toRadians(-rotate.toDouble()))).normalized(), eye)
        val (t, w, h) = SensorTransform.rotate(rotate, sw, sh)
        return Triple(PhotoCamera(sensor, k, t), w, h)
    }

    fun shoot(cam: PhotoCamera, w: Int, h: Int): Raster {
        val img = Raster(w, h)
        for (y in 0 until h) { val t = y.toDouble() / h; val c = rgb((150 + 70 * t).toInt(), (190 + 40 * t).toInt(), (226 + 14 * t).toInt()); java.util.Arrays.fill(img.px, y * w, (y + 1) * w, c) }
        Rasterizer(View.ofPhoto(cam, vn.vtp.measure3d.core.geom.Rigid.ID, w, h), img).draw(world())
        return img
    }

    fun build(codec: ImageCodec, now: Long, id: String = UUID.randomUUID().toString(), longSide: Int = 1600, newId: () -> String = { UUID.randomUUID().toString() }): Result {
        var t = now
        val e = Editor(Project(id, "Nhà mẫu (dữ liệu giả lập)", now, synthetic = true, surveyor = "Dữ liệu giả lập", device = "Không dùng thiết bị thật", measureMode = "Sinh từ hình học đã biết", note = "Dùng để làm quen ứng dụng. Không phải kết quả đo thực địa."), { t += 1000; t }, newId)
        fun put(v: Vec3, src: PointSource = PointSource.MEASURED, c: ConstraintKind = ConstraintKind.FREE, flags: List<Flag> = emptyList()) = e.place(Placement(v, src, HitKind.DEPTH, c, flags = flags))
        fun edge(a: String, b: String) = e.geo.edgeBetween(a, b)!!.id
        fun role(edge: String, r: DimRole) = e.updateEdge(edge, "Chọn loại kích thước") { it.copy(role = r) }

        val alley = e.addZone("Đầu ngõ và sân", "Tầng trệt")
        val a = put(Vec3(0.0, 0.0, 0.0)); val b = put(Vec3(6.0, 0.0, 0.0)); val c = put(Vec3(6.0, 0.0, 3.0), PointSource.CONSTRAINED, ConstraintKind.VERTICAL)
        val d = put(Vec3(6.0, 4.0, 3.0)); val ee = put(Vec3(6.0, 4.0, 0.0))
        role(edge(b, c), DimRole.HEIGHT); role(edge(c, d), DimRole.WIDTH)
        val wall = e.confirmFace(e.proposeFace(b), "Tường mặt tiền")
        e.addOpeningBySize(wall, 2.1, 0.0, 0.9, 2.1, "Cửa đi")
        e.addObject(ObjectType.COLUMN, listOf(edge(b, c)), name = "Cột góc trái"); val c01 = e.geo.objects.last().id
        e.addObject(ObjectType.WALL, listOf(edge(c, d)), listOf(wall), name = "Tường mặt tiền"); val t01 = e.geo.objects.last().id
        e.setXAxis(edge(a, b))
        e.penUp()
        val gl = put(gateL); val gr = put(gateR); role(edge(gl, gr), DimRole.CLEAR_WIDTH)
        e.penUp(); val gm = put(Vec3(2.5, 2.2, 0.0)); val gt = put(Vec3(2.5, 2.2, 2.2), PointSource.CONSTRAINED, ConstraintKind.VERTICAL); role(edge(gm, gt), DimRole.CLEAR_HEIGHT)
        e.addObject(ObjectType.GATE, listOf(edge(gl, gr), edge(gm, gt)), name = "Cổng chính"); val g01 = e.geo.objects.last().id
        val photos = HashMap<String, ByteArray>()
        val sw = longSide; val sh = longSide * 3 / 4
        fun snap(eye: Vec3, at: Vec3, rot: Int, mode: PhotoMode, ids: List<String>, note: String = ""): String {
            val (cam, w, h) = camera(eye, at, rot, sw, sh); val pid = newId()
            val toFrame = e.geo.frameMap.getValue(e.geo.activeFrame!!).toSite!!.inverse()
            val fc = cam.copy(pose = toFrame * cam.pose)
            val r = PhotoDims.capture(e.project, pid, e.nextPhotoCode(), t, w, h, fc, mode, ids, null, "Ổn định (giả lập)", null, newId, true)
            photos[pid] = codec.jpeg(shoot(cam, w, h), 88); e.addPhoto(r.photo.copy(note = note, shareApproved = true)); return pid
        }
        val p1 = snap(Vec3(-4.6, 2.2, 1.7), Vec3(6.0, 2.0, 1.45), 0, PhotoMode.OVERVIEW, emptyList(), "Đứng ở đầu ngõ nhìn vào")
        snap(Vec3(-1.6, 1.6, 1.5), Vec3(2.6, 2.2, 1.25), 0, PhotoMode.OBJECT, listOf(g01))
        snap(Vec3(3.4, 1.4, 1.5), Vec3(6.0, 0.15, 1.5), 90, PhotoMode.OBJECT, listOf(c01))
        val p4 = snap(Vec3(3.0, 2.3, 1.6), Vec3(6.0, 2.0, 1.5), 0, PhotoMode.MULTI, listOf(t01, c01))
        // Phòng khách: rẽ nhánh từ E, giữ nguyên phần cũ.
        e.addZone("Phòng khách", "Tầng trệt", "Phòng khách")
        e.continueFrom(ee); val j = put(Vec3(10.0, 4.0, 0.0)); val k = put(Vec3(10.0, 4.0, 3.0), PointSource.CONSTRAINED, ConstraintKind.VERTICAL); e.placeExisting(d)
        val side = e.confirmFace(e.proposal(listOf(ee, j, k, d)), "Tường phòng khách"); role(edge(ee, j), DimRole.WIDTH); role(edge(j, k), DimRole.HEIGHT)
        e.addObject(ObjectType.WALL, listOf(edge(ee, j), edge(j, k)), listOf(side), name = "Tường phòng khách"); val t02 = e.geo.objects.last().id
        e.penUp(); put(Vec3(10.0, 0.0, 0.0)); put(Vec3(10.0, 0.0, 3.0), flags = listOf(Flag.FEATURE_ONLY))
        snap(Vec3(7.0, 0.5, 1.6), Vec3(8.9, 4.0, 1.45), 0, PhotoMode.MULTI, listOf(t02))
        e.setActiveZone(alley)
        for (tc in TextureBaker.candidates(e.project, wall).filter { it.photo.id == p4 }) e.updateFace(wall, "Phủ ảnh lên mặt") { it.copy(textures = listOf(FaceTexture(p4, tc.corners, 0.0, true, it.rev))) }
        e.setReference(edge(b, c), 3.0, "Số giả lập"); e.penUp()
        e.updateInfo("Chọn ảnh bìa") { it.copy(coverPhotoId = p1) }
        e.finalize()
        return Result(e.project, photos)
    }
}
