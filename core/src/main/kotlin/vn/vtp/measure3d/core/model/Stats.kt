package vn.vtp.measure3d.core.model

import vn.vtp.measure3d.core.geom.Metrics
import vn.vtp.measure3d.core.geom.PathMetrics
import kotlin.math.abs
import kotlin.math.sqrt

data class RepeatStats(val n: Int, val mean: Double, val min: Double, val max: Double, val stdev: Double?)
data class ErrorStats(val reference: Double, val values: List<Double>) {
    val errors = values.map { it - reference }
    val absErrors = errors.map(::abs)
    val meanAbs = if (absErrors.isEmpty()) null else absErrors.average()
    val maxAbs = absErrors.maxOrNull()
    val relative = if (reference > 0) absErrors.map { it / reference } else emptyList()
}

object Stats {
    /** Tổng chiều dài các cạnh duy nhất: mỗi cạnh tính đúng một lần dù thuộc nhiều mặt hay nhiều chuỗi. */
    fun uniqueEdgeTotal(geo: Geo, edges: List<Edge> = geo.edges): Double = edges.distinctBy { setOf(it.a, it.b) }.sumOf { geo.metrics(it)?.length3d ?: 0.0 }

    fun chain(geo: Geo, c: Chain): PathMetrics? = geo.commonCoords(c.points)?.let(Metrics::path)

    fun repeats(e: Edge): RepeatStats? {
        val v = e.repeats.map { it.valueM }
        if (v.isEmpty()) return null
        val m = v.average()
        return RepeatStats(v.size, m, v.min(), v.max(), if (v.size < 2) null else sqrt(v.sumOf { (it - m) * (it - m) } / (v.size - 1)))
    }

    /** So sánh với số đối chứng. Chỉ nêu chênh lệch, không tự kết luận đạt hay không. */
    fun againstReference(geo: Geo, e: Edge): ErrorStats? {
        val r = e.reference ?: return null
        return ErrorStats(r.valueM, e.repeats.map { it.valueM }.ifEmpty { listOfNotNull(geo.value(e)) })
    }

    fun acceptance(p: Project, role: DimRole): Double? = when (role) {
        DimRole.CLEAR_WIDTH, DimRole.CLEAR_HEIGHT -> p.acceptance.clearM
        DimRole.HEIGHT, DimRole.PILLAR_HEIGHT -> p.acceptance.heightM
        else -> p.acceptance.lengthM
    }

    /** Danh sách cảnh báo dùng chung cho màn hình và báo cáo. */
    fun warnings(p: Project): List<String> {
        val g = p.geo
        val out = ArrayList<String>()
        for (e in g.edges) {
            val s = g.edgeStatus(e)
            if (s.needsCheck) out += "Đoạn ${g.code(e)}: ${s.label.lowercase()}" + g.edgeFlags(e).takeIf { it.isNotEmpty() && s == EdgeStatus.CHECK }?.joinToString(prefix = " (", postfix = ")") { it.label.replaceFirstChar(Char::lowercase) }.orEmpty()
            val limit = acceptance(p, e.role); val err = againstReference(g, e)?.maxAbs
            if (limit != null && err != null && err > limit) out += "Đoạn ${g.code(e)}: lệch số đối chứng ${Fmt.length(err, LengthUnit.CM, true)}, vượt mức bạn đặt ${Fmt.length(limit, LengthUnit.CM, true)}"
        }
        for (f in g.faces) FaceCheck.check(g, f)?.issues?.forEach { out += "Mặt ${f.code}: ${it.text}" }
        for (f in g.frames) if (f.toSite == null && g.points.any { it.frameId == f.id }) out += "${f.name}: chưa căn chỉnh, chưa ghép vào công trình"
        for (c in p.closures) out += "Khép vòng tại ${c.pointCode}: lệch ${Fmt.length(c.deviationM, LengthUnit.CM)}" + (if (c.routeM > 0) " trên tuyến ${Fmt.length(c.routeM)}" else "")
        for (ph in p.photos) if (ph.kind == PhotoKind.REFERENCE) out += "Ảnh ${ph.code}: ảnh tham khảo, không dùng để đọc kích thước"
        return out
    }
}
