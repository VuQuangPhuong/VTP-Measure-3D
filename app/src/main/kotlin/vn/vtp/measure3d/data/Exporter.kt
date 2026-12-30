package vn.vtp.measure3d.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import vn.vtp.measure3d.core.draw.Drawing
import vn.vtp.measure3d.core.draw.ModelRenderer
import vn.vtp.measure3d.core.draw.Scene
import vn.vtp.measure3d.core.draw.ViewOptions
import vn.vtp.measure3d.core.export.Csv
import vn.vtp.measure3d.core.export.ExportFilter
import vn.vtp.measure3d.core.export.ExportSelection
import vn.vtp.measure3d.core.export.Glb
import vn.vtp.measure3d.core.export.PreparedPhoto
import vn.vtp.measure3d.core.export.ReportBuilder
import vn.vtp.measure3d.core.export.ReportKind
import vn.vtp.measure3d.core.export.SharedDrawings
import vn.vtp.measure3d.core.model.Photo
import vn.vtp.measure3d.core.model.Project
import vn.vtp.measure3d.core.photo.PhotoDims
import vn.vtp.measure3d.core.photo.Privacy
import vn.vtp.measure3d.core.photo.TextureBaker
import java.io.File
import java.text.Normalizer

enum class ExportFormat(val label: String, val hint: String, val ext: String, val mime: String) {
    PDF_FIELD("PDF hiện trường kèm kích thước", "Ảnh có số đo cạnh hình chiếu, sơ đồ vị trí chụp", "pdf", "application/pdf"),
    PDF_SUMMARY("PDF tổng hợp", "Phối cảnh, mặt bằng, mặt đứng, bảng kích thước", "pdf", "application/pdf"),
    CSV_EDGES("CSV đoạn đo", "Mở bằng Excel", "csv", "text/csv"),
    CSV_POINTS("CSV tọa độ điểm", "Mở bằng Excel", "csv", "text/csv"),
    CSV_FACES("CSV diện tích mặt", "Mở bằng Excel", "csv", "text/csv"),
    GLB("GLB mô hình 3D", "Xoay xem trong trình xem 3D, không cần mạng", "glb", "model/gltf-binary"),
    PNG_MODEL("PNG mô hình nền sạch", "Một ảnh phối cảnh", "png", "image/png"),
}

enum class PhotoVariant(val label: String) { ORIGINAL("Ảnh gốc"), DIMENSIONED("Ảnh có kích thước"), COMPARE("Ghép so sánh với mô hình") }

/** Chuẩn bị tệp xuất. Chỉ nhận dự án đã qua bộ lọc phạm vi và ảnh đã che vùng riêng tư. */
class Exporter(private val context: Context, private val renderer: CanvasRenderer, private val loadPhoto: (String, String) -> ByteArray?) {
    fun prepared(p: Project, ph: Photo, maxSide: Int = 2400): PreparedPhoto? {
        val raw = loadPhoto(p.id, ph.id) ?: return null
        val r = Privacy.apply(AndroidCodec.decode(raw, maxSide), ph.masks)
        return PreparedPhoto(AndroidCodec.jpeg(r, 88), r.w, r.h)
    }

    fun faceImages(p: Project, scene: Scene, maxSide: Int = 1024) = TextureBaker.bakeAll(p, scene, { id -> p.photo(id)?.let { ph -> loadPhoto(p.id, id)?.let { Privacy.apply(AndroidCodec.decode(it, 2000), ph.masks) } } }, maxSide)

    private fun report(p: Project, kind: ReportKind): ReportBuilder {
        val cache = HashMap<String, PreparedPhoto?>()
        return ReportBuilder(p, kind, AndroidCodec, faceImages(p, Scene.build(p.geo))) { id -> cache.getOrPut(id) { p.photo(id)?.let { prepared(p, it, 1800) } } }
    }

    fun pages(source: Project, sel: ExportSelection, kind: ReportKind): List<Drawing> = report(ExportFilter.apply(source, sel), kind).build().pages.map { Drawing(it.w, it.h, it.ops) }

    fun export(source: Project, sel: ExportSelection, f: ExportFormat): ByteArray {
        val p = ExportFilter.apply(source, sel)
        return when (f) {
            ExportFormat.PDF_FIELD -> report(p, ReportKind.FIELD).build().write()
            ExportFormat.PDF_SUMMARY -> report(p, ReportKind.SUMMARY).build().write()
            ExportFormat.CSV_EDGES -> Csv.edges(p)
            ExportFormat.CSV_POINTS -> Csv.points(p)
            ExportFormat.CSV_FACES -> Csv.faces(p)
            ExportFormat.GLB -> Scene.build(p.geo).let { Glb.write(p, Scene.build(p.geo, images = faceImages(p, it)), AndroidCodec) }
            ExportFormat.PNG_MODEL -> {
                val s = Scene.build(p.geo, p.unit).let { Scene.build(p.geo, p.unit, images = faceImages(p, it)) }
                png(ModelRenderer.render(s, ModelRenderer.perspective(s, 2000, 1400), ViewOptions(scale = 2.4, markers = false, background = -1)).drawing)
            }
        }
    }

    fun photo(source: Project, sel: ExportSelection, id: String, v: PhotoVariant, mode: PhotoDims.Mode): ByteArray? {
        val p = ExportFilter.apply(source, sel); val ph = p.photo(id) ?: return null; val im = prepared(p, ph) ?: return null
        return when (v) {
            PhotoVariant.ORIGINAL -> im.jpeg
            PhotoVariant.DIMENSIONED -> jpeg(SharedDrawings.photoWithDims(p, ph, im, mode))
            PhotoVariant.COMPARE -> SharedDrawings.compare(p, Scene.build(p.geo, p.unit), ph, im, mode)?.let(::jpeg)
        }
    }

    private fun png(d: Drawing) = renderer.bitmap(d).toRaster().let(AndroidCodec::png)
    private fun jpeg(d: Drawing) = renderer.bitmap(d).toRaster().let { AndroidCodec.jpeg(it, 90) }

    // ---------- Chia sẻ ----------
    private val dir get() = File(context.cacheDir, "chia-se")

    /** Ghi tệp tạm trong bộ nhớ đệm riêng và cấp quyền đọc cho đúng tệp này. */
    fun share(name: String, mime: String, bytes: ByteArray): Intent {
        purge(); dir.mkdirs()
        val f = File(File(dir, java.util.UUID.randomUUID().toString()).also { it.mkdirs() }, name); f.writeBytes(bytes)
        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".chia-se", f)
        return Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", uri) }
    }

    /** Xóa tệp chia sẻ cũ hơn một giờ; ứng dụng nhận thường đã đọc xong từ lâu. */
    fun purge(olderThanMs: Long = 3_600_000) { val t = System.currentTimeMillis() - olderThanMs; dir.listFiles().orEmpty().forEach { if (it.lastModified() <= t) it.deleteRecursively() } }

    companion object {
        fun fileName(p: Project, part: String, ext: String): String {
            val ascii = Normalizer.normalize(p.name.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').take(40).ifEmpty { "du-an" }
            return "$ascii-$part.$ext"
        }
    }
}
