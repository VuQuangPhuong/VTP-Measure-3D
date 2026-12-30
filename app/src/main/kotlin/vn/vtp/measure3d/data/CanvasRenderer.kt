package vn.vtp.measure3d.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import vn.vtp.measure3d.core.draw.Drawing
import vn.vtp.measure3d.core.draw.Font
import vn.vtp.measure3d.core.draw.Op
import vn.vtp.measure3d.core.geom.Vec2
import java.io.File

/** Vẽ bản vẽ của lõi lên Canvas Android. Dùng đúng phông nhúng trong PDF để nhãn giống nhau ở mọi nơi. */
class CanvasRenderer(cacheDir: File) {
    private val faces = listOf(false, true).associateWith { b ->
        val f = File(cacheDir, if (b) "phong-dam.ttf" else "phong.ttf")
        try { f.writeBytes(Font.of(b).bytes); Typeface.createFromFile(f) } catch (_: Exception) { if (b) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val decoded = object : LruCache<ByteArray, Bitmap>(3) {}

    fun bitmap(d: Drawing, k: Double = 1.0): Bitmap {
        val b = Bitmap.createBitmap((d.w * k).toInt().coerceAtLeast(1), (d.h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(-1); c.scale(k.toFloat(), k.toFloat()); draw(c, d.ops); return b
    }

    private fun path(r: List<Vec2>, close: Boolean, into: Path) { r.forEachIndexed { i, p -> if (i == 0) into.moveTo(p.x.toFloat(), p.y.toFloat()) else into.lineTo(p.x.toFloat(), p.y.toFloat()) }; if (close) into.close() }

    @Synchronized fun draw(c: Canvas, ops: List<Op>) {
        val p = paint
        for (o in ops) {
            p.pathEffect = null; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            when (o) {
                is Op.Line -> { p.style = Paint.Style.STROKE; p.color = o.color; p.strokeWidth = o.width.toFloat(); if (o.dash > 0) p.pathEffect = DashPathEffect(floatArrayOf(o.dash.toFloat(), o.dash.toFloat()), 0f); c.drawLine(o.a.x.toFloat(), o.a.y.toFloat(), o.b.x.toFloat(), o.b.y.toFloat(), p) }
                is Op.Shape -> {
                    o.fill?.let { f -> p.style = Paint.Style.FILL; p.color = f; c.drawPath(Path().apply { fillType = Path.FillType.EVEN_ODD; o.rings.forEach { path(it, true, this) } }, p) }
                    o.stroke?.let { f -> p.style = Paint.Style.STROKE; p.color = f; p.strokeWidth = o.width.toFloat(); c.drawPath(Path().apply { o.rings.forEach { path(it, o.closed, this) } }, p) }
                }
                is Op.Dot -> {
                    o.fill?.let { p.style = Paint.Style.FILL; p.color = it; c.drawCircle(o.c.x.toFloat(), o.c.y.toFloat(), o.r.toFloat(), p) }
                    o.stroke?.let { p.style = Paint.Style.STROKE; p.color = it; p.strokeWidth = o.width.toFloat(); c.drawCircle(o.c.x.toFloat(), o.c.y.toFloat(), o.r.toFloat(), p) }
                }
                is Op.Text -> {
                    p.style = Paint.Style.FILL; p.color = o.color; p.typeface = faces.getValue(o.bold); p.textSize = o.size.toFloat()
                    val f = Font.of(o.bold); c.drawText(o.text, (o.at.x - f.width(o.text, o.size) * o.align).toFloat(), (o.at.y + f.capHeight * o.size / 2000).toFloat(), p)
                }
                is Op.Image -> {
                    val b = o.jpeg?.let { j -> decoded.get(j) ?: AndroidCodec.bitmap(j, 2600).also { decoded.put(j, it) } } ?: o.raster!!.toBitmap()
                    p.color = -1; c.drawBitmap(b, null, RectF(o.x.toFloat(), o.y.toFloat(), (o.x + o.w).toFloat(), (o.y + o.h).toFloat()), p)
                }
                is Op.Clip -> { c.save(); c.clipRect(o.x.toFloat(), o.y.toFloat(), (o.x + o.w).toFloat(), (o.y + o.h).toFloat()); draw(c, o.ops); c.restore() }
            }
        }
    }
}
