package com.example.ui.screens

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.SystemSettings
import com.example.data.preferences.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import kotlinx.coroutines.delay
import java.util.Locale

private data class GuideChapter(
    val index: Int,
    val startMs: Int,
    val endMs: Int,
    val timeLabel: String,
    val drawableRes: Int,
    val titleAr: String,
    val titleEn: String,
    val subtitleAr: String,
    val subtitleEn: String,
    val detailAr: String,
    val detailEn: String
)

private val guideChapters = listOf(
    GuideChapter(
        index = 0,
        startMs = 0,
        endMs = 9000,
        timeLabel = "0:00",
        drawableRes = R.drawable.img_unicore_hero,
        titleAr = "1. التسجيل وتثبيت الفرقة والسكشن",
        titleEn = "1. Sign In & Placement Lock",
        subtitleAr = "سجّل بحساب Google واختر التخصص والفرقة والسكشن بدقة — الاختيار يُحفظ بشكل دائم لعزل بياناتك بأمان.",
        subtitleEn = "Sign in with Google and choose your Department, Year & Section once — locked permanently for strict privacy.",
        detailAr = "بعد تسجيل الدخول بحساب Google، يطلب منك التطبيق اختيار القسم والفرقة والسكشن مرة واحدة فقط. بمجرد الحفظ لا يمكن للطالب تعديل الفرقة أو السكشن أو الخروج لتبديل الحساب، مما يضمن ظهور ملفاتك ومحادثات سكشنك فقط.",
        detailEn = "After signing in with Google, select your Department, Academic Year, and Section carefully. Once saved, placement is locked and student sign-out is disabled so each student only accesses their own year and section workspace."
    ),
    GuideChapter(
        index = 1,
        startMs = 9000,
        endMs = 18000,
        timeLabel = "0:09",
        drawableRes = R.drawable.img_guide_courses,
        titleAr = "2. المقررات والملفات والعمل أوفلاين",
        titleEn = "2. Courses, Library & Offline Mode",
        subtitleAr = "تصفّح ملفات ومجلدات سكشنك وفرقتك، احفظ المواد في المفضلة، ونزّل الـ PDF للمذاكرة بدون إنترنت.",
        subtitleEn = "Browse files scoped to your year & section, bookmark favorites, and save PDFs for offline study.",
        detailAr = "تبويب «المقررات» يعرض لك تلقائياً محاضرات وملفات فرقتك وسكشنك فقط. يمكنك البحث باسم المادة، تفعيل فلتر المفضلة، حفظ ملفات المكتبة للعمل بدون إنترنت، ومشاهدة فيديوهات الشرح المرفقة.",
        detailEn = "The Courses tab automatically filters lectures, notes, and library folders for your year and section. Search materials, bookmark favorites, save study PDFs offline, and open attached lecture videos."
    ),
    GuideChapter(
        index = 2,
        startMs = 18000,
        endMs = 27000,
        timeLabel = "0:18",
        drawableRes = R.drawable.img_guide_assignments,
        titleAr = "3. الأسينمنتات وتكامل Google Classroom",
        titleEn = "3. Due Tasks & Google Classroom",
        subtitleAr = "تابع واجباتك في «اللي عليا» مع مزامنة مهام Google Classroom وتنبيهات تلقائية قبل التسليم بـ 24 ساعة.",
        subtitleEn = "Track deadlines in Due, sync Google Classroom coursework, and receive automatic 24-hour reminders.",
        detailAr = "من تبويب «اللي عليا» راقب كل الأسينمنتات الخاصة بفرقتك وسكشنك، اربط مهام Google Classroom بضغطة واحدة، وسيتولى التطبيق إرسال تذكير قبل موعد التسليم بـ 24 ساعة مع متابعة إنجازك.",
        detailEn = "Monitor upcoming assignments in the Due tab, import or sync tasks directly from Google Classroom, mark completed deliverables, and receive automatic 24-hour alerts before deadlines."
    ),
    GuideChapter(
        index = 3,
        startMs = 27000,
        endMs = 36000,
        timeLabel = "0:27",
        drawableRes = R.drawable.img_ai_tutor_banner,
        titleAr = "4. الكويزات المحمية والمعلم الذكي AI",
        titleEn = "4. Proctored Quizzes & AI Tutor",
        subtitleAr = "الكويزات محمية ضد مغادرة التطبيق أو التقاط الشاشة، واستخدم المعلم الذكي لشرح وتلخيص محاضراتك.",
        subtitleEn = "Quizzes enforce anti-cheat protection, while AI Tutor explains and summarizes your lectures on demand.",
        detailAr = "أثناء حل الكويز تلتزم الشاشة بمنع الخروج أو لقطات الشاشة (وأي مخالفة تُسجّل وتُغلق المحاولة). وفي تبويب المعلم الذكي يمكنك سؤال الذكاء الاصطناعي عن أي ملف أو محاضرة مع ملخصات فورية.",
        detailEn = "Active quizzes block screenshots and leaving the app (violations cancel the attempt until reviewed by Super Admin). In AI Tutor, select any course source to ask questions and generate study summaries."
    ),
    GuideChapter(
        index = 4,
        startMs = 36000,
        endMs = 46000,
        timeLabel = "0:36",
        drawableRes = R.drawable.img_guide_campus,
        titleAr = "5. الجدول، Zoom، شات السكشن، والدعم",
        titleEn = "5. Schedule, Zoom, Section Chat & Support",
        subtitleAr = "تابع جدول محاضراتك وبث Zoom وشات سكشنك المعزول، وتواصل مع الإدارة من صفحة الحساب.",
        subtitleEn = "Follow your weekly schedule, live Zoom rooms, isolated section chat, and support tickets in Account.",
        detailAr = "يجمع «الحرم الجامعي» جدول المحاضرات والسكاشن، روابط Zoom المباشرة، وتعليمات الدفعة، كما يفتح لك تبويب «الشات» غرفة سكشنك وفرقتك المعزولة، ومن «الحساب» يمكنك مراسلة الأدمن أو ضبط المظهر واللغة.",
        detailEn = "Campus Hub brings together your weekly schedule, live Zoom lectures, pinned notices, and Pomodoro break zone. The Chat tab locks cleanly to your Section room, and Account lets you message support or switch language/theme."
    )
)

private const val TOTAL_VIDEO_MS = 46_000

@Composable
fun StudentGuidePlayer(
    settings: SystemSettings,
    onWatchVideo: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAr = strings.language == AppLanguage.ARABIC

    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var currentMs by remember { mutableIntStateOf(0) }
    var sliderDragMs by remember { mutableFloatStateOf(-1f) }
    var speed125 by remember { mutableStateOf(false) }
    var ttsEnabled by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var lastSpokenChapter by remember { mutableIntStateOf(-1) }
    var playerError by remember { mutableStateOf(false) }

    val mediaPlayerRef = remember { arrayOfNulls<MediaPlayer>(1) }
    val surfaceRef = remember { arrayOfNulls<Surface>(1) }

    val activeChapter = remember(currentMs) {
        guideChapters.lastOrNull { currentMs >= it.startMs } ?: guideChapters.first()
    }

    val ttsEngine = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
            }
        }
        engine
    }

    fun speakChapter(chapter: GuideChapter) {
        if (!ttsEnabled || !ttsReady) return
        val locale = if (isAr) Locale("ar") else Locale.US
        runCatching {
            ttsEngine.language = locale
            val textToSpeak = if (isAr) {
                "${chapter.titleAr}. ${chapter.subtitleAr}"
            } else {
                "${chapter.titleEn}. ${chapter.subtitleEn}"
            }
            ttsEngine.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, "guide_ch_${chapter.index}")
        }
    }

    fun applySpeed(mp: MediaPlayer?, faster: Boolean) {
        if (mp == null || !isPrepared) return
        runCatching {
            val rate = if (faster) 1.25f else 1.0f
            mp.playbackParams = PlaybackParams().setSpeed(rate)
        }
    }

    fun seekAndSync(targetMs: Int, startPlaying: Boolean = isPlaying) {
        val clamped = targetMs.coerceIn(0, TOTAL_VIDEO_MS - 100)
        currentMs = clamped
        val mp = mediaPlayerRef[0]
        if (mp != null && isPrepared) {
            runCatching {
                mp.seekTo(clamped)
                if (startPlaying && !mp.isPlaying) {
                    mp.start()
                    applySpeed(mp, speed125)
                }
            }
        }
        isPlaying = startPlaying
    }

    // Lifecycle pause handling
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isPlaying = false
                runCatching {
                    mediaPlayerRef[0]?.takeIf { it.isPlaying }?.pause()
                }
                runCatching { ttsEngine.stop() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Cleanup MediaPlayer & TTS on dispose
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                mediaPlayerRef[0]?.stop()
            }
            runCatching {
                mediaPlayerRef[0]?.release()
            }
            mediaPlayerRef[0] = null
            runCatching {
                surfaceRef[0]?.release()
            }
            surfaceRef[0] = null
            runCatching {
                ttsEngine.stop()
                ttsEngine.shutdown()
            }
        }
    }

    // Progress polling while playing
    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying) {
            val mp = mediaPlayerRef[0]
            if (mp != null && isPrepared) {
                runCatching {
                    currentMs = mp.currentPosition.coerceIn(0, TOTAL_VIDEO_MS)
                }
            }
            delay(250L)
        }
    }

    // Auto-speak active chapter when voiceover is enabled
    LaunchedEffect(ttsEnabled, isPlaying, activeChapter.index, isAr) {
        if (!ttsEnabled || !isPlaying) {
            lastSpokenChapter = -1
            runCatching { ttsEngine.stop() }
            return@LaunchedEffect
        }
        if (lastSpokenChapter != activeChapter.index) {
            lastSpokenChapter = activeChapter.index
            speakChapter(activeChapter)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Video Player Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isAr) "دليل استخدام UniCore التفاعلي للطلاب" else "Interactive UniCore Student Video Guide",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isAr) {
                            "فيديو توضيحي بالذكاء الاصطناعي مع فصول تفاعلية، ترجمة متزامنة، وتعليق صوتي خطوة بخطوة."
                        } else {
                            "AI-illustrated walkthrough video with interactive chapters, synced captions, and step-by-step voiceover."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // 16:9 TextureView Video Stage
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0C1220))
                            .clickable {
                                val next = !isPlaying
                                isPlaying = next
                                val mp = mediaPlayerRef[0]
                                if (mp != null && isPrepared) {
                                    runCatching {
                                        if (next) {
                                            mp.start()
                                            applySpeed(mp, speed125)
                                        } else {
                                            mp.pause()
                                        }
                                    }
                                }
                            }
                    ) {
                        // Chapter artwork fallback behind TextureView
                        Image(
                            painter = painterResource(id = activeChapter.drawableRes),
                            contentDescription = if (isAr) activeChapter.titleAr else activeChapter.titleEn,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (!playerError) {
                            AndroidView(
                                factory = { ctx ->
                                    TextureView(ctx).apply {
                                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                            override fun onSurfaceTextureAvailable(
                                                st: SurfaceTexture,
                                                width: Int,
                                                height: Int
                                            ) {
                                                val s = Surface(st)
                                                surfaceRef[0] = s
                                                if (mediaPlayerRef[0] == null) {
                                                    runCatching {
                                                        val mp = MediaPlayer().apply {
                                                            val uri = Uri.parse(
                                                                "android.resource://${ctx.packageName}/${R.raw.unicore_student_guide}"
                                                            )
                                                            setDataSource(ctx, uri)
                                                            setSurface(s)
                                                            isLooping = true
                                                            setOnPreparedListener { readyMp ->
                                                                isPrepared = true
                                                                if (currentMs > 0) {
                                                                    runCatching { readyMp.seekTo(currentMs) }
                                                                }
                                                                if (isPlaying) {
                                                                    runCatching {
                                                                        readyMp.start()
                                                                        applySpeed(readyMp, speed125)
                                                                    }
                                                                }
                                                            }
                                                            setOnErrorListener { _, _, _ ->
                                                                playerError = true
                                                                true
                                                            }
                                                            prepareAsync()
                                                        }
                                                        mediaPlayerRef[0] = mp
                                                    }.onFailure {
                                                        playerError = true
                                                    }
                                                } else {
                                                    runCatching { mediaPlayerRef[0]?.setSurface(s) }
                                                }
                                            }

                                            override fun onSurfaceTextureSizeChanged(
                                                st: SurfaceTexture,
                                                width: Int,
                                                height: Int
                                            ) = Unit

                                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                                runCatching { mediaPlayerRef[0]?.setSurface(null) }
                                                runCatching { surfaceRef[0]?.release() }
                                                surfaceRef[0] = null
                                                return true
                                            }

                                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Gradient & Subtitle overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.80f)
                                        )
                                    )
                                )
                        )

                        // Chapter Pill top-start
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = if (isAr) activeChapter.titleAr else activeChapter.titleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        // Center Play prompt when paused
                        if (!isPlaying) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = if (isAr) "تشغيل الفيديو" else "Play Video",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        // Live Synced Caption at bottom
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.68f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (isAr) activeChapter.subtitleAr else activeChapter.subtitleEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Timeline Scrubber
                    val effectiveSliderPos = if (sliderDragMs >= 0f) sliderDragMs else currentMs.toFloat()
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Slider(
                            value = effectiveSliderPos.coerceIn(0f, TOTAL_VIDEO_MS.toFloat()),
                            onValueChange = { sliderDragMs = it },
                            onValueChangeFinished = {
                                val target = sliderDragMs.toInt()
                                sliderDragMs = -1f
                                seekAndSync(target, startPlaying = isPlaying)
                            },
                            valueRange = 0f..TOTAL_VIDEO_MS.toFloat(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("guide_seek_slider")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatGuideTime(effectiveSliderPos.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "00:46",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val prevIdx = (activeChapter.index - 1).coerceAtLeast(0)
                                    seekAndSync(guideChapters[prevIdx].startMs, startPlaying = true)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("guide_prev_chapter")
                            ) {
                                Icon(
                                    Icons.Default.SkipPrevious,
                                    contentDescription = if (isAr) "الفصل السابق" else "Previous chapter"
                                )
                            }

                            FilledIconButton(
                                onClick = {
                                    val next = !isPlaying
                                    isPlaying = next
                                    val mp = mediaPlayerRef[0]
                                    if (mp != null && isPrepared) {
                                        runCatching {
                                            if (next) {
                                                mp.start()
                                                applySpeed(mp, speed125)
                                            } else {
                                                mp.pause()
                                            }
                                        }
                                    }
                                    if (!next) runCatching { ttsEngine.stop() }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("guide_play_pause")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) {
                                        if (isAr) "إيقاف مؤقت" else "Pause"
                                    } else {
                                        if (isAr) "تشغيل" else "Play"
                                    }
                                )
                            }

                            IconButton(
                                onClick = {
                                    val nextIdx = (activeChapter.index + 1).coerceAtMost(guideChapters.lastIndex)
                                    seekAndSync(guideChapters[nextIdx].startMs, startPlaying = true)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("guide_next_chapter")
                            ) {
                                Icon(
                                    Icons.Default.SkipNext,
                                    contentDescription = if (isAr) "الفصل التالي" else "Next chapter"
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = speed125,
                                onClick = {
                                    val nextSpeed = !speed125
                                    speed125 = nextSpeed
                                    applySpeed(mediaPlayerRef[0], nextSpeed)
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(if (speed125) "1.25x" else "1x") },
                                modifier = Modifier.testTag("guide_speed_chip")
                            )

                            FilterChip(
                                selected = ttsEnabled,
                                onClick = {
                                    val nextTts = !ttsEnabled
                                    ttsEnabled = nextTts
                                    if (!nextTts) {
                                        runCatching { ttsEngine.stop() }
                                    } else if (isPlaying) {
                                        lastSpokenChapter = activeChapter.index
                                        speakChapter(activeChapter)
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (ttsEnabled) {
                                            Icons.AutoMirrored.Filled.VolumeUp
                                        } else {
                                            Icons.AutoMirrored.Filled.VolumeOff
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (isAr) "تعليق صوتي" else "Voiceover") },
                                modifier = Modifier.testTag("guide_tts_toggle")
                            )
                        }
                    }

                    // Chapter Jump Chips
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        guideChapters.forEach { chapter ->
                            FilterChip(
                                selected = activeChapter.index == chapter.index,
                                onClick = { seekAndSync(chapter.startMs, startPlaying = true) },
                                label = {
                                    Text(
                                        text = "${chapter.timeLabel} • ${if (isAr) chapter.titleAr.substringAfter(". ") else chapter.titleEn.substringAfter(". ")}",
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("guide_chapter_chip_${chapter.index}")
                            )
                        }
                    }

                    // Optional Super Admin External Tutorial Video Link
                    val externalVideoUrl = settings.tutorialVideoUrl
                    if (!externalVideoUrl.isNullOrBlank()) {
                        Button(
                            onClick = { onWatchVideo(externalVideoUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("watch_tutorial_video_button")
                        ) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(settings.tutorialVideoTitle?.takeIf { it.isNotBlank() } ?: strings.watchTutorialButton)
                        }
                    }
                }
            }
        }

        // 5 Detailed Step Cards with AI Artwork
        itemsIndexed(guideChapters, key = { _, c -> c.index }) { idx, chapter ->
            val isActive = activeChapter.index == chapter.index
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { seekAndSync(chapter.startMs, startPlaying = true) },
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    width = if (isActive) 1.5.dp else 1.dp,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = chapter.drawableRes),
                        contentDescription = if (isAr) chapter.titleAr else chapter.titleEn,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 104.dp, height = 74.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = chapter.timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = if (isAr) chapter.titleAr else chapter.titleEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (isAr) chapter.detailAr else chapter.detailEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun formatGuideTime(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%02d:%02d".format(mins, secs)
}
