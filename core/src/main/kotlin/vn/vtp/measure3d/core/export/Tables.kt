package vn.vtp.measure3d.core.export

import vn.vtp.measure3d.core.model.DimRole
import vn.vtp.measure3d.core.model.FaceCheck
import vn.vtp.measure3d.core.model.Photo
import vn.vtp.measure3d.core.model.Project
import java.math.BigDecimal
import java.math.RoundingMode

/** Phạm vi người dùng chọn trước khi xuất. */
data class ExportSelection(
    /** null: mọi khu vực. Phần tử null trong tập: các đối tượng chưa xếp nhóm. */
    val zones: Set<String?>? = null,
    val includeCheck: Boolean = true,
    /** Chỉ ảnh có tên trong đây và đã được duyệt chia sẻ mới xuất hiện trong tệp. */
    val photos: Set<String> = emptySet(),
    val texturedModel: Boolean = false,
)

const val DISCLAIMER = "Số đo AR phục vụ khảo sát sơ bộ. Cần đo đối chứng trước khi gia công, thi công hoặc nghiệm thu."
const val SYNTHETIC_TAG = "DỮ LIỆU GIẢ LẬP · KHÔNG PHẢI KẾT QUẢ ĐO THỰC ĐỊA"

object ExportFilter {
    /** Thu gọn dự án đúng phạm vi đã chọn. Mọi trình xuất chỉ nhận bản này nên không thể lộ phần không chọn. */
    fun apply(p: Project, s: ExportSelection): Project {
        val g = p.geo
        fun inZone(z: String?) = s.zones == null || z in s.zones
        val aligned = g.frames.filter { it.toSite != null }.map { it.id }.toSet()
        val edges = g.edges.filter { e -> inZone(e.zoneId) && (s.includeCheck || !g.edgeStatus(e).needsCheck) }
        val eids = edges.map { it.id }.toSet()
        val faces = g.faces.filter { f ->
            inZone(f.zoneId) && (s.includeCheck || (FaceCheck.check(g, f)?.issues?.isEmpty() == true && g.faceEdges(f).all { it.id in eids }))
        }
        val usedPts = (edges.flatMap { listOf(it.a, it.b) } + faces.flatMap { f -> f.outer + f.openings.flatMap { it.loop } }).toSet()
        val points = g.points.filter { it.id in usedPts || (inZone(it.zoneId) && s.includeCheck && g.edges.none { e -> e.has(it.id) }) }
        val pids = points.map { it.id }.toSet(); val fids = faces.map { it.id }.toSet()
        val photos = p.photos.filter { it.id in s.photos && it.shareApproved }.map { ph ->
            ph.copy(dims = ph.dims.filter { d -> d.edgeId in eids || g.edge(d.edgeId) == null && s.includeCheck }, snapshot = emptyList(), note = ph.note)
        }
        val phIds = photos.map { it.id }.toSet()
        val geo = g.copy(
            points = points, edges = edges,
            faces = faces.map { f -> f.copy(textures = if (s.texturedModel) f.textures.filter { it.approved && it.photoId in phIds } else emptyList()) },
            chains = g.chains.filter { c -> c.points.all { it in pids } },
            solids = g.solids.filter { x -> x.faceIds.all { it in fids } },
            objects = g.objects.map { o -> o.copy(edgeIds = o.edgeIds.filter { it in eids }, faceIds = o.faceIds.filter { it in fids }, pointIds = o.pointIds.filter { it in pids }) }
                .filter { it.edgeIds.isNotEmpty() || it.faceIds.isNotEmpty() || it.pointIds.isNotEmpty() },
            zones = g.zones.filter { inZone(it.id) }, frames = g.frames.filter { f -> f.id in aligned || points.any { it.frameId == f.id } },
        )
        return p.copy(geo = geo, photos = photos, history = emptyList(), finals = emptyList(), coverPhotoId = p.coverPhotoId.takeIf { it in phIds },
            closures = p.closures.filter { it.pointId in pids })
    }
}

/** Bảng số liệu dùng chung cho CSV và PDF, để mã và giá trị luôn trùng nhau. */
object Tables {
    fun zoneName(p: Project, id: String?) = p.geo.zone(id)?.let { z -> listOf(z.level, z.room, z.name).filter { it.isNotBlank() }.distinct().joinToString(" / ") } ?: "Chưa xếp nhóm"
    fun photosOf(p: Project, edgeId: String): List<Photo> = p.photos.filter { ph -> ph.dims.any { it.edgeId == edgeId } }
}

object Csv {
    enum class Style(val sep: Char, val decimal: Char, val label: String) { VI(';', ',', "Excel tiếng Việt (dấu ; và dấu phẩy thập phân)"), EN(',', '.', "Chuẩn quốc tế (dấu , và dấu chấm thập phân)") }

    /** Ô chữ do người dùng nhập: vô hiệu hóa công thức bằng dấu nháy đơn đứng trước. */
    fun text(s: String): String {
        val clean = s.replace("\u0000", "")
        val t = clean.trimStart(' ', '\u00A0', '\u3000')
        val risky = clean.isNotEmpty() && (clean[0] in "\t\r\n" || t.isNotEmpty() && t[0] in "=+-@＝＋－＠\t\r")
        return if (risky) "'$clean" else clean
    }

    private fun row(st: Style, cells: List<Any?>) = cells.joinToString(st.sep.toString()) { c ->
        val s = when (c) {
            null -> ""
            is Double -> BigDecimal(c).setScale(4, RoundingMode.HALF_UP).let { if (it.signum() == 0) BigDecimal.ZERO.setScale(4) else it }.toPlainString().replace('.', st.decimal)
            is Int -> c.toString()
            else -> text(c.toString())
        }
        if (s.any { it == st.sep || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    private fun file(st: Style, p: Project, head: List<String>, rows: List<List<Any?>>): ByteArray {
        val foot = listOf(listOf<Any?>(), listOf(DISCLAIMER)) + if (p.synthetic) listOf(listOf(SYNTHETIC_TAG)) else emptyList()
        // Dấu BOM để Excel nhận UTF-8.
        return ("\uFEFF" + (listOf(head) + rows + foot).joinToString("\r\n") { row(st, it) } + "\r\n").toByteArray(Charsets.UTF_8)
    }

    fun edges(p: Project, st: Style = Style.VI): ByteArray {
        val g = p.geo
        return file(st, p, listOf("Mã đoạn", "Khu vực", "Đối tượng", "Điểm đầu", "Điểm cuối", "Loại kích thước", "Giá trị theo loại", "Chiều dài 3D", "Chiều dài ngang", "Chênh cao", "Góc nghiêng (độ)", "Đơn vị", "Số đối chứng", "Dụng cụ đối chứng", "Nguồn số đo", "Trạng thái", "Ảnh", "Ghi chú"),
            g.edges.map { e ->
                val m = g.metrics(e)
                listOf(g.code(e), Tables.zoneName(p, e.zoneId), g.objectOfEdge(e.id)?.title.orEmpty(), g.point(e.a)!!.code, g.point(e.b)!!.code, e.role.label, m?.let { e.role.value(it) }, m?.length3d, m?.horizontal, m?.dz,
                    m?.slope?.let(Math::toDegrees), "m", e.reference?.valueM, e.reference?.instrument.orEmpty(), g.edgeSource(e), g.edgeStatus(e).label, Tables.photosOf(p, e.id).joinToString(" ") { it.code }, listOf(e.name, e.note).filter { it.isNotBlank() }.joinToString(". "))
            })
    }

    fun points(p: Project, st: Style = Style.VI): ByteArray {
        val g = p.geo
        return file(st, p, listOf("Mã điểm", "Khu vực", "X", "Y", "Z", "Đơn vị", "Hệ tọa độ", "Nguồn số đo", "Ràng buộc", "Cảnh báo", "Tên", "Ghi chú"), g.points.map { q ->
            val s = g.site(q); val v = s ?: q.pos
            listOf(q.code, Tables.zoneName(p, q.zoneId), v.x, v.y, v.z, "m", if (s != null) "Công trình" else "${g.frameMap[q.frameId]?.name} (chưa căn chỉnh)", q.source.label, q.constraint.label, q.flags.joinToString("; ") { it.label }, q.name, q.note)
        })
    }

    fun faces(p: Project, st: Style = Style.VI): ByteArray {
        val g = p.geo
        return file(st, p, listOf("Mã mặt", "Khu vực", "Tên", "Các đỉnh", "Chu vi (m)", "Diện tích gộp (m²)", "Số ô mở", "Diện tích ô mở (m²)", "Diện tích còn lại (m²)", "Cảnh báo"), g.faces.map { f ->
            val r = FaceCheck.check(g, f)
            listOf(f.code, Tables.zoneName(p, f.zoneId), f.name.ifBlank { g.objectOfFace(f.id)?.title.orEmpty() }, f.outer.joinToString(" ") { g.point(it)!!.code }, r?.perimeter, r?.gross, f.openings.size, r?.openingArea, r?.net, r?.issues?.joinToString("; ") { it.text } ?: "Chưa căn chỉnh")
        })
    }

    fun measureLabel(r: DimRole) = r.label
}
