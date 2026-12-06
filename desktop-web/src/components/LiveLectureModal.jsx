import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ExternalLink,
  Info,
  LogOut,
  Radio,
  RefreshCw,
  RotateCcw,
  Server,
  ShieldCheck,
  Video,
  X
} from 'lucide-react';
import { validateJitsiDomain } from '../security/validators';

export const FREE_JITSI_COMMUNITY_POOL = [
  'meet.ffmuc.net',
  'jitsi.riot.im',
  'framatalk.org',
  'meet.mayfirst.org',
  'meet.jit.si'
];

const jitsiScriptPromises = new Map();

function ensureJitsiExternalApiLoaded(domain = 'meet.ffmuc.net') {
  if (typeof window === 'undefined') return Promise.reject(new Error('No window'));
  if (jitsiScriptPromises.has(domain)) return jitsiScriptPromises.get(domain);

  const promise = new Promise((resolve, reject) => {
    if (window.JitsiMeetExternalAPI && document.querySelector(`script[data-jitsi-domain="${domain}"]`)) {
      resolve(window.JitsiMeetExternalAPI);
      return;
    }
    const script = document.createElement('script');
    script.src = `https://${domain}/external_api.js`;
    script.async = true;
    script.dataset.jitsiDomain = domain;
    script.onload = () => {
      if (window.JitsiMeetExternalAPI) resolve(window.JitsiMeetExternalAPI);
      else reject(new Error('Jitsi External API unavailable'));
    };
    script.onerror = () => {
      jitsiScriptPromises.delete(domain);
      reject(new Error(`Failed to load Jitsi External API from ${domain}`));
    };
    document.head.appendChild(script);
  });
  jitsiScriptPromises.set(domain, promise);
  return promise;
}

export default function LiveLectureModal({
  lecture,
  userProfile,
  userRole,
  systemSettings = null,
  strings,
  canRestartRoom = false,
  onRestartRoom,
  onLeave
}) {
  const containerRef = useRef(null);
  const apiRef = useRef(null);
  const [reloadNonce, setReloadNonce] = useState(0);
  const [useIframeFallback, setUseIframeFallback] = useState(false);
  const [activeHostIdx, setActiveHostIdx] = useState(0);
  const [roomReady, setRoomReady] = useState(false);
  const [autoFailoverCount, setAutoFailoverCount] = useState(0);
  const [failoverBanner, setFailoverBanner] = useState('');
  const [showWaitingNotice, setShowWaitingNotice] = useState(true);
  const [restarting, setRestarting] = useState(false);

  const hostPool = useMemo(() => {
    const primary = validateJitsiDomain(systemSettings?.jitsiDomain, false).value || 'meet.ffmuc.net';
    const fallback = validateJitsiDomain(systemSettings?.jitsiFallbackDomain, false).value || 'meet.ffmuc.net';
    return Array.from(
      new Set([primary, fallback, ...FREE_JITSI_COMMUNITY_POOL].map((h) => String(h).trim().toLowerCase()).filter(Boolean))
    );
  }, [systemSettings?.jitsiDomain, systemSettings?.jitsiFallbackDomain]);

  useEffect(() => {
    setActiveHostIdx(0);
    setAutoFailoverCount(0);
    setFailoverBanner('');
  }, [lecture?.id, hostPool]);

  const activeDomain = hostPool[activeHostIdx % hostPool.length] || 'meet.ffmuc.net';

  const safeRoom = useMemo(() => {
    const raw = String(lecture?.roomName || lecture?.id || 'unicore-live')
      .toLowerCase()
      .replace(/[^a-z0-9-]+/g, '-')
      .replace(/^-+|-+$/g, '')
      .slice(0, 64);
    return raw.length >= 6 ? raw : `unicore-live-${raw || 'room'}`;
  }, [lecture?.roomName, lecture?.id]);

  const displayName = String(userProfile?.displayName || 'UniCore User').trim() || 'UniCore User';
  const roleLabel =
    userRole === 'SUPER_ADMIN'
      ? strings.roleSuperAdmin
      : userRole === 'ADMIN'
        ? strings.roleAdmin
        : userRole === 'DOCTOR'
          ? strings.roleDoctor
          : strings.roleStudent;
  const fullParticipantName = `${displayName} (${roleLabel})`;
  const startMuted = userRole === 'STUDENT';

  useEffect(() => {
    setShowWaitingNotice(true);
    setRoomReady(false);
  }, [safeRoom, activeDomain, reloadNonce]);

  // 14s auto-failover across free community Jitsi hosts if loading stalls
  useEffect(() => {
    if (!lecture || roomReady || hostPool.length <= 1) return undefined;
    if (autoFailoverCount >= hostPool.length - 1) return undefined;
    const timer = setTimeout(() => {
      if (!roomReady) {
        const nextIdx = (activeHostIdx + 1) % hostPool.length;
        const nextHost = hostPool[nextIdx];
        setAutoFailoverCount((c) => c + 1);
        setActiveHostIdx(nextIdx);
        setReloadNonce((n) => n + 1);
        setFailoverBanner(`${strings.autoFailoverNotice} ${nextHost}`);
      }
    }, 14000);
    return () => clearTimeout(timer);
  }, [lecture, roomReady, hostPool, activeHostIdx, autoFailoverCount, strings.autoFailoverNotice]);

  useEffect(() => {
    if (!lecture) return undefined;
    let cancelled = false;
    setUseIframeFallback(false);

    if (apiRef.current) {
      try {
        apiRef.current.dispose();
      } catch {
        // Ignore cleanup errors
      }
      apiRef.current = null;
    }

    ensureJitsiExternalApiLoaded(activeDomain)
      .then((JitsiMeetExternalAPI) => {
        if (cancelled || !containerRef.current) return;
        containerRef.current.innerHTML = '';
        const api = new JitsiMeetExternalAPI(activeDomain, {
          roomName: safeRoom,
          parentNode: containerRef.current,
          width: '100%',
          height: '100%',
          userInfo: {
            displayName: fullParticipantName
          },
          configOverwrite: {
            prejoinPageEnabled: false,
            prejoinConfig: { enabled: false },
            disableDeepLinking: true,
            enableWelcomePage: false,
            enableLobbyChat: false,
            requireDisplayName: false,
            startWithAudioMuted: startMuted,
            disableModeratorIndicator: false,
            disableThirdPartyRequests: true
          },
          interfaceConfigOverwrite: {
            SHOW_JITSI_WATERMARK: false,
            SHOW_WATERMARK_FOR_GUESTS: false,
            SHOW_BRAND_WATERMARK: false,
            MOBILE_APP_PROMO: false,
            HIDE_INVITE_MORE_HEADER: true
          }
        });
        apiRef.current = api;
        setRoomReady(true);
        api.addListener('videoConferenceJoined', () => {
          if (!cancelled) {
            setRoomReady(true);
            setShowWaitingNotice(false);
          }
        });
        api.addListener('readyToClose', () => {
          if (!cancelled) onLeave?.();
        });
      })
      .catch(() => {
        if (!cancelled) setUseIframeFallback(true);
      });

    return () => {
      cancelled = true;
      if (apiRef.current) {
        try {
          apiRef.current.dispose();
        } catch {
          // Ignore cleanup errors
        }
        apiRef.current = null;
      }
    };
  }, [lecture?.id, safeRoom, activeDomain, reloadNonce, fullParticipantName, startMuted, onLeave]);

  if (!lecture) return null;

  const jitsiHash = [
    `userInfo.displayName="${encodeURIComponent(fullParticipantName)}"`,
    'config.prejoinPageEnabled=false',
    'config.prejoinConfig.enabled=false',
    'config.disableDeepLinking=true',
    'config.enableWelcomePage=false',
    'config.enableLobbyChat=false',
    'config.requireDisplayName=false',
    `config.startWithAudioMuted=${startMuted ? 'true' : 'false'}`,
    'interfaceConfig.SHOW_JITSI_WATERMARK=false',
    'interfaceConfig.SHOW_WATERMARK_FOR_GUESTS=false',
    'interfaceConfig.MOBILE_APP_PROMO=false',
    'interfaceConfig.HIDE_INVITE_MORE_HEADER=true'
  ].join('&');

  const jitsiSrc = `https://${activeDomain}/${safeRoom}#${jitsiHash}`;
  const isHost = userRole !== 'STUDENT';

  const handleCycleServer = () => {
    setAutoFailoverCount(0);
    setFailoverBanner('');
    setActiveHostIdx((prev) => (prev + 1) % hostPool.length);
    setReloadNonce((n) => n + 1);
  };

  const handleRestart = async () => {
    if (!onRestartRoom || restarting) return;
    setRestarting(true);
    try {
      await onRestartRoom(lecture);
      setReloadNonce((n) => n + 1);
    } finally {
      setRestarting(false);
    }
  };

  return (
    <div className="live-lecture-overlay" role="dialog" aria-modal="true" aria-label={lecture.title}>
      <div className="live-lecture-header">
        <div className="row-gap" style={{ minWidth: 0, flexWrap: 'wrap' }}>
          <span
            className="pill"
            style={{
              background: 'rgba(239,68,68,0.18)',
              color: '#FCA5A5',
              border: '1px solid rgba(239,68,68,0.5)'
            }}
          >
            <span className="live-dot-pulse" />
            <span>{strings.lectureStatusLive}</span>
          </span>
          <div style={{ minWidth: 0 }}>
            <div
              style={{
                fontWeight: 800,
                fontSize: '1rem',
                color: '#FFFFFF',
                display: 'flex',
                alignItems: 'center',
                gap: '6px'
              }}
            >
              <Video size={16} style={{ color: '#FBBF24' }} />
              <span>{lecture.title}</span>
            </div>
            <div style={{ fontSize: '0.78rem', color: 'rgba(255,255,255,0.72)' }}>
              {[
                lecture.courseName,
                lecture.doctorName,
                lecture.year !== 'ALL' ? lecture.year : null,
                lecture.section && lecture.section !== 'ALL' ? lecture.section : null,
                `${activeDomain} (${(activeHostIdx % hostPool.length) + 1}/${hostPool.length})`
              ]
                .filter(Boolean)
                .join(' • ')}
            </div>
          </div>
        </div>

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <span className="pill pill-primary">
            <ShieldCheck size={14} />
            <span>{fullParticipantName}</span>
          </span>
          <span className="pill pill-secondary" title={`${activeDomain}/${safeRoom}`}>
            <Radio size={13} />
            <span>{safeRoom}</span>
          </span>
          <button
            type="button"
            className="btn btn-outlined"
            style={{ minHeight: '40px', padding: '6px 12px', borderRadius: '12px', color: '#FDE68A' }}
            onClick={() => setReloadNonce((n) => n + 1)}
          >
            <RefreshCw size={15} />
            <span>{strings.retryRoomAction}</span>
          </button>
          {hostPool.length > 1 ? (
            <button
              type="button"
              className={`btn ${activeHostIdx > 0 ? 'btn-primary' : 'btn-outlined'}`}
              style={{ minHeight: '40px', padding: '6px 12px', borderRadius: '12px' }}
              title={activeDomain}
              onClick={handleCycleServer}
            >
              <Server size={15} />
              <span>{`${strings.nextServerAction} (${(activeHostIdx % hostPool.length) + 1}/${hostPool.length})`}</span>
            </button>
          ) : null}
          <a
            href={`https://${activeDomain}/${safeRoom}`}
            target="_blank"
            rel="noopener noreferrer"
            className="btn btn-outlined"
            style={{ minHeight: '40px', padding: '6px 12px', borderRadius: '12px', color: '#FFFFFF', textDecoration: 'none' }}
          >
            <ExternalLink size={15} />
            <span>{strings.openExternallyAction}</span>
          </a>
          {canRestartRoom && onRestartRoom ? (
            <button
              type="button"
              className="btn btn-tonal"
              disabled={restarting}
              style={{ minHeight: '40px', padding: '6px 12px', borderRadius: '12px' }}
              onClick={handleRestart}
            >
              {restarting ? <span className="spinner" /> : <RotateCcw size={15} />}
              <span>{strings.restartRoomAction}</span>
            </button>
          ) : null}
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

      {(showWaitingNotice || failoverBanner) ? (
        <div className="live-waiting-banner">
          <div className="row-gap" style={{ flex: 1, minWidth: '220px' }}>
            <Info size={16} style={{ color: '#F59E0B', flexShrink: 0 }} />
            <span>{failoverBanner || (isHost ? strings.jitsiWaitingHostNote : strings.jitsiWaitingStudentNote)}</span>
          </div>
          <button
            type="button"
            className="icon-btn"
            style={{ width: '32px', height: '32px', color: '#FDE68A' }}
            onClick={() => {
              setShowWaitingNotice(false);
              setFailoverBanner('');
            }}
            aria-label={strings.cancelAction}
          >
            <X size={15} />
          </button>
        </div>
      ) : null}

      <div className="live-lecture-frame-wrap">
        {useIframeFallback ? (
          <iframe
            key={`${safeRoom}-${activeDomain}-${reloadNonce}`}
            src={jitsiSrc}
            className="live-lecture-iframe"
            title={lecture.title || 'UniCore Live Lecture'}
            allow="camera; microphone; display-capture; fullscreen; autoplay; clipboard-write"
            allowFullScreen
            onLoad={() => setRoomReady(true)}
          />
        ) : (
          <div
            ref={containerRef}
            key={`${safeRoom}-${activeDomain}-${reloadNonce}`}
            style={{ width: '100%', height: '100%' }}
          />
        )}
      </div>
    </div>
  );
}
