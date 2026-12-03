import React from 'react';
import { LogOut, Radio, ShieldCheck, Video } from 'lucide-react';

export default function LiveLectureModal({
  lecture,
  userProfile,
  userRole,
  strings,
  onLeave
}) {
  if (!lecture) return null;

  const safeRoom = String(lecture.roomName || lecture.id || 'unicore_live')
    .replace(/[^a-zA-Z0-9_-]/g, '')
    .slice(0, 80) || 'unicore_live';

  const displayName = String(userProfile?.displayName || 'UniCore User').trim() || 'UniCore User';
  const roleLabel =
    userRole === 'SUPER_ADMIN'
      ? strings.roleSuperAdmin
      : userRole === 'ADMIN'
        ? strings.roleAdmin
        : userRole === 'DOCTOR'
          ? strings.roleDoctor
          : strings.roleStudent;

  const startMuted = userRole === 'STUDENT' ? 'true' : 'false';
  const jitsiHash = [
    `userInfo.displayName="${encodeURIComponent(displayName)}"`,
    'config.prejoinPageEnabled=false',
    'config.disableDeepLinking=true',
    `config.startWithAudioMuted=${startMuted}`,
    'interfaceConfig.SHOW_JITSI_WATERMARK=false',
    'interfaceConfig.SHOW_WATERMARK_FOR_GUESTS=false'
  ].join('&');

  const jitsiSrc = `https://meet.jit.si/${safeRoom}#${jitsiHash}`;

  return (
    <div className="live-lecture-overlay" role="dialog" aria-modal="true" aria-label={lecture.title}>
      <div className="live-lecture-header">
        <div className="row-gap" style={{ minWidth: 0, flexWrap: 'wrap' }}>
          <span className="pill" style={{ background: 'rgba(239,68,68,0.18)', color: '#FCA5A5', border: '1px solid rgba(239,68,68,0.5)' }}>
            <span className="live-dot-pulse" />
            <span>{strings.lectureStatusLive}</span>
          </span>
          <div style={{ minWidth: 0 }}>
            <div style={{ fontWeight: 800, fontSize: '1rem', color: '#FFFFFF', display: 'flex', alignItems: 'center', gap: '6px' }}>
              <Video size={16} style={{ color: '#FBBF24' }} />
              <span>{lecture.title}</span>
            </div>
            <div style={{ fontSize: '0.78rem', color: 'rgba(255,255,255,0.72)' }}>
              {[lecture.courseName, lecture.doctorName, lecture.year !== 'ALL' ? lecture.year : null].filter(Boolean).join(' • ')}
            </div>
          </div>
        </div>

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <span className="pill pill-primary">
            <ShieldCheck size={14} />
            <span>{displayName} ({roleLabel})</span>
          </span>
          <span className="pill pill-secondary" title={safeRoom}>
            <Radio size={13} />
            <span>{safeRoom}</span>
          </span>
          <button
            type="button"
            className="btn"
            style={{
              background: '#DC2626',
              color: '#FFFFFF',
              minHeight: '40px',
              padding: '8px 16px',
              borderRadius: '12px'
            }}
            onClick={onLeave}
          >
            <LogOut size={16} />
            <span>{strings.leaveClassAction}</span>
          </button>
        </div>
      </div>

      <div className="live-lecture-frame-wrap">
        <iframe
          key={safeRoom}
          src={jitsiSrc}
          className="live-lecture-iframe"
          title={lecture.title || 'UniCore Live Lecture'}
          allow="camera; microphone; display-capture; fullscreen; autoplay; clipboard-write"
          allowFullScreen
        />
      </div>
    </div>
  );
}
