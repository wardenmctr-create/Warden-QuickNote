package com.warden.quicknotes.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.warden.quicknotes.domain.FastNoteGeometry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("Sistem"), LIGHT("Açık"), DARK("Koyu"), AMOLED("AMOLED") }
enum class ViewMode(val label: String) { CARD("Kart"), LIST("Liste"), GRID("Izgara"), COMPACT("Kompakt") }
enum class SortMode(val label: String) { UPDATED("Son düzenleme"), CREATED("Oluşturma tarihi"), TITLE("Başlık"), CUSTOM("Özel sıra") }
enum class WorkMode(val label: String, val description: String) {
    SIMPLE("Basit", "Hızlı metin, kontrol listeleri, klasörler ve hatırlatıcılar"),
    ADVANCED("Gelişmiş", "Zengin metin, tablolar, medya, şablonlar ve belgeler"),
    PRO("Profesyonel", "Not bağlantıları, bilgi grafiği ve gelişmiş görünümler"),
}
enum class FastNoteMethod(val label: String) { DIALOG("Diyalog penceresi (önerilen)"), FREEFORM("Serbest pencere (deneysel)") }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Int = 0,
    val viewMode: ViewMode = ViewMode.CARD,
    val sort: SortMode = SortMode.UPDATED,
    val workMode: WorkMode = WorkMode.ADVANCED,
    val liteMode: Boolean = false,
    val reduceMotion: Boolean = false,
    val highContrast: Boolean = false,
    val editorFontScale: Float = 1f,
    val secureScreen: Boolean = false,
    val lockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockSeconds: Int = 60,
    val autoBackup: Boolean = true,
    val trashDays: Int = 30,
    val fastNoteMethod: FastNoteMethod = FastNoteMethod.DIALOG,
    val fastNoteDim: Float = 0.25f,
    val searchHistory: List<String> = emptyList(),
    val onboardingDone: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val accent = intPreferencesKey("accent")
        val viewMode = stringPreferencesKey("viewMode")
        val sort = stringPreferencesKey("sort")
        val workMode = stringPreferencesKey("workMode")
        val lite = booleanPreferencesKey("lite")
        val reduceMotion = booleanPreferencesKey("reduceMotion")
        val highContrast = booleanPreferencesKey("highContrast")
        val fontScale = floatPreferencesKey("editorFontScale")
        val secure = booleanPreferencesKey("secureScreen")
        val lock = booleanPreferencesKey("lockEnabled")
        val biometric = booleanPreferencesKey("biometric")
        val autoLock = intPreferencesKey("autoLockSeconds")
        val autoBackup = booleanPreferencesKey("autoBackup")
        val trashDays = intPreferencesKey("trashDays")
        val fnMethod = stringPreferencesKey("fastNoteMethod")
        val fnDim = floatPreferencesKey("fastNoteDim")
        val history = stringPreferencesKey("searchHistory")
        val onboarding = booleanPreferencesKey("onboarding")
        val pinHash = stringPreferencesKey("pinHash")
        val pinSalt = stringPreferencesKey("pinSalt")
        fun geoTop(o: String) = floatPreferencesKey("fn_${o}_top")
        fun geoHeight(o: String) = floatPreferencesKey("fn_${o}_height")
        fun geoCustom(o: String) = booleanPreferencesKey("fn_${o}_custom")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { read(it) }

    private fun read(p: Preferences) = AppSettings(
        theme = enumOr(p[K.theme], ThemeMode.SYSTEM),
        accent = p[K.accent] ?: 0,
        viewMode = enumOr(p[K.viewMode], ViewMode.CARD),
        sort = enumOr(p[K.sort], SortMode.UPDATED),
        workMode = enumOr(p[K.workMode], WorkMode.ADVANCED),
        liteMode = p[K.lite] ?: false,
        reduceMotion = p[K.reduceMotion] ?: false,
        highContrast = p[K.highContrast] ?: false,
        editorFontScale = p[K.fontScale] ?: 1f,
        secureScreen = p[K.secure] ?: false,
        lockEnabled = p[K.lock] ?: false,
        biometricEnabled = p[K.biometric] ?: false,
        autoLockSeconds = p[K.autoLock] ?: 60,
        autoBackup = p[K.autoBackup] ?: true,
        trashDays = p[K.trashDays] ?: 30,
        fastNoteMethod = enumOr(p[K.fnMethod], FastNoteMethod.DIALOG),
        fastNoteDim = p[K.fnDim] ?: 0.25f,
        searchHistory = p[K.history]?.split('\u0001')?.filter { it.isNotBlank() } ?: emptyList(),
        onboardingDone = p[K.onboarding] ?: false,
    )

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val old = read(p)
            val n = transform(old)
            p[K.theme] = n.theme.name
            p[K.accent] = n.accent
            p[K.viewMode] = n.viewMode.name
            p[K.sort] = n.sort.name
            p[K.workMode] = n.workMode.name
            p[K.lite] = n.liteMode
            p[K.reduceMotion] = n.reduceMotion
            p[K.highContrast] = n.highContrast
            p[K.fontScale] = n.editorFontScale
            p[K.secure] = n.secureScreen
            p[K.lock] = n.lockEnabled
            p[K.biometric] = n.biometricEnabled
            p[K.autoLock] = n.autoLockSeconds
            p[K.autoBackup] = n.autoBackup
            p[K.trashDays] = n.trashDays
            p[K.fnMethod] = n.fastNoteMethod.name
            p[K.fnDim] = n.fastNoteDim
            p[K.history] = n.searchHistory.take(20).joinToString("\u0001")
            p[K.onboarding] = n.onboardingDone
        }
    }

    suspend fun addSearchHistory(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        update { s -> s.copy(searchHistory = (listOf(q) + s.searchHistory.filter { it != q }).take(20)) }
    }

    // --- PIN (yalnızca türetilmiş özet saklanır, PIN'in kendisi saklanmaz) ---
    suspend fun pin(): Pair<String, String>? {
        val p = context.dataStore.data.first()
        val h = p[K.pinHash] ?: return null
        val s = p[K.pinSalt] ?: return null
        return h to s
    }

    suspend fun setPin(hash: String?, salt: String?) {
        context.dataStore.edit { p ->
            if (hash == null || salt == null) {
                p.remove(K.pinHash); p.remove(K.pinSalt)
            } else {
                p[K.pinHash] = hash; p[K.pinSalt] = salt
            }
        }
    }

    // --- Fast Note geometrisi: dikey ve yatay yön için ayrı ---
    fun geometry(orientation: String): Flow<FastNoteGeometry.Saved?> = context.dataStore.data.map { p ->
        if (p[K.geoCustom(orientation)] == true) {
            FastNoteGeometry.Saved(p[K.geoTop(orientation)] ?: 0f, p[K.geoHeight(orientation)] ?: 0f)
        } else null
    }

    suspend fun saveGeometry(orientation: String, saved: FastNoteGeometry.Saved) {
        context.dataStore.edit { p ->
            p[K.geoTop(orientation)] = saved.normalizedTop
            p[K.geoHeight(orientation)] = saved.heightDp
            p[K.geoCustom(orientation)] = true
        }
    }

    suspend fun resetGeometry() {
        context.dataStore.edit { p ->
            for (o in listOf("portrait", "landscape")) {
                p.remove(K.geoTop(o)); p.remove(K.geoHeight(o)); p.remove(K.geoCustom(o))
            }
        }
    }

    private inline fun <reified E : Enum<E>> enumOr(value: String?, default: E): E =
        value?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default
}
