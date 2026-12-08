package com.warden.quicknotes.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.warden.quicknotes.container
import com.warden.quicknotes.security.AppLock
import kotlinx.coroutines.launch

/** Kimlik doğrulama isteği: önce biyometri (açıksa), değilse PIN iletişim kutusu. */
@Stable
class AuthRequester {
    var pending by mutableStateOf<Pair<String, () -> Unit>?>(null)
        internal set
    internal var trigger by mutableStateOf(0)

    fun request(reason: String, onSuccess: () -> Unit) {
        pending = reason to onSuccess
        trigger++
    }
}

@Composable
fun rememberAuthRequester(): AuthRequester {
    val auth = remember { AuthRequester() }
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var showPin by remember { mutableStateOf(false) }
    var noPin by remember { mutableStateOf(false) }

    LaunchedEffect(auth.trigger) {
        val p = auth.pending ?: return@LaunchedEffect
        val c = context.container
        val s = c.settings.current()
        val hasPin = c.lock.hasPin()
        if (s.biometricEnabled && activity != null && AppLock.biometricAvailable(activity)) {
            AppLock.promptBiometric(activity, p.first, onSuccess = {
                auth.pending = null
                p.second()
            }, onError = { if (hasPin) showPin = true else auth.pending = null })
        } else if (hasPin) {
            showPin = true
        } else {
            noPin = true
        }
    }

    if (showPin) {
        PinDialog(
            title = auth.pending?.first ?: "Doğrulama",
            onDismiss = { showPin = false; auth.pending = null },
            onSuccess = {
                showPin = false
                val cb = auth.pending?.second
                auth.pending = null
                cb?.invoke()
            },
        )
    }
    if (noPin) {
        AlertDialog(
            onDismissRequest = { noPin = false; auth.pending = null },
            title = { Text("PIN gerekli") },
            text = { Text("Kilit kullanmak için önce Ayarlar > Gizlilik ve güvenlik bölümünden bir PIN belirleyin.") },
            confirmButton = { TextButton(onClick = { noPin = false; auth.pending = null }) { Text("Tamam") } },
        )
    }
    return auth
}

@Composable
fun PinDialog(title: String, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempts by remember { mutableStateOf(0) }
    fun check() {
        scope.launch {
            if (context.container.lock.verifyPin(pin)) onSuccess()
            else {
                attempts++
                error = "PIN yanlış" + if (attempts >= 3) " ($attempts deneme)" else ""
                pin = ""
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, contentDescription = null) },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = pin,
                onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) { pin = it; error = null } },
                label = { Text("PIN") },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (pin.length >= 4) check() }),
            )
        },
        confirmButton = { TextButton(onClick = ::check, enabled = pin.length >= 4) { Text("Aç") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** Uygulama kilidi ekranı. Kilitliyken hiçbir not içeriği oluşturulmaz. */
@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var showPin by remember { mutableStateOf(false) }
    var biometric by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val s = context.container.settings.current()
        biometric = s.biometricEnabled && activity != null && AppLock.biometricAvailable(activity)
        if (biometric && activity != null) AppLock.promptBiometric(activity, "Warden Quick_Notes kilidini aç", onUnlocked, onError = { showPin = true })
        else showPin = true
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Notlarınız kilitli", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(24.dp))
            Column(Modifier.widthIn(max = 320.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (biometric && activity != null) {
                    Button(onClick = { AppLock.promptBiometric(activity, "Warden Quick_Notes kilidini aç", onUnlocked) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null)
                        Text("  Biyometri ile aç")
                    }
                }
                OutlinedButton(onClick = { showPin = true }, modifier = Modifier.fillMaxWidth()) { Text("PIN ile aç") }
            }
        }
    }
    if (showPin) PinDialog("PIN girin", onDismiss = { showPin = false }, onSuccess = { showPin = false; onUnlocked() })
}
