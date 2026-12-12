package com.example.ui.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.SleekDarkCard

@Composable
fun AccountSuspendedGate(
    title: String,
    body: String,
    signOutLabel: String,
    onSignOut: () -> Unit
) {
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 460.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Button(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("suspended_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(signOutLabel)
                    }
                }
            }
        }
    }
}

@Composable
fun StartupCrashDiagnosticBanner(
    isArabic: Boolean,
    summary: String,
    safeBootActive: Boolean,
    adsIsolated: Boolean,
    onDismiss: () -> Unit,
    onResumeFullMode: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (safeBootActive) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
        ),
        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = when {
                    safeBootActive && isArabic -> "الوضع الآمن نشط — تم تعطيل المهام الخلفية مؤقتاً"
                    safeBootActive -> "Safe Mode Active — Optional background tasks paused"
                    adsIsolated && isArabic -> "تم عزل المكونات غير الأساسية بعد مقاطعة سابقة"
                    adsIsolated -> "Non-Essential Components Isolated"
                    isArabic -> "تشخيص بدء التشغيل السابق"
                    else -> "Previous Startup Diagnostic"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (BuildConfig.DEBUG) 5 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (BuildConfig.DEBUG && summary.isNotBlank()) {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(summary)) }) {
                        Text(if (isArabic) "نسخ" else "Copy")
                    }
                }
                if (safeBootActive || adsIsolated) {
                    TextButton(onClick = onResumeFullMode) {
                        Text(if (isArabic) "الوضع الكامل" else "Full Mode")
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!safeBootActive) {
                    TextButton(onClick = onDismiss) {
                        Text(if (isArabic) "إخفاء" else "Dismiss")
                    }
                }
            }
        }
    }
}

@Composable
fun StartupServiceUnavailableGate(
    title: String,
    message: String
) {
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 460.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun SafeRecoveryScreen(
    isArabic: Boolean,
    diagnosticCode: String?,
    crashSummary: String,
    onBootSafeMode: () -> Unit,
    onRetryFullBoot: () -> Unit,
    onResetCacheAndRetry: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Scaffold(
        containerColor = MidnightVoid,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 520.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SleekDarkCard),
                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(GoldGlow.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = if (isArabic) "وضع الاسترداد الآمن" else "Safe Recovery Mode",
                                tint = GoldGlow,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = if (isArabic) "الاسترداد الآمن — UniCore" else "UniCore Safe Recovery",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = GoldGlow
                        )
                    }
                    Text(
                        text = if (BuildConfig.DEBUG) {
                            crashSummary
                        } else if (isArabic) {
                            "تم إيقاف التشغيل الكامل مؤقتاً بعد تعثر متكرر أثناء بدء التطبيق. يمكنك الدخول فوراً عبر التشغيل الآمن (مع تعطيل المهام الخلفية) أو إعادة المحاولة."
                        } else {
                            "UniCore paused full startup after repeated launch interruptions. Use Safe Boot to open directly without background startup tasks, or retry full boot."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!BuildConfig.DEBUG && !diagnosticCode.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MidnightVoid.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = diagnosticCode,
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberSpark,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onRetryFullBoot,
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("safe_recovery_retry_button")
                        ) {
                            Text(
                                text = if (isArabic) "تشغيل كامل" else "Retry Full",
                                color = GoldGlow,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onBootSafeMode,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("safe_recovery_safe_boot_button")
                        ) {
                            Text(
                                text = if (isArabic) "التشغيل الآمن" else "Safe Boot",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onResetCacheAndRetry,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("safe_recovery_clear_cache_button")
                        ) {
                            Text(
                                text = if (isArabic) "مسح الكاش وإعادة المحاولة" else "Clear Cache & Retry",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (BuildConfig.DEBUG) {
                            TextButton(
                                onClick = { clipboard.setText(AnnotatedString(crashSummary)) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(if (isArabic) "نسخ الخطأ" else "Copy")
                            }
                        }
                    }
                }
            }
        }
    }
}
