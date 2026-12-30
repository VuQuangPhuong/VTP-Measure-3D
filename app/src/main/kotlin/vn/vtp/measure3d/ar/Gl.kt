package vn.vtp.measure3d.ar

import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

private fun buffer(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

private fun program(v: String, f: String): Int {
    fun shader(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "Lỗi biên dịch shader" }
        return s
    }
    val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, v)); GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, f)); GLES20.glLinkProgram(p)
    val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "Lỗi liên kết shader" }
    return p
}

/** Nền camera, dùng phép đổi tọa độ của chính khung hình nên không tự cắt hay phóng ảnh. */
class CameraBackground {
    var texture = 0; private set
    private var prog = 0
    private val ndc = buffer(8).apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }
    private val uv = buffer(8)

    fun create() {
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0); texture = t[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        for ((k, v) in listOf(GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, k, v)
        prog = program("attribute vec4 p; attribute vec2 t; varying vec2 u; void main(){ gl_Position = p; u = t; }",
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 u; uniform samplerExternalOES s; void main(){ gl_FragColor = texture2D(s, u); }")
    }

    fun draw(f: Frame) {
        if (f.timestamp == 0L) return
        ndc.position(0); uv.position(0)
        f.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, ndc, Coordinates2d.TEXTURE_NORMALIZED, uv)
        ndc.position(0); uv.position(0)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(false)
        GLES20.glUseProgram(prog); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "s"), 0)
        val a = GLES20.glGetAttribLocation(prog, "p"); val b = GLES20.glGetAttribLocation(prog, "t")
        GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 0, ndc); GLES20.glVertexAttribPointer(b, 2, GLES20.GL_FLOAT, false, 0, uv)
        GLES20.glEnableVertexAttribArray(a); GLES20.glEnableVertexAttribArray(b); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(a); GLES20.glDisableVertexAttribArray(b)
    }
}

/** Nét và điểm vẽ cùng khung hình camera nên không bị trôi khi xoay máy. Tọa độ vào là NDC đã chiếu sẵn. */
class LineBatch {
    private var prog = 0; private var data = FloatArray(6 * 6 * 256); private var n = 0; private var buf = buffer(data.size)
    fun create() { prog = program("attribute vec2 p; attribute vec4 c; varying vec4 k; void main(){ gl_Position = vec4(p, 0.0, 1.0); k = c; }", "precision mediump float; varying vec4 k; void main(){ gl_FragColor = k; }") }
    fun begin() { n = 0 }
    private fun v(x: Float, y: Float, c: Int) {
        if (n + 6 > data.size) { data = data.copyOf(data.size * 2); buf = buffer(data.size) }
        data[n++] = x; data[n++] = y; data[n++] = ((c shr 16) and 255) / 255f; data[n++] = ((c shr 8) and 255) / 255f; data[n++] = (c and 255) / 255f; data[n++] = (c ushr 24) / 255f
    }
    fun triangle(a: FloatArray, b: FloatArray, d: FloatArray, c: Int) { v(a[0], a[1], c); v(b[0], b[1], c); v(d[0], d[1], c) }

    /** [wPx] bề rộng nét theo điểm ảnh, [w] × [h] kích thước khung nhìn. */
    fun line(ax: Float, ay: Float, bx: Float, by: Float, wPx: Float, w: Int, h: Int, c: Int) {
        val dx = (bx - ax) * w; val dy = (by - ay) * h; val l = kotlin.math.hypot(dx, dy); if (l < 1e-3f) return
        val nx = -dy / l * wPx / w; val ny = dx / l * wPx / h
        v(ax + nx, ay + ny, c); v(ax - nx, ay - ny, c); v(bx + nx, by + ny, c); v(bx + nx, by + ny, c); v(ax - nx, ay - ny, c); v(bx - nx, by - ny, c)
    }
    fun dot(x: Float, y: Float, rPx: Float, w: Int, h: Int, c: Int) { for (i in 0 until 14) { val a = i * 6.2832f / 14; val b = (i + 1) * 6.2832f / 14; v(x, y, c); v(x + kotlin.math.cos(a) * 2 * rPx / w, y + kotlin.math.sin(a) * 2 * rPx / h, c); v(x + kotlin.math.cos(b) * 2 * rPx / w, y + kotlin.math.sin(b) * 2 * rPx / h, c) } }
    fun flush() {
        if (n == 0) return
        buf.clear(); buf.put(data, 0, n)
        GLES20.glUseProgram(prog); GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        val p = GLES20.glGetAttribLocation(prog, "p"); val c = GLES20.glGetAttribLocation(prog, "c")
        buf.position(0); GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 24, buf); GLES20.glEnableVertexAttribArray(p)
        buf.position(2); GLES20.glVertexAttribPointer(c, 4, GLES20.GL_FLOAT, false, 24, buf); GLES20.glEnableVertexAttribArray(c)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, n / 6); GLES20.glDisableVertexAttribArray(p); GLES20.glDisableVertexAttribArray(c); GLES20.glDisable(GLES20.GL_BLEND)
    }
}
