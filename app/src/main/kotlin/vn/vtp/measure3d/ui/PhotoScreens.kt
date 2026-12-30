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

private enum class Layer(val label: String) { ORIGINAL("Ảnh gốc"), DIMS("Có kích thước"), MODEL("Mô hình 3D") }

/** Khung xem ảnh: phóng to khi xem lại là được phép vì không ảnh hưởng phép đo. [toPhoto] đổi điểm chạm sang điểm ảnh gốc. */
@Composable
private fun PhotoCanvas(ph: Photo, modifier: Modifier, key: Any?, zoomable: Boolean, draw: (android.graphics.Canvas, Float) -> Unit, onTap: (Vec2) -> Unit, onDrag: ((Vec2, Vec2, Boolean) -> Boolean)?) {
    var zoom by remember(ph.id) { mutableFloatStateOf(1f) }; var pan by remember(ph.id) { mutableStateOf(Offset.Zero) }; var size by remember { mutableStateOf(IntSize.Zero) }
    fun fit() = minOf(size.width.toFloat() / ph.width, size.height.toFloat() / ph.height).coerceAtLeast(1e-4f)
    fun origin(): Offset { val f = fit() * zoom; return Offset((size.width - ph.width * f) / 2 + pan.x, (size.height - ph.height * f) / 2 + pan.y) }
    fun toPhoto(o: Offset): Vec2 { val f = fit() * zoom; val g = origin(); return Vec2(((o.x - g.x) / f).toDouble(), ((o.y - g.y) / f).toDouble()) }
    Canvas(modifier.clipToBounds().background(C.Ink).onSizeChanged { size = it }.pointerInput(ph.id, key) {
        awaitEachGesture {
            val d = awaitFirstDown(); val start = toPhoto(d.position); val grabbed = onDrag?.invoke(start, start, false) == true; var moved = 0f; var last = d.position
            do {
                val ev = awaitPointerEvent(); val n = ev.changes.count { it.pressed }; val pn = ev.calculatePan(); moved += pn.getDistance(); ev.changes.firstOrNull { it.pressed }?.let { last = it.position }
                if (grabbed && n == 1) onDrag!!(start, toPhoto(last), false) else if (zoomable && (n > 1 || (zoom > 1f && moved > viewConfiguration.touchSlop))) { zoom = (zoom * ev.calculateZoom()).coerceIn(1f, 8f); pan = if (zoom == 1f) Offset.Zero else pan + pn }
                ev.changes.forEach { if (it.positionChanged()) it.consume() }
            } while (ev.changes.any { it.pressed })
            if (grabbed) onDrag!!(start, toPhoto(last), true); if (moved <= viewConfiguration.touchSlop) onTap(start)
        }
    }) { val f = fit() * zoom; val g = origin(); drawIntoCanvas { c -> val n = c.nativeCanvas; n.save(); n.translate(g.x, g.y); n.scale(f, f); draw(n, f); n.restore() } }
}

@Composable
fun PhotoScreen(vm: MainViewModel, start: String) {
    val p = vm.project ?: return; var id by remember { mutableStateOf(start) }
    val ph = p.photo(id) ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val g = p.geo; val scope = rememberCoroutineScope()
    var layer by remember { mutableStateOf(Layer.DIMS) }; var mode by remember { mutableStateOf(PhotoDims.Mode.AT_CAPTURE) }; var masking by remember { mutableStateOf(false) }; var draft by remember { mutableStateOf<Mask?>(null) }; var dialog by remember { mutableStateOf<String?>(null) }
    var picked by remember(id) { mutableStateOf(ph.dims.firstOrNull { it.edgeId == vm.selection?.second }?.id) }; var dragging by remember { mutableStateOf<Pair<String, Vec2>?>(null) }
    val bmp by produceState<android.graphics.Bitmap?>(null, id) { value = vm.bitmap(ph, 2048) }
    LaunchedEffect(p.geo.faces, p.photos) { vm.refreshFaceImages() }
    val model by produceState<Drawing?>(null, id, layer, g, vm.faceImages) { value = if (layer != Layer.MODEL) null else withContext(Dispatchers.Default) { SharedDrawings.sameView(p, Scene.build(g, p.unit, images = vm.faceImages), ph, 1200, ViewOptions(markers = false)) } }
    val shownPhoto = dragging?.let { (d, s) -> ph.copy(dims = ph.dims.map { if (it.id == d) it.copy(labelShift = s) else it }) } ?: ph
    // Các ảnh khác nhìn thấy được từ đây, để đi tiếp trong không gian.
    val view = SharedDrawings.photoSiteView(p, ph); val hops = remember(id, g, p.photos) { if (view == null) emptyList() else p.photos.filter { it.id != id }.mapNotNull { o -> SharedDrawings.photoSiteView(p, o)?.let { v -> view.project(v.pose.t - Vec3(0.0, 0.0, 0.6))?.takeIf { it.z in 0.8..15.0 && it.x > 0 && it.y > 0 && it.x < ph.width && it.y < ph.height }?.let { o to Vec2(it.x, it.y) } } } }
    val long = maxOf(ph.width, ph.height).toDouble()
    val avoid = remember(hops) { hops.map { (_, q) -> val r = long * .023; doubleArrayOf(q.x - r, q.y - r, q.x + r, q.y + r) } }
    val overlay = remember(shownPhoto, mode, picked, g, p.unit, avoid) { PhotoDims.overlay(p, shownPhoto, mode, picked, avoid = avoid) }
    Column(Modifier.fillMaxSize()) {
        TopBar("${ph.code} · ${ph.mode.label}", vm::back, "${timeText(ph.takenAt)} · ${ph.tracking}") { IconButton({ dialog = "delete" }) { Icon(Icons.Delete, "Xóa ảnh") } }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) { Layer.entries.forEach { l -> Chip(l.label, layer == l) { layer = l; masking = false } }; if (layer == Layer.DIMS) PhotoDims.Mode.entries.forEach { m -> Chip(m.label, mode == m) { mode = m } } }
        PhotoCanvas(ph, Modifier.weight(1f).fillMaxWidth(), Triple(layer, mode, masking) to shownPhoto.dims.size, true, { c, f ->
            if (layer == Layer.MODEL) model?.let { m -> c.save(); val s = (ph.width / m.w).toFloat(); c.scale(s, s); vm.renderer.draw(c, m.ops); c.restore() }
            else { bmp?.let { c.drawBitmap(it, null, android.graphics.RectF(0f, 0f, ph.width.toFloat(), ph.height.toFloat()), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) }; if (layer == Layer.DIMS && !masking) vm.renderer.draw(c, overlay) }
            if (layer != Layer.MODEL) (ph.masks + listOfNotNull(draft)).forEach { m -> vm.renderer.draw(c, listOf(Op.Shape(listOf(rect(m.x0 * ph.width, m.y0 * ph.height, (m.x1 - m.x0) * ph.width, (m.y1 - m.y0) * ph.height)), Privacy.COVER.withAlpha(if (masking) 200 else 255), if (masking) rgb(255, 199, 0) else null, long * .002))) }
            if (!masking && layer != Layer.ORIGINAL) vm.renderer.draw(c, hops.flatMap { (o, q) -> val r = long * .02; listOf(Op.Dot(q, r, rgb(170, 40, 90, 215), rgb(255, 255, 255), r * .14), Op.Text(q, o.code, r * .72, rgb(255, 255, 255), true, .5)) })
        }, { q ->
            if (masking) { ph.masks.indexOfLast { q.x / ph.width in it.x0..it.x1 && q.y / ph.height in it.y0..it.y1 }.let { i -> if (i >= 0) vm.edit { it.updatePhoto(id, "Bỏ vùng che ${ph.code}") { x -> x.copy(masks = x.masks.filterIndexed { k, _ -> k != i }) } } } }
            else hops.firstOrNull { (_, h) -> (h - q).len < long * .03 }?.let { id = it.first.id } ?: run { if (layer == Layer.DIMS) { val d = PhotoDims.pick(p, ph, q, mode, avoid); picked = d?.id; if (d != null) vm.selection = "edge" to d.edgeId } }
        }, if (masking) { a, b, end -> val m = Mask((minOf(a.x, b.x) / ph.width).coerceIn(0.0, 1.0), (minOf(a.y, b.y) / ph.height).coerceIn(0.0, 1.0), (maxOf(a.x, b.x) / ph.width).coerceIn(0.0, 1.0), (maxOf(a.y, b.y) / ph.height).coerceIn(0.0, 1.0)); draft = m; if (end) { draft = null; if (m.x1 - m.x0 > .01 && m.y1 - m.y0 > .01) vm.edit { it.updatePhoto(id, "Che vùng riêng tư ${ph.code}") { x -> x.copy(masks = x.masks + m) } } }; true }
        else if (layer == Layer.DIMS) { a, b, end ->
            val pl = PhotoDims.place(p, ph, mode, avoid = avoid).firstOrNull { a.x in it.label[0]..it.label[2] && a.y in it.label[1]..it.label[3] }
            if (pl == null) false else { if ((b - a).len > long * .008) { val s = (pl.center + (b - a) - (pl.d1 + pl.d2) * .5) * (1 / long); dragging = pl.spec.id to s; if (end) { vm.edit { it.updatePhoto(id) { x -> x.copy(dims = x.dims.map { d -> if (d.id == pl.spec.id) d.copy(labelShift = s) else d }) } }; dragging = null } } else if (end) dragging = null; true }
        } else null)
        Column(Modifier.background(Color.White).navigationBarsPadding().heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(8.dp)) {
            if (masking) { Text("Kéo để che mặt người, biển số, số nhà. Chạm vào vùng che để bỏ.", style = MaterialTheme.typography.bodyMedium); Primary("Xong", Modifier.fillMaxWidth()) { masking = false } }
            else {
                val seq = p.photos.filter { it.camera != null }; val i = seq.indexOfFirst { it.id == id }
                if (seq.size > 1 && i >= 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Secondary(seq.getOrNull(i - 1)?.let { "Về ${it.code}" } ?: "Ảnh đầu", Modifier.weight(1f), Icons.Back, i > 0) { id = seq[i - 1].id }; Secondary(seq.getOrNull(i + 1)?.let { "Tới ${it.code}" } ?: "Ảnh cuối", Modifier.weight(1f), Icons.Next, i < seq.lastIndex) { id = seq[i + 1].id } }
                if (ph.camera == null) Text("Ảnh chưa định vị được nên không vẽ kích thước và không đặt lên mô hình.", color = C.Warn, style = MaterialTheme.typography.bodySmall)
                val shown = PhotoDims.shown(p, ph, mode); val wait = shown.filter { it.needsConfirm && !it.missing }
                if (mode == PhotoDims.Mode.UPDATED && layer == Layer.DIMS) { if (wait.isNotEmpty()) CardBox { Text("Số đo đã đổi sau khi chụp", style = MaterialTheme.typography.titleSmall); wait.forEach { s -> Text("${s.dim.edgeCode}: ${Fmt.length(s.oldValue, p.unit)} → ${Fmt.length(s.dim.valueM, p.unit)}, đầu đo dời ${Fmt.number(s.movedPx, 0)} điểm ảnh".replace("→", "thành"), style = MaterialTheme.typography.bodySmall) }; Text("Nhìn ảnh gốc và mô hình để chắc hai đầu mới vẫn đúng chỗ, rồi mới vẽ lại.", style = MaterialTheme.typography.bodySmall, color = C.Soft); Secondary("Đã kiểm tra, vẽ lại") { vm.edit { it.updatePhoto(id, "Xác nhận số đo cập nhật trên ${ph.code}") { x -> x.copy(dims = x.dims.map { d -> wait.firstOrNull { w -> w.dim.id == d.id }?.let { w -> d.copy(confirmedRev = w.dim.edgeRev) } ?: d }) } } } }; shown.filter { it.missing }.forEach { Text("${it.dim.edgeCode}: đoạn đã bị xóa khỏi mô hình", color = C.Warn, style = MaterialTheme.typography.bodySmall) } }
                ph.dims.forEach { d -> val bad = !PhotoDims.drawable(d); CardBox(onClick = { picked = d.id; vm.selection = "edge" to d.edgeId }, selected = picked == d.id) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text((d.objectTitle.ifEmpty { d.edgeCode }) + " · ${d.role.label}", style = MaterialTheme.typography.titleSmall); Text("${d.edgeCode} · ${d.source} · ${d.status}" + (if (d.addedLater) " · bổ sung sau khi chụp" else "") + if (bad) ". Không vẽ: " + listOf(d.a, d.b).filter { it.state == EndState.OUTSIDE || it.state == EndState.OCCLUDED }.joinToString { "${it.code} ${it.state.label.lowercase()}" } else "", style = MaterialTheme.typography.bodySmall, color = if (bad) C.Warn else C.Soft) }; Text(Fmt.length(d.valueM, p.unit, d.precise), style = MaterialTheme.typography.titleMedium) } } }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Chip("Xem trên mô hình", false) { vm.back() }; Chip("Che riêng tư (${ph.masks.size})", ph.masks.isNotEmpty()) { layer = Layer.ORIGINAL; masking = true }; Chip("Thêm số đo", false) { dialog = "add" }; Chip("Ghi chú", ph.note.isNotBlank()) { dialog = "note" }; Chip("Làm ảnh bìa", p.coverPhotoId == id) { vm.edit { it.updateInfo("Chọn ảnh bìa ${ph.code}") { x -> x.copy(coverPhotoId = id) } } } }
                Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Cho phép đưa vào tệp chia sẻ", style = MaterialTheme.typography.titleSmall); Text("Kiểm tra và che vùng riêng tư trước khi bật.", style = MaterialTheme.typography.bodySmall, color = C.Soft) }; Switch(ph.shareApproved, { v -> vm.edit { it.updatePhoto(id, (if (v) "Cho phép" else "Ngừng cho phép") + " chia sẻ ${ph.code}") { x -> x.copy(shareApproved = v) } } }) }
                if (ph.note.isNotBlank()) Text("Ghi chú: ${ph.note}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    when (dialog) {
        "delete" -> Ask("Xóa ảnh ${ph.code}?", "Xóa ảnh", { dialog = null; vm.back(); vm.deletePhoto(id) }, { dialog = null }, danger = true) { Text("Số đo vẫn được giữ. Bề mặt đang phủ từ ảnh này sẽ trở về màu trung tính. Ảnh đã xóa không khôi phục được.") }
        "note" -> { var n by remember { mutableStateOf(ph.note) }; Ask("Ghi chú cho ${ph.code}", "Lưu", { vm.edit { it.updatePhoto(id, "Ghi chú ảnh ${ph.code}") { x -> x.copy(note = n.trim()) } }; dialog = null }, { dialog = null }) { Field("Ghi chú", n, single = false) { n = it } } }
        "add" -> Ask("Gắn thêm số đo", "Đóng", { dialog = null }, { dialog = null }, cancel = "") { Text("Chỉ gắn được khi hệ tọa độ của ảnh còn khớp. Kích thước sẽ ghi rõ là bổ sung.", style = MaterialTheme.typography.bodySmall); g.edges.filter { e -> ph.dims.none { it.edgeId == e.id } }.forEach { e -> Chip(g.code(e) + (g.objectOfEdge(e.id)?.let { " · ${it.title}" } ?: "") + " · " + (g.value(e)?.let { Fmt.length(it, p.unit) } ?: ""), false) { scope.launch { val d = withContext(Dispatchers.Default) { PhotoDims.addLater(p, ph, e.id, java.util.UUID.randomUUID().toString()) }; if (d == null) vm.message = "Hệ tọa độ của ảnh không khớp với đoạn này." else if (!PhotoDims.drawable(d)) vm.message = "Một đầu đo nằm ngoài ảnh hoặc bị che khuất nên không gắn được." else { vm.edit { it.updatePhoto(id, "Bổ sung ${d.edgeCode} vào ${ph.code}") { x -> x.copy(dims = x.dims + d, kind = PhotoKind.DIMENSIONED, objectIds = (x.objectIds + listOfNotNull(d.objectId)).distinct()) } }; dialog = null } } } } }
    }
}

/** Phủ ảnh thật lên một mặt: chọn ảnh, chỉnh góc trên ảnh, xem trước bản nắn phẳng rồi mới duyệt. */
@Composable
fun TextureScreen(vm: MainViewModel, faceId: String) {
    val p = vm.project ?: return; val f = p.geo.face(faceId) ?: return; val cand = remember(p.photos, p.geo) { TextureBaker.candidates(p, faceId) }
    var sel by remember { mutableStateOf(f.textures.firstOrNull()?.photoId ?: cand.firstOrNull()?.photo?.id) }; val c = cand.firstOrNull { it.photo.id == sel }
    val corners = remember(sel) { mutableStateListOf<Vec2>().apply { addAll(f.textures.firstOrNull { it.photoId == sel }?.corners ?: c?.corners.orEmpty()) } }; var grab by remember { mutableStateOf(-1) }; var preview by remember(sel) { mutableStateOf<FaceImage?>(null) }; val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopBar("Phủ ảnh lên mặt ${f.code}", vm::back, p.geo.objectOfFace(faceId)?.title.orEmpty())
        if (c == null) { Text("Chưa có ảnh nào thấy mặt này ở góc phù hợp. Chụp thêm ảnh nhìn tương đối vuông góc, thấy đủ các góc của mặt và chồng lấn với ảnh bên cạnh.", Modifier.padding(24.dp)); return@Column }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(8.dp)) { cand.forEach { x -> Chip("${x.photo.code} · lệch vuông góc ${Fmt.number(x.incidenceDeg, 0)}°" + if (x.inside) "" else " · thiếu góc", sel == x.photo.id) { sel = x.photo.id } } }
        val ph = c.photo; val bmp by produceState<android.graphics.Bitmap?>(null, ph.id) { value = vm.bitmap(ph, 2048) }; val long = maxOf(ph.width, ph.height).toDouble()
        val res = kotlin.math.sqrt(c.corners.zip(corners).sumOf { (a, b) -> (a - b).let { it dot it } } / maxOf(1, corners.size)); val ok = corners.size == f.outer.size && TextureBaker.acceptable(res, ph)
        val pv = preview
        if (pv != null) Canvas(Modifier.weight(1f).fillMaxWidth().background(C.Paper)) { val k = minOf(size.width / pv.raster.w, size.height / pv.raster.h) * .92f; val b = pv.raster.let { r -> android.graphics.Bitmap.createBitmap(r.px, r.w, r.h, android.graphics.Bitmap.Config.ARGB_8888) }; drawIntoCanvas { it.nativeCanvas.drawBitmap(b, null, android.graphics.RectF((size.width - pv.raster.w * k) / 2, (size.height - pv.raster.h * k) / 2, (size.width + pv.raster.w * k) / 2, (size.height + pv.raster.h * k) / 2), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) } }
        else PhotoCanvas(ph, Modifier.weight(1f).fillMaxWidth(), corners.toList().size to sel, true, { n, _ -> bmp?.let { n.drawBitmap(it, null, android.graphics.RectF(0f, 0f, ph.width.toFloat(), ph.height.toFloat()), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)) }
            vm.renderer.draw(n, listOf(Op.Shape(listOf(c.corners), null, rgb(64, 224, 208, 170), long * .002), Op.Shape(listOf(corners.toList()), null, rgb(255, 199, 0), long * .003)) + corners.mapIndexed { i, q -> Op.Dot(q, long * .012, rgb(255, 199, 0, 120), rgb(16, 24, 32), long * .002) to i }.flatMap { (o, i) -> listOf(o, Op.Text(o.c + Vec2(long * .016, 0.0), p.geo.point(f.outer[i])!!.code, long * .02, rgb(255, 255, 255), true)) }) }, {}, { a, b, end -> if (a == b && !end) { grab = corners.indices.minByOrNull { (corners[it] - a).len }?.takeIf { (corners[it] - a).len < long * .05 } ?: -1; grab >= 0 } else { if (grab >= 0) corners[grab] = b; if (end) grab = -1; true } })
        BottomPanel {
            Text(if (pv != null) "Ảnh nắn phẳng phủ ${Fmt.number(pv.coverage * 100, 0)} % mặt. Vùng xám là chỗ thiếu ảnh hoặc bị vật khác che." else "Kéo các góc vàng về đúng góc thật trên ảnh. Số đo không thay đổi. Lệch so với mô hình: ${Fmt.number(res, 1)} điểm ảnh (${Fmt.number(res / long * 100, 1)} % cạnh ảnh).", style = MaterialTheme.typography.bodySmall)
            if (!ok) Text("Ảnh lệch quá nhiều so với mô hình nên không ghép được. Chụp lại mặt này, hoặc giữ ảnh ở dạng liên kết theo góc nhìn.", color = C.Warn, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pv == null) Primary("Xem trước", Modifier.weight(1f), enabled = ok) { scope.launch { vm.busy = "Đang nắn ảnh"; preview = vm.bakePreview(faceId, FaceTexture(ph.id, corners.toList(), res, true, f.rev)); vm.busy = null; if (preview == null) vm.message = "Không nắn được ảnh này." } }
                else { Secondary("Chỉnh tiếp", Modifier.weight(1f)) { preview = null }; Primary("Duyệt", Modifier.weight(1f), Icons.Check) { vm.edit { it.updateFace(faceId, "Duyệt ảnh phủ mặt") { x -> x.copy(textures = listOf(FaceTexture(ph.id, corners.toList(), res, true, x.rev)) + x.textures.filter { t -> t.photoId != ph.id }) } }; vm.refreshFaceImages(); vm.back() } }
                if (pv == null && f.textures.isNotEmpty()) Secondary("Gỡ ảnh phủ", Modifier.weight(1f), color = C.Bad) { vm.edit { it.updateFace(faceId, "Gỡ ảnh phủ mặt") { x -> x.copy(textures = emptyList()) } }; vm.refreshFaceImages(); vm.back() }
            }
        }
    }
}
