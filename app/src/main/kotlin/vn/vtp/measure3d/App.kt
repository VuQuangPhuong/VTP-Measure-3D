package vn.vtp.measure3d

import android.app.Application
import android.content.Context
import vn.vtp.measure3d.core.store.BlobCipher
import vn.vtp.measure3d.data.Vault

class App : Application() {
    /** Thay được khi kiểm thử trên máy tính, nơi không có Android Keystore. */
    var cipherFactory: (Context) -> BlobCipher = ::Vault
}
