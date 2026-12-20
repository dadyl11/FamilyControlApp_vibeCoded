package com.familycontrol.app

import com.familycontrol.app.domain.SessionTimerEngine
import com.familycontrol.app.model.ChildPolicy
import com.familycontrol.app.model.SessionCheckpoint
import com.familycontrol.app.model.SessionState
import org.junit.Assert.*
import org.junit.Test

class SessionTimerEngineTest {

    @Test
    fun `test monotonic countdown reduces remaining time regardless of wall clock`() {
        var monotonicTime = 100_000L
        var wallTime = 1700000000000L

        val policy = ChildPolicy(
            dailyLimitMinutesWeekday = 30,
            sessionLimitMinutes = 30,
            warningThresholdMinutes = 5
        )

        val engine = SessionTimerEngine(
            policy = policy,
            monotonicClock = { monotonicTime },
            wallClock = { wallTime }
        )

        engine.startOrResumeSession()
        assertEquals(SessionState.ACTIVE, engine.getCurrentState())
        val initialRemaining = engine.getRemainingSeconds()
        assertEquals(30 * 60L, initialRemaining)

        // Symulacja upływu 10 sekund monotonicznych w aktywnej grze
        monotonicTime += 10_000L
        engine.tick("com.test.game")

        assertEquals(30 * 60L - 10L, engine.getRemainingSeconds())

        // Dziecko cofa zegar czasu rzeczywistego o 2 godziny
        wallTime -= 2 * 3600 * 1000L

        // Kolejne 5 sekund monotonicznych
        monotonicTime += 5_000L
        engine.tick("com.test.game")

        // Czas nadal ubywa prawidłowo, cofnięcie zegara nic nie pomogło!
        assertEquals(30 * 60L - 15L, engine.getRemainingSeconds())
        assertEquals(SessionState.ACTIVE, engine.getCurrentState())
    }

    @Test
    fun `test warning state triggers when remaining time drops below threshold`() {
        var monotonicTime = 50_000L

        // Limit sesji 6 minut, próg ostrzeżenia 5 minut
        val policy = ChildPolicy(
            dailyLimitMinutesWeekday = 60,
            sessionLimitMinutes = 6,
            warningThresholdMinutes = 5
        )

        val engine = SessionTimerEngine(
            policy = policy,
            monotonicClock = { monotonicTime }
        )

        engine.startOrResumeSession()
        assertEquals(SessionState.ACTIVE, engine.getCurrentState())

        // Upływ 70 sekund -> zostało 4 min 50s (mniej niż 5 min próg)
        monotonicTime += 70_000L
        engine.tick("com.test.game")

        assertEquals(SessionState.WARNING, engine.getCurrentState())
    }

    @Test
    fun `test time expired state triggers when limit is exhausted`() {
        var monotonicTime = 10_000L

        val policy = ChildPolicy(
            dailyLimitMinutesWeekday = 60,
            sessionLimitMinutes = 2,
            warningThresholdMinutes = 1
        )

        val engine = SessionTimerEngine(
            policy = policy,
            monotonicClock = { monotonicTime }
        )

        engine.startOrResumeSession()

        // Upływ 130 sekund (więcej niż 2 min = 120s)
        monotonicTime += 130_000L
        engine.tick("com.test.game")

        assertEquals(SessionState.TIME_EXPIRED, engine.getCurrentState())
        assertEquals(0L, engine.getRemainingSeconds())
    }

    @Test
    fun `test checkpoint restore survives simulated reboot`() {
        var monotonicTime = 100_000L
        val savedCheckpoints = mutableListOf<SessionCheckpoint>()

        val engine1 = SessionTimerEngine(
            policy = ChildPolicy(dailyLimitMinutesWeekday = 60, sessionLimitMinutes = 60),
            monotonicClock = { monotonicTime },
            onCheckpointSave = { savedCheckpoints.add(it) }
        )

        engine1.startOrResumeSession()
        monotonicTime += 35_000L // Minął interwał zapisu (30s)
        engine1.tick("com.test.game")
        engine1.pauseSession()

        assertTrue(savedCheckpoints.isNotEmpty())
        val lastCheckpoint = savedCheckpoints.last()
        assertTrue(lastCheckpoint.consumedSecondsToday >= 35L)

        // Symulacja restartu tabletu (czas monotoniczny startuje od nowa od małej wartości np. 5000ms)
        var rebootMonotonicTime = 5_000L
        val engine2 = SessionTimerEngine(
            policy = ChildPolicy(dailyLimitMinutesWeekday = 60, sessionLimitMinutes = 60),
            monotonicClock = { rebootMonotonicTime }
        )

        engine2.restoreFromCheckpoint(lastCheckpoint)
        assertEquals(lastCheckpoint.consumedSecondsToday, engine2.getConsumedSecondsToday())
    }

    @Test
    fun `test timer does not count down on launcher desktop`() {
        var monotonicTime = 10_000L
        val engine = SessionTimerEngine(
            policy = ChildPolicy(dailyLimitMinutesWeekday = 30, sessionLimitMinutes = 30),
            monotonicClock = { monotonicTime }
        )
        engine.startOrResumeSession()
        val initialRemaining = engine.getRemainingSeconds()

        // Upływ 60 sekund gdy dziecko jest na pulpicie (activePackage = null)
        monotonicTime += 60_000L
        engine.tick(null)

        // Czas nie ubywa na pulpicie!
        assertEquals(initialRemaining, engine.getRemainingSeconds())
        assertEquals(0L, engine.getConsumedSecondsToday())

        // Dopiero po wejściu do gry czas zaczyna ubywać
        monotonicTime += 10_000L
        engine.tick("com.duolingo")
        assertEquals(initialRemaining - 10L, engine.getRemainingSeconds())
        assertEquals(10L, engine.getConsumedSecondsToday())
    }

    @Test
    fun `test parent pause stops timer even when inside active game`() {
        var monotonicTime = 10_000L
        val engine = SessionTimerEngine(
            policy = ChildPolicy(dailyLimitMinutesWeekday = 30, sessionLimitMinutes = 30),
            monotonicClock = { monotonicTime }
        )
        engine.startOrResumeSession()

        // 10 sekund gry
        monotonicTime += 10_000L
        engine.tick("org.scratchjr.android")
        assertEquals(10L, engine.getConsumedSecondsToday())

        // Rodzic włącza pauzę
        engine.setPausedByParent(true)
        assertTrue(engine.isPausedByParent())

        // Dziecko dalej ma otwartą grę, ale czas nie ubywa
        monotonicTime += 30_000L
        engine.tick("org.scratchjr.android")
        assertEquals(10L, engine.getConsumedSecondsToday())

        // Rodzic wznawia czas
        engine.setPausedByParent(false)
        monotonicTime += 5_000L
        engine.tick("org.scratchjr.android")
        assertEquals(15L, engine.getConsumedSecondsToday())
    }

    @Test
    fun `test 1-minute bonus increments and decrements`() {
        val engine = SessionTimerEngine(
            policy = ChildPolicy(dailyLimitMinutesWeekday = 30, sessionLimitMinutes = 30)
        )
        assertEquals(0, engine.getBonusMinutesToday())

        // Dodanie 1 minuty
        engine.grantBonusMinutes(1)
        assertEquals(1, engine.getBonusMinutesToday())
        assertEquals(31 * 60L, engine.getTodayDailyLimitSeconds())

        // Dodanie kolejnej 1 minuty
        engine.grantBonusMinutes(1)
        assertEquals(2, engine.getBonusMinutesToday())

        // Odjęcie 1 minuty
        engine.grantBonusMinutes(-1)
        assertEquals(1, engine.getBonusMinutesToday())

        // Odjęcie kolejnych minut nie spada poniżej 0
        engine.grantBonusMinutes(-5)
        assertEquals(0, engine.getBonusMinutesToday())
        assertEquals(30 * 60L, engine.getTodayDailyLimitSeconds())
    }

    @Test
    fun `test exact hours and minutes bonus and policy limits`() {
        // Pierwotny limit: 2h 15m = 135 min, pojedyncza sesja: 1h 10m = 70 min
        val engine = SessionTimerEngine(
            policy = ChildPolicy(
                dailyLimitMinutesWeekday = 2 * 60 + 15,
                sessionLimitMinutes = 1 * 60 + 10
            )
        )
        assertEquals(135 * 60L, engine.getTodayDailyLimitSeconds())
        assertEquals(70 * 60L, engine.getRemainingSeconds())

        // Ustawienie dokładnej premii: 1h 25m = 85 min
        engine.setBonusMinutesToday(1 * 60 + 25)
        assertEquals(85, engine.getBonusMinutesToday())
        assertEquals((135 + 85) * 60L, engine.getTodayDailyLimitSeconds())
        assertEquals((70 + 85) * 60L, engine.getRemainingSeconds())

        // Wyzerowanie premii
        engine.setBonusMinutesToday(0)
        assertEquals(0, engine.getBonusMinutesToday())
        assertEquals(135 * 60L, engine.getTodayDailyLimitSeconds())
    }

    @Test
    fun `test bonus bypasses shorter single session limit and counts toward daily limit`() {
        var monotonicTime = 10_000L
        val engine = SessionTimerEngine(
            policy = ChildPolicy(
                dailyLimitMinutesWeekday = 60,
                sessionLimitMinutes = 15
            ),
            monotonicClock = { monotonicTime }
        )
        engine.startOrResumeSession()

        // Premia 30m jest dłuższa niż limit pojedynczej sesji (15m)
        engine.setBonusMinutesToday(30)
        assertEquals(90 * 60L, engine.getTodayDailyLimitSeconds())
        assertEquals(45 * 60L, engine.getRemainingSeconds()) // 15m sesja + 30m premia
        assertEquals(30 * 60L, engine.getRemainingBonusSeconds())

        // Dziecko gra 15m -> zużywa sesję bazową, zostaje pełne 30m premii
        monotonicTime += 15 * 60 * 1000L
        engine.tick("com.test.game")
        assertEquals(15 * 60L, engine.getConsumedSecondsToday())
        assertEquals(0L, engine.getRemainingBaseSessionSeconds())
        assertEquals(30 * 60L, engine.getRemainingBonusSeconds())
        assertEquals(30 * 60L, engine.getRemainingSeconds())
        assertEquals(SessionState.ACTIVE, engine.getCurrentState())

        // Dziecko gra kolejne 10m -> schodzi z puli premii i wlicza się do limitu dziennego
        monotonicTime += 10 * 60 * 1000L
        engine.tick("com.test.game")
        assertEquals(25 * 60L, engine.getConsumedSecondsToday())
        assertEquals(20 * 60L, engine.getRemainingBonusSeconds())
        assertEquals(65 * 60L, engine.getRemainingDailySeconds())
        assertEquals(20 * 60L, engine.getRemainingSeconds())

        // Wyjście z gry na pulpit zeruje licznik pojedynczej sesji (wraca 15m sesji + 20m pozostałej premii = 35m)
        engine.resetCurrentSession()
        assertEquals(0L, engine.getSessionElapsedSeconds())
        assertEquals(35 * 60L, engine.getRemainingSeconds())
        assertEquals(65 * 60L, engine.getRemainingDailySeconds())
    }

    @Test
    fun `test midnight rollover in Europe Warsaw resets expired paused and desktop states`() {
        var monotonicTime = 10_000L
        var rolloverCount = 0

        // 2026-01-15 23:59:50 CET (Europe/Warsaw) = 22:59:50 UTC
        val beforeMidnightWarsaw = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Europe/Warsaw")).apply {
            set(2026, java.util.Calendar.JANUARY, 15, 23, 59, 50)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        var wallTime = beforeMidnightWarsaw

        val engine = SessionTimerEngine(
            policy = ChildPolicy(
                dailyLimitMinutesWeekday = 10,
                sessionLimitMinutes = 10
            ),
            monotonicClock = { monotonicTime },
            wallClock = { wallTime },
            onDayRollover = { rolloverCount++ }
        )
        engine.startOrResumeSession()
        engine.setBonusMinutesToday(5)
        engine.setPausedByParent(true)

        // Wyczerpujemy cały czas przed północą (15m)
        engine.setPausedByParent(false)
        monotonicTime += 15 * 60 * 1000L
        engine.tick("com.test.game")
        assertEquals(SessionState.TIME_EXPIRED, engine.getCurrentState())
        assertEquals(0L, engine.getRemainingSeconds())

        // Przechodzimy przez północ czasu polskiego (2026-01-16 00:00:10 CET = 23:00:10 UTC)
        wallTime += 20_000L
        engine.tick(null) // nawet na pulpicie i w stanie TIME_EXPIRED!

        assertEquals(1, rolloverCount)
        assertEquals(0L, engine.getConsumedSecondsToday())
        assertEquals(0L, engine.getSessionElapsedSeconds())
        assertEquals(0, engine.getBonusMinutesToday())
        assertEquals(0L, engine.getBonusSecondsConsumed())
        assertFalse(engine.isPausedByParent())
        assertEquals(SessionState.ACTIVE, engine.getCurrentState())
        assertEquals(10 * 60L, engine.getRemainingSeconds())
    }
}


