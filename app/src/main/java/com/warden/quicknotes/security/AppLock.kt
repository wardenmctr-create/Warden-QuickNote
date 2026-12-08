package com.warden.quicknotes.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.warden.quicknotes.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Uygulama ve not kilidi durumu (süreç belleğinde). Bu bir erişim kilididir; veri tabanını
 * şifrelemez. Şifreli koruma için şifreli yedek kullanılır (Ayarlar > Yedekleme).
 */
class AppLock(private val settings: SettingsStore) {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked
    private var backgroundedAt = 0L
    private val unlockedNotes = mutableSetOf<String>()

    fun markUnlocked() {
        _unlocked.value = true
    }

    fun lockNow() {
        _unlocked.value = false
        unlockedNotes.clear()
    }

    fun onBackground() {
        backgroundedAt = System.currentTimeMillis()
    }

    suspend fun onForeground() {
        val s = settings.current()
        if (!s.lockEnabled) {
            _unlocked.value = true
            return
        }
        if (backgroundedAt != 0L && System.currentTimeMillis() - backgroundedAt > s.autoLockSeconds * 1000L) lockNow()
    }

    suspend fun isLockRequired(): Boolean = settings.current().lockEnabled && !_unlocked.value

    fun isNoteUnlocked(id: String) = id in unlockedNotes
    fun unlockNote(id: String) {
        unlockedNotes += id
    }

    suspend fun hasPin(): Boolean = settings.pin() != null

    suspend fun verifyPin(pin: String): Boolean {
        val (h, s) = settings.pin() ?: return false
        return Crypto.verifyPin(pin, h, s)
    }

    suspend fun setPin(pin: String?) {
        if (pin == null) settings.setPin(null, null)
        else {
            val (h, s) = Crypto.hashPin(pin)
            settings.setPin(h, s)
        }
    }

    companion object {
        fun biometricAvailable(activity: FragmentActivity): Boolean =
            BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

        fun promptBiometric(activity: FragmentActivity, title: String, onSuccess: () -> Unit, onError: (String) -> Unit = {}) {
            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onError(errString.toString())
            })
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle("Warden Quick_Notes")
                .setNegativeButtonText("PIN kullan")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
            prompt.authenticate(info)
        }
    }
}
