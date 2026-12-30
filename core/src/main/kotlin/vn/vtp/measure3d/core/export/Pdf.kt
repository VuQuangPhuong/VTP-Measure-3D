package vn.vtp.measure3d.core.export

import vn.vtp.measure3d.core.draw.Drawing
import vn.vtp.measure3d.core.draw.Font
import vn.vtp.measure3d.core.draw.ImageCodec
import vn.vtp.measure3d.core.draw.Op
import vn.vtp.measure3d.core.geom.Vec2
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Deflater

/**
 * Bộ ghi PDF gọn: nhúng phông tiếng Việt (chữ chọn và tìm được), ảnh JPEG, độ trong suốt, dấu trang và liên kết nội bộ.
 * Không ghi tác giả, thiết bị hay vị trí vào siêu dữ liệu.
 */
class Pdf(private val codec: ImageCodec, private val title: String) {
    data class Link(val x: Double, val y: Double, val w: Double, val h: Double, val page: Int)
    class Page(val w: Double, val h: Double) { val ops = ArrayList<Op>(); val links = ArrayList<Link>(); var bookmark: String? = null }

    val pages = ArrayList<Page>()
    fun page(w: Double = A4W, h: Double = A4H, bookmark: String? = null) = Page(w, h).also { it.bookmark = bookmark; pages += it }

    private val out = ByteArrayOutputStream(); private val offsets = ArrayList<Int>()
    private fun reserve(): Int { offsets += 0; return offsets.size }
    private fun put(id: Int, body: ByteArray) { offsets[id - 1] = out.size(); out.write("$id 0 obj\n".toByteArray()); out.write(body); out.write("\nendobj\n".toByteArray()) }
    private fun put(id: Int, s: String) = put(id, s.toByteArray(Charsets.ISO_8859_1))
    private fun stream(id: Int, dict: String, data: ByteArray, deflate: Boolean = true) {
        val d = if (deflate) deflate(data) else data
        val b = ByteArrayOutputStream(); b.write("<< $dict ${if (deflate) "/Filter /FlateDecode " else ""}/Length ${d.size} >>\nstream\n".toByteArray()); b.write(d); b.write("\nendstream".toByteArray()); put(id, b.toByteArray())
    }
    private fun deflate(d: ByteArray): ByteArray { val z = Deflater(9); z.setInput(d); z.finish(); val b = ByteArrayOutputStream(); val buf = ByteArray(16384); while (!z.finished()) b.write(buf, 0, z.deflate(buf)); z.end(); return b.toByteArray() }
    private fun n(v: Double) = String.format(Locale.ROOT, "%.3f", v).trimEnd('0').trimEnd('.').let { if (it == "-0" || it.isEmpty()) "0" else it }
    private fun hex(s: String) = "FEFF" + s.map { "%04X".format(it.code) }.joinToString("")

    fun write(): ByteArray {
        out.write("%PDF-1.7\n%âãÏÓ\n".toByteArray(Charsets.ISO_8859_1))
        val catalog = reserve(); val tree = reserve(); val info = reserve()
        val used = mapOf(false to sortedMapOf<Int, Char>(), true to sortedMapOf())
        val fontIds = mapOf(false to reserve(), true to reserve())
        val alphas = LinkedHashMap<Int, Int>(); val images = LinkedHashMap<Any, Int>()
        val pageIds = pages.map { reserve() }
        for ((i, p) in pages.withIndex()) {
            val sb = StringBuilder(); val imgs = LinkedHashMap<String, Int>()
            fun col(c: Int, op: String) = "${n(((c shr 16) and 255) / 255.0)} ${n(((c shr 8) and 255) / 255.0)} ${n((c and 255) / 255.0)} $op\n"
            fun alphaId(a: Int) = alphas.getOrPut(a) { reserve() }
            fun alpha(c: Int) { val a = c ushr 24; val id = alphaId(a); check(id > 0); sb.append("/A$a gs\n") }
            fun y(v: Double) = n(p.h - v)
            fun path(r: List<Vec2>, close: Boolean) { r.forEachIndexed { k, q -> sb.append("${n(q.x)} ${y(q.y)} ${if (k == 0) "m" else "l"}\n") }; if (close) sb.append("h\n") }
            fun circle(c: Vec2, r: Double) {
                val k = r * 0.5523
                sb.append("${n(c.x + r)} ${y(c.y)} m\n")
                for ((a, b, e) in listOf(
                    Triple(Vec2(r, k), Vec2(k, r), Vec2(0.0, r)), Triple(Vec2(-k, r), Vec2(-r, k), Vec2(-r, 0.0)),
                    Triple(Vec2(-r, -k), Vec2(-k, -r), Vec2(0.0, -r)), Triple(Vec2(k, -r), Vec2(r, -k), Vec2(r, 0.0)),
                )) sb.append("${n(c.x + a.x)} ${y(c.y + a.y)} ${n(c.x + b.x)} ${y(c.y + b.y)} ${n(c.x + e.x)} ${y(c.y + e.y)} c\n")
                sb.append("h\n")
            }
            fun draw(ops: List<Op>) {
                for (o in ops) when (o) {
                    is Op.Line -> { alpha(o.color); sb.append(col(o.color, "RG")).append("${n(o.width)} w 1 J ${if (o.dash > 0) "[${n(o.dash)} ${n(o.dash)}] 0 d" else "[] 0 d"}\n${n(o.a.x)} ${y(o.a.y)} m ${n(o.b.x)} ${y(o.b.y)} l S\n") }
                    is Op.Shape -> {
                        o.fill?.let { alpha(it); sb.append(col(it, "rg")); o.rings.forEach { r -> path(r, true) }; sb.append("f*\n") }
                        o.stroke?.let { alpha(it); sb.append(col(it, "RG")).append("${n(o.width)} w 1 j [] 0 d\n"); o.rings.forEach { r -> path(r, o.closed) }; sb.append("S\n") }
                    }
                    is Op.Dot -> {
                        o.fill?.let { alpha(it); sb.append(col(it, "rg")); circle(o.c, o.r); sb.append("f\n") }
                        o.stroke?.let { alpha(it); sb.append(col(it, "RG")).append("${n(o.width)} w [] 0 d\n"); circle(o.c, o.r); sb.append("S\n") }
                    }
                    is Op.Text -> {
                        val f = Font.of(o.bold); val g = o.text.map { c -> f.glyph(c).also { used.getValue(o.bold).putIfAbsent(it, c) } }
                        alpha(o.color); sb.append(col(o.color, "rg"))
                        val x = o.at.x - f.width(o.text, o.size) * o.align; val yy = p.h - o.at.y - f.capHeight * o.size / 2000
                        sb.append("BT /F${if (o.bold) 2 else 1} ${n(o.size)} Tf ${n(x)} ${n(yy)} Td <${g.joinToString("") { "%04X".format(it) }}> Tj ET\n")
                    }
                    is Op.Image -> {
                        val key: Any = o.jpeg ?: o.raster ?: continue
                        val id = images.getOrPut(key) {
                            val r = reserve(); val jpg = o.jpeg ?: codec.jpeg(o.raster!!, 90)
                            val (w, h, comps) = jpegInfo(jpg)
                            stream(r, "/Type /XObject /Subtype /Image /Width $w /Height $h /ColorSpace /${if (comps == 1) "DeviceGray" else "DeviceRGB"} /BitsPerComponent 8 /Filter /DCTDecode", jpg, false); r
                        }
                        imgs["I$id"] = id; check(alphaId(255) > 0)
                        sb.append("q /A255 gs ${n(o.w)} 0 0 ${n(o.h)} ${n(o.x)} ${n(p.h - o.y - o.h)} cm /I$id Do Q\n")
                    }
                    is Op.Clip -> { sb.append("q ${n(o.x)} ${n(p.h - o.y - o.h)} ${n(o.w)} ${n(o.h)} re W n\n"); draw(o.ops); sb.append("Q\n") }
                }
            }
            draw(p.ops)
            val content = reserve(); stream(content, "", sb.toString().toByteArray(Charsets.ISO_8859_1))
            val annots = p.links.filter { it.page in pages.indices }.map { l ->
                reserve().also { put(it, "<< /Type /Annot /Subtype /Link /Border [0 0 0] /Rect [${n(l.x)} ${n(p.h - l.y - l.h)} ${n(l.x + l.w)} ${n(p.h - l.y)}] /Dest [${pageIds[l.page]} 0 R /Fit] >>") }
            }
            put(pageIds[i], "<< /Type /Page /Parent $tree 0 R /MediaBox [0 0 ${n(p.w)} ${n(p.h)}] /Contents $content 0 R /Resources << /Font << /F1 ${fontIds[false]} 0 R /F2 ${fontIds[true]} 0 R >> " +
                "/XObject << ${imgs.entries.joinToString(" ") { "/${it.key} ${it.value} 0 R" }} >> /ExtGState << ${alphas.entries.joinToString(" ") { "/A${it.key} ${it.value} 0 R" }} >> >>" +
                (if (annots.isEmpty()) "" else " /Annots [${annots.joinToString(" ") { "$it 0 R" }}]") + " >>")
        }
        for ((a, id) in alphas) n(a / 255.0).let { put(id, "<< /Type /ExtGState /ca $it /CA $it >>") }
        for (b in listOf(false, true)) font(fontIds.getValue(b), Font.of(b), used.getValue(b))
        val marks = pages.withIndex().filter { it.value.bookmark != null }
        var outline = ""
        if (marks.isNotEmpty()) {
            val root = reserve(); val ids = marks.map { reserve() }
            marks.forEachIndexed { k, m -> put(ids[k], "<< /Title <${hex(m.value.bookmark!!)}> /Parent $root 0 R /Dest [${pageIds[m.index]} 0 R /Fit]" + (if (k > 0) " /Prev ${ids[k - 1]} 0 R" else "") + (if (k < ids.lastIndex) " /Next ${ids[k + 1]} 0 R" else "") + " >>") }
            put(root, "<< /Type /Outlines /First ${ids.first()} 0 R /Last ${ids.last()} 0 R /Count ${ids.size} >>"); outline = " /Outlines $root 0 R /PageMode /UseOutlines"
        }
        put(tree, "<< /Type /Pages /Count ${pages.size} /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] >>")
        put(catalog, "<< /Type /Catalog /Pages $tree 0 R /Lang (vi-VN)$outline >>")
        put(info, "<< /Title <${hex(title)}> /Producer (VTP Measure 3D) >>")
        val xref = out.size()
        out.write("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n".toByteArray()); offsets.forEach { out.write("%010d 00000 n \n".format(it).toByteArray()) }
        out.write("trailer\n<< /Size ${offsets.size + 1} /Root $catalog 0 R /Info $info 0 R >>\nstartxref\n$xref\n%%EOF\n".toByteArray())
        return out.toByteArray()
    }

    private fun font(id: Int, f: Font, used: Map<Int, Char>) {
        val file = reserve(); val desc = reserve(); val cid = reserve(); val uni = reserve()
        stream(file, "/Length1 ${f.bytes.size}", f.bytes)
        put(desc, "<< /Type /FontDescriptor /FontName /${f.psName} /Flags 32 /FontBBox [${f.bbox.joinToString(" ")}] /ItalicAngle 0 /Ascent ${f.ascent} /Descent ${f.descent} /CapHeight ${f.capHeight} /StemV ${if (f.bold) 140 else 85} /FontFile2 $file 0 R >>")
        put(cid, "<< /Type /Font /Subtype /CIDFontType2 /BaseFont /${f.psName} /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> /FontDescriptor $desc 0 R /CIDToGIDMap /Identity /DW 0 /W [${used.keys.joinToString(" ") { "$it [${f.advance(it)}]" }}] >>")
        val map = used.entries.chunked(100).joinToString("\n") { c -> "${c.size} beginbfchar\n" + c.joinToString("\n") { "<%04X> <%04X>".format(it.key, it.value.code) } + "\nendbfchar" }
        stream(uni, "", ("/CIDInit /ProcSet findresource begin 12 dict begin begincmap /CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def /CMapName /Adobe-Identity-UCS def /CMapType 2 def\n" +
            "1 begincodespacerange <0000> <FFFF> endcodespacerange\n$map\nendcmap CMapName currentdict /CMap defineresource pop end end").toByteArray())
        put(id, "<< /Type /Font /Subtype /Type0 /BaseFont /${f.psName} /Encoding /Identity-H /DescendantFonts [$cid 0 R] /ToUnicode $uni 0 R >>")
    }

    companion object {
        const val A4W = 595.28; const val A4H = 841.89

        fun jpegInfo(b: ByteArray): Triple<Int, Int, Int> {
            var i = 2
            fun u(o: Int) = b[o].toInt() and 255
            while (i + 9 < b.size) {
                if (u(i) != 0xFF) { i++; continue }
                val m = u(i + 1)
                if (m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC) return Triple((u(i + 7) shl 8) or u(i + 8), (u(i + 5) shl 8) or u(i + 6), u(i + 9))
                i += if (m == 0xFF) 1 else if (m in 0xD0..0xD9 || m == 1) 2 else 2 + ((u(i + 2) shl 8) or u(i + 3))
            }
            throw IllegalArgumentException("Không phải tệp JPEG hợp lệ")
        }

        fun single(codec: ImageCodec, title: String, d: Drawing): ByteArray = Pdf(codec, title).apply { page(d.w, d.h).ops += d.ops }.write()
    }
}
