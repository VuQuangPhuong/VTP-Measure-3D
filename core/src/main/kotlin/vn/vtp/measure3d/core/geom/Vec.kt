package vn.vtp.measure3d.core.geom

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(k: Double) = Vec2(x * k, y * k)
    infix fun dot(o: Vec2) = x * o.x + y * o.y
    infix fun cross(o: Vec2) = x * o.y - y * o.x
    val len get() = hypot(x, y)
    fun unit(): Vec2 = if (len < 1e-12) Vec2(1.0, 0.0) else this * (1 / len)
    fun perp() = Vec2(-y, x)
}

@Serializable
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val len get() = sqrt(this dot this)
    fun unit(): Vec3 = len.let { if (it < 1e-12) Vec3(0.0, 0.0, 0.0) else this * (1 / it) }
    fun dist(o: Vec3) = (this - o).len
    val finite get() = x.isFinite() && y.isFinite() && z.isFinite()

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)
        val UP = Vec3(0.0, 0.0, 1.0)
    }
}

fun List<Vec3>.centroid(): Vec3 = fold(Vec3.ZERO) { s, v -> s + v } * (1.0 / size)

/** Quaternion đơn vị (w, x, y, z). */
@Serializable
data class Quat(val w: Double, val x: Double, val y: Double, val z: Double) {
    operator fun times(o: Quat) = Quat(
        w * o.w - x * o.x - y * o.y - z * o.z,
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
    )

    fun conj() = Quat(w, -x, -y, -z)

    fun rotate(v: Vec3): Vec3 {
        val u = Vec3(x, y, z)
        val t = (u cross v) * 2.0
        return v + t * w + (u cross t)
    }

    fun normalized(): Quat = sqrt(w * w + x * x + y * y + z * z).let { Quat(w / it, x / it, y / it, z / it) }

    /** Góc quay quanh trục Z (phương trọng lực) của phép quay này, rad. */
    fun yawZ() = 2 * atan2(z, w)

    companion object {
        val ID = Quat(1.0, 0.0, 0.0, 0.0)
        fun axis(axis: Vec3, rad: Double): Quat = axis.unit().let { val s = sin(rad / 2); Quat(cos(rad / 2), it.x * s, it.y * s, it.z * s) }
        fun aboutZ(rad: Double) = Quat(cos(rad / 2), 0.0, 0.0, sin(rad / 2))

        /** Từ ba trục cột của ma trận quay. */
        fun fromAxes(ex: Vec3, ey: Vec3, ez: Vec3): Quat {
            val m00 = ex.x; val m10 = ex.y; val m20 = ex.z
            val m01 = ey.x; val m11 = ey.y; val m21 = ey.z
            val m02 = ez.x; val m12 = ez.y; val m22 = ez.z
            val tr = m00 + m11 + m22
            val q = when {
                tr > 0 -> { val s = sqrt(tr + 1) * 2; Quat(s / 4, (m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s) }
                m00 > m11 && m00 > m22 -> { val s = sqrt(1 + m00 - m11 - m22) * 2; Quat((m21 - m12) / s, s / 4, (m01 + m10) / s, (m02 + m20) / s) }
                m11 > m22 -> { val s = sqrt(1 + m11 - m00 - m22) * 2; Quat((m02 - m20) / s, (m01 + m10) / s, s / 4, (m12 + m21) / s) }
                else -> { val s = sqrt(1 + m22 - m00 - m11) * 2; Quat((m10 - m01) / s, (m02 + m20) / s, (m12 + m21) / s, s / 4) }
            }
            return q.normalized()
        }
    }
}

/** Phép biến đổi cứng: p' = q·p + t. Không có tỷ lệ, nên không bao giờ làm đổi số đo. */
@Serializable
data class Rigid(val q: Quat, val t: Vec3) {
    fun apply(p: Vec3) = q.rotate(p) + t
    fun rotate(v: Vec3) = q.rotate(v)
    fun inverse(): Rigid = q.conj().let { Rigid(it, -it.rotate(t)) }
    operator fun times(o: Rigid) = Rigid((q * o.q).normalized(), q.rotate(o.t) + t)

    /** Giữ phần quay quanh trọng lực, bỏ phần nghiêng, sao cho điểm [pivot] vẫn đi tới đúng chỗ. */
    fun gravityLocked(pivot: Vec3): Rigid = Quat.aboutZ(q.yawZ()).let { Rigid(it, apply(pivot) - it.rotate(pivot)) }

    companion object { val ID = Rigid(Quat.ID, Vec3.ZERO) }
}

/**
 * Đổi trục ARCore sang trục công trình.
 * ARCore: Y hướng lên (ngược trọng lực), hệ thuận tay phải. Công trình: Z hướng lên, XY nằm ngang.
 * (x, y, z)_AR → (x, −z, y). Đây là phép quay +90° quanh trục X nên không lật và không đổi độ dài.
 */
object ArAxes {
    private val C = Quat.axis(Vec3(1.0, 0.0, 0.0), PI / 2)
    fun point(x: Double, y: Double, z: Double) = Vec3(x, -z, y)

    /** Tư thế vật (camera, neo) trong hệ AR thành tư thế trong hệ Z hướng lên. Trục riêng của vật giữ nguyên. */
    fun pose(tx: Double, ty: Double, tz: Double, qx: Double, qy: Double, qz: Double, qw: Double) =
        Rigid((C * Quat(qw, qx, qy, qz)).normalized(), point(tx, ty, tz))
}

fun angleBetween(a: Vec3, b: Vec3): Double? {
    val d = a.len * b.len
    return if (d < 1e-12) null else acos(((a dot b) / d).coerceIn(-1.0, 1.0))
}

fun Double.deg() = this * 180 / PI
fun Double.rad() = this * PI / 180
fun near(a: Double, b: Double, eps: Double = 1e-9) = abs(a - b) <= eps
