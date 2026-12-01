import React from 'react';

export function UniCoreEmblem({ size = 40, showHalo = true, className = '' }) {
  const uid = React.useId();
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 120 120"
      className={className}
      aria-hidden="true"
      style={{ flexShrink: 0 }}
    >
      <defs>
        <linearGradient id={`gold-${uid}`} x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor="#FDE047" />
          <stop offset="50%" stopColor="#F59E0B" />
          <stop offset="100%" stopColor="#FB923C" />
        </linearGradient>
        <radialGradient id={`glow-${uid}`} cx="50%" cy="58%" r="48%">
          <stop offset="0%" stopColor="#FDE047" stopOpacity="0.45" />
          <stop offset="60%" stopColor="#F59E0B" stopOpacity="0.14" />
          <stop offset="100%" stopColor="#F59E0B" stopOpacity="0" />
        </radialGradient>
      </defs>
      {showHalo ? (
        <>
          <circle cx="60" cy="60" r="54" fill={`url(#glow-${uid})`} />
          <circle
            cx="60"
            cy="60"
            r="51"
            fill="none"
            stroke={`url(#gold-${uid})`}
            strokeOpacity="0.55"
            strokeWidth="2.2"
          />
        </>
      ) : null}
      <polygon points="60,18 96,35 60,48 24,35" fill={`url(#gold-${uid})`} />
      <polygon points="60,42 80,51 80,59 60,50 40,59 40,51" fill="#F59E0B" />
      <line x1="35" y1="38" x2="35" y2="55" stroke="#FDE047" strokeWidth="2.4" strokeLinecap="round" />
      <polygon points="32,55 38,55 39.5,67 30.5,67" fill="#F59E0B" />
      <g stroke="#F59E0B" strokeWidth="1.9" strokeLinecap="round" fill="none">
        <polygon points="60,52 76,61 76,79 60,88 44,79 44,61" />
        <line x1="60" y1="70" x2="60" y2="52" />
        <line x1="60" y1="70" x2="76" y2="61" />
        <line x1="60" y1="70" x2="76" y2="79" />
        <line x1="60" y1="70" x2="60" y2="88" />
        <line x1="60" y1="70" x2="44" y2="79" />
        <line x1="60" y1="70" x2="44" y2="61" />
        <polygon points="60,52 76,79 44,79" stroke="#FDE047" strokeOpacity="0.6" strokeWidth="1.3" />
      </g>
      <circle cx="60" cy="52" r="2.8" fill="#FDE047" />
      <circle cx="76" cy="61" r="2.6" fill="#FDE047" />
      <circle cx="76" cy="79" r="2.6" fill="#FB923C" />
      <circle cx="60" cy="88" r="2.8" fill="#F59E0B" />
      <circle cx="44" cy="79" r="2.6" fill="#FB923C" />
      <circle cx="44" cy="61" r="2.6" fill="#FDE047" />
      <circle cx="60" cy="70" r="8" fill="#FDE047" fillOpacity="0.35" />
      <circle cx="60" cy="70" r="3.1" fill="#FFFFFF" />
    </svg>
  );
}

export function UniCoreWordmark({ size = 'md', showTagline = false }) {
  const fontSize = size === 'lg' ? '2rem' : size === 'sm' ? '1.12rem' : '1.35rem';
  return (
    <div style={{ display: 'flex', flexDirection: 'column', alignItems: showTagline ? 'center' : 'flex-start' }}>
      <span
        style={{
          fontSize,
          fontWeight: 900,
          letterSpacing: '-0.02em',
          lineHeight: 1.05
        }}
      >
        <span
          style={{
            background: 'linear-gradient(135deg, #FDE047 0%, #F59E0B 55%, #FB923C 100%)',
            WebkitBackgroundClip: 'text',
            WebkitTextFillColor: 'transparent'
          }}
        >
          Uni
        </span>
        <span style={{ color: 'var(--text-primary)' }}>Core</span>
      </span>
      {showTagline ? (
        <span
          style={{
            marginTop: '6px',
            fontSize: '0.72rem',
            letterSpacing: '0.24em',
            fontWeight: 700,
            color: '#FDE047',
            opacity: 0.9
          }}
        >
          LEARN • GROW • ACHIEVE
        </span>
      ) : null}
    </div>
  );
}

export function GoldStopwatchSvg({ size = 56 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" aria-hidden="true" style={{ flexShrink: 0 }}>
      <defs>
        <linearGradient id="sw-gold" x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor="#FDE047" />
          <stop offset="50%" stopColor="#F59E0B" />
          <stop offset="100%" stopColor="#FB923C" />
        </linearGradient>
      </defs>
      <circle cx="32" cy="36" r="24" fill="#F59E0B" fillOpacity="0.18" />
      <rect x="27" y="6" width="10" height="5" rx="2" fill="#FDE047" />
      <line x1="32" y1="11" x2="32" y2="15" stroke="#F59E0B" strokeWidth="3.5" />
      <circle cx="32" cy="36" r="20" fill="#18152E" stroke="url(#sw-gold)" strokeWidth="4.5" />
      <line x1="32" y1="36" x2="32" y2="23" stroke="#FDE047" strokeWidth="3" strokeLinecap="round" />
      <line x1="32" y1="36" x2="41" y2="41" stroke="#FB923C" strokeWidth="3" strokeLinecap="round" />
      <circle cx="32" cy="36" r="2.8" fill="#FFFFFF" />
    </svg>
  );
}
