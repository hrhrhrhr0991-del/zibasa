package com.example.model

import java.util.UUID

const val LOCAL_SAVE_SCHEMA_VERSION = 1
const val SUPPORTED_PANEL_SCHEMA_VERSION = 1

enum class LocationId(
    val persianName: String,
    val shortName: String,
    val worldX: Float,
    val worldZ: Float
) {
    HOME("خانه و میز مراقبت", "خانه", -3.4f, 1.9f),
    GARDEN("باغچهٔ کندو", "باغ", 3.4f, 2.2f),
    WORKSHOP("کارگاه سفال", "کارگاه", -3.2f, -2.8f),
    MARKET("بازار و غرفه", "بازار", 3.2f, -2.6f)
}

enum class ProfileMode(val persianLabel: String) {
    FAMILY("خانواده و کودک"),
    ADULT("بزرگسال")
}

enum class AvatarStyle(
    val key: String,
    val persianTitle: String,
    val tunicHex: Int,
    val scarfHex: Int,
    val hatHex: Int
) {
    POTTER_TEAL("potter_teal", "روسری اناری و فیروزه‌ای", 0xFF3E786C.toInt(), 0xFFD49234.toInt(), 0xFF7B2436.toInt()),
    GARDEN_SAGE("garden_sage", "کلاه باغبان", 0xFF3F6B4E.toInt(), 0xFFF3C677.toInt(), 0xFF6B442A.toInt()),
    SUNSET_CLAY("sunset_clay", "شنل سفالی", 0xFFAC6450.toInt(), 0xFF467D77.toInt(), 0xFFD89B38.toInt()),
    LANTERN_AMBER("lantern_amber", "جلیقهٔ کهربایی", 0xFFD89B38.toInt(), 0xFF263D30.toInt(), 0xFF467D77.toInt());

    companion object {
        fun fromKey(key: String?): AvatarStyle =
            entries.firstOrNull { it.key == key } ?: POTTER_TEAL
    }
}

enum class GraphicsQuality(val persianLabel: String) {
    STANDARD("استاندارد (سایه و نور کامل)"),
    LIGHT("سبک و بهینه (گوشی‌های ضعیف)")
}

enum class ConfigSource(val persianBadge: String) {
    SEED("آفلاین (نسخهٔ محلی)"),
    CACHED_OFFLINE("کش آفلاین"),
    ONLINE_PANEL("متصل به پنل")
}

data class WorldConfig(
    val title: String,
    val notice: String,
    val theme: String, // "amber" | "forest" | "rain"
    val chapter: String
)

data class EconomyConfig(
    val startingCoins: Int,
    val dailyEarnCap: Int
)

data class MissionConfig(
    val id: String,
    val title: String,
    val description: String,
    val type: String, // "garden" | "workshop" | "market" | "routine"
    val reward: Int,
    val durationSec: Int,
    val enabled: Boolean
)

data class ItemConfig(
    val id: String,
    val title: String,
    val cost: Int,
    val modelKey: String, // "jar" | "pot" | "ribbon"
    val enabled: Boolean
)

data class PanelConfig(
    val schemaVersion: Int,
    val revision: Int,
    val world: WorldConfig,
    val economy: EconomyConfig,
    val missions: List<MissionConfig>,
    val items: List<ItemConfig>
)

data class ConfigSyncState(
    val activeConfig: PanelConfig,
    val pendingConfig: PanelConfig? = null,
    val source: ConfigSource = ConfigSource.SEED,
    val etag: String? = null,
    val lastCheckedAtMs: Long = 0L,
    val lastError: String? = null,
    val revisionDiagnostic: String = "نسخهٔ تنظیمات: ۱ (آفلاین)"
)

data class LedgerEntry(
    val txId: String = UUID.randomUUID().toString(),
    val type: String, // "STARTING_GRANT" | "MISSION_REWARD" | "ITEM_PURCHASE" | "STALL_UPGRADE"
    val amount: Int, // positive or negative
    val timestampMs: Long,
    val note: String,
    val refId: String // e.g., runId or itemId for idempotency
)

data class CompletedMissionRecord(
    val runId: String,
    val missionId: String,
    val missionType: String,
    val variantKey: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val lockedReward: Int,
    val awardedAmount: Int
)

data class ActiveMissionLock(
    val runId: String,
    val missionId: String,
    val missionType: String,
    val variantKey: String,
    val startedAtMs: Long,
    val lockedReward: Int,
    val lockedDurationSec: Int,
    val configRevisionAtStart: Int
)

data class AdultPersonalCareNote(
    val morningGoal: String = "شستشوی ملایم و آبرسان روزانه",
    val eveningGoal: String = "پاکسازی آرام و استراحت شبانه",
    val quizScore: Int = 0,
    val quizCompleted: Boolean = false
)

data class PlayerProfile(
    val schemaVersion: Int = LOCAL_SAVE_SCHEMA_VERSION,
    val profileId: String = UUID.randomUUID().toString(),
    val nickname: String,
    val mode: ProfileMode,
    val avatarStyle: AvatarStyle = AvatarStyle.POTTER_TEAL,
    val coins: Int,
    val startingGrantAwarded: Boolean = true,
    val inventory: List<String> = emptyList(), // purchased itemIds (immutable past purchases)
    val ledger: List<LedgerEntry> = emptyList(),
    val completedMissions: List<CompletedMissionRecord> = emptyList(),
    val episode: Int = 1, // 1, 2, 3
    val festivalCompleted: Boolean = false,
    val festivalChoiceItemId: String? = null,
    val stallUpgraded: Boolean = false,
    val tutorialStep: Int = 0, // 0..3, 4 = finished
    val recentMissionHistory: List<String> = emptyList(),
    val startedAtMs: Long = System.currentTimeMillis(),
    val lastPlayedAtMs: Long = System.currentTimeMillis(),
    val earnedTodayDateKey: String = "",
    val earnedTodayCoins: Int = 0,
    val personalCareNote: AdultPersonalCareNote = AdultPersonalCareNote(),
    val lastLocation: LocationId = LocationId.HOME
)

data class AppSettings(
    val apiBaseUrl: String = "",
    val muted: Boolean = false,
    val reduceMotion: Boolean = false,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.STANDARD
)

data class SaveEnvelope(
    val schemaVersion: Int = LOCAL_SAVE_SCHEMA_VERSION,
    val activeProfileId: String? = null,
    val profiles: List<PlayerProfile> = emptyList(),
    val settings: AppSettings = AppSettings()
)

enum class MissionVariant(
    val key: String,
    val missionType: String,
    val title: String,
    val subtitle: String,
    val bonusReward: Int,
    val blockedInRain: Boolean = false,
    val boostedInRain: Boolean = false,
    val untimed: Boolean = false
) {
    GARDEN_SAFE(
        key = "garden_safe",
        missionType = "garden",
        title = "مسیر امن باغچه",
        subtitle = "مسیر سنگ‌فرش هموار با پاداش پایه و بدون عجله.",
        bonusReward = 0,
        untimed = true
    ),
    GARDEN_SHORTCUT(
        key = "garden_shortcut",
        missionType = "garden",
        title = "مسیر کوتاه پل چوبی",
        subtitle = "مسیر تنگ‌تر با باد تند اما ۲۰ سکه پاداش بیشتر.",
        bonusReward = 20,
        blockedInRain = true
    ),
    WORKSHOP_TILES(
        key = "workshop_tiles",
        missionType = "workshop",
        title = "چیدمان کاشی فیروزه‌ای",
        subtitle = "الگوی کاشی‌ها را با دقت بچین؛ بدون فشار زمانی.",
        bonusReward = 0,
        untimed = true
    ),
    WORKSHOP_FLORAL_POTS(
        key = "workshop_floral_pots",
        missionType = "workshop",
        title = "سفارش گلدان‌های گل‌دار",
        subtitle = "چیدمان چندمرحله‌ای لعاب و گل (در باران +۲۵ سکه بیشتر).",
        bonusReward = 15,
        boostedInRain = true,
        untimed = true
    ),
    MARKET_EVENING(
        key = "market_evening",
        missionType = "market",
        title = "غرفهٔ عصرانهٔ همسایه‌ها",
        subtitle = "سفارش مشتری خیالی محله را از بین ساخته‌ها بچین.",
        bonusReward = 0,
        untimed = true
    ),
    MARKET_FESTIVAL(
        key = "market_festival",
        missionType = "market",
        title = "چیدمان ویژهٔ جشنواره",
        subtitle = "ترکیب سه‌تایی نمایشی برای مجوز و شب جشنواره.",
        bonusReward = 25,
        boostedInRain = true,
        untimed = true
    ),
    ROUTINE_CARE_TABLE(
        key = "routine_care_table",
        missionType = "routine",
        title = "روتین آرام میز چوبی",
        subtitle = "چرخاندن ظرف سه‌بعدی، باز کردن درِ شش‌ضلعی و روشن کردن چراغ میز.",
        bonusReward = 0,
        untimed = true
    )
}
