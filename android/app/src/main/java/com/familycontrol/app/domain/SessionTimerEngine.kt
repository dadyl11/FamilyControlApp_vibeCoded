package com.familycontrol.app.domain

import com.familycontrol.app.model.ChildPolicy
import com.familycontrol.app.model.SessionCheckpoint
import com.familycontrol.app.model.SessionState
import java.util.Calendar

/**
 * Silnik odmierzania czasu sesji i limitów dziennych.
 * Odporny na manipulacje zegarem systemowym dzięki wykorzystaniu czasu monotonicznego.
 */
class SessionTimerEngine(
    private var policy: ChildPolicy = ChildPolicy(),
    private val monotonicClock: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val wallClock: () -> Long = { System.currentTimeMillis() },
    private val onCheckpointSave: (SessionCheckpoint) -> Unit = {}
) {
    private var state: SessionState = SessionState.ACTIVE

    // Skonsumowane sekundy w bieżącym dniu
    private var consumedSecondsToday: Long = 0L

    // Czas trwania bieżącej sesji w sekundach
    private var sessionElapsedSeconds: Long = 0L

    // Zużycie czasu w bieżącym dniu w podziale na pakiety aplikacji (np. "com.duolingo" -> 600s)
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

    // Ostatni znany dzień w formacie YYYYMMDD
    private var currentDayCode: Int = calculateDayCode(wallClock())

    companion object {
        const val CHECKPOINT_INTERVAL_MILLIS = 30_000L // Zapis co 30 sekund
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
            isPausedByParent = checkpoint.isPausedByParent
            appUsageToday.clear()
            appUsageToday.putAll(checkpoint.appUsageToday)
        } else {
            // Nowy dzień - zerujemy zużycie dzienne, sesyjne, bonusy oraz czas w aplikacjach
            consumedSecondsToday = 0L
            sessionElapsedSeconds = 0L
            bonusMinutesToday = 0
            isPausedByParent = false
            appUsageToday.clear()
            currentDayCode = nowDayCode
        }
        isTamperFlagged = checkpoint.isTamperSuspected
        lastMonotonicMark = monotonicClock()
        lastCheckpointMark = lastMonotonicMark
        evaluateState()
    }

    /**
     * Uruchomienie lub wznowienie sesji dziecka (np. onResume launchera).
     */
    fun startOrResumeSession() {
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
        if (!isSessionActive || state == SessionState.TIME_EXPIRED || state == SessionState.PARENT_MODE) {
            return state
        }

        val nowMonotonic = monotonicClock()
        val deltaMillis = nowMonotonic - lastMonotonicMark

        // Czas odliczamy wyłącznie wtedy, gdy otwarta jest konkretna gra/aplikacja i rodzic nie włączył pauzy
        if (activePackage.isNullOrBlank() || isPausedByParent) {
            // Dziecko przebywa na pulpicie launchera lub rodzic wstrzymał czas:
            // przesuwamy znacznik czasu, aby uniknąć skoku czasu po późniejszym otwarciu gry
            lastMonotonicMark = nowMonotonic
            return state
        }

        if (deltaMillis >= 1000L) {
            val deltaSeconds = deltaMillis / 1000L
            consumedSecondsToday += deltaSeconds
            sessionElapsedSeconds += deltaSeconds
            lastMonotonicMark += deltaSeconds * 1000L

            // Rejestracja czasu dla aktualnie otwartej gry / aplikacji
            val currentAppTime = appUsageToday[activePackage] ?: 0L
            appUsageToday[activePackage] = currentAppTime + deltaSeconds

            // Sprawdzenie zmiany dnia
            val today = calculateDayCode(wallClock())
            if (today != currentDayCode) {
                // Jeśli zmiana dnia nastąpiła naturalnie, resetujemy limit, bonusy i statystyki dzienne
                consumedSecondsToday = 0L
                sessionElapsedSeconds = 0L
                bonusMinutesToday = 0
                appUsageToday.clear()
                currentDayCode = today
            }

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
     * Zwraca całkowity limit w sekundach dla dzisiejszego dnia (uwzględniając bazowy limit oraz przyznane przez rodzica premie).
     */
    fun getTodayDailyLimitSeconds(): Long {
        val calendar = Calendar.getInstance().apply { timeInMillis = wallClock() }
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val isWeekend = (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY)
        val baseLimitMinutes = if (isWeekend) policy.dailyLimitMinutesWeekend else policy.dailyLimitMinutesWeekday
        val totalMinutes = baseLimitMinutes + bonusMinutesToday
        return totalMinutes * 60L
    }

    fun getSessionLimitSeconds(): Long = (policy.sessionLimitMinutes + bonusMinutesToday) * 60L

    fun getBonusMinutesToday(): Int = bonusMinutesToday

    /**
     * Zwraca pozostały czas (mniejszy z limitu dziennego i limitu sesji).
     */
    fun getRemainingSeconds(): Long {
        val remainingDaily = (getTodayDailyLimitSeconds() - consumedSecondsToday).coerceAtLeast(0L)
        val remainingSession = (getSessionLimitSeconds() - sessionElapsedSeconds).coerceAtLeast(0L)
        return minOf(remainingDaily, remainingSession)
    }

    fun getCurrentState(): SessionState = state

    fun getConsumedSecondsToday(): Long = consumedSecondsToday

    fun getSessionElapsedSeconds(): Long = sessionElapsedSeconds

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
        pauseSession()
        state = SessionState.PARENT_MODE
    }

    fun exitParentModeToKids() {
        state = SessionState.ACTIVE
        startOrResumeSession()
    }

    /**
     * Przyznanie lub odjęcie dodatkowego czasu przez rodzica (np. +1 min, -1 min, +15 min).
     * Zwiększa lub zmniejsza łączny limit dzienny (oraz sesyjny) o podaną liczbę minut.
     * Wartość premii nie może spaść poniżej 0.
     */
    fun grantBonusMinutes(minutes: Int) {
        bonusMinutesToday = (bonusMinutesToday + minutes).coerceAtLeast(0)
        lastMonotonicMark = monotonicClock()
        isSessionActive = true
        evaluateState()
        triggerCheckpoint()
    }

    /**
     * Bezpośrednie ustawienie łącznego czasu premii w minutach (np. wpisanie dokładnej liczby godzin i minut).
     */
    fun setBonusMinutesToday(minutes: Int) {
        bonusMinutesToday = minutes.coerceAtLeast(0)
        lastMonotonicMark = monotonicClock()
        isSessionActive = true
        evaluateState()
        triggerCheckpoint()
    }

    fun setPausedByParent(paused: Boolean) {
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
            isPausedByParent = isPausedByParent
        )
        onCheckpointSave(checkpoint)
    }

    private fun calculateDayCode(epochMillis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return year * 10000 + month * 100 + day
    }
}
