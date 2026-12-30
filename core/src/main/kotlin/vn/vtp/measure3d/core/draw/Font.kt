package vn.vtp.measure3d.core.draw

import java.io.DataInputStream

/** Đọc phần cần thiết của phông TrueType: bề rộng ký tự, bảng mã và thông số nhúng PDF. */
class Font(val bytes: ByteArray, val psName: String, val bold: Boolean) {
    private val tables = HashMap<String, Int>()
    private fun u16(o: Int) = ((bytes[o].toInt() and 255) shl 8) or (bytes[o + 1].toInt() and 255)
    private fun s16(o: Int) = u16(o).toShort().toInt()
    private fun u32(o: Int) = (u16(o) shl 16) or u16(o + 2)
    val glyphCount: Int
    private val advances: IntArray
    private val cmap = HashMap<Int, Int>()
    private val upm: Int
    val bbox: List<Int>; val ascent: Int; val descent: Int; val capHeight: Int

    init {
        for (i in 0 until u16(4)) { val o = 12 + 16 * i; tables[String(bytes, o, 4, Charsets.US_ASCII)] = u32(o + 8) }
        val head = tables.getValue("head"); upm = u16(head + 18)
        fun em(v: Int) = v * 1000 / upm
        bbox = (0..3).map { em(s16(head + 36 + 2 * it)) }
        val hhea = tables.getValue("hhea"); ascent = em(s16(hhea + 4)); descent = em(s16(hhea + 6))
        capHeight = tables["OS/2"]?.takeIf { u16(it) >= 2 }?.let { em(s16(it + 88)) } ?: 700
        glyphCount = u16(tables.getValue("maxp") + 4)
        val n = u16(hhea + 34); val hmtx = tables.getValue("hmtx")
        advances = IntArray(glyphCount) { em(u16(hmtx + 4 * minOf(it, n - 1))) }
        val cm = tables.getValue("cmap")
        for (i in 0 until u16(cm + 2)) {
            val st = cm + u32(cm + 4 + 8 * i + 4)
            if (u16(st) != 4) continue
            val seg = u16(st + 6) / 2
            for (s in 0 until seg) {
                val end = u16(st + 14 + 2 * s); val start = u16(st + 16 + 2 * seg + 2 * s); val delta = u16(st + 16 + 4 * seg + 2 * s)
                val ro = st + 16 + 6 * seg + 2 * s; val range = u16(ro)
                for (c in start..end) {
                    if (c == 0xFFFF) continue
                    val g = if (range == 0) (c + delta) and 0xFFFF else u16(ro + range + 2 * (c - start)).let { if (it == 0) 0 else (it + delta) and 0xFFFF }
                    if (g != 0) cmap[c] = g
                }
            }
            break
        }
    }

    fun has(c: Char) = c.code in cmap
    fun glyph(c: Char) = cmap[c.code] ?: cmap['?'.code] ?: 0
    fun advance(g: Int) = advances.getOrElse(g) { 0 }
    fun width(s: String, size: Double) = s.sumOf { advance(glyph(it)) } * size / 1000

    companion object {
        private fun load(n: String, ps: String, bold: Boolean) = Font(DataInputStream(Font::class.java.getResourceAsStream("/vtp-phong/$n")!!).use { it.readBytes() }, ps, bold)
        val regular by lazy { load("BeVietnamPro-Regular.ttf", "BeVietnamPro-Regular", false) }
        val bold by lazy { load("BeVietnamPro-Bold.ttf", "BeVietnamPro-Bold", true) }
        fun of(b: Boolean) = if (b) bold else regular

        /** Ngắt dòng theo từ; từ quá dài bị cắt theo ký tự. */
        fun wrap(text: String, size: Double, width: Double, bold: Boolean = false): List<String> {
            val f = of(bold); val out = ArrayList<String>()
            for (para in text.split('\n')) {
                var line = ""
                for (w0 in para.split(' ')) {
                    var w = w0
                    while (f.width(w, size) > width && w.length > 1) {
                        if (line.isNotEmpty()) { out += line; line = "" }
                        var k = w.length - 1
                        while (k > 1 && f.width(w.take(k), size) > width) k--
                        out += w.take(k); w = w.drop(k)
                    }
                    val t = if (line.isEmpty()) w else "$line $w"
                    if (f.width(t, size) <= width) line = t else { out += line; line = w }
                }
                out += line
            }
            return out
        }
    }
}
