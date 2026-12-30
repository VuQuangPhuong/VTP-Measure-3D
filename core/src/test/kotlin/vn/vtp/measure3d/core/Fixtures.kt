package vn.vtp.measure3d.core

import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.Editor
import vn.vtp.measure3d.core.model.Placement
import vn.vtp.measure3d.core.model.Project

/** Dữ liệu giả lập cho kiểm thử toán học, không phải kết quả đo thực địa. */
object Fx {
    val A = Vec3(0.0, 0.0, 0.0); val B = Vec3(6.0, 0.0, 0.0); val C = Vec3(6.0, 0.0, 3.0); val D = Vec3(6.0, 4.0, 3.0); val E = Vec3(6.0, 4.0, 0.0)

    fun editor(onChange: (Project) -> Unit = {}): Editor {
        var t = 1_000L; var n = 0
        return Editor(Project("p", "Khảo sát nhà (giả lập)", 0, synthetic = true), { t++ }, { "id${n++}" }, onChange)
    }

    fun Editor.put(v: Vec3) = place(Placement(v))
    fun Editor.id(code: String) = geo.points.first { it.code == code }.id
    fun Editor.edge(code: String) = geo.edges.first { geo.code(it) == code || geo.code(it).reversed() == code }
    fun Editor.hasEdge(code: String) = geo.edges.any { geo.code(it) == code || geo.code(it).reversed() == code }

    /** A→B→C→D→E rồi khép BCDE. */
    fun scenario(): Pair<Editor, String> {
        val e = editor()
        listOf(A, B, C, D, E).forEach { e.put(it) }
        return e to e.confirmFace(e.proposeFace(e.id("B")))
    }
}

const val EPS = 1e-9
