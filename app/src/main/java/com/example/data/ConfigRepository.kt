package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.model.ConfigSource
import com.example.model.ConfigSyncState
import com.example.model.EconomyConfig
import com.example.model.ItemConfig
import com.example.model.MissionConfig
import com.example.model.PanelConfig
import com.example.model.SUPPORTED_PANEL_SCHEMA_VERSION
import com.example.model.WorldConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class ConfigRepository(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val cacheFile: File
        get() = File(context.filesDir, "panel_config_cache.json")
    private val etagFile: File
        get() = File(context.filesDir, "panel_config_etag.txt")

    private val allowedThemes = setOf("amber", "forest", "rain")
    private val allowedModelKeys = setOf("jar", "pot", "ribbon")
    private val allowedMissionTypes = setOf("garden", "workshop", "market", "routine")

    fun loadInitialState(): ConfigSyncState {
        val seed = loadSeedConfig()
        val cached = readCachedConfig()
        return if (cached != null) {
            val savedEtag = if (etagFile.exists()) etagFile.readText().trim().ifEmpty { null } else null
            ConfigSyncState(
                activeConfig = cached,
                source = ConfigSource.CACHED_OFFLINE,
                etag = savedEtag,
                revisionDiagnostic = "نسخهٔ کش محلی: ${cached.revision} (آفلاین)"
            )
        } else {
            ConfigSyncState(
                activeConfig = seed,
                source = ConfigSource.SEED,
                revisionDiagnostic = "نسخهٔ تنظیمات محلی: ${seed.revision} (آفلاین)"
            )
        }
    }

    fun loadSeedConfig(): PanelConfig {
        val raw = runCatching {
            context.assets.open("seed.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        val parsed = raw?.let { parseAndValidate(it).getOrNull() }
        return parsed ?: fallbackHardcodedSeed()
    }

    suspend fun fetchRemoteConfig(
        apiBaseUrl: String,
        currentState: ConfigSyncState,
        isMissionActive: Boolean
    ): ConfigSyncState = withContext(Dispatchers.IO) {
        val trimmed = apiBaseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return@withContext currentState.copy(
                lastCheckedAtMs = System.currentTimeMillis(),
                lastError = null,
                source = if (currentState.source == ConfigSource.ONLINE_PANEL) ConfigSource.CACHED_OFFLINE else currentState.source,
                revisionDiagnostic = "آدرس پنل ثبت نشده؛ استفاده از دادهٔ محلی (نسخه ${currentState.activeConfig.revision})"
            )
        }

        val isHttps = trimmed.startsWith("https://", ignoreCase = true)
        val isLocalDebugHost = BuildConfig.DEBUG && (
            trimmed.startsWith("http://127.0.0.1") ||
                trimmed.startsWith("http://10.0.2.2") ||
                trimmed.startsWith("http://localhost")
            )
        if (!isHttps && !isLocalDebugHost) {
            return@withContext currentState.copy(
                lastCheckedAtMs = System.currentTimeMillis(),
                source = if (currentState.source == ConfigSource.ONLINE_PANEL) ConfigSource.CACHED_OFFLINE else currentState.source,
                lastError = "آدرس پنل باید با HTTPS معتبر شروع شود.",
                revisionDiagnostic = "خطای نشانی غیرایمن؛ حفظ نسخهٔ سالم ${currentState.activeConfig.revision}"
            )
        }

        val url = "$trimmed/api/v1/config"
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
        currentState.etag?.let { etag ->
            reqBuilder.header("If-None-Match", etag)
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                val now = System.currentTimeMillis()
                if (response.code == 304) {
                    return@withContext currentState.copy(
                        source = ConfigSource.ONLINE_PANEL,
                        lastCheckedAtMs = now,
                        lastError = null,
                        revisionDiagnostic = "تأیید 304 — نسخهٔ فعلی ${currentState.activeConfig.revision} به‌روز است"
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext currentState.copy(
                        source = if (cacheFile.exists()) ConfigSource.CACHED_OFFLINE else ConfigSource.SEED,
                        lastCheckedAtMs = now,
                        lastError = "پاسخ نامعتبر از پنل (کد ${response.code})",
                        revisionDiagnostic = "خطای HTTP ${response.code}؛ حفظ نسخهٔ سالم ${currentState.activeConfig.revision}"
                    )
                }

                val body = response.body?.string().orEmpty()
                val parsedResult = parseAndValidate(body)
                if (parsedResult.isFailure) {
                    val reason = parsedResult.exceptionOrNull()?.message ?: "ساختار نامعتبر"
                    return@withContext currentState.copy(
                        source = if (cacheFile.exists()) ConfigSource.CACHED_OFFLINE else ConfigSource.SEED,
                        lastCheckedAtMs = now,
                        lastError = reason,
                        revisionDiagnostic = "رد نسخهٔ ناسازگار ($reason)؛ حفظ نسخهٔ ${currentState.activeConfig.revision}"
                    )
                }

                val nextConfig = parsedResult.getOrThrow()
                val newEtag = response.header("ETag")?.trim()
                saveCachedConfig(body, newEtag)

                val diffNote = if (nextConfig.revision != currentState.activeConfig.revision) {
                    "تغییر نسخه از ${currentState.activeConfig.revision} به ${nextConfig.revision}"
                } else {
                    "همگام با نسخه ${nextConfig.revision}"
                }

                if (isMissionActive && nextConfig.revision != currentState.activeConfig.revision) {
                    currentState.copy(
                        pendingConfig = nextConfig,
                        source = ConfigSource.ONLINE_PANEL,
                        etag = newEtag ?: currentState.etag,
                        lastCheckedAtMs = now,
                        lastError = null,
                        revisionDiagnostic = "$diffNote (در صف اعمال پس از پایان مأموریت)"
                    )
                } else {
                    currentState.copy(
                        activeConfig = nextConfig,
                        pendingConfig = null,
                        source = ConfigSource.ONLINE_PANEL,
                        etag = newEtag ?: currentState.etag,
                        lastCheckedAtMs = now,
                        lastError = null,
                        revisionDiagnostic = diffNote
                    )
                }
            }
        } catch (e: Exception) {
            currentState.copy(
                source = if (cacheFile.exists()) ConfigSource.CACHED_OFFLINE else ConfigSource.SEED,
                lastCheckedAtMs = System.currentTimeMillis(),
                lastError = "اتصال به پنل برقرار نشد؛ ادامه در حالت آفلاین.",
                revisionDiagnostic = "آفلاین (${e.javaClass.simpleName})؛ حفظ نسخهٔ ${currentState.activeConfig.revision}"
            )
        }
    }

    fun parseAndValidate(jsonText: String): Result<PanelConfig> {
        return runCatching {
            val root = JSONObject(jsonText)
            val schemaVersion = root.optInt("schemaVersion", -1)
            if (schemaVersion != SUPPORTED_PANEL_SCHEMA_VERSION) {
                throw IllegalArgumentException("نسخهٔ اسکیما ($schemaVersion) پشتیبانی نمی‌شود")
            }
            val revision = root.optInt("revision", 0)
            if (revision < 1) {
                throw IllegalArgumentException("شمارهٔ revision نامعتبر است")
            }

            val worldObj = root.getJSONObject("world")
            val rawTheme = worldObj.optString("theme", "amber").trim().lowercase()
            val safeTheme = if (rawTheme in allowedThemes) rawTheme else "amber"
            val world = WorldConfig(
                title = sanitizePlainText(worldObj.optString("title", "شهر کندو"), "شهر کندو"),
                notice = sanitizePlainText(worldObj.optString("notice", ""), ""),
                theme = safeTheme,
                chapter = sanitizePlainText(worldObj.optString("chapter", "فصل اول"), "فصل اول")
            )

            val ecoObj = root.getJSONObject("economy")
            val startingCoins = ecoObj.optInt("startingCoins", 60).coerceIn(10, 10000)
            val dailyEarnCap = ecoObj.optInt("dailyEarnCap", 450).coerceIn(100, 100000)
            val economy = EconomyConfig(
                startingCoins = startingCoins,
                dailyEarnCap = dailyEarnCap
            )

            val missionsArr = root.optJSONArray("missions") ?: JSONArray()
            val missions = mutableListOf<MissionConfig>()
            for (i in 0 until missionsArr.length()) {
                val obj = missionsArr.getJSONObject(i)
                val enabled = obj.optBoolean("enabled", false)
                if (!enabled) continue
                val id = sanitizePlainText(obj.optString("id", ""), "")
                if (id.isEmpty()) continue
                val rawType = obj.optString("type", "garden").trim().lowercase()
                val safeType = if (rawType in allowedMissionTypes) rawType else "garden"
                missions.add(
                    MissionConfig(
                        id = id,
                        title = sanitizePlainText(obj.optString("title", id), id),
                        description = sanitizePlainText(obj.optString("description", ""), ""),
                        type = safeType,
                        reward = obj.optInt("reward", 50).coerceIn(5, 5000),
                        durationSec = obj.optInt("durationSec", 90).coerceIn(20, 600),
                        enabled = true
                    )
                )
            }
            if (missions.isEmpty()) {
                throw IllegalArgumentException("حداقل یک مأموریت فعال لازم است")
            }

            val itemsArr = root.optJSONArray("items") ?: JSONArray()
            val items = mutableListOf<ItemConfig>()
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.getJSONObject(i)
                val enabled = obj.optBoolean("enabled", false)
                if (!enabled) continue
                val id = sanitizePlainText(obj.optString("id", ""), "")
                if (id.isEmpty()) continue
                val rawModelKey = obj.optString("modelKey", "jar").trim().lowercase()
                val safeModelKey = if (rawModelKey in allowedModelKeys) rawModelKey else "jar"
                items.add(
                    ItemConfig(
                        id = id,
                        title = sanitizePlainText(obj.optString("title", id), id),
                        cost = obj.optInt("cost", 80).coerceIn(10, 50000),
                        modelKey = safeModelKey,
                        enabled = true
                    )
                )
            }

            PanelConfig(
                schemaVersion = schemaVersion,
                revision = revision,
                world = world,
                economy = economy,
                missions = missions,
                items = items
            )
        }
    }

    private fun sanitizePlainText(raw: String, fallback: String): String {
        val cleaned = raw.replace(Regex("<[^>]*>"), "").trim()
        return cleaned.ifEmpty { fallback }
    }

    private fun readCachedConfig(): PanelConfig? {
        if (!cacheFile.exists()) return null
        val text = runCatching { cacheFile.readText() }.getOrNull() ?: return null
        return parseAndValidate(text).getOrNull()
    }

    private fun saveCachedConfig(rawJson: String, etag: String?) {
        runCatching {
            val tmp = File(context.filesDir, "panel_config_cache.json.tmp")
            tmp.writeText(rawJson)
            tmp.renameTo(cacheFile)
            if (etag != null) {
                etagFile.writeText(etag)
            }
        }
    }

    private fun fallbackHardcodedSeed(): PanelConfig = PanelConfig(
        schemaVersion = 1,
        revision = 1,
        world = WorldConfig(
            title = "شهر کندو",
            notice = "محله باز است؛ از باغچه شروع کن",
            theme = "amber",
            chapter = "فصلک ۱: احیای میز مراقبت"
        ),
        economy = EconomyConfig(startingCoins = 60, dailyEarnCap = 450),
        missions = listOf(
            MissionConfig("garden", "شیفت باغچهٔ کندو", "سبدها را برسان", "garden", 65, 90, true),
            MissionConfig("workshop", "سفارش کارگاه سفال", "کاشی‌ها را بچین", "workshop", 90, 120, true),
            MissionConfig("market", "چیدمان غرفهٔ بازار", "سفارش همسایه‌ها را آماده کن", "market", 80, 110, true),
            MissionConfig("routine", "روتین آواتار روی میز چوبی", "ظرف را بچرخان و چراغ میز را روشن کن", "routine", 25, 60, true)
        ),
        items = listOf(
            ItemConfig("starter_jar", "ظرف مراقبت مجازی", 80, "jar", true),
            ItemConfig("glazed_pot", "گلدان لعاب‌دار جشنواره", 120, "pot", true),
            ItemConfig("festival_ribbon", "روبان و فانوس کاغذی", 95, "ribbon", true)
        )
    )
}
