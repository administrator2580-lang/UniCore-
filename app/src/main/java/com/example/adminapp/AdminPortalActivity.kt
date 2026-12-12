package com.example.adminapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.R
import com.example.data.cache.UniCoreCacheManager
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AiTutorRepository
import com.example.data.repository.GoogleDriveSyncRepository
import com.example.data.repository.UniCoreGovernanceRepository
import com.example.data.repository.UniCoreRepository
import com.example.data.repository.signOut
import com.example.notifications.UniCoreNotificationManager
import com.example.security.RateLimiter
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.shared.StartupServiceUnavailableGate
import com.example.ui.shared.checkAccountDisabledOrBanned
import com.example.ui.shared.safeInitializeFirebaseServices
import com.example.ui.theme.UniCoreTheme
import com.example.ui.viewmodel.UniCoreViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.unicore.core.CoreRuntimeConfig
import com.unicore.core.rbac.UniCoreRbac
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Standalone entry point dedicated exclusively to **Admin & Super Admin** governance.
 * Shares the exact same `:shared-core` module, Firebase project, and `firestore.rules` with zero
 * code duplication, making future extraction into a standalone `:admin-app` module trivial.
 */
class AdminPortalActivity : ComponentActivity() {
    private val _deepLinkTarget = MutableStateFlow<Pair<String, String>?>(null)

    private fun handleDeepLinkIntent(intent: Intent?) {
        val route = intent?.getStringExtra(UniCoreNotificationManager.EXTRA_TARGET_ROUTE)?.trim()
        if (!route.isNullOrBlank()) {
            val entityId = intent.getStringExtra(UniCoreNotificationManager.EXTRA_TARGET_ENTITY_ID).orEmpty()
            _deepLinkTarget.value = route to entityId
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        CoreRuntimeConfig.initialize(
            isDebugBuild = BuildConfig.DEBUG,
            firestoreDatabaseId = getString(R.string.firestore_database_id)
        )
        safeInitializeFirebaseServices(this, intent, skipAppCheck = false)
        handleDeepLinkIntent(intent)

        setContent {
            val prefsRepository = remember { UserPreferencesRepository(applicationContext) }
            val prefs by prefsRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val appStrings = remember(prefs.language) { stringsFor(prefs.language) }
            val layoutDirection = if (prefs.language == AppLanguage.ARABIC) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }

            UniCoreTheme(themeMode = prefs.themeMode) {
                CompositionLocalProvider(
                    LocalAppStrings provides appStrings,
                    LocalLayoutDirection provides layoutDirection
                ) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AdminPortalRoot(
                            prefs = prefs,
                            prefsRepository = prefsRepository,
                            deepLinkFlow = _deepLinkTarget.asStateFlow(),
                            onConsumeDeepLink = { _deepLinkTarget.value = null }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPortalRoot(
    prefs: UserPreferences,
    prefsRepository: UserPreferencesRepository,
    deepLinkFlow: kotlinx.coroutines.flow.StateFlow<Pair<String, String>?>,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val isAr = prefs.language == AppLanguage.ARABIC
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    val auth = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context.applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(context.applicationContext)
            }
            Firebase.auth
        }.getOrNull()
    }

    if (auth == null) {
        StartupServiceUnavailableGate(
            title = if (isAr) "بوابة إدارة UniCore" else "UniCore Admin Portal",
            message = "Unable to initialize authentication services."
        )
        return
    }

    var currentUser by remember(auth) { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            currentLanguage = prefs.language,
            currentThemeMode = prefs.themeMode,
            prefs = prefs,
            onToggleLanguage = { lang -> scope.launch { prefsRepository.setLanguage(lang) } },
            onCycleTheme = {
                val next = when (prefs.themeMode) {
                    AppThemeMode.SYSTEM -> AppThemeMode.DARK
                    AppThemeMode.DARK -> AppThemeMode.LIGHT
                    AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
                }
                scope.launch { prefsRepository.setThemeMode(next) }
            },
            onAuthSuccess = { currentUser = auth.currentUser }
        )
        return
    }

    val firestoreDb = remember(context) {
        runCatching {
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(databaseId).also { db ->
                UniCoreCacheManager.configureFirestore(db)
            }
        }.getOrNull()
    }
    if (firestoreDb == null) {
        StartupServiceUnavailableGate(
            title = strings.appName,
            message = "Unable to connect to academic database services."
        )
        return
    }

    key(user.uid) {
        val viewModel: UniCoreViewModel = viewModel(
            key = "admin_portal_${user.uid}",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    UniCoreViewModel(
                        appContext = app.applicationContext,
                        repository = UniCoreRepository(firestoreDb),
                        governance = UniCoreGovernanceRepository(firestoreDb, appContext = app.applicationContext),
                        aiRepository = AiTutorRepository(),
                        driveSyncRepository = GoogleDriveSyncRepository(),
                        rateLimiter = RateLimiter(app.applicationContext),
                        currentUserId = user.uid,
                        prefsRepository = prefsRepository,
                        safeBootMode = false
                    )
                }
            }
        )

        val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
        val userRole by viewModel.userRole.collectAsStateWithLifecycle()

        val isSuspendedOrBanned = checkAccountDisabledOrBanned(
            userProfile = userProfile,
            userRole = userRole,
            onSignOut = { signOut(credentialManager, scope) }
        )

        if (!isSuspendedOrBanned) {
            when {
                userProfile == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                !UniCoreRbac.capabilitiesFor(userRole).canAccessAdminApp -> {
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
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = if (isAr) "وصول مخصص للإدارة فقط" else "Admin Access Required",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isAr) {
                                            "هذا التطبيق مخصص لحسابات الأدمن والسوبر أدمن فقط. يُرجى استخدام تطبيق الطلاب والمعيدين."
                                        } else {
                                            "This portal is restricted to Admin and Super Admin accounts. Please use the Student & Instructor app."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { signOut(credentialManager, scope) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_portal_sign_out")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text(strings.signOutAction)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    AdminAppShell(
                        viewModel = viewModel,
                        currentUserId = user.uid,
                        prefs = prefs,
                        prefsRepository = prefsRepository,
                        deepLinkFlow = deepLinkFlow,
                        onConsumeDeepLink = onConsumeDeepLink,
                        onSetLanguage = { lang -> scope.launch { prefsRepository.setLanguage(lang) } }
                    )
                }
            }
        }
    }
}
