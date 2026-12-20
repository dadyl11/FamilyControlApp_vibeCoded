package com.familycontrol.app.domain

import com.familycontrol.app.model.ChildPolicy
import com.familycontrol.app.model.SessionCheckpoint
import com.familycontrol.app.model.SessionState
import java.util.Calendar
import java.util.TimeZone

/**
 * Silnik odmierzania czasu sesji i limitów dziennych.
 * - Reset dobowy o 00:00 czasu polskiego (Europe/Warsaw) niezależnie od stanu aplikacji.
 * - Premia czasowa stanowi osobną pulę, która omija limit pojedynczej sesji,
 *   nadal jednak wlicza się do łącznego bilansu dziennego.
 * - Odporny na manipulacje zegarem systemowym dzięki wykorzystaniu czasu monotonicznego.
 */
class SessionTimerEngine(
    private var policy: ChildPolicy = ChildPolicy(),
    private val monotonicClock: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val wallClock: () -> Long = { System.currentTimeMillis() },
    private val onCheckpointSave: (SessionCheckpoint) -> Unit = {},
    private val onDayRollover: () -> Unit = {}
) {
    private var state: SessionState = SessionState.ACTIVE

    // Skonsumowane sekundy w bieżącym dniu (bazowe + premia)
    private var consumedSecondsToday: Long = 0L

    // Czas trwania bieżącej sesji w ramach limitu pojedynczej sesji (zerowany po wyjściu z gry)
    private var sessionElapsedSeconds: Long = 0L

    // Zużyte sekundy z puli premii w bieżącym dniu
    private var bonusSecondsConsumed: Long = 0L

    // Zużycie czasu w bieżącym dniu w podziale na pakiety aplikacji
    private val appUsageToday: MutableMap<String, Long> = mutableMapOf()

    // Ostatni punkt pomiarowy monotoniczny
    private var lastMonotonicMark: Long = 0L

    // Znacznik monotoniczny ostatniego zapisu checkpointu
    private var lastCheckpointMark: Long = 0L

    // Czy licznik sesji aktualnie bije
    private var isSessionActive: Boolean = false

    // Wykryta anomalia zegara
    private var isTamperFlagged: Boolean = false

    // Dodatkowy czas (premia) przyznany dzisiaj przez rodzica w minutach
    private var bonusMinutesToday: Int = policy.bonusMinutesToday

    // Czy rodzic ręcznie wstrzymał odliczanie czasu (pauza PIN)
    private var isPausedByParent: Boolean = policy.isPausedByParent

    // Ostatni znany dzień w strefie Europe/Warsaw w formacie YYYYMMDD
    private var currentDayCode: Int = calculateDayCode(wallClock())

    companion object {
        const val CHECKPOINT_INTERVAL_MILLIS = 30_000L // Zapis co 30 sekund
        val WARSAW_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Europe/Warsaw")
    }

    /**
     * Inicjalizacja stanu z trwałego magazynu (np. po restarcie urządzenia).
     */
    fun restoreFromCheckpoint(checkpoint: SessionCheckpoint) {
        val nowDayCode = calculateDayCode(wallClock())
        if (nowDayCode == checkpoint.epochDayNumber.toInt()) {
            consumedSecondsToday = checkpoint.consumedSecondsToday
            sessionElapsedSeconds = checkpoint.sessionElapsedSeconds
            bonusMinutesToday = checkpoint.bonusMinutesToday
            bonusSecondsConsumed = checkpoint.bonusSecondsConsumed.coerceIn(0L, bonusMinutesToday * 60L)
            isPausedByParent = checkpoint.isPausedByParent
            appUsageToday.clear()
            appUsageToday.putAll(checkpoint.appUsageToday)
            currentDayCode = nowDayCode
            isTamperFlagged = checkpoint.isTamperSuspected
            lastMonotonicMark = monotonicClock()
            lastCheckpointMark = lastMonotonicMark
            evaluateState()
        } else {
            // Nowy dzień wg czasu polskiego - zerujemy zużycie, sesję, bonusy, pauzę i statystyki
            currentDayCode = nowDayCode
            isTamperFlagged = checkpoint.isTamperSuspected
            performDayReset(newDayCode = nowDayCode)
        }
    }

    /**
     * Sprawdza, czy minęła północ czasu polskiego (Europe/Warsaw) i w razie potrzeby resetuje liczniki.
     * Zwraca true, jeśli nastąpił reset dobowy.
     */
    fun checkAndPerformDayRolloverIfNeeded(): Boolean {
        val today = calculateDayCode(wallClock())
        if (today != currentDayCode) {
            performDayReset(newDayCode = today)
            return true
        }
        return false
    }

    private fun performDayReset(newDayCode: Int) {
        consumedSecondsToday = 0L
        sessionElapsedSeconds = 0L
        bonusMinutesToday = 0
        bonusSecondsConsumed = 0L
        isPausedByParent = false
        appUsageToday.clear()
        currentDayCode = newDayCode
        lastMonotonicMark = monotonicClock()
        lastCheckpointMark = lastMonotonicMark
        evaluateState()
        triggerCheckpoint()
        onDayRollover()
    }

    /**
     * Zeruje licznik bieżącej pojedynczej sesji (wywoływane po wyjściu z gry na pulpit dziecka).
     */
    fun resetCurrentSession() {
        checkAndPerformDayRolloverIfNeeded()
        if (sessionElapsedSeconds > 0L) {
            sessionElapsedSeconds = 0L
            lastMonotonicMark = monotonicClock()
            evaluateState()
            triggerCheckpoint()
        }
    }

    /**
     * Uruchomienie lub wznowienie sesji dziecka (np. onResume launchera).
     */
    fun startOrResumeSession() {
        checkAndPerformDayRolloverIfNeeded()
        val remaining = getRemainingSeconds()
        if (remaining <= 0L) {
            state = SessionState.TIME_EXPIRED
            isSessionActive = false
            return
        }

        val nowMonotonic = monotonicClock()
        lastMonotonicMark = nowMonotonic
        lastCheckpointMark = nowMonotonic
        isSessionActive = true
        evaluateState()
    }

    /**
     * Wstrzymanie naliczania (np. onPause launchera przy przejściu rodzica).
     */
    fun pauseSession() {
        if (!isSessionActive) return
        tick() // dopisz zaległy czas
        isSessionActive = false
        triggerCheckpoint()
    }

    /**
     * Główny cykl aktualizacji zegara (wywoływany co 1 sekundę przez coroutine lub timer).
     * @param activePackage Identyfikator pakietu aktualnie otwartej aplikacji/gry (lub null/pulpit)
     */
    fun tick(activePackage: String? = null): SessionState {
        // Reset o północy czasu polskiego musi wykonać się niezależnie od pauzy, pulpitu czy stanu TIME_EXPIRED
        checkAndPerformDayRolloverIfNeeded()

        if (!isSessionActive || state == SessionState.TIME_EXPIRED || state == SessionState.PARENT_MODE) {
            return state
        }

        val nowMonotonic = monotonicClock()
        val deltaMillis = nowMonotonic - lastMonotonicMark

        // Czas odliczamy wyłącznie wtedy, gdy otwarta jest konkretna gra/aplikacja i rodzic nie włączył pauzy
        if (activePackage.isNullOrBlank() || isPausedByParent) {
            lastMonotonicMark = nowMonotonic
            return state
        }

        if (deltaMillis >= 1000L) {
            val deltaSeconds = deltaMillis / 1000L
            consumedSecondsToday += deltaSeconds

            // Model dwóch pul: najpierw schodzi czas pojedynczej sesji bazowej, a po jej wyczerpaniu niezależna pula premii
            val remainingBaseBefore = (getSessionLimitSeconds() - sessionElapsedSeconds).coerceAtLeast(0L)
            val fromBaseSession = minOf(deltaSeconds, remainingBaseBefore)
            sessionElapsedSeconds += fromBaseSession

            val overflowIntoBonus = deltaSeconds - fromBaseSession
            if (overflowIntoBonus > 0L) {
                val maxBonusSeconds = bonusMinutesToday * 60L
                bonusSecondsConsumed = (bonusSecondsConsumed + overflowIntoBonus).coerceAtMost(maxBonusSeconds)
            }

            lastMonotonicMark += deltaSeconds * 1000L

            // Rejestracja czasu dla aktualnie otwartej gry / aplikacji
            val currentAppTime = appUsageToday[activePackage] ?: 0L
            appUsageToday[activePackage] = currentAppTime + deltaSeconds

            // Sprawdzenie czy minął interwał zapisu punktu kontrolnego
            if (nowMonotonic - lastCheckpointMark >= CHECKPOINT_INTERVAL_MILLIS) {
                triggerCheckpoint()
                lastCheckpointMark = nowMonotonic
            }

            evaluateState()
        }

        return state
    }

    /**
     * Sprawdza, czy bieżący dzień w strefie Europe/Warsaw to weekend (sobota lub niedziela).
     */
    fun isWeekendToday(): Boolean {
        val calendar = Calendar.getInstance(WARSAW_TIME_ZONE).apply { timeInMillis = wallClock() }
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        return dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
    }

    /**
     * Zwraca bazowy limit dzienny (bez premii) w sekundach dla dzisiejszego dnia wg czasu polskiego.
     */
    fun getBaseDailyLimitSeconds(): Long {
        val baseLimitMinutes = if (isWeekendToday()) policy.dailyLimitMinutesWeekend else policy.dailyLimitMinutesWeekday
        return baseLimitMinutes * 60L
    }

    /**
     * Zwraca całkowity limit w sekundach dla dzisiejszego dnia (bazowy + przyznana premia).
     */
    fun getTodayDailyLimitSeconds(): Long = getBaseDailyLimitSeconds() + bonusMinutesToday * 60L

    /**
     * Zwraca limit pojedynczej sesji bazowej w sekundach (premia jest rozliczana niezależnie i omija ten limit).
     */
    fun getSessionLimitSeconds(): Long = policy.sessionLimitMinutes * 60L

    fun getBonusMinutesToday(): Int = bonusMinutesToday

    fun getBonusSecondsConsumed(): Long = bonusSecondsConsumed

    fun getRemainingBonusSeconds(): Long = (bonusMinutesToday * 60L - bonusSecondsConsumed).coerceAtLeast(0L)

    fun getRemainingDailySeconds(): Long = (getTodayDailyLimitSeconds() - consumedSecondsToday).coerceAtLeast(0L)

    fun getRemainingBaseSessionSeconds(): Long = (getSessionLimitSeconds() - sessionElapsedSeconds).coerceAtLeast(0L)

    /**
     * Zwraca pozostały czas widoczny dla dziecka:
     * ograniczony łącznym limitem dziennym (bazowy + premia) oraz sumą pozostałej sesji bazowej i pozostałej premii.
     */
    fun getRemainingSeconds(): Long {
        val remainingDaily = getRemainingDailySeconds()
        val remainingBaseSession = getRemainingBaseSessionSeconds()
        val remainingBonus = getRemainingBonusSeconds()
        return minOf(remainingDaily, remainingBaseSession + remainingBonus)
    }

    fun getCurrentState(): SessionState = state

    fun getConsumedSecondsToday(): Long = consumedSecondsToday

    fun getSessionElapsedSeconds(): Long = sessionElapsedSeconds

    fun getCurrentDayCode(): Int = currentDayCode

    /**
     * Zwraca mapę czasu zużytego dziś przez poszczególne gry i aplikacje (w sekundach).
     */
    fun getAppUsageToday(): Map<String, Long> = appUsageToday.toMap()

    fun recordManualAppUsage(packageName: String, seconds: Long) {
        val curr = appUsageToday[packageName] ?: 0L
        appUsageToday[packageName] = curr + seconds
    }

    fun isTamperDetected(): Boolean = isTamperFlagged

    fun updatePolicy(newPolicy: ChildPolicy) {
        policy = newPolicy
        evaluateState()
    }

    fun unlockParentMode() {
        checkAndPerformDayRolloverIfNeeded()
        pauseSession()
        state = SessionState.PARENT_MODE
    }

    fun exitParentModeToKids() {
        checkAndPerformDayRolloverIfNeeded()
        sessionElapsedSeconds = 0L
        state = SessionState.ACTIVE
        startOrResumeSession()
    }

    /**
     * Przyznanie lub odjęcie dodatkowego czasu przez rodzica (np. +1 min, -1 min, +15 min).
     * Premia zwiększa łączny limit dzienny oraz niezależną pulę premii (omijającą limit sesji).
     */
    fun grantBonusMinutes(minutes: Int) {
        checkAndPerformDayRolloverIfNeeded()
        bonusMinutesToday = (bonusMinutesToday + minutes).coerceAtLeast(0)
        bonusSecondsConsumed = bonusSecondsConsumed.coerceAtMost(bonusMinutesToday * 60L)
        lastMonotonicMark = monotonicClock()
        evaluateState()
        triggerCheckpoint()
    }

    /**
     * Bezpośrednie ustawienie łącznego czasu premii w minutach (np. wpisanie dokładnej liczby godzin i minut).
     */
    fun setBonusMinutesToday(minutes: Int) {
        checkAndPerformDayRolloverIfNeeded()
        bonusMinutesToday = minutes.coerceAtLeast(0)
        bonusSecondsConsumed = bonusSecondsConsumed.coerceAtMost(bonusMinutesToday * 60L)
        lastMonotonicMark = monotonicClock()
        evaluateState()
        triggerCheckpoint()
    }

    fun setPausedByParent(paused: Boolean) {
        checkAndPerformDayRolloverIfNeeded()
        isPausedByParent = paused
        lastMonotonicMark = monotonicClock()
        triggerCheckpoint()
    }

    fun isPausedByParent(): Boolean = isPausedByParent

    private fun evaluateState() {
        val remaining = getRemainingSeconds()
        val warningSec = policy.warningThresholdMinutes * 60L

        state = when {
            state == SessionState.PARENT_MODE -> SessionState.PARENT_MODE
            remaining <= 0L -> {
                isSessionActive = false
                triggerCheckpoint()
                SessionState.TIME_EXPIRED
            }
            remaining <= warningSec -> {
                isSessionActive = true
                SessionState.WARNING
            }
            else -> {
                isSessionActive = true
                SessionState.ACTIVE
            }
        }
    }

    private fun triggerCheckpoint() {
        val checkpoint = SessionCheckpoint(
            consumedSecondsToday = consumedSecondsToday,
            sessionElapsedSeconds = sessionElapsedSeconds,
            lastBootElapsedRealtime = monotonicClock(),
            epochDayNumber = currentDayCode.toLong(),
            isTamperSuspected = isTamperFlagged,
            lastSavedTimestamp = wallClock(),
            appUsageToday = appUsageToday.toMap(),
            bonusMinutesToday = bonusMinutesToday,
            bonusSecondsConsumed = bonusSecondsConsumed,
            isPausedByParent = isPausedByParent
        )
        onCheckpointSave(checkpoint)
    }

    private fun calculateDayCode(epochMillis: Long): Int {
        val cal = Calendar.getInstance(WARSAW_TIME_ZONE).apply { timeInMillis = epochMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return year * 10000 + month * 100 + day
    }
}
