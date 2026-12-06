package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.model.Lecture
import com.example.data.model.UserRole
import com.example.data.preferences.AppLanguage
import com.example.ui.components.LivePulsePill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.SleekDarkCard
import kotlinx.coroutines.delay

private val FREE_COMMUNITY_JITSI_HOSTS = listOf(
    "meet.ffmuc.net",
    "jitsi.riot.im",
    "framatalk.org",
    "meet.mayfirst.org",
    "meet.jit.si"
)

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveLectureWebViewScreen(
    lecture: Lecture,
    userName: String,
    userRole: UserRole,
    jitsiDomain: String = "meet.jit.si",
    jitsiFallbackDomain: String = "meet.ffmuc.net",
    canRestartRoom: Boolean = false,
    onRestartRoom: (Lecture) -> Unit = {},
    onLeave: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC

    fun normalizeHost(raw: String?, fallback: String): String {
        val cleaned = raw.orEmpty()
            .trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
        return cleaned.ifBlank { fallback }
    }

    val hostPool = remember(jitsiDomain, jitsiFallbackDomain) {
        buildList {
            add(normalizeHost(jitsiDomain, "meet.ffmuc.net"))
            add(normalizeHost(jitsiFallbackDomain, "meet.ffmuc.net"))
            addAll(FREE_COMMUNITY_JITSI_HOSTS)
        }.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
    }

    var activeHostIndex by remember(hostPool) { mutableIntStateOf(0) }
    val activeHost = hostPool.getOrElse(activeHostIndex) { "meet.ffmuc.net" }

    fun isAllowedJitsiHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h.isBlank()) return false
        return hostPool.any { allowed -> h == allowed || h.endsWith(".$allowed") } ||
            h.endsWith(".jit.si") ||
            h.endsWith(".ffmuc.net") ||
            h.endsWith(".riot.im") ||
            h.endsWith(".framatalk.org") ||
            h.endsWith(".mayfirst.org")
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var showNoticeBanner by remember { mutableStateOf(true) }
    var pageLoaded by remember(activeHost, reloadNonce) { mutableStateOf(false) }
    var autoFailoverCount by remember { mutableIntStateOf(0) }
    var failoverMessage by remember { mutableStateOf<String?>(null) }

    fun hasMediaPermissions(): Boolean {
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        return cam && mic
    }

    var permissionsGranted by remember { mutableStateOf(hasMediaPermissions()) }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = result.values.all { it } || hasMediaPermissions()
    }

    LaunchedEffect(Unit) {
        if (!permissionsGranted && !permissionRequestedOnce) {
            permissionRequestedOnce = true
            mediaPermissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    fun cleanupWebView() {
        webViewRef?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.onPause()
                wv.removeAllViews()
                wv.destroy()
            }
        }
        webViewRef = null
    }

    fun advanceToNextHost(automatic: Boolean) {
        if (hostPool.size <= 1) return
        val nextIdx = (activeHostIndex + 1) % hostPool.size
        cleanupWebView()
        activeHostIndex = nextIdx
        reloadNonce += 1
        val nextHost = hostPool[nextIdx]
        failoverMessage = if (automatic) {
            "${strings.autoFailoverNotice} $nextHost"
        } else {
            null
        }
    }

    // 14-second auto-failover watchdog if a free server stalls before loading
    LaunchedEffect(activeHost, reloadNonce, permissionsGranted, pageLoaded) {
        if (!permissionsGranted || pageLoaded || hostPool.size <= 1) return@LaunchedEffect
        if (autoFailoverCount >= hostPool.size - 1) return@LaunchedEffect
        delay(14_000L)
        if (!pageLoaded) {
            autoFailoverCount += 1
            advanceToNextHost(automatic = true)
        }
    }

    fun cleanupAndLeave() {
        cleanupWebView()
        onLeave()
    }

    DisposableEffect(lecture.id, lecture.roomName, activeHost, reloadNonce) {
        onDispose {
            cleanupWebView()
        }
    }

    BackHandler { cleanupAndLeave() }

    val safeRoom = lecture.roomName
        .replace(Regex("[^A-Za-z0-9-]"), "-")
        .trim('-')
        .ifBlank { "unicore-live-${lecture.id.replace(Regex("[^A-Za-z0-9]"), "")}" }

    val roleLabel = when (userRole) {
        UserRole.SUPER_ADMIN -> strings.roleSuperAdmin
        UserRole.ADMIN -> strings.roleAdmin
        UserRole.DOCTOR -> if (isAr) "دكتور" else "Doctor"
        UserRole.STUDENT -> strings.roleStudent
    }

    val cleanDisplayName = userName.trim().ifBlank { "UniCore User" }
    val jitsiDisplayLabel = "$cleanDisplayName ($roleLabel)"
    val encodedName = Uri.encode(jitsiDisplayLabel)
    val startAudioMuted = userRole == UserRole.STUDENT

    val jitsiUrl = remember(activeHost, safeRoom, encodedName, startAudioMuted) {
        listOf(
            "userInfo.displayName=\"$encodedName\"",
            "config.prejoinPageEnabled=false",
            "config.prejoinConfig.enabled=false",
            "config.disableDeepLinking=true",
            "config.enableWelcomePage=false",
            "config.enableLobbyChat=false",
            "config.enableInsecureRoomNameWarning=false",
            "config.requireDisplayName=false",
            "config.startWithAudioMuted=$startAudioMuted",
            "config.startWithVideoMuted=false",
            "config.disableInviteFunctions=true",
            "interfaceConfig.MOBILE_APP_PROMO=false",
            "interfaceConfig.SHOW_JITSI_WATERMARK=false",
            "interfaceConfig.SHOW_WATERMARK_FOR_GUESTS=false",
            "interfaceConfig.DISABLE_JOIN_LEAVE_NOTIFICATIONS=true",
            "interfaceConfig.HIDE_INVITE_MORE_HEADER=true"
        ).joinToString("&", prefix = "https://$activeHost/$safeRoom#")
    }

    val isHost = canRestartRoom ||
        userRole == UserRole.SUPER_ADMIN ||
        userRole == UserRole.ADMIN ||
        userRole == UserRole.DOCTOR

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightVoid)
            .safeDrawingPadding()
            .testTag("live_lecture_webview_screen")
    ) {
        Surface(
            color = SleekDarkCard,
            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LivePulsePill(label = strings.livePillLabel, isLive = true)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lecture.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${lecture.courseName} • $jitsiDisplayLabel • $activeHost (${activeHostIndex + 1}/${hostPool.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberSpark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { cleanupAndLeave() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("leave_live_lecture_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = strings.leaveClassAction,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            cleanupWebView()
                            reloadNonce += 1
                        },
                        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("retry_live_room_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = AmberSpark, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = strings.retryRoomAction,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }

                    if (hostPool.size > 1) {
                        OutlinedButton(
                            onClick = {
                                autoFailoverCount = 0
                                advanceToNextHost(automatic = false)
                            },
                            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("switch_backup_jitsi_server_button")
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = GoldGlow, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${strings.nextServerAction} (${activeHostIndex + 1}/${hostPool.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://$activeHost/$safeRoom"))
                                )
                            }
                        },
                        border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("open_live_in_browser_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = strings.openExternallyAction,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }

                    if (isHost) {
                        OutlinedButton(
                            onClick = {
                                cleanupWebView()
                                onRestartRoom(lecture)
                                reloadNonce += 1
                            },
                            border = BorderStroke(1.dp, AmberSpark.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("restart_live_room_button")
                        ) {
                            Icon(Icons.Default.Autorenew, contentDescription = null, tint = AmberSpark, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.restartRoomAction,
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberSpark
                            )
                        }
                    }
                }
            }
        }

        if (showNoticeBanner || !failoverMessage.isNullOrBlank()) {
            Surface(
                color = Color(0xFF1A1F38),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = AmberSpark, modifier = Modifier.size(18.dp))
                    Text(
                        text = failoverMessage ?: if (isHost) strings.jitsiWaitingHostNote else strings.jitsiWaitingStudentNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            showNoticeBanner = false
                            failoverMessage = null
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancelAction, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        if (!permissionsGranted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SleekDarkCard),
                    border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.Videocam, contentDescription = null, tint = GoldGlow, modifier = Modifier.size(30.dp))
                            Icon(Icons.Default.Mic, contentDescription = null, tint = GoldGlow, modifier = Modifier.size(30.dp))
                        }
                        Text(
                            text = strings.cameraMicPermissionRequired,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Button(
                            onClick = {
                                mediaPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                )
                            }
                        ) {
                            Text(if (isAr) "سماح بالكاميرا والمايك" else "Allow Camera & Mic")
                        }
                    }
                }
            }
        } else {
            key(activeHost, safeRoom, reloadNonce) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val host = request?.url?.host?.lowercase().orEmpty()
                                    return !isAllowedJitsiHost(host)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank() && url != "about:blank") {
                                        pageLoaded = true
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true &&
                                        !pageLoaded &&
                                        autoFailoverCount < hostPool.size - 1
                                    ) {
                                        autoFailoverCount += 1
                                        view?.post { advanceToNextHost(automatic = true) }
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?
                                ) {
                                    super.onReceivedHttpError(view, request, errorResponse)
                                    if (request?.isForMainFrame == true &&
                                        (errorResponse?.statusCode ?: 200) >= 500 &&
                                        !pageLoaded &&
                                        autoFailoverCount < hostPool.size - 1
                                    ) {
                                        autoFailoverCount += 1
                                        view?.post { advanceToNextHost(automatic = true) }
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    val req = request ?: return
                                    val originHost = req.origin?.host?.lowercase().orEmpty()
                                    if (isAllowedJitsiHost(originHost)) {
                                        req.grant(req.resources)
                                    } else {
                                        req.deny()
                                    }
                                }
                            }
                            loadUrl(jitsiUrl)
                            webViewRef = this
                        }
                    }
                )
            }
        }
    }
}
