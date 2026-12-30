package vn.vtp.measure3d.core.model

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

enum class LengthUnit(val label: String, val perMeter: Double) { MM("mm", 1000.0), CM("cm", 100.0), M("m", 1.0) }

/**
 * Hiển thị theo kiểu Việt Nam (dấu phẩy thập phân). Số đo AR không được ghi chi tiết hơn 1 cm
 * vì chưa có dữ liệu kiểm chứng cho mức mịn hơn; số nhập tay hoặc theo thước hiển thị tới mm.
 */
object Fmt {
    fun number(v: Double, digits: Int): String {
        val s = BigDecimal(v).setScale(digits, RoundingMode.HALF_UP).let { if (it.signum() == 0) it.abs() else it }.toPlainString()
        val neg = s.startsWith("-")
        val (i, f) = s.removePrefix("-").split('.').let { it[0] to it.getOrNull(1) }
        val grouped = i.reversed().chunked(3).joinToString(".").reversed()
        return (if (neg) "−" else "") + grouped + if (f != null) ",$f" else ""
    }

    fun length(m: Double, unit: LengthUnit = LengthUnit.M, precise: Boolean = false): String = when (unit) {
        LengthUnit.M -> number(m, if (precise) 3 else 2)
        LengthUnit.CM -> number(m * 100, if (precise) 1 else 0)
        LengthUnit.MM -> if (precise) number(m * 1000, 0) else number(BigDecimal(m * 100).setScale(0, RoundingMode.HALF_UP).toDouble() * 10, 0)
    } + " " + unit.label

    fun area(m2: Double) = number(m2, 2) + " m²"
    fun volume(m3: Double) = number(m3, 2) + " m³"
    fun angle(rad: Double?) = if (rad == null) "không xác định" else number(Math.toDegrees(rad), 1) + "°"

    /** Đọc số người dùng gõ: chấp nhận cả "3,25" lẫn "3.25". Từ chối chuỗi mơ hồ như "1.234,5,6". */
    fun parse(text: String): Double? {
        val t = text.trim().replace("−", "-").replace(" ", "")
        if (t.isEmpty() || t.count { it == ',' } > 1) return null
        val norm = if (',' in t) t.replace(".", "").replace(',', '.') else t
        if (norm.count { it == '.' } > 1) return null
        return norm.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun parseLength(text: String, unit: LengthUnit): Double? = parse(text)?.div(unit.perMeter)?.takeIf { abs(it) < 100_000 }
}
