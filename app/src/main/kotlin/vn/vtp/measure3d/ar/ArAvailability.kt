package vn.vtp.measure3d.ar

import android.app.Activity
import android.content.Context
import com.google.ar.core.ArCoreApk
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException

enum class ArSupport { CHECKING, READY, NEEDS_INSTALL, UNSUPPORTED, UNKNOWN }

object ArAvailability {
    /** Có thể trả về CHECKING trong lúc dịch vụ của Google tra cứu; gọi lại sau. */
    fun check(c: Context): ArSupport = when (ArCoreApk.getInstance().checkAvailability(c)) {
        ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArSupport.READY
        ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD, ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> ArSupport.NEEDS_INSTALL
        ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE -> ArSupport.UNSUPPORTED
        ArCoreApk.Availability.UNKNOWN_CHECKING -> ArSupport.CHECKING
        else -> ArSupport.UNKNOWN
    }

    /** true: sẵn sàng. false: đã mở màn hình cài của Google Play, chờ quay lại. Ngoại lệ được đổi thành lời nhắn. */
    fun ensureInstalled(a: Activity, ask: Boolean): Result<Boolean> = try {
        Result.success(ArCoreApk.getInstance().requestInstall(a, ask) == ArCoreApk.InstallStatus.INSTALLED)
    } catch (_: UnavailableUserDeclinedInstallationException) { fail("Bạn chưa cài Google Play Services for AR nên chưa đo bằng camera được. Xem dự án, nhập tay và xuất báo cáo vẫn dùng bình thường.")
    } catch (_: UnavailableDeviceNotCompatibleException) { fail("Máy này không hỗ trợ ARCore. Bạn vẫn có thể xem dự án, nhập số đo thủ công và xuất báo cáo.")
    } catch (_: UnavailableApkTooOldException) { fail("Cần cập nhật Google Play Services for AR trong Google Play.")
    } catch (_: UnavailableSdkTooOldException) { fail("Cần cập nhật VTP Measure 3D để dùng với phiên bản ARCore trên máy.")
    } catch (_: UnavailableException) { fail("ARCore chưa sẵn sàng. Mở lại màn hình đo sau ít phút.") }

    private fun fail(m: String) = Result.failure<Boolean>(IllegalStateException(m))
}
