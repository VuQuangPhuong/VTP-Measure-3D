package vn.vtp.measure3d.core.store

import kotlinx.serialization.json.Json
import vn.vtp.measure3d.core.model.Project
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Niêm phong dữ liệu trước khi chạm đĩa. Bản Android dùng Tink AES-GCM với khóa bọc bởi Android Keystore. */
interface BlobCipher {
    fun seal(plain: ByteArray, context: String): ByteArray
    fun open(sealed: ByteArray, context: String): ByteArray
}

class StoreException(message: String, cause: Throwable? = null) : IOException(message, cause)
data class ProjectEntry(val id: String, val project: Project?, val error: String? = null, val recovered: Boolean = false)

/**
 * Lưu dự án trong vùng riêng của ứng dụng. Mỗi lần ghi: tệp tạm, đồng bộ đĩa, đổi tên; giữ một bản ngay trước đó.
 * Ngữ cảnh mã hóa gắn với đường dẫn nên không thể tráo tệp giữa hai dự án mà không bị phát hiện.
 */
class ProjectStore(private val root: File, private val cipher: BlobCipher) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private fun safe(id: String) = id.also { require(it.isNotEmpty() && it.length <= 64 && it.all { c -> c.isLetterOrDigit() || c == '-' || c == '_' }) { "Mã không hợp lệ" } }
    private fun dir(id: String) = File(root, safe(id))
    private fun photo(id: String, ph: String, thumb: Boolean) = File(dir(id), (if (thumb) "thumb-" else "photo-") + safe(ph) + ".bin")

    private fun write(f: File, plain: ByteArray, ctx: String, keep: Boolean) {
        val d = f.parentFile!!; if (!d.isDirectory && !d.mkdirs() && !d.isDirectory) throw StoreException("Không tạo được thư mục dự án")
        val tmp = File(d, f.name + ".tmp")
        try {
            FileOutputStream(tmp).use { it.write(cipher.seal(plain, ctx)); it.fd.sync() }
            if (keep && f.exists()) Files.move(f.toPath(), File(d, f.name + ".bak").toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: IOException) { tmp.delete(); throw StoreException("Không ghi được dữ liệu, có thể bộ nhớ đã đầy", e) }
    }

    @Synchronized fun save(p: Project) = write(File(dir(p.id), "project.bin"), json.encodeToString(Project.serializer(), p).toByteArray(), "${p.id}/project", true)

    @Synchronized fun load(id: String): ProjectEntry {
        val f = File(dir(id), "project.bin"); var err: Throwable? = null
        for ((file, rec) in listOf(f to false, File(dir(id), "project.bin.bak") to true)) if (file.exists()) try {
            return ProjectEntry(id, json.decodeFromString(Project.serializer(), String(cipher.open(file.readBytes(), "$id/project"))), recovered = rec)
        } catch (e: Exception) { err = err ?: e }
        return ProjectEntry(id, null, if (err == null) "Không tìm thấy dự án" else "Không giải mã được dữ liệu dự án")
    }

    fun list(): List<ProjectEntry> = root.listFiles { f -> f.isDirectory && !f.name.startsWith("del-") }.orEmpty().map { load(it.name) }.sortedByDescending { it.project?.updatedAt ?: 0 }

    /** Ảnh phải ghi xong trước khi dự án tham chiếu tới nó. */
    fun savePhoto(id: String, ph: String, jpeg: ByteArray, thumb: ByteArray) { write(photo(id, ph, false), jpeg, "$id/photo/$ph", false); write(photo(id, ph, true), thumb, "$id/thumb/$ph", false) }
    fun loadPhoto(id: String, ph: String, thumb: Boolean = false): ByteArray? = photo(id, ph, thumb).takeIf { it.exists() }?.let { f -> try { cipher.open(f.readBytes(), "$id/${if (thumb) "thumb" else "photo"}/$ph") } catch (_: Exception) { null } }
    fun deletePhoto(id: String, ph: String) { photo(id, ph, false).delete(); photo(id, ph, true).delete() }

    /** Dọn ảnh không còn được dự án tham chiếu, ví dụ khi ứng dụng bị tắt giữa lúc chụp. */
    fun sweep(p: Project) { val keep = p.photos.map { it.id }.toSet(); dir(p.id).listFiles().orEmpty().forEach { f -> val n = f.name.removePrefix("photo-").removePrefix("thumb-"); if (n != f.name && n.removeSuffix(".bin").removeSuffix(".bin.tmp") !in keep) f.delete() } }

    /** Bản sao mã hóa lại toàn bộ ảnh theo mã dự án mới. */
    fun duplicate(src: Project, newId: String, newName: String, now: Long): Project {
        val copy = src.copy(id = newId, name = newName, createdAt = now, updatedAt = now)
        for (ph in src.photos) { val j = loadPhoto(src.id, ph.id) ?: throw StoreException("Thiếu ảnh ${ph.code}, chưa tạo bản sao"); savePhoto(newId, ph.id, j, loadPhoto(src.id, ph.id, true) ?: j) }
        save(copy); return copy
    }

    fun delete(id: String) { val d = dir(id); val t = File(root, "del-" + safe(id)); if (d.renameTo(t)) t.deleteRecursively() else d.deleteRecursively() }
}
