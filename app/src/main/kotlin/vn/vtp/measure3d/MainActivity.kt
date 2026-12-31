package vn.vtp.measure3d

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import vn.vtp.measure3d.ui.AppTheme
import vn.vtp.measure3d.ui.ExportScreen
import vn.vtp.measure3d.ui.HomeScreen
import vn.vtp.measure3d.ui.MeasureScreen
import vn.vtp.measure3d.ui.PhotoScreen
import vn.vtp.measure3d.ui.ReviewScreen
import vn.vtp.measure3d.ui.SettingsScreen
import vn.vtp.measure3d.ui.Shell
import vn.vtp.measure3d.ui.TextureScreen

class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Thanh trên của mọi màn hình đều nền tối nên biểu tượng trạng thái phải màu sáng.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent { AppTheme { Root(vm, ::authenticate) } }
    }

    /** Ghi xong dữ liệu rồi mới rời màn hình. Camera đã dừng ở onPause của màn hình đo. */
    override fun onStop() { vm.flush(); super.onStop() }

    /** Xác thực bằng khóa màn hình hoặc sinh trắc học của hệ thống. */
    private fun authenticate(title: String, done: () -> Unit) {
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { if (errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL || errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS) vm.message = "Máy chưa đặt khóa màn hình. Hãy đặt khóa màn hình trước khi dùng khóa dự án." }
        }).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build())
    }

    @Composable
    private fun Root(vm: MainViewModel, auth: (String, () -> Unit) -> Unit) {
        val secure = vm.project?.locked == true
        LaunchedEffect(secure) { if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        BackHandler(vm.stack.size > 1) { vm.back() }
        AppContent(vm, auth)
    }
}

@Composable
fun AppContent(vm: MainViewModel, auth: (String, () -> Unit) -> Unit) = Shell(vm) {
    // Mỗi màn hình có trạng thái riêng, kể cả khi chuyển thẳng giữa hai ảnh.
    val s = vm.stack.last()
    androidx.compose.runtime.key(s) { when (s) {
        Screen.Home -> HomeScreen(vm, auth)
        Screen.Measure -> MeasureScreen(vm)
        is Screen.Review -> ReviewScreen(vm, s.tab)
        is Screen.PhotoView -> PhotoScreen(vm, s.id)
        is Screen.Texture -> TextureScreen(vm, s.faceId)
        Screen.Export -> ExportScreen(vm)
        Screen.Settings -> SettingsScreen(vm)
    } }
}
