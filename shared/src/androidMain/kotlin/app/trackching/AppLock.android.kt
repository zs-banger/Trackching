package app.trackching

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Fingerprint or face, or the PIN, pattern or password when those aren't set up. */
private const val Allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

@Composable
actual fun rememberAppLock(): AppLock {
    val context = LocalContext.current
    return remember(context) {
        object : AppLock {
            override fun available(): Boolean =
                BiometricManager.from(context).canAuthenticate(Allowed) == BiometricManager.BIOMETRIC_SUCCESS

            override fun unlock(onResult: (Boolean) -> Unit) {
                val activity = context.findActivity() ?: return onResult(false)
                val prompt = BiometricPrompt(
                    activity,
                    ContextCompat.getMainExecutor(activity),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
                        // A wrong finger keeps the prompt open, so onAuthenticationFailed needs nothing.
                    },
                )
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Unlock Trackching")
                        .setAllowedAuthenticators(Allowed) // no Cancel button with the screen lock allowed
                        .build(),
                )
            }
        }
    }
}

@Composable
actual fun HideFromRecents(hide: Boolean) {
    val context = LocalContext.current
    // Kept as set when this leaves the screen: the setting, not the screen, decides.
    SideEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) context.findActivity()?.setRecentsScreenshotEnabled(!hide)
    }
}

private tailrec fun Context.findActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
