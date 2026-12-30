package vn.vtp.measure3d.core

import vn.vtp.measure3d.core.draw.*
import vn.vtp.measure3d.core.geom.Vec2
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

object AwtCodec : ImageCodec {
    fun image(r: Raster) = BufferedImage(r.w, r.h, BufferedImage.TYPE_INT_RGB).also { it.setRGB(0, 0, r.w, r.h, r.px, 0, r.w) }
    override fun decode(bytes: ByteArray, maxSide: Int): Raster { val i = ImageIO.read(ByteArrayInputStream(bytes)); return Raster(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)).scaledTo(maxSide) }
    override fun jpeg(r: Raster, quality: Int): ByteArray {
        val w = ImageIO.getImageWritersByFormatName("jpg").next(); val o = ByteArrayOutputStream()
        ImageIO.createImageOutputStream(o).use { w.output = it; w.write(null, IIOImage(image(r), null, null), w.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = quality / 100f }) }
        return o.toByteArray()
    }
    override fun png(r: Raster) = ByteArrayOutputStream().also { ImageIO.write(image(r), "png", it) }.toByteArray()
}

/** Vẽ [Drawing] bằng Java2D để xem thử kết quả trên máy tính. */
object AwtRenderer {
    private val fonts = listOf(false, true).associateWith { java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, ByteArrayInputStream(Font.of(it).bytes)) }
    fun render(d: Drawing, k: Double = 1.0): BufferedImage {
        val im = BufferedImage((d.w * k).toInt(), (d.h * k).toInt(), BufferedImage.TYPE_INT_RGB); val g = im.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, im.width, im.height); g.scale(k, k)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        draw(g, d.ops); return im
    }
    fun save(d: Drawing, f: File, k: Double = 1.0) { f.parentFile.mkdirs(); ImageIO.write(render(d, k), "png", f) }
    private fun path(r: List<Vec2>, close: Boolean) = Path2D.Double().apply { r.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; if (close) closePath() }
    private fun draw(g: Graphics2D, ops: List<Op>) {
        g.composite = AlphaComposite.SrcOver
        for (o in ops) when (o) {
            is Op.Line -> { g.color = Color(o.color, true); g.stroke = if (o.dash > 0) BasicStroke(o.width.toFloat(), 1, 1, 10f, floatArrayOf(o.dash.toFloat(), o.dash.toFloat()), 0f) else BasicStroke(o.width.toFloat(), 1, 1); g.draw(Line2D.Double(o.a.x, o.a.y, o.b.x, o.b.y)) }
            is Op.Shape -> { o.fill?.let { c -> g.color = Color(c, true); val p = Path2D.Double(Path2D.WIND_EVEN_ODD); o.rings.forEach { p.append(path(it, true), false) }; g.fill(p) }; o.stroke?.let { c -> g.color = Color(c, true); g.stroke = BasicStroke(o.width.toFloat(), 1, 1); o.rings.forEach { g.draw(path(it, o.closed)) } } }
            is Op.Dot -> { val e = Ellipse2D.Double(o.c.x - o.r, o.c.y - o.r, 2 * o.r, 2 * o.r); o.fill?.let { g.color = Color(it, true); g.fill(e) }; o.stroke?.let { g.color = Color(it, true); g.stroke = BasicStroke(o.width.toFloat()); g.draw(e) } }
            is Op.Text -> { g.color = Color(o.color, true); g.font = fonts.getValue(o.bold).deriveFont(o.size.toFloat()); g.drawString(o.text, (o.at.x - Font.of(o.bold).width(o.text, o.size) * o.align).toFloat(), (o.at.y + Font.of(o.bold).capHeight * o.size / 2000).toFloat()) }
            is Op.Image -> { val im = o.jpeg?.let { ImageIO.read(ByteArrayInputStream(it)) } ?: AwtCodec.image(o.raster!!); g.drawImage(im, java.awt.geom.AffineTransform(o.w / im.width, 0.0, 0.0, o.h / im.height, o.x, o.y), null) }
            is Op.Clip -> { val old = g.clip; g.clip(java.awt.geom.Rectangle2D.Double(o.x, o.y, o.w, o.h)); draw(g, o.ops); g.clip = old }
        }
    }
}
