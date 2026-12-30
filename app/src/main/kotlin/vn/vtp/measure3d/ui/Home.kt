package vn.vtp.measure3d.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import vn.vtp.measure3d.BuildConfig
import vn.vtp.measure3d.MainViewModel
import vn.vtp.measure3d.Screen
import vn.vtp.measure3d.core.model.Project
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
fun timeText(ms: Long): String = fmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

const val AR_NOTICE = "Chức năng đo chạy trên Google Play Services for AR (ARCore), do Google cung cấp và tuân theo Chính sách quyền riêng tư của Google."

@Composable
fun HomeScreen(vm: MainViewModel, auth: (String, () -> Unit) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Project?>(null) }
    var deleting by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun guarded(p: Project, what: String, f: () -> Unit) { if (p.locked) auth(what, f) else f() }
    Column(Modifier.fillMaxSize()) {
        TopBar("VTP Measure 3D", null, "Đo nhà bằng camera, kèm ảnh và mô hình") { IconButton({ vm.go(Screen.Settings) }) { Icon(Icons.Settings, "Cài đặt và quyền riêng tư") } }
        Box(Modifier.weight(1f)) {
            if (!vm.loading && vm.projects.isEmpty()) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.height(24.dp)); Text("Chưa có dự án nào", style = MaterialTheme.typography.headlineSmall)
                Text("Tạo dự án để bắt đầu đo. Nếu muốn xem trước cách ứng dụng ghi kích thước lên ảnh và dựng mô hình, hãy mở nhà mẫu.", color = C.Soft)
                Secondary("Mở nhà mẫu (giả lập)", icon = Icons.Cube) { vm.addSample() }
            }
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(vm.projects, key = { it.id }) { e ->
                    val p = e.project
                    if (p == null) CardBox { Text("Dự án không mở được", style = MaterialTheme.typography.titleMedium, color = C.Bad); Text("${e.error}. Dữ liệu có thể đã hỏng hoặc khóa bảo mật của máy đã thay đổi.", style = MaterialTheme.typography.bodySmall); Secondary("Xóa dự án này", color = C.Bad) { deleting = e.id to "dự án không mở được" } }
                    else CardBox(onClick = { guarded(p, "Mở ${p.name}") { vm.open(p.id) } }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) { if (p.locked) { Icon(Icons.Lock, "Đã khóa", Modifier.size(16.dp), tint = C.Soft); Spacer(Modifier.width(6.dp)) }; Text(p.name, style = MaterialTheme.typography.titleMedium) }
                                Text("Sửa ${timeText(p.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = C.Soft)
                            }
                            var menu by remember { mutableStateOf(false) }
                            Box { IconButton({ menu = true }) { Icon(Icons.More, "Thao tác với ${p.name}") }
                                DropdownMenu(menu, { menu = false }, containerColor = Color.White) {
                                    fun item(t: String, f: () -> Unit): @Composable () -> Unit = { DropdownMenuItem({ Text(t) }, { menu = false; f() }) }
                                    item("Đổi tên") { guarded(p, "Đổi tên ${p.name}") { renaming = p } }(); item("Tạo bản sao") { guarded(p, "Tạo bản sao ${p.name}") { vm.duplicate(p.id) } }()
                                    item(if (p.locked) "Bỏ khóa dự án" else "Khóa bằng khóa màn hình") { auth(if (p.locked) "Bỏ khóa ${p.name}" else "Khóa ${p.name}") { vm.setLocked(p.id, !p.locked) } }()
                                    item("Xóa") { guarded(p, "Xóa ${p.name}") { deleting = p.id to p.name } }()
                                } }
                        }
                        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            if (p.synthetic) Tag("Dữ liệu giả lập", C.Tag)
                            Text("${p.geo.edges.size} đoạn · ${p.geo.faces.size} mặt · ${p.photos.size} ảnh", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (vm.projects.isNotEmpty() && vm.projects.none { it.project?.synthetic == true }) item { Secondary("Mở nhà mẫu (giả lập)", icon = Icons.Cube) { vm.addSample() } }
            }
        }
        BottomPanel {
            Primary("Dự án mới", Modifier.fillMaxWidth(), Icons.Add) { creating = true }
            Text(AR_NOTICE, style = MaterialTheme.typography.bodySmall, color = C.Soft)
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }; var who by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }
        Ask("Dự án mới", "Tạo và đo", { creating = false; vm.create(name, who, note) }, { creating = false }, name.isNotBlank()) { Field("Tên công trình", name) { name = it }; Field("Người đo (không bắt buộc)", who) { who = it }; Field("Ghi chú", note, single = false) { note = it } }
    }
    renaming?.let { p -> var name by remember(p.id) { mutableStateOf(p.name) }; Ask("Đổi tên dự án", "Lưu tên", { vm.rename(p.id, name); renaming = null }, { renaming = null }, name.isNotBlank()) { Field("Tên công trình", name) { name = it } } }
    deleting?.let { (id, name) -> Ask("Xóa $name?", "Xóa vĩnh viễn", { vm.delete(id); deleting = null }, { deleting = null }, danger = true) { Text("Số đo, ảnh và lịch sử của dự án này sẽ bị xóa khỏi máy và không khôi phục được. Hãy xuất PDF, CSV hoặc GLB trước nếu còn cần.") } }
}

@Composable
fun SettingsScreen(vm: MainViewModel) = Column(Modifier.fillMaxSize()) {
    TopBar("Cài đặt và quyền riêng tư", vm::back)
    val uri = LocalUriHandler.current
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        @Composable fun sec(t: String, vararg p: String) = CardBox { Text(t, style = MaterialTheme.typography.titleMedium); p.forEach { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium) } }
        sec("Dữ liệu nằm ở đâu", "Dự án và ảnh được mã hóa trong vùng riêng của ứng dụng trên máy này. Khóa do Android Keystore bảo vệ.", "Ứng dụng không xin quyền Internet, không quảng cáo, không theo dõi và không tự gửi dữ liệu đi.",
            "Gỡ ứng dụng, xóa dữ liệu ứng dụng hoặc mất máy sẽ làm mất dự án chưa xuất. Dữ liệu không nằm trong sao lưu tự động của Google. Hãy xuất PDF, CSV và GLB sau mỗi buổi đo.")
        CardBox {
            Text("Google Play Services for AR", style = MaterialTheme.typography.titleMedium); Text(AR_NOTICE, Modifier.padding(top = 6.dp))
            Text("Đây là dịch vụ hệ thống riêng của Google. Nó có thể dùng mạng để tự cài đặt, cập nhật và tải hồ sơ thiết bị. VTP Measure 3D không dùng Cloud Anchors hay Geospatial API.", Modifier.padding(top = 6.dp))
            Secondary("Mở Chính sách quyền riêng tư của Google", Modifier.padding(top = 8.dp)) { runCatching { uri.openUri("https://policies.google.com/privacy") }.onFailure { vm.message = "Không mở được trình duyệt." } }
        }
        sec("Quyền ứng dụng dùng", "Camera: chỉ khi mở màn hình đo. Ảnh chỉ được lưu khi bạn bấm chụp và không vào thư viện ảnh chung.", "Khóa màn hình hoặc sinh trắc học: chỉ khi bạn khóa một dự án. Đây là khóa mở trong ứng dụng, bổ sung cho lớp mã hóa.")
        sec("Độ chính xác", "Số đo AR phục vụ khảo sát sơ bộ. Ứng dụng không ghi sai số ± vì chưa có dữ liệu kiểm chứng trên máy và điều kiện của bạn.", "Hãy so với thước thép hoặc máy laser trước khi gia công, thi công hoặc nghiệm thu.")
        sec("Phông chữ và giấy phép", "Be Vietnam Pro, giấy phép SIL Open Font License 1.1. ARCore SDK theo điều khoản bổ sung của Google. Tink, AndroidX và Kotlin theo Apache 2.0.")
        Text("Phiên bản ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = C.Soft); Spacer(Modifier.height(24.dp))
    }
}
