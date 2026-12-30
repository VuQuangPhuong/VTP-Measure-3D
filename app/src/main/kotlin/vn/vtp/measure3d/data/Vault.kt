package vn.vtp.measure3d.data

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import vn.vtp.measure3d.core.store.BlobCipher
import java.security.GeneralSecurityException

/**
 * Mã hóa AES-256-GCM bằng thư viện Tink. Khóa dữ liệu được bọc bởi khóa chủ nằm trong Android Keystore,
 * không bao giờ ghi ra đĩa ở dạng rõ và không xuất ra ngoài được.
 */
class Vault(context: Context) : BlobCipher {
    private val aead: Aead

    init {
        AeadConfig.register()
        val m = AndroidKeysetManager.Builder()
            .withSharedPref(context, "khoa_du_lieu", "vtp_khoa")
            .withKeyTemplate(com.google.crypto.tink.KeyTemplate.createFrom(PredefinedAeadParameters.AES256_GCM))
            .withMasterKeyUri("android-keystore://vtp_measure3d_khoa_chu")
            .build()
        // Từ chối chạy nếu Keystore không dùng được, thay vì âm thầm lưu khóa ở dạng rõ.
        if (!m.isUsingKeystore) throw GeneralSecurityException("Android Keystore không khả dụng")
        aead = m.keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    override fun seal(plain: ByteArray, context: String): ByteArray = aead.encrypt(plain, context.toByteArray())
    override fun open(sealed: ByteArray, context: String): ByteArray = aead.decrypt(sealed, context.toByteArray())
}
