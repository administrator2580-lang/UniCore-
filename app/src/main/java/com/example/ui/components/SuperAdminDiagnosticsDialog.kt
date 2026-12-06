package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.preferences.AppLanguage
import com.example.security.DiagnosticStatus
import com.example.security.FirestoreQuotaTracker
import com.example.security.JitsiHostHealth
import com.example.security.JitsiQrDiagnosticReport
import com.example.security.SecurityProbeItem
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.SleekDarkCard
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuperAdminDiagnosticsDialog(
    securityProbes: List<SecurityProbeItem>,
    isProbingSecurity: Boolean,
    quotaTelemetry: FirestoreQuotaTracker.SessionQuotaSnapshot,
    jitsiQrReport: JitsiQrDiagnosticReport?,
    isProbingJitsi: Boolean,
    onRunSecurityCheck: () -> Unit,
    onToggleTestMode: (Boolean) -> Unit,
    onResetCounters: () -> Unit,
    onRunJitsiQrProbe: () -> Unit,
    onApplyBestJitsiServer: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC
    var selectedTab by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 600.dp)
                .heightIn(max = 700.dp)
                .testTag("super_admin_diagnostics_dialog"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BugReport,
                            contentDescription = strings.diagnosticsTitle,
                            tint = GoldGlow
                        )
                        Column {
                            Text(
                                text = strings.diagnosticsTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.diagnosticsSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_diagnostics_dialog")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancelAction)
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.securityCheckTab) },
                        modifier = Modifier.testTag("diag_tab_security")
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.quotaMonitorTab) },
                        modifier = Modifier.testTag("diag_tab_quota")
                    )
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        leadingIcon = { Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(strings.jitsiQrTab) },
                        modifier = Modifier.testTag("diag_tab_jitsi")
                    )
                }

                HorizontalDivider()

                when (selectedTab) {
                    0 -> {
                        Button(
                            onClick = onRunSecurityCheck,
                            enabled = !isProbingSecurity,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_security_probes_button")
                        ) {
                            if (isProbingSecurity) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.size(8.dp))
                            Text(strings.runSecurityCheckBtn)
                        }

                        if (securityProbes.isEmpty() && !isProbingSecurity) {
                            Text(
                                text = if (isAr) {
                                    "اضغط لتشغيل فحص مباشر لقواعد firestore.rules وعزل السكاشن ونقاط XP."
                                } else {
                                    "Tap above to run live checks against firestore.rules isolation, audit logs & XP caps."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        securityProbes.forEach { probe ->
                            val (statusColor, statusLabel, iconVec) = when (probe.status) {
                                DiagnosticStatus.SECURED -> Triple(
                                    Color(0xFF22C55E),
                                    strings.securitySecuredBadge,
                                    Icons.Default.CheckCircle
                                )
                                DiagnosticStatus.VULNERABILITY -> Triple(
                                    MaterialTheme.colorScheme.error,
                                    strings.securityVulnBadge,
                                    Icons.Default.ErrorOutline
                                )
                                DiagnosticStatus.WARNING -> Triple(
                                    AmberSpark,
                                    if (isAr) "تنبيه" else "Warning",
                                    Icons.Default.WarningAmber
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isAr) probe.titleAr else probe.titleEn,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            color = statusColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(iconVec, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = statusLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = statusColor
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (isAr) probe.evidenceAr else probe.evidenceEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.testModeHudToggle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = quotaTelemetry.testModeEnabled,
                                onCheckedChange = onToggleTestMode,
                                modifier = Modifier.testTag("test_mode_hud_switch")
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isAr) {
                                        "قراءات الجلسة: ${quotaTelemetry.sessionReads} / 50,000 Spark (${"%.1f".format(quotaTelemetry.sparkReadPct * 100f)}%)"
                                    } else {
                                        "Session Reads: ${quotaTelemetry.sessionReads} / 50,000 Spark (${"%.1f".format(quotaTelemetry.sparkReadPct * 100f)}%)"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                LinearProgressIndicator(
                                    progress = { quotaTelemetry.sparkReadPct },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = if (isAr) {
                                        "الكتابات: ${quotaTelemetry.sessionWrites} / 20,000 • ضربات الكاش: ${quotaTelemetry.cacheHits} • نبضات موفّرة: ${quotaTelemetry.skippedHeartbeatWrites} • مستمعون: ${quotaTelemetry.activeListeners}"
                                    } else {
                                        "Writes: ${quotaTelemetry.sessionWrites} / 20,000 • Cache hits: ${quotaTelemetry.cacheHits} • Saved heartbeats: ${quotaTelemetry.skippedHeartbeatWrites} • Listeners: ${quotaTelemetry.activeListeners}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (quotaTelemetry.perCollectionReads.isNotEmpty()) {
                            Text(
                                text = if (isAr) "تفصيل القراءات حسب المجموعة:" else "Reads by Collection:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            quotaTelemetry.perCollectionReads.entries
                                .sortedByDescending { it.value }
                                .forEach { (col, count) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(col, style = MaterialTheme.typography.bodySmall)
                                        Text("$count", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = GoldGlow)
                                    }
                                }
                        }

                        OutlinedButton(
                            onClick = onResetCounters,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reset_quota_counters_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(strings.resetCountersAction)
                        }
                    }

                    else -> {
                        Button(
                            onClick = onRunJitsiQrProbe,
                            enabled = !isProbingJitsi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_jitsi_qr_probe_button")
                        ) {
                            if (isProbingJitsi) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.size(8.dp))
                            Text(strings.runJitsiQrProbeBtn)
                        }

                        jitsiQrReport?.let { report ->
                            val clockOk = abs(report.clockOffsetMs) <= 8_000L
                            val clockColor = if (clockOk) Color(0xFF22C55E) else AmberSpark
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, clockColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, tint = clockColor)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isAr) "انحراف ساعة الجهاز للـ QR" else "QR Server Clock Drift",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${report.clockOffsetMs} ms" + if (clockOk) {
                                                if (isAr) " (متزامن ضمن هامش الأمان)" else " (Synced within safe window)"
                                            } else {
                                                if (isAr) " (انحراف ملحوظ — يتم تعويضه تلقائياً)" else " (Skew detected — auto-compensated)"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            report.hosts.forEach { h ->
                                val (badgeColor, badgeText) = when (h.health) {
                                    JitsiHostHealth.OPEN_READY -> Color(0xFF22C55E) to strings.jitsiHostOpenBadge
                                    JitsiHostHealth.MODERATOR_REQUIRED -> AmberSpark to strings.jitsiHostModeratorBadge
                                    JitsiHostHealth.DOWN -> MaterialTheme.colorScheme.error to strings.jitsiHostDownBadge
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(h.host, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = if (isAr) h.detailAr else h.detailEn,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            color = badgeColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                text = badgeText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    onApplyBestJitsiServer(report.recommendedPrimary, report.recommendedFallback)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_best_jitsi_server_button")
                            ) {
                                Text("${strings.applyBestServerAction}: ${report.recommendedPrimary}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SuperAdminTestModeHud(
    telemetry: FirestoreQuotaTracker.SessionQuotaSnapshot,
    onOpenDiagnostics: () -> Unit,
    onReset: () -> Unit,
    onDisableHud: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SleekDarkCard.copy(alpha = 0.94f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.65f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .clickable { onOpenDiagnostics() }
            .testTag("super_admin_test_mode_hud")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Speed, contentDescription = null, tint = AmberSpark, modifier = Modifier.size(16.dp))
            Text(
                text = "R:${telemetry.sessionReads} W:${telemetry.sessionWrites} C:${telemetry.cacheHits} L:${telemetry.activeListeners}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            TextButton(
                onClick = onReset,
                modifier = Modifier.testTag("hud_reset_counters_btn")
            ) {
                Text("0", color = AmberSpark, fontWeight = FontWeight.Bold)
            }
            IconButton(
                onClick = onDisableHud,
                modifier = Modifier.size(28.dp).testTag("hud_close_btn")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close Test Mode HUD", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
    }
}
