package vn.vtp.measure3d.ar

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.Image
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.CameraConfig
import com.google.ar.core.CameraConfigFilter
import com.google.ar.core.Config
import com.google.ar.core.Coordinates2d
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.LightEstimate
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.DeadlineExceededException
import com.google.ar.core.exceptions.NotYetAvailableException
import com.google.ar.core.exceptions.ResourceExhaustedException
import com.google.ar.core.exceptions.SessionPausedException
import kotlinx.coroutines.flow.MutableStateFlow
import vn.vtp.measure3d.core.geom.ArAxes
import vn.vtp.measure3d.core.geom.PlaneFrame
import vn.vtp.measure3d.core.geom.Rigid
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.measure.AimFrame
import vn.vtp.measure3d.core.measure.AimPipeline
import vn.vtp.measure3d.core.measure.AimResult
import vn.vtp.measure3d.core.measure.AimTarget
import vn.vtp.measure3d.core.measure.AnchorClusters
import vn.vtp.measure3d.core.measure.Hit
import vn.vtp.measure3d.core.measure.HitPicker
import vn.vtp.measure3d.core.measure.PlaneKind
import vn.vtp.measure3d.core.measure.StartAction
import vn.vtp.measure3d.core.measure.StartPlan
import vn.vtp.measure3d.core.measure.StartPlans
import vn.vtp.measure3d.core.measure.StartSupervisor
import vn.vtp.measure3d.core.model.Affine
import vn.vtp.measure3d.core.model.ConstraintKind
import vn.vtp.measure3d.core.model.HitKind
import vn.vtp.measure3d.core.model.Intrinsics
import vn.vtp.measure3d.core.model.PhotoCamera
import vn.vtp.measure3d.core.photo.DepthCopy
import vn.vtp.measure3d.core.photo.SensorTransform
import vn.vtp.measure3d.core.photo.Yuv
import java.util.EnumSet
import java.util.UUID
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** Những gì giao diện muốn vẽ, tọa độ theo khu vực đo đang mở. */
class ArScene(
    val points: Map<String, Vec3> = emptyMap(), val lines: List<Triple<Vec3, Vec3, Int>> = emptyList(), val tris: List<List<Vec3>> = emptyList(),
    val base: Vec3? = null, val highlight: String? = null, val preview: List<Vec3> = emptyList(),
)

data class AimSetup(val mode: ConstraintKind = ConstraintKind.FREE, val base: Vec3? = null, val plane: PlaneFrame? = null, val target: AimTarget = AimTarget.AUTO)

/** Kết quả mỗi khung hình gửi về giao diện. */
class ArTick(val aim: AimResult, val screen: Map<String, Vec2>, val w: Int, val h: Int, val tracking: Boolean, val clusters: Int, val message: String?)

/** Bản sao đầy đủ của đúng một khung hình, không còn phụ thuộc ARCore. */
class Shot(val yuv: Yuv, val rotation: Int, val camera: PhotoCamera?, val w: Int, val h: Int, val depth: DepthCopy?, val tracking: String)

/** Tình trạng mở camera, luôn có câu trả lời cho người dùng. */
sealed interface ArPhase {
    data class Starting(val text: String) : ArPhase
    data object Live : ArPhase
    data class Failed(val reason: String, val details: String) : ArPhase
}

/**
 * Điều khiển phiên ARCore trên luồng GL. Không ghi điểm: chỉ đo và báo điểm dự kiến.
 * Camera luôn ở trường nhìn gốc của cấu hình AR; ứng dụng không cung cấp thao tác thu phóng khi đo.
 */
class ArEngine(private val context: Context) : GLSurfaceView.Renderer {
    @Volatile var scene = ArScene()
    @Volatile var setup = AimSetup()
    @Volatile var onTick: (ArTick) -> Unit = {}
    @Volatile var onFailure: (String) -> Unit = {}

    /** Khu vực đo mà phiên hiện tại đang gắn vào. Null khi phiên mới chưa có dữ liệu. */
    @Volatile var liveFrameId: String? = null
    @Volatile var depthSupported = false; private set
    @Volatile private var depthOn = false; @Volatile private var textureDirty = true
    @Volatile var configText = ""; private set

    private var session: Session? = null
    @Volatile private var running = false
    private val bg = CameraBackground(); private val batch = LineBatch()
    private val clusters = AnchorClusters(); private val anchors = HashMap<String, Anchor>()
    private val pipeline = AimPipeline()
    private var vw = 1; private var vh = 1; @Volatile private var rotation = 0; private var geometryDirty = true
    private var sensorOrientation = 90; private var relocatedAtNs = 0L; private var wasTracking = false; private var frameNo = 0; private var around = emptyList<Double>()
    private var lastStep = 0L; private var lastAim: AimResult? = null; @Volatile private var forget = false
    private var lastCam = Vec3.ZERO; private var lastNs = 0L; private var speed = 0.0
    @Volatile private var pendingShot: ((Result<Shot>) -> Unit)? = null; private var shotTries = 0
    @Volatile private var torch = false; @Volatile private var torchDirty = false
    private val view = FloatArray(16); private val proj = FloatArray(16); private val vp = FloatArray(16)
    val hasSession get() = session != null

    private val prefs = context.getSharedPreferences("cau_hinh_ar", Context.MODE_PRIVATE)
    private var plans = listOf(StartPlan(null, 0, 0, true)); private var supervisor = StartSupervisor(1)
    private var sizes = emptyList<Pair<Int, Int>>(); private val trail = ArrayList<String>()
    @Volatile private var draws = 0; @Volatile private var updates = 0; @Volatile private var images = 0; @Volatile private var lastError = "không"; private var planSaved = false
    val phase = MutableStateFlow<ArPhase>(ArPhase.Starting("Đang mở camera"))

    /** Gọi trên luồng chính sau khi đã có quyền camera và ARCore đã sẵn sàng. */
    fun open(owner: Context) {
        if (session != null) return
        val s = Session(owner)
        try {
            val configs = configs(s); val d = s.cameraConfig.imageSize
            sizes = configs.map { it.imageSize.width to it.imageSize.height }
            depthSupported = s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
            plans = StartPlans.build(sizes, d.width to d.height, depthSupported, prefs.getString("chay_duoc", null)); supervisor = StartSupervisor(plans.size)
            apply(s, configs, plans[0]); session = s
        } catch (e: Exception) { s.close(); throw e }
    }

    private fun configs(s: Session) = s.getSupportedCameraConfigs(CameraConfigFilter(s).setFacingDirection(CameraConfig.FacingDirection.BACK).setTargetFps(EnumSet.of(CameraConfig.TargetFps.TARGET_FPS_30)))

    private fun apply(s: Session, configs: List<CameraConfig>, p: StartPlan) {
        p.option?.let { configs.getOrNull(it) }?.let { s.cameraConfig = it }
        s.configure(Config(s).apply {
            depthMode = if (p.depth && s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) Config.DepthMode.AUTOMATIC else Config.DepthMode.DISABLED
            planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
            // Chờ ảnh camera mới: màn hình 120 Hz không làm một khung hình bị tính thành nhiều mẫu.
            updateMode = Config.UpdateMode.BLOCKING
            lightEstimationMode = Config.LightEstimationMode.AMBIENT_INTENSITY
            focusMode = Config.FocusMode.AUTO
            // Không đặt vật "tạm" theo khoảng cách phỏng đoán, không dùng dịch vụ đám mây hay định vị địa lý.
            instantPlacementMode = Config.InstantPlacementMode.DISABLED
            cloudAnchorMode = Config.CloudAnchorMode.DISABLED
        })
        depthOn = p.depth && depthSupported
        sensorOrientation = context.getSystemService(CameraManager::class.java).getCameraCharacteristics(s.cameraConfig.cameraId).get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        configText = "ARCore, ảnh ${s.cameraConfig.imageSize.width}×${s.cameraConfig.imageSize.height}, " + if (depthOn) "có Depth API" else "không dùng Depth API"
        geometryDirty = true; textureDirty = true
    }

    /** Mở camera. Khi camera chưa sẵn sàng thì không báo lỗi ngay mà để [supervise] thử lại. */
    fun resume() {
        val s = session ?: return; val now = SystemClock.elapsedRealtime()
        if (running) return
        if (phase.value !is ArPhase.Starting) phase.value = ArPhase.Starting("Đang mở camera")
        try { s.resume(); running = true; wasTracking = false; textureDirty = true; supervisor.started(now) }
        catch (e: Exception) { note(e); supervisor.startFailed(now) }
    }

    private fun note(e: Throwable) { lastError = e.javaClass.simpleName + (e.message?.let { ": " + it.take(90) } ?: "") }

    /**
     * Gọi đều trên luồng chính khi màn hình đo đang mở. [quiet] phải dừng khung vẽ trong lúc đụng tới phiên AR.
     * Sau khi thử hết các cách mà vẫn không có hình thì báo lỗi rõ ràng thay vì để người dùng chờ.
     */
    fun supervise(owner: Context, quiet: (() -> Unit) -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (supervisor.live && phase.value !is ArPhase.Live) { phase.value = ArPhase.Live; if (!planSaved) { planSaved = true; prefs.edit().putString("chay_duoc", plans[supervisor.plan].key).apply() } }
        when (supervisor.decide(now)) {
            StartAction.NONE -> Unit
            StartAction.RETRY -> { trail += "thử lại"; phase.value = ArPhase.Starting("Camera chưa trả hình, đang mở lại"); quiet { halt(); resume() } }
            StartAction.NEXT_PLAN -> {
                trail += plans[supervisor.plan - 1].label + ": không có hình"
                val p = plans[supervisor.plan]; phase.value = ArPhase.Starting("Đang thử cách mở camera ${supervisor.plan + 1}/${plans.size}")
                quiet { reopen(owner, p) }
            }
            StartAction.GIVE_UP -> { trail += plans[supervisor.plan].label + ": không có hình"; quiet { halt() }; phase.value = ArPhase.Failed(reason(), diagnostics()) }
        }
    }

    /** Không ghi đè [lastError]: nguyên nhân mở camera hỏng quan trọng hơn lỗi khi dừng. */
    private fun halt() { running = false; try { session?.pause() } catch (_: Exception) { } }

    /** Tạo phiên mới hoàn toàn cho cấu hình khác. Chỉ xảy ra khi chưa từng có hình, nên không mất mốc nào. */
    private fun reopen(owner: Context, p: StartPlan) {
        running = false; try { session?.close() } catch (e: Exception) { note(e) }; session = null
        try { val s = Session(owner); session = s; apply(s, configs(s), p); resume() } catch (e: Exception) { note(e); supervisor.startFailed(SystemClock.elapsedRealtime()) }
    }

    /** Người dùng bấm Thử lại sau khi mọi cách đã hỏng. */
    fun startOver(owner: Context, quiet: (() -> Unit) -> Unit) = quiet {
        halt(); if (clusters.all.isEmpty()) { try { session?.close() } catch (e: Exception) { note(e) }; session = null }
        trail.clear(); draws = 0; updates = 0; images = 0; lastError = "không"
        try { open(owner); if (clusters.all.isNotEmpty()) supervisor = StartSupervisor(1); resume() } catch (e: Exception) { note(e); phase.value = ArPhase.Failed(reason(), diagnostics()) }
    }

    private fun reason() = when {
        "CameraNotAvailable" in lastError -> "Máy báo camera đang bận hoặc bị chặn. Đóng các ứng dụng đang dùng camera hay đèn pin, kiểm tra nút tắt camera trong bảng cài đặt nhanh, rồi bấm Thử lại."
        images == 0 && updates > 0 -> "Camera đã mở nhưng không gửi hình cho ARCore. Khởi động lại máy, cập nhật Google Play Services for AR, rồi bấm Thử lại."
        else -> "Phiên AR không khởi động được. Bấm Thử lại, hoặc khởi động lại máy."
    }

    /** Thông tin kỹ thuật để gửi khi báo lỗi. Không chứa dữ liệu dự án. */
    fun diagnostics(): String {
        val ar = runCatching { context.packageManager.getPackageInfo("com.google.ar.core", 0).versionName }.getOrNull() ?: "không tìm thấy"
        return listOf("VTP Measure 3D ${vn.vtp.measure3d.BuildConfig.VERSION_NAME}", "Máy: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})", "Google Play Services for AR: $ar",
            "Cỡ ảnh máy hỗ trợ: " + sizes.distinct().joinToString { "${it.first}×${it.second}" }.ifEmpty { "không đọc được" }, "Đang dùng: $configText", "Đã thử: " + trail.joinToString(" | ").ifEmpty { "chưa" },
            "Lượt vẽ $draws, cập nhật $updates, ảnh nhận $images", "Lỗi cuối: $lastError").joinToString("\n")
    }

    /** Dừng camera. Neo và hệ tọa độ còn giữ trong bộ nhớ để có thể định vị lại khi quay về. */
    fun pause() { halt(); pendingShot?.invoke(Result.failure(IllegalStateException("Đã rời màn hình đo"))); pendingShot = null }

    /** Bỏ phiên và mọi neo. Số đo đã lưu trong dự án không bị ảnh hưởng. */
    fun close() { running = false; anchors.values.forEach { it.detach() }; anchors.clear(); clusters.clear(); liveFrameId = null; session?.close(); session = null }

    /** Bỏ các mốc kỹ thuật không nhận lại được và bắt đầu một khu vực tọa độ mới. Số đo cũ giữ nguyên. */
    fun forgetAnchors() { liveFrameId = null; forget = true }

    private val display by lazy { context.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY) }
    private fun checkRotation() { val r = display?.rotation ?: 0; if (r != rotation) { rotation = r; geometryDirty = true } }
    fun setTorch(on: Boolean) { torch = on; torchDirty = true }
    fun resetAim() = pipeline.reset()

    /** Lấy ảnh ở khung hình kế tiếp. Gọi lại trên luồng GL; nếu thất bại thì phiên đo vẫn nguyên. */
    fun shoot(done: (Result<Shot>) -> Unit) { shotTries = 0; pendingShot = done }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { GLES20.glClearColor(0.05f, 0.08f, 0.1f, 1f); bg.create(); batch.create(); textureDirty = true }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { vw = w; vh = h; GLES20.glViewport(0, 0, w, h); geometryDirty = true }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val s = session ?: return
        draws++
        if (!running) return
        try {
            if (textureDirty) { s.setCameraTextureName(bg.texture); textureDirty = false }
            checkRotation()
            if (forget) { forget = false; anchors.values.forEach { it.detach() }; anchors.clear(); clusters.clear(); pipeline.reset() }
            if (geometryDirty) { s.setDisplayGeometry(rotation, vw, vh); geometryDirty = false }
            if (torchDirty) { torchDirty = false; s.configure(s.config.apply { flashMode = if (torch) Config.FlashMode.TORCH else Config.FlashMode.OFF }) }
            val f = s.update(); updates++
            bg.draw(f)
            step(s, f)
        } catch (e: SessionPausedException) { note(e)
        } catch (e: CameraNotAvailableException) { note(e); running = false; supervisor.startFailed(SystemClock.elapsedRealtime())
        } catch (e: Exception) { note(e); onFailure("Lỗi khung hình AR (${e.javaClass.simpleName}). Số đo đã chốt vẫn an toàn.") }
    }

    private fun pose(p: Pose) = ArAxes.pose(p.tx().toDouble(), p.ty().toDouble(), p.tz().toDouble(), p.qx().toDouble(), p.qy().toDouble(), p.qz().toDouble(), p.qw().toDouble())

    private fun step(s: Session, f: Frame) {
        val cam = f.camera; val now = f.timestamp
        if (now == 0L) return
        if (now == lastStep) {
            // Chưa có ảnh mới: chỉ vẽ lại, không coi đây là một mẫu đo.
            if (cam.trackingState == TrackingState.TRACKING) lastAim?.let { a -> clusters.frameFromWorld(pose(cam.pose).t)?.let { matrices(cam); draw(it.inverse(), a) } }
            return
        }
        lastStep = now; frameNo++; images++; supervisor.frame(SystemClock.elapsedRealtime())
        for ((id, a) in anchors) clusters.update(id, pose(a.pose), a.trackingState == TrackingState.TRACKING)
        val tracking = cam.trackingState == TrackingState.TRACKING
        if (tracking && !wasTracking) relocatedAtNs = now
        wasTracking = tracking
        val camWorld = pose(cam.pose)
        if (tracking) {
            if (lastNs != 0L && now > lastNs) speed = speed * 0.7 + 0.3 * camWorld.t.dist(lastCam) / ((now - lastNs) / 1e9)
            lastCam = camWorld.t; lastNs = now
            // Neo đầu tiên định nghĩa hệ tọa độ của phiên; neo sau được thêm khi đi xa hơn mức khuyến nghị.
            if (clusters.all.isEmpty() || (clusters.nearest(camWorld.t) != null && clusters.needsNew(camWorld.t) && speed < 0.8 && now - relocatedAtNs > 1_500_000_000)) UUID.randomUUID().toString().let { id ->
                try { val a = s.createAnchor(cam.pose.extractTranslation()); if (clusters.add(id, pose(a.pose))) anchors[id] = a else a.detach() } catch (_: ResourceExhaustedException) { }
            }
        }
        val toFrame = if (tracking) clusters.frameFromWorld(camWorld.t) else null
        val block = when {
            cam.trackingState == TrackingState.STOPPED -> "Phiên AR đã dừng"
            !tracking -> failure(cam.trackingFailureReason)
            toFrame == null -> ANCHORS_LOST
            speed > 2.0 -> "Di chuyển quá nhanh"
            else -> null
        }
        val light = f.lightEstimate.let { it.state == LightEstimate.State.VALID && it.pixelIntensity < 0.12f }
        val setup = setup; val cx = vw / 2f; val cy = vh / 2f
        val eye = toFrame?.apply(camWorld.t) ?: Vec3.ZERO
        val ray = toFrame?.rotate(pose(cam.displayOrientedPose).rotate(Vec3(0.0, 0.0, -1.0))) ?: Vec3(0.0, 1.0, 0.0)
        var hit: Hit? = null
        if (block == null) {
            hit = HitPicker.pick(hits(f, cx, cy, toFrame!!), setup.target)
            if (frameNo % 3 == 0) { val d = vw * 0.022f; around = listOf(-d to 0f, d to 0f, 0f to -d, 0f to d).mapNotNull { (dx, dy) -> HitPicker.pick(hits(f, cx + dx, cy + dy, toFrame), setup.target)?.distance } + listOfNotNull(hit?.distance) }
        }
        val since = (now - relocatedAtNs) / 1_000_000
        val aim = pipeline.step(AimFrame(now, eye, ray, hit, around, block, light, since, if (block == null) clusters.nearestDistance(toFrame!!.inverse().apply(hit?.pos ?: eye)) else 0.0), setup.mode, setup.base, setup.plane)
        lastAim = aim; matrices(cam)
        val screen = if (toFrame != null) draw(toFrame.inverse(), aim) else emptyMap()
        pendingShot?.let { cb -> takeShot(f, cam, toFrame, block, cb) }
        onTick(ArTick(aim, screen, vw, vh, tracking && toFrame != null, clusters.all.size, block))
    }

    private fun matrices(cam: Camera) { cam.getViewMatrix(view, 0); cam.getProjectionMatrix(proj, 0, 0.05f, 200f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0) }

    private fun failure(r: TrackingFailureReason) = when (r) {
        TrackingFailureReason.INSUFFICIENT_LIGHT -> "Thiếu ánh sáng"
        TrackingFailureReason.EXCESSIVE_MOTION -> "Di chuyển quá nhanh"
        TrackingFailureReason.INSUFFICIENT_FEATURES -> "Bề mặt thiếu chi tiết để bám"
        TrackingFailureReason.CAMERA_UNAVAILABLE -> "Camera đang bị ứng dụng khác dùng"
        TrackingFailureReason.BAD_STATE -> "Bộ định vị gặp trục trặc"
        else -> if (clusters.all.isEmpty()) "Đang nhận biết không gian" else "Đang tìm lại vị trí"
    }

    private fun hits(f: Frame, x: Float, y: Float, t: Rigid): List<Hit> = f.hitTest(x, y).mapNotNull { h -> toHit(h, t) }
    private fun toHit(h: HitResult, t: Rigid): Hit? {
        val p = h.hitPose; val v = t.apply(ArAxes.point(p.tx().toDouble(), p.ty().toDouble(), p.tz().toDouble())); val d = h.distance.toDouble()
        val tr = h.trackable; if (tr.trackingState != TrackingState.TRACKING) return null
        return when (tr) {
            is Plane -> Hit(v, d, HitKind.PLANE, if (tr.type == Plane.Type.VERTICAL) PlaneKind.VERTICAL else PlaneKind.HORIZONTAL, tr.isPoseInPolygon(p))
            is DepthPoint -> Hit(v, d, HitKind.DEPTH)
            is com.google.ar.core.Point -> Hit(v, d, HitKind.FEATURE)
            else -> null
        }
    }

    companion object { const val ANCHORS_LOST = "Các mốc kỹ thuật chưa được nhận lại" }

    // ---------- Vẽ ----------
    private fun clip(world: Vec3): FloatArray {
        // Trục công trình (Z lên) về trục ARCore (Y lên).
        val x = world.x.toFloat(); val y = world.z.toFloat(); val z = -world.y.toFloat()
        return FloatArray(4) { vp[it] * x + vp[4 + it] * y + vp[8 + it] * z + vp[12 + it] }
    }
    private fun seg(a: Vec3, b: Vec3, wPx: Float, c: Int, dash: Boolean = false) {
        var p = clip(a); var q = clip(b); val near = 0.05f
        if (p[3] < near && q[3] < near) return
        fun cut(i: FloatArray, o: FloatArray): FloatArray { val t = (near - o[3]) / (i[3] - o[3]); return FloatArray(4) { o[it] + (i[it] - o[it]) * t } }
        if (p[3] < near) p = cut(q, p) else if (q[3] < near) q = cut(p, q)
        val ax = p[0] / p[3]; val ay = p[1] / p[3]; val bx = q[0] / q[3]; val by = q[1] / q[3]
        if (!dash) { batch.line(ax, ay, bx, by, wPx + 3, vw, vh, 0x99101820.toInt()); batch.line(ax, ay, bx, by, wPx, vw, vh, c); return }
        val n = 24; for (i in 0 until n step 2) batch.line(ax + (bx - ax) * i / n, ay + (by - ay) * i / n, ax + (bx - ax) * (i + 1) / n, ay + (by - ay) * (i + 1) / n, wPx, vw, vh, c)
    }

    private fun draw(toWorld: Rigid, aim: AimResult): Map<String, Vec2> {
        val sc = scene; batch.begin(); val u = vw / 400f
        for (t in sc.tris) { val c = t.map { clip(toWorld.apply(it)) }; if (c.all { it[3] > 0.05f }) c.map { floatArrayOf(it[0] / it[3], it[1] / it[3]) }.let { batch.triangle(it[0], it[1], it[2], 0x4000A896) } }
        for ((a, b, c) in sc.lines) seg(toWorld.apply(a), toWorld.apply(b), 2.6f * u, c)
        for (i in sc.preview.indices) seg(toWorld.apply(sc.preview[i]), toWorld.apply(sc.preview[(i + 1) % sc.preview.size]), 3f * u, 0xFF40E0D0.toInt(), true)
        aim.live?.let { l ->
            sc.base?.let { seg(toWorld.apply(it), toWorld.apply(l), 2.4f * u, 0xFFFFC700.toInt(), true) }
            clip(toWorld.apply(l)).let { if (it[3] > 0.05f) { batch.dot(it[0] / it[3], it[1] / it[3], 5f * u, vw, vh, 0xCC101820.toInt()); batch.dot(it[0] / it[3], it[1] / it[3], 3.6f * u, vw, vh, 0xFFFFC700.toInt()) } }
        }
        val out = HashMap<String, Vec2>()
        for ((id, p) in sc.points) {
            val c = clip(toWorld.apply(p)); if (c[3] < 0.05f) continue
            val x = c[0] / c[3]; val y = c[1] / c[3]; if (x < -1.1f || x > 1.1f || y < -1.1f || y > 1.1f) continue
            val hi = id == sc.highlight
            batch.dot(x, y, (if (hi) 9f else 5.5f) * u, vw, vh, 0xCC101820.toInt()); batch.dot(x, y, (if (hi) 7f else 4f) * u, vw, vh, if (hi) 0xFF40E0D0.toInt() else -1)
            out[id] = Vec2((x + 1) / 2.0 * vw, (1 - y) / 2.0 * vh)
        }
        batch.flush(); return out
    }

    // ---------- Chụp ----------
    private fun takeShot(f: Frame, cam: Camera, toFrame: Rigid?, block: String?, cb: (Result<Shot>) -> Unit) {
        val img = try { f.acquireCameraImage() } catch (_: NotYetAvailableException) {
            // Vài khung hình đầu có thể chưa có ảnh; thử lại trong khoảng một giây rồi mới báo.
            if (++shotTries < 30) return
            pendingShot = null; cb(Result.failure(IllegalStateException("Camera chưa trả ảnh. Bấm chụp lại."))); return
        } catch (_: ResourceExhaustedException) { pendingShot = null; cb(Result.failure(IllegalStateException("Đang xử lý ảnh trước. Bấm chụp lại sau một giây."))); return
        } catch (_: DeadlineExceededException) { return }
        pendingShot = null
        val shot = try {
            val yuv = copy(img); val rot = toFrame?.let { SensorTransform.upright(it * pose(cam.pose)) } ?: ((sensorOrientation - rotation * 90 + 360) % 360)
            val (t, w, h) = SensorTransform.rotate(rot, yuv.w, yuv.h)
            val k = cam.imageIntrinsics; val d = k.imageDimensions
            // Tư thế và thông số nội tại phải thuộc đúng ảnh này; lệch kích thước thì chỉ lưu tham khảo.
            val pc = if (toFrame != null && block == null && d[0] == yuv.w && d[1] == yuv.h)
                PhotoCamera(toFrame * pose(cam.pose), Intrinsics(k.focalLength[0].toDouble(), k.focalLength[1].toDouble(), k.principalPoint[0].toDouble(), k.principalPoint[1].toDouble(), d[0], d[1]), t) else null
            Result.success(Shot(yuv, rot, pc, w, h, depth(f), block ?: "Đang bám tốt"))
        } catch (e: Exception) { Result.failure(IllegalStateException("Không đọc được ảnh camera. Bấm chụp lại.")) } finally { img.close() }
        cb(shot)
    }

    private fun bytes(i: Image, k: Int): ByteArray { val x = i.planes[k].buffer.duplicate(); x.rewind(); val b = ByteArray(x.remaining()); x.get(b); return b }
    private fun copy(i: Image) = Yuv(i.width, i.height, bytes(i, 0), bytes(i, 1), bytes(i, 2), i.planes[0].rowStride, i.planes[1].rowStride, i.planes[1].pixelStride)

    private fun depth(f: Frame): DepthCopy? {
        if (!depthOn) return null
        val i = try { f.acquireDepthImage16Bits() } catch (_: Exception) { return null }
        try {
            val p = i.planes[0]; val b = p.buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer(); val row = p.rowStride / 2
            val mm = ShortArray(i.width * i.height) { b.get((it / i.width) * row + it % i.width) }
            // Phép đổi là affine nên ba điểm là đủ để xác định.
            val src = floatArrayOf(0f, 0f, 1000f, 0f, 0f, 1000f); val dst = FloatArray(6)
            f.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, src, Coordinates2d.TEXTURE_NORMALIZED, dst)
            val w = i.width.toDouble(); val h = i.height.toDouble()
            return DepthCopy(i.width, i.height, mm, Affine((dst[2] - dst[0]) / 1000 * w, (dst[4] - dst[0]) / 1000 * w, dst[0] * w, (dst[3] - dst[1]) / 1000 * h, (dst[5] - dst[1]) / 1000 * h, dst[1] * h))
        } finally { i.close() }
    }
}
