package vn.vtp.measure3d.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.opengl.GLSurfaceView
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import vn.vtp.measure3d.AimTask
import vn.vtp.measure3d.MainViewModel
import vn.vtp.measure3d.Screen
import vn.vtp.measure3d.ar.ArAvailability
import vn.vtp.measure3d.ar.ArPhase
import vn.vtp.measure3d.ar.ArSupport
import vn.vtp.measure3d.ar.ArTick
import vn.vtp.measure3d.core.draw.DimSpec
import vn.vtp.measure3d.core.draw.DimStyle
import vn.vtp.measure3d.core.draw.Dims
import vn.vtp.measure3d.core.geom.SegmentMetrics
import vn.vtp.measure3d.core.measure.AimLevel
import vn.vtp.measure3d.core.measure.AimTarget
import vn.vtp.measure3d.core.model.ConstraintKind
import vn.vtp.measure3d.core.model.DimRole
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.ObjectType
import vn.vtp.measure3d.core.model.PhotoMode

@Composable
fun MeasureScreen(vm: MainViewModel) {
    val ctx = LocalContext.current; val act = LocalActivity.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    var support by remember { mutableStateOf(ArSupport.CHECKING) }
    LaunchedEffect(Unit) { repeat(25) { support = ArAvailability.check(ctx); if (support != ArSupport.CHECKING) return@LaunchedEffect; delay(200) }; if (support == ArSupport.CHECKING) support = ArSupport.UNKNOWN }
    var ready by remember { mutableStateOf(vm.engine?.hasSession == true) }; var problem by remember { mutableStateOf<String?>(null) }; var installAsked by remember { mutableStateOf(false) }

    // Quay lại từ màn hình cài ARCore hoặc cấp quyền thì tự kiểm tra tiếp.
    val owner = LocalLifecycleOwner.current; var resumed by remember { mutableStateOf(0) }
    DisposableEffect(owner) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { resumed++; granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED } }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    LaunchedEffect(granted, support, resumed) {
        if (!granted || ready || (support != ArSupport.READY && !(support == ArSupport.NEEDS_INSTALL && installAsked)) || act == null) return@LaunchedEffect
        ArAvailability.ensureInstalled(act, false).onSuccess { ok -> if (ok) try { vm.startEngine(act); ready = true; problem = null } catch (e: Exception) { problem = "Không mở được phiên AR (${e.javaClass.simpleName}). Đóng ứng dụng khác đang dùng camera rồi thử lại." } }.onFailure { problem = it.message }
    }
    when {
        support == ArSupport.UNSUPPORTED -> Gate(vm, "Máy này không đo được bằng camera", "ARCore không hỗ trợ thiết bị này. Bạn vẫn có thể nhập số đo thủ công, xem mô hình và xuất báo cáo.", null) {}
        !granted -> Gate(vm, "Cần quyền camera để đo", "Camera chỉ hoạt động trong màn hình này. Ảnh chỉ được lưu khi bạn bấm chụp, và nằm trong vùng mã hóa của dự án.", if (asked && act?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false) "Mở cài đặt quyền" else "Cho phép camera") {
            if (asked && act?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false) ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) else ask.launch(Manifest.permission.CAMERA)
        }
        support == ArSupport.CHECKING -> Gate(vm, "Đang kiểm tra ARCore", "Việc này thường mất vài giây.", null) {}
        problem != null -> Gate(vm, "Chưa mở được màn hình đo", problem!!, "Thử lại") { problem = null; resumed++ }
        support == ArSupport.NEEDS_INSTALL && !ready -> Gate(vm, "Cần Google Play Services for AR", "Đây là thành phần của Google để camera nhận biết không gian. Cần mạng một lần để cài hoặc cập nhật. Sau đó đo được khi không có mạng.", "Cài hoặc cập nhật") { installAsked = true; act?.let { a -> ArAvailability.ensureInstalled(a, true).onFailure { problem = it.message } } }
        support == ArSupport.UNKNOWN && !ready -> Gate(vm, "Chưa xác định được ARCore", "Máy chưa trả lời có hỗ trợ ARCore hay không. Lần đầu có thể cần mạng.", "Kiểm tra lại") { support = ArSupport.CHECKING; act?.let { a -> ArAvailability.ensureInstalled(a, true).onSuccess { if (it) support = ArSupport.READY }.onFailure { problem = it.message } } }
        ready -> LiveMeasure(vm)
        else -> Gate(vm, "Đang mở camera", "Giữ máy hướng về phía cần đo.", null) {}
    }
}

@Composable
private fun Gate(vm: MainViewModel, title: String, text: String, action: String?, onClick: () -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar("Đo bằng camera", vm::back, vm.project?.name.orEmpty())
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(12.dp)) { Text(title, style = MaterialTheme.typography.headlineSmall); Text(text, color = C.Soft, style = MaterialTheme.typography.bodyLarge) }
    BottomPanel { if (action != null) Primary(action, Modifier.fillMaxWidth(), onClick = onClick); Secondary("Xem dự án và nhập tay", Modifier.fillMaxWidth(), onClick = vm::back) }
}

@Composable
private fun LiveMeasure(vm: MainViewModel) {
    val engine = vm.engine ?: return; val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current; val act = LocalActivity.current
    val gl = remember { GLSurfaceView(ctx).apply { preserveEGLContextOnPause = true; setEGLContextClientVersion(2); setEGLConfigChooser(8, 8, 8, 8, 16, 0); setRenderer(engine); renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY } }
    DisposableEffect(owner) {
        // Thứ tự theo hướng dẫn ARCore: mở phiên trước khung vẽ, dừng khung vẽ trước phiên.
        fun on() { engine.resume(); gl.onResume(); gl.keepScreenOn = true }
        fun off() { gl.keepScreenOn = false; gl.onPause(); engine.pause(); vm.flush() }
        var active = false
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && !active) { active = true; on() } else if (e == Lifecycle.Event.ON_PAUSE && active) { active = false; off() } }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); if (active) off() }
    }
    // Dừng khung vẽ trước khi đụng tới phiên AR, như ứng dụng mẫu của Google.
    val quiet: (() -> Unit) -> Unit = { work -> gl.onPause(); work(); gl.onResume() }
    val phase by engine.phase.collectAsState(); val home = act ?: ctx
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(300); engine.supervise(home, quiet) } } }
    LaunchedEffect(phase) { if (phase == ArPhase.Live) vm.noteConfig() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ gl }, Modifier.fillMaxSize())
        MeasureHud(vm)
        (phase as? ArPhase.Failed)?.let { CameraFailed(vm, it) { engine.startOver(home, quiet) } }
    }
}

/** Màn hình lỗi đứng yên tới khi người dùng xử lý, kèm thông tin để báo lỗi. */
@Composable
fun CameraFailed(vm: MainViewModel, f: ArPhase.Failed, retry: () -> Unit) {
    val clip = LocalContext.current.getSystemService(android.content.ClipboardManager::class.java)
    Column(Modifier.fillMaxSize().background(C.Paper)) {
        TopBar("Chưa mở được camera AR", vm::back, vm.project?.name.orEmpty())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Text(f.reason, style = MaterialTheme.typography.bodyLarge); Text("Số đo đã lưu vẫn an toàn.", color = C.Soft)
            CardBox { Text("Thông tin để báo lỗi", style = MaterialTheme.typography.titleSmall); Text(f.details, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall); Text("Không chứa tên công trình, ảnh hay số đo.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = C.Soft) }
        }
        BottomPanel { Primary("Thử lại", Modifier.fillMaxWidth(), onClick = retry); Secondary("Chép thông tin lỗi", Modifier.fillMaxWidth()) { clip.setPrimaryClip(android.content.ClipData.newPlainText("VTP Measure 3D", f.details)); vm.message = "Đã chép. Dán vào tin nhắn để gửi." }; Secondary("Xem dự án và nhập tay", Modifier.fillMaxWidth(), onClick = vm::back) }
    }
}

/** Toàn bộ lớp điều khiển phủ trên camera; tách riêng để kiểm thử được khi không có AR. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasureHud(vm: MainViewModel) {
    val tick by vm.tick.collectAsState(); val p = vm.project ?: return; val view = LocalView.current
    var tools by remember { mutableStateOf(false) }; var pick by remember { mutableStateOf<String?>(null) }
    val snap = vm.snapCandidate(tick)
    val buzz = { view.performHapticFeedback(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY) }
    Box(Modifier.fillMaxSize()) {
        Overlay(vm, tick, snap)
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp), Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Round(Icons.Pause, "Tạm dừng", 48) { vm.back() }
                Spacer(Modifier.width(8.dp)); Box(Modifier.weight(1f)) { Status(vm, tick) }
                Spacer(Modifier.width(8.dp)); Round(Icons.Torch, if (vm.torch) "Tắt đèn" else "Bật đèn", 48, vm.torch) { vm.toggleTorch() }
            }
            TaskBanner(vm) { pick = it }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Readout(vm, tick, snap)
            vm.lastShot?.let { ShotCard(vm) } ?: vm.lastEdge?.let { QuickClass(vm, it) }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
                Chip("Ngắm: ${vm.target.label}", vm.target != AimTarget.AUTO, true) { vm.chooseTarget(AimTarget.entries[(vm.target.ordinal + 1) % AimTarget.entries.size]) }
                Chip("Tự do", vm.constraint == ConstraintKind.FREE, true) { vm.choose(ConstraintKind.FREE) }
                Chip("Phương đứng", vm.constraint == ConstraintKind.VERTICAL, true) { vm.choose(ConstraintKind.VERTICAL) }
                Chip("Phương ngang", vm.constraint == ConstraintKind.HORIZONTAL, true) { vm.choose(ConstraintKind.HORIZONTAL) }
                if (p.geo.faces.isNotEmpty()) Chip("Bám mặt" + (vm.planeFace?.takeIf { vm.constraint == ConstraintKind.PLANE }?.let { " ${p.geo.face(it)?.code}" } ?: ""), vm.constraint == ConstraintKind.PLANE, true) { pick = "plane" }
                Chip(if (vm.snapOn) "Bắt dính: bật" else "Bắt dính: tắt", vm.snapOn, true) { vm.snapOn = !vm.snapOn }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                Labeled("Hoàn tác") { Round(Icons.Undo, "Hoàn tác", 54, enabled = vm.canUndo) { vm.undo() } }
                Labeled("Chụp") { Round(Icons.Camera, "Chụp kèm số đo, chế độ ${vm.photoMode.label}", 60, enabled = !vm.shooting && tick != null) { vm.shoot() } }
                PlaceButton(vm, tick, snap) { if (vm.confirm()) buzz() }
                Labeled("Ngắt nét") { Round(Icons.Break, "Ngắt nét", 54, enabled = p.geo.activePoint != null) { vm.penUp() } }
                Labeled("Công cụ") { Round(Icons.Tools, "Mở bảng công cụ", 54) { tools = true } }
            }
        }
    }
    if (tools) ModalBottomSheet({ tools = false }, sheetState = rememberModalBottomSheetState(true), containerColor = Color.White) { ToolSheet(vm, { tools = false }) { tools = false; pick = it } }
    pick?.let { k -> PickSheet(vm, k, tick) { pick = null } }
    vm.refineReview?.let { m -> val g = p.geo; val n = vm.refinePreview(m); val max = m.maxOf { (id, q) -> vm.engine?.scene?.points?.get(id)?.dist(q) ?: 0.0 }
        Ask("Cập nhật số đo?", "Cập nhật", vm::acceptRefine, { vm.declineRefine(max) }, cancel = "Giữ số cũ") {
            Text("ARCore đã quan sát thêm và xác định lại vị trí các điểm. Chưa có thước đối chứng nên không khẳng định số mới đúng hơn.")
            g.edges.mapNotNull { e -> val a = g.value(e); val b = n?.edge(e.id)?.let { n.value(it) }; if (a == null || b == null || kotlin.math.abs(a - b) < 0.005) null else "${g.code(e)}: ${Fmt.length(a, p.unit)} thành ${Fmt.length(b, p.unit)}" }.ifEmpty { listOf("Chiều dài các đoạn gần như không đổi, chủ yếu đổi vị trí.") }.take(10).forEach { Text(it, style = MaterialTheme.typography.titleSmall) }
            Text("Có thể hoàn tác. Số đo gốc vẫn được giữ.", style = MaterialTheme.typography.bodySmall, color = C.Soft)
        } }
    vm.pendingMove?.let { m -> val g = p.geo; val old = g.point(m.pointId)!!
        Ask("Đo lại điểm ${old.code}?", "Cập nhật", vm::applyMove, vm::cancelMove) {
            Text("Điểm dịch ${Fmt.length(old.pos.dist(m.placement.pos), p.unit)} so với vị trí cũ."); ImpactText(vm, m.impact); Text("Số đo gốc vẫn được giữ trong lịch sử. Có thể hoàn tác.", style = MaterialTheme.typography.bodySmall, color = C.Soft)
        } }
}

@Composable
fun ImpactText(vm: MainViewModel, i: vn.vtp.measure3d.core.model.Impact) { val g = vm.project!!.geo
    if (i.edges.isNotEmpty()) Text("Đoạn bị ảnh hưởng: ${i.edges.joinToString { g.code(it) }}"); if (i.faces.isNotEmpty()) Text("Mặt bị ảnh hưởng: ${i.faces.joinToString { it.code }}")
    if (i.photos.isNotEmpty()) Text("Ảnh có ghi các đoạn này: ${i.photos.joinToString { it.code }}. Ảnh vẫn giữ số lúc chụp.") }

@Composable
private fun Overlay(vm: MainViewModel, t: ArTick?, snap: String?) {
    val p = vm.project ?: return; val g = p.geo
    Canvas(Modifier.fillMaxSize()) {
        val kx = if (t == null || t.w == 0) 1f else size.width / t.w; val u = size.width / 400f
        if (t != null) {
            val st = DimStyle.photo(size.width * 1.35)
            val specs = g.edges.filter { !it.derived || it.id == vm.lastEdge }.mapNotNull { e -> val a = t.screen[e.a]; val b = t.screen[e.b]; val v = g.value(e); if (a == null || b == null || v == null || (b - a).len * kx < 60 * u) null else DimSpec(e.id, a * kx.toDouble(), b * kx.toDouble(), a * kx.toDouble(), b * kx.toDouble(), g.code(e) + " " + Fmt.length(v, p.unit, g.precise(e)), highlight = e.id == vm.lastEdge, inline = true) }
            val ops = Dims.ops(Dims.place(specs, size.width.toDouble(), size.height.toDouble(), st, true), st).filterNot { it is vn.vtp.measure3d.core.draw.Op.Line || it is vn.vtp.measure3d.core.draw.Op.Dot }
            val codes = g.points.flatMap { q -> val s = t.screen[q.id] ?: return@flatMap emptyList(); val at = s * kx.toDouble() + vn.vtp.measure3d.core.geom.Vec2(9.0 * u, -11.0 * u); val w = vn.vtp.measure3d.core.draw.Font.bold.width(q.code, 13.0 * u)
                listOf(vn.vtp.measure3d.core.draw.Op.Shape(listOf(vn.vtp.measure3d.core.draw.rect(at.x - 3 * u, at.y - 8 * u, w + 6 * u, 16.0 * u, 4.0 * u)), 0xCC101C26.toInt()), vn.vtp.measure3d.core.draw.Op.Text(at, q.code, 13.0 * u, if (q.id == snap) 0xFF40E0D0.toInt() else -1, true)) }
            drawIntoCanvas { vm.renderer.draw(it.nativeCanvas, ops + codes) }
        }
        // Tâm ngắm cố định giữa màn hình.
        val col = when (t?.aim?.state?.level) { AimLevel.STABLE -> C.TealLight; AimLevel.CHECK -> C.Marker; else -> Color.White }
        val c = center; val r = 17 * u; val done = t?.aim?.state?.progress ?: 0f
        drawCircle(Color(0x99000000), r, c, style = Stroke(4.5f * u)); drawCircle(col.copy(alpha = .45f), r, c, style = Stroke(2.2f * u))
        drawArc(col, -90f, 360f * done, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(3f * u, cap = StrokeCap.Round))
        for ((dx, dy) in listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)) drawLine(col, Offset(c.x + dx * r, c.y + dy * r), Offset(c.x + dx * (r + 8 * u), c.y + dy * (r + 8 * u)), 2.4f * u)
        drawCircle(Color.Black, 3.4f * u, c); drawCircle(if (snap != null) C.TealLight else col, 2.3f * u, c)
    }
}

@Composable
private fun Status(vm: MainViewModel, t: ArTick?) {
    val phase = vm.engine?.phase?.collectAsState()?.value; val opening = (phase as? ArPhase.Starting)?.text ?: "Đang mở camera"
    val s = t?.aim?.state; val lv = s?.level ?: AimLevel.BLOCKED; val settling = s != null && lv == AimLevel.BLOCKED && s.progress > 0f
    val col = if (settling || s == null) Color.White else when (lv) { AimLevel.STABLE -> C.TealLight; AimLevel.CHECK -> C.Marker; AimLevel.BLOCKED -> Color(0xFFFF9B85) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Panel).padding(horizontal = 14.dp, vertical = 9.dp).semantics(true) { liveRegion = LiveRegionMode.Polite }) {
        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(CircleShape).background(col)); Spacer(Modifier.width(8.dp)); Text(if (s == null) "Đang chuẩn bị" else if (settling) "Giữ yên" else lv.label, color = col, style = MaterialTheme.typography.titleSmall) }
        if (s != null) { Text(s.reason, color = Color.White, style = MaterialTheme.typography.bodyMedium); if (lv != AimLevel.STABLE) Text(s.action, color = Color(0xFFCAD7DF), style = MaterialTheme.typography.bodySmall) } else { Text(opening, color = Color.White, style = MaterialTheme.typography.bodyMedium); Text("Mất vài giây. Nếu không được, ứng dụng sẽ báo lý do.", color = Color(0xFFCAD7DF), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun TaskBanner(vm: MainViewModel, pick: (String) -> Unit) {
    val g = vm.project?.geo ?: return
    @Composable fun box(title: String, text: String, buttons: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Panel).padding(12.dp), Arrangement.spacedBy(6.dp)) { Text(title, color = C.TealLight, style = MaterialTheme.typography.titleSmall); if (text.isNotEmpty()) Text(text, color = Color.White, style = MaterialTheme.typography.bodySmall); Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { buttons() } }
    val task = vm.task; val a = vm.align; val fp = vm.facePreview; val t by vm.tick.collectAsState(); val lost = t?.message == vn.vtp.measure3d.ar.ArEngine.ANCHORS_LOST
    when {
        task is AimTask.Mark -> box("Ngắm lại đúng điểm ${g.point(task.pointId)?.code}" + if (task.check) " (mốc kiểm tra)" else "", "Đưa tâm vào đúng vị trí đã đo trước đây rồi bấm chốt.") { Chip("Bỏ qua", false, true) { vm.startTask(AimTask.Place) } }
        task is AimTask.Closure -> box("Đo khép vòng tại ${g.point(task.pointId)?.code}", "Ngắm lại mốc cũ như một điểm mới. Bắt dính đang tắt để thấy độ lệch thật.") { Chip("Thôi", false, true) { vm.startTask(AimTask.Place) } }
        task is AimTask.Remeasure -> box("Đo lại điểm ${g.point(task.pointId)?.code}", "Ngắm vị trí đúng rồi bấm chốt. Ứng dụng sẽ cho xem các đoạn bị ảnh hưởng trước khi đổi.") { Chip("Thôi", false, true) { vm.startTask(AimTask.Place) } }
        task is AimTask.Reseat -> box("Căn lại nét vào điểm ${g.point(task.pointId)?.code}", "Đưa tâm vào đúng chỗ thật của điểm này ngoài hiện trường, không ngắm vào nét vẽ, rồi bấm chốt. Số đo không đổi.") { Chip("Thôi", false, true) { vm.startTask(AimTask.Place) } }
        a != null -> box("Nhận diện lại mốc chung", buildString { append("Đã ngắm: "); append(a.pairs.joinToString { it.code }.ifEmpty { "chưa có" }); a.check?.let { append(". Mốc kiểm tra: ${it.code}") }; append(". "); a.problem?.let { append(it) }
            a.result?.let { r -> append("Lệch tại mốc: lớn nhất ${Fmt.length(r.max, vm.project!!.unit)}"); r.checkDeviation?.let { append(", mốc kiểm tra ${Fmt.length(it, vm.project!!.unit)}") }; append(". Bạn quyết định có ghép hay không.") } }) {
            Chip("Chọn mốc", false, true) { pick("mark") }; if (a.pairs.size >= 3) Chip("Mốc kiểm tra", false, true) { pick("check") }; if (a.pairs.isNotEmpty()) Chip("Bỏ ${a.pairs.last().code}", false, true) { vm.dropMark(a.pairs.last().pointId) }; if (a.result != null) Chip("Ghép khu vực", true, true) { vm.acceptAlign() }; Chip("Thôi", false, true) { vm.cancelAlign() } }
        fp != null -> { val r = fp.report; box("Đường bao " + fp.loop.joinToString("–") { g.point(it)!!.code }, if (r.valid) "Diện tích ${Fmt.area(r.gross)}, chu vi ${Fmt.length(r.perimeter, vm.project!!.unit)}. " + r.issues.joinToString(". ") { it.text } else r.issues.joinToString(". ") { it.text }) {
            if (r.valid) { Chip("Khép mặt", true, true) { vm.closeFace() }; if (g.faces.isNotEmpty()) Chip("Là ô mở trên mặt…", false, true) { pick("opening") } }; Chip("Thôi", false, true) { vm.cancelFace() } } }
        lost -> box("Chưa nhận lại được chỗ đo trước", "Quay về nơi vừa đo và lia máy chậm. Nếu vẫn không được, mở khu vực mới rồi nhận diện lại các mốc chung.") { Chip("Mở khu vực mới", false, true) { vm.newArea() } }
        t?.drift != null -> box("Nét vẽ đang lệch nền khoảng ${Fmt.length(kotlin.math.abs(t!!.drift!!), vm.project!!.unit)}", "Lia máy chậm quanh ô vài giây để app tự khớp. Nếu vẫn lệch, căn lại vào một góc thật.") { Chip("Căn lại nét", true, true) { pick("reseat") } }
        vm.refineReview == null && vm.refineOffer(t) != null -> { val (m, max) = vm.refineOffer(t)!!; box("Vị trí ${m.size} điểm đã rõ hơn", "ARCore tinh chỉnh tới ${Fmt.length(max, vm.project!!.unit)}. Số đo chỉ đổi khi bạn đồng ý.") { Chip("Xem thay đổi", true, true) { vm.refineReview = m }; Chip("Giữ số cũ", false, true) { vm.declineRefine(max) } } }
        vm.needsAlign && !vm.separateOk -> box("Phiên mới chưa khớp với số đo cũ", "Ngắm lại ít nhất 3 mốc cũ không thẳng hàng để đo nối. Nếu chưa đủ mốc, có thể đo khu vực riêng và căn chỉnh sau.") { Chip("Nhận diện lại mốc", true, true) { vm.startAlign() }; Chip("Đo khu vực riêng", false, true) { vm.acceptSeparate() } }
    }
}

@Composable
private fun Readout(vm: MainViewModel, t: ArTick?, snap: String?) {
    val p = vm.project ?: return; val g = p.geo; val live = t?.aim?.live ?: return; val base = g.activePoint?.let { t.let { _ -> vm.engine?.scene?.base } } ?: return
    if (vm.task != AimTask.Place) return
    val m = SegmentMetrics(base, live); val c = g.point(g.activePoint!!)!!.code
    Column(Modifier.clip(RoundedCornerShape(14.dp)).background(C.Panel).padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Từ $c · " + Fmt.length(m.length3d, p.unit), color = C.Marker, style = MaterialTheme.typography.headlineSmall)
        Text("Ngang ${Fmt.length(m.horizontal, p.unit)} · Chênh cao ${Fmt.length(m.dz, p.unit)}" + (t.aim.shiftM?.let { " · Dời ${Fmt.length(it, p.unit)}" } ?: ""), color = Color.White, style = MaterialTheme.typography.bodySmall)
        if (snap != null) Text("Bắt dính vào ${g.point(snap)?.code}", color = C.TealLight, style = MaterialTheme.typography.labelMedium) else if (vm.constraint != ConstraintKind.FREE && t.aim.note.isNotEmpty()) Text(t.aim.note, color = C.TealLight, style = MaterialTheme.typography.labelMedium)
    }
}

/** Phân loại đoạn vừa chốt bằng một chạm. */
@Composable
private fun QuickClass(vm: MainViewModel, id: String) {
    val g = vm.project!!.geo; val e = g.edge(id) ?: return; if (g.objectOfEdge(id) != null) return; val m = g.metrics(e) ?: return
    val opts = if (m.height > m.horizontal) listOf(Triple("Cao cột", ObjectType.COLUMN, DimRole.HEIGHT), Triple("Cao thông thủy cổng", ObjectType.GATE, DimRole.CLEAR_HEIGHT), Triple("Cao trụ cổng", ObjectType.GATE, DimRole.PILLAR_HEIGHT), Triple("Cao tường", ObjectType.WALL, DimRole.HEIGHT), Triple("Cao cửa", ObjectType.DOOR, DimRole.CLEAR_HEIGHT))
    else listOf(Triple("Rộng tường", ObjectType.WALL, DimRole.WIDTH), Triple("Rộng thông thủy cổng", ObjectType.GATE, DimRole.CLEAR_WIDTH), Triple("Rộng phủ bì cổng", ObjectType.GATE, DimRole.OVERALL_WIDTH), Triple("Rộng cửa", ObjectType.DOOR, DimRole.CLEAR_WIDTH), Triple("Dầm, đà", ObjectType.BEAM, DimRole.LENGTH))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text("${g.code(e)} là:", color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Panel).padding(8.dp)); opts.forEach { (l, t, r) -> Chip(l, false, true) { vm.classify(id, t, r, true) } } }
}

@Composable
private fun ShotCard(vm: MainViewModel) {
    val s = vm.lastShot ?: return; val ph = vm.project?.photo(s.photoId) ?: return
    val bmp by produceState<android.graphics.Bitmap?>(null, s.photoId) { value = vm.bitmap(ph, 360) }
    var note by remember(s.photoId) { mutableStateOf<String?>(null) }
    Column(Modifier.padding(horizontal = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Panel).padding(10.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            bmp?.let { Image(it.asImageBitmap(), "Ảnh ${ph.code}", Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).clickable { vm.go(Screen.PhotoView(ph.id)) }, contentScale = ContentScale.Crop) }
            Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text("Đã lưu ${ph.code} · ${ph.kind.label}", color = Color.White, style = MaterialTheme.typography.titleSmall); Text(s.advice.firstOrNull() ?: "${ph.dims.count(vn.vtp.measure3d.core.photo.PhotoDims::drawable)} kích thước đã ghi lên ảnh", color = Color(0xFFCAD7DF), style = MaterialTheme.typography.bodySmall) }
            IconButton({ vm.lastShot = null }) { Icon(Icons.Close, "Đóng", tint = Color.White) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Chip("Xem", false, true) { vm.go(Screen.PhotoView(ph.id)) }; Chip("Chụp lại", false, true) { vm.deletePhoto(ph.id); vm.shoot() }; Chip("Ghi chú", false, true) { note = ph.note }; Chip("Xóa ảnh", false, true) { vm.deletePhoto(ph.id) } }
    }
    note?.let { n -> Ask("Ghi chú cho ${ph.code}", "Lưu", { vm.edit { it.updatePhoto(ph.id, "Ghi chú ảnh ${ph.code}") { x -> x.copy(note = n) } }; note = null }, { note = null }) { Field("Ghi chú", n, single = false) { note = it } } }
}

@Composable
private fun PlaceButton(vm: MainViewModel, t: ArTick?, snap: String?, onClick: () -> Unit) {
    val g = vm.project!!.geo; val ok = t != null && t.tracking && (snap != null || t.aim.state.placement != null)
    val text = when (val k = vm.task) { is AimTask.Remeasure -> "Chốt lại"; is AimTask.Closure, is AimTask.Mark -> "Chốt mốc"; is AimTask.Reseat -> "Căn vào đây"; AimTask.Place -> if (snap != null) "Nối tới ${g.point(snap)?.code}" else if (g.activePoint == null) "Đặt điểm đầu" else "Đặt điểm" }
    Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).alpha(if (ok) 1f else .55f).clip(CircleShape).background(if (ok) C.Marker else Color(0xFF8A979F)).clickable(enabled = ok, onClick = onClick).semantics { contentDescription = text }, Alignment.Center) { Icon(if (vm.task == AimTask.Place && snap == null) Icons.Add else Icons.Check, null, Modifier.size(42.dp), tint = C.Ink) }
        Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x99101C26)).padding(horizontal = 6.dp))
    }
}

@Composable
private fun Labeled(text: String, content: @Composable () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) { content(); Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x99101C26)).padding(horizontal = 4.dp)) }

@Composable
private fun Round(icon: ImageVector, label: String, size: Int, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).alpha(if (enabled) 1f else .5f).clip(CircleShape).background(if (on) C.TealLight else C.Panel).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Icon(icon, null, Modifier.size((size * .46).dp), tint = if (on) C.Ink else Color.White) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolSheet(vm: MainViewModel, close: () -> Unit, pick: (String) -> Unit) {
    val p = vm.project ?: return; val g = p.geo
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(), Arrangement.spacedBy(10.dp)) {
        @Composable fun tool(t: String, d: String, on: Boolean = true, f: () -> Unit) = CardBox(Modifier.alpha(if (on) 1f else .45f), if (on) f else null) { Text(t, style = MaterialTheme.typography.titleSmall); Text(d, style = MaterialTheme.typography.bodySmall, color = C.Soft) }
        tool("Khép mặt", if (g.activePoint == null) "Cần một điểm đang chọn" else "Từ ${g.point(g.activePoint!!)?.code} quay về đỉnh bạn chọn, xem trước rồi mới tạo", g.activePoint != null) { pick("face") }
        tool("Nối từ điểm cũ", "Tạo nhánh mới, giữ nguyên phần đã đo", g.points.isNotEmpty()) { pick("branch") }
        tool("Làm lại", "Khôi phục thao tác vừa hoàn tác", vm.canRedo) { vm.redo(); close() }
        tool("Căn lại nét vẽ", "Dùng khi nét lệch khỏi vật thật. Ngắm lại một góc cũ, số đo giữ nguyên", g.points.isNotEmpty() && !vm.needsAlign) { pick("reseat") }
        tool("Đo lại một điểm", "Xem các đoạn bị ảnh hưởng trước khi cập nhật", g.points.isNotEmpty()) { pick("remeasure") }
        tool("Kiểm tra khép vòng", "Đo độc lập một mốc cũ để biết độ lệch tích lũy", g.points.isNotEmpty() && !vm.needsAlign) { pick("closure") }
        tool("Nhận diện lại mốc chung", "Ghép phiên này với số đo cũ", vm.needsAlign) { vm.startAlign(); close() }
        Text("Bề mặt đang ngắm", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { AimTarget.entries.forEach { t -> Chip(t.label, vm.target == t) { vm.chooseTarget(t) } } }
        Text("Chế độ chụp", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { PhotoMode.entries.forEach { m -> Chip(m.label, vm.photoMode == m) { vm.photoMode = m } } }
        if (g.objects.isNotEmpty()) { Text("Đối tượng đang đo", style = MaterialTheme.typography.titleSmall); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Tự chọn", vm.currentObject == null) { vm.currentObject = null }; g.objects.forEach { o -> Chip(o.title, vm.currentObject == o.id) { vm.currentObject = o.id } } } }
        Text("Khu vực", style = MaterialTheme.typography.titleSmall); ZoneChips(vm)
        Text(vm.engine?.configText.orEmpty() + ". Camera giữ trường nhìn gốc, không thu phóng khi đo.", style = MaterialTheme.typography.bodySmall, color = C.Soft)
        Primary("Xem mô hình và số đo", Modifier.fillMaxWidth(), Icons.Cube) { close(); vm.back() }; Spacer(Modifier.size(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoneChips(vm: MainViewModel) {
    val g = vm.project!!.geo; var add by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Chưa xếp nhóm", g.activeZone == null) { vm.edit { it.setActiveZone(null) } }; g.zones.forEach { z -> Chip(z.name, g.activeZone == z.id) { vm.edit { it.setActiveZone(z.id) } } }; Chip("+ Thêm khu vực", false) { add = true } }
    if (add) { var n by remember { mutableStateOf("") }; var l by remember { mutableStateOf("") }; var r by remember { mutableStateOf("") }
        Ask("Thêm khu vực", "Thêm", { vm.edit { it.addZone(n.trim(), l.trim(), r.trim()) }; add = false }, { add = false }, n.isNotBlank()) { Field("Tên khu vực", n) { n = it }; Field("Tầng", l) { l = it }; Field("Phòng", r) { r = it }; Text("Điểm, đoạn và mặt đo sau đó sẽ vào khu vực này.", style = MaterialTheme.typography.bodySmall, color = C.Soft) } }
}

/** Chọn một đỉnh hoặc một mặt theo mã. Đỉnh gần tâm ngắm xếp trước để thao tác nhanh. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PickSheet(vm: MainViewModel, kind: String, now: ArTick?, close: () -> Unit) {
    // Giữ thứ tự tại lúc mở để các mã không nhảy chỗ dưới ngón tay.
    val g = vm.project?.geo ?: return; val t = remember(kind) { now }
    val title = mapOf("face" to "Khép về đỉnh nào?", "branch" to "Nối tiếp từ điểm nào?", "remeasure" to "Đo lại điểm nào?", "closure" to "Kiểm tra lại mốc nào?", "reseat" to "Bạn sẽ ngắm lại góc thật nào?", "mark" to "Bạn sẽ ngắm lại mốc nào?", "check" to "Mốc nào dùng để kiểm tra?", "plane" to "Bám theo mặt nào?", "opening" to "Ô mở nằm trên mặt nào?")
    ModalBottomSheet(close, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().verticalScroll(rememberScrollState()).heightIn(min = 160.dp), Arrangement.spacedBy(12.dp)) {
            Text(title.getValue(kind), style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (kind == "plane" || kind == "opening") g.faces.forEach { f -> Chip(f.code + (g.objectOfFace(f.id)?.let { " · ${it.title}" } ?: ""), false) { close(); if (kind == "plane") vm.choosePlane(f.id) else vm.closeOpening(f.id) } }
                else {
                    val c = t?.let { vn.vtp.measure3d.core.geom.Vec2(it.w / 2.0, it.h / 2.0) }
                    g.points.filter { q -> when (kind) { "face" -> q.id != g.activePoint; "mark", "check" -> g.aligned(q); else -> true } }.sortedBy { q -> val s = t?.screen?.get(q.id); if (s == null || c == null) Double.MAX_VALUE else (s - c).len }.forEach { q ->
                        Chip(q.code + if (q.name.isNotBlank()) " · ${q.name}" else "", q.id == g.activePoint) { close(); when (kind) { "face" -> vm.proposeFace(q.id); "branch" -> vm.continueFrom(q.id); "remeasure" -> vm.startTask(AimTask.Remeasure(q.id)); "closure" -> vm.startTask(AimTask.Closure(q.id)); "reseat" -> vm.startTask(AimTask.Reseat(q.id)); "mark" -> vm.aimMark(q.id, false); "check" -> vm.aimMark(q.id, true) } }
                    }
                }
            }
        }
    }
}
