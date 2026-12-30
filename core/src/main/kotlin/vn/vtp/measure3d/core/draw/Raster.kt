package vn.vtp.measure3d.core.draw

import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.Quat
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.Affine
import vn.vtp.measure3d.core.model.PhotoCamera
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** Ảnh trong bộ nhớ, mỗi điểm một số ARGB. */
class Raster(val w: Int, val h: Int, val px: IntArray = IntArray(w * h)) {
    fun fill(c: Int) = apply { px.fill(c) }
    operator fun get(x: Int, y: Int) = px[y * w + x]
    operator fun set(x: Int, y: Int, c: Int) { px[y * w + x] = c }

    /** Nội suy song tuyến; tọa độ theo quy ước tâm điểm ảnh ở +0,5. */
    fun sample(x: Double, y: Double): Int {
        val fx = (x - 0.5).coerceIn(0.0, w - 1.0); val fy = (y - 0.5).coerceIn(0.0, h - 1.0)
        val x0 = fx.toInt(); val y0 = fy.toInt(); val x1 = min(x0 + 1, w - 1); val y1 = min(y0 + 1, h - 1)
        val a = fx - x0; val b = fy - y0
        fun ch(s: Int): Int {
            val t = ((px[y0 * w + x0] ushr s) and 255) * (1 - a) + ((px[y0 * w + x1] ushr s) and 255) * a
            val u = ((px[y1 * w + x0] ushr s) and 255) * (1 - a) + ((px[y1 * w + x1] ushr s) and 255) * a
            return (t * (1 - b) + u * b + 0.5).toInt()
        }
        return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun scaledTo(maxSide: Int): Raster {
        val k = maxSide.toDouble() / max(w, h)
        if (k >= 1) return this
        val nw = max(1, (w * k).toInt()); val nh = max(1, (h * k).toInt())
        val out = Raster(nw, nh)
        // Lấy trung bình theo ô để ảnh thu nhỏ không bị răng cưa.
        for (y in 0 until nh) for (x in 0 until nw) {
            val x0 = x * w / nw; val x1 = max(x0 + 1, (x + 1) * w / nw); val y0 = y * h / nh; val y1 = max(y0 + 1, (y + 1) * h / nh)
            var r = 0; var g = 0; var b = 0; var n = 0
            for (yy in y0 until y1) for (xx in x0 until x1) { val c = px[yy * w + xx]; r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++ }
            out[x, y] = rgb(r / n, g / n, b / n)
        }
        return out
    }
}

fun rgb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b
fun Int.withAlpha(a: Int) = (this and 0xFFFFFF) or (a shl 24)
fun shade(c: Int, k: Double) = rgb((((c shr 16) and 255) * k).toInt().coerceIn(0, 255), (((c shr 8) and 255) * k).toInt().coerceIn(0, 255), ((c and 255) * k).toInt().coerceIn(0, 255), c ushr 24)
private fun over(dst: Int, src: Int): Int {
    val a = src ushr 24
    fun ch(s: Int) = (((src ushr s) and 255) * a + ((dst ushr s) and 255) * (255 - a)) / 255
    return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/** Nén và giải nén ảnh do nền tảng cung cấp (Android Bitmap hoặc ImageIO khi kiểm thử). */
interface ImageCodec {
    fun decode(bytes: ByteArray, maxSide: Int = 4096): Raster
    fun jpeg(r: Raster, quality: Int = 88): ByteArray
    fun png(r: Raster): ByteArray
}

/** Góc nhìn: phối cảnh hoặc trực giao. Trục camera x phải, y lên, −z hướng nhìn. */
class View(val pose: Rigid, val fx: Double, val fy: Double, val cx: Double, val cy: Double, val ortho: Boolean, val w: Int, val h: Int, val post: Affine = Affine.ID) {
    private val inv = pose.inverse()
    fun cam(p: Vec3) = inv.apply(p)
    fun camToPx(c: Vec3): Vec2 {
        val k = if (ortho) 1.0 else 1.0 / -c.z
        return post.apply(Vec2(cx + fx * c.x * k, cy - fy * c.y * k))
    }

    /** (x, y, độ sâu) hoặc null nếu nằm sau mặt cắt gần. */
    fun project(p: Vec3): Vec3? { val c = cam(p); if (!ortho && -c.z < NEAR) return null; val q = camToPx(c); return Vec3(q.x, q.y, -c.z) }
    fun px(p: Vec3): Vec2? = project(p)?.let { Vec2(it.x, it.y) }
    fun ray(p: Vec2): Pair<Vec3, Vec3> {
        val q = post.inverse().apply(p)
        return if (ortho) pose.apply(Vec3((q.x - cx) / fx, (cy - q.y) / fy, 0.0)) to pose.rotate(Vec3(0.0, 0.0, -1.0))
        else pose.t to pose.rotate(Vec3((q.x - cx) / fx, (cy - q.y) / fy, -1.0)).unit()
    }
    val forward get() = pose.rotate(Vec3(0.0, 0.0, -1.0))

    companion object {
        const val NEAR = 0.05

        fun lookAt(eye: Vec3, dir: Vec3, up: Vec3 = Vec3.UP): Rigid {
            val z = -dir.unit()
            val x = (up cross z).let { if (it.len < 1e-6) Vec3(1.0, 0.0, 0.0) else it.unit() }
            return Rigid(Quat.fromAxes(x, z cross x, z), eye)
        }

        fun perspective(eye: Vec3, target: Vec3, fovYDeg: Double, w: Int, h: Int): View {
            val f = h / 2.0 / tan(Math.toRadians(fovYDeg) / 2)
            return View(lookAt(eye, target - eye), f, f, w / 2.0, h / 2.0, false, w, h)
        }

        /** Phối cảnh xoay quanh [target]: [yaw] quanh trục đứng, [pitch] cao độ mắt, theo độ. */
        fun orbit(target: Vec3, yawDeg: Double, pitchDeg: Double, dist: Double, w: Int, h: Int, fovYDeg: Double = 40.0): View {
            val y = Math.toRadians(yawDeg); val p = Math.toRadians(pitchDeg.coerceIn(-89.0, 89.0))
            val d = Vec3(kotlin.math.cos(p) * kotlin.math.cos(y), kotlin.math.cos(p) * kotlin.math.sin(y), kotlin.math.sin(p))
            return perspective(target + d * dist, target, fovYDeg, w, h)
        }

        /** Khung nhìn trực giao vừa khít các điểm. [dir] hướng nhìn, [up] hướng lên trên giấy. */
        fun orthoFit(pts: List<Vec3>, dir: Vec3, up: Vec3, w: Int, h: Int, margin: Double): View {
            val pose = lookAt(Vec3.ZERO, dir, up); val inv = pose.inverse()
            val c = pts.map(inv::apply).ifEmpty { listOf(Vec3.ZERO) }
            val x0 = c.minOf { it.x }; val x1 = c.maxOf { it.x }; val y0 = c.minOf { it.y }; val y1 = c.maxOf { it.y }
            val s = min((w - 2 * margin) / max(x1 - x0, 0.5), (h - 2 * margin) / max(y1 - y0, 0.5))
            // Lùi mắt ra trước mọi điểm để độ sâu luôn dương.
            val back = c.maxOf { it.z } + 1
            return View(Rigid(pose.q, pose.rotate(Vec3(0.0, 0.0, back))), s, s, w / 2.0 - s * (x0 + x1) / 2, h / 2.0 + s * (y0 + y1) / 2, true, w, h)
        }

        /** Góc nhìn đúng như camera lúc chụp, trong hệ công trình. */
        fun ofPhoto(c: PhotoCamera, toSite: Rigid, w: Int, h: Int, scale: Double = 1.0): View {
            val k = c.intrinsics
            return View(toSite * c.pose, k.fx, k.fy, k.cx, k.cy, false, (w * scale).toInt(), (h * scale).toInt(), Affine.scale(scale) * c.toSaved)
        }
    }
}

/** Một mảng phẳng đã chia tam giác. [paint] nhận tọa độ (u, v) của mặt và trả màu ARGB. */
class Patch(val tris: List<Array<Vec3>>, val uv: List<Array<Vec2>>, val normal: Vec3, val opaque: Boolean, val paint: (Double, Double) -> Int)

/** Tô mảng phẳng có bộ đệm chiều sâu, dùng chung cho màn hình xem 3D, PDF, PNG và kiểm tra che khuất. */
class Rasterizer(val view: View, val image: Raster) {
    /** Nghịch đảo độ sâu lớn nhất (điểm gần nhất) với phối cảnh; −độ sâu với trực giao. */
    val z = FloatArray(view.w * view.h) { Float.NEGATIVE_INFINITY }
    private fun key(depth: Double) = if (view.ortho) -depth else 1 / depth

    fun draw(patches: List<Patch>, light: Boolean = true) {
        val (solid, glass) = patches.partition { it.opaque }
        solid.forEach { draw(it, light, true) }
        glass.sortedByDescending { p -> p.tris.flatMap { it.toList() }.let { l -> l.sumOf { -view.cam(it).z } / max(1, l.size) } }.forEach { draw(it, light, false) }
        // Mặt trong suốt vẫn che nét khuất, nhưng ghi chiều sâu sau cùng để không che nhau khi tô.
        glass.forEach { draw(it, light, null) }
    }

    private fun draw(p: Patch, light: Boolean, solid: Boolean?) {
        val k = if (!light) 1.0 else 0.72 + 0.28 * kotlin.math.abs(p.normal dot Vec3(0.45, 0.25, 0.86).unit())
        for ((i, t) in p.tris.withIndex()) {
            var poly = t.mapIndexed { j, v -> view.cam(v) to p.uv[i][j] }
            if (!view.ortho) poly = clipNear(poly)
            for (j in 1 until poly.size - 1) tri(poly[0], poly[j], poly[j + 1], p.paint, k, solid)
        }
    }

    private fun clipNear(p: List<Pair<Vec3, Vec2>>): List<Pair<Vec3, Vec2>> {
        val out = ArrayList<Pair<Vec3, Vec2>>(4)
        for (i in p.indices) {
            val (a, ua) = p[i]; val (b, ub) = p[(i + 1) % p.size]
            val da = -a.z - View.NEAR; val db = -b.z - View.NEAR
            if (da >= 0) out += p[i]
            if ((da >= 0) != (db >= 0)) { val s = da / (da - db); out += (a + (b - a) * s) to (ua + (ub - ua) * s) }
        }
        return out
    }

    private fun tri(a: Pair<Vec3, Vec2>, b: Pair<Vec3, Vec2>, c: Pair<Vec3, Vec2>, paint: (Double, Double) -> Int, light: Double, solid: Boolean?) {
        val pa = view.camToPx(a.first); val pb = view.camToPx(b.first); val pc = view.camToPx(c.first)
        val area = (pb - pa) cross (pc - pa)
        if (kotlin.math.abs(area) < 1e-9) return
        val x0 = max(0, floor(min(pa.x, min(pb.x, pc.x))).toInt()); val x1 = min(view.w - 1, ceil(max(pa.x, max(pb.x, pc.x))).toInt())
        val y0 = max(0, floor(min(pa.y, min(pb.y, pc.y))).toInt()); val y1 = min(view.h - 1, ceil(max(pa.y, max(pb.y, pc.y))).toInt())
        val za = key(-a.first.z); val zb = key(-b.first.z); val zc = key(-c.first.z)
        val o = view.ortho
        val ka = if (o) 1.0 else za; val kb = if (o) 1.0 else zb; val kc = if (o) 1.0 else zc
        for (y in y0..y1) for (x in x0..x1) {
            val qx = x + 0.5; val qy = y + 0.5
            val wa = ((pb.x - qx) * (pc.y - qy) - (pb.y - qy) * (pc.x - qx)) / area
            val wb = ((pc.x - qx) * (pa.y - qy) - (pc.y - qy) * (pa.x - qx)) / area
            val wc = 1 - wa - wb
            if (wa < -1e-9 || wb < -1e-9 || wc < -1e-9) continue
            val d = (wa * za + wb * zb + wc * zc).toFloat()
            val i = y * view.w + x
            if (d <= z[i]) continue
            if (solid == null) { z[i] = d; continue }
            val s = wa * ka + wb * kb + wc * kc
            val u = (wa * ka * a.second.x + wb * kb * b.second.x + wc * kc * c.second.x) / s
            val v = (wa * ka * a.second.y + wb * kb * b.second.y + wc * kc * c.second.y) / s
            val col = shade(paint(u, v), light)
            if (solid) { image.px[i] = col.withAlpha(255); z[i] = d } else image.px[i] = over(image.px[i], col)
        }
    }

    /** Điểm có bị mặt nào che không. [slack] là khoảng dung sai tương đối theo độ sâu. */
    fun hidden(p: Vec3, slack: Double = 0.01): Boolean {
        val q = view.project(p) ?: return true
        val x = floor(q.x).toInt(); val y = floor(q.y).toInt()
        if (x !in 0 until view.w || y !in 0 until view.h) return false
        val near = z[y * view.w + x]
        if (near == Float.NEGATIVE_INFINITY) return false
        val depth = if (view.ortho) -near.toDouble() else 1 / near.toDouble()
        return depth < q.z - max(0.02, q.z * slack)
    }
}
