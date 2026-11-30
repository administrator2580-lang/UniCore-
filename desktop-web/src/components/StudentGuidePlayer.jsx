import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  BookOpen,
  Gauge,
  Pause,
  Play,
  PlayCircle,
  SkipBack,
  SkipForward,
  Volume2,
  VolumeX
} from 'lucide-react';
import { openExternalHttpsUrl } from '../utils/externalLink';

const GUIDE_CHAPTERS = [
  {
    index: 0,
    startSec: 0,
    endSec: 9,
    timeLabel: '0:00',
    image: '/assets/img_unicore_hero.jpg',
    titleAr: '1. التسجيل وتثبيت الفرقة والسكشن',
    titleEn: '1. Sign In & Placement Lock',
    subtitleAr:
      'سجّل بحساب Google واختر التخصص والفرقة والسكشن بدقة — الاختيار يُحفظ بشكل دائم لعزل بياناتك بأمان.',
    subtitleEn:
      'Sign in with Google and choose your Department, Year & Section once — locked permanently for strict privacy.',
    detailAr:
      'بعد تسجيل الدخول بحساب Google، يطلب منك التطبيق اختيار القسم والفرقة والسكشن مرة واحدة فقط. بمجرد الحفظ لا يمكن للطالب تعديل الفرقة أو السكشن أو الخروج لتبديل الحساب، مما يضمن ظهور ملفاتك ومحادثات سكشنك فقط.',
    detailEn:
      'After signing in with Google, select your Department, Academic Year, and Section carefully. Once saved, placement is locked and student sign-out is disabled so each student only accesses their own year and section workspace.'
  },
  {
    index: 1,
    startSec: 9,
    endSec: 18,
    timeLabel: '0:09',
    image: '/assets/img_guide_courses.jpg',
    titleAr: '2. المقررات والملفات والعمل أوفلاين',
    titleEn: '2. Courses, Library & Offline Mode',
    subtitleAr:
      'تصفّح ملفات ومجلدات سكشنك وفرقتك، احفظ المواد في المفضلة، ونزّل الـ PDF للمذاكرة بدون إنترنت.',
    subtitleEn:
      'Browse files scoped to your year & section, bookmark favorites, and save PDFs for offline study.',
    detailAr:
      'تبويب «المقررات» يعرض لك تلقائياً محاضرات وملفات فرقتك وسكشنك فقط. يمكنك البحث باسم المادة، تفعيل فلتر المفضلة، حفظ ملفات المكتبة للعمل بدون إنترنت، ومشاهدة فيديوهات الشرح المرفقة.',
    detailEn:
      'The Courses tab automatically filters lectures, notes, and library folders for your year and section. Search materials, bookmark favorites, save study PDFs offline, and open attached lecture videos.'
  },
  {
    index: 2,
    startSec: 18,
    endSec: 27,
    timeLabel: '0:18',
    image: '/assets/img_guide_assignments.jpg',
    titleAr: '3. الأسينمنتات وتكامل Google Classroom',
    titleEn: '3. Due Tasks & Google Classroom',
    subtitleAr:
      'تابع واجباتك في «اللي عليا» مع مزامنة مهام Google Classroom وتنبيهات تلقائية قبل التسليم بـ 24 ساعة.',
    subtitleEn:
      'Track deadlines in Due, sync Google Classroom coursework, and receive automatic 24-hour reminders.',
    detailAr:
      'من تبويب «اللي عليا» راقب كل الأسينمنتات الخاصة بفرقتك وسكشنك، اربط مهام Google Classroom بضغطة واحدة، وسيتولى التطبيق إرسال تذكير قبل موعد التسليم بـ 24 ساعة مع متابعة إنجازك.',
    detailEn:
      'Monitor upcoming assignments in the Due tab, import or sync tasks directly from Google Classroom, mark completed deliverables, and receive automatic 24-hour alerts before deadlines.'
  },
  {
    index: 3,
    startSec: 27,
    endSec: 36,
    timeLabel: '0:27',
    image: '/assets/img_ai_tutor_banner.jpg',
    titleAr: '4. الكويزات المحمية والمعلم الذكي AI',
    titleEn: '4. Proctored Quizzes & AI Tutor',
    subtitleAr:
      'الكويزات محمية ضد مغادرة التطبيق أو التقاط الشاشة، واستخدم المعلم الذكي لشرح وتلخيص محاضراتك.',
    subtitleEn:
      'Quizzes enforce anti-cheat protection, while AI Tutor explains and summarizes your lectures on demand.',
    detailAr:
      'أثناء حل الكويز تلتزم الشاشة بمنع الخروج أو لقطات الشاشة (وأي مخالفة تُسجّل وتُغلق المحاولة). وفي تبويب المعلم الذكي يمكنك سؤال الذكاء الاصطناعي عن أي ملف أو محاضرة مع ملخصات فورية.',
    detailEn:
      'Active quizzes block screenshots and leaving the app (violations cancel the attempt until reviewed by Super Admin). In AI Tutor, select any course source to ask questions and generate study summaries.'
  },
  {
    index: 4,
    startSec: 36,
    endSec: 46,
    timeLabel: '0:36',
    image: '/assets/img_guide_campus.jpg',
    titleAr: '5. الجدول، Zoom، شات السكشن، والدعم',
    titleEn: '5. Schedule, Zoom, Section Chat & Support',
    subtitleAr:
      'تابع جدول محاضراتك وبث Zoom وشات سكشنك المعزول، وتواصل مع الإدارة من صفحة الحساب.',
    subtitleEn:
      'Follow your weekly schedule, live Zoom rooms, isolated section chat, and support tickets in Account.',
    detailAr:
      'يجمع «الحرم الجامعي» جدول المحاضرات والسكاشن، روابط Zoom المباشرة، وتعليمات الدفعة، كما يفتح لك تبويب «الشات» غرفة سكشنك وفرقتك المعزولة، ومن «الحساب» يمكنك مراسلة الأدمن أو ضبط المظهر واللغة.',
    detailEn:
      'Campus Hub brings together your weekly schedule, live Zoom lectures, pinned notices, and Pomodoro break zone. The Chat tab locks cleanly to your Section room, and Account lets you message support or switch language/theme.'
  }
];

const TOTAL_SECONDS = 46;

function formatSec(sec) {
  const s = Math.max(0, Math.floor(sec));
  const mins = Math.floor(s / 60);
  const rem = s % 60;
  return `${String(mins).padStart(2, '0')}:${String(rem).padStart(2, '0')}`;
}

export default function StudentGuidePlayer({ strings, language, systemSettings, onShowToast }) {
  const isAr = language === 'ARABIC';
  const videoRef = useRef(null);
  const lastSpokenRef = useRef(-1);

  const [isPlaying, setIsPlaying] = useState(false);
  const [currentSec, setCurrentSec] = useState(0);
  const [durationSec, setDurationSec] = useState(TOTAL_SECONDS);
  const [speed125, setSpeed125] = useState(false);
  const [ttsEnabled, setTtsEnabled] = useState(false);

  const activeChapter = useMemo(() => {
    let chosen = GUIDE_CHAPTERS[0];
    for (const ch of GUIDE_CHAPTERS) {
      if (currentSec >= ch.startSec) chosen = ch;
    }
    return chosen;
  }, [currentSec]);

  const speakChapter = (chapter) => {
    if (!ttsEnabled || typeof window === 'undefined' || !window.speechSynthesis) return;
    try {
      window.speechSynthesis.cancel();
      const text = isAr
        ? `${chapter.titleAr}. ${chapter.subtitleAr}`
        : `${chapter.titleEn}. ${chapter.subtitleEn}`;
      const utter = new SpeechSynthesisUtterance(text);
      utter.lang = isAr ? 'ar-EG' : 'en-US';
      utter.rate = speed125 ? 1.15 : 1.0;
      window.speechSynthesis.speak(utter);
    } catch {
      // SpeechSynthesis unsupported
    }
  };

  useEffect(() => {
    return () => {
      if (typeof window !== 'undefined' && window.speechSynthesis) {
        try {
          window.speechSynthesis.cancel();
        } catch {
          // ignore
        }
      }
    };
  }, []);

  useEffect(() => {
    const vid = videoRef.current;
    if (vid) vid.playbackRate = speed125 ? 1.25 : 1.0;
  }, [speed125]);

  useEffect(() => {
    if (!ttsEnabled || !isPlaying) {
      lastSpokenRef.current = -1;
      if (typeof window !== 'undefined' && window.speechSynthesis) {
        try {
          window.speechSynthesis.cancel();
        } catch {
          // ignore
        }
      }
      return;
    }
    if (lastSpokenRef.current !== activeChapter.index) {
      lastSpokenRef.current = activeChapter.index;
      speakChapter(activeChapter);
    }
  }, [ttsEnabled, isPlaying, activeChapter.index, isAr]);

  const togglePlay = async () => {
    const vid = videoRef.current;
    if (!vid) return;
    if (vid.paused) {
      try {
        vid.playbackRate = speed125 ? 1.25 : 1.0;
        await vid.play();
        setIsPlaying(true);
      } catch {
        setIsPlaying(false);
      }
    } else {
      vid.pause();
      setIsPlaying(false);
    }
  };

  const seekTo = async (sec, autoPlay = isPlaying) => {
    const clamped = Math.max(0, Math.min(durationSec - 0.1, sec));
    setCurrentSec(clamped);
    const vid = videoRef.current;
    if (vid) {
      vid.currentTime = clamped;
      if (autoPlay && vid.paused) {
        try {
          vid.playbackRate = speed125 ? 1.25 : 1.0;
          await vid.play();
          setIsPlaying(true);
        } catch {
          setIsPlaying(false);
        }
      }
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
      <div className="m3-card" style={{ gap: '12px' }}>
        <div className="row-gap">
          <BookOpen size={22} style={{ color: 'var(--primary)' }} />
          <div>
            <h3 style={{ margin: 0 }}>
              {isAr ? 'دليل استخدام UniCore التفاعلي للطلاب' : 'Interactive UniCore Student Video Guide'}
            </h3>
            <div className="muted" style={{ fontSize: '0.84rem' }}>
              {isAr
                ? 'فيديو توضيحي بالذكاء الاصطناعي مع فصول تفاعلية، ترجمة متزامنة، وتعليق صوتي خطوة بخطوة.'
                : 'AI-illustrated walkthrough video with interactive chapters, synced captions, and step-by-step voiceover.'}
            </div>
          </div>
        </div>

        {/* 16:9 Interactive Video Stage */}
        <div className="guide-stage" onClick={togglePlay}>
          <video
            ref={videoRef}
            src="/assets/unicore_student_guide.mp4"
            poster={activeChapter.image}
            loop
            playsInline
            onLoadedMetadata={(e) => {
              const d = Number(e.currentTarget.duration);
              if (Number.isFinite(d) && d > 1) setDurationSec(Math.round(d));
            }}
            onTimeUpdate={(e) => setCurrentSec(e.currentTarget.currentTime)}
            onPlay={() => setIsPlaying(true)}
            onPause={() => setIsPlaying(false)}
          />
          <div className="guide-stage-overlay" />
          <span className="pill pill-primary guide-chapter-pill">
            {isAr ? activeChapter.titleAr : activeChapter.titleEn}
          </span>
          {!isPlaying ? (
            <div className="guide-center-play" aria-label={isAr ? 'تشغيل الفيديو' : 'Play video'}>
              <Play size={28} />
            </div>
          ) : null}
          <div className="guide-caption" dir={isAr ? 'rtl' : 'ltr'}>
            {isAr ? activeChapter.subtitleAr : activeChapter.subtitleEn}
          </div>
        </div>

        {/* Timeline Scrubber */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
          <input
            type="range"
            min={0}
            max={durationSec}
            step={0.25}
            value={Math.min(durationSec, currentSec)}
            onChange={(e) => seekTo(Number(e.target.value), isPlaying)}
            style={{ width: '100%', accentColor: 'var(--primary)', cursor: 'pointer' }}
          />
          <div className="row-between muted" style={{ fontSize: '0.78rem' }}>
            <span>{formatSec(currentSec)}</span>
            <span>{formatSec(durationSec)}</span>
          </div>
        </div>

        {/* Transport Controls */}
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <button
              type="button"
              className="icon-btn tonal"
              onClick={() => {
                const prev = Math.max(0, activeChapter.index - 1);
                seekTo(GUIDE_CHAPTERS[prev].startSec, true);
              }}
              title={isAr ? 'الفصل السابق' : 'Previous chapter'}
            >
              <SkipBack size={18} />
            </button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={togglePlay}
            >
              {isPlaying ? <Pause size={17} /> : <Play size={17} />}
              <span>{isPlaying ? (isAr ? 'إيقاف مؤقت' : 'Pause') : isAr ? 'تشغيل الشرح' : 'Play Guide'}</span>
            </button>
            <button
              type="button"
              className="icon-btn tonal"
              onClick={() => {
                const next = Math.min(GUIDE_CHAPTERS.length - 1, activeChapter.index + 1);
                seekTo(GUIDE_CHAPTERS[next].startSec, true);
              }}
              title={isAr ? 'الفصل التالي' : 'Next chapter'}
            >
              <SkipForward size={18} />
            </button>
          </div>

          <div className="row-gap">
            <button
              type="button"
              className={`m3-chip ${speed125 ? 'selected' : ''}`}
              onClick={() => setSpeed125((s) => !s)}
            >
              <Gauge size={14} />
              <span>{speed125 ? '1.25x' : '1x'}</span>
            </button>
            <button
              type="button"
              className={`m3-chip ${ttsEnabled ? 'selected' : ''}`}
              onClick={() => {
                const next = !ttsEnabled;
                setTtsEnabled(next);
                if (!next && typeof window !== 'undefined' && window.speechSynthesis) {
                  window.speechSynthesis.cancel();
                }
              }}
            >
              {ttsEnabled ? <Volume2 size={14} /> : <VolumeX size={14} />}
              <span>{isAr ? 'تعليق صوتي' : 'Voiceover'}</span>
            </button>
          </div>
        </div>

        {/* Chapter Jump Chips */}
        <div className="chip-scroll">
          {GUIDE_CHAPTERS.map((ch) => (
            <button
              key={ch.index}
              type="button"
              className={`m3-chip ${activeChapter.index === ch.index ? 'selected' : ''}`}
              onClick={() => seekTo(ch.startSec, true)}
            >
              {ch.timeLabel} • {(isAr ? ch.titleAr : ch.titleEn).replace(/^\d+\.\s*/, '')}
            </button>
          ))}
        </div>

        {/* Optional Super Admin Tutorial Video External Link */}
        {systemSettings?.tutorialVideoUrl ? (
          <button
            type="button"
            className="btn btn-tonal"
            onClick={() => openExternalHttpsUrl(systemSettings.tutorialVideoUrl, onShowToast)}
          >
            <PlayCircle size={18} />
            <span>{systemSettings?.tutorialVideoTitle || strings.watchTutorialAction}</span>
          </button>
        ) : null}
      </div>

      {/* Detailed Illustrated Step Cards */}
      {GUIDE_CHAPTERS.map((ch) => {
        const active = activeChapter.index === ch.index;
        return (
          <div
            key={ch.index}
            className={`m3-card guide-step-card ${active ? 'accent-secondary' : ''}`}
            style={{
              cursor: 'pointer',
              borderColor: active ? 'var(--primary)' : undefined
            }}
            onClick={() => seekTo(ch.startSec, true)}
          >
            <img
              src={ch.image}
              alt={isAr ? ch.titleAr : ch.titleEn}
              className="guide-step-thumb"
            />
            <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: '4px' }}>
              <div className="row-gap" style={{ flexWrap: 'wrap' }}>
                <span className="pill pill-secondary" style={{ fontSize: '0.75rem', padding: '2px 8px' }}>
                  {ch.timeLabel}
                </span>
                <strong style={{ fontSize: '0.96rem' }}>
                  {isAr ? ch.titleAr : ch.titleEn}
                </strong>
              </div>
              <div className="muted" style={{ fontSize: '0.86rem', lineHeight: 1.55 }}>
                {isAr ? ch.detailAr : ch.detailEn}
              </div>
            </div>
          </div>
        );
      })}
    </div>
  );
}
