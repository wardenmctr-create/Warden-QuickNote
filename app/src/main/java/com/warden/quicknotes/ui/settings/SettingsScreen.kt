package com.warden.quicknotes.ui.settings

import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.warden.quicknotes.backup.BackupManager
import com.warden.quicknotes.container
import com.warden.quicknotes.data.AppSettings
import com.warden.quicknotes.data.FastNoteMethod
import com.warden.quicknotes.data.ThemeMode
import com.warden.quicknotes.data.ViewMode
import com.warden.quicknotes.data.WorkMode
import com.warden.quicknotes.domain.Dates
import com.warden.quicknotes.fastnote.FastNoteLauncher
import com.warden.quicknotes.security.AppLock
import com.warden.quicknotes.security.Crypto
import com.warden.quicknotes.ui.common.ColorPickerRow
import com.warden.quicknotes.ui.common.ConfirmDialog
import com.warden.quicknotes.ui.common.formatSize
import com.warden.quicknotes.ui.security.rememberAuthRequester
import com.warden.quicknotes.ui.theme.Accents
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: AppSettings) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<String?>(null) }
    var pendingBackupPassword by remember { mutableStateOf<String?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restoreFile by remember { mutableStateOf<File?>(null) }
    var refresh by remember { mutableStateOf(0) }
    val auth = rememberAuthRequester()
    fun update(f: (AppSettings) -> AppSettings) = scope.launch { c.settings.update(f) }
    val hasPin by produceState(false, refresh) { value = c.lock.hasPin() }
    val usage by produceState(0L to 0L, refresh) { value = c.notes.storageUsage() }
    val autoBackups = remember(refresh) { c.backup.listAutoBackups() }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val pw = pendingBackupPassword
        pendingBackupPassword = null
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.openOutputStream(uri)?.use { c.backup.writeBackup(it, pw?.toCharArray()) } }
                .onSuccess { Toast.makeText(context, "Yedek oluşturuldu", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Yedek oluşturulamadı: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            restoreFile = null
            dialog = "restore"
        }
    }
    val exportAll = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val notes = c.db.notes().all().filter { it.deletedAt == null && !it.isTemplate }
            runCatching { context.contentResolver.openOutputStream(uri)?.use { c.exporter.writeBulkZip(notes, it) } }
                .onSuccess { Toast.makeText(context, "${notes.size} not dışa aktarıldı", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Dışa aktarma başarısız: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val importFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            runCatching { c.exporter.importFiles(uris, null) }
                .onSuccess { Toast.makeText(context, "$it not içe aktarıldı", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "İçe aktarma başarısız: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Ayarlar") }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Section("Görünüm")
            ChipRow("Tema", ThemeMode.entries.map { it.label }, settings.theme.ordinal) { i -> update { it.copy(theme = ThemeMode.entries[i]) } }
            Text("Vurgu rengi", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Row(Modifier.padding(horizontal = 16.dp)) {
                ColorPickerRow(Accents.map { it.color }, settings.accent, { i -> update { it.copy(accent = i) } }, Accents.map { it.name })
            }
            ChipRow("Not görünümü", ViewMode.entries.map { it.label }, settings.viewMode.ordinal) { i -> update { it.copy(viewMode = ViewMode.entries[i]) } }
            SliderRow("Düzenleyici yazı boyutu", settings.editorFontScale, 0.8f..1.8f, "%${(settings.editorFontScale * 100).toInt()}") { v -> update { it.copy(editorFontScale = v) } }
            SwitchRow("Yüksek kontrast", "Metin ve kenarlıkları daha belirgin yapar", settings.highContrast) { v -> update { it.copy(highContrast = v) } }
            SwitchRow("Azaltılmış animasyon", "Geçiş animasyonlarını kapatır", settings.reduceMotion) { v -> update { it.copy(reduceMotion = v) } }

            Section("Çalışma modu")
            WorkMode.entries.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { update { it.copy(workMode = m) } }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(settings.workMode == m, { update { it.copy(workMode = m) } })
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(m.label, style = MaterialTheme.typography.bodyLarge)
                        Text(m.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Hint("Mod değişikliği notları silmez veya dönüştürmez; yalnızca araçların görünürlüğünü değiştirir. Gelişmiş içerik her modda görüntülenir.")
            SwitchRow("Lite modu", "Önizlemeleri ve animasyonları azaltır. Kayıt güvenliği ve veri bütünlüğü azaltılmaz.", settings.liteMode) { v -> update { it.copy(liteMode = v) } }

            Section("Fast Note")
            if (Build.VERSION.SDK_INT >= 33) {
                OutlinedButton(onClick = {
                    FastNoteLauncher.requestAddTile(context) { result ->
                        val msg = when (result) {
                            1, 2 -> "Fast Note kutucuğu hızlı ayarlarda"
                            0 -> "Kutucuk eklenmedi"
                            else -> "Kutucuk eklenemedi (kod $result). Hızlı ayarlar düzenleme ekranından elle ekleyebilirsiniz."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Kutucuğu hızlı ayarlara ekle") }
            } else {
                Hint("Hızlı ayarlar panelini açın, düzenle (kalem) simgesine dokunun ve \"Fast Note\" kutucuğunu panele sürükleyin.")
            }
            OutlinedButton(onClick = { FastNoteLauncher.launch(context) }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { Text("Fast Note'u şimdi aç") }
            val freeform = FastNoteLauncher.freeformSupported(context)
            ChipRow("Pencere yöntemi", FastNoteMethod.entries.map { it.label }, settings.fastNoteMethod.ordinal) { i -> update { it.copy(fastNoteMethod = FastNoteMethod.entries[i]) } }
            Hint(
                if (freeform) "Bu cihaz serbest pencere desteği bildiriyor. Sistem istenen konumu yok sayarsa diyalog penceresi kullanılır."
                else "Bu cihaz serbest pencere desteği bildirmiyor; diyalog penceresi kullanılacak. Hiçbir yöntem overlay (diğer uygulamaların üzerinde gösterme) izni gerektirmez."
            )
            SliderRow("Arka plan karartması", settings.fastNoteDim, 0f..0.7f, "%${(settings.fastNoteDim * 100).toInt()}") { v -> update { it.copy(fastNoteDim = v) } }
            TextButton(onClick = { scope.launch { c.settings.resetGeometry(); Toast.makeText(context, "Pencere konumu ve yüksekliği varsayılana döndü", Toast.LENGTH_SHORT).show() } }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("Pencere konumunu ve boyutunu sıfırla")
            }

            Section("Gizlilik ve güvenlik")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (hasPin) auth.request("PIN'i değiştir") { dialog = "setPin" } else dialog = "setPin" }) { Text(if (hasPin) "PIN'i değiştir" else "PIN belirle") }
                if (hasPin) TextButton(onClick = { auth.request("PIN'i kaldır") { dialog = "removePin" } }) { Text("PIN'i kaldır") }
            }
            SwitchRow("Uygulama kilidi", if (hasPin) "Açılışta ve arka plandan dönüşte PIN/biyometri ister" else "Önce PIN belirleyin", settings.lockEnabled, enabled = hasPin) { v ->
                if (v) { update { it.copy(lockEnabled = true) }; c.lock.markUnlocked() }
                else auth.request("Uygulama kilidini kapat") { update { it.copy(lockEnabled = false) } }
            }
            val bioAvailable = (context as? FragmentActivity)?.let { AppLock.biometricAvailable(it) } == true
            SwitchRow("Biyometrik doğrulama", if (bioAvailable) "Parmak izi veya yüz ile açma" else "Bu cihazda kayıtlı biyometri yok", settings.biometricEnabled, enabled = hasPin && bioAvailable) { v -> update { it.copy(biometricEnabled = v) } }
            ChipRow("Otomatik kilit", listOf("Hemen", "1 dk", "5 dk", "30 dk"), listOf(0, 60, 300, 1800).indexOf(settings.autoLockSeconds).coerceAtLeast(0)) { i ->
                update { it.copy(autoLockSeconds = listOf(0, 60, 300, 1800)[i]) }
            }
            SwitchRow("Önizlemeyi ve ekran görüntüsünü gizle", "Son uygulamalar ekranında içerik görünmez, ekran görüntüsü alınamaz", settings.secureScreen) { v -> update { it.copy(secureScreen = v) } }
            Hint("Kilitler erişim kilididir: kilitli notların içeriği listede, aramada, Fast Note'ta ve bildirimlerde gösterilmez. Veri tabanı ayrıca şifrelenmez; şifreli koruma için aşağıdaki şifreli yedeği kullanın. Uygulama internet izni istemez, hesap gerektirmez ve telemetri göndermez.")

            Section("Yedekleme ve aktarım")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { dialog = "backup" }) { Text("Yedek oluştur") }
                OutlinedButton(onClick = { openBackup.launch(arrayOf("*/*")) }) { Text("Yedekten geri yükle") }
            }
            SwitchRow("Günlük otomatik yedek", "Uygulama klasöründe son 5 yedek tutulur (uygulama kaldırılırsa silinir)", settings.autoBackup) { v ->
                update { it.copy(autoBackup = v) }
                BackupManager.schedule(context, v)
            }
            if (autoBackups.isNotEmpty()) {
                Text("Otomatik yedekler", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                autoBackups.forEach { f ->
                    val ts = f.name.removePrefix("auto-").substringBefore('.').toLongOrNull()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((ts?.let { Dates.formatDateTime(it) } ?: f.name) + " · " + formatSize(f.length()), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { restoreFile = f; pendingRestoreUri = null; dialog = "restore" }) { Text("Geri yükle") }
                    }
                }
            }
            TextButton(onClick = { scope.launch { runCatching { c.backup.writeAutoBackup() }; refresh++ } }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Şimdi otomatik yedek al") }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportAll.launch("warden-notlar-${stamp()}.zip") }) { Text("Tümünü Markdown ZIP") }
                OutlinedButton(onClick = { importFiles.launch(arrayOf("text/*", "text/markdown", "text/html", "application/octet-stream")) }) { Text("TXT/MD/HTML içe aktar") }
            }

            Section("Depolama")
            Text("Veri tabanı: ${formatSize(usage.first)} · Ekler: ${formatSize(usage.second)}", modifier = Modifier.padding(horizontal = 16.dp))
            ChipRow("Çöp kutusunu otomatik boşalt", listOf("7 gün", "30 gün", "90 gün", "Kapalı"), listOf(7, 30, 90, 0).indexOf(settings.trashDays).coerceAtLeast(0)) { i ->
                update { it.copy(trashDays = listOf(7, 30, 90, 0)[i]) }
            }

            Section("Hakkında")
            Text("Warden Quick_Notes 1.0\nUygulamayı değil, notunu aç.", modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(24.dp))
        }
    }

    when (dialog) {
        "setPin" -> SetPinDialog(onDismiss = { dialog = null }) { pin ->
            scope.launch { c.lock.setPin(pin); c.lock.markUnlocked(); refresh++ }
            dialog = null
        }
        "removePin" -> ConfirmDialog("PIN'i kaldır", "PIN kaldırılırsa uygulama kilidi ve biyometri kapanır. Kilitli notların kilidi açılır.", "Kaldır", destructive = true, onDismiss = { dialog = null }) {
            scope.launch {
                c.lock.setPin(null)
                c.settings.update { it.copy(lockEnabled = false, biometricEnabled = false) }
                c.db.notes().all().filter { it.locked }.forEach { c.notes.setLocked(it.id, false) }
                refresh++
            }
            dialog = null
        }
        "backup" -> BackupPasswordDialog(onDismiss = { dialog = null }) { pw ->
            pendingBackupPassword = pw
            dialog = null
            createBackup.launch("warden-yedek-${stamp()}.wqn.zip")
        }
        "restore" -> RestoreDialog(
            onDismiss = { dialog = null; pendingRestoreUri = null; restoreFile = null },
            onRestore = { pw ->
                val uri = pendingRestoreUri
                val file = restoreFile
                dialog = null
                scope.launch {
                    runCatching {
                        val input = when {
                            uri != null -> context.contentResolver.openInputStream(uri)
                            file != null -> file.inputStream()
                            else -> null
                        } ?: error("Dosya açılamadı")
                        input.use { c.backup.restore(it, pw?.toCharArray()) }
                    }.onSuccess { r ->
                        Toast.makeText(context, "Geri yüklendi: ${r.notes} not, ${r.attachments} ek" + (if (r.skippedNewer > 0) ", ${r.skippedNewer} not cihazda daha yeni olduğu için korundu" else "") + (if (r.corruptAttachments > 0) ", ${r.corruptAttachments} bozuk ek atlandı" else ""), Toast.LENGTH_LONG).show()
                        c.tasks.rescheduleAll()
                        refresh++
                    }.onFailure {
                        Toast.makeText(context, if (it is Crypto.WrongPasswordException) "Parola yanlış veya yedek bozuk" else "Geri yükleme başarısız: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                    pendingRestoreUri = null
                    restoreFile = null
                }
            },
        )
    }
}

private fun stamp() = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(System.currentTimeMillis())

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 12.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange, enabled = enabled)
    }
}

@Composable
private fun ChipRow(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o -> FilterChip(i == selected, { onSelect(i) }, { Text(o) }) }
        }
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueLabel: String, onChange: (Float) -> Unit) {
    var local by remember(value) { mutableStateOf(value) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.labelLarge)
        }
        Slider(local, { local = it }, valueRange = range, onValueChangeFinished = { onChange(local) })
    }
}

@Composable
private fun SetPinDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = pin.length in 4..12 && pin == confirm
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PIN belirle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(pin, { if (it.all(Char::isDigit) && it.length <= 12) pin = it }, label = { Text("Yeni PIN (4-12 rakam)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                OutlinedTextField(confirm, { if (it.all(Char::isDigit) && it.length <= 12) confirm = it }, label = { Text("PIN tekrar") }, singleLine = true, isError = confirm.isNotEmpty() && confirm != pin, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                Text("PIN unutulursa kilitli notlara uygulama içinden erişilemez; PIN'i kaldırmak için mevcut PIN gerekir.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSet(pin) }, enabled = valid) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun BackupPasswordDialog(onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var encrypt by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yedek oluştur") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tüm notlar, klasörler, etiketler, görevler, sürüm geçmişi ve ekler tek bir ZIP dosyasına yazılır. Bütünlük için sağlama toplamı eklenir.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Parola ile şifrele (AES-256)", modifier = Modifier.weight(1f))
                    Switch(encrypt, { encrypt = it })
                }
                if (encrypt) {
                    OutlinedTextField(pw, { pw = it }, label = { Text("Parola (en az 8 karakter)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedTextField(pw2, { pw2 = it }, label = { Text("Parola tekrar") }, singleLine = true, isError = pw2.isNotEmpty() && pw2 != pw, visualTransformation = PasswordVisualTransformation())
                    Text("Parolayı unutursanız bu yedek açılamaz; kurtarma yolu yoktur.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(if (encrypt) pw else null) }, enabled = !encrypt || (pw.length >= 8 && pw == pw2)) { Text("Konum seç") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun RestoreDialog(onDismiss: () -> Unit, onRestore: (String?) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yedekten geri yükle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Yedek mevcut notlarla birleştirilir. Cihazda daha yeni olan notlar korunur; hiçbir not silinmez.")
                OutlinedTextField(pw, { pw = it }, label = { Text("Parola (yalnızca şifreli yedek için)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(pw.ifEmpty { null }) }) { Text("Geri yükle") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
