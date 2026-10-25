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
import com.familycontrol.app.model.AllowedApp
import com.familycontrol.app.model.AuditEvent
import com.familycontrol.app.model.ChildPolicy

@Composable
fun ParentConfigScreen(
    policy: ChildPolicy,
    allowedApps: List<AllowedApp>,
    auditEvents: List<AuditEvent>,
    consumedSecondsToday: Long,
    initialTab: Int = 0,
    isDefaultLauncher: Boolean = true,
    isOverlayGranted: Boolean = true,
    onUpdatePolicy: (ChildPolicy) -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onGrantBonusMinutes: (Int) -> Unit,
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
    var warningVoiceMessage by remember(policy.voiceWarningMessage) { mutableStateOf(policy.voiceWarningMessage) }
    var expiredVoiceMessage by remember(policy.voiceExpiredMessage) { mutableStateOf(policy.voiceExpiredMessage) }

    var selectedTab by remember { mutableIntStateOf(initialTab) } // 0: Limity, 1: Aplikacje, 2: Audyt
    var appSearchQuery by remember { mutableStateOf("") }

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
                text = { Text("Audyt", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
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
                            Text(
                                text = "Dzisiejsze zużycie czasu: ${(consumedSecondsToday / 60)} min",
                                color = Color(0xFF38BDF8),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Text("Szybkie przedłużenie czasu:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onGrantBonusMinutes(15) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) { Text("+15 min", fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = { onGrantBonusMinutes(30) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) { Text("+30 min", fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = { onGrantBonusMinutes(60) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) { Text("+1h", fontSize = 12.sp) }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFF334155))

                            Text("Limit dzienny pon-pt: ${weekdayMinutes.toInt()} min", color = Color.White, fontSize = 13.sp)
                            Slider(
                                value = weekdayMinutes,
                                onValueChange = { weekdayMinutes = it },
                                onValueChangeFinished = {
                                    onUpdatePolicy(policy.copy(dailyLimitMinutesWeekday = weekdayMinutes.toInt()))
                                },
                                valueRange = 15f..180f,
                                steps = 10
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text("Limit dzienny weekend: ${weekendMinutes.toInt()} min", color = Color.White, fontSize = 13.sp)
                            Slider(
                                value = weekendMinutes,
                                onValueChange = { weekendMinutes = it },
                                onValueChangeFinished = {
                                    onUpdatePolicy(policy.copy(dailyLimitMinutesWeekend = weekendMinutes.toInt()))
                                },
                                valueRange = 30f..300f,
                                steps = 8
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Maksymalna pojedyncza sesja: ${sessionMinutes.toInt()} min (krok: 1 min)",
                                    color = Color.White,
                                    fontSize = 13.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val newVal = (sessionMinutes - 1f).coerceIn(1f, 180f)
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
                                            val newVal = (sessionMinutes + 1f).coerceIn(1f, 180f)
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
                                value = sessionMinutes,
                                onValueChange = {
                                    sessionMinutes = kotlin.math.round(it)
                                },
                                onValueChangeFinished = {
                                    onUpdatePolicy(policy.copy(sessionLimitMinutes = sessionMinutes.toInt()))
                                },
                                valueRange = 1f..120f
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

                            // 1. Ostrzeżenie na 3 minuty przed końcem
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "1. Ostrzeżenie 3 minuty przed końcem gry:",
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

                        Text(
                            text = "Znaleziono ${filteredApps.size} aplikacji (Aktywne dla dziecka: $activeCount)",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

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
                // Dziennik audytu i próby obejścia
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Rejestr zdarzeń i bezpieczeństwa",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        if (auditEvents.isEmpty()) {
                            Text(
                                text = "Brak zarejestrowanych anomalii.",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp
                            )
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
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
    }
}
