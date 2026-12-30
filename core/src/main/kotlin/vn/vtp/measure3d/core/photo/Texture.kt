package vn.vtp.measure3d.core.photo

import vn.vtp.measure3d.core.draw.FaceImage
import vn.vtp.measure3d.core.draw.Raster
import vn.vtp.measure3d.core.draw.Rasterizer
import vn.vtp.measure3d.core.draw.Scene
import vn.vtp.measure3d.core.draw.View
import vn.vtp.measure3d.core.draw.rgb
import vn.vtp.measure3d.core.geom.Poly
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.model.FaceTexture
import vn.vtp.measure3d.core.model.Geo
import vn.vtp.measure3d.core.model.Photo
import vn.vtp.measure3d.core.model.Project
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Phép chiếu phẳng 3×3 từ tọa độ mặt sang điểm ảnh, tính bằng bình phương tối thiểu có chuẩn hóa. */
class Homography(private val m: DoubleArray) {
    fun apply(p: Vec2): Vec2? {
        val w = m[6] * p.x + m[7] * p.y + m[8]
        return if (abs(w) < 1e-12) null else Vec2((m[0] * p.x + m[1] * p.y + m[2]) / w, (m[3] * p.x + m[4] * p.y + m[5]) / w)
    }

    companion object {
        fun fit(src: List<Vec2>, dst: List<Vec2>): Homography? {
            require(src.size == dst.size)
            if (src.size < 4) return null
            fun norm(p: List<Vec2>): Triple<Double, Double, Double> {
                val cx = p.sumOf { it.x } / p.size; val cy = p.sumOf { it.y } / p.size
                return Triple(cx, cy, sqrt(2.0) / max(1e-12, p.sumOf { (it - Vec2(cx, cy)).len } / p.size))
            }
            val (sx, sy, sk) = norm(src); val (dx, dy, dk) = norm(dst)
            val a = Array(8) { DoubleArray(9) }
            for (i in src.indices) {
                val x = (src[i].x - sx) * sk; val y = (src[i].y - sy) * sk; val u = (dst[i].x - dx) * dk; val v = (dst[i].y - dy) * dk
                for (r in listOf(doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u), doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)))
                    for (j in 0..7) for (k in 0..8) a[j][k] += r[j] * r[k]
            }
            for (c in 0..7) {
                val p = (c..7).maxBy { abs(a[it][c]) }
                if (abs(a[p][c]) < 1e-12) return null
                val t = a[c]; a[c] = a[p]; a[p] = t
                for (r in 0..7) if (r != c) { val f = a[r][c] / a[c][c]; if (f != 0.0) for (k in c..8) a[r][k] -= f * a[c][k] }
            }
            val h = DoubleArray(9) { if (it == 8) 1.0 else a[it][8] / a[it][it] }
            // H = T_dst⁻¹ · h · T_src
            val s = doubleArrayOf(sk, 0.0, -sk * sx, 0.0, sk, -sk * sy, 0.0, 0.0, 1.0)
            val d = doubleArrayOf(1 / dk, 0.0, dx, 0.0, 1 / dk, dy, 0.0, 0.0, 1.0)
            return Homography(mul(d, mul(h, s)))
        }

        private fun mul(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { i -> (0..2).sumOf { a[i / 3 * 3 + it] * b[it * 3 + i % 3] } }
    }
}

data class TextureCandidate(val photo: Photo, val corners: List<Vec2>, val inside: Boolean, val incidenceDeg: Double, val score: Double)

object TextureBaker {
    /** Vượt mức này thì ảnh không khớp mô hình và không cho duyệt; đây là điều kiện ghép ảnh, không phải ngưỡng đo. */
    const val MAX_RESIDUAL_RATIO = 0.03
    val NEUTRAL = rgb(203, 208, 210)

    /** Ảnh dùng được cho mặt, xếp theo góc chụp vuông góc và độ phủ. */
    fun candidates(p: Project, faceId: String): List<TextureCandidate> {
        val f = p.geo.face(faceId) ?: return emptyList()
        return p.photos.mapNotNull { ph ->
            val cam = ph.camera ?: return@mapNotNull null
            val v = PhotoDims.view(cam, ph.width, ph.height)
            val pts = f.outer.map { PhotoDims.inFrame(p.geo, it, ph.frameId) ?: return@mapNotNull null }
            val corners = pts.map { v.px(it) ?: return@mapNotNull null }
            val pl = vn.vtp.measure3d.core.geom.PlaneFrame.fit(pts) ?: return@mapNotNull null
            val cosA = abs((v.pose.t - pl.o).unit() dot pl.n)
            val clipped = Poly.clipRect(corners, 0.0, 0.0, ph.width.toDouble(), ph.height.toDouble())
            val vis = if (clipped.size < 3) 0.0 else Poly.area(clipped) / max(1.0, Poly.area(corners))
            if (vis < 0.05 || cosA < 0.17) return@mapNotNull null
            TextureCandidate(ph, corners, vis > 0.999, Math.toDegrees(kotlin.math.acos(cosA.coerceIn(0.0, 1.0))), cosA * vis * sqrt(Poly.area(clipped) / (ph.width.toDouble() * ph.height)))
        }.sortedByDescending { it.score }
    }

    /** Độ lệch chiếu ngược giữa đỉnh theo mô hình và đỉnh người dùng chỉ trên ảnh. */
    fun residual(p: Project, faceId: String, photo: Photo, corners: List<Vec2>): Double? {
        val c = candidates(p, faceId).firstOrNull { it.photo.id == photo.id } ?: return null
        return sqrt(c.corners.zip(corners).sumOf { (a, b) -> (a - b).let { it dot it } } / corners.size)
    }

    fun acceptable(residualPx: Double, photo: Photo) = residualPx <= max(photo.width, photo.height) * MAX_RESIDUAL_RATIO

    /** Nắn ảnh theo mặt phẳng, cắt theo đường bao, bỏ phần bị mặt khác che. [load] phải trả về ảnh đã che vùng riêng tư. */
    fun bake(p: Project, scene: Scene, faceId: String, textures: List<FaceTexture>, load: (String) -> Raster?, maxSide: Int = 1024): FaceImage? {
        val geo: Geo = p.geo
        val sf = scene.faces.firstOrNull { it.id == faceId && it.valid } ?: return null
        val outer2 = sf.outer.map(sf.plane::to2d)
        val (lo, hi) = Poly.bounds(outer2)
        val k = maxSide / max(hi.x - lo.x, hi.y - lo.y)
        val w = max(2, ((hi.x - lo.x) * k).toInt()); val h = max(2, ((hi.y - lo.y) * k).toInt())
        val out = Raster(w, h).fill(NEUTRAL)
        class Src(val h: (Vec2) -> Vec2?, val img: Raster, val sx: Double, val sy: Double, val occ: Rasterizer?, val ow: Double, val oh: Double)
        val srcs = textures.mapNotNull { t ->
            val ph = p.photo(t.photoId) ?: return@mapNotNull null; val cam = ph.camera ?: return@mapNotNull null
            val toSite = geo.frameMap[ph.frameId]?.toSite ?: return@mapNotNull null
            val img = load(t.photoId) ?: return@mapNotNull null
            val site = View.ofPhoto(cam, toSite, ph.width, ph.height)
            val hm = Homography.fit(outer2, t.corners)
            val map: (Vec2) -> Vec2? = if (hm != null) hm::apply else { q -> site.px(sf.plane.to3d(q)) }
            val ov = View.ofPhoto(cam, toSite, ph.width, ph.height, 640.0 / max(ph.width, ph.height))
            val occ = Rasterizer(ov, Raster(ov.w, ov.h)).also { r -> r.draw(scene.faces.filter { it.id != faceId && it.valid }.map { it.patch(true) { _, _ -> 0 } }, false) }
            Src(map, img, img.w.toDouble() / ph.width, img.h.toDouble() / ph.height, occ, ph.width.toDouble(), ph.height.toDouble())
        }
        if (srcs.isEmpty()) return null
        val holes = sf.holes.map { it.map(sf.plane::to2d) }
        var inside = 0; var covered = 0
        for (y in 0 until h) for (x in 0 until w) {
            val q = Vec2(lo.x + (x + 0.5) / k, hi.y - (y + 0.5) / k)
            val isIn = Poly.locate(q, outer2) >= 0 && holes.none { Poly.locate(q, it) > 0 }
            if (isIn) inside++
            for (s in srcs) {
                val px = s.h(q) ?: continue
                if (px.x < 0 || px.y < 0 || px.x > s.ow || px.y > s.oh) continue
                if (s.occ != null && s.occ.hidden(sf.plane.to3d(q), 0.02)) continue
                out[x, y] = s.img.sample(px.x * s.sx, px.y * s.sy)
                if (isIn) covered++
                break
            }
        }
        return FaceImage(out, lo.x, hi.y - h / k, lo.x + w / k, hi.y, if (inside == 0) 0.0 else covered.toDouble() / inside)
    }

    /** Ảnh bề mặt đã duyệt cho mọi mặt. */
    fun bakeAll(p: Project, scene: Scene, load: (String) -> Raster?, maxSide: Int = 1024): Map<String, FaceImage> =
        p.geo.faces.mapNotNull { f -> f.textures.filter { it.approved }.takeIf { it.isNotEmpty() }?.let { bake(p, scene, f.id, it, load, maxSide) }?.let { f.id to it } }.toMap()
}
