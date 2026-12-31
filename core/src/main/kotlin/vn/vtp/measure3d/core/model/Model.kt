package vn.vtp.measure3d.core.model

import kotlinx.serialization.Serializable
import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.SegmentMetrics
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3

enum class PointSource(val label: String) {
    MEASURED("Đo AR"),
    CONSTRAINED("Chiếu theo ràng buộc"),
    MANUAL("Nhập tay"),
    CORRECTED("Hiệu chỉnh theo đối chứng"),
}

enum class HitKind(val label: String) {
    DEPTH("Độ sâu"), PLANE("Mặt phẳng"), FEATURE("Điểm đặc trưng"), NONE("Không có")
}

enum class ConstraintKind(val label: String) {
    FREE("Tự do 3D"), VERTICAL("Phương đứng"), HORIZONTAL("Phương ngang"), PLANE("Bám mặt phẳng"), SNAP("Bắt dính đỉnh cũ")
}

/** Lý do khiến một điểm cần kiểm tra lại. */
enum class Flag(val label: String) {
    FAR("Ngắm xa, nên đo lại gần hơn"),
    UNSTABLE("Vị trí ngắm chưa đứng yên"),
    EDGE_JUMP("Tâm ngắm sát mép, có thể bắt nhầm nền phía sau"),
    FEATURE_ONLY("Chỉ dựa vào điểm đặc trưng, chưa có mặt phẳng hoặc độ sâu"),
    LOW_LIGHT("Thiếu sáng"),
    AFTER_RELOCATE("Đo ngay sau khi mất bám vị trí"),
    FAR_FROM_ANCHOR("Xa mốc neo kỹ thuật"),
    YOUNG_MAP("Máy chưa dịch chuyển đủ để biết đúng tỷ lệ"),
    DISAGREE("Độ sâu và mặt phẳng lệch nhau"),
}

/** Loại kích thước quyết định đại lượng nào được ghi lên ảnh và báo cáo. */
enum class DimRole(val label: String, val short: String, val measure: Measure) {
    LENGTH("Chiều dài", "Dài", Measure.LENGTH_3D),
    HEIGHT("Chiều cao", "Cao", Measure.HEIGHT),
    WIDTH("Chiều rộng", "Rộng", Measure.HORIZONTAL),
    CLEAR_WIDTH("Rộng thông thủy", "Rộng thông thủy", Measure.HORIZONTAL),
    CLEAR_HEIGHT("Cao thông thủy", "Cao thông thủy", Measure.HEIGHT),
    OVERALL_WIDTH("Rộng phủ bì", "Rộng phủ bì", Measure.HORIZONTAL),
    PILLAR_HEIGHT("Cao trụ", "Cao trụ", Measure.HEIGHT);

    enum class Measure { LENGTH_3D, HORIZONTAL, HEIGHT }

    fun value(m: SegmentMetrics) = when (measure) {
        Measure.LENGTH_3D -> m.length3d
        Measure.HORIZONTAL -> m.horizontal
        Measure.HEIGHT -> m.height
    }
}

enum class ObjectType(val label: String, val prefix: String) {
    COLUMN("Cột", "C"), WALL("Tường", "T"), GATE("Cổng", "G"), DOOR("Cửa", "D"), FLOOR("Nền", "N"),
    CEILING("Trần", "R"), YARD("Sân", "S"), BEAM("Dầm, đà", "B"), OTHER("Khác", "K")
}

/** Điểm lưu trong hệ tọa độ cục bộ của khu vực đo [frameId]. [rawPos] là số liệu gốc, không bao giờ bị ghi đè. */
@Serializable
data class Point(
    val id: String,
    val code: String,
    val frameId: String,
    val pos: Vec3,
    val rawPos: Vec3 = pos,
    val source: PointSource = PointSource.MEASURED,
    val hit: HitKind = HitKind.NONE,
    val constraint: ConstraintKind = ConstraintKind.FREE,
    val flags: List<Flag> = emptyList(),
    /** Độ tản mát của mẫu ngắm khi chốt. Chỉ dùng nội bộ, không phải sai số của phép đo. */
    val spreadM: Double? = null,
    val cameraDistanceM: Double? = null,
    val clusterId: String? = null,
    val zoneId: String? = null,
    val name: String = "",
    val note: String = "",
    val createdAt: Long = 0,
    val rev: Int = 1,
)

@Serializable
data class Reference(val valueM: Double, val instrument: String, val at: Long)

@Serializable
data class Repeat(val valueM: Double, val at: Long, val note: String = "")

@Serializable
data class Edge(
    val id: String,
    val a: String,
    val b: String,
    val role: DimRole = DimRole.LENGTH,
    val name: String = "",
    val note: String = "",
    val zoneId: String? = null,
    val reference: Reference? = null,
    val repeats: List<Repeat> = emptyList(),
    val needsRemeasure: Boolean = false,
    /** Cạnh do phép khép mặt sinh ra chứ không đo trực tiếp. */
    val derived: Boolean = false,
    val rev: Int = 1,
) {
    fun has(p: String) = a == p || b == p
    fun joins(p: String, q: String) = (a == p && b == q) || (a == q && b == p)
}

/** Chuỗi điểm có thứ tự. Cạnh giữa hai điểm liên tiếp luôn tồn tại trong [Geo.edges]. */
@Serializable
data class Chain(val id: String, val points: List<String>, val zoneId: String? = null)

@Serializable
data class Opening(val id: String, val code: String, val loop: List<String>, val name: String = "")

/** Phủ ảnh thật lên mặt. [corners] là vị trí các đỉnh đường bao trên ảnh do người dùng xác nhận. */
@Serializable
data class FaceTexture(
    val photoId: String,
    val corners: List<Vec2>,
    /** Độ lệch trung bình bình phương giữa đỉnh chiếu từ mô hình và đỉnh người dùng chỉ trên ảnh, tính bằng điểm ảnh. */
    val residualPx: Double,
    val approved: Boolean = false,
    val geoRev: Int = 0,
)

@Serializable
data class Face(
    val id: String,
    val code: String,
    val outer: List<String>,
    val openings: List<Opening> = emptyList(),
    val name: String = "",
    val zoneId: String? = null,
    val textures: List<FaceTexture> = emptyList(),
    val rev: Int = 1,
)

@Serializable
data class Solid(val id: String, val code: String, val faceIds: List<String>, val name: String = "")

@Serializable
data class SiteObject(
    val id: String,
    val code: String,
    val type: ObjectType,
    val name: String = "",
    val zoneId: String? = null,
    val edgeIds: List<String> = emptyList(),
    val faceIds: List<String> = emptyList(),
    val pointIds: List<String> = emptyList(),
    val note: String = "",
) {
    val title get() = "${type.label} $code"
}

@Serializable
data class Zone(val id: String, val code: String, val name: String, val level: String = "", val room: String = "")

@Serializable
data class AlignmentRecord(
    val at: Long,
    val pairs: List<Pair<String, String>>,
    val residualsM: List<Double>,
    val checkDeviationM: Double? = null,
    val note: String = "",
)

/** Một phiên tọa độ AR. [toSite] null nghĩa là "Chưa căn chỉnh": không được ghép vào công trình. */
@Serializable
data class Frame(val id: String, val name: String, val toSite: Rigid?, val alignment: AlignmentRecord? = null)

/** Phần hình học, là phần duy nhất chịu tác động của Hoàn tác và Làm lại. */
@Serializable
data class Geo(
    val points: List<Point> = emptyList(),
    val edges: List<Edge> = emptyList(),
    val chains: List<Chain> = emptyList(),
    val faces: List<Face> = emptyList(),
    val solids: List<Solid> = emptyList(),
    val objects: List<SiteObject> = emptyList(),
    val zones: List<Zone> = emptyList(),
    val frames: List<Frame> = emptyList(),
    val activePoint: String? = null,
    val activeChain: String? = null,
    val activeZone: String? = null,
    val activeFrame: String? = null,
    val originPoint: String? = null,
    val xAxisEdge: String? = null,
    val rev: Int = 0,
) {
    val pointMap: Map<String, Point> by lazy { points.associateBy { it.id } }
    val edgeMap: Map<String, Edge> by lazy { edges.associateBy { it.id } }
    val faceMap: Map<String, Face> by lazy { faces.associateBy { it.id } }
    val frameMap: Map<String, Frame> by lazy { frames.associateBy { it.id } }

    fun point(id: String) = pointMap[id]
    fun edge(id: String) = edgeMap[id]
    fun face(id: String) = faceMap[id]
    fun obj(id: String) = objects.firstOrNull { it.id == id }
    fun zone(id: String?) = zones.firstOrNull { it.id == id }
    fun edgeBetween(p: String, q: String) = edges.firstOrNull { it.joins(p, q) }
    fun aligned(p: Point) = frameMap[p.frameId]?.toSite != null

    /** Tọa độ công trình; null nếu khu vực chứa điểm chưa căn chỉnh. */
    fun site(p: Point): Vec3? = frameMap[p.frameId]?.toSite?.apply(p.pos)
    fun site(id: String): Vec3? = pointMap[id]?.let { site(it) }

    /** Hai điểm cùng một hệ tọa độ dùng chung được: cùng khu vực đo, hoặc đều đã căn chỉnh. */
    fun commonCoords(ids: List<String>): List<Vec3>? {
        val ps = ids.map { pointMap[it] ?: return null }
        if (ps.isEmpty()) return emptyList()
        return if (ps.all { it.frameId == ps[0].frameId }) ps.map { p -> frameMap[p.frameId]?.toSite?.apply(p.pos) ?: p.pos }
        else ps.map { site(it) ?: return null }
    }

    fun metrics(e: Edge): SegmentMetrics? = commonCoords(listOf(e.a, e.b))?.let { SegmentMetrics(it[0], it[1]) }
    fun value(e: Edge): Double? = metrics(e)?.let { e.role.value(it) }

    fun edgeCode(a: String, b: String): String {
        val p = pointMap[a]?.code ?: "?"; val q = pointMap[b]?.code ?: "?"
        return if (p.length == 1 && q.length == 1) p + q else "$p-$q"
    }
    fun code(e: Edge) = edgeCode(e.a, e.b)

    fun chainEdges(c: Chain): List<Edge> = c.points.zipWithNext().mapNotNull { (p, q) -> edgeBetween(p, q) }
    fun objectOfEdge(id: String) = objects.firstOrNull { id in it.edgeIds }
    fun objectOfFace(id: String) = objects.firstOrNull { id in it.faceIds }
    fun faceEdges(f: Face): List<Edge> = f.outer.indices.mapNotNull { edgeBetween(f.outer[it], f.outer[(it + 1) % f.outer.size]) }

    fun edgeSource(e: Edge): String {
        val s = listOfNotNull(pointMap[e.a]?.source, pointMap[e.b]?.source)
        return when {
            s.any { it == PointSource.CORRECTED } -> PointSource.CORRECTED.label
            s.any { it == PointSource.MANUAL } -> PointSource.MANUAL.label
            s.any { it == PointSource.CONSTRAINED } -> PointSource.CONSTRAINED.label
            else -> PointSource.MEASURED.label
        } + if (e.derived) " (cạnh khép)" else ""
    }

    fun edgeFlags(e: Edge): List<Flag> = listOfNotNull(pointMap[e.a], pointMap[e.b]).flatMap { it.flags }.distinct()

    fun edgeStatus(e: Edge): EdgeStatus = when {
        metrics(e) == null -> EdgeStatus.UNALIGNED
        metrics(e)!!.degenerate -> EdgeStatus.ZERO
        e.needsRemeasure -> EdgeStatus.REMEASURE
        e.reference != null -> EdgeStatus.REFERENCED
        edgeFlags(e).isNotEmpty() -> EdgeStatus.CHECK
        else -> EdgeStatus.UNVERIFIED
    }

    /** Đoạn dùng số chính xác hơn khi hai đầu đều nhập tay hoặc đã hiệu chỉnh theo thước. */
    fun precise(e: Edge) = listOfNotNull(pointMap[e.a], pointMap[e.b]).all { it.source == PointSource.MANUAL || it.source == PointSource.CORRECTED }
}

enum class EdgeStatus(val label: String, val needsCheck: Boolean) {
    UNVERIFIED("Chưa đối chứng", false),
    CHECK("Cần kiểm tra", true),
    REMEASURE("Cần đo lại", true),
    REFERENCED("Đã có số đối chứng", false),
    ZERO("Hai đầu trùng nhau", true),
    UNALIGNED("Chưa căn chỉnh", true),
}

// ---------- Ảnh ----------

enum class PhotoMode(val label: String) { OBJECT("Đối tượng đang đo"), MULTI("Nhiều đối tượng"), OVERVIEW("Toàn cảnh") }
enum class PhotoKind(val label: String) { DIMENSIONED("Ảnh kèm số đo"), REFERENCE("Ảnh tham khảo") }

/** Thông số nội tại theo điểm ảnh của ảnh cảm biến chưa xoay. */
@Serializable
data class Intrinsics(val fx: Double, val fy: Double, val cx: Double, val cy: Double, val width: Int, val height: Int)

/** Biến đổi affine từ điểm ảnh cảm biến sang điểm ảnh đã lưu: x' = a·x + b·y + c, y' = d·x + e·y + f. */
@Serializable
data class Affine(val a: Double, val b: Double, val c: Double, val d: Double, val e: Double, val f: Double) {
    fun apply(p: Vec2) = Vec2(a * p.x + b * p.y + c, d * p.x + e * p.y + f)
    fun inverse(): Affine {
        val k = a * e - b * d
        return Affine(e / k, -b / k, (b * f - c * e) / k, -d / k, a / k, (c * d - a * f) / k)
    }
    operator fun times(o: Affine) = Affine(
        a * o.a + b * o.d, a * o.b + b * o.e, a * o.c + b * o.f + c,
        d * o.a + e * o.d, d * o.b + e * o.e, d * o.c + e * o.f + f,
    )
    companion object {
        val ID = Affine(1.0, 0.0, 0.0, 0.0, 1.0, 0.0)
        fun scale(k: Double) = Affine(k, 0.0, 0.0, 0.0, k, 0.0)
        fun translate(x: Double, y: Double) = Affine(1.0, 0.0, x, 0.0, 1.0, y)
    }
}

/** Camera lúc chụp: tư thế trong hệ khu vực đo (trục camera x phải, y lên, −z hướng nhìn, theo ảnh cảm biến). */
@Serializable
data class PhotoCamera(val pose: Rigid, val intrinsics: Intrinsics, val toSaved: Affine)

enum class EndState(val label: String) {
    VISIBLE("Nhìn thấy"), OUTSIDE("Ngoài khung ảnh"), OCCLUDED("Bị che khuất"), UNCHECKED("Chưa kiểm tra được che khuất")
}

@Serializable
data class SnapPoint(val pointId: String, val code: String, val pos: Vec3, val rev: Int, val state: EndState = EndState.UNCHECKED)

@Serializable
data class PhotoDim(
    val id: String,
    val edgeId: String,
    val edgeCode: String,
    val role: DimRole,
    val objectId: String? = null,
    val objectTitle: String = "",
    val a: SnapPoint,
    val b: SnapPoint,
    val valueM: Double,
    val precise: Boolean,
    val source: String,
    val status: String,
    val edgeRev: Int,
    /** Thêm sau khi chụp, không phải lúc đo. */
    val addedLater: Boolean = false,
    /** Người dùng kéo nhãn: độ dời theo tỷ lệ cạnh dài của ảnh. Hai đầu đo không đổi. */
    val labelShift: Vec2? = null,
    /** Phiên bản hình học đã được người dùng xác nhận khớp với ảnh ở chế độ "Đã cập nhật". */
    val confirmedRev: Int? = null,
)

/** Vùng che riêng tư, tọa độ tỷ lệ 0..1 trên ảnh đã lưu. */
@Serializable
data class Mask(val x0: Double, val y0: Double, val x1: Double, val y1: Double)

@Serializable
data class Photo(
    val id: String,
    val code: String,
    val frameId: String?,
    val takenAt: Long,
    val width: Int,
    val height: Int,
    val camera: PhotoCamera?,
    val mode: PhotoMode,
    val kind: PhotoKind,
    val objectIds: List<String> = emptyList(),
    val zoneId: String? = null,
    val dims: List<PhotoDim> = emptyList(),
    /** Toàn bộ điểm đã chốt lúc chụp, để tra lại số liệu tại thời điểm đó. */
    val snapshot: List<SnapPoint> = emptyList(),
    val tracking: String = "",
    val note: String = "",
    val masks: List<Mask> = emptyList(),
    val shareApproved: Boolean = false,
    val geoRev: Int = 0,
    val synthetic: Boolean = false,
)

// ---------- Dự án ----------

@Serializable
data class HistoryEntry(val at: Long, val text: String)

@Serializable
data class ClosureCheck(
    val id: String, val at: Long, val pointId: String, val pointCode: String,
    val expected: Vec3, val measured: Vec3, val routeM: Double, val note: String = "",
) {
    val delta get() = measured - expected
    val deviationM get() = delta.len
    val perRoute: Double? get() = if (routeM > 1e-6) deviationM / routeM else null
}

@Serializable
data class FinalVersion(val no: Int, val at: Long, val geo: Geo, val photoIds: List<String>)

/** Ngưỡng do người dùng tự nhập. Null nghĩa là chưa đặt: ứng dụng chỉ báo số, không kết luận đạt hay không. */
@Serializable
data class Acceptance(
    val lengthM: Double? = null, val heightM: Double? = null, val clearM: Double? = null, val areaM2: Double? = null,
)

@Serializable
data class Project(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val surveyDate: String = "",
    val surveyor: String = "",
    val note: String = "",
    val device: String = "",
    val measureMode: String = "",
    val synthetic: Boolean = false,
    val locked: Boolean = false,
    val geo: Geo = Geo(),
    val photos: List<Photo> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val closures: List<ClosureCheck> = emptyList(),
    val finals: List<FinalVersion> = emptyList(),
    val acceptance: Acceptance = Acceptance(),
    val unit: LengthUnit = LengthUnit.M,
    val coverPhotoId: String? = null,
    val schema: Int = 1,
) {
    fun photo(id: String?) = photos.firstOrNull { it.id == id }
}
