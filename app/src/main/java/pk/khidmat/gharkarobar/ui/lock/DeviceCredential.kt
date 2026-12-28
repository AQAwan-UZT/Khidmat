package pk.khidmat.gharkarobar.ui.lock

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.biometric.BiometricManager
import pk.khidmat.gharkarobar.data.security.DeviceLockChecker

class AndroidDeviceLockChecker(context: Context) : DeviceLockChecker {
    private val appContext = context.applicationContext

    override fun isDeviceSecure(): Boolean =
        appContext.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}

fun deviceCredentialIntent(context: Context): Intent? =
    context.getSystemService(KeyguardManager::class.java)
        ?.createConfirmDeviceCredentialIntent(null, null)

fun isBiometricAvailable(context: Context): Boolean =
    BiometricManager.from(context.applicationContext).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
    ) == BiometricManager.BIOMETRIC_SUCCESS
