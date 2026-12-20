package com.familycontrol.app.data

import android.content.Context
import android.content.SharedPreferences
import com.familycontrol.app.model.AllowedApp
import com.familycontrol.app.model.AuditEvent
import com.familycontrol.app.model.ChildPolicy
import com.familycontrol.app.model.SessionCheckpoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Interfejs lokalnego repozytorium danych (Room / SharedPreferences / DataStore).
 * Zapewnia separację domeny od mechanizmów składowania.
 */
interface LocalRepository {
    val policyFlow: StateFlow<ChildPolicy>
    val checkpointFlow: StateFlow<SessionCheckpoint>
    val allowedAppsFlow: StateFlow<List<AllowedApp>>
    val auditEventsFlow: StateFlow<List<AuditEvent>>

    fun init(context: Context)
    suspend fun saveCheckpoint(checkpoint: SessionCheckpoint)
    suspend fun updatePolicy(policy: ChildPolicy)
    suspend fun setAppAllowed(packageName: String, isAllowed: Boolean)
    suspend fun addCustomApp(app: AllowedApp)
    suspend fun syncDetectedInstalledApps(detectedApps: List<AllowedApp>)
    suspend fun logAuditEvent(eventType: String, details: String)
}

/**
 * Trwała implementacja repozytorium zabezpieczona SharedPreferences,
 * dzięki czemu dodane aplikacje, limity i statystyki nie znikają po restarcie urządzenia lub aplikacji.
 */
class InMemoryLocalRepository : LocalRepository {

    private var preferences: SharedPreferences? = null

    private val legacySamplePackages = setOf(
        "com.google.android.apps.youtube.kids",
        "org.scratchjr.android",
        "com.duolingo",
        "org.khankids.android",
        "com.android.chrome",
        "com.google.android.youtube"
    )

    private val legacySampleAuditDetails = setOf(
        "Usługa ochrony i licznik czasu uruchomione pomyślnie.",
        "Dziecko korzystało z aplikacji: YouTube Kids (21 min).",
        "Dziecko korzystało z aplikacji: ScratchJr (10 min).",
        "Aktywna polityka rodzicielska: limit pon-pt 60 min, sesja 30 min."
    )

    private val _policyFlow = MutableStateFlow(ChildPolicy())
    override val policyFlow: StateFlow<ChildPolicy> = _policyFlow.asStateFlow()

    private fun currentDayCode(): Long {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Europe/Warsaw"))
        val year = cal.get(java.util.Calendar.YEAR)
        val month = cal.get(java.util.Calendar.MONTH) + 1
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
        return (year * 10000 + month * 100 + day).toLong()
    }

    private val _checkpointFlow = MutableStateFlow(
        SessionCheckpoint(
            consumedSecondsToday = 0L,
            epochDayNumber = currentDayCode(),
            appUsageToday = emptyMap()
        )
    )
    override val checkpointFlow: StateFlow<SessionCheckpoint> = _checkpointFlow.asStateFlow()

    private val _allowedAppsFlow = MutableStateFlow<List<AllowedApp>>(emptyList())
    override val allowedAppsFlow: StateFlow<List<AllowedApp>> = _allowedAppsFlow.asStateFlow()

    private val _auditEventsFlow = MutableStateFlow<List<AuditEvent>>(emptyList())
    override val auditEventsFlow: StateFlow<List<AuditEvent>> = _auditEventsFlow.asStateFlow()

    override fun init(context: Context) {
        if (preferences != null) return
        val prefs = context.getSharedPreferences("family_control_prefs", Context.MODE_PRIVATE)
        preferences = prefs
        loadPersistedData(prefs)
    }

    private fun loadPersistedData(prefs: SharedPreferences) {
        try {
            val needsSampleCleanup = !prefs.getBoolean("migrated_remove_samples_v1", false)

            // 1. Wczytaj zapisaną listę aplikacji (z zachowaniem dodanych i włączonych przez rodzica)
            val appsJson = prefs.getString("allowed_apps_json", null)
            if (!appsJson.isNullOrBlank()) {
                val jsonArray = JSONArray(appsJson)
                val loaded = mutableListOf<AllowedApp>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val pkg = obj.getString("packageName")
                    if (needsSampleCleanup && pkg in legacySamplePackages) {
                        continue
                    }
                    loaded.add(
                        AllowedApp(
                            packageName = pkg,
                            displayName = obj.optString("displayName", pkg),
                            category = obj.optString("category", "Aplikacja"),
                            isEnabled = obj.optBoolean("isEnabled", false)
                        )
                    )
                }
                _allowedAppsFlow.value = loaded
                val enabled = loaded.filter { it.isEnabled }.map { it.packageName }.toSet()
                _policyFlow.value = _policyFlow.value.copy(allowedPackages = enabled)
                if (needsSampleCleanup) {
                    persistAllowedApps(loaded)
                }
            }

            // 2. Wczytaj zapisaną politykę rodzica (limity, próg ostrzeżenia, wiadomości lektora, bonusy)
            val policyJson = prefs.getString("child_policy_json", null)
            if (!policyJson.isNullOrBlank()) {
                val obj = JSONObject(policyJson)
                _policyFlow.value = _policyFlow.value.copy(
                    dailyLimitMinutesWeekday = obj.optInt("dailyLimitMinutesWeekday", 60),
                    dailyLimitMinutesWeekend = obj.optInt("dailyLimitMinutesWeekend", 120),
                    sessionLimitMinutes = obj.optInt("sessionLimitMinutes", 30),
                    warningThresholdMinutes = obj.optInt("warningThresholdMinutes", 3),
                    bonusMinutesToday = obj.optInt("bonusMinutesToday", 0),
                    isPausedByParent = obj.optBoolean("isPausedByParent", false),
                    voiceWarningMessage = obj.optString("voiceWarningMessage", _policyFlow.value.voiceWarningMessage),
                    voiceExpiredMessage = obj.optString("voiceExpiredMessage", _policyFlow.value.voiceExpiredMessage),
                    allowedPackages = _allowedAppsFlow.value.filter { it.isEnabled }.map { it.packageName }.toSet()
                )
            }

            // 3. Wczytaj punkt kontrolny dzisiejszego zużycia
            val checkpointJson = prefs.getString("session_checkpoint_json", null)
            if (!checkpointJson.isNullOrBlank()) {
                val obj = JSONObject(checkpointJson)
                var consumedSec = obj.optLong("consumedSecondsToday", 0L)
                var sessionSec = obj.optLong("sessionElapsedSeconds", 0L)
                val lastBootRealtime = obj.optLong("lastBootElapsedRealtime", 0L)
                val epochDay = obj.optLong("epochDayNumber", currentDayCode())
                val tamperSuspected = obj.optBoolean("isTamperSuspected", false)
                val savedTs = obj.optLong("lastSavedTimestamp", System.currentTimeMillis())
                val bonusMins = obj.optInt("bonusMinutesToday", 0)
                val bonusConsumedSec = obj.optLong("bonusSecondsConsumed", 0L)
                val pausedByParent = obj.optBoolean("isPausedByParent", false)

                val usageMap = mutableMapOf<String, Long>()
                val usageObj = obj.optJSONObject("appUsageToday")
                if (usageObj != null) {
                    val keys = usageObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        usageMap[key] = usageObj.getLong(key)
                    }
                }

                // Jednorazowe usunięcie przykładowego zużycia z poprzedniej wersji
                val isLegacySampleUsage = needsSampleCleanup &&
                    consumedSec == 2160L &&
                    usageMap["com.google.android.apps.youtube.kids"] == 1260L &&
                    usageMap["org.scratchjr.android"] == 600L &&
                    usageMap["com.duolingo"] == 300L
                if (isLegacySampleUsage) {
                    consumedSec = 0L
                    sessionSec = 0L
                    usageMap.clear()
                }

                val checkpoint = SessionCheckpoint(
                    consumedSecondsToday = consumedSec,
                    sessionElapsedSeconds = sessionSec,
                    lastBootElapsedRealtime = lastBootRealtime,
                    epochDayNumber = epochDay,
                    isTamperSuspected = tamperSuspected,
                    lastSavedTimestamp = savedTs,
                    appUsageToday = usageMap,
                    bonusMinutesToday = bonusMins,
                    bonusSecondsConsumed = bonusConsumedSec,
                    isPausedByParent = pausedByParent
                )
                _checkpointFlow.value = checkpoint
                if (isLegacySampleUsage) {
                    persistCheckpoint(checkpoint)
                }
            }

            // 4. Wczytaj rejestr audytu
            val auditJson = prefs.getString("audit_events_json", null)
            if (!auditJson.isNullOrBlank()) {
                val arr = JSONArray(auditJson)
                val events = mutableListOf<AuditEvent>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val details = obj.optString("details", "")
                    if (needsSampleCleanup && details in legacySampleAuditDetails) {
                        continue
                    }
                    events.add(
                        AuditEvent(
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            eventType = obj.optString("eventType", "EVENT"),
                            details = details
                        )
                    )
                }
                _auditEventsFlow.value = events
                if (needsSampleCleanup) {
                    persistAuditEvents(events)
                }
            }

            if (needsSampleCleanup) {
                prefs.edit().putBoolean("migrated_remove_samples_v1", true).apply()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun persistAllowedApps(apps: List<AllowedApp>) {
        val prefs = preferences ?: return
        try {
            val arr = JSONArray()
            for (app in apps) {
                val obj = JSONObject().apply {
                    put("packageName", app.packageName)
                    put("displayName", app.displayName)
                    put("category", app.category)
                    put("isEnabled", app.isEnabled)
                }
                arr.put(obj)
            }
            prefs.edit().putString("allowed_apps_json", arr.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun persistPolicy(policy: ChildPolicy) {
        val prefs = preferences ?: return
        try {
            val obj = JSONObject().apply {
                put("dailyLimitMinutesWeekday", policy.dailyLimitMinutesWeekday)
                put("dailyLimitMinutesWeekend", policy.dailyLimitMinutesWeekend)
                put("sessionLimitMinutes", policy.sessionLimitMinutes)
                put("warningThresholdMinutes", policy.warningThresholdMinutes)
                put("bonusMinutesToday", policy.bonusMinutesToday)
                put("isPausedByParent", policy.isPausedByParent)
                put("voiceWarningMessage", policy.voiceWarningMessage)
                put("voiceExpiredMessage", policy.voiceExpiredMessage)
            }
            prefs.edit().putString("child_policy_json", obj.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun persistCheckpoint(checkpoint: SessionCheckpoint) {
        val prefs = preferences ?: return
        try {
            val usageObj = JSONObject()
            for ((k, v) in checkpoint.appUsageToday) {
                usageObj.put(k, v)
            }
            val obj = JSONObject().apply {
                put("consumedSecondsToday", checkpoint.consumedSecondsToday)
                put("sessionElapsedSeconds", checkpoint.sessionElapsedSeconds)
                put("lastBootElapsedRealtime", checkpoint.lastBootElapsedRealtime)
                put("epochDayNumber", checkpoint.epochDayNumber)
                put("isTamperSuspected", checkpoint.isTamperSuspected)
                put("lastSavedTimestamp", checkpoint.lastSavedTimestamp)
                put("bonusMinutesToday", checkpoint.bonusMinutesToday)
                put("bonusSecondsConsumed", checkpoint.bonusSecondsConsumed)
                put("isPausedByParent", checkpoint.isPausedByParent)
                put("appUsageToday", usageObj)
            }
            prefs.edit().putString("session_checkpoint_json", obj.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun persistAuditEvents(events: List<AuditEvent>) {
        val prefs = preferences ?: return
        try {
            val arr = JSONArray()
            for (ev in events.take(100)) {
                val obj = JSONObject().apply {
                    put("timestamp", ev.timestamp)
                    put("eventType", ev.eventType)
                    put("details", ev.details)
                }
                arr.put(obj)
            }
            prefs.edit().putString("audit_events_json", arr.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun saveCheckpoint(checkpoint: SessionCheckpoint) {
        _checkpointFlow.value = checkpoint
        persistCheckpoint(checkpoint)
    }

    override suspend fun updatePolicy(policy: ChildPolicy) {
        _policyFlow.value = policy
        persistPolicy(policy)
    }

    override suspend fun setAppAllowed(packageName: String, isAllowed: Boolean) {
        val current = _allowedAppsFlow.value
        val updated = current.map {
            if (it.packageName == packageName) it.copy(isEnabled = isAllowed) else it
        }
        _allowedAppsFlow.value = updated
        persistAllowedApps(updated)
        val enabledPackages = updated.filter { it.isEnabled }.map { it.packageName }.toSet()
        val updatedPolicy = _policyFlow.value.copy(allowedPackages = enabledPackages)
        _policyFlow.value = updatedPolicy
        persistPolicy(updatedPolicy)
    }

    override suspend fun addCustomApp(app: AllowedApp) {
        val current = _allowedAppsFlow.value.toMutableList()
        val index = current.indexOfFirst { it.packageName == app.packageName }
        if (index >= 0) {
            current[index] = app.copy(isEnabled = true)
        } else {
            current.add(0, app.copy(isEnabled = true))
        }
        _allowedAppsFlow.value = current
        persistAllowedApps(current)
        val enabledPackages = current.filter { it.isEnabled }.map { it.packageName }.toSet()
        val updatedPolicy = _policyFlow.value.copy(allowedPackages = enabledPackages)
        _policyFlow.value = updatedPolicy
        persistPolicy(updatedPolicy)
    }

    override suspend fun syncDetectedInstalledApps(detectedApps: List<AllowedApp>) {
        val currentMap = _allowedAppsFlow.value.associateBy { it.packageName }
        val merged = mutableListOf<AllowedApp>()

        // 1. Dodaj wykryte aplikacje z urządzenia, bezwzględnie zachowując stan isEnabled z bazy
        for (detected in detectedApps) {
            val existing = currentMap[detected.packageName]
            if (existing != null) {
                // Jeśli rodzic wcześniej włączył aplikację lub nadał własną nazwę, zachowaj to!
                merged.add(existing.copy(displayName = if (existing.displayName.isNotBlank()) existing.displayName else detected.displayName))
            } else {
                merged.add(detected)
            }
        }

        // 2. Dodaj aplikacje z bazy (np. dodane ręcznie przez rodzica), których queryIntentActivities nie zwróciło
        for (curr in _allowedAppsFlow.value) {
            if (merged.none { it.packageName == curr.packageName }) {
                merged.add(curr)
            }
        }

        _allowedAppsFlow.value = merged
        persistAllowedApps(merged)
        val enabledPackages = merged.filter { it.isEnabled }.map { it.packageName }.toSet()
        val updatedPolicy = _policyFlow.value.copy(allowedPackages = enabledPackages)
        _policyFlow.value = updatedPolicy
        persistPolicy(updatedPolicy)
    }

    override suspend fun logAuditEvent(eventType: String, details: String) {
        val event = AuditEvent(eventType = eventType, details = details)
        val current = _auditEventsFlow.value.toMutableList()
        current.add(0, event)
        if (current.size > 100) current.removeAt(current.lastIndex)
        _auditEventsFlow.value = current
        persistAuditEvents(current)
    }
}
