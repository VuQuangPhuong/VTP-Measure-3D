package vn.vtp.measure3d

import android.app.Application
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import vn.vtp.measure3d.ar.AimSetup
import vn.vtp.measure3d.ar.ArEngine
import vn.vtp.measure3d.ar.ArScene
import vn.vtp.measure3d.ar.ArTick
import vn.vtp.measure3d.ar.Shot
import vn.vtp.measure3d.core.draw.FaceImage
import vn.vtp.measure3d.core.draw.Scene
import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.measure.AimTarget
import vn.vtp.measure3d.core.measure.Alignment
import vn.vtp.measure3d.core.measure.AlignmentResult
import vn.vtp.measure3d.core.measure.MarkPair
import vn.vtp.measure3d.core.measure.Snapper
import vn.vtp.measure3d.core.model.AlignmentRecord
import vn.vtp.measure3d.core.model.ConstraintKind
import vn.vtp.measure3d.core.model.DimRole
import vn.vtp.measure3d.core.model.EditException
import vn.vtp.measure3d.core.model.Editor
import vn.vtp.measure3d.core.model.FaceProposal
import vn.vtp.measure3d.core.model.FaceTexture
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.Impact
import vn.vtp.measure3d.core.model.ObjectType
import vn.vtp.measure3d.core.model.Photo
import vn.vtp.measure3d.core.model.PhotoMode
import vn.vtp.measure3d.core.model.Placement
import vn.vtp.measure3d.core.model.PointSource
import vn.vtp.measure3d.core.model.Project
import vn.vtp.measure3d.core.model.Stats
import vn.vtp.measure3d.core.photo.DepthProbe
import vn.vtp.measure3d.core.photo.PhotoDims
import vn.vtp.measure3d.core.photo.TextureBaker
import vn.vtp.measure3d.core.sample.Sample
import vn.vtp.measure3d.core.store.ProjectEntry
import vn.vtp.measure3d.core.store.ProjectStore
import vn.vtp.measure3d.data.AndroidCodec
import vn.vtp.measure3d.data.CanvasRenderer
import vn.vtp.measure3d.data.Exporter
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

sealed interface Screen {
    data object Home : Screen
    data object Measure : Screen
    data class Review(val tab: Int = 0) : Screen
    data class PhotoView(val id: String) : Screen
    data class Texture(val faceId: String) : Screen
    data object Export : Screen
    data object Settings : Screen
}

/** Việc sẽ làm khi người dùng bấm chốt. */
sealed interface AimTask {
    data object Place : AimTask
    data class Remeasure(val pointId: String) : AimTask
    data class Closure(val pointId: String) : AimTask
    data class Mark(val pointId: String, val check: Boolean) : AimTask
    /** Ngắm lại một đỉnh cũ để kéo nét vẽ về đúng chỗ, không đổi số đo. */
    data class Reseat(val pointId: String) : AimTask
}

data class AlignState(val pairs: List<MarkPair> = emptyList(), val check: MarkPair? = null, val result: AlignmentResult? = null, val problem: String? = "Cần ít nhất 3 mốc chung, hiện có 0")
data class PendingMove(val pointId: String, val placement: Placement, val impact: Impact, val reason: String)
data class LastShot(val photoId: String, val advice: List<String>)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val application get() = getApplication<App>()
    val renderer by lazy { CanvasRenderer(app.cacheDir) }
    private var store: ProjectStore? = null
    var fatal by mutableStateOf<String?>(null); private set
    var projects by mutableStateOf<List<ProjectEntry>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var message by mutableStateOf<String?>(null)
    var busy by mutableStateOf<String?>(null)
    val stack = mutableStateListOf<Screen>(Screen.Home)

    // ---------- Dự án đang mở ----------
    private var editor: Editor? = null
    var project by mutableStateOf<Project?>(null); private set
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    var selection by mutableStateOf<Pair<String, String>?>(null)
    val exporter by lazy { Exporter(app, renderer) { p, id -> store?.loadPhoto(p, id) } }

    // ---------- Tự lưu ----------
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val waiting = AtomicReference<Project?>(null); private var saveJob: Job? = null
    var saveError by mutableStateOf<String?>(null); private set

    init { viewModelScope.launch { withContext(Dispatchers.IO) { runCatching { store = ProjectStore(File(app.filesDir, "du-an"), application.cipherFactory(app)); exporter.purge() } }.onFailure { fatal = "Không mở được kho mã hóa của máy. Khởi động lại máy rồi thử lại. Ứng dụng không lưu dữ liệu khi chưa mã hóa được." }; refresh() } }

    suspend fun refresh() { val s = store ?: run { loading = false; return }; projects = withContext(Dispatchers.IO) { s.list() }; loading = false }
    fun refreshLater() { viewModelScope.launch { refresh() } }

    fun go(s: Screen) { stack += s }
    fun back() { if (stack.size > 1) { stack.removeAt(stack.lastIndex); if (stack.last() == Screen.Home) { flush(); closeProject() } } }

    private fun onChange(p: Project) { project = p; canUndo = editor?.canUndo ?: false; canRedo = editor?.canRedo ?: false; queueSave(p); syncAr() }

    /** Không chuyển về luồng chính trong lúc ghi: [flush] đang chờ trên luồng đó. Trạng thái Compose ghi được từ mọi luồng. */
    private fun queueSave(p: Project) {
        waiting.set(p)
        saveJob = io.launch { val w = waiting.getAndSet(null) ?: return@launch; saveError = try { store!!.save(w); null } catch (_: Exception) { "Chưa lưu được thay đổi mới nhất. Kiểm tra dung lượng trống của máy, rồi bấm Thử lưu lại." } }
    }
    fun retrySave() { project?.let(::queueSave) }

    /** Chờ ghi xong trước khi ứng dụng rời màn hình. */
    fun flush() { runBlocking { withTimeoutOrNull(3000) { saveJob?.join() } } }

    fun edit(block: (Editor) -> Unit): Boolean = try { block(editor ?: return false); canUndo = editor!!.canUndo; canRedo = editor!!.canRedo; true } catch (e: EditException) { message = e.message; false }

    /** Chỉ đọc, không sửa dự án. */
    fun <T> edit0(block: (Editor) -> T): T? = editor?.let(block)

    private fun deviceText() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
    private fun attach(p: Project) { editor = Editor(p, onChange = ::onChange); project = p; canUndo = false; canRedo = false; selection = null; liveReset() }

    fun create(name: String, surveyor: String, note: String) {
        val now = System.currentTimeMillis()
        val p = Project(UUID.randomUUID().toString(), name.trim(), now, surveyDate = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), surveyor = surveyor.trim(), note = note.trim(), device = deviceText())
        attach(p); queueSave(p); stack += Screen.Review(); stack += Screen.Measure
    }

    fun open(id: String) { viewModelScope.launch {
        val e = withContext(Dispatchers.IO) { store!!.load(id) }
        val p = e.project; if (p == null) { message = e.error; return@launch }
        if (e.recovered) message = "Bản lưu mới nhất bị hỏng, đã mở bản ngay trước đó."
        attach(p); stack += Screen.Review(); withContext(Dispatchers.IO) { store!!.sweep(p) }
    } }

    private fun closeProject() { editor = null; project = null; selection = null; engine?.close(); engine = null; tick.value = null; images.evictAll(); refreshLater() }

    fun addSample() { viewModelScope.launch {
        busy = "Đang dựng nhà mẫu"
        withContext(Dispatchers.Default) { val r = Sample.build(AndroidCodec, System.currentTimeMillis()); for ((id, b) in r.photos) store!!.savePhoto(r.project.id, id, b, thumb(b)); store!!.save(r.project) }
        busy = null; refresh()
    } }
    private fun thumb(b: ByteArray) = AndroidCodec.jpeg(AndroidCodec.decode(b, 360), 80)

    fun rename(id: String, name: String) { viewModelScope.launch { withContext(Dispatchers.IO) { store!!.load(id).project?.let { store!!.save(it.copy(name = name.trim(), updatedAt = System.currentTimeMillis())) } }; refresh() } }
    fun setLocked(id: String, v: Boolean) { viewModelScope.launch { withContext(Dispatchers.IO) { store!!.load(id).project?.let { store!!.save(it.copy(locked = v)) } }; refresh() } }
    fun duplicate(id: String) { viewModelScope.launch { busy = "Đang tạo bản sao"; try { withContext(Dispatchers.IO) { store!!.load(id).project?.let { store!!.duplicate(it, UUID.randomUUID().toString(), it.name + " (bản sao)", System.currentTimeMillis()) } } } catch (e: Exception) { message = e.message }; busy = null; refresh() } }
    fun delete(id: String) { viewModelScope.launch { withContext(Dispatchers.IO) { store!!.delete(id) }; refresh() } }

    // ---------- Ảnh ----------
    private val images = object : LruCache<String, Bitmap>(48 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024 }
    suspend fun bitmap(ph: Photo, maxSide: Int, projectId: String = project!!.id): Bitmap? = "${ph.id}/$maxSide".let { k -> images.get(k) ?: withContext(Dispatchers.IO) { store?.loadPhoto(projectId, ph.id, maxSide <= 360)?.let { runCatching { AndroidCodec.bitmap(it, maxSide) }.getOrNull() } }?.also { images.put(k, it) } }
    fun deletePhoto(id: String) { val p = project ?: return; edit { it.deletePhoto(id) }; io.launch { store!!.deletePhoto(p.id, id) }; if (lastShot?.photoId == id) lastShot = null }

    /** Ảnh bề mặt đã duyệt, nướng ở nền và giữ theo phiên bản hình học. */
    var faceImages by mutableStateOf<Map<String, FaceImage>>(emptyMap()); private set
    private var faceKey: Any? = null
    fun refreshFaceImages() {
        val p = project ?: return; val key = Triple(p.id, p.geo.faces.map { it.id to it.textures }, p.photos.map { it.id to it.masks })
        if (key == faceKey) return; faceKey = key
        viewModelScope.launch { faceImages = withContext(Dispatchers.Default) { runCatching { exporter.faceImages(p, Scene.build(p.geo), 720) }.getOrDefault(emptyMap()) } }
    }
    suspend fun bakePreview(faceId: String, t: FaceTexture): FaceImage? { val p = project ?: return null; return withContext(Dispatchers.Default) { runCatching { TextureBaker.bake(p, Scene.build(p.geo), faceId, listOf(t), { id -> p.photo(id)?.let { exporter.prepared(p, it, 1600) }?.let { AndroidCodec.decode(it.jpeg) } }, 720) }.getOrNull() } }

    // ---------- Đo AR ----------
    var engine: ArEngine? = null; private set
    val tick = MutableStateFlow<ArTick?>(null)
    var task by mutableStateOf<AimTask>(AimTask.Place); private set
    var constraint by mutableStateOf(ConstraintKind.FREE); private set
    var target by mutableStateOf(AimTarget.AUTO); private set
    var snapOn by mutableStateOf(true)
    var planeFace by mutableStateOf<String?>(null); private set
    var photoMode by mutableStateOf(PhotoMode.OBJECT)
    var currentObject by mutableStateOf<String?>(null)
    var lastEdge by mutableStateOf<String?>(null)
    var lastShot by mutableStateOf<LastShot?>(null)
    var shooting by mutableStateOf(false); private set
    var facePreview by mutableStateOf<FaceProposal?>(null)
    var align by mutableStateOf<AlignState?>(null); private set
    var pendingMove by mutableStateOf<PendingMove?>(null)
    var torch by mutableStateOf(false); private set
    /** Đề xuất tinh chỉnh đang cho người dùng xem trước. */
    var refineReview by mutableStateOf<Map<String, Vec3>?>(null)
    /** Mức tinh chỉnh đã bị từ chối; chỉ hỏi lại khi thay đổi thêm rõ rệt. */
    private var refineDeclined by mutableStateOf(0.0)
    /** Người dùng đã chọn đo khu vực riêng, chưa căn chỉnh. */
    var separateOk by mutableStateOf(false); private set

    private fun liveReset() { task = AimTask.Place; constraint = ConstraintKind.FREE; planeFace = null; lastShot = null; lastEdge = null; facePreview = null; align = null; pendingMove = null; currentObject = null; separateOk = false; refineReview = null; refineDeclined = 0.0 }

    /** Chỉ dành cho kiểm thử: có đối tượng điều khiển nhưng không mở camera hay phiên ARCore. */
    @androidx.annotation.VisibleForTesting
    fun attachEngineForTest() = ArEngine(getApplication()).also { engine = it; syncAr() }

    fun startEngine(owner: android.content.Context): ArEngine {
        val e = engine ?: ArEngine(getApplication()).also { engine = it; it.onTick = { t -> tick.value = t }; it.onFailure = { m -> viewModelScope.launch { message = m } } }
        e.open(owner); syncAr(); return e
    }

    /** Ghi cấu hình thật sự chạy được, không ghi cấu hình mới chỉ định thử. */
    fun noteConfig() { val t = engine?.configText ?: return; project?.let { p -> if (p.measureMode != t) edit { it.updateInfo("Ghi cấu hình đo") { x -> x.copy(measureMode = t, device = deviceText()) } } } }

    /** Phiên AR mới không biết mình đang ở đâu so với số đo cũ, nên luôn mở khu vực tọa độ riêng. */
    private fun ensureLive(): Boolean {
        val e = engine ?: return false; val ed = editor ?: return false; val id = e.liveFrameId
        if (id == null || ed.geo.frameMap[id] == null) { e.liveFrameId = ed.startFrame("Khu vực đo ${ed.geo.frames.size + 1}") } else if (ed.geo.activeFrame != id) ed.useFrame(id)
        return true
    }

    /** true khi có số đo cũ mà phiên hiện tại chưa khớp với chúng. */
    val needsAlign: Boolean get() { val g = project?.geo ?: return false; val live = engine?.liveFrameId; return g.points.isNotEmpty() && (live == null || g.frameMap[live]?.toSite == null) }
    fun acceptSeparate() { separateOk = true }
    fun newArea() { engine?.forgetAnchors(); tick.value = null; separateOk = false; task = AimTask.Place; align = null; edit { it.penUp() }; syncAr() }

    private fun inLive(id: String): Vec3? { val g = project?.geo ?: return null; val live = engine?.liveFrameId ?: return null; return PhotoDims.inFrame(g, id, live) }

    fun syncAr() {
        val e = engine ?: return; val g = project?.geo ?: return
        val pts = g.points.mapNotNull { p -> inLive(p.id)?.let { p.id to it } }.toMap()
        val base = g.activePoint?.let { pts[it] }.takeIf { task == AimTask.Place }
        val lines = g.edges.mapNotNull { x -> val a = pts[x.a]; val b = pts[x.b]; if (a == null || b == null) null else Triple(a, b, if (x.id == lastEdge) 0xFFFFC700.toInt() else if (g.edgeStatus(x).needsCheck) 0xFFFF7A45.toInt() else if (x.derived) 0xFFB8C6CE.toInt() else -1) }
        val tris = g.faces.flatMap { f -> val o = f.outer.map { pts[it] ?: return@flatMap emptyList() }; val pl = PlaneFrame.fit(o) ?: return@flatMap emptyList(); vn.vtp.measure3d.core.geom.Poly.triangulate(o.map(pl::to2d), f.openings.mapNotNull { op -> op.loop.map { pts[it] ?: return@mapNotNull null }.map(pl::to2d) }).map { t -> t.map(pl::to3d) } }
        e.scene = ArScene(pts, lines, tris, base, (task as? AimTask.Remeasure)?.pointId ?: (task as? AimTask.Closure)?.pointId ?: (task as? AimTask.Mark)?.pointId ?: (task as? AimTask.Reseat)?.pointId ?: g.activePoint, facePreview?.loop?.mapNotNull { pts[it] }.orEmpty())
        val plane = planeFace?.let { g.face(it) }?.outer?.mapNotNull { pts[it] }?.takeIf { it.size >= 3 }?.let(PlaneFrame::fit)
        e.setup = AimSetup(if (task == AimTask.Place || task is AimTask.Remeasure) constraint else ConstraintKind.FREE, base ?: (task as? AimTask.Remeasure)?.let { neighbour(it.pointId) }, plane, target)
    }
    private fun neighbour(id: String) = project?.geo?.edges?.firstOrNull { it.has(id) }?.let { inLive(if (it.a == id) it.b else it.a) }

    fun choose(c: ConstraintKind) {
        if ((c == ConstraintKind.VERTICAL || c == ConstraintKind.HORIZONTAL) && project?.geo?.activePoint == null && task == AimTask.Place) { message = "Đặt hoặc chọn một điểm trước, rồi mới dùng ${c.label.lowercase()}."; return }
        constraint = c; engine?.resetAim(); syncAr()
    }
    fun chooseTarget(t: AimTarget) { target = t; engine?.resetAim(); syncAr() }
    fun choosePlane(faceId: String) { planeFace = faceId; constraint = ConstraintKind.PLANE; syncAr() }
    fun startTask(t: AimTask) { task = t; engine?.resetAim(); syncAr() }
    fun toggleTorch() { torch = !torch; engine?.setTorch(torch) }

    /** Đỉnh cũ đang nằm dưới tâm ngắm. Tắt khi đo độc lập để không tạo độ lệch bằng 0 giả. */
    fun snapCandidate(t: ArTick?): String? {
        if (t == null || !t.tracking || !snapOn || task != AimTask.Place || constraint != ConstraintKind.FREE) return null
        return Snapper.find(Vec2(t.w / 2.0, t.h / 2.0), t.screen, t.w * 0.055, setOfNotNull(project?.geo?.activePoint))
    }

    /** Chốt. Trả về true để giao diện rung nhẹ. */
    fun confirm(): Boolean {
        val t = tick.value; val ed = editor ?: return false
        if (t == null || !t.tracking) { message = "Chưa bám được vị trí nên chưa chốt điểm."; return false }
        val snap = snapCandidate(t); val pl = t.aim.state.placement
        if (snap == null && pl == null) { message = "${t.aim.state.reason}. ${t.aim.state.action}."; return false }
        return edit {
            ensureLive()
            when (val k = task) {
                AimTask.Place -> {
                    val before = ed.geo.edges.map { it.id }.toSet()
                    if (snap != null) ed.placeExisting(snap) else ed.place(pl!!.copy(clusterId = ed.geo.activeFrame)).let { id -> engine?.pin(id, pl.pos) }
                    lastEdge = ed.geo.edges.lastOrNull { it.id !in before }?.id ?: lastEdge
                    // Phương đứng chỉ dùng cho một lần chốt để không vô tình ép điểm kế tiếp.
                    if (constraint == ConstraintKind.VERTICAL) constraint = ConstraintKind.FREE
                }
                is AimTask.Remeasure -> { val p = ed.geo.point(k.pointId)!!; val pos = if (p.frameId == ed.geo.activeFrame) pl!!.pos else toFrame(pl!!.pos, p.frameId) ?: throw EditException("Điểm thuộc khu vực chưa căn chỉnh"); pendingMove = PendingMove(k.pointId, pl.copy(pos = pos, rawPos = pos), ed.impact(k.pointId), "Đo lại điểm") }
                is AimTask.Closure -> { val p = ed.geo.point(k.pointId)!!; val pos = if (p.frameId == ed.geo.activeFrame) pl!!.pos else toFrame(pl!!.pos, p.frameId) ?: throw EditException("Mốc thuộc khu vực chưa căn chỉnh"); val c = ed.addClosure(k.pointId, pos, ed.geo.chains.firstOrNull { it.points.last() == ed.geo.activePoint }?.let { Stats.chain(ed.geo, it)?.total } ?: 0.0); message = "Lệch tại ${c.pointCode}: ${Fmt.length(c.deviationM, project!!.unit)}. Hình học giữ nguyên."; task = AimTask.Place }
                is AimTask.Mark -> mark(k, pl!!.pos)
                is AimTask.Reseat -> { val at = inLive(k.pointId) ?: throw EditException("Điểm thuộc khu vực chưa căn chỉnh"); val code = ed.geo.point(k.pointId)!!.code
                    engine?.reseat(k.pointId, at, pl!!.pos) { off -> viewModelScope.launch { editor?.logReseat(code, off); message = "Đã dời nét ${Fmt.length(off, project!!.unit)} về đúng điểm $code. Số đo không đổi. Nếu nét còn xoay lệch, căn thêm một điểm ở xa." } }; task = AimTask.Place }
            }
            syncAr()
        }.also { if (it) engine?.resetAim() }
    }

    private fun toFrame(p: Vec3, frameId: String): Vec3? { val g = project!!.geo; val s = g.frameMap[g.activeFrame]?.toSite?.apply(p) ?: return null; return g.frameMap[frameId]?.toSite?.inverse()?.apply(s) }

    fun penUp() { edit { it.penUp() }; lastEdge = null; constraint = ConstraintKind.FREE; syncAr() }
    fun undo() { editor?.undo()?.let { message = "Đã hoàn tác: ${it.replaceFirstChar(Char::lowercase)}" }; facePreview = null; lastEdge = null; syncAr() }
    fun redo() { editor?.redo()?.let { message = "Đã làm lại: ${it.replaceFirstChar(Char::lowercase)}" }; syncAr() }
    fun continueFrom(id: String) { edit { if (engine != null && stack.last() == Screen.Measure) ensureLive(); it.continueFrom(id) }; syncAr() }
    fun proposeFace(id: String) { edit { facePreview = it.proposeFace(id) }; syncAr() }
    fun closeFace() { facePreview?.let { f -> if (edit { it.confirmFace(f) }) message = "Đã khép mặt ${project!!.geo.faces.last().code}, diện tích ${Fmt.area(f.report.gross)}" }; facePreview = null; syncAr() }
    fun closeOpening(faceId: String) { facePreview?.let { f -> edit { it.addOpeningFromPoints(faceId, f.loop) } }; facePreview = null; syncAr() }
    fun cancelFace() { facePreview = null; syncAr() }
    fun applyMove() { pendingMove?.let { m -> if (edit { it.movePoint(m.pointId, m.placement, m.reason) }) inLive(m.pointId)?.let { engine?.pin(m.pointId, it) } }; pendingMove = null; task = AimTask.Place; syncAr() }
    fun cancelMove() { pendingMove = null; task = AimTask.Place; syncAr() }

    /** Đề xuất tinh chỉnh đáng hỏi người dùng, null nếu không có hoặc đã từ chối mức này. */
    fun refineOffer(t: ArTick?): Pair<Map<String, Vec3>, Double>? {
        val m = t?.refine?.takeIf { it.isNotEmpty() } ?: return null; val max = m.maxOf { (id, p) -> inLive(id)?.dist(p) ?: 0.0 }
        return if (max >= 0.015 && max > refineDeclined + 0.015) m to max else null
    }

    /** Hình học nếu nhận tinh chỉnh, để so số cũ và số mới trước khi quyết định. */
    fun refinePreview(m: Map<String, Vec3>) = project?.let { p -> Editor(p).also { it.refinePoints(toStored(m)) }.geo }
    private fun toStored(m: Map<String, Vec3>): Map<String, Vec3> { val g = project!!.geo; val live = engine?.liveFrameId; return m.mapNotNull { (id, p) -> val f = g.point(id)?.frameId; (if (f == live) p else f?.let { toFrame(p, it) })?.let { id to it } }.toMap() }
    fun acceptRefine() { refineReview?.let { m -> if (edit { it.refinePoints(toStored(m)) }) { engine?.accept(m); message = "Đã cập nhật ${m.size} điểm. Bấm Hoàn tác nếu muốn trở lại số cũ." } }; refineReview = null; refineDeclined = 0.0; syncAr() }
    fun declineRefine(max: Double) { refineReview = null; refineDeclined = max }

    /** Phân loại nhanh đoạn vừa đo thành một đối tượng có tên. */
    fun classify(edgeId: String, type: ObjectType, role: DimRole, sameObject: Boolean) = edit { ed ->
        ed.updateEdge(edgeId, "Chọn loại kích thước cho đoạn") { it.copy(role = role) }
        val keep = ed.geo.obj(currentObject ?: "")?.takeIf { sameObject && it.type == type }
        if (keep != null) ed.updateObject(keep.id) { it.copy(edgeIds = (it.edgeIds + edgeId).distinct()) } else if (ed.geo.objectOfEdge(edgeId) == null) currentObject = ed.addObject(type, listOf(edgeId))
    }

    // ---------- Căn chỉnh lại ----------
    fun startAlign() { edit { ensureLive() }; align = AlignState(); syncAr() }
    fun aimMark(id: String, check: Boolean) = startTask(AimTask.Mark(id, check))
    private fun mark(k: AimTask.Mark, measured: Vec3) {
        val g = project!!.geo; val p = g.point(k.pointId)!!; val site = g.site(p) ?: throw EditException("Mốc ${p.code} chưa có tọa độ công trình")
        val m = MarkPair(p.id, p.code, site, measured); val a = align ?: AlignState()
        align = solve(if (k.check) a.copy(check = m, pairs = a.pairs.filter { it.pointId != p.id }) else a.copy(pairs = a.pairs.filter { it.pointId != p.id } + m, check = a.check?.takeIf { it.pointId != p.id })); task = AimTask.Place
    }
    fun dropMark(id: String) { align = align?.let { a -> solve(a.copy(pairs = a.pairs.filter { it.pointId != id }, check = a.check?.takeIf { it.pointId != id })) } }
    private fun solve(a: AlignState): AlignState { val pr = Alignment.problem(a.pairs); return a.copy(problem = pr, result = if (pr == null) Alignment.solve(a.pairs, a.check) else null) }
    fun acceptAlign() { val a = align ?: return; val r = a.result ?: return; val f = engine?.liveFrameId ?: return
        if (edit { it.applyAlignment(f, r.toSite, AlignmentRecord(0, a.pairs.map { m -> m.pointId to m.code }, r.residuals, r.checkDeviation)) }) message = "Đã căn chỉnh. Lệch lớn nhất tại mốc: ${Fmt.length(r.max, project!!.unit)}."
        align = null; task = AimTask.Place; syncAr() }
    fun cancelAlign() { align = null; task = AimTask.Place; syncAr() }

    // ---------- Chụp kèm số đo ----------
    fun shoot() {
        val e = engine ?: return; if (shooting) return
        if (!edit { ensureLive() }) return
        val p = project!!; val ids = when (photoMode) { PhotoMode.OBJECT -> listOfNotNull(currentObject ?: lastEdge?.let { p.geo.objectOfEdge(it)?.id }); else -> p.geo.objects.filter { o -> p.geo.activeZone == null || o.zoneId == p.geo.activeZone || o.id == currentObject }.map { it.id } }
        val edge = lastEdge; val mode = photoMode; val code = editor!!.nextPhotoCode(); shooting = true
        e.shoot { r -> viewModelScope.launch {
            val shot = r.getOrElse { shooting = false; message = it.message; return@launch }
            try { saveShot(p, shot, code, mode, ids, edge) } catch (_: OutOfMemoryError) { message = "Máy thiếu bộ nhớ nên chưa lưu được ảnh. Số đo vẫn an toàn." } catch (_: Exception) { message = "Chưa lưu được ảnh. Kiểm tra dung lượng trống rồi chụp lại. Số đo vẫn an toàn." } finally { shooting = false }
        } }
    }

    private suspend fun saveShot(p: Project, s: Shot, code: String, mode: PhotoMode, ids: List<String>, edge: String?) {
        val id = UUID.randomUUID().toString()
        val rep = withContext(Dispatchers.Default) {
            val jpeg = AndroidCodec.jpeg(s.yuv.toRaster(s.rotation), 92); store!!.savePhoto(p.id, id, jpeg, thumb(jpeg))
            val inv = s.camera?.toSaved?.inverse(); val probe = if (s.depth != null && inv != null) DepthProbe { q -> s.depth.atSensor(inv.apply(q)) } else null
            PhotoDims.capture(p, id, code, System.currentTimeMillis(), s.w, s.h, s.camera, mode, ids, edge, s.tracking, probe, { UUID.randomUUID().toString() })
        }
        if (project?.id != p.id) return
        editor!!.addPhoto(rep.photo); lastShot = LastShot(id, rep.advice)
    }

    // ---------- Nhập tay ----------
    fun placeManual(fromId: String?, d: Vec3) = edit { ed ->
        val from = fromId?.let { ed.geo.point(it) }
        if (from != null) { if (ed.geo.activeFrame != from.frameId) ed.useFrame(from.frameId); if (ed.geo.activePoint != fromId) ed.continueFrom(fromId) }
        else if (ed.geo.frames.none { it.id == ed.geo.activeFrame }) ed.startFrame("Khu vực đo ${ed.geo.frames.size + 1}")
        val f = ed.geo.frameMap[ed.geo.activeFrame]?.toSite
        // ΔX, ΔY, ΔZ theo trục công trình; đổi về hệ của khu vực đo trước khi lưu.
        ed.place(Placement((from?.pos ?: Vec3.ZERO) + (f?.inverse()?.rotate(d) ?: d), PointSource.MANUAL))
    }

    override fun onCleared() { flush(); engine?.close(); io.cancel() }
}
