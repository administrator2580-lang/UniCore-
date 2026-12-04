import React, { useEffect, useMemo, useState } from 'react';

let hasPlayedLoginTypewriter = false;

export function shouldShowCredits(settings, placement) {
  const target = String(placement || '').trim().toUpperCase();
  if (!target) return false;
  const raw = Array.isArray(settings?.creditsPlacements) ? settings.creditsPlacements : ['ALL'];
  const normalized = raw.map((v) => String(v || '').trim().toUpperCase()).filter(Boolean);
  if (normalized.length === 0 || normalized.includes('NONE')) return false;
  return normalized.includes('ALL') || normalized.includes(target);
}

function renderMixedLine(text) {
  const segments = [];
  let idx = 0;
  while (idx < text.length) {
    const code = text.charCodeAt(idx);
    const isAscii = code >= 0x20 && code <= 0x7e;
    const start = idx;
    while (idx < text.length) {
      const c = text.charCodeAt(idx);
      if ((c >= 0x20 && c <= 0x7e) !== isAscii) break;
      idx++;
    }
    const segment = text.slice(start, idx);
    segments.push({ segment, isAscii });
  }
  return segments.map((seg, i) =>
    seg.isAscii ? (
      <span key={i} className="credits-pixel-text">
        {seg.segment}
      </span>
    ) : (
      <span key={i} style={{ fontWeight: 600 }}>
        {seg.segment}
      </span>
    )
  );
}

export default function CreditsBanner({
  systemSettings,
  placement,
  animateTypewriterOnce = false,
  style
}) {
  const visible = shouldShowCredits(systemSettings, placement);

  const lines = useMemo(() => {
    const dev = String(systemSettings?.footerDevelopedBy || '').trim();
    const powered = String(systemSettings?.footerPoweredBy || '').trim() || 'Powered by UniCore';
    const directed = String(systemSettings?.footerDirectedBy || '').trim();
    return [dev, powered, directed].filter(Boolean);
  }, [
    systemSettings?.footerDevelopedBy,
    systemSettings?.footerPoweredBy,
    systemSettings?.footerDirectedBy
  ]);

  const fullText = useMemo(() => lines.join('\n'), [lines]);
  const shouldAnimate =
    visible &&
    Boolean(animateTypewriterOnce) &&
    systemSettings?.creditsTypewriterEnabled !== false &&
    !hasPlayedLoginTypewriter;

  const [revealedCount, setRevealedCount] = useState(() =>
    shouldAnimate ? 0 : fullText.length
  );
  const [animationDone, setAnimationDone] = useState(() => !shouldAnimate);

  useEffect(() => {
    if (!shouldAnimate) {
      setRevealedCount(fullText.length);
      setAnimationDone(true);
      return undefined;
    }
    let count = 0;
    setRevealedCount(0);
    setAnimationDone(false);
    const id = setInterval(() => {
      count += 1;
      setRevealedCount(count);
      if (count >= fullText.length) {
        clearInterval(id);
        setAnimationDone(true);
        hasPlayedLoginTypewriter = true;
      }
    }, 28);
    return () => clearInterval(id);
  }, [fullText, shouldAnimate]);

  if (!visible || lines.length === 0) return null;

  const displayedText = animationDone ? fullText : fullText.slice(0, revealedCount);
  const displayedLines = displayedText.split('\n');

  return (
    <div className="credits-banner" style={style}>
      {displayedLines.map((line, idx) => (
        <div key={idx}>
          {renderMixedLine(line)}
          {!animationDone && idx === displayedLines.length - 1 ? (
            <span className="credits-cursor"> ▌</span>
          ) : null}
        </div>
      ))}
    </div>
  );
}
