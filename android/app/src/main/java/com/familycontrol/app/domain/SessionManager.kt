package com.familycontrol.app.domain

import android.content.Context
import com.familycontrol.app.data.InMemoryLocalRepository
import com.familycontrol.app.model.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Globalny menedżer sesji łączący repozytorium, silnik czasu i weryfikację PIN-u.
 * Zapewnia współdzielenie stanu pomiędzy MainActivity a SessionMonitorService,
 * dzięki czemu licznik działa nieprzerwanie podczas gry dziecka.
 */
object SessionManager {

    val repository = InMemoryLocalRepository()
    val pinSecurityManager = PinSecurityManager()
    lateinit var timerEngine: SessionTimerEngine

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var isInitialized = false

    var isActivityResumed: Boolean = false
    private var activePackageName: String? = null

    private val _currentState = MutableStateFlow(SessionState.ACTIVE)
    val currentState: StateFlow<SessionState> = _currentState.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(0L)
    val remainingSeconds: StateFlow<Long> = _remainingSeconds.asStateFlow()

    private val _appUsageToday = MutableStateFlow<Map<String, Long>>(emptyMap())
    val appUsageToday: StateFlow<Map<String, Long>> = _appUsageToday.asStateFlow()

    private val _isPausedByParent = MutableStateFlow(false)
    val isPausedByParent: StateFlow<Boolean> = _isPausedByParent.asStateFlow()

    fun setActiveAppPackage(packageName: String?) {
        activePackageName = packageName
    }

    fun getActiveAppPackage(): String? = activePackageName

    fun init(context: Context) {
        if (isInitialized) return

        repository.init(context.applicationContext)

        timerEngine = SessionTimerEngine(
            policy = repository.policyFlow.value,
            onCheckpointSave = { checkpoint ->
                scope.launch {
                    repository.saveCheckpoint(checkpoint)
                }
            }
        )

        // Załaduj stan z punktu kontrolnego repozytorium (odporność na restarty i stan początkowy)
        timerEngine.restoreFromCheckpoint(repository.checkpointFlow.value)
        _isPausedByParent.value = timerEngine.isPausedByParent()

        // Rozpoczęcie sesji dziecka
        timerEngine.startOrResumeSession()
        _currentState.value = timerEngine.getCurrentState()
        _remainingSeconds.value = timerEngine.getRemainingSeconds()
        _appUsageToday.value = timerEngine.getAppUsageToday()

        // Obserwacja zmian polityki rodzica
        scope.launch {
            repository.policyFlow.collect { newPolicy ->
                timerEngine.updatePolicy(newPolicy)
                _currentState.value = timerEngine.getCurrentState()
                _remainingSeconds.value = timerEngine.getRemainingSeconds()
                _isPausedByParent.value = timerEngine.isPausedByParent()
            }
        }

        isInitialized = true
    }

    /**
     * Odliczanie jednej sekundy czasu ekranowego.
     * Wywoływane przez działający w tle SessionMonitorService.
     */
    fun tick(): SessionState {
        if (!isInitialized) return SessionState.ACTIVE
        val state = timerEngine.tick(activePackageName)
        _currentState.value = state
        _remainingSeconds.value = timerEngine.getRemainingSeconds()
        _appUsageToday.value = timerEngine.getAppUsageToday()
        return state
    }

    fun setPausedByParent(paused: Boolean) {
        if (!isInitialized) return
        timerEngine.setPausedByParent(paused)
        _isPausedByParent.value = paused
        val currentPolicy = repository.policyFlow.value
        scope.launch {
            repository.updatePolicy(currentPolicy.copy(isPausedByParent = paused))
        }
    }

    fun grantBonusMinutes(minutes: Int) {
        if (!isInitialized) return
        timerEngine.grantBonusMinutes(minutes)
        timerEngine.startOrResumeSession()
        _currentState.value = timerEngine.getCurrentState()
        _remainingSeconds.value = timerEngine.getRemainingSeconds()
        // Synchronizacja z repozytorium polityki
        val currentPolicy = repository.policyFlow.value
        scope.launch {
            repository.updatePolicy(currentPolicy.copy(bonusMinutesToday = timerEngine.getBonusMinutesToday()))
        }
    }

    fun setBonusMinutesToday(minutes: Int) {
        if (!isInitialized) return
        timerEngine.setBonusMinutesToday(minutes)
        timerEngine.startOrResumeSession()
        _currentState.value = timerEngine.getCurrentState()
        _remainingSeconds.value = timerEngine.getRemainingSeconds()
        // Synchronizacja z repozytorium polityki
        val currentPolicy = repository.policyFlow.value
        scope.launch {
            repository.updatePolicy(currentPolicy.copy(bonusMinutesToday = timerEngine.getBonusMinutesToday()))
        }
    }

    fun getBonusMinutesToday(): Int {
        if (!isInitialized) return 0
        return timerEngine.getBonusMinutesToday()
    }

    fun unlockParentMode() {
        if (!isInitialized) return
        timerEngine.unlockParentMode()
        _currentState.value = timerEngine.getCurrentState()
    }

    fun exitParentModeToKids() {
        if (!isInitialized) return
        timerEngine.exitParentModeToKids()
        _currentState.value = timerEngine.getCurrentState()
        _remainingSeconds.value = timerEngine.getRemainingSeconds()
    }

    fun getConsumedSecondsToday(): Long {
        if (!isInitialized) return 0L
        return timerEngine.getConsumedSecondsToday()
    }

    fun getAppUsageToday(): Map<String, Long> {
        if (!isInitialized) return emptyMap()
        return timerEngine.getAppUsageToday()
    }

    fun recordManualAppUsage(packageName: String, seconds: Long) {
        if (!isInitialized) return
        timerEngine.recordManualAppUsage(packageName, seconds)
        _appUsageToday.value = timerEngine.getAppUsageToday()
    }
}
