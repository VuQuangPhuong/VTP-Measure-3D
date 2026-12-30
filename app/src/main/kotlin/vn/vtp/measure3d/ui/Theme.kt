package vn.vtp.measure3d.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import vn.vtp.measure3d.MainViewModel
import vn.vtp.measure3d.R

/** Bảng màu theo dụng cụ hiện trường: nền mực xanh đen, vàng cọc tiêu cho kích thước, xanh ngọc cho lựa chọn. */
object C {
    val Ink = Color(0xFF12222E); val Panel = Color(0xE6101C26); val Deep = Color(0xFF10303F); val Blue = Color(0xFF005C80)
    val Marker = Color(0xFFFFC700); val Teal = Color(0xFF00897B); val TealLight = Color(0xFF40E0D0); val Warn = Color(0xFFC24A00); val WarnSoft = Color(0xFFFFE9DC); val Bad = Color(0xFFB3261E)
    val Paper = Color(0xFFF7F9FA); val Card = Color.White; val Line = Color(0xFFD3DCE2); val Soft = Color(0xFF52626E); val Tag = Color(0xFF961E1E)
}

private val Viet = FontFamily(Font(R.font.be_vietnam_pro, FontWeight.Normal), Font(R.font.be_vietnam_pro_bold, FontWeight.Bold))

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val s = lightColorScheme(primary = C.Blue, onPrimary = Color.White, secondary = C.Teal, background = C.Paper, onBackground = C.Ink, surface = C.Card, onSurface = C.Ink, onSurfaceVariant = C.Soft, outline = C.Line, error = C.Bad,
        surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerLow = Color.White, secondaryContainer = Color(0xFFD5ECE9), onSecondaryContainer = C.Ink, primaryContainer = Color(0xFFD8E8EF), onPrimaryContainer = C.Ink)
    fun t(size: Int, line: Int, bold: Boolean = false) = TextStyle(fontFamily = Viet, fontSize = size.sp, lineHeight = line.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    MaterialTheme(s, typography = Typography(headlineLarge = t(28, 36, true), headlineMedium = t(24, 32, true), headlineSmall = t(20, 28, true), titleLarge = t(19, 26, true), titleMedium = t(16, 23, true), titleSmall = t(14, 20, true),
        bodyLarge = t(16, 24), bodyMedium = t(14, 21), bodySmall = t(12, 18), labelLarge = t(14, 20, true), labelMedium = t(12, 17, true), labelSmall = t(11, 15, true)), shapes = Shapes(extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp)), content = content)
}

object Icons {
    private fun icon(name: String, vararg d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply { d.forEach { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) } }.build()
    val Add = icon("add", "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val Undo = icon("undo", "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88c3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z")
    val Redo = icon("redo", "M18.4,10.6C16.55,8.99 14.15,8 11.5,8c-4.65,0 -8.58,3.03 -9.96,7.22L3.9,16c1.05,-3.19 4.05,-5.5 7.6,-5.5c1.95,0 3.73,0.72 5.12,1.88L13,16h9V7L18.4,10.6z")
    val Break = icon("break", "M2,11h6v2H2z M16,11h6v2h-6z M10.2,5h1.6l2,14h-1.6z")
    val Camera = icon("camera", "M9,2L7.17,4H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9z M12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5s5,2.24 5,5S14.76,17 12,17z M12,9a3,3 0 1,0 0,6a3,3 0 1,0 0,-6z")
    val Tools = icon("tools", "M3,17v2h6v-2H3z M3,5v2h10V5H3z M13,21v-2h8v-2h-8v-2h-2v6H13z M7,9v2H3v2h4v2h2V9H7z M21,13v-2H11v2H21z M15,9h2V7h4V5h-4V3h-2V9z")
    val Back = icon("back", "M20,11H7.83l5.59,-5.59L12,4l-8,8l8,8l1.41,-1.41L7.83,13H20V11z")
    val Next = icon("next", "M12,4l-1.41,1.41L16.17,11H4v2h12.17l-5.58,5.59L12,20l8,-8L12,4z")
    val More = icon("more", "M12,8a2,2 0 1,0 0,-4a2,2 0 1,0 0,4z M12,14a2,2 0 1,0 0,-4a2,2 0 1,0 0,4z M12,20a2,2 0 1,0 0,-4a2,2 0 1,0 0,4z")
    val Close = icon("close", "M19,6.41L17.59,5L12,10.59L6.41,5L5,6.41L10.59,12L5,17.59L6.41,19L12,13.41L17.59,19L19,17.59L13.41,12L19,6.41z")
    val Delete = icon("delete", "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6V19z M19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z")
    val Check = icon("check", "M9,16.17L4.83,12l-1.42,1.41L9,19L21,7l-1.41,-1.41L9,16.17z")
    val Lock = icon("lock", "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10C20,8.9 19.1,8 18,8z M9,6c0,-1.66 1.34,-3 3,-3s3,1.34 3,3v2H9V6z")
    val Share = icon("share", "M18,16.1c-0.8,0 -1.4,0.3 -2,0.8l-7.1,-4.1c0,-0.3 0.1,-0.5 0.1,-0.8s0,-0.5 -0.1,-0.7l7,-4.1C16.5,7.7 17.2,8 18,8c1.7,0 3,-1.3 3,-3s-1.3,-3 -3,-3s-3,1.3 -3,3c0,0.2 0,0.5 0.1,0.7l-7,4.1C7.5,9.3 6.8,9 6,9c-1.7,0 -3,1.3 -3,3s1.3,3 3,3c0.8,0 1.5,-0.3 2,-0.8l7.1,4.2C15,18.6 15,18.8 15,19c0,1.6 1.3,2.9 3,2.9s3,-1.3 3,-2.9S19.6,16.1 18,16.1z")
    val Pause = icon("pause", "M6,19h4V5H6V19z M14,5v14h4V5H14z")
    val Cube = icon("cube", "M12,2L3,7v10l9,5l9,-5V7L12,2z M12,4.3L18,7.6L12,11L6,7.6L12,4.3z M5,9.3l6,3.4v6.6l-6,-3.3V9.3z M13,19.3v-6.6l6,-3.4V16L13,19.3z")
    val Table = icon("table", "M3,4v16h18V4H3z M8,18H5v-3h3V18z M8,13H5v-3h3V13z M19,18h-9v-3h9V18z M19,13h-9v-3h9V13z")
    val Photo = icon("photo", "M21,19V5c0,-1.1 -0.9,-2 -2,-2H5C3.9,3 3,3.9 3,5v14c0,1.1 0.9,2 2,2h14C20.1,21 21,20.1 21,19z M8.5,13.5l2.5,3l3.5,-4.5l4.5,6H5L8.5,13.5z")
    val Warning = icon("warning", "M1,21h22L12,2L1,21z M13,18h-2v-2h2V18z M13,14h-2v-4h2V14z")
    val Settings = icon("settings", "M12,8a4,4 0 1,0 0,8a4,4 0 1,0 0,-8z M10.5,2h3l0.5,2.6l2,0.9l2.2,-1.5l2.1,2.1l-1.5,2.2l0.9,2l2.6,0.5v3l-2.6,0.5l-0.9,2l1.5,2.2l-2.1,2.1l-2.2,-1.5l-2,0.9L13.5,22h-3L10,19.4l-2,-0.9l-2.2,1.5l-2.1,-2.1l1.5,-2.2l-0.9,-2L1.7,13.2v-3l2.6,-0.5l0.9,-2L3.7,5.5l2.1,-2.1L8,4.9l2,-0.9z")
    val Torch = icon("torch", "M6,2h12v3l-3,4v13H9V9L6,5V2z")
}

/** Khung chung: thông báo ngắn, trạng thái bận, lỗi lưu. */
@Composable
fun Shell(vm: MainViewModel, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(C.Paper)) {
        content()
        val m = vm.message
        LaunchedEffect(m) { if (m != null) { delay(4500); vm.message = null } }
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.saveError?.let { e -> Surface(color = C.Bad, shape = RoundedCornerShape(12.dp)) { Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text(e, Modifier.weight(1f).padding(vertical = 10.dp), color = Color.White, style = MaterialTheme.typography.bodySmall); TextButton(vm::retrySave) { Text("Thử lưu lại", color = Color.White) } } } }
            if (m != null) Surface(color = C.Ink, shape = RoundedCornerShape(12.dp), shadowElevation = 6.dp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.clickable { vm.message = null }) { Text(m, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), color = Color.White, style = MaterialTheme.typography.bodyMedium) }
        }
        vm.busy?.let { b -> Box(Modifier.fillMaxSize().background(Color(0x99101C26)).clickable(enabled = true, onClick = {}), Alignment.Center) { Surface(shape = RoundedCornerShape(16.dp)) { Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(16.dp)); Text(b) } } } }
        vm.fatal?.let { f -> Box(Modifier.fillMaxSize().background(C.Paper), Alignment.Center) { Text(f, Modifier.padding(32.dp), style = MaterialTheme.typography.bodyLarge) } }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, sub: String = "", actions: @Composable () -> Unit = {}) = Surface(color = C.Deep, contentColor = Color.White) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.Back, "Quay lại") } else Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) { Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1); if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Color(0xFFB9CBD5), maxLines = 1) }
        actions()
    }
}

@Composable
fun Primary(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 52.dp), enabled, RoundedCornerShape(14.dp), ButtonDefaults.buttonColors(C.Blue, Color.White)) { if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }; Text(text) }

@Composable
fun Secondary(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color = C.Blue, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 52.dp), enabled, RoundedCornerShape(14.dp), ButtonDefaults.outlinedButtonColors(contentColor = color), border = BorderStroke(1.dp, if (enabled) color.copy(alpha = .5f) else C.Line)) { if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }; Text(text) }

@Composable
fun Chip(text: String, on: Boolean, dark: Boolean = false, onClick: () -> Unit) {
    val bg = if (on) (if (dark) C.TealLight else C.Teal) else if (dark) Color(0xF02C404E) else Color.White
    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(bg).border(1.dp, if (on || dark) Color.Transparent else C.Line, RoundedCornerShape(20.dp)).clickable(role = Role.RadioButton, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 14.dp), Alignment.Center) {
        Text(text, color = if (on) (if (dark) C.Ink else Color.White) else if (dark) Color.White else C.Ink, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Tag(text: String, bg: Color, fg: Color = Color.White) = Text(text, Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp), color = fg, style = MaterialTheme.typography.labelSmall)

@Composable
fun CardBox(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, selected: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card).border(if (selected) 2.dp else 1.dp, if (selected) C.Teal else C.Line, RoundedCornerShape(14.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(14.dp), content = content)

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, number: Boolean = false, suffix: String = "", single: Boolean = true, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = single, suffix = if (suffix.isEmpty()) null else { { Text(suffix) } }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text))

@Composable
fun Ask(title: String, ok: String, onOk: () -> Unit, onCancel: () -> Unit, okEnabled: Boolean = true, danger: Boolean = false, cancel: String = "Hủy", content: @Composable ColumnScope.() -> Unit) =
    AlertDialog(onCancel, { TextButton(onOk, enabled = okEnabled) { Text(ok, color = if (!okEnabled) C.Soft else if (danger) C.Bad else C.Blue) } }, dismissButton = { TextButton(onCancel) { Text(cancel, color = C.Soft) } },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp), content = content) }, containerColor = Color.White)

@Composable
fun BottomPanel(content: @Composable ColumnScope.() -> Unit) = Surface(color = Color.White, shadowElevation = 12.dp) { Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(10.dp), content = content) }
