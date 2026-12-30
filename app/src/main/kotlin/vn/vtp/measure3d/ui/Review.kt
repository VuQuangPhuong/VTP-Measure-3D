@file:OptIn(ExperimentalLayoutApi::class)

package vn.vtp.measure3d.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.vtp.measure3d.MainViewModel
import vn.vtp.measure3d.Screen
import vn.vtp.measure3d.core.draw.*
import vn.vtp.measure3d.core.export.*
import vn.vtp.measure3d.core.geom.*
import vn.vtp.measure3d.core.model.*
import vn.vtp.measure3d.core.photo.*

private val TABS = listOf("Mô hình" to Icons.Cube, "Bảng" to Icons.Table, "Ảnh" to Icons.Photo, "Kiểm tra" to Icons.Warning)

@Composable
fun ReviewScreen(vm: MainViewModel, start: Int) {
    val p = vm.project ?: return
    var tab by remember { mutableStateOf(start) }; var menu by remember { mutableStateOf(false) }; var dialog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(p.geo.faces, p.photos) { vm.refreshFaceImages() }
    Column(Modifier.fillMaxSize()) {
        TopBar(p.name, vm::back, (if (p.synthetic) "Dữ liệu giả lập · " else "") + "${p.geo.edges.size} đoạn, ${p.geo.faces.size} mặt, ${p.photos.size} ảnh") {
            IconButton(vm::undo, enabled = vm.canUndo) { Icon(Icons.Undo, "Hoàn tác") }
            Box { IconButton({ menu = true }) { Icon(Icons.More, "Thao tác với dự án") }
                DropdownMenu(menu, { menu = false }, containerColor = Color.White) {
                    @Composable fun item(t: String, on: Boolean = true, f: () -> Unit) = DropdownMenuItem({ Text(t) }, { menu = false; f() }, enabled = on)
                    item("Làm lại", vm.canRedo, vm::redo); item("Nhập điểm bằng tay") { dialog = "manual" }; item("Khu vực và nhóm") { dialog = "zones" }; item("Khối kín và thể tích") { dialog = "solid" }
                    item("Thông tin và ngưỡng") { dialog = "info" }; item("Hoàn tất dự án") { dialog = "final" }; item("Lịch sử và phiên bản") { dialog = "history" }
                } }
        }
        Box(Modifier.weight(1f)) { when (tab) { 0 -> ModelTab(vm); 1 -> TableTab(vm) { tab = 0 }; 2 -> PhotosTab(vm); else -> ChecksTab(vm) } }
        Column(Modifier.background(Color.White).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) { Primary(if (p.geo.points.isEmpty()) "Bắt đầu đo" else "Đo tiếp", Modifier.weight(1f), Icons.Add) { vm.go(Screen.Measure) }; Secondary("Xuất báo cáo", Modifier.weight(1f), Icons.Share) { vm.go(Screen.Export) } }
            Row(Modifier.fillMaxWidth()) { TABS.forEachIndexed { i, (t, ic) -> val col = if (i == tab) C.Teal else C.Soft
                Column(Modifier.weight(1f).clickable { tab = i }.heightIn(min = 54.dp).padding(vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) { Icon(ic, null, Modifier.size(22.dp), tint = col); Text(t, color = col, style = MaterialTheme.typography.labelMedium) } } }
        }
    }
    when (dialog) { "manual" -> ManualDialog(vm, vm.selection?.takeIf { it.first == "point" }?.second ?: p.geo.activePoint) { dialog = null }; "zones" -> Ask("Khu vực đang dùng", "Xong", { dialog = null }, { dialog = null }) { ZoneChips(vm) }; "solid" -> SolidDialog(vm) { dialog = null }; "info" -> InfoDialog(vm) { dialog = null }
        "final" -> Ask("Hoàn tất dự án?", "Lưu phiên bản", { vm.edit { it.finalize() }; dialog = null; vm.message = "Đã lưu phiên bản ${vm.project!!.finals.last().no}. Dự án vẫn sửa và xuất lại được." }, { dialog = null }) { val w = Stats.warnings(p); Text("Ứng dụng lưu một phiên bản có thể mở lại. Các đường còn hở được giữ nguyên, không tự khép."); if (w.isNotEmpty()) Text("Còn ${w.size} mục cần kiểm tra. Xem ở thẻ Kiểm tra trước khi xuất.", color = C.Warn) }
        "history" -> Ask("Lịch sử và phiên bản", "Đóng", { dialog = null }, { dialog = null }, cancel = "") { p.finals.reversed().forEach { f -> Row(verticalAlignment = Alignment.CenterVertically) { Text("Phiên bản ${f.no}, ${timeText(f.at)}", Modifier.weight(1f)); Chip("Mở lại", false) { vm.edit { it.restoreFinal(f.no) }; dialog = null } } }; p.history.takeLast(60).reversed().forEach { Text("${timeText(it.at)} · ${it.text}", style = MaterialTheme.typography.bodySmall) } } }
}

// ---------- Mô hình ----------
private enum class Cam(val label: String) { PERSPECTIVE("Phối cảnh"), PLAN("Mặt bằng"), ELEVATION("Mặt đứng") }

@Composable
private fun ModelTab(vm: MainViewModel) {
    val p = vm.project ?: return; val g = p.geo
    var cam by remember { mutableStateOf(Cam.PERSPECTIVE) }; var opts by remember { mutableStateOf(ViewOptions()) }; var hidden by remember { mutableStateOf(emptySet<String?>()) }; var face by remember { mutableStateOf<String?>(null) }; var frame by remember { mutableStateOf<String?>(null) }
    val loose = g.frames.filter { f -> f.toSite == null && g.points.any { it.frameId == f.id } }
    val scene = remember(g, p.unit, hidden, vm.faceImages, frame) { Scene.build(g, p.unit, frame, hidden, if (frame == null) vm.faceImages else emptyMap()) }
    var yaw by remember { mutableFloatStateOf(-140f) }; var pitch by remember { mutableFloatStateOf(28f) }; var zoom by remember { mutableFloatStateOf(1f) }; var pan by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(p.id) { val c = scene.center; val d = p.photos.mapNotNull { ph -> ph.camera?.let { k -> g.frameMap[ph.frameId]?.toSite?.let { (it * k.pose).t - c } } }.fold(Vec3.ZERO) { a, v -> a + Vec3(v.x, v.y, 0.0).unit() }; if (d.len > .3) yaw = Math.toDegrees(kotlin.math.atan2(d.y, d.x)).toFloat() + 28f }
    LaunchedEffect(cam) { zoom = 1f; pan = Offset.Zero }
    var size by remember { mutableStateOf(IntSize.Zero) }; var moving by remember { mutableStateOf(false) }; var out by remember { mutableStateOf<RenderedView?>(null) }; var k by remember { mutableFloatStateOf(1f) }
    val photos = if (frame == null) p.photos.mapNotNull { ph -> g.frameMap[ph.frameId]?.toSite?.takeIf { ph.camera != null }?.let { ph to it } } else emptyList()
    val sel = vm.selection
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    LaunchedEffect(scene, size, cam, opts, yaw, pitch, zoom, pan, sel, moving, face, photos) {
        if (size.width < 8 || scene.points.isEmpty()) { out = null; return@LaunchedEffect }
        // Khi đang xoay thì dựng nửa độ phân giải để mượt, dừng tay thì dựng nét.
        val q = (if (moving) 0.5f else 1f) * minOf(1f, 1300f / maxOf(size.width, size.height)); val w = (size.width * q).toInt(); val h = (size.height * q).toInt(); val s = density * q * 1.15
        out = withContext(Dispatchers.Default) {
            val o = opts.copy(highlight = setOfNotNull(sel?.second) + (g.obj(sel?.second ?: "")?.let { it.edgeIds + it.faceIds } ?: emptyList()), scale = s)
            val f = scene.faces.firstOrNull { it.id == face } ?: scene.faces.firstOrNull { it.valid && kotlin.math.abs(it.plane.n.z) < .95 }
            val base = when (cam) { Cam.PERSPECTIVE -> ModelRenderer.perspective(scene, w, h, yaw.toDouble(), pitch.toDouble(), zoom.toDouble()); Cam.PLAN -> ModelRenderer.plan(scene, w, h, 40 * s, photos.map { (a, t) -> (t * a.camera!!.pose).t }); Cam.ELEVATION -> if (f == null) null else ModelRenderer.elevation(f, w, h, 56 * s, photos.firstOrNull { (a, _) -> g.face(f.id)!!.textures.any { it.photoId == a.id } || g.objectOfFace(f.id)?.id in a.objectIds }?.let { (a, t) -> (t * a.camera!!.pose).t }) }
            base?.let { b ->
                val post = Affine.translate(pan.x * q.toDouble(), pan.y * q.toDouble()) * if (cam == Cam.PERSPECTIVE) Affine.ID else Affine.translate(w / 2.0, h / 2.0) * Affine.scale(zoom.toDouble()) * Affine.translate(-w / 2.0, -h / 2.0)
                ModelRenderer.render(if (cam == Cam.ELEVATION) ModelRenderer.onlyFace(scene, g, f!!.id) else scene, View(b.pose, b.fx, b.fy, b.cx, b.cy, b.ortho, w, h, post), if (cam == Cam.ELEVATION) o.copy(dimensioned = true) else o, if (cam == Cam.ELEVATION) emptyList() else photos)
            }
        }
        k = 1 / q
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) { Cam.entries.forEach { c -> Chip(c.label, cam == c) { cam = c } }; loose.forEach { f -> Chip("${f.name} (chưa căn chỉnh)", frame == f.id) { frame = if (frame == f.id) null else f.id } } }
        if (cam == Cam.ELEVATION) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 6.dp), Arrangement.spacedBy(8.dp)) { scene.faces.forEach { f -> Chip(f.code + (g.objectOfFace(f.id)?.let { " · ${it.title}" } ?: ""), face == f.id) { face = f.id } } }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(C.Paper).onSizeChanged { size = it }.semantics { contentDescription = "Mô hình ${cam.label.lowercase()}, ${scene.edges.size} đoạn, ${scene.faces.size} mặt" }.pointerInput(cam) {
            awaitEachGesture {
                val d = awaitFirstDown(); var moved = 0f; var multi = false
                do {
                    val ev = awaitPointerEvent(); val n = ev.changes.count { it.pressed }; val pn = ev.calculatePan(); moved += pn.getDistance()
                    if (moved > viewConfiguration.touchSlop || n > 1) {
                        moving = true
                        if (n > 1) { multi = true; val z = ev.calculateZoom(); val nz = (zoom * z).coerceIn(.3f, 12f); if (cam != Cam.PERSPECTIVE) { val c0 = ev.calculateCentroid(false) - Offset(size.width / 2f, size.height / 2f); if (c0.isSpecified()) pan = c0 - (c0 - pan) * (nz / zoom) }; zoom = nz; pan += pn }
                        else if (n == 1 && !multi) { if (cam == Cam.PERSPECTIVE) { yaw -= pn.x * .3f; pitch = (pitch + pn.y * .25f).coerceIn(-85f, 85f) } else pan += pn }
                        ev.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (ev.changes.any { it.pressed })
                moving = false
                if (moved <= viewConfiguration.touchSlop && !multi) out?.let { r -> val hit = r.pick(Vec2(d.position.x / k.toDouble(), d.position.y / k.toDouble()), 26.0 * density / k); if (hit?.first == "photo") vm.go(Screen.PhotoView(hit.second)) else vm.selection = hit }
            }
        }) {
            out?.let { r -> Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { c -> c.save(); c.scale(k, k); vm.renderer.draw(c.nativeCanvas, r.drawing.ops); c.restore() } } }
            if (scene.points.isEmpty()) Text(if (g.points.isEmpty()) "Chưa có số đo. Bấm Bắt đầu đo, hoặc nhập điểm bằng tay trong trình đơn." else "Các điểm đang thuộc khu vực chưa căn chỉnh. Chọn tên khu vực ở trên để xem.", Modifier.align(Alignment.Center).padding(32.dp), color = C.Soft)
            Text("Chỉ hiện phần đã đo. Không theo tỷ lệ.", Modifier.align(Alignment.BottomStart).padding(10.dp), color = C.Soft, style = MaterialTheme.typography.labelSmall)
        }
        if (sel != null) Detail(vm, sel) else Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            Chip("Ảnh thật", opts.photosOnFaces) { opts = opts.copy(photosOnFaces = !opts.photosOnFaces) }; Chip("Mặt", opts.fill) { opts = opts.copy(fill = !opts.fill) }; Chip("Khung", opts.wire) { opts = opts.copy(wire = !opts.wire) }; Chip("Nhãn", opts.labels) { opts = opts.copy(labels = !opts.labels) }; Chip("Vị trí chụp", opts.markers) { opts = opts.copy(markers = !opts.markers) }
            g.zones.forEach { z -> Chip(z.name, z.id !in hidden) { hidden = if (z.id in hidden) hidden - z.id else hidden + z.id } }
        }
    }
}
private fun Offset.isSpecified() = x.isFinite() && y.isFinite()

// ---------- Chi tiết ----------
@Composable
private fun Detail(vm: MainViewModel, sel: Pair<String, String>) {
    val p = vm.project ?: return; val g = p.geo; var dialog by remember(sel) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().background(Color.White).heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp)) {
        @Composable fun head(t: String, s: String) = Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleMedium); if (s.isNotEmpty()) Text(s, style = MaterialTheme.typography.bodySmall, color = C.Soft) }; IconButton({ vm.selection = null }) { Icon(Icons.Close, "Bỏ chọn") } }
        @Composable fun photos(l: List<Photo>) { if (l.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { l.forEach { Chip("Ảnh ${it.code}", false) { vm.go(Screen.PhotoView(it.id)) } } } }
        when (sel.first) {
            "edge" -> { val e = g.edge(sel.second) ?: return@Column; val m = g.metrics(e); val o = g.objectOfEdge(e.id); val u = p.unit; val pr = g.precise(e)
                head((o?.let { it.title + " · " } ?: "") + "${g.code(e)} · ${e.role.short} ${m?.let { Fmt.length(e.role.value(it), u, pr) } ?: "chưa xác định"}", listOf(e.name, e.note).filter { it.isNotBlank() }.joinToString(". "))
                if (m != null) Text("Dài 3D ${Fmt.length(m.length3d, u, pr)} · Ngang ${Fmt.length(m.horizontal, u, pr)} · Chênh cao ${Fmt.length(m.dz, u, pr)} · Nghiêng ${Fmt.angle(m.slope)}")
                val st = g.edgeStatus(e); Text("${g.edgeSource(e)} · ${st.label}" + g.edgeFlags(e).joinToString("") { ". ${it.label}" }, color = if (st.needsCheck) C.Warn else C.Soft, style = MaterialTheme.typography.bodySmall)
                Stats.againstReference(g, e)?.let { r -> Text("Đối chứng ${Fmt.length(r.reference, u, true)} (${e.reference!!.instrument}): lệch lớn nhất ${Fmt.length(r.maxAbs ?: 0.0, u, true)}" + (r.relative.maxOrNull()?.let { ", ${Fmt.number(it * 100, 2)} %" } ?: ""), style = MaterialTheme.typography.bodySmall) }
                Stats.repeats(e)?.let { r -> Text("Đo lặp ${r.n} lần: trung bình ${Fmt.length(r.mean, u, true)}, từ ${Fmt.length(r.min, u, true)} đến ${Fmt.length(r.max, u, true)}", style = MaterialTheme.typography.bodySmall) }
                photos(Tables.photosOf(p, e.id))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Loại và đối tượng", false) { dialog = "role" }; Chip("Tên, ghi chú", false) { dialog = "name" }; Chip("Số đối chứng", false) { dialog = "ref" }; Chip("Thêm lần đo", false) { dialog = "repeat" }; Chip(if (e.needsRemeasure) "Bỏ dấu đo lại" else "Đánh dấu đo lại", e.needsRemeasure) { vm.edit { it.updateEdge(e.id) { x -> x.copy(needsRemeasure = !x.needsRemeasure) } } }; Chip("Làm trục X", false) { vm.edit { it.setXAxis(e.id) } }; Chip("Xóa đoạn", false) { dialog = "delete" } }
                when (dialog) { "role" -> RoleDialog(vm, e) { dialog = null }; "name" -> NameDialog("Đoạn ${g.code(e)}", e.name, e.note, { dialog = null }) { n, t -> vm.edit { it.updateEdge(e.id, "Đổi tên đoạn") { x -> x.copy(name = n, note = t) } } }; "ref" -> ReferenceDialog(vm, e) { dialog = null }
                    "repeat" -> { var v by remember { mutableStateOf("") }; val x = Fmt.parseLength(v, u); Ask("Thêm một lần đo lặp", "Thêm", { vm.edit { it.addRepeat(e.id, x!!) }; dialog = null }, { dialog = null }, x != null && x > 0) { Text("Đo lại độc lập đoạn ${g.code(e)} rồi nhập giá trị đọc được."); Field("Giá trị", v, number = true, suffix = u.label) { v = it } } }
                    "delete" -> Ask("Xóa đoạn ${g.code(e)}?", "Xóa đoạn", { vm.edit { it.deleteEdge(e.id) }; vm.selection = null; dialog = null }, { dialog = null }, danger = true) { Text("Ảnh đã chụp vẫn giữ số lúc chụp. Có thể hoàn tác.") } } }
            "point" -> { val q = g.point(sel.second) ?: return@Column; val s = g.site(q); val im = vm.edit0 { it.impact(q.id) }
                head("Điểm ${q.code}" + if (q.name.isNotBlank()) " · ${q.name}" else "", q.note); Text(s?.let { "X ${Fmt.length(it.x, p.unit)} · Y ${Fmt.length(it.y, p.unit)} · Z ${Fmt.length(it.z, p.unit)}" } ?: "Thuộc khu vực chưa căn chỉnh")
                Text("${q.source.label}, ${q.constraint.label.lowercase()}, bề mặt: ${q.hit.label.lowercase()}" + q.flags.joinToString("") { ". ${it.label}" }, style = MaterialTheme.typography.bodySmall, color = if (q.flags.isEmpty()) C.Soft else C.Warn)
                val nb = g.edges.filter { it.has(q.id) }.map { if (it.a == q.id) it.b else it.a }.take(4)
                nb.flatMapIndexed { i, a -> nb.drop(i + 1).map { a to it } }.forEach { (a, b) -> g.commonCoords(listOf(a, q.id, b))?.let { c -> Text("Góc ${g.point(a)!!.code}${q.code}${g.point(b)!!.code}: ${Fmt.angle(Metrics.cornerAngle(c[0], c[1], c[2]))}", style = MaterialTheme.typography.bodySmall) } }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Nối tiếp bằng tay", false) { dialog = "manual" }; Chip("Dịch điểm", false) { dialog = "move" }; Chip("Tên, ghi chú", false) { dialog = "name" }; Chip("Làm gốc tọa độ", g.originPoint == q.id) { vm.edit { it.setOrigin(q.id) } }; Chip("Xóa điểm", false) { dialog = "delete" } }
                when (dialog) { "manual" -> ManualDialog(vm, q.id) { dialog = null }; "name" -> NameDialog("Điểm ${q.code}", q.name, q.note, { dialog = null }) { n, t -> vm.edit { it.updatePointInfo(q.id, n, t) } }
                    "move" -> DeltaDialog("Dịch điểm ${q.code}", "Dịch điểm", p.unit, { dialog = null }, { im?.let { ImpactText(vm, it) } }) { d -> val r = g.frameMap[q.frameId]?.toSite?.inverse()?.rotate(d) ?: d; vm.edit { it.movePoint(q.id, Placement(q.pos + r, PointSource.MANUAL), "Dịch điểm") } }
                    "delete" -> Ask("Xóa điểm ${q.code}?", "Xóa điểm", { vm.edit { it.deletePoint(q.id) }; vm.selection = null; dialog = null }, { dialog = null }, danger = true) { im?.let { ImpactText(vm, it) }; Text("Các đoạn và mặt trên sẽ bị xóa cùng điểm. Có thể hoàn tác.") } } }
            "face" -> { val f = g.face(sel.second) ?: return@Column; val r = FaceCheck.check(g, f)
                head("Mặt ${f.code}" + (g.objectOfFace(f.id)?.let { " · ${it.title}" } ?: "") + if (f.name.isNotBlank()) " · ${f.name}" else "", f.outer.joinToString("–") { g.point(it)!!.code })
                if (r != null) { Text("Gộp ${Fmt.area(r.gross)} · Ô mở ${Fmt.area(r.openingArea)} · Còn lại ${r.net?.let(Fmt::area) ?: "chưa xác định"} · Chu vi ${Fmt.length(r.perimeter, p.unit)}"); r.issues.forEach { Text(it.text, color = C.Warn, style = MaterialTheme.typography.bodySmall) } }
                f.openings.forEach { o -> Row(verticalAlignment = Alignment.CenterVertically) { Text("Ô mở ${o.code} ${o.name}", Modifier.weight(1f)); Chip("Bỏ", false) { vm.edit { it.removeOpening(f.id, o.id) } } } }
                photos(g.objectOfFace(f.id)?.let { o -> p.photos.filter { o.id in it.objectIds } }.orEmpty())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Phủ ảnh thật", f.textures.any { it.approved }) { vm.go(Screen.Texture(f.id)) }; Chip("Thêm ô cửa", false) { dialog = "opening" }; Chip("Đối tượng", false) { dialog = "object" }; Chip("Thể tích ước tính", false) { dialog = "prism" }; Chip("Xóa mặt", false) { dialog = "delete" } }
                when (dialog) { "opening" -> OpeningDialog(vm, f.id) { dialog = null }
                    "object" -> Ask("Mặt ${f.code} là gì?", "Đóng", { dialog = null }, { dialog = null }, cancel = "") { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(ObjectType.WALL, ObjectType.FLOOR, ObjectType.CEILING, ObjectType.YARD, ObjectType.OTHER).forEach { t -> Chip(t.label, g.objectOfFace(f.id)?.type == t) { vm.edit { ed -> ed.geo.objectOfFace(f.id)?.let { o -> ed.updateObject(o.id) { it.copy(faceIds = it.faceIds - f.id) } }; ed.addObject(t, faces = listOf(f.id)) }; dialog = null } }; g.objects.filter { f.id !in it.faceIds }.forEach { o -> Chip("Gộp vào ${o.title}", false) { vm.edit { it.updateObject(o.id) { x -> x.copy(faceIds = x.faceIds + f.id) } }; dialog = null } } } }
                    "prism" -> { var h by remember { mutableStateOf("") }; val x = Fmt.parseLength(h, p.unit); Ask("Thể tích ước tính", "Đóng", { dialog = null }, { dialog = null }, cancel = "") { Text("Giả định khối lăng trụ đứng trên mặt ${f.code} với chiều cao bạn nhập. Đây không phải thể tích đo được."); Field("Chiều cao giả định", h, number = true, suffix = p.unit.label) { h = it }; if (x != null && r != null) Text(SolidCheck.assumedPrism(r, x)?.let { "Ước tính ${Fmt.volume(it)}" } ?: "Mặt chưa hợp lệ", style = MaterialTheme.typography.titleMedium) } }
                    "delete" -> Ask("Xóa mặt ${f.code}?", "Xóa mặt", { vm.edit { it.deleteFace(f.id) }; vm.selection = null; dialog = null }, { dialog = null }, danger = true) { Text("Các đoạn và điểm vẫn được giữ.") } } }
            "object" -> { val o = g.obj(sel.second) ?: return@Column; head(o.title + if (o.name.isNotBlank()) " · ${o.name}" else "", o.note); o.edgeIds.mapNotNull { g.edge(it) }.forEach { e -> Text("${g.code(e)} · ${e.role.short} ${g.value(e)?.let { Fmt.length(it, p.unit, g.precise(e)) }}", Modifier.clickable { vm.selection = "edge" to e.id }.padding(vertical = 4.dp)) }; photos(p.photos.filter { o.id in it.objectIds })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Tên, ghi chú", false) { dialog = "name" }; Chip("Xóa nhãn đối tượng", false) { vm.edit { it.deleteObject(o.id) }; vm.selection = null } }; if (dialog == "name") NameDialog(o.title, o.name, o.note, { dialog = null }) { n, t -> vm.edit { it.updateObject(o.id) { x -> x.copy(name = n, note = t) } } } }
        }
    }
}

@Composable private fun NameDialog(title: String, name: String, note: String, close: () -> Unit, save: (String, String) -> Unit) { var n by remember { mutableStateOf(name) }; var t by remember { mutableStateOf(note) }; Ask(title, "Lưu", { save(n.trim(), t.trim()); close() }, close) { Field("Tên", n) { n = it }; Field("Ghi chú", t, single = false) { t = it } } }

@Composable
private fun DeltaDialog(title: String, ok: String, unit: LengthUnit, close: () -> Unit, extra: @Composable () -> Unit = {}, done: (Vec3) -> Unit) {
    var x by remember { mutableStateOf("0") }; var y by remember { mutableStateOf("0") }; var z by remember { mutableStateOf("0") }; val v = listOf(x, y, z).map { Fmt.parseLength(it, unit) }
    Ask(title, ok, { done(Vec3(v[0]!!, v[1]!!, v[2]!!)); close() }, close, v.all { it != null } && v.any { kotlin.math.abs(it!!) > 1e-6 }) { Field("Theo X", x, number = true, suffix = unit.label) { x = it }; Field("Theo Y", y, number = true, suffix = unit.label) { y = it }; Field("Theo Z (lên)", z, number = true, suffix = unit.label) { z = it }; extra() }
}

@Composable
private fun ManualDialog(vm: MainViewModel, from: String?, close: () -> Unit) {
    val p = vm.project!!; val code = from?.let { p.geo.point(it)?.code }
    if (p.geo.points.isEmpty()) Ask("Điểm đầu tiên", "Đặt điểm A", { vm.placeManual(null, Vec3.ZERO); close() }, close) { Text("Điểm A là gốc tọa độ (0, 0, 0). Các điểm sau nhập theo độ lệch so với điểm trước. Số nhập tay được ghi rõ nguồn trong báo cáo.") }
    else DeltaDialog(if (code != null) "Điểm mới nối từ $code" else "Điểm mới, tính từ gốc", "Đặt điểm", p.unit, close, { Text("Nguồn sẽ ghi là “Nhập tay”.", style = MaterialTheme.typography.bodySmall, color = C.Soft) }) { d -> if (from != null) vm.placeManual(from, d) else vm.edit { it.penUp() }.also { vm.placeManual(null, d) } }
}

@Composable
private fun RoleDialog(vm: MainViewModel, e: Edge, close: () -> Unit) {
    val g = vm.project!!.geo; var role by remember { mutableStateOf(e.role) }; var obj by remember { mutableStateOf(g.objectOfEdge(e.id)?.id) }; var type by remember { mutableStateOf<ObjectType?>(null) }
    Ask("Đoạn ${g.code(e)}", "Áp dụng", { vm.edit { ed -> ed.updateEdge(e.id, "Chọn loại kích thước cho đoạn") { it.copy(role = role) }; val old = ed.geo.objectOfEdge(e.id)?.id; if (old != obj || type != null) { if (old != null) ed.updateObject(old) { it.copy(edgeIds = it.edgeIds - e.id) }; if (type != null) ed.addObject(type!!, listOf(e.id)) else obj?.let { o -> ed.updateObject(o) { it.copy(edgeIds = it.edgeIds + e.id) } } } }; close() }, close) {
        Text("Loại kích thước", style = MaterialTheme.typography.titleSmall); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { DimRole.entries.forEach { r -> Chip(r.label, role == r) { role = r } } }
        Text("Thuộc đối tượng", style = MaterialTheme.typography.titleSmall); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Không", obj == null && type == null) { obj = null; type = null }; g.objects.forEach { o -> Chip(o.title, obj == o.id && type == null) { obj = o.id; type = null } }; ObjectType.entries.forEach { t -> Chip("+ ${t.label}", type == t) { type = t } } }
    }
}

@Composable
private fun ReferenceDialog(vm: MainViewModel, e: Edge, close: () -> Unit) {
    val p = vm.project!!; val g = p.geo; var v by remember { mutableStateOf(e.reference?.let { Fmt.number(it.valueM * p.unit.perMeter, 3).trimEnd('0').trimEnd(',') } ?: "") }; var tool by remember { mutableStateOf(e.reference?.instrument ?: "Thước thép") }; var end by remember { mutableStateOf(e.b) }; val x = Fmt.parseLength(v, p.unit)
    Ask("Số đối chứng cho ${g.code(e)}", "Lưu số", { vm.edit { it.setReference(e.id, x!!, tool) }; close() }, close, x != null && x > 0) {
        Field("${e.role.label} theo dụng cụ", v, number = true, suffix = p.unit.label) { v = it }; FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Thước thép", "Máy laser", "Khác").forEach { t -> Chip(t, tool == t) { tool = t } } }
        Text("Lưu số chỉ để so sánh, chưa đổi hình.", style = MaterialTheme.typography.bodySmall, color = C.Soft)
        if (e.reference != null) { Text("Hiệu chỉnh hình theo số này", style = MaterialTheme.typography.titleSmall); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(e.a, e.b).forEach { q -> Chip("Dời điểm ${g.point(q)?.code}", end == q) { end = q } } }
            vm.edit0 { it.impact(end) }?.let { ImpactText(vm, it) }; vm.edit0 { runCatching { it.previewReference(e.id, end) }.getOrNull() }?.let { n -> Text("Điểm ${g.point(end)?.code} sẽ dịch ${Fmt.length(n.dist(g.point(end)!!.pos), p.unit, true)}.") }
            Secondary("Hiệu chỉnh hình", color = C.Warn) { vm.edit { it.applyReference(e.id, end) }; close() } }
    }
}

@Composable
private fun OpeningDialog(vm: MainViewModel, faceId: String, close: () -> Unit) {
    val u = vm.project!!.unit; val f = remember { mutableStateListOf("", "0", "", "") }; val v = f.map { Fmt.parseLength(it, u) }; val g = vm.project!!.geo; val face = g.face(faceId)!!; val pts = FaceCheck.check(g, face)?.plane
    val corner = pts?.let { pl -> val c = g.commonCoords(face.outer)!!.map(pl::to2d); val x0 = c.minOf { it.x }; face.outer.indices.filter { c[it].x < x0 + 0.05 }.minByOrNull { c[it].y }?.let { g.point(face.outer[it])!!.code } } ?: ""
    Ask("Thêm ô cửa", "Trừ ô này", { if (vm.edit { it.addOpeningBySize(faceId, v[0]!!, v[1]!!, v[2]!!, v[3]!!) }) close() }, close, pts != null && v.all { it != null }) { listOf("Cách đỉnh $corner, đo theo phương ngang", "Cao so với mép dưới", "Chiều rộng ô", "Chiều cao ô").forEachIndexed { i, l -> Field(l, f[i], number = true, suffix = u.label) { f[i] = it } }; Text("Ô nằm ngoài tường hoặc chồng ô khác sẽ bị từ chối.", style = MaterialTheme.typography.bodySmall, color = C.Soft) }
}

@Composable
private fun SolidDialog(vm: MainViewModel, close: () -> Unit) { val g = vm.project!!.geo; val r = SolidCheck.check(g, g.faces)
    Ask("Khối kín và thể tích", if (r.closed && g.solids.none { it.faceIds.toSet() == g.faces.map { f -> f.id }.toSet() }) "Tạo khối" else "Đóng", { if (r.closed && g.solids.isEmpty()) vm.edit { it.addSolid(g.faces.map { f -> f.id }) }; close() }, close) { if (r.closed) Text("Các mặt khép kín. Thể tích ${Fmt.volume(r.volume!!)}.", style = MaterialTheme.typography.titleMedium) else { Text("Chưa tính được thể tích thực vì các mặt chưa khép thành khối."); r.issues.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) } } } }

@Composable
private fun InfoDialog(vm: MainViewModel, close: () -> Unit) {
    val p = vm.project!!; var name by remember { mutableStateOf(p.name) }; var who by remember { mutableStateOf(p.surveyor) }; var date by remember { mutableStateOf(p.surveyDate) }; var note by remember { mutableStateOf(p.note) }; var unit by remember { mutableStateOf(p.unit) }
    fun s(v: Double?) = v?.let { Fmt.number(it * 1000, 1).trimEnd('0').trimEnd(',') } ?: ""
    val a = remember { mutableStateListOf(s(p.acceptance.lengthM), s(p.acceptance.heightM), s(p.acceptance.clearM)) }
    Ask("Thông tin và ngưỡng", "Lưu", { val v = a.map { Fmt.parseLength(it, LengthUnit.MM)?.takeIf { x -> x > 0 } }; vm.edit { it.updateInfo("Sửa thông tin dự án") { x -> x.copy(name = name.trim().ifEmpty { x.name }, surveyor = who.trim(), surveyDate = date.trim(), note = note.trim(), unit = unit, acceptance = x.acceptance.copy(lengthM = v[0], heightM = v[1], clearM = v[2])) } }; close() }, close) {
        Field("Tên công trình", name) { name = it }; Field("Ngày đo", date) { date = it }; Field("Người đo", who) { who = it }; Field("Ghi chú", note, single = false) { note = it }
        Text("Đơn vị hiển thị", style = MaterialTheme.typography.titleSmall); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LengthUnit.entries.forEach { u -> Chip(u.label, unit == u) { unit = u } } }
        Text("Sai số bạn chấp nhận (không bắt buộc)", style = MaterialTheme.typography.titleSmall); Text("Để trống nếu chưa có. Ứng dụng chỉ so khi đoạn có số đối chứng.", style = MaterialTheme.typography.bodySmall, color = C.Soft)
        listOf("Chiều dài, chiều rộng", "Chiều cao", "Kích thước thông thủy").forEachIndexed { i, l -> Field(l, a[i], number = true, suffix = "mm") { a[i] = it } }
    }
}

// ---------- Bảng ----------
@Composable
private fun TableTab(vm: MainViewModel, show: () -> Unit) {
    val p = vm.project ?: return; val g = p.geo
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { LengthUnit.entries.forEach { u -> Chip(u.label, p.unit == u) { vm.edit { it.updateInfo("Đổi đơn vị ${u.label}") { x -> x.copy(unit = u) } } } }; Text("Tổng cạnh duy nhất ${Fmt.length(Stats.uniqueEdgeTotal(g), p.unit)}", style = MaterialTheme.typography.bodySmall) } }
        if (g.edges.isEmpty()) item { Text("Chưa có đoạn đo nào.", Modifier.padding(16.dp), color = C.Soft) }
        if (g.objects.isNotEmpty()) item { Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { g.objects.forEach { o -> Chip(o.title, vm.selection?.second == o.id) { vm.selection = "object" to o.id; show() } } } }
        g.edges.groupBy { it.zoneId }.forEach { (z, es) ->
            item { Text(Tables.zoneName(p, z), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, color = C.Blue) }
            items(es, key = { it.id }) { e -> val m = g.metrics(e); val st = g.edgeStatus(e); val pr = g.precise(e)
                CardBox(onClick = { vm.selection = "edge" to e.id; show() }, selected = vm.selection?.second == e.id) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(g.code(e) + (g.objectOfEdge(e.id)?.let { " · ${it.title}" } ?: ""), style = MaterialTheme.typography.titleSmall); Text(e.role.label + " · " + g.edgeSource(e), style = MaterialTheme.typography.bodySmall, color = C.Soft) }; Column(horizontalAlignment = Alignment.End) { Text(m?.let { Fmt.length(e.role.value(it), p.unit, pr) } ?: "–", style = MaterialTheme.typography.titleMedium); if (st.needsCheck) Tag(st.label, C.WarnSoft, C.Warn) else Text(st.label, style = MaterialTheme.typography.labelSmall, color = C.Soft) } }
                    if (m != null) Text("3D ${Fmt.length(m.length3d, p.unit, pr)} · ngang ${Fmt.length(m.horizontal, p.unit, pr)} · chênh cao ${Fmt.length(m.dz, p.unit, pr)}", style = MaterialTheme.typography.bodySmall)
                    val ph = Tables.photosOf(p, e.id); if (ph.isNotEmpty()) Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) { ph.take(4).forEach { x -> Chip(x.code, false) { vm.selection = "edge" to e.id; vm.go(Screen.PhotoView(x.id)) } } }
                }
            }
        }
        if (g.faces.isNotEmpty()) item { Text("Diện tích mặt", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, color = C.Blue) }
        items(g.faces, key = { it.id }) { f -> val r = FaceCheck.check(g, f); CardBox(onClick = { vm.selection = "face" to f.id; show() }) { Row { Text("${f.code} · ${f.outer.joinToString("–") { g.point(it)!!.code }}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); Text(r?.net?.let(Fmt::area) ?: "chưa xác định", style = MaterialTheme.typography.titleMedium) }; if (r != null) Text("Gộp ${Fmt.area(r.gross)} · ô mở ${Fmt.area(r.openingArea)}", style = MaterialTheme.typography.bodySmall) } }
        items(g.chains.filter { it.points.size > 2 }, key = { "c" + it.id }) { c -> Stats.chain(g, c)?.let { m -> Text("Tuyến ${c.points.joinToString("–") { g.point(it)!!.code }}: dài ${Fmt.length(m.total, p.unit)}, thẳng đầu–cuối ${Fmt.length(m.straight, p.unit)}", style = MaterialTheme.typography.bodySmall) } }
    }
}

// ---------- Album ----------
@Composable
fun PhotoThumb(vm: MainViewModel, ph: Photo, modifier: Modifier) { val b by produceState<android.graphics.Bitmap?>(null, ph.id) { value = vm.bitmap(ph, 360) }; Box(modifier.clip(RoundedCornerShape(10.dp)).background(C.Line)) { b?.let { Image(it.asImageBitmap(), "Ảnh ${ph.code}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }

@Composable
private fun PhotosTab(vm: MainViewModel) {
    val p = vm.project ?: return
    if (p.photos.isEmpty()) { Text("Chưa có ảnh. Trong màn hình đo, bấm Chụp để lưu ảnh kèm số đo.", Modifier.padding(24.dp), color = C.Soft); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { val first = p.photos.firstOrNull { it.camera != null }; if (first != null) Secondary("Đi xem lần lượt từ đầu ngõ", Modifier.fillMaxWidth(), Icons.Next) { vm.go(Screen.PhotoView(first.id)) } }
        items(p.photos, key = { it.id }) { ph -> CardBox(onClick = { vm.go(Screen.PhotoView(ph.id)) }) { Row { PhotoThumb(vm, ph, Modifier.size(96.dp)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text("${ph.code} · ${ph.mode.label}", style = MaterialTheme.typography.titleSmall); Text(ph.objectIds.mapNotNull { p.geo.obj(it)?.title }.joinToString().ifEmpty { "Chưa gắn đối tượng" }, style = MaterialTheme.typography.bodySmall); Text(timeText(ph.takenAt), style = MaterialTheme.typography.bodySmall, color = C.Soft)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Tag(ph.kind.label, if (ph.kind == PhotoKind.REFERENCE) C.Warn else C.Teal); if (ph.shareApproved) Tag("Được chia sẻ", C.Blue) } } } } }
    }
}

@Composable
private fun ChecksTab(vm: MainViewModel) {
    val p = vm.project ?: return; val w = Stats.warnings(p)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(if (w.isEmpty()) "Không có cảnh báo tự động" else "${w.size} mục cần xem lại", style = MaterialTheme.typography.titleLarge) }; itemsIndexed(w) { _, t -> CardBox { Text(t) } }
        item { CardBox { Text(DISCLAIMER, style = MaterialTheme.typography.bodyMedium); Text(if (listOfNotNull(p.acceptance.lengthM, p.acceptance.heightM, p.acceptance.clearM).isEmpty()) "Bạn chưa đặt ngưỡng nghiệm thu, nên ứng dụng không kết luận đạt hay không đạt." else "Cảnh báo vượt mức dùng ngưỡng do bạn đặt.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = C.Soft) } }
    }
}
