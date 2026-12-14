package com.example.data

import android.content.Context
import com.example.model.AdultPersonalCareNote
import com.example.model.AppSettings
import com.example.model.AvatarStyle
import com.example.model.CompletedMissionRecord
import com.example.model.GraphicsQuality
import com.example.model.LOCAL_SAVE_SCHEMA_VERSION
import com.example.model.LedgerEntry
import com.example.model.LocationId
import com.example.model.PlayerProfile
import com.example.model.ProfileMode
import com.example.model.SaveEnvelope
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

sealed class SaveLoadResult {
    data class Loaded(val envelope: SaveEnvelope) : SaveLoadResult()
    data class Corrupted(val reason: String, val hasBackup: Boolean) : SaveLoadResult()
}

class ProfileStorage(private val context: Context) {

    private val mainFile: File
        get() = File(context.filesDir, "shahr_kandoo_profiles.json")
    private val backupFile: File
        get() = File(context.filesDir, "shahr_kandoo_profiles.json.bak")
    private val tempFile: File
        get() = File(context.filesDir, "shahr_kandoo_profiles.json.tmp")

    fun load(): SaveLoadResult {
        if (!mainFile.exists()) {
            return SaveLoadResult.Loaded(SaveEnvelope())
        }
        return try {
            val raw = mainFile.readText()
            SaveLoadResult.Loaded(deserialize(raw))
        } catch (e: Exception) {
            SaveLoadResult.Corrupted(
                reason = "فایل ذخیرهٔ محلی آسیب دیده است (${e.javaClass.simpleName}).",
                hasBackup = backupFile.exists()
            )
        }
    }

    fun recoverFromBackup(): SaveEnvelope? {
        if (!backupFile.exists()) return null
        return runCatching {
            val env = deserialize(backupFile.readText())
            save(env)
            env
        }.getOrNull()
    }

    fun resetClean(): SaveEnvelope {
        runCatching { mainFile.delete() }
        runCatching { backupFile.delete() }
        val clean = SaveEnvelope()
        save(clean)
        return clean
    }

    fun save(envelope: SaveEnvelope) {
        val serialized = serialize(envelope).toString(2)
        val bytes = serialized.toByteArray(Charsets.UTF_8)
        if (mainFile.exists()) {
            runCatching { mainFile.copyTo(backupFile, overwrite = true) }
        }
        FileOutputStream(tempFile).use { fos ->
            fos.write(bytes)
            fos.flush()
            runCatching { fos.fd.sync() }
        }
        if (!tempFile.renameTo(mainFile)) {
            FileOutputStream(mainFile).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            tempFile.delete()
        }
    }

    /** Exposed for tests and transparent corruption simulation/recovery verification. */
    fun writeRawForTesting(rawContent: String) {
        mainFile.writeText(rawContent)
    }

    private fun serialize(env: SaveEnvelope): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", env.schemaVersion)
        root.put("activeProfileId", env.activeProfileId ?: JSONObject.NULL)

        val settingsObj = JSONObject()
        settingsObj.put("apiBaseUrl", env.settings.apiBaseUrl)
        settingsObj.put("muted", env.settings.muted)
        settingsObj.put("reduceMotion", env.settings.reduceMotion)
        settingsObj.put("graphicsQuality", env.settings.graphicsQuality.name)
        root.put("settings", settingsObj)

        val profilesArr = JSONArray()
        for (p in env.profiles) {
            val obj = JSONObject()
            obj.put("schemaVersion", p.schemaVersion)
            obj.put("profileId", p.profileId)
            obj.put("nickname", p.nickname)
            obj.put("mode", p.mode.name)
            obj.put("avatarStyle", p.avatarStyle.key)
            obj.put("coins", p.coins)
            obj.put("startingGrantAwarded", p.startingGrantAwarded)

            val invArr = JSONArray()
            p.inventory.forEach { invArr.put(it) }
            obj.put("inventory", invArr)

            val ledgerArr = JSONArray()
            for (l in p.ledger) {
                val lo = JSONObject()
                lo.put("txId", l.txId)
                lo.put("type", l.type)
                lo.put("amount", l.amount)
                lo.put("timestampMs", l.timestampMs)
                lo.put("note", l.note)
                lo.put("refId", l.refId)
                ledgerArr.put(lo)
            }
            obj.put("ledger", ledgerArr)

            val completedArr = JSONArray()
            for (c in p.completedMissions) {
                val co = JSONObject()
                co.put("runId", c.runId)
                co.put("missionId", c.missionId)
                co.put("missionType", c.missionType)
                co.put("variantKey", c.variantKey)
                co.put("startedAtMs", c.startedAtMs)
                co.put("endedAtMs", c.endedAtMs)
                co.put("lockedReward", c.lockedReward)
                co.put("awardedAmount", c.awardedAmount)
                completedArr.put(co)
            }
            obj.put("completedMissions", completedArr)

            obj.put("episode", p.episode)
            obj.put("festivalCompleted", p.festivalCompleted)
            obj.put("festivalChoiceItemId", p.festivalChoiceItemId ?: JSONObject.NULL)
            obj.put("stallUpgraded", p.stallUpgraded)
            obj.put("tutorialStep", p.tutorialStep)

            val recentArr = JSONArray()
            p.recentMissionHistory.forEach { recentArr.put(it) }
            obj.put("recentMissionHistory", recentArr)

            obj.put("startedAtMs", p.startedAtMs)
            obj.put("lastPlayedAtMs", p.lastPlayedAtMs)
            obj.put("earnedTodayDateKey", p.earnedTodayDateKey)
            obj.put("earnedTodayCoins", p.earnedTodayCoins)

            val pcObj = JSONObject()
            pcObj.put("morningGoal", p.personalCareNote.morningGoal)
            pcObj.put("eveningGoal", p.personalCareNote.eveningGoal)
            pcObj.put("quizScore", p.personalCareNote.quizScore)
            pcObj.put("quizCompleted", p.personalCareNote.quizCompleted)
            obj.put("personalCareNote", pcObj)
            obj.put("lastLocation", p.lastLocation.name)

            profilesArr.put(obj)
        }
        root.put("profiles", profilesArr)
        return root
    }

    private fun deserialize(raw: String): SaveEnvelope {
        val root = JSONObject(raw)
        val version = root.optInt("schemaVersion", -1)
        if (version != LOCAL_SAVE_SCHEMA_VERSION) {
            throw IllegalStateException("Unsupported save schema $version")
        }

        val activeId = if (root.isNull("activeProfileId")) null else root.optString("activeProfileId", "").ifEmpty { null }

        val sObj = root.optJSONObject("settings")
        val settings = if (sObj != null) {
            val gq = runCatching {
                GraphicsQuality.valueOf(sObj.optString("graphicsQuality", GraphicsQuality.STANDARD.name))
            }.getOrDefault(GraphicsQuality.STANDARD)
            AppSettings(
                apiBaseUrl = sObj.optString("apiBaseUrl", ""),
                muted = sObj.optBoolean("muted", false),
                reduceMotion = sObj.optBoolean("reduceMotion", false),
                graphicsQuality = gq
            )
        } else AppSettings()

        val profilesArr = root.getJSONArray("profiles")
        val profiles = mutableListOf<PlayerProfile>()
        for (i in 0 until profilesArr.length()) {
            val obj = profilesArr.getJSONObject(i)
            val mode = runCatching {
                ProfileMode.valueOf(obj.optString("mode", ProfileMode.FAMILY.name))
            }.getOrDefault(ProfileMode.FAMILY)

            val invArr = obj.optJSONArray("inventory") ?: JSONArray()
            val inv = (0 until invArr.length()).map { invArr.getString(it) }

            val ledgerArr = obj.optJSONArray("ledger") ?: JSONArray()
            val ledger = (0 until ledgerArr.length()).map { idx ->
                val lo = ledgerArr.getJSONObject(idx)
                LedgerEntry(
                    txId = lo.getString("txId"),
                    type = lo.getString("type"),
                    amount = lo.getInt("amount"),
                    timestampMs = lo.getLong("timestampMs"),
                    note = lo.optString("note", ""),
                    refId = lo.optString("refId", "")
                )
            }

            val compArr = obj.optJSONArray("completedMissions") ?: JSONArray()
            val completed = (0 until compArr.length()).map { idx ->
                val co = compArr.getJSONObject(idx)
                CompletedMissionRecord(
                    runId = co.getString("runId"),
                    missionId = co.getString("missionId"),
                    missionType = co.optString("missionType", "garden"),
                    variantKey = co.optString("variantKey", ""),
                    startedAtMs = co.getLong("startedAtMs"),
                    endedAtMs = co.getLong("endedAtMs"),
                    lockedReward = co.getInt("lockedReward"),
                    awardedAmount = co.getInt("awardedAmount")
                )
            }

            val recentArr = obj.optJSONArray("recentMissionHistory") ?: JSONArray()
            val recent = (0 until recentArr.length()).map { recentArr.getString(it) }

            val pcObj = obj.optJSONObject("personalCareNote")
            val personalCare = if (pcObj != null) {
                AdultPersonalCareNote(
                    morningGoal = pcObj.optString("morningGoal", "شستشوی ملایم و آبرسان روزانه"),
                    eveningGoal = pcObj.optString("eveningGoal", "پاکسازی آرام و استراحت شبانه"),
                    quizScore = pcObj.optInt("quizScore", 0),
                    quizCompleted = pcObj.optBoolean("quizCompleted", false)
                )
            } else AdultPersonalCareNote()

            profiles.add(
                PlayerProfile(
                    schemaVersion = obj.optInt("schemaVersion", LOCAL_SAVE_SCHEMA_VERSION),
                    profileId = obj.getString("profileId"),
                    nickname = obj.getString("nickname"),
                    mode = mode,
                    avatarStyle = AvatarStyle.fromKey(obj.optString("avatarStyle", "").ifEmpty { null }),
                    coins = obj.getInt("coins"),
                    startingGrantAwarded = obj.optBoolean("startingGrantAwarded", true),
                    inventory = inv,
                    ledger = ledger,
                    completedMissions = completed,
                    episode = obj.optInt("episode", 1).coerceIn(1, 3),
                    festivalCompleted = obj.optBoolean("festivalCompleted", false),
                    festivalChoiceItemId = if (obj.isNull("festivalChoiceItemId")) null else obj.optString("festivalChoiceItemId", "").ifEmpty { null },
                    stallUpgraded = obj.optBoolean("stallUpgraded", false),
                    tutorialStep = obj.optInt("tutorialStep", 0),
                    recentMissionHistory = recent,
                    startedAtMs = obj.optLong("startedAtMs", System.currentTimeMillis()),
                    lastPlayedAtMs = obj.optLong("lastPlayedAtMs", System.currentTimeMillis()),
                    earnedTodayDateKey = obj.optString("earnedTodayDateKey", ""),
                    earnedTodayCoins = obj.optInt("earnedTodayCoins", 0),
                    personalCareNote = personalCare,
                    lastLocation = runCatching {
                        LocationId.valueOf(obj.optString("lastLocation", LocationId.HOME.name))
                    }.getOrDefault(LocationId.HOME)
                )
            )
        }

        return SaveEnvelope(
            schemaVersion = version,
            activeProfileId = activeId,
            profiles = profiles,
            settings = settings
        )
    }
}
