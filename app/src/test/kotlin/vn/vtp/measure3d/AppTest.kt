package vn.vtp.measure3d

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.vtp.measure3d.ar.ArTick
import vn.vtp.measure3d.core.draw.View
import vn.vtp.measure3d.core.export.ExportSelection
import vn.vtp.measure3d.core.geom.Vec2
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.measure.AimLevel
import vn.vtp.measure3d.core.measure.AimResult
import vn.vtp.measure3d.core.measure.AimState
import vn.vtp.measure3d.core.model.DimRole
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.HitKind
import vn.vtp.measure3d.core.model.ObjectType
import vn.vtp.measure3d.core.model.Placement
import vn.vtp.measure3d.core.model.PointSource
import vn.vtp.measure3d.core.store.BlobCipher
import vn.vtp.measure3d.data.ExportFormat
import vn.vtp.measure3d.data.Exporter
import vn.vtp.measure3d.data.PhotoVariant
import vn.vtp.measure3d.core.photo.PhotoDims
import vn.vtp.measure3d.ui.AppTheme
import vn.vtp.measure3d.ui.MeasureHud
import java.io.File

/** Màn hình cỡ HONOR 400 Pro (1280 × 2800 điểm ảnh, quy đổi 427 × 933 dp). Khung hình AR là GIẢ LẬP. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w427dp-h933dp-xxhdpi")
class AppTest {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private lateinit var vm: MainViewModel
    private val shots = File(System.getProperty("anhManHinh")!!).also { it.mkdirs() }

    companion object { val key: KeysetHandle by lazy { AeadConfig.register(); KeysetHandle.generateNew(PredefinedAeadParameters.AES256_GCM) } }
    private object TestCipher : BlobCipher { val a: Aead by lazy { key.getPrimitive(RegistryConfiguration.get(), Aead::class.java) }; override fun seal(plain: ByteArray, context: String): ByteArray = a.encrypt(plain, context.toByteArray()); override fun open(sealed: ByteArray, context: String): ByteArray = a.decrypt(sealed, context.toByteArray()) }

    @Before fun setUp() { org.robolectric.Shadows.shadowOf(app as android.app.Application).declareActionUnbindable("com.google.android.play.core.install.BIND_INSTALL_SERVICE"); app.cipherFactory = { TestCipher }; vm = MainViewModel(app) }
    private fun start() { rule.setContent { AppTheme { AppContent(vm) { _, f -> f() } } }; await(8000) { !vm.loading } }
    /** Chờ việc nền thật: vừa cho luồng chính chạy vừa nhường thời gian cho luồng khác. */
    private fun await(ms: Long, done: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!done()) { check(System.currentTimeMillis() < end) { "Quá thời gian chờ" }; org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.waitForIdle(); Thread.sleep(15) } }
    private fun shot(name: String) { rule.waitForIdle(); val r = rule.onAllNodes(isRoot()); val n = r.fetchSemanticsNodes().size; for (i in 0 until n) { val b = r[i].captureToImage().asAndroidBitmap(); File(shots, name + (if (i == 0) "" else "-lop$i") + ".png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    private fun sample() { vm.addSample(); await(30000) { vm.busy == null && vm.projects.isNotEmpty() } }
    private fun openSample() { sample(); vm.open(vm.projects[0].id); await(8000) { vm.project != null }; rule.waitForIdle() }

    /** Khung hình giả: camera ở [eye] nhìn vào [p]; mọi đỉnh cũ được chiếu lên màn hình như thật. */
    private fun aim(p: Vec3?, eye: Vec3 = Vec3(0.5, 2.0, 1.5), source: PointSource = PointSource.MEASURED, tracking: Boolean = true) {
        val w = 1280; val h = 2800; val v = View.perspective(eye, p ?: Vec3(6.0, 2.0, 1.0), 60.0, w, h)
        val screen = vm.engine!!.scene.points.mapNotNull { (id, q) -> v.px(q)?.let { id to it } }.toMap()
        val st = if (!tracking) AimState(AimLevel.BLOCKED, "Đang tìm lại vị trí", "Lia máy chậm quanh khu vực vừa đo để ứng dụng bám lại", null, 0f) else if (p == null) AimState(AimLevel.BLOCKED, "Chưa bắt được bề mặt tại tâm ngắm", "Lia máy chậm qua vùng có vân, hoặc đổi góc nhìn rồi ngắm lại", null, 0f)
        else AimState(AimLevel.STABLE, "Bám tốt trên độ sâu", "Có thể chốt điểm", Placement(p, source, HitKind.DEPTH), 1f)
        vm.tick.value = ArTick(AimResult(st, live = p.takeIf { tracking }), screen, w, h, tracking, 1, null)
    }
    private fun put(p: Vec3) { aim(p); assertTrue(vm.message.orEmpty(), vm.confirm()) }
    private fun code(id: String) = vm.project!!.geo.point(id)!!.code
    private fun id(c: String) = vm.project!!.geo.points.first { it.code == c }.id
    private fun hud() { rule.setContent { AppTheme { MeasureHud(vm) } }; await(8000) { !vm.loading }; vm.create("Khảo sát nhà", "", ""); vm.attachEngineForTest() }

    @Test fun `kich ban day du bang nut bam tren man hinh do`() {
        hud()
        aim(Vec3(0.0, 0.0, 0.0)); rule.onNodeWithContentDescription("Đặt điểm đầu").performClick()
        aim(Vec3(6.0, 0.0, 0.0)); rule.onNodeWithContentDescription("Đặt điểm").performClick(); shot("do-01-AB")
        put(Vec3(6.0, 0.0, 3.0)); aim(Vec3(6.0, 1.2, 2.6)); shot("do-02-phan-loai"); rule.onNodeWithText("Cao cột").performClick()
        assertEquals("Cột C01", vm.project!!.geo.objects[0].title); assertEquals(DimRole.HEIGHT, vm.project!!.geo.edges[1].role)
        put(Vec3(6.0, 4.0, 3.0)); put(Vec3(6.0, 4.0, 0.0)); assertEquals(5, vm.project!!.geo.points.size)
        vm.proposeFace(id("B")); aim(null); shot("do-03-khep-mat"); assertEquals(listOf("B", "C", "D", "E"), vm.facePreview!!.loop.map(::code)); rule.onNodeWithText("Khép mặt").performClick()
        assertEquals(1, vm.project!!.geo.faces.size); val n = vm.project!!.geo.edges.size
        rule.onNodeWithContentDescription("Ngắt nét").performClick(); put(Vec3(6.0, 8.0, 0.0)); assertEquals("ngắt nét rồi đặt F không tạo đoạn nối", n, vm.project!!.geo.edges.size); put(Vec3(6.0, 8.0, 3.0)); assertEquals(n + 1, vm.project!!.geo.edges.size)
        vm.continueFrom(id("B")); put(Vec3(9.0, 0.0, 0.0)); val last = vm.project!!.geo.edges.last(); assertEquals("BH", vm.project!!.geo.code(last))
        rule.onNodeWithContentDescription("Hoàn tác").performClick(); assertEquals(n + 1, vm.project!!.geo.edges.size); assertEquals(1, vm.project!!.geo.faces.size)
    }

    @Test fun `camera khong mo duoc thi bao ly do va dung yen cho xu ly`() {
        val f = vn.vtp.measure3d.ar.ArPhase.Failed("Máy báo camera đang bận hoặc bị chặn.", "Lỗi cuối: CameraNotAvailableException"); var retry = 0
        rule.setContent { AppTheme { vn.vtp.measure3d.ui.CameraFailed(vm, f) { retry++ } } }; await(8000) { !vm.loading }
        rule.onNodeWithText("Thử lại").performClick(); assertEquals(1, retry); rule.onNodeWithText("Lỗi cuối: CameraNotAvailableException").assertExists(); shot("do-09-loi-camera")
        rule.onNodeWithText("Chép thông tin lỗi").performClick(); assertEquals("Lỗi cuối: CameraNotAvailableException", app.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
    }

    @Test fun `man hinh chinh mo, tam dung, quay lai va dong khong loi`() {
        val c = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); assertFalse(c.get().isFinishing); c.pause().stop().restart().start().resume().pause().stop().destroy()
    }

    @Test fun `net lech nen thi de nghi can lai, so do khong doi`() {
        hud(); listOf(Vec3(3.0, 0.0, 0.0), Vec3(3.6, 0.0, 0.0), Vec3(3.6, 0.6, 0.0), Vec3(3.0, 0.6, 0.0)).forEach(::put); aim(Vec3(3.3, 0.3, 0.15)); val t = vm.tick.value!!; vm.lastEdge = null
        vm.tick.value = ArTick(t.aim, t.screen, t.w, t.h, true, 5, null, drift = 0.15); rule.onNodeWithText("Nét vẽ đang lệch nền khoảng 0,15 m").assertExists(); shot("do-11-lech-nen")
        val g = vm.project!!.geo; vm.startTask(AimTask.Reseat(id("A"))); aim(Vec3(3.02, 0.01, 0.15)); assertNull("không bắt dính khi căn lại", vm.snapCandidate(vm.tick.value)); assertTrue(vm.confirm()); assertEquals(g, vm.project!!.geo); assertEquals(AimTask.Place, vm.task)
    }

    @Test fun `tinh chinh vi tri chi ap dung khi dong y va hoan tac duoc`() {
        hud(); listOf(Vec3(3.0, 0.0, 0.0), Vec3(3.55, 0.0, 0.0), Vec3(3.55, 0.55, 0.0)).forEach(::put); val g = vm.project!!.geo; aim(Vec3(3.3, 0.3, 0.0)); val t = vm.tick.value!!; val live = vm.engine!!.scene.points
        val m = mapOf(id("A") to Vec3(2.975, 0.0, 0.0), id("B") to Vec3(3.575, 0.0, 0.0), id("C") to Vec3(3.575, 0.6, 0.0)); assertEquals(3, live.size); val now = ArTick(t.aim, t.screen, t.w, t.h, true, 5, null, refine = m); vm.tick.value = now
        rule.onNodeWithText("Xem thay đổi").performClick(); rule.onNodeWithText("AB: 0,55 m thành 0,60 m").assertExists(); assertEquals("xem trước không đổi dữ liệu", g, vm.project!!.geo); shot("do-12-tinh-chinh")
        rule.onNodeWithText("Giữ số cũ").performClick(); assertNull("đã từ chối thì không hỏi lại", vm.refineOffer(now)); assertEquals(g, vm.project!!.geo)
        vm.refineReview = m; vm.acceptRefine(); assertEquals(0.6, vm.project!!.geo.metrics(vm.project!!.geo.edges[0])!!.length3d, 1e-9); vm.undo(); assertEquals(0.55, vm.project!!.geo.metrics(vm.project!!.geo.edges[0])!!.length3d, 1e-9)
    }

    @Test fun `thong tin bao loi khong chua du lieu du an`() {
        hud(); put(Vec3(1.234, 5.678, 0.0)); vm.tick.value = null; val d = vm.engine!!.diagnostics(); assertTrue(d, "Google Play Services for AR" in d && "Lượt vẽ" in d); for (x in listOf("Khảo sát nhà", "1.234", "1,23", "5.678", vm.project!!.id)) assertFalse(x, x in d); shot("do-10-dang-mo")
    }

    @Test fun `mat bam thi khong chot duoc va khong doi du lieu`() {
        hud(); put(Vec3(0.0, 0.0, 0.0)); val g = vm.project!!.geo
        aim(Vec3(1.0, 0.0, 0.0), tracking = false); shot("do-04-mat-bam"); assertFalse(vm.confirm()); aim(null); assertFalse(vm.confirm()); assertEquals(g, vm.project!!.geo)
        vm.choose(vn.vtp.measure3d.core.model.ConstraintKind.VERTICAL); vm.penUp(); vm.choose(vn.vtp.measure3d.core.model.ConstraintKind.VERTICAL); assertEquals("chưa có điểm trước thì không bật phương đứng", vn.vtp.measure3d.core.model.ConstraintKind.FREE, vm.constraint)
    }

    @Test fun `bat dinh dinh cu nhung do khep vong thi khong`() {
        hud(); put(Vec3(3.0, 0.0, 0.0)); put(Vec3(3.0, 2.0, 0.0)); put(Vec3(5.0, 2.0, 0.0)); aim(Vec3(3.0, 0.01, 0.0)); assertEquals(id("A"), vm.snapCandidate(vm.tick.value)); assertTrue(vm.confirm()); assertEquals(3, vm.project!!.geo.points.size)
        vm.startTask(AimTask.Closure(id("A"))); aim(Vec3(3.03, 0.04, 0.0)); assertNull(vm.snapCandidate(vm.tick.value)); shot("do-05-khep-vong"); assertTrue(vm.confirm()); val c = vm.project!!.closures.single(); assertEquals(0.05, c.deviationM, 1e-9); assertEquals(AimTask.Place, vm.task)
    }

    @Test fun `do lai dinh dung chung phai xac nhan`() {
        hud(); listOf(Vec3(6.0, 0.0, 0.0), Vec3(6.0, 0.0, 3.0), Vec3(6.0, 4.0, 3.0)).forEach(::put); vm.startTask(AimTask.Remeasure(id("B"))); val g = vm.project!!.geo; aim(Vec3(6.0, 0.0, 3.1)); vm.confirm(); assertEquals("chưa xác nhận thì chưa đổi", g, vm.project!!.geo); assertEquals(2, vm.pendingMove!!.impact.edges.size); shot("do-06-do-lai"); vm.applyMove(); assertEquals(3.1, vm.project!!.geo.site(id("B"))!!.z, 1e-9)
    }

    @Test fun `phien moi mo khu vuc rieng roi can chinh bang ba moc`() {
        hud(); listOf(Vec3(6.0, 0.0, 0.0), Vec3(6.0, 0.0, 3.0), Vec3(6.0, 4.0, 3.0), Vec3(6.0, 4.0, 0.0)).forEach(::put); val site = vm.project!!.geo.points.associate { it.code to vm.project!!.geo.site(it)!! }
        // Ứng dụng khởi động lại: phiên AR mới có hệ tọa độ khác hẳn.
        vm.attachEngineForTest(); assertTrue(vm.needsAlign); val t = vn.vtp.measure3d.core.geom.Rigid(vn.vtp.measure3d.core.geom.Quat.aboutZ(1.2), Vec3(-2.0, 3.0, 0.4)); fun seen(c: String) = t.apply(site.getValue(c))
        aim(null); shot("do-07-chua-khop"); vm.startAlign(); assertNull(vm.project!!.geo.frames.last().toSite)
        for (c in listOf("A", "B", "C")) { vm.aimMark(id(c), false); aim(seen(c)); assertTrue(vm.confirm()) }; vm.aimMark(id("D"), true); aim(seen("D") + Vec3(0.0, 0.0, 0.02)); vm.confirm()
        assertTrue(vm.align!!.result!!.max < 1e-6); assertEquals(0.02, vm.align!!.result!!.checkDeviation!!, 1e-6); aim(null); shot("do-08-can-chinh"); vm.acceptAlign(); assertFalse(vm.needsAlign)
        vm.continueFrom(id("D")); put(t.apply(site.getValue("D") + Vec3(2.0, 0.0, 0.0))); assertEquals(2.0, vm.project!!.geo.metrics(vm.project!!.geo.edges.last())!!.length3d, 1e-6)
    }

    @Test fun `tu luu va mo lai sau khi tat ung dung`() {
        hud(); put(Vec3(0.0, 0.0, 0.0)); put(Vec3(6.0, 0.0, 0.0)); val p = vm.project!!; vm.flush()
        val vm2 = MainViewModel(app); await(8000) { !vm2.loading && vm2.projects.isNotEmpty() }; vm2.open(p.id); await(8000) { vm2.project != null }; assertEquals(p.geo, vm2.project!!.geo)
        val raw = File(app.filesDir, "du-an/${p.id}/project.bin").readBytes(); assertFalse("Khảo sát" in String(raw))
    }

    @Test fun `trang dau, tao du an va cai dat`() {
        start(); shot("01-trang-dau-rong")
        // Nút phải thật sự nhận được chạm, không bị lớp khác che.
        rule.onNodeWithText("Mở nhà mẫu (giả lập)").performTouchInput { down(center); up() }; await(30000) { vm.projects.size == 1 && vm.busy == null }; vm.delete(vm.projects[0].id); await(8000) { vm.projects.isEmpty() }; 
        // Hộp thoại có ô nhập làm Robolectric không bao giờ rảnh (tái hiện được với AlertDialog + OutlinedTextField chuẩn).
        // Vì vậy tạo dự án trực tiếp; hộp thoại này phải thử trên máy thật.
        vm.create("Khảo sát nhà", "", ""); await(8000) { vm.stack.last() == Screen.Measure }; shot("03-chua-co-quyen")
        assertEquals("Khảo sát nhà", vm.project!!.name); rule.onNodeWithText("Xem dự án và nhập tay").performClick(); rule.waitForIdle(); vm.placeManual(null, Vec3.ZERO); vm.placeManual(id("A"), Vec3(6.0, 0.0, 0.0)); assertEquals(PointSource.MANUAL, vm.project!!.geo.points.last().source); assertEquals("Nhập tay", vm.project!!.geo.edgeSource(vm.project!!.geo.edges[0])); vm.back(); vm.go(Screen.Settings); shot("04-cai-dat")
    }

    @Test fun `xem lai mo hinh, bang, anh va kiem tra`() {
        start(); sample(); shot("05-danh-sach"); vm.open(vm.projects[0].id); await(8000) { vm.project != null }; await(20000) { vm.faceImages.isNotEmpty() }; settle(); shot("06-mo-hinh")
        val bc = vm.project!!.geo.let { g -> g.edges.first { g.code(it) == "BC" }.id }; vm.selection = "edge" to bc; settle(); shot("07-chon-cot"); rule.onAllNodes(hasText("Ảnh P03")).onFirst().performClick(); await(5000) { vm.stack.last() is Screen.PhotoView }; vm.back(); vm.selection = null
        rule.onNodeWithText("Mặt bằng").performClick(); settle(); shot("08-mat-bang"); rule.onNodeWithText("Mặt đứng").performClick(); settle(); shot("09-mat-dung"); rule.onNodeWithText("Bảng").performClick(); shot("10-bang"); rule.onNodeWithText("Ảnh").performClick(); settle(); shot("11-album"); rule.onNodeWithText("Kiểm tra").performClick(); shot("12-kiem-tra")
    }
    private fun settle() { repeat(12) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.waitForIdle() } }

    @Test fun `man hinh anh, che rieng tu, phu anh va xuat`() {
        start(); openSample(); val p = vm.project!!; vm.go(Screen.PhotoView(p.photos[0].id)); settle(); shot("13-anh-toan-canh"); vm.back(); vm.go(Screen.PhotoView(p.photos[2].id)); settle(); shot("14-anh-cot")
        rule.onNodeWithText("Mô hình 3D").performClick(); settle(); shot("15-mo-hinh-cung-goc"); vm.back(); vm.go(Screen.Texture(p.geo.faces[0].id)); settle(); shot("16-phu-anh"); rule.onNodeWithText("Xem trước").performClick(); await(20000) { vm.busy == null }; settle(); shot("17-anh-nan-phang"); vm.back(); vm.go(Screen.Export); settle(); shot("18-xuat")
    }

    @Test fun `xuat du moi dinh dang bang bo ma hoa anh Android`() {
        start(); openSample(); val p = vm.project!!; val sel = ExportSelection(photos = p.photos.map { it.id }.toSet(), texturedModel = true); val out = File(shots, "xuat").also { it.mkdirs() }
        for (f in ExportFormat.entries) { val b = vm.exporter.export(p, sel, f); assertTrue(f.name, b.size > 200); File(out, f.name.lowercase() + "." + f.ext).writeBytes(b) }
        for (v in PhotoVariant.entries) File(out, "${v.name.lowercase()}.jpg").writeBytes(vm.exporter.photo(p, sel, p.photos[2].id, v, PhotoDims.Mode.AT_CAPTURE)!!)
        assertNull("ảnh không được chọn thì không xuất", vm.exporter.photo(p, ExportSelection(), p.photos[0].id, PhotoVariant.ORIGINAL, PhotoDims.Mode.AT_CAPTURE))
        assertEquals("Nha-mau-du-lieu-gia-lap-x.pdf", Exporter.fileName(p, "x", "pdf")); assertEquals("Duong-Dinh-De-x.pdf", Exporter.fileName(p.copy(name = "Đường Đình Đệ"), "x", "pdf"))
        val i = vm.exporter.share("a.pdf", "application/pdf", byteArrayOf(1)); assertEquals("content", i.clipData!!.getItemAt(0).uri.scheme); assertTrue(i.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0); assertEquals(0, i.flags and android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION); vm.exporter.purge(0); assertTrue(File(app.cacheDir, "chia-se").listFiles()!!.isEmpty())
    }

    @Test fun `xoa anh giu nguyen so do`() {
        start(); openSample(); val p = vm.project!!; val g = p.geo.edges; val x = p.photos[3].id; vm.deletePhoto(x); assertEquals(g, vm.project!!.geo.edges); assertEquals(4, vm.project!!.photos.size); assertTrue(vm.project!!.geo.faces[0].textures.isEmpty()); vm.flush(); await(5000) { !File(app.filesDir, "du-an/${p.id}/photo-$x.bin").exists() }
    }
}
