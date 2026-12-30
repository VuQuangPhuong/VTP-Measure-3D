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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import vn.vtp.measure3d.data.ExportFormat
import vn.vtp.measure3d.data.Exporter
import vn.vtp.measure3d.data.PhotoVariant

private class Job2(val name: String, val mime: String, val make: () -> ByteArray?)

@Composable
fun ExportScreen(vm: MainViewModel) {
    val p = vm.project ?: return; val g = p.geo; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val zones: List<String?> = remember(g.zones) { listOf<String?>(null) + g.zones.map { it.id } }
    var picked by remember { mutableStateOf(zones.toSet()) }; var check by remember { mutableStateOf(true) }; var photos by remember { mutableStateOf(emptySet<String>()) }; var textured by remember { mutableStateOf(false) }; var variant by remember { mutableStateOf(PhotoVariant.DIMENSIONED) }; var updated by remember { mutableStateOf(false) }
    var pages by remember { mutableStateOf<List<Drawing>?>(null) }; var warn by remember { mutableStateOf<(() -> Unit)?>(null) }
    val sel = ExportSelection(picked.takeIf { it.size < zones.size }, check, photos, textured)
    var pending by remember { mutableStateOf<Job2?>(null) }
    val save = rememberLauncherForActivityResult(object : ActivityResultContracts.CreateDocument("*/*") { override fun createIntent(context: android.content.Context, input: String): Intent = super.createIntent(context, input).setType(pending?.mime ?: "*/*") }) { uri ->
        val j = pending; pending = null
        if (uri != null && j != null) scope.launch { vm.busy = "Đang tạo ${j.name}"; val ok = withContext(Dispatchers.Default) { runCatching { val b = j.make() ?: error("trống"); ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(b) } }.isSuccess }; vm.busy = null; vm.message = if (ok) "Đã lưu ${j.name}" else "Chưa lưu được tệp. Kiểm tra dung lượng trống rồi thử lại." }
    }
    fun doSave(j: Job2) { pending = j; save.launch(j.name) }
    fun doShare(j: Job2) { scope.launch { vm.busy = "Đang tạo ${j.name}"; val i = withContext(Dispatchers.Default) { runCatching { vm.exporter.share(j.name, j.mime, j.make()!!) }.getOrNull() }; vm.busy = null; if (i == null) vm.message = "Chưa tạo được tệp để chia sẻ." else ctx.startActivity(Intent.createChooser(i, "Chia sẻ ${j.name}")) } }
    pages?.let { ps -> Preview(vm, ps) { pages = null }; return }
    Column(Modifier.fillMaxSize()) {
        TopBar("Xuất báo cáo", vm::back, p.name)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { CardBox { Text("Khu vực đưa vào", style = MaterialTheme.typography.titleMedium); zones.forEach { z -> val on = z in picked; Row(Modifier.fillMaxWidth().clickable { picked = if (on) picked - z else picked + z }, verticalAlignment = Alignment.CenterVertically) { Checkbox(on, { picked = if (on) picked - z else picked + z }); Text(Tables.zoneName(p, z)) } }
                val n = g.edges.count { g.edgeStatus(it).needsCheck }; Row(Modifier.fillMaxWidth().clickable { check = !check }, verticalAlignment = Alignment.CenterVertically) { Checkbox(check, { check = it }); Text("Kèm $n đoạn cần kiểm tra, có đánh dấu") } } }
            item { CardBox { Text("Ảnh được phép chia sẻ", style = MaterialTheme.typography.titleMedium); Text("Không chọn ảnh thì tệp chỉ có hình học và số liệu. Ảnh phải được bật cho phép chia sẻ trong màn hình ảnh.", style = MaterialTheme.typography.bodySmall, color = C.Soft)
                p.photos.forEach { ph -> val on = ph.id in photos; val can = ph.shareApproved; fun flip() { photos = if (on) photos - ph.id else photos + ph.id }
                    Row(Modifier.fillMaxWidth().clickable { if (can) flip() else vm.go(Screen.PhotoView(ph.id)) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(on, { flip() }, enabled = can); PhotoThumb(vm, ph, Modifier.size(52.dp)); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text("${ph.code} · ${ph.mode.label}", style = MaterialTheme.typography.titleSmall); Text(if (can) (if (ph.masks.isEmpty()) "Chưa che vùng nào" else "Đã che ${ph.masks.size} vùng") else "Chưa cho phép. Chạm để kiểm tra ảnh.", style = MaterialTheme.typography.bodySmall, color = if (can) C.Soft else C.Warn) } } }
                if (p.photos.isEmpty()) Text("Dự án chưa có ảnh.", Modifier.padding(top = 6.dp))
                if (photos.isNotEmpty() && g.faces.any { f -> f.textures.any { it.approved } }) Row(Modifier.clickable { textured = !textured }, verticalAlignment = Alignment.CenterVertically) { Checkbox(textured, { textured = it }); Text("Phủ ảnh đã duyệt lên mô hình") } } }
            items(ExportFormat.entries.toList()) { f -> val j = Job2(Exporter.fileName(p, f.name.lowercase().replace('_', '-'), f.ext), f.mime) { vm.exporter.export(p, sel, f) }
                CardBox { Text(f.label, style = MaterialTheme.typography.titleSmall); Text(f.hint, style = MaterialTheme.typography.bodySmall, color = C.Soft); Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    if (f == ExportFormat.PDF_FIELD || f == ExportFormat.PDF_SUMMARY) Chip("Xem trước", false) { scope.launch { vm.busy = "Đang dựng báo cáo"; pages = withContext(Dispatchers.Default) { runCatching { vm.exporter.pages(p, sel, if (f == ExportFormat.PDF_FIELD) ReportKind.FIELD else ReportKind.SUMMARY) }.getOrNull() }; vm.busy = null; if (pages == null) vm.message = "Chưa dựng được báo cáo." } }
                    Chip("Lưu tệp", false) { warn = { doSave(j) } }; Chip("Chia sẻ", false) { warn = { doShare(j) } } } } }
            if (photos.isNotEmpty()) item { CardBox { Text("Từng ảnh JPG", style = MaterialTheme.typography.titleSmall); Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { PhotoVariant.entries.forEach { v -> Chip(v.label, variant == v) { variant = v } } }; Row(Modifier.clickable { updated = !updated }, verticalAlignment = Alignment.CenterVertically) { Checkbox(updated, { updated = it }); Text("Dùng số đo đã cập nhật và xác nhận") }
                p.photos.filter { it.id in photos }.forEach { ph -> val m = if (updated) PhotoDims.Mode.UPDATED else PhotoDims.Mode.AT_CAPTURE; val j = Job2(Exporter.fileName(p, "${ph.code}-${variant.name.lowercase()}", "jpg"), "image/jpeg") { vm.exporter.photo(p, sel, ph.id, variant, m) }; Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text(ph.code, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); Chip("Lưu tệp", false) { warn = { doSave(j) } }; Chip("Chia sẻ", false) { warn = { doShare(j) } } } } } }
            item { Text(DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = C.Soft) }
        }
    }
    warn?.let { go -> Ask("Tệp sẽ rời vùng mã hóa", "Tiếp tục", { warn = null; go() }, { warn = null }) { Text("Tệp xuất ra không còn được mã hóa và người nhận có thể sao chép tiếp."); Text(if (photos.isEmpty()) "Không có ảnh hiện trường trong tệp." else "Có ${photos.size} ảnh được chọn, trong đó ${p.photos.count { it.id in photos && it.masks.isEmpty() }} ảnh chưa che vùng nào.", style = MaterialTheme.typography.titleSmall) } }
}

@Composable
private fun Preview(vm: MainViewModel, pages: List<Drawing>, close: () -> Unit) = Column(Modifier.fillMaxSize()) {
    androidx.activity.compose.BackHandler { close() }
    TopBar("Xem trước, ${pages.size} trang", close)
    LazyColumn(Modifier.weight(1f).background(C.Line), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { itemsIndexed(pages) { i, d -> Canvas(Modifier.fillMaxWidth().aspectRatio((d.w / d.h).toFloat()).background(Color.White).semantics { contentDescription = "Trang ${i + 1}" }) { val k = (size.width / d.w).toFloat(); drawIntoCanvas { c -> c.save(); c.scale(k, k); vm.renderer.draw(c.nativeCanvas, d.ops); c.restore() } } } }
}
