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

    private val _consumedSecondsToday = MutableStateFlow(0L)
    val consumedSecondsToday: StateFlow<Long> = _consumedSecondsToday.asStateFlow()

    private val _remainingBonusSeconds = MutableStateFlow(0L)
    val remainingBonusSeconds: StateFlow<Long> = _remainingBonusSeconds.asStateFlow()

    private val _remainingDailySeconds = MutableStateFlow(0L)
    val remainingDailySeconds: StateFlow<Long> = _remainingDailySeconds.asStateFlow()

    private val _dailyLimitSecondsToday = MutableStateFlow(0L)
    val dailyLimitSecondsToday: StateFlow<Long> = _dailyLimitSecondsToday.asStateFlow()

    private val _isWeekendToday = MutableStateFlow(false)
    val isWeekendToday: StateFlow<Boolean> = _isWeekendToday.asStateFlow()

    private val _appUsageToday = MutableStateFlow<Map<String, Long>>(emptyMap())
    val appUsageToday: StateFlow<Map<String, Long>> = _appUsageToday.asStateFlow()

    private val _isPausedByParent = MutableStateFlow(false)
    val isPausedByParent: StateFlow<Boolean> = _isPausedByParent.asStateFlow()

    private fun syncDisplayFlows() {
        if (!::timerEngine.isInitialized) return
        _currentState.value = timerEngine.getCurrentState()
        _remainingSeconds.value = timerEngine.getRemainingSeconds()
        _consumedSecondsToday.value = timerEngine.getConsumedSecondsToday()
        _remainingBonusSeconds.value = timerEngine.getRemainingBonusSeconds()
        _remainingDailySeconds.value = timerEngine.getRemainingDailySeconds()
        _dailyLimitSecondsToday.value = timerEngine.getTodayDailyLimitSeconds()
        _isWeekendToday.value = timerEngine.isWeekendToday()
        _appUsageToday.value = timerEngine.getAppUsageToday()
        _isPausedByParent.value = timerEngine.isPausedByParent()
    }

    fun setActiveAppPackage(packageName: String?) {
        val previous = activePackageName
        activePackageName = packageName
        if (isInitialized && !previous.isNullOrBlank() && packageName.isNullOrBlank()) {
            // Dziecko wyszło z gry na pulpit Kącika Dziecka -> licznik pojedynczej sesji nalicza się od nowa
            timerEngine.resetCurrentSession()
            syncDisplayFlows()
        }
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
            },
            onDayRollover = {
                scope.launch {
                    val currentPolicy = repository.policyFlow.value
                    if (currentPolicy.bonusMinutesToday != 0 || currentPolicy.isPausedByParent) {
                        repository.updatePolicy(
                            currentPolicy.copy(
                                bonusMinutesToday = 0,
                                isPausedByParent = false
                            )
                        )
                    }
                    repository.logAuditEvent(
                        "DAY_ROLLOVER",
                        "Reset dobowy po północy czasu polskiego (Europe/Warsaw). Liczniki, sesja i premie wyzerowane."
                    )
                    syncDisplayFlows()
                }
            }
        )

        // Załaduj stan z punktu kontrolnego repozytorium (odporność na restarty i stan początkowy)
        timerEngine.restoreFromCheckpoint(repository.checkpointFlow.value)

        // Rozpoczęcie sesji dziecka
        timerEngine.startOrResumeSession()
        syncDisplayFlows()

        // Obserwacja zmian polityki rodzica
        scope.launch {
            repository.policyFlow.collect { newPolicy ->
                timerEngine.updatePolicy(newPolicy)
                syncDisplayFlows()
            }
        }

        isInitialized = true
    }

    /**
     * Sprawdza reset o północy czasu polskiego nawet gdy ekran jest wyłączony lub aktywny jest tryb rodzica.
     */
    fun checkDayRollover(): Boolean {
        if (!isInitialized) return false
        val didRollover = timerEngine.checkAndPerformDayRolloverIfNeeded()
        if (didRollover) {
            syncDisplayFlows()
        }
        return didRollover
    }

    /**
     * Odliczanie jednej sekundy czasu ekranowego.
     * Wywoływane przez działający w tle SessionMonitorService.
     */
    fun tick(): SessionState {
        if (!isInitialized) return SessionState.ACTIVE
        val state = timerEngine.tick(activePackageName)
        syncDisplayFlows()
        return state
    }

    fun setPausedByParent(paused: Boolean) {
        if (!isInitialized) return
        timerEngine.setPausedByParent(paused)
        syncDisplayFlows()
        val currentPolicy = repository.policyFlow.value
        scope.launch {
            repository.updatePolicy(currentPolicy.copy(isPausedByParent = paused))
        }
    }

    fun grantBonusMinutes(minutes: Int) {
        if (!isInitialized) return
        timerEngine.grantBonusMinutes(minutes)
        if (timerEngine.getCurrentState() != SessionState.PARENT_MODE) {
            timerEngine.startOrResumeSession()
        }
        syncDisplayFlows()
        val currentPolicy = repository.policyFlow.value
        scope.launch {
            repository.updatePolicy(currentPolicy.copy(bonusMinutesToday = timerEngine.getBonusMinutesToday()))
        }
    }

    fun setBonusMinutesToday(minutes: Int) {
        if (!isInitialized) return
        timerEngine.setBonusMinutesToday(minutes)
        if (timerEngine.getCurrentState() != SessionState.PARENT_MODE) {
            timerEngine.startOrResumeSession()
        }
        syncDisplayFlows()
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
        syncDisplayFlows()
    }

    fun exitParentModeToKids() {
        if (!isInitialized) return
        timerEngine.exitParentModeToKids()
        syncDisplayFlows()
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
        syncDisplayFlows()
    }
}
