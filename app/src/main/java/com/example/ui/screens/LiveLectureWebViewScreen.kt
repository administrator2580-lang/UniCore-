package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.ui.theme.GoldGlow
import com.example.ui.theme.MidnightVoid

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveLectureWebViewScreen(
    lecture: Lecture,
    userName: String,
    userRole: UserRole,
    onLeave: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isAr = strings.language == AppLanguage.ARABIC

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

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

    fun cleanupAndLeave() {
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
        onLeave()
    }

    DisposableEffect(lecture.id) {
        onDispose {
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
    }

    BackHandler { cleanupAndLeave() }

    val safeRoom = lecture.roomName
        .replace(Regex("[^A-Za-z0-9_-]"), "")
        .ifBlank { "unicore_live_${lecture.id}" }
    val encodedName = Uri.encode(userName.ifBlank { "UniCore User" })
    val jitsiUrl = remember(safeRoom, encodedName) {
        "https://meet.jit.si/$safeRoom#userInfo.displayName=\"$encodedName\"&config.prejoinPageEnabled=false&config.disableDeepLinking=true"
    }

    val roleLabel = when (userRole) {
        UserRole.SUPER_ADMIN -> strings.roleSuperAdmin
        UserRole.ADMIN -> strings.roleAdmin
        UserRole.DOCTOR -> if (isAr) "دكتور" else "Doctor"
        UserRole.STUDENT -> strings.roleStudent
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightVoid)
            .safeDrawingPadding()
            .testTag("live_lecture_webview_screen")
    ) {
        Surface(
            color = Color(0xFF0F1528),
            border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                            text = "${lecture.courseName} • $userName ($roleLabel)",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldGlow,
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
        }

        if (!permissionsGranted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldGlow.copy(alpha = 0.5f))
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
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            }
        } else {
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
                                return host != "meet.jit.si" && !host.endsWith(".jit.si")
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onPermissionRequest(request: PermissionRequest?) {
                                val req = request ?: return
                                val originHost = req.origin?.host?.lowercase().orEmpty()
                                if (originHost == "meet.jit.si" || originHost.endsWith(".jit.si")) {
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
