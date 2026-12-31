package vn.vtp.measure3d.core.model

import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Quat
import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import java.util.UUID
import kotlin.math.atan2

/** Điểm chuẩn bị chốt, tọa độ trong khu vực đo đang mở. */
data class Placement(
    val pos: Vec3,
    val source: PointSource = PointSource.MEASURED,
    val hit: HitKind = HitKind.NONE,
    val constraint: ConstraintKind = ConstraintKind.FREE,
    val rawPos: Vec3 = pos,
    val flags: List<Flag> = emptyList(),
    val spreadM: Double? = null,
    val cameraDistanceM: Double? = null,
    val clusterId: String? = null,
)

data class FaceProposal(val loop: List<String>, val report: FaceReport, val closingEdgeExists: Boolean)

/** Những gì thay đổi nếu sửa hoặc xóa một điểm; hiển thị để người dùng xác nhận trước. */
data class Impact(val edges: List<Edge>, val faces: List<Face>, val solids: List<Solid>, val photos: List<Photo>) {
    val shared get() = edges.size > 1 || faces.isNotEmpty()
}

class EditException(message: String) : Exception(message)

/**
 * Mọi thay đổi của dự án đi qua đây. Trạng thái bất biến nên Hoàn tác chỉ là quay lại bản trước.
 * Ảnh chụp, lịch sử và số đo khép vòng không bị Hoàn tác xóa mất.
 */
class Editor(
    project: Project,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val onChange: (Project) -> Unit = {},
) {
    var project: Project = project
        private set
    private val undoStack = ArrayDeque<Pair<String, Geo>>()
    private val redoStack = ArrayDeque<Pair<String, Geo>>()
    val geo get() = project.geo
    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()
    val undoLabel get() = undoStack.lastOrNull()?.first

    private fun commit(p: Project, log: String?) {
        project = p.copy(updatedAt = now(), history = if (log == null) p.history else p.history + HistoryEntry(now(), log))
        onChange(project)
    }

    private fun edit(label: String, g: Geo) {
        if (g == geo) return
        undoStack.addLast(label to geo)
        if (undoStack.size > 200) undoStack.removeFirst()
        redoStack.clear()
        commit(project.copy(geo = g.copy(rev = maxRev() + 1)), label)
    }

    private fun maxRev() = maxOf(geo.rev, undoStack.maxOfOrNull { it.second.rev } ?: 0, redoStack.maxOfOrNull { it.second.rev } ?: 0)

    fun undo(): String? = step(undoStack, redoStack, "Hoàn tác")
    fun redo(): String? = step(redoStack, undoStack, "Làm lại")

    private fun step(from: ArrayDeque<Pair<String, Geo>>, to: ArrayDeque<Pair<String, Geo>>, verb: String): String? {
        val (label, g) = from.removeLastOrNull() ?: return null
        to.addLast(label to geo)
        // Phiên bản hình học luôn tăng để ảnh và bề mặt phủ biết mình đã cũ.
        val rev = maxOf(maxRev(), g.rev) + 1
        commit(project.copy(geo = g.copy(rev = rev)), "$verb: $label")
        return label
    }

    // ---------- Mã đối chiếu ----------

    /** A…Z, A1…Z1, A2… */
    private fun pointCodeAt(i: Int) = ('A' + i % 26).toString() + if (i >= 26) (i / 26).toString() else ""
    private fun indexOfCode(c: String): Int = ((c.drop(1).toIntOrNull() ?: 0) * 26 + (c[0] - 'A')).takeIf { pointCodeAt(it) == c } ?: -1

    /** Không dùng lại mã đã xuất hiện trong ảnh, kể cả khi điểm đã bị xóa, để ảnh cũ không trỏ nhầm. */
    private fun nextPointCode(): String {
        val used = geo.points.map { it.code } + project.photos.flatMap { p -> p.snapshot.map { it.code } } + project.finals.flatMap { f -> f.geo.points.map { it.code } }
        return pointCodeAt((used.maxOfOrNull(::indexOfCode) ?: -1) + 1)
    }

    private fun nextCode(prefix: String, used: List<String>): String =
        prefix + ((used.mapNotNull { it.removePrefix(prefix).toIntOrNull().takeIf { _ -> it.startsWith(prefix) } }.maxOrNull() ?: 0) + 1).toString().padStart(2, '0')

    fun nextObjectCode(t: ObjectType) = nextCode(t.prefix, geo.objects.map { it.code } + project.photos.flatMap { p -> p.dims.map { it.objectTitle.substringAfterLast(' ') } })

    // ---------- Khu vực đo và nhóm ----------

    /** Mở khu vực tọa độ mới. Khu vực đầu tiên là gốc công trình; các khu vực sau chờ căn chỉnh. */
    fun startFrame(name: String): String {
        val f = Frame(newId(), name, if (geo.frames.isEmpty()) Rigid.ID else null)
        edit("Mở khu vực đo $name", geo.copy(frames = geo.frames + f, activeFrame = f.id, activePoint = null, activeChain = null))
        return f.id
    }

    /** Chọn lại khu vực cũ sau khi đã định vị khớp với nó. */
    fun useFrame(id: String) = edit("Đo tiếp trong ${geo.frameMap[id]?.name}", geo.copy(activeFrame = id, activePoint = null, activeChain = null))

    fun addZone(name: String, level: String = "", room: String = ""): String {
        val z = Zone(newId(), nextCode("KV", geo.zones.map { it.code }), name, level, room)
        edit("Thêm nhóm ${z.code}", geo.copy(zones = geo.zones + z, activeZone = z.id))
        return z.id
    }

    fun updateZone(z: Zone) = edit("Sửa nhóm ${z.code}", geo.copy(zones = geo.zones.map { if (it.id == z.id) z else it }))
    fun setActiveZone(id: String?) = edit("Chọn nhóm", geo.copy(activeZone = id))

    fun assignZone(zoneId: String?, points: Set<String> = emptySet(), edges: Set<String> = emptySet(), faces: Set<String> = emptySet(), objects: Set<String> = emptySet()) =
        edit("Xếp nhóm", geo.copy(
            points = geo.points.map { if (it.id in points) it.copy(zoneId = zoneId) else it },
            edges = geo.edges.map { if (it.id in edges) it.copy(zoneId = zoneId) else it },
            faces = geo.faces.map { if (it.id in faces) it.copy(zoneId = zoneId) else it },
            objects = geo.objects.map { if (it.id in objects) it.copy(zoneId = zoneId) else it },
        ))

    // ---------- Đặt điểm, ngắt nét, rẽ nhánh ----------

    fun place(p: Placement): String {
        if (!p.pos.finite) throw EditException("Tọa độ không hợp lệ, chưa chốt điểm")
        var g = geo
        if (g.activeFrame == null) {
            val f = Frame(newId(), "Khu vực đo 1", if (g.frames.isEmpty()) Rigid.ID else null)
            g = g.copy(frames = g.frames + f, activeFrame = f.id)
        }
        val from = g.activePoint
        if (from != null && g.pointMap[from]?.let { it.frameId == g.activeFrame && it.pos.dist(p.pos) < 1e-6 } == true)
            throw EditException("Điểm mới trùng vị trí điểm trước, chưa chốt")
        val pt = Point(newId(), nextPointCode(), g.activeFrame!!, p.pos, p.rawPos, p.source, p.hit, p.constraint, p.flags.distinct(), p.spreadM, p.cameraDistanceM, p.clusterId, g.activeZone, createdAt = now())
        // Điểm đầu tiên của công trình là gốc tọa độ (0, 0, 0).
        if (g.originPoint == null && g.points.isEmpty()) {
            g = g.copy(originPoint = pt.id, frames = g.frames.map { if (it.id == pt.frameId && it.toSite != null) it.copy(toSite = Rigid(it.toSite.q, -it.toSite.rotate(pt.pos))) else it })
        }
        edit("Đặt điểm ${pt.code}", extend(g.copy(points = g.points + pt), pt.id))
        return pt.id
    }

    /** Nối điểm đang chọn tới một đỉnh đã có. Không tạo điểm mới. Khi chưa có điểm đang chọn thì bắt đầu từ đỉnh đó. */
    fun placeExisting(pointId: String) {
        val code = geo.point(pointId)?.code ?: throw EditException("Không tìm thấy đỉnh")
        val from = geo.activePoint ?: return continueFrom(pointId)
        if (from == pointId) throw EditException("Đây chính là điểm đang chọn")
        if (geo.commonCoords(listOf(from, pointId)) == null) throw EditException("Hai điểm thuộc hai khu vực chưa căn chỉnh, không thể nối")
        edit("Nối tới $code", extend(geo, pointId))
    }

    /** Thêm đỉnh vào chuỗi hiện hành, hoặc mở chuỗi mới khi rẽ nhánh từ giữa tuyến. */
    private fun extend(g: Geo, pointId: String): Geo {
        val from = g.activePoint ?: Chain(newId(), listOf(pointId), g.activeZone).let { return g.copy(chains = g.chains + it, activeChain = it.id, activePoint = pointId) }
        val edges = if (g.edgeBetween(from, pointId) == null) g.edges + Edge(newId(), from, pointId, zoneId = g.activeZone) else g.edges
        val cur = g.chains.firstOrNull { it.id == g.activeChain }
        return if (cur != null && cur.points.last() == from)
            g.copy(edges = edges, chains = g.chains.map { if (it.id == cur.id) it.copy(points = it.points + pointId) else it }, activePoint = pointId)
        else Chain(newId(), listOf(from, pointId), g.activeZone).let { g.copy(edges = edges, chains = g.chains + it, activeChain = it.id, activePoint = pointId) }
    }

    /** Ngắt nét: giữ nguyên dữ liệu, chờ điểm đầu mới. */
    fun penUp() = edit("Ngắt nét", geo.copy(activePoint = null, activeChain = null))

    /** Nối từ điểm cũ. Nếu điểm là cuối một chuỗi hở thì đo tiếp chuỗi đó, ngược lại sẽ rẽ nhánh. */
    fun continueFrom(pointId: String) {
        val p = geo.point(pointId) ?: throw EditException("Không tìm thấy đỉnh")
        if (p.frameId != geo.activeFrame && geo.commonCoords(listOfNotNull(pointId, geo.points.firstOrNull { it.frameId == geo.activeFrame }?.id)) == null)
            throw EditException("Điểm ${p.code} thuộc khu vực chưa căn chỉnh với khu vực đang đo")
        val chain = geo.chains.firstOrNull { it.points.last() == pointId }
        edit("Nối từ điểm ${p.code}", geo.copy(activePoint = pointId, activeChain = chain?.id))
    }

    // ---------- Khép mặt ----------

    /**
     * Đường bao từ điểm đang chọn quay về [target]. Ưu tiên đi ngược chuỗi hiện hành, nên chỉ lấy phần
     * tuyến từ [target] trở đi (AB nằm ngoài mặt BCDE). Nếu [target] ở nhánh khác thì đi theo các cạnh đã đo.
     */
    fun proposeFace(target: String): FaceProposal {
        val last = geo.activePoint ?: throw EditException("Chọn điểm cuối của phần cần khép trước")
        if (last == target) throw EditException("Chọn đỉnh đầu khác với điểm đang chọn")
        val pts = geo.chains.firstOrNull { it.id == geo.activeChain }?.points.orEmpty()
        val i = pts.dropLast(1).lastIndexOf(target)
        val loop = if (i >= 0 && pts.last() == last) pts.subList(i, pts.size)
        else route(target, last) ?: throw EditException("Không có tuyến đo nối hai điểm này")
        if (loop.size < 3) throw EditException("Mặt cần ít nhất 3 đỉnh")
        if (loop.toSet().size != loop.size) throw EditException("Tuyến đi qua một đỉnh hai lần, hãy chọn phần tuyến khác")
        return proposal(loop)
    }

    fun proposal(loop: List<String>): FaceProposal {
        val c = geo.commonCoords(loop) ?: throw EditException("Các đỉnh thuộc nhiều khu vực chưa căn chỉnh")
        return FaceProposal(loop, FaceCheck.check(c), geo.edgeBetween(loop.last(), loop.first()) != null)
    }

    /** Đường ngắn nhất theo số cạnh, bỏ qua cạnh nối trực tiếp hai đầu. */
    private fun route(from: String, to: String): List<String>? {
        val prev = HashMap<String, String?>(); prev[from] = null
        val q = ArrayDeque(listOf(from))
        while (q.isNotEmpty()) {
            val p = q.removeFirst()
            if (p == to) return generateSequence(p) { prev[it] }.toList().reversed()
            for (e in geo.edges) if (e.has(p) && !e.joins(from, to)) (if (e.a == p) e.b else e.a).let { if (it !in prev) { prev[it] = p; q += it } }
        }
        return null
    }

    fun confirmFace(pr: FaceProposal, name: String = ""): String {
        if (!pr.report.valid) throw EditException(pr.report.issues.first { it.blocking }.text)
        val key = pr.loop.toSet()
        if (geo.faces.any { it.outer.toSet() == key }) throw EditException("Mặt này đã có")
        val f = Face(newId(), nextCode("M", geo.faces.map { it.code }), pr.loop, name = name, zoneId = geo.activeZone)
        val edges = geo.edges + pr.loop.indices.map { pr.loop[it] to pr.loop[(it + 1) % pr.loop.size] }
            .filter { (a, b) -> geo.edgeBetween(a, b) == null }.map { (a, b) -> Edge(newId(), a, b, zoneId = geo.activeZone, derived = true) }
        edit("Khép mặt ${f.code} (${pr.loop.joinToString("") { geo.point(it)!!.code }})", geo.copy(faces = geo.faces + f, edges = edges))
        return f.id
    }

    /** Ô mở theo kích thước nhập tay: cách đỉnh đầu [offset] m dọc cạnh đáy, bệ cao [sill] m. */
    fun addOpeningBySize(faceId: String, offset: Double, sill: Double, width: Double, height: Double, name: String = ""): String {
        if (width <= 0 || height <= 0) throw EditException("Kích thước ô mở phải lớn hơn 0")
        val f = geo.face(faceId) ?: throw EditException("Không tìm thấy mặt")
        val pl = FaceCheck.check(geo, f)?.plane ?: throw EditException("Mặt chưa hợp lệ")
        val pts = f.outer.map { pl.to2d(geo.commonCoords(f.outer)!![f.outer.indexOf(it)]) }
        val x0 = pts.minOf { it.x }; val y0 = pts.minOf { it.y }
        val c = listOf(Vec2(x0 + offset, y0 + sill), Vec2(x0 + offset + width, y0 + sill), Vec2(x0 + offset + width, y0 + sill + height), Vec2(x0 + offset, y0 + sill + height))
        return addOpening(faceId, c.map { pl.to3d(it) }, PointSource.MANUAL, name)
    }

    /** Ô mở từ các điểm trong hệ tọa độ của mặt (hệ công trình nếu đã căn chỉnh). Từ chối nếu nằm ngoài hoặc chồng lên ô khác. */
    fun addOpening(faceId: String, corners: List<Vec3>, source: PointSource = PointSource.MEASURED, name: String = ""): String {
        val f = geo.face(faceId) ?: throw EditException("Không tìm thấy mặt")
        val frame = geo.frameMap.getValue(geo.point(f.outer[0])!!.frameId)
        val inv = frame.toSite?.inverse() ?: Rigid.ID
        var g = geo
        val ids = corners.map { c ->
            val used = g.points.map { it.code } + project.photos.flatMap { p -> p.snapshot.map { it.code } }
            val pt = Point(newId(), pointCodeAt((used.maxOfOrNull(::indexOfCode) ?: -1) + 1), frame.id, inv.apply(c), source = source, zoneId = f.zoneId, createdAt = now())
            g = g.copy(points = g.points + pt); pt.id
        }
        return attachOpening(g, f, ids, name)
    }

    fun addOpeningFromPoints(faceId: String, loop: List<String>, name: String = "") =
        attachOpening(geo, geo.face(faceId) ?: throw EditException("Không tìm thấy mặt"), loop, name)

    private fun attachOpening(g0: Geo, f: Face, loop: List<String>, name: String): String {
        val code = nextCode("O", g0.faces.flatMap { x -> x.openings.map { it.code } })
        val op = Opening(newId(), code, loop, name)
        val nf = f.copy(openings = f.openings + op, rev = f.rev + 1)
        var g = g0.copy(faces = g0.faces.map { if (it.id == f.id) nf else it })
        val r = FaceCheck.check(g, nf) ?: throw EditException("Ô mở thuộc khu vực chưa căn chỉnh")
        r.issues.firstOrNull { it.blocking }?.let { throw EditException(it.text) }
        for (i in loop.indices) { val a = loop[i]; val b = loop[(i + 1) % loop.size]; if (g.edgeBetween(a, b) == null) g = g.copy(edges = g.edges + Edge(newId(), a, b, zoneId = f.zoneId, derived = true)) }
        edit("Thêm ô mở $code trên mặt ${f.code}", g)
        return op.id
    }

    fun removeOpening(faceId: String, openingId: String) = edit("Bỏ ô mở", geo.copy(faces = geo.faces.map { f -> if (f.id == faceId) f.copy(openings = f.openings.filter { it.id != openingId }, rev = f.rev + 1) else f }))

    fun addSolid(faceIds: List<String>, name: String = ""): String {
        val r = SolidCheck.check(geo, faceIds.mapNotNull { geo.face(it) })
        if (!r.closed) throw EditException(r.issues.joinToString(". "))
        val s = Solid(newId(), nextCode("KH", geo.solids.map { it.code }), faceIds, name)
        edit("Tạo khối ${s.code}", geo.copy(solids = geo.solids + s))
        return s.id
    }

    // ---------- Sửa, xóa ----------

    fun impact(pointId: String): Impact {
        val e = geo.edges.filter { it.has(pointId) }
        val f = geo.faces.filter { x -> pointId in x.outer || x.openings.any { pointId in it.loop } }
        val ids = e.map { it.id }.toSet()
        return Impact(e, f, geo.solids.filter { s -> f.any { it.id in s.faceIds } }, project.photos.filter { p -> p.dims.any { it.edgeId in ids } })
    }

    /** Đo lại hoặc dịch điểm; các cạnh và mặt dùng chung cập nhật cùng lúc. [pos] theo khu vực đo của điểm. */
    fun movePoint(pointId: String, p: Placement, reason: String) {
        val old = geo.point(pointId) ?: throw EditException("Không tìm thấy điểm")
        if (!p.pos.finite) throw EditException("Tọa độ không hợp lệ")
        val moved = old.copy(
            pos = p.pos, rawPos = if (p.source == PointSource.MEASURED) p.rawPos else old.rawPos, source = p.source, hit = p.hit, constraint = p.constraint,
            flags = p.flags.distinct(), spreadM = p.spreadM, cameraDistanceM = p.cameraDistanceM, clusterId = p.clusterId ?: old.clusterId, rev = old.rev + 1,
        )
        val touched = impact(pointId)
        val eids = touched.edges.map { it.id }.toSet(); val fids = touched.faces.map { it.id }.toSet()
        val d = old.pos.dist(p.pos)
        edit("$reason ${old.code}, dịch ${Fmt.length(d, LengthUnit.CM)}", geo.copy(
            points = geo.points.map { if (it.id == pointId) moved else it },
            edges = geo.edges.map { if (it.id in eids) it.copy(rev = it.rev + 1, needsRemeasure = false) else it },
            // Bề mặt đã phủ ảnh theo hình cũ phải được duyệt lại.
            faces = geo.faces.map { f -> if (f.id in fids) f.copy(rev = f.rev + 1, textures = f.textures.map { it.copy(approved = false) }) else f },
        ))
    }

    /**
     * Nhận vị trí ARCore đã tinh chỉnh cho nhiều đỉnh trong một bước, hoàn tác được. Số đo gốc vẫn nằm ở rawPos.
     * Đỉnh dựng theo ràng buộc dời cùng đỉnh gốc của nó để giữ nguyên quan hệ đứng, ngang.
     */
    fun refinePoints(pos: Map<String, Vec3>) {
        val shift = pos.mapNotNull { (id, p) -> geo.point(id)?.let { id to p - it.pos } }.toMap().toMutableMap()
        for (q in geo.points) if (q.id !in shift && q.source == PointSource.CONSTRAINED) geo.edges.firstOrNull { e -> e.has(q.id) && (if (e.a == q.id) e.b else e.a) in shift }?.let { e -> shift[q.id] = shift.getValue(if (e.a == q.id) e.b else e.a) }
        if (shift.isEmpty()) return
        val eids = geo.edges.filter { it.a in shift || it.b in shift }.map { it.id }.toSet()
        edit("Tinh chỉnh ${shift.size} điểm theo mốc, lớn nhất ${Fmt.length(shift.values.maxOf { it.len }, LengthUnit.CM)}", geo.copy(
            points = geo.points.map { q -> shift[q.id]?.let { q.copy(pos = q.pos + it, rev = q.rev + 1) } ?: q },
            edges = geo.edges.map { if (it.id in eids) it.copy(rev = it.rev + 1) else it },
            faces = geo.faces.map { f -> if (f.outer.any { it in shift }) f.copy(rev = f.rev + 1, textures = f.textures.map { it.copy(approved = false) }) else f },
        ))
    }

    /** Ghi lại việc căn nét vẽ về chỗ thật. Hình học không đổi. */
    fun logReseat(code: String, offM: Double) = commit(project, "Căn lại nét vẽ tại $code, dời ${Fmt.length(offM, LengthUnit.CM)}. Số đo không đổi")

    fun deletePoint(pointId: String) {
        val p = geo.point(pointId) ?: return
        val dead = geo.edges.filter { it.has(pointId) }.map { it.id }.toSet()
        val faces = geo.faces.filter { pointId !in it.outer }.map { f -> f.copy(openings = f.openings.filter { pointId !in it.loop }) }
        edit("Xóa điểm ${p.code}", prune(geo.copy(
            points = geo.points.filter { it.id != pointId }, edges = geo.edges.filter { it.id !in dead }, faces = faces,
            chains = geo.chains.flatMap { splitAt(it) { a, b -> a == pointId || b == pointId } }.map { c -> c.copy(points = c.points.filter { it != pointId }) }.filter { it.points.isNotEmpty() },
            activePoint = geo.activePoint.takeIf { it != pointId },
        )))
    }

    fun deleteEdge(edgeId: String) {
        val e = geo.edge(edgeId) ?: return
        val users = geo.faces.filter { f -> geo.faceEdges(f).any { it.id == edgeId } }
        if (users.isNotEmpty()) throw EditException("Cạnh ${geo.code(e)} đang thuộc mặt ${users.joinToString { it.code }}. Hãy xóa mặt trước")
        val split = geo.chains.flatMap { splitAt(it) { a, b -> e.joins(a, b) } }
        val used = split.flatMap { it.points }.toSet() + geo.edges.filter { it.id != edgeId }.flatMap { listOf(it.a, it.b) }
        edit("Xóa đoạn ${geo.code(e)}", prune(geo.copy(
            edges = geo.edges.filter { it.id != edgeId },
            chains = split.filter { it.points.size > 1 || geo.edges.none { x -> x.id != edgeId && x.has(it.points[0]) } },
            points = geo.points.filter { it.id in used },
        )))
    }

    fun deleteFace(faceId: String) {
        val f = geo.face(faceId) ?: return
        edit("Xóa mặt ${f.code}", prune(geo.copy(faces = geo.faces.filter { it.id != faceId })))
    }

    private fun splitAt(c: Chain, cut: (String, String) -> Boolean): List<Chain> {
        val out = ArrayList<MutableList<String>>(); out += mutableListOf(c.points[0])
        for ((a, b) in c.points.zipWithNext()) if (cut(a, b)) out += mutableListOf(b) else out.last() += b
        return if (out.size == 1) listOf(c) else out.mapIndexed { i, p -> Chain(if (i == out.lastIndex) c.id else newId(), p, c.zoneId) }
    }

    /** Gỡ tham chiếu tới những thứ không còn tồn tại. */
    private fun prune(g: Geo): Geo {
        val e = g.edges.map { it.id }.toSet(); val f = g.faces.map { it.id }.toSet(); val p = g.points.map { it.id }.toSet()
        return g.copy(
            objects = g.objects.map { o -> o.copy(edgeIds = o.edgeIds.filter { it in e }, faceIds = o.faceIds.filter { it in f }, pointIds = o.pointIds.filter { it in p }) },
            solids = g.solids.filter { s -> s.faceIds.all { it in f } },
            activeChain = g.activeChain.takeIf { id -> g.chains.any { it.id == id && it.points.last() == g.activePoint } },
            activePoint = g.activePoint.takeIf { it in p }, xAxisEdge = g.xAxisEdge.takeIf { it in e }, originPoint = g.originPoint.takeIf { it in p },
        )
    }

    fun updateEdge(id: String, label: String = "Sửa đoạn", f: (Edge) -> Edge) {
        val e = geo.edge(id) ?: return
        edit("$label ${geo.code(e)}", geo.copy(edges = geo.edges.map { if (it.id == id) f(it) else it }))
    }

    fun updatePointInfo(id: String, name: String, note: String) =
        edit("Đổi tên điểm ${geo.point(id)?.code}", geo.copy(points = geo.points.map { if (it.id == id) it.copy(name = name, note = note) else it }))

    fun updateFace(id: String, label: String = "Sửa mặt", f: (Face) -> Face) = edit("$label ${geo.face(id)?.code}", geo.copy(faces = geo.faces.map { if (it.id == id) f(it) else it }))

    // ---------- Đối tượng ----------

    fun addObject(type: ObjectType, edges: List<String> = emptyList(), faces: List<String> = emptyList(), points: List<String> = emptyList(), name: String = ""): String {
        val o = SiteObject(newId(), nextObjectCode(type), type, name, geo.activeZone, edges, faces, points)
        edit("Tạo ${o.title}", geo.copy(objects = geo.objects + o))
        return o.id
    }

    fun updateObject(id: String, f: (SiteObject) -> SiteObject) = edit("Sửa ${geo.obj(id)?.title}", geo.copy(objects = geo.objects.map { if (it.id == id) f(it) else it }))
    fun deleteObject(id: String) = edit("Xóa ${geo.obj(id)?.title}, giữ hình học", geo.copy(objects = geo.objects.filter { it.id != id }))

    // ---------- Đối chứng và hiệu chỉnh ----------

    fun setReference(edgeId: String, valueM: Double, instrument: String) {
        if (!(valueM > 0) || !valueM.isFinite()) throw EditException("Chiều dài đối chứng phải lớn hơn 0")
        updateEdge(edgeId, "Nhập số đối chứng cho đoạn") { it.copy(reference = Reference(valueM, instrument, now())) }
    }

    fun addRepeat(edgeId: String, valueM: Double, note: String = "") = updateEdge(edgeId, "Đo lặp đoạn") { it.copy(repeats = it.repeats + Repeat(valueM, now(), note)) }

    /**
     * Vị trí mới của đầu [moveEnd] để đoạn đạt đúng số đối chứng, giữ nguyên phương đã đo.
     * Chỉ là bản xem trước; hình học chỉ đổi khi gọi [applyReference].
     */
    fun previewReference(edgeId: String, moveEnd: String): Vec3 {
        val e = geo.edge(edgeId) ?: throw EditException("Không tìm thấy đoạn")
        val ref = e.reference ?: throw EditException("Đoạn chưa có số đối chứng")
        val fixed = geo.point(if (e.a == moveEnd) e.b else e.a)!!; val moving = geo.point(moveEnd)!!
        if (fixed.frameId != moving.frameId) throw EditException("Hai đầu thuộc hai khu vực đo, không hiệu chỉnh trực tiếp được")
        val m = geo.metrics(e)!!
        val cur = e.role.value(m)
        if (cur < 1e-6) throw EditException("Đoạn dài bằng 0, không xác định được phương")
        val d = moving.pos - fixed.pos
        val k = ref.valueM / cur
        return fixed.pos + when (e.role.measure) {
            DimRole.Measure.LENGTH_3D -> d * k
            DimRole.Measure.HORIZONTAL -> Vec3(d.x * k, d.y * k, d.z)
            DimRole.Measure.HEIGHT -> Vec3(d.x, d.y, d.z * k)
        }
    }

    fun applyReference(edgeId: String, moveEnd: String) =
        movePoint(moveEnd, Placement(previewReference(edgeId, moveEnd), PointSource.CORRECTED), "Hiệu chỉnh theo số đối chứng điểm")

    /** Ghi độ lệch khép vòng từ một lần đo độc lập. Không đổi hình học và không bắt dính vào mốc. */
    fun addClosure(pointId: String, measured: Vec3, routeM: Double, note: String = ""): ClosureCheck {
        val p = geo.point(pointId) ?: throw EditException("Không tìm thấy mốc")
        val c = ClosureCheck(newId(), now(), pointId, p.code, p.pos, measured, routeM, note)
        commit(project.copy(closures = project.closures + c), "Đo khép vòng tại ${p.code}: lệch ${Fmt.length(c.deviationM, LengthUnit.CM)}")
        return c
    }

    // ---------- Hệ trục và căn chỉnh ----------

    private fun transformSite(g: Geo, t: Rigid) = g.copy(frames = g.frames.map { f -> if (f.toSite == null) f else f.copy(toSite = t * f.toSite) })

    fun setOrigin(pointId: String) {
        val s = geo.site(pointId) ?: throw EditException("Điểm thuộc khu vực chưa căn chỉnh")
        edit("Chọn ${geo.point(pointId)!!.code} làm gốc tọa độ", transformSite(geo, Rigid(Quat.ID, -s)).copy(originPoint = pointId))
    }

    /** Hướng X theo hình chiếu ngang của cạnh. Quay quanh trọng lực và quanh gốc nên mọi chiều dài giữ nguyên. */
    fun setXAxis(edgeId: String) {
        val e = geo.edge(edgeId) ?: return
        val a = geo.site(e.a); val b = geo.site(e.b)
        if (a == null || b == null) throw EditException("Cạnh thuộc khu vực chưa căn chỉnh")
        val d = b - a
        if (kotlin.math.hypot(d.x, d.y) < 0.05) throw EditException("Cạnh gần như thẳng đứng, không dùng làm trục X được")
        edit("Chọn ${geo.code(e)} làm trục X", transformSite(geo, Rigid(Quat.aboutZ(-atan2(d.y, d.x)), Vec3.ZERO)).copy(xAxisEdge = edgeId))
    }

    fun applyAlignment(frameId: String, toSite: Rigid, record: AlignmentRecord) =
        edit("Căn chỉnh ${geo.frameMap[frameId]?.name}", geo.copy(frames = geo.frames.map { if (it.id == frameId) it.copy(toSite = toSite, alignment = record.copy(at = now())) else it }))

    // ---------- Ảnh ----------

    fun nextPhotoCode() = nextCode("P", project.photos.map { it.code } + project.history.mapNotNull { Regex("ảnh (P\\d+)").find(it.text)?.groupValues?.get(1) })
    fun addPhoto(p: Photo) = commit(project.copy(photos = project.photos + p), "Chụp ảnh ${p.code}")
    fun updatePhoto(id: String, log: String? = null, f: (Photo) -> Photo) = commit(project.copy(photos = project.photos.map { if (it.id == id) f(it) else it }), log)

    /** Xóa ảnh không đụng tới số đo; bề mặt phủ từ ảnh này bị gỡ. Trả về ảnh để nơi gọi xóa tệp. */
    fun deletePhoto(id: String): Photo? {
        val p = project.photo(id) ?: return null
        fun Geo.without() = copy(faces = faces.map { f -> f.copy(textures = f.textures.filter { it.photoId != id }) })
        listOf(undoStack, redoStack).forEach { s -> for (i in s.indices) s[i] = s[i].first to s[i].second.without() }
        commit(project.copy(photos = project.photos.filter { it.id != id }, geo = geo.without(), coverPhotoId = project.coverPhotoId.takeIf { it != id }), "Xóa ảnh ${p.code}")
        return p
    }

    // ---------- Dự án ----------

    fun updateInfo(log: String, f: (Project) -> Project) = commit(f(project).copy(id = project.id, geo = geo), log)

    /** Lưu một phiên bản hoàn tất. Đường hở giữ nguyên, dự án vẫn sửa tiếp được. */
    fun finalize(): FinalVersion {
        val v = FinalVersion((project.finals.maxOfOrNull { it.no } ?: 0) + 1, now(), geo.copy(activePoint = null, activeChain = null), project.photos.map { it.id })
        commit(project.copy(finals = project.finals + v), "Hoàn tất dự án, phiên bản ${v.no}")
        return v
    }

    fun restoreFinal(no: Int) { project.finals.firstOrNull { it.no == no }?.let { edit("Mở lại phiên bản $no", it.geo) } }
}
