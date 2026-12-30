package vn.vtp.measure3d.core

import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import vn.vtp.measure3d.core.Fx.edge
import vn.vtp.measure3d.core.draw.*
import vn.vtp.measure3d.core.export.*
import vn.vtp.measure3d.core.model.*
import vn.vtp.measure3d.core.photo.*
import vn.vtp.measure3d.core.sample.Sample
import vn.vtp.measure3d.core.store.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.time.ZoneId

class ExportTest {
    companion object {
        private var n = 0
        val sample by lazy { Sample.build(AwtCodec, 1_767_225_600_000, id = "mau", newId = { "s${n++}" }) }
        val out = File(System.getProperty("outDir")).also { it.mkdirs() }
        fun all(p: Project) = ExportSelection(photos = p.photos.map { it.id }.toSet(), texturedModel = true)
        fun prepared(p: Project, id: String): PreparedPhoto? = p.photo(id)?.let { ph -> Privacy.apply(AwtCodec.decode(sample.photos.getValue(id)), ph.masks).let { PreparedPhoto(AwtCodec.jpeg(it), it.w, it.h) } }
        fun images(p: Project) = TextureBaker.bakeAll(p, Scene.build(p.geo), { id -> p.photo(id)?.let { AwtCodec.decode(prepared(p, id)!!.jpeg) } })
        fun report(p: Project, k: ReportKind) = ReportBuilder(p, k, AwtCodec, images(p), ZoneId.of("Asia/Ho_Chi_Minh")) { prepared(p, it) }.build()
        fun glbJson(b: ByteArray): JsonObject { val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); return Json.parseToJsonElement(String(b, 20, bb.getInt(12))).jsonObject }
    }

    @Test fun `xuat bo mau day du de mo bang trinh xem doc lap`() {
        val p = ExportFilter.apply(sample.project, all(sample.project)); val sc = Scene.build(p.geo, images = images(p))
        for (k in ReportKind.entries) { val r = report(p, k); File(out, "bao-cao-${k.name.lowercase()}.pdf").writeBytes(r.write()); r.pages.forEachIndexed { i, pg -> if (k == ReportKind.FIELD && System.getenv("XEM_TRANG") != null) AwtRenderer.save(Drawing(pg.w, pg.h, pg.ops), File(out, "trang/%02d.png".format(i + 1)), 1.6) } }
        File(out, "doan-do.csv").writeBytes(Csv.edges(p)); File(out, "toa-do-diem.csv").writeBytes(Csv.points(p)); File(out, "dien-tich-mat.csv").writeBytes(Csv.faces(p))
        File(out, "mo-hinh-co-anh.glb").writeBytes(Glb.write(p, sc, AwtCodec))
        val none = ExportFilter.apply(sample.project, ExportSelection()); File(out, "mo-hinh-khong-anh.glb").writeBytes(Glb.write(none, Scene.build(none.geo), AwtCodec))
        for (ph in p.photos) AwtRenderer.save(SharedDrawings.photoWithDims(p, ph, prepared(p, ph.id)!!, PhotoDims.Mode.AT_CAPTURE), File(out, "anh/${ph.code}-kich-thuoc.png"))
        AwtRenderer.save(SharedDrawings.compare(p, sc, p.photos[0], prepared(p, p.photos[0].id)!!, PhotoDims.Mode.AT_CAPTURE)!!, File(out, "anh/so-sanh-P01.png"))
        AwtRenderer.save(ModelRenderer.render(sc, ModelRenderer.perspective(sc, 1600, 1100, 205.0), ViewOptions(scale = 2.0), p.photos.map { it to p.geo.frameMap.getValue(it.frameId!!).toSite!! }).drawing, File(out, "anh/mo-hinh.png"))
    }

    @Test fun `PDF co chu tieng Viet, ma doi chieu va lien ket toi trang anh`() {
        val p = ExportFilter.apply(sample.project, all(sample.project)); val r = report(p, ReportKind.FIELD)
        val texts = r.pages.map { pg -> texts(pg.ops) }
        assertTrue(texts.all { t -> t.any { DISCLAIMER == it } && t.any { SYNTHETIC_TAG == it } && t.any { it.startsWith("Trang ") } })
        for (ph in p.photos) { val i = texts.indexOfFirst { t -> t.any { it.startsWith("${ph.code} · Ảnh kèm số đo") } }; assertTrue(ph.code, i > 0); assertTrue("bảng dẫn tới trang ${i + 1}", r.pages.any { pg -> pg.links.any { it.page == i } }); assertTrue(texts.flatten().any { "${ph.code}, tr." in it || it.endsWith("tr. ${i + 1}") || "tr. ${i + 1}" in it }) }
        assertTrue(texts.flatten().any { it == "Cột C01 · Cao 3,00 m" })
        // Mọi ký tự đều có trong phông nhúng, không có ô vuông.
        val bad = texts.flatten().flatMap { it.toList() }.filter { !Font.regular.has(it) || !Font.bold.has(it) }.toSet(); assertTrue("thiếu ký tự $bad", bad.isEmpty())
        val h = Pdf.A4H; r.pages.forEach { pg -> flat(pg.ops).filterIsInstance<Op.Text>().forEach { assertTrue("${it.text} tràn trang", it.at.y in 0.0..h && it.at.x >= -200) } }
    }
    private fun flat(o: List<Op>): List<Op> = o.flatMap { if (it is Op.Clip) flat(it.ops) else listOf(it) }
    private fun texts(o: List<Op>) = flat(o).filterIsInstance<Op.Text>().map { it.text }

    @Test fun `bang dai lap tieu de khi sang trang`() {
        val e = Fx.editor(); for (i in 0 until 130) e.place(Placement(vn.vtp.measure3d.core.geom.Vec3(i.toDouble(), (i % 3).toDouble(), 0.0)))
        val r = ReportBuilder(e.project, ReportKind.SUMMARY, AwtCodec, emptyMap(), ZoneId.of("UTC")) { null }.build()
        val heads = r.pages.count { pg -> texts(pg.ops).let { "Giá trị" in it && "Dài 3D" in it } }; val rows = r.pages.count { pg -> texts(pg.ops).any { it.matches(Regex("[A-Z]\\d*-?[A-Z]\\d*")) && "-" in it } }
        assertTrue("trang $heads", heads >= 3); assertTrue(heads <= r.pages.size); assertTrue(rows >= 3)
    }

    @Test fun `CSV dung so lieu, co BOM va vo hieu hoa cong thuc`() {
        val (e, _) = Fx.scenario(); e.updateEdge(e.edge("AB").id) { it.copy(note = "=HYPERLINK(\"http://x\";\"y\")") }; e.updateEdge(e.edge("BC").id) { it.copy(note = "+84 gọi; \"gấp\"") }; e.updateEdge(e.edge("CD").id) { it.copy(note = " @SUM(A1)") }
        val b = Csv.edges(e.project); assertArrayEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), b.take(3).toByteArray())
        val l = String(b).removePrefix("\uFEFF").split("\r\n"); assertEquals(18, l[0].split(';').size)
        val ab = l.first { it.startsWith("AB;") }; assertTrue(ab, "6,0000;6,0000;0,0000" in ab); assertTrue(ab, "\"'=HYPERLINK(\"\"http://x\"\"" in ab)
        assertTrue(l.first { it.startsWith("BC;") }.endsWith("\"'+84 gọi; \"\"gấp\"\"\"")); assertTrue(l.first { it.startsWith("CD;") }.endsWith("' @SUM(A1)")); assertTrue("số âm vẫn là số", ";-3,0000;" in l.first { it.startsWith("DE;") })
        assertTrue(String(Csv.edges(e.project, Csv.Style.EN)).contains("6.0000,6.0000"))
        val f = String(Csv.faces(e.project)); assertTrue(f, "M01;Chưa xếp nhóm;;B C D E;14,0000;12,0000;0;0,0000;12,0000" in f)
        for (s in listOf("\t=1", "\r=1", "＝1", "-1+2")) assertTrue(s, Csv.text(s).startsWith("'")); assertEquals("Cột 1", Csv.text("Cột 1"))
    }

    @Test fun `GLB don vi met, truc Y len, co doan roi va mat, lo cua khong bi lap`() {
        val p = ExportFilter.apply(sample.project, all(sample.project)); val g = Glb.write(p, Scene.build(p.geo, images = images(p)), AwtCodec); val j = glbJson(g)
        val names = j["nodes"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content }
        assertTrue(names.any { it == "Cột C01 · BC · Cao 3,00 m" }); assertTrue(names.any { it.startsWith("Mặt M01 · 10,11 m²") }); assertEquals(1, j["images"]!!.jsonArray.size)
        val pt = j["nodes"]!!.jsonArray.map { it.jsonObject }.first { it["name"]!!.jsonPrimitive.content == "Điểm C" }; val acc = j["accessors"]!!.jsonArray[j["meshes"]!!.jsonArray[pt["mesh"]!!.jsonPrimitive.int].jsonObject["primitives"]!!.jsonArray[0].jsonObject["attributes"]!!.jsonObject["POSITION"]!!.jsonPrimitive.int].jsonObject
        val mid = (0..2).map { (acc["min"]!!.jsonArray[it].jsonPrimitive.double + acc["max"]!!.jsonArray[it].jsonPrimitive.double) / 2 }
        listOf(6.0, 3.0, 0.0).zip(mid).forEach { (a, b) -> assertEquals(a, b, 1e-5) }
        assertEquals("tổng độ dài khai báo", g.size, ByteBuffer.wrap(g).order(ByteOrder.LITTLE_ENDIAN).getInt(8))
    }

    @Test fun `khong chon anh thi tep xuat khong con anh nao`() {
        val p = ExportFilter.apply(sample.project, ExportSelection(texturedModel = true)); assertTrue(p.photos.isEmpty()); assertTrue(p.geo.faces.all { it.textures.isEmpty() })
        val glb = Glb.write(p, Scene.build(p.geo, images = images(p)), AwtCodec); assertNull(glbJson(glb)["images"]); assertFalse(hasJpeg(glb))
        val pdf = ReportBuilder(p, ReportKind.FIELD, AwtCodec, emptyMap()) { fail("không được đọc ảnh"); null }.build()
        assertTrue(pdf.pages.all { pg -> flat(pg.ops).filterIsInstance<Op.Image>().none { it.jpeg != null } }); assertTrue(String(Csv.edges(p)).lines().none { "P01" in it })
        // Ảnh chưa duyệt chia sẻ thì chọn cũng không lọt.
        val q = sample.project.copy(photos = sample.project.photos.map { it.copy(shareApproved = false) }); assertTrue(ExportFilter.apply(q, all(q)).photos.isEmpty())
    }
    private fun hasJpeg(b: ByteArray) = (0 until b.size - 2).any { b[it] == 0xFF.toByte() && b[it + 1] == 0xD8.toByte() && b[it + 2] == 0xFF.toByte() }

    @Test fun `vung che co mat tren anh, PDF va be mat GLB`() {
        val s = sample.project; val wall = s.geo.faces[0]; val ph = s.photo(wall.textures[0].photoId)!!
        // Che trọn ảnh nguồn của bề mặt.
        val p = ExportFilter.apply(s.copy(photos = s.photos.map { if (it.id == ph.id) it.copy(masks = listOf(Mask(0.0, 0.0, 1.0, 1.0))) else it }), all(s))
        val im = images(p).getValue(wall.id).raster.px.toSet(); assertTrue(im.all { c -> c == TextureBaker.NEUTRAL || listOf(16, 8, 0).all { kotlin.math.abs(((c shr it) and 255) - ((Privacy.COVER shr it) and 255)) < 6 } })
        val r = AwtCodec.decode(prepared(p, ph.id)!!.jpeg); assertTrue(r.px.all { kotlin.math.abs((it and 255) - 50) < 6 })
    }

    @Test fun `loc theo khu vuc va bo so lieu can kiem tra`() {
        val s = sample.project; val room = s.geo.zones.last().id
        val p = ExportFilter.apply(s, ExportSelection(zones = setOf(room))); assertTrue(p.geo.edges.all { it.zoneId == room }); assertEquals(listOf("M02"), p.geo.faces.map { it.code })
        assertTrue(s.geo.edges.any { s.geo.edgeStatus(it).needsCheck }); val q = ExportFilter.apply(s, ExportSelection(includeCheck = false)); assertTrue(q.geo.edges.none { q.geo.edgeStatus(it).needsCheck }); assertTrue(q.history.isEmpty() && q.finals.isEmpty())
    }

    @Test fun `ma va so lieu trung nhau giua cac dinh dang`() {
        val p = ExportFilter.apply(sample.project, all(sample.project)); val csv = String(Csv.edges(p)); val names = glbJson(Glb.write(p, Scene.build(p.geo), AwtCodec))["nodes"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content }; val pdf = report(p, ReportKind.FIELD).pages.flatMap { texts(it.ops) }
        for (e in p.geo.edges) { val c = p.geo.code(e); val v = Fmt.length(p.geo.value(e)!!, precise = p.geo.precise(e)); assertTrue(csv.lines().any { it.startsWith("$c;") }); assertTrue("$c $v", names.any { "$c ·" in it && it.endsWith(v) }); assertTrue(pdf.any { it == c }) }
    }

    // ---------- Lưu trữ ----------
    private class TinkCipher(h: KeysetHandle) : BlobCipher { val a = h.getPrimitive(RegistryConfiguration.get(), Aead::class.java); override fun seal(plain: ByteArray, context: String) = a.encrypt(plain, context.toByteArray()); override fun open(sealed: ByteArray, context: String) = a.decrypt(sealed, context.toByteArray()) }
    private fun store(f: (ProjectStore, File) -> Unit) { AeadConfig.register(); val d = Files.createTempDirectory("vtp").toFile(); try { f(ProjectStore(d, TinkCipher(KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM")))), d) } finally { d.deleteRecursively() } }

    @Test fun `luu mo lai nguyen ven va khong lo chu tren dia`() = store { s, d ->
        val p = sample.project; s.save(p); val q = s.load(p.id).project!!; assertEquals(p, q); assertEquals(p.geo.metrics(p.geo.edges[0]), q.geo.metrics(q.geo.edges[0]))
        p.photos.forEach { s.savePhoto(p.id, it.id, sample.photos.getValue(it.id), byteArrayOf(1, 2, 3)) }; assertArrayEquals(sample.photos.getValue(p.photos[0].id), s.loadPhoto(p.id, p.photos[0].id))
        // Mở lại rồi chiếu: nhãn phải trùng vị trí trước khi lưu.
        assertEquals(PhotoDims.place(p, p.photos[0]).map { it.d1 to it.d2 }, PhotoDims.place(q, q.photos[0]).map { it.d1 to it.d2 })
        d.walk().filter { it.isFile }.forEach { f -> val raw = String(f.readBytes(), Charsets.ISO_8859_1); for (w in listOf("Nhà mẫu", "\"geo\":{", "JFIF\u0000\u0001", "\"points\":[")) assertFalse("${f.name} lộ $w", String(w.toByteArray(), Charsets.ISO_8859_1) in raw) }
    }

    @Test fun `tep hong hoac bi trao thi khong mo, tu lui ve ban truoc`() = store { s, d ->
        val p = sample.project; s.save(p.copy(name = "Bản 1")); s.save(p.copy(name = "Bản 2")); val f = File(d, "${p.id}/project.bin"); f.writeBytes(f.readBytes().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() })
        val r = s.load(p.id); assertTrue(r.recovered); assertEquals("Bản 1", r.project!!.name)
        s.save(p.copy(id = "khac")); File(d, "khac/project.bin").copyTo(File(d, "${p.id}/project.bin"), true); File(d, "${p.id}/project.bin.bak").delete(); assertNull(s.load(p.id).project); assertNotNull(s.load(p.id).error)
        s.savePhoto(p.id, "a", byteArrayOf(1), byteArrayOf(1)); File(d, "${p.id}/photo-a.bin").copyTo(File(d, "${p.id}/photo-b.bin")); assertNull(s.loadPhoto(p.id, "b"))
    }

    @Test fun `ban sao, xoa va don anh mo coi`() = store { s, d ->
        val p = sample.project; p.photos.forEach { s.savePhoto(p.id, it.id, sample.photos.getValue(it.id), byteArrayOf(9)) }; s.save(p); val c = s.duplicate(p, "sao", "Bản sao", 5); assertEquals(2, s.list().size); assertArrayEquals(sample.photos.getValue(p.photos[1].id), s.loadPhoto("sao", c.photos[1].id))
        s.savePhoto(p.id, "mocoi", byteArrayOf(1), byteArrayOf(1)); s.sweep(p); assertNull(s.loadPhoto(p.id, "mocoi")); assertNotNull(s.loadPhoto(p.id, p.photos[0].id))
        s.delete(p.id); assertEquals(listOf("sao"), s.list().map { it.id }); assertFalse(File(d, p.id).exists())
        for (bad in listOf("../x", "a/b", "")) try { s.load(bad); fail(bad) } catch (_: IllegalArgumentException) {}
    }

    @Test fun `ghi loi giua chung khong lam mat ban cu`() {
        val d = Files.createTempDirectory("vtp").toFile(); var broken = false
        val s = ProjectStore(d, object : BlobCipher { override fun seal(plain: ByteArray, context: String): ByteArray { if (broken) throw java.io.IOException("hết chỗ"); return plain }; override fun open(sealed: ByteArray, context: String) = sealed })
        s.save(sample.project); broken = true; try { s.save(sample.project.copy(name = "x")); fail() } catch (e: StoreException) { assertTrue("bộ nhớ" in e.message!!) }; assertEquals(sample.project.name, s.load("mau").project!!.name); assertTrue(d.walk().none { it.name.endsWith(".tmp") }); d.deleteRecursively()
    }
}
