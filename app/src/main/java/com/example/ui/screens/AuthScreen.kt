package com.example.ui.screens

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.model.SystemSettings
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.repository.UniCoreGovernanceRepository
import com.example.data.repository.attemptAutoSignIn
import com.example.data.repository.onGoogleSignInClicked
import com.example.security.RateLimiter
import com.example.ui.components.GlowingBorderCard
import com.example.ui.components.UniCoreBrandEmblem
import com.example.ui.components.UniCoreCreditsBanner
import com.example.ui.components.UniCoreWordmark
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.OrangeFlame
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun AuthScreen(
    currentLanguage: AppLanguage,
    currentThemeMode: AppThemeMode,
    prefs: UserPreferences = UserPreferences(),
    onToggleLanguage: (AppLanguage) -> Unit,
    onCycleTheme: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val rateLimiter = remember(context) { RateLimiter(context.applicationContext) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var publicSettings by remember(
        prefs.cachedFooterDevelopedBy,
        prefs.cachedFooterPoweredBy,
        prefs.cachedFooterDirectedBy,
        prefs.cachedCreditsTypewriterEnabled,
        prefs.cachedCreditsPlacements
    ) {
        mutableStateOf(
            SystemSettings(
                footerDevelopedBy = prefs.cachedFooterDevelopedBy.ifBlank { null },
                footerPoweredBy = prefs.cachedFooterPoweredBy.ifBlank { "Powered by UniCore" },
                footerDirectedBy = prefs.cachedFooterDirectedBy.ifBlank { null },
                creditsTypewriterEnabled = prefs.cachedCreditsTypewriterEnabled,
                creditsPlacements = prefs.cachedCreditsPlacements.ifEmpty { listOf("ALL") }
            )
        )
    }

    LaunchedEffect(Unit) {
        runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            UniCoreGovernanceRepository(db).fetchPublicGlobalSettings()
        }.getOrNull()?.let { fetched ->
            publicSettings = fetched
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Stay on clean interactive AuthScreen */ },
            scope = scope
        )
    }

    Scaffold(contentWindowInsets = WindowInsets(0)) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background,
                            MidnightIndigo.copy(alpha = if (MaterialTheme.colorScheme.background == MidnightVoid) 0.9f else 0.08f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .widthIn(max = 520.dp)
                    .align(Alignment.Center)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            val next = if (currentLanguage == AppLanguage.ARABIC) {
                                AppLanguage.ENGLISH
                            } else {
                                AppLanguage.ARABIC
                            }
                            onToggleLanguage(next)
                        },
                        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("auth_language_button")
                    ) {
                        Icon(
                            Icons.Default.Language,
                            contentDescription = strings.languageLabel,
                            modifier = Modifier.size(18.dp),
                            tint = GoldGlow
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(strings.switchLanguageShort, fontWeight = FontWeight.Bold)
                    }

                    FilledTonalIconButton(
                        onClick = onCycleTheme,
                        modifier = Modifier.testTag("auth_theme_button")
                    ) {
                        Icon(
                            imageVector = when (currentThemeMode) {
                                AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                AppThemeMode.DARK -> Icons.Default.DarkMode
                                AppThemeMode.LIGHT -> Icons.Default.LightMode
                            },
                            contentDescription = strings.themeLabel,
                            tint = GoldGlow
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Centered 57963.png Brand Showcase: Cap + Interconnected Hexagon Node Core + Dual-Tone Wordmark
                GlowingBorderCard(
                    useVioletBackdrop = true,
                    cornerRadius = 24.dp,
                    borderColors = listOf(GoldGlow.copy(alpha = 0.28f), OrangeFlame.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    ) {
                        UniCoreBrandEmblem(
                            size = 132.dp,
                            showOuterHalo = true
                        )

                        UniCoreWordmark(
                            fontSize = 32.sp,
                            showTagline = true
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = strings.appSubtitle,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            color = Color.White.copy(alpha = 0.84f)
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            isLoading = true
                            errorMessage = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                rateLimiter = rateLimiter,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldGlow,
                            contentColor = MidnightVoid
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MidnightVoid,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Filled.Login,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = strings.continueWithGoogle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    UniCoreCreditsBanner(
                        settings = publicSettings,
                        placement = "LOGIN",
                        animateTypewriterOnce = true,
                        modifier = Modifier.testTag("auth_credits_banner")
                    )
                }
            }
        }
    }
}
