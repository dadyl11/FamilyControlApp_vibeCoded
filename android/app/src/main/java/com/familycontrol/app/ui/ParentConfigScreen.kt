package com.familycontrol.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.familycontrol.app.model.AllowedApp
import com.familycontrol.app.model.AuditEvent
import com.familycontrol.app.model.ChildPolicy

@Composable
fun ParentConfigScreen(
    policy: ChildPolicy,
    allowedApps: List<AllowedApp>,
    auditEvents: List<AuditEvent>,
    consumedSecondsToday: Long,
    remainingSecondsForChild: Long = 0L,
    remainingDailySeconds: Long = 0L,
    dailyLimitSecondsToday: Long = 0L,
    remainingBonusSeconds: Long = 0L,
    isWeekendToday: Boolean = false,
    appUsageToday: Map<String, Long> = emptyMap(),
    initialTab: Int = 0,
    isDefaultLauncher: Boolean = true,
    isOverlayGranted: Boolean = true,
    isPausedByParent: Boolean = false,
    onUpdatePolicy: (ChildPolicy) -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onAddCustomApp: (AllowedApp) -> Unit = {},
    onGrantBonusMinutes: (Int) -> Unit,
    onSetBonusMinutes: (Int) -> Unit = { onGrantBonusMinutes(it - policy.bonusMinutesToday) },
    onTogglePause: (Boolean) -> Unit = {},
    onReturnToKidsMode: () -> Unit,
    onExitToAndroidSystemHome: () -> Unit,
    onRequestSetDefaultLauncher: () -> Unit = {},
    onRequestOverlayPermission: () -> Unit = {},
    onLaunchOtherHomeDirectly: () -> Unit = onExitToAndroidSystemHome,
    onTestVoiceMessage: (String) -> Unit = {}
) {
    var weekdayMinutes by remember(policy) { mutableFloatStateOf(policy.dailyLimitMinutesWeekday.toFloat()) }
    var weekendMinutes by remember(policy) { mutableFloatStateOf(policy.dailyLimitMinutesWeekend.toFloat()) }
    var sessionMinutes by remember(policy) { mutableFloatStateOf(policy.sessionLimitMinutes.toFloat()) }
    var warningMinutes by remember(policy.warningThresholdMinutes) { mutableFloatStateOf(policy.warningThresholdMinutes.toFloat()) }
    var warningVoiceMessage by remember(policy.voiceWarningMessage) { mutableStateOf(policy.voiceWarningMessage) }
    var expiredVoiceMessage by remember(policy.voiceExpiredMessage) { mutableStateOf(policy.voiceExpiredMessage) }

    var selectedTab by remember { mutableIntStateOf(initialTab) } // 0: Limity, 1: Aplikacje, 2: Audyt
    var appSearchQuery by remember { mutableStateOf("") }
    var showAddAppDialog by remember { mutableStateOf(false) }
    var newAppName by remember { mutableStateOf("") }
    var newAppPackage by remember { mutableStateOf("") }
    var newAppCategory by remember { mutableStateOf("Gra") }

    val activeCount = allowedApps.count { it.isEnabled }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(16.dp)
    ) {
        // Nagłówek panelu rodzica - responsywny pionowo i poziomo
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Panel Rodzica",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onReturnToKidsMode,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChildCare,
                            contentDescription = "Kids",
                            modifier = Modifier.size(15.dp).padding(end = 4.dp)
                        )
                        Text("Kącik Dziecka", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = onExitToAndroidSystemHome,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Zmień Pulpit",
                            modifier = Modifier.size(15.dp).padding(end = 4.dp)
                        )
                        Text("Zmień Pulpit", fontSize = 12.sp)
                    }
                }
            }

            Text(
                text = "Zarządzanie czasem i dozwolonymi aplikacjami",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Zakładki
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color(0xFF1E293B),
            contentColor = Color(0xFF38BDF8)
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Limity", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Aplikacje ($activeCount)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Historia & Audyt", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
            0 -> {
                // Konfiguracja limitów
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    LazyColumn(modifier = Modifier.padding(16.dp)) {
                        item {
                            val bonusMins = policy.bonusMinutesToday
                            val totalMins = consumedSecondsToday / 60
                            val totalSecRem = consumedSecondsToday % 60
                            val effectiveDailyLimitSec = if (dailyLimitSecondsToday > 0L) dailyLimitSecondsToday else {
                                ((if (isWeekendToday) policy.dailyLimitMinutesWeekend else policy.dailyLimitMinutesWeekday) + bonusMins) * 60L
                            }
                            val usageProgress = if (effectiveDailyLimitSec > 0L) {
                                (consumedSecondsToday.toFloat() / effectiveDailyLimitSec.toFloat()).coerceIn(0f, 1f)
                            } else 0f

                            val childMins = remainingSecondsForChild / 60
                            val childSecRem = remainingSecondsForChild % 60
                            val childTimeFormatted = String.format("%02d:%02d", childMins, childSecRem)

                            val dailyRemMins = remainingDailySeconds / 60
                            val dailyRemSec = remainingDailySeconds % 60
                            val dailyRemFormatted = String.format("%02d:%02d", dailyRemMins, dailyRemSec)

                            val bonusRemMins = remainingBonusSeconds / 60
                            val bonusRemSec = remainingBonusSeconds % 60
                            val bonusRemFormatted = String.format("%02d:%02d", bonusRemMins, bonusRemSec)

                            val statusColor = when {
                                remainingSecondsForChild <= 0L -> Color(0xFFF87171)
                                isPausedByParent -> Color(0xFFFBBF24)
                                remainingSecondsForChild <= policy.warningThresholdMinutes * 60L -> Color(0xFFFB923C)
                                else -> Color(0xFF34D399)
                            }
                            val statusLabel = when {
                                remainingSecondsForChild <= 0L -> "Limit wyczerpany"
                                isPausedByParent -> "Pauza (PIN)"
                                remainingSecondsForChild <= policy.warningThresholdMinutes * 60L -> "Kończy się czas"
                                else -> "Dostępny czas"
                            }

                            // Karta podsumowania czasu na górze zakładki Limity
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF0F172A),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Podsumowanie dnia",
                                            color = Color(0xFFE2E8F0),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = (if (isWeekendToday) "Weekend" else "Dzień powszedni") + " · Reset 00:00 PL",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Zużyto dziś",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                            Text(
                                                text = "${totalMins} min ${String.format("%02d", totalSecRem)} s",
                                                color = Color(0xFF38BDF8),
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            LinearProgressIndicator(
                                                progress = { usageProgress },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(3.dp)),
                                                color = if (usageProgress >= 1f) Color(0xFFF87171) else Color(0xFF38BDF8),
                                                trackColor = Color(0xFF1E293B)
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Text(
                                                text = "Pozostało dla dziecka",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                            Text(
                                                text = childTimeFormatted,
                                                color = statusColor,
                                                fontSize = 24.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = statusLabel,
                                                color = statusColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        color = Color(0xFF1E293B)
                                    )

                                    Text(
                                        text = buildString {
                                            append("Limit dzienny: ${formatMinutesAsHoursMinutes((effectiveDailyLimitSec / 60L).toInt())}")
                                            append(" · Zostało z dnia: $dailyRemFormatted")
                                            if (bonusMins > 0) {
                                                append(" · Premia poza sesją: $bonusRemFormatted")
                                            }
                                        },
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            val topUsed = allowedApps.mapNotNull { app ->
                                val sec = appUsageToday[app.packageName] ?: 0L
                                if (sec > 0L) app.displayName to sec else null
                            }.sortedByDescending { it.second }.take(3)

                            if (topUsed.isNotEmpty()) {
                                Text(
                                    text = "Najwięcej czasu dziś: " + topUsed.joinToString(", ") { "${it.first} (${it.second / 60}m)" },
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Sekcja: Pauza rodzicielska (zamrożenie odliczania)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isPausedByParent) Color(0xFF78350F).copy(alpha = 0.8f) else Color(0xFF0F172A).copy(alpha = 0.8f)
                                ),
                                border = if (isPausedByParent) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)) else null
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (isPausedByParent) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = if (isPausedByParent) Color(0xFFFBBF24) else Color(0xFF38BDF8),
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = if (isPausedByParent) "Czas wstrzymany (Pauza aktywna)" else "Odliczanie czasu aktywne",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = if (isPausedByParent) "Licznik zamrożony dla dziecka (nie ubywa nawet w grze)." else "Licznik odlicza sekundy wyłącznie podczas gry.",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = isPausedByParent,
                                        onCheckedChange = { onTogglePause(it) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text("Premia czasowa i szybkie przedłużenie:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("Premia omija limit jednej sesji i wlicza się do łącznego limitu dziennego.", color = Color(0xFF94A3B8), fontSize = 11.sp)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                Button(
                                    onClick = { onGrantBonusMinutes(-1) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) { Text("-1 min", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                Button(
                                    onClick = { onGrantBonusMinutes(1) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) { Text("+1 min", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                Button(
                                    onClick = { onGrantBonusMinutes(15) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) { Text("+15 min", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                Button(
                                    onClick = { onGrantBonusMinutes(30) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) { Text("+30 min", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Dokładne wpisanie premii czasowej (godziny i minuty)
                            ExactBonusTimeInputRow(
                                currentBonusMinutes = bonusMins,
                                onSetExactBonus = { totalMins -> onSetBonusMinutes(totalMins) },
                                onAddExactBonus = { deltaMins -> onGrantBonusMinutes(deltaMins) }
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFF334155))

                            val weekdayInt = weekdayMinutes.toInt()
                            val weekdayTotal = weekdayInt + bonusMins
                            Text(
                                text = "Limit dzienny pon-pt: ${formatMinutesAsHoursMinutes(weekdayInt)} ($weekdayInt min)" +
                                    if (bonusMins > 0) " (+${formatMinutesAsHoursMinutes(bonusMins)} premii = ${formatMinutesAsHoursMinutes(weekdayTotal)})" else "",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Slider(
                                value = weekdayMinutes.coerceIn(15f, 360f),
                                onValueChange = { weekdayMinutes = kotlin.math.round(it) },
                                onValueChangeFinished = {
                                    onUpdatePolicy(policy.copy(dailyLimitMinutesWeekday = weekdayMinutes.toInt()))
                                },
                                valueRange = 15f..360f
                            )
                            ExactTimeInputRow(
                                totalMinutes = weekdayInt,
                                minMinutes = 1,
                                maxMinutes = 1440,
                                onApplyMinutes = { newMins ->
                                    weekdayMinutes = newMins.toFloat()
                                    onUpdatePolicy(policy.copy(dailyLimitMinutesWeekday = newMins))
                                }
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            val weekendInt = weekendMinutes.toInt()
                            val weekendTotal = weekendInt + bonusMins
                            Text(
                                text = "Limit dzienny weekend: ${formatMinutesAsHoursMinutes(weekendInt)} ($weekendInt min)" +
                                    if (bonusMins > 0) " (+${formatMinutesAsHoursMinutes(bonusMins)} premii = ${formatMinutesAsHoursMinutes(weekendTotal)})" else "",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Slider(
                                value = weekendMinutes.coerceIn(30f, 480f),
                                onValueChange = { weekendMinutes = kotlin.math.round(it) },
                                onValueChangeFinished = {
                                    onUpdatePolicy(policy.copy(dailyLimitMinutesWeekend = weekendMinutes.toInt()))
                                },
                                valueRange = 30f..480f
                            )
                            ExactTimeInputRow(
                                totalMinutes = weekendInt,
                                minMinutes = 1,
                                maxMinutes = 1440,
                                onApplyMinutes = { newMins ->
                                    weekendMinutes = newMins.toFloat()
                                    onUpdatePolicy(policy.copy(dailyLimitMinutesWeekend = newMins))
                                }
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            val sessionInt = sessionMinutes.toInt()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Maksymalna pojedyncza sesja: ${formatMinutesAsHoursMinutes(sessionInt)} ($sessionInt min)",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val newVal = (sessionMinutes - 1f).coerceIn(1f, 1440f)
                                            sessionMinutes = newVal
                                            onUpdatePolicy(policy.copy(sessionLimitMinutes = newVal.toInt()))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text("-1 min", fontSize = 11.sp, color = Color.White)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val newVal = (sessionMinutes + 1f).coerceIn(1f, 1440f)
                                            sessionMinutes = newVal
                                            onUpdatePolicy(policy.copy(sessionLimitMinutes = newVal.toInt()))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text("+1 min", fontSize = 11.sp, color = Color.White)
                                    }
                                }
                            }
                            Slider(
                                value = sessionMinutes.coerceIn(1f, 240f),
                                onValueChange = {
                                    sessionMinutes = kotlin.math.round(it)
                                },
                                onValueChangeFinished = {
                                    onUpdatePolicy(policy.copy(sessionLimitMinutes = sessionMinutes.toInt()))
                                },
                                valueRange = 1f..240f
                            )
                            ExactTimeInputRow(
                                totalMinutes = sessionInt,
                                minMinutes = 1,
                                maxMinutes = 1440,
                                onApplyMinutes = { newMins ->
                                    sessionMinutes = newMins.toFloat()
                                    onUpdatePolicy(policy.copy(sessionLimitMinutes = newMins))
                                }
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFF334155))

                            // Sekcja konfiguracji progu ostrzeżenia
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Wyświetlaj ostrzeżenie przed końcem:",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Ile minut przed końcem czasu ma paść komunikat głosowy i pojawić się popup",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = "${warningMinutes.toInt()} min",
                                    color = Color(0xFFFDBA74),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(1, 2, 3, 5, 10).forEach { mins ->
                                    val isSelected = warningMinutes.toInt() == mins
                                    OutlinedButton(
                                        onClick = {
                                            warningMinutes = mins.toFloat()
                                            onUpdatePolicy(policy.copy(warningThresholdMinutes = mins))
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (isSelected) Color(0xFFEA580C).copy(alpha = 0.3f) else Color.Transparent,
                                            contentColor = if (isSelected) Color(0xFFFDBA74) else Color(0xFF94A3B8)
                                        ),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (isSelected) Color(0xFFF97316) else Color(0xFF475569)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text("$mins min", fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                            Slider(
                                value = warningMinutes,
                                onValueChange = {
                                    warningMinutes = kotlin.math.round(it)
                                },
                                onValueChangeFinished = {
                                    onUpdatePolicy(policy.copy(warningThresholdMinutes = warningMinutes.toInt()))
                                },
                                valueRange = 1f..15f,
                                steps = 13
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFF334155))

                            // Sekcja konfiguracji komunikatów głosowych (TTS)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Komunikaty głosowe dla dziecka (TTS)",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Własny tekst odczytywany na głos przez lektora telefonu.",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            // 1. Ostrzeżenie przed końcem (konfigurowalny próg)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "1. Ostrzeżenie na ${warningMinutes.toInt()} minuty przed końcem gry:",
                                        color = Color(0xFFFDBA74),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = warningVoiceMessage,
                                        onValueChange = {
                                            warningVoiceMessage = it
                                            onUpdatePolicy(policy.copy(voiceWarningMessage = it))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Color.White),
                                        maxLines = 3,
                                        placeholder = { Text("Wpisz komunikat ostrzegawczy...", fontSize = 12.sp, color = Color(0xFF64748B)) }
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = {
                                                val defaultMsg = "Uwaga! Za trzy minuty koniec gry. Dokończ poziom i zapisz stan."
                                                warningVoiceMessage = defaultMsg
                                                onUpdatePolicy(policy.copy(voiceWarningMessage = defaultMsg))
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text("Przywróć domyślny", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                        }
                                        OutlinedButton(
                                            onClick = { onTestVoiceMessage(warningVoiceMessage) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Odsłuchaj test", fontSize = 11.sp, color = Color(0xFF38BDF8))
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // 2. Blokada po wyczerpaniu czasu
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "2. Komunikat po wyczerpaniu czasu (blokada):",
                                        color = Color(0xFFFCA5A5),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = expiredVoiceMessage,
                                        onValueChange = {
                                            expiredVoiceMessage = it
                                            onUpdatePolicy(policy.copy(voiceExpiredMessage = it))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Color.White),
                                        maxLines = 3,
                                        placeholder = { Text("Wpisz komunikat blokady...", fontSize = 12.sp, color = Color(0xFF64748B)) }
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = {
                                                val defaultMsg = "Koniec czasu na gry! Limit na dziś dobiegł końca."
                                                expiredVoiceMessage = defaultMsg
                                                onUpdatePolicy(policy.copy(voiceExpiredMessage = defaultMsg))
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text("Przywróć domyślny", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                        }
                                        OutlinedButton(
                                            onClick = { onTestVoiceMessage(expiredVoiceMessage) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Odsłuchaj test", fontSize = 11.sp, color = Color(0xFF38BDF8))
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFF334155))

                            // Sekcja zabezpieczenia klawisza HOME
                            Text(
                                text = "Zabezpieczenie przycisku 'Home' / Menu",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            if (isDefaultLauncher) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF064E3B))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Blokada Home aktywna (Domyślny Pulpit)",
                                                color = Color(0xFF6EE7B7),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Kliknięcie przycisku 'Domek' na urządzeniu zawsze wraca do trybu dziecka.",
                                            color = Color(0xFFA7F3D0),
                                            fontSize = 11.sp
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = onExitToAndroidSystemHome,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Przełącz na zwykły pulpit Androida (Otwórz Ustawienia)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "ℹ️ Otwiera ustawienia aplikacji domyślnych, aby przycisk Home przestał wracać do aplikacji.",
                                            color = Color(0xFFA7F3D0),
                                            fontSize = 10.sp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        OutlinedButton(
                                            onClick = onLaunchOtherHomeDirectly,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ExitToApp,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Tylko jednorazowe wyjście (bez zmiany ustawień)", fontSize = 10.sp)
                                        }
                                    }
                                }
                            } else {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF7C2D12))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = Color(0xFFF97316),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Klawisz Home nie jest zablokowany!",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Family Control nie jest ustawiony jako domyślny pulpit. Kliknięcie 'Domku' powoduje wyjście do telefonu rodzica.",
                                            color = Color(0xFFFED7AA),
                                            fontSize = 11.sp
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = onRequestSetDefaultLauncher,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Ustaw jako Domyślny Pulpit (Zablokuj Domek)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Sekcja uprawnienia wyświetlania nad innymi aplikacjami (Blokada gier)
                            if (isOverlayGranted) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF064E3B))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Blokada nad grami aktywna",
                                                color = Color(0xFF6EE7B7),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Aplikacja ma uprawnienie do natychmiastowego wyświetlenia ekranu blokady na wierzchu dowolnej gry.",
                                            color = Color(0xFFA7F3D0),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            } else {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF451A03))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Security,
                                                contentDescription = null,
                                                tint = Color(0xFFFBBF24),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Wyświetlanie nad innymi aplikacjami",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Włącz to uprawnienie, aby komunikat 'Koniec czasu' natychmiast przykrywał uruchomioną grę.",
                                            color = Color(0xFFFDE68A),
                                            fontSize = 11.sp
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = onRequestOverlayPermission,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Włącz wyświetlanie nad grami", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Podpowiedź o przypinaniu aplikacji (Kiosk)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0F172A).copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Wskazówka Kiosk: W Ustawieniach telefonu możesz włączyć 'Przypinanie aplikacji' (App Pinning) i przypiąć Family Control — zablokuje to całkowicie pasek gestów.",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                // Lista aplikacji z wyszukiwarką
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Wyszukiwarka
                        OutlinedTextField(
                            value = appSearchQuery,
                            onValueChange = { appSearchQuery = it },
                            placeholder = { Text("Szukaj gry lub aplikacji...", fontSize = 13.sp, color = Color(0xFF64748B)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        val filteredApps = allowedApps.filter {
                            it.displayName.contains(appSearchQuery, ignoreCase = true) ||
                            it.packageName.contains(appSearchQuery, ignoreCase = true)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Znaleziono ${filteredApps.size} aplikacji (Aktywne: $activeCount)",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                            FilledTonalButton(
                                onClick = {
                                    newAppName = ""
                                    newAppPackage = ""
                                    newAppCategory = "Gra"
                                    showAddAppDialog = true
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color(0xFF0284C7),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Dodaj grę / aplikację", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(filteredApps) { app ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.displayName,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            color = Color(0xFF64748B),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        val usedSec = appUsageToday[app.packageName] ?: 0L
                                        if (usedSec > 0L) {
                                            val usedMins = usedSec / 60
                                            val usedSecRemainder = usedSec % 60
                                            val timeLabel = if (usedMins > 0) "${usedMins} min ${usedSecRemainder} s" else "${usedSecRemainder} s"
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(top = 2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Schedule,
                                                    contentDescription = null,
                                                    tint = Color(0xFF38BDF8),
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = "Dziś: $timeLabel",
                                                    color = Color(0xFF38BDF8),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }

                                    Switch(
                                        checked = app.isEnabled,
                                        onCheckedChange = { isChecked -> onToggleApp(app.packageName, isChecked) },
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                                HorizontalDivider(color = Color(0xFF334155))
                            }
                        }
                    }
                }
            }
            2 -> {
                // Historia zużycia aplikacji oraz Dziennik audytu i próby obejścia
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        // Sekcja 1: Historia czasu spędzonego w poszczególnych aplikacjach dzisiaj
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.QueryStats,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Czas w grach i aplikacjach (Dziś)",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }

                                val totalTodayMins = consumedSecondsToday / 60
                                Text(
                                    text = "Łącznie: ${totalTodayMins} min",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Szczegółowy podział czasu, który dziecko spędziło w konkretnych grach i programach.",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        // Wyznacz aplikacje z czasem > 0
                        val appsMap = allowedApps.associateBy { it.packageName }
                        val usageItems = appUsageToday
                            .filter { it.value > 0L }
                            .map { (pkg, sec) ->
                                val appInfo = appsMap[pkg]
                                val name = appInfo?.displayName ?: pkg.substringAfterLast('.')
                                val category = appInfo?.category ?: "Aplikacja"
                                Triple(pkg, name, sec) to category
                            }
                            .sortedByDescending { it.first.third }

                        if (usageItems.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0F172A).copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SportsEsports,
                                            contentDescription = null,
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Brak zarejestrowanego czasu w aplikacjach dzisiaj",
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Gdy dziecko uruchomi dowolną grę, licznik zacznie odmierzać czas i pojawi się tutaj szczegółowy raport.",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            val maxSec = usageItems.maxOfOrNull { it.first.third } ?: 1L
                            items(usageItems) { item ->
                                val (triple, category) = item
                                val (pkg, name, sec) = triple
                                val mins = sec / 60
                                val remainderSec = sec % 60
                                val timeText = if (mins > 0) "${mins} min ${remainderSec} s" else "${remainderSec} s"
                                val fraction = (sec.toFloat() / maxSec.toFloat()).coerceIn(0.05f, 1f)
                                val pctOfTotal = if (consumedSecondsToday > 0) {
                                    ((sec.toDouble() / consumedSecondsToday.toDouble()) * 100).toInt()
                                } else 100

                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A).copy(alpha = 0.8f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.SportsEsports,
                                                    contentDescription = null,
                                                    tint = Color(0xFF38BDF8),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = name,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = Color(0xFF334155)
                                                ) {
                                                    Text(
                                                        text = category,
                                                        color = Color(0xFF94A3B8),
                                                        fontSize = 9.sp,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }

                                            Text(
                                                text = timeText,
                                                color = Color(0xFF38BDF8),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))

                                        // Pasek postępu
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color(0xFF334155))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(fraction)
                                                    .fillMaxHeight()
                                                    .background(Color(0xFF0284C7))
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = pkg,
                                                color = Color(0xFF64748B),
                                                fontSize = 10.sp
                                            )
                                            Text(
                                                text = "$pctOfTotal% dzisiejszego czasu",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                        }

                        // Sekcja 2: Dziennik zdarzeń i audytu bezpieczeństwa
                        item {
                            HorizontalDivider(color = Color(0xFF334155), modifier = Modifier.padding(vertical = 12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Rejestr audytu i zabezpieczeń",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (auditEvents.isEmpty()) {
                            item {
                                Text(
                                    text = "Brak zarejestrowanych anomalii.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        } else {
                            items(auditEvents) { event ->
                                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                    Text(
                                        text = "${event.eventType}: ${event.details}",
                                        color = if (event.eventType.contains("ALERT") || event.eventType.contains("FAILED")) Color(0xFFF43F5E) else Color(0xFFE2E8F0),
                                        fontSize = 12.sp
                                    )
                                    HorizontalDivider(color = Color(0xFF334155), modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddAppDialog) {
        AlertDialog(
            onDismissRequest = { showAddAppDialog = false },
            title = {
                Text(
                    text = "Dodaj aplikację dla dziecka",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Wpisz nazwę oraz identyfikator pakietu aplikacji lub gry:",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    OutlinedTextField(
                        value = newAppName,
                        onValueChange = { newAppName = it },
                        label = { Text("Nazwa gry (np. Brawl Stars, Roblox)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newAppPackage,
                        onValueChange = { newAppPackage = it },
                        label = { Text("Pakiet (np. com.supercell.brawlstars)") },
                        singleLine = true,
                        placeholder = { Text("opcjonalnie") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newAppCategory,
                        onValueChange = { newAppCategory = it },
                        label = { Text("Kategoria (np. Gra, Edukacja)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newAppName.isNotBlank()) {
                            val pkg = if (newAppPackage.isNotBlank()) newAppPackage.trim() else "app.custom." + newAppName.lowercase().replace(" ", "")
                            val cat = if (newAppCategory.isNotBlank()) newAppCategory.trim() else "Gra"
                            onAddCustomApp(
                                AllowedApp(
                                    packageName = pkg,
                                    displayName = newAppName.trim(),
                                    category = cat,
                                    isEnabled = true
                                )
                            )
                            showAddAppDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text("Dodaj i włącz dla dziecka", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAppDialog = false }) {
                    Text("Anuluj", color = Color(0xFF94A3B8))
                }
            },
            containerColor = Color(0xFF1E293B)
        )
    }
}

private fun formatMinutesAsHoursMinutes(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

@Composable
private fun ExactTimeInputRow(
    totalMinutes: Int,
    minMinutes: Int,
    maxMinutes: Int,
    onApplyMinutes: (Int) -> Unit
) {
    var hoursText by remember(totalMinutes) { mutableStateOf((totalMinutes / 60).toString()) }
    var minsText by remember(totalMinutes) { mutableStateOf((totalMinutes % 60).toString()) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Dokładnie:", color = Color(0xFF94A3B8), fontSize = 11.sp)
        OutlinedTextField(
            value = hoursText,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() }.take(2)
                hoursText = filtered
            },
            label = { Text("Godz.", fontSize = 10.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center, color = Color.White),
            modifier = Modifier.width(74.dp),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF38BDF8),
                unfocusedBorderColor = Color(0xFF334155),
                focusedLabelColor = Color(0xFF38BDF8),
                unfocusedLabelColor = Color(0xFF94A3B8)
            )
        )
        OutlinedTextField(
            value = minsText,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() }.take(2)
                minsText = filtered
            },
            label = { Text("Min.", fontSize = 10.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center, color = Color.White),
            modifier = Modifier.width(74.dp),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF38BDF8),
                unfocusedBorderColor = Color(0xFF334155),
                focusedLabelColor = Color(0xFF38BDF8),
                unfocusedLabelColor = Color(0xFF94A3B8)
            )
        )
        Button(
            onClick = {
                val h = hoursText.toIntOrNull() ?: 0
                val m = minsText.toIntOrNull() ?: 0
                val computed = (h * 60 + m).coerceIn(minMinutes, maxMinutes)
                hoursText = (computed / 60).toString()
                minsText = (computed % 60).toString()
                onApplyMinutes(computed)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("Ustaw", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ExactBonusTimeInputRow(
    currentBonusMinutes: Int,
    onSetExactBonus: (Int) -> Unit,
    onAddExactBonus: (Int) -> Unit
) {
    var hoursText by remember(currentBonusMinutes) { mutableStateOf((currentBonusMinutes / 60).toString()) }
    var minsText by remember(currentBonusMinutes) { mutableStateOf((currentBonusMinutes % 60).toString()) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.65f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Dokładna premia (godz. i min.):",
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                if (currentBonusMinutes > 0) {
                    TextButton(
                        onClick = { onSetExactBonus(0) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Text("Wyzeruj (0m)", fontSize = 11.sp, color = Color(0xFFF87171))
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { raw -> hoursText = raw.filter { it.isDigit() }.take(2) },
                    label = { Text("Godz.", fontSize = 10.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center, color = Color.White),
                    modifier = Modifier.width(68.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF10B981),
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedLabelColor = Color(0xFF34D399),
                        unfocusedLabelColor = Color(0xFF94A3B8)
                    )
                )
                OutlinedTextField(
                    value = minsText,
                    onValueChange = { raw -> minsText = raw.filter { it.isDigit() }.take(2) },
                    label = { Text("Min.", fontSize = 10.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center, color = Color.White),
                    modifier = Modifier.width(68.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF10B981),
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedLabelColor = Color(0xFF34D399),
                        unfocusedLabelColor = Color(0xFF94A3B8)
                    )
                )
                Button(
                    onClick = {
                        val h = hoursText.toIntOrNull() ?: 0
                        val m = minsText.toIntOrNull() ?: 0
                        val total = (h * 60 + m).coerceIn(0, 1440)
                        onSetExactBonus(total)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text("Ustaw", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        val h = hoursText.toIntOrNull() ?: 0
                        val m = minsText.toIntOrNull() ?: 0
                        val delta = (h * 60 + m).coerceIn(0, 1440)
                        if (delta > 0) onAddExactBonus(delta)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text("+ Dodaj", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}


