package vn.vtp.measure3d.core.export

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import vn.vtp.measure3d.core.draw.ImageCodec
import vn.vtp.measure3d.core.draw.Scene
import vn.vtp.measure3d.core.geom.Vec3
import vn.vtp.measure3d.core.model.FaceCheck
import vn.vtp.measure3d.core.model.Fmt
import vn.vtp.measure3d.core.model.Project
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/**
 * glTF 2.0 nhị phân, đơn vị mét, trục Y hướng lên theo chuẩn glTF: (x, y, z) công trình → (x, z, −y).
 * Đoạn đo dựng thành thanh mảnh vì nhiều trình xem không vẽ nét GL_LINES. Kích thước nằm trong tên và "extras" của từng nút.
 */
object Glb {
    private fun yUp(v: Vec3) = Vec3(v.x, v.z, -v.y)

    private class Builder {
        val bin = ByteArrayOutputStream(); val views = ArrayList<JsonObject>(); val acc = ArrayList<JsonObject>()
        fun view(d: ByteArray, target: Int?): Int {
            while (bin.size() % 4 != 0) bin.write(0)
            views += buildJsonObject { put("buffer", 0); put("byteOffset", bin.size()); put("byteLength", d.size); if (target != null) put("target", target) }
            bin.write(d); return views.lastIndex
        }
        fun floats(v: List<DoubleArray>, type: String, bounds: Boolean): Int {
            val b = ByteBuffer.allocate(v.size * v[0].size * 4).order(ByteOrder.LITTLE_ENDIAN); v.forEach { a -> a.forEach { b.putFloat(it.toFloat()) } }
            val bv = view(b.array(), 34962)
            acc += buildJsonObject {
                put("bufferView", bv); put("componentType", 5126); put("count", v.size); put("type", type)
                if (bounds) for ((k, f) in listOf<Pair<String, (List<Float>) -> Float>>("min" to { it.min() }, "max" to { it.max() })) putJsonArray(k) { for (i in v[0].indices) add(JsonPrimitive(f(v.map { it[i].toFloat() }))) }
            }
            return acc.lastIndex
        }
        fun indices(v: List<Int>): Int {
            val b = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN); v.forEach { b.putInt(it) }
            val bv = view(b.array(), 34963)
            acc += buildJsonObject { put("bufferView", bv); put("componentType", 5125); put("count", v.size); put("type", "SCALAR") }
            return acc.lastIndex
        }
    }

    fun write(p: Project, scene: Scene, codec: ImageCodec): ByteArray {
        val b = Builder(); val g = p.geo
        val meshes = ArrayList<JsonObject>(); val nodes = ArrayList<JsonObject>(); val materials = ArrayList<JsonObject>(); val images = ArrayList<JsonObject>()
        fun material(name: String, r: Double, gg: Double, bl: Double, a: Double = 1.0, tex: Int? = null): Int {
            materials += buildJsonObject {
                put("name", name); put("doubleSided", true)
                putJsonObject("pbrMetallicRoughness") {
                    putJsonArray("baseColorFactor") { listOf(r, gg, bl, a).forEach { add(JsonPrimitive(it)) } }; put("metallicFactor", 0.0); put("roughnessFactor", 0.9)
                    if (tex != null) putJsonObject("baseColorTexture") { put("index", tex) }
                }
                if (a < 1) put("alphaMode", "BLEND")
            }
            return materials.lastIndex
        }
        fun mesh(pos: List<Vec3>, nor: List<Vec3>, idx: List<Int>, mat: Int, uv: List<DoubleArray>? = null): Int {
            val pa = b.floats(pos.map { doubleArrayOf(it.x, it.y, it.z) }, "VEC3", true); val na = b.floats(nor.map { doubleArrayOf(it.x, it.y, it.z) }, "VEC3", false)
            val ta = uv?.let { b.floats(it, "VEC2", false) }; val ia = b.indices(idx)
            meshes += buildJsonObject { putJsonArray("primitives") { addJsonObject { putJsonObject("attributes") { put("POSITION", pa); put("NORMAL", na); if (ta != null) put("TEXCOORD_0", ta) }; put("indices", ia); put("material", mat) } } }
            return meshes.lastIndex
        }
        fun node(name: String, m: Int, extras: Map<String, Any?>) {
            nodes += buildJsonObject { put("name", name); put("mesh", m); putJsonObject("extras") { extras.forEach { (k, v) -> if (v is Number) put(k, v) else if (v != null) put(k, v.toString()) } } }
        }
        val plain = material("Mặt chưa có ảnh", 0.72, 0.79, 0.82); val ok = material("Đoạn đo", 0.05, 0.22, 0.32); val warn = material("Cần kiểm tra", 0.85, 0.35, 0.0); val der = material("Cạnh khép", 0.45, 0.53, 0.58); val dot = material("Điểm", 0.0, 0.55, 0.5)
        for (f in scene.faces) {
            if (f.tris2.isEmpty()) continue
            val verts = f.tris2.flatten().distinct(); val at = verts.withIndex().associate { it.value to it.index }
            val im = f.image
            val mat = if (im == null) plain else {
                val bv = b.view(codec.jpeg(im.raster, 86), null)
                images += buildJsonObject { put("mimeType", "image/jpeg"); put("bufferView", bv); put("name", "Bề mặt ${f.code}") }
                material("Ảnh mặt ${f.code}", 1.0, 1.0, 1.0, 1.0, images.lastIndex)
            }
            val uv = im?.let { i -> verts.map { doubleArrayOf((it.x - i.x0) / (i.x1 - i.x0), (i.y1 - it.y) / (i.y1 - i.y0)) } }
            val n = yUp(f.plane.n)
            val m = mesh(verts.map { yUp(f.plane.to3d(it)) }, verts.map { n }, f.tris2.flatten().map { at.getValue(it) }, mat, uv)
            val r = g.face(f.id)?.let { FaceCheck.check(g, it) }
            node("Mặt ${f.code}" + (r?.net?.let { " · ${Fmt.area(it)}" } ?: ""), m, mapOf("ma" to f.code, "loai" to "mat", "dienTichGop_m2" to r?.gross, "oMo_m2" to r?.openingArea, "conLai_m2" to r?.net))
        }
        val t = max(0.006, scene.radius * 0.0022)
        for (e in scene.edges) {
            val d = e.b - e.a; if (d.len < 1e-6) continue
            val (pos, nor, idx) = bar(e.a, e.b, if (e.derived) t * 0.6 else t)
            val m = mesh(pos.map(::yUp), nor.map(::yUp), idx, if (e.status.needsCheck) warn else if (e.derived) der else ok)
            val s = g.metrics(e.edge)
            node("${g.objectOfEdge(e.id)?.let { it.title + " · " }.orEmpty()}${e.code} · ${e.edge.role.short} ${Fmt.length(e.edge.role.value(s!!), precise = g.precise(e.edge))}", m, mapOf("ma" to e.code, "loai" to "doan", "dai3D_m" to s.length3d, "ngang_m" to s.horizontal, "chenhCao_m" to s.dz, "nguon" to g.edgeSource(e.edge), "trangThai" to e.status.label))
        }
        for (q in scene.points) { val (pos, nor, idx) = bar(q.pos - Vec3(0.0, 0.0, t * 2), q.pos + Vec3(0.0, 0.0, t * 2), t * 2); node("Điểm ${q.code}", mesh(pos.map(::yUp), nor.map(::yUp), idx, dot), mapOf("ma" to q.code, "loai" to "diem", "x_m" to q.pos.x, "y_m" to q.pos.y, "z_m" to q.pos.z)) }

        while (b.bin.size() % 4 != 0) b.bin.write(0)
        val json = buildJsonObject {
            putJsonObject("asset") { put("version", "2.0"); put("generator", "VTP Measure 3D"); putJsonObject("extras") { put("luuY", DISCLAIMER); put("donVi", "m"); if (p.synthetic) put("nhan", SYNTHETIC_TAG) } }
            put("scene", 0)
            putJsonArray("scenes") { addJsonObject { put("name", "Mô hình đo"); if (nodes.isNotEmpty()) putJsonArray("nodes") { nodes.indices.forEach { add(JsonPrimitive(it)) } } } }
            if (nodes.isNotEmpty()) {
                put("nodes", buildJsonArray { nodes.forEach { add(it) } }); put("meshes", buildJsonArray { meshes.forEach { add(it) } }); put("materials", buildJsonArray { materials.forEach { add(it) } })
                put("accessors", buildJsonArray { b.acc.forEach { add(it) } }); put("bufferViews", buildJsonArray { b.views.forEach { add(it) } }); putJsonArray("buffers") { addJsonObject { put("byteLength", b.bin.size()) } }
            }
            if (images.isNotEmpty()) {
                put("images", buildJsonArray { images.forEach { add(it) } }); putJsonArray("samplers") { addJsonObject { put("magFilter", 9729); put("minFilter", 9987); put("wrapS", 33071); put("wrapT", 33071) } }
                putJsonArray("textures") { images.indices.forEach { i -> addJsonObject { put("sampler", 0); put("source", i) } } }
            }
        }.toString().toByteArray(Charsets.UTF_8).let { j -> j + ByteArray((4 - j.size % 4) % 4) { 0x20 } }
        val bin = b.bin.toByteArray()
        val total = 12 + 8 + json.size + if (bin.isEmpty()) 0 else 8 + bin.size
        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46546C67).putInt(2).putInt(total).putInt(json.size).putInt(0x4E4F534A).put(json)
        if (bin.isNotEmpty()) out.putInt(bin.size).putInt(0x004E4942).put(bin)
        return out.array()
    }

    /** Thanh hộp vuông nối hai điểm. */
    private fun bar(a: Vec3, c: Vec3, r: Double): Triple<List<Vec3>, List<Vec3>, List<Int>> {
        val d = (c - a).unit(); val u = (d cross if (abs(d.z) < 0.9) Vec3.UP else Vec3(1.0, 0.0, 0.0)).unit(); val v = d cross u
        val k = listOf(u + v, v - u, -(u + v), u - v).map { it * (r * 0.7071) }
        val pos = ArrayList<Vec3>(); val nor = ArrayList<Vec3>(); val idx = ArrayList<Int>()
        fun quad(p: List<Vec3>, n: Vec3) { val s = pos.size; pos += p; repeat(4) { nor += n }; idx += listOf(s, s + 1, s + 2, s, s + 2, s + 3) }
        for (i in 0..3) { val x = k[i]; val y = k[(i + 1) % 4]; quad(listOf(a + x, a + y, c + y, c + x), (x + y).unit()) }
        quad(listOf(a + k[3], a + k[2], a + k[1], a + k[0]), -d); quad(listOf(c + k[0], c + k[1], c + k[2], c + k[3]), d)
        return Triple(pos, nor, idx)
    }
}
