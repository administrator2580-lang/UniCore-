import React, { useEffect, useState } from 'react';
import {
  Activity,
  CheckCircle2,
  Clock,
  Play,
  RefreshCw,
  Server,
  ShieldAlert,
  ShieldCheck,
  X
} from 'lucide-react';
import { runJitsiAndQrProbe, runSuperAdminSecurityDiagnostics } from '../data/diagnosticsService';
import {
  resetQuotaStats,
  setTestModeEnabled,
  subscribeQuotaStats
} from '../data/sessionQuotaTracker';

export function SuperAdminDiagnosticsPanel({
  strings,
  language,
  db,
  auth,
  systemSettings,
  onApplyBestJitsiServer,
  onClose
}) {
  const isAr = language === 'ARABIC';
  const [activeTab, setActiveTab] = useState('SECURITY');
  const [quotaStats, setQuotaStats] = useState(() => ({
    sessionReads: 0,
    sessionWrites: 0,
    cacheHits: 0,
    skippedHeartbeatWrites: 0,
    activeListeners: 0,
    testModeEnabled: false,
    sparkReadPct: 0,
    perCollectionReads: {}
  }));
  const [securityProbes, setSecurityProbes] = useState([]);
  const [probingSecurity, setProbingSecurity] = useState(false);
  const [jitsiReport, setJitsiReport] = useState(null);
  const [probingJitsi, setProbingJitsi] = useState(false);

  useEffect(() => subscribeQuotaStats(setQuotaStats), []);

  const handleRunSecurity = async () => {
    setProbingSecurity(true);
    try {
      const results = await runSuperAdminSecurityDiagnostics(db, auth);
      setSecurityProbes(results);
    } finally {
      setProbingSecurity(false);
    }
  };

  const handleRunJitsiProbe = async () => {
    setProbingJitsi(true);
    try {
      const report = await runJitsiAndQrProbe(
        systemSettings?.jitsiDomain || 'meet.jit.si',
        systemSettings?.jitsiFallbackDomain || 'meet.ffmuc.net'
      );
      setJitsiReport(report);
    } finally {
      setProbingJitsi(false);
    }
  };

  const collectionRows = Object.entries(quotaStats.perCollectionReads || {}).sort(
    (a, b) => Number(b[1]) - Number(a[1])
  );

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-panel"
        style={{ maxWidth: '640px', maxHeight: '88vh', overflowY: 'auto' }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="row-between">
          <div>
            <h3 style={{ margin: 0, color: 'var(--gold)' }}>{strings.diagnosticsTitle}</h3>
            <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.diagnosticsSubtitle}</div>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label={strings.cancelAction}>
            <X size={18} />
          </button>
        </div>

        <div className="chip-row" style={{ flexWrap: 'wrap' }}>
          <button
            type="button"
            className={`m3-chip ${activeTab === 'SECURITY' ? 'selected' : ''}`}
            onClick={() => setActiveTab('SECURITY')}
          >
            <ShieldCheck size={15} />
            <span>{strings.securityCheckTab}</span>
          </button>
          <button
            type="button"
            className={`m3-chip ${activeTab === 'QUOTA' ? 'selected' : ''}`}
            onClick={() => setActiveTab('QUOTA')}
          >
            <Activity size={15} />
            <span>{strings.quotaMonitorTab}</span>
          </button>
          <button
            type="button"
            className={`m3-chip ${activeTab === 'JITSI' ? 'selected' : ''}`}
            onClick={() => setActiveTab('JITSI')}
          >
            <Server size={15} />
            <span>{strings.jitsiQrTab}</span>
          </button>
        </div>

        {activeTab === 'SECURITY' ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <button
              type="button"
              className="btn btn-primary"
              disabled={probingSecurity}
              onClick={handleRunSecurity}
            >
              {probingSecurity ? <span className="spinner" /> : <Play size={15} />}
              <span>{strings.runSecurityCheckBtn}</span>
            </button>

            {securityProbes.map((probe) => {
              const badgeColor =
                probe.status === 'SECURED'
                  ? '#22C55E'
                  : probe.status === 'VULNERABILITY'
                    ? 'var(--error)'
                    : '#F59E0B';
              const badgeLabel =
                probe.status === 'SECURED'
                  ? strings.securitySecuredBadge
                  : probe.status === 'VULNERABILITY'
                    ? strings.securityVulnBadge
                    : isAr
                      ? 'تنبيه'
                      : 'Warning';
              return (
                <div
                  key={probe.id}
                  className="m3-subsurface"
                  style={{ borderColor: badgeColor }}
                >
                  <div className="row-between" style={{ gap: '8px' }}>
                    <div style={{ fontWeight: 700, fontSize: '0.92rem' }}>
                      {isAr ? probe.titleAr : probe.titleEn}
                    </div>
                    <span className="pill" style={{ color: badgeColor, borderColor: badgeColor }}>
                      {probe.status === 'SECURED' ? <CheckCircle2 size={13} /> : <ShieldAlert size={13} />}
                      <span>{badgeLabel}</span>
                    </span>
                  </div>
                  <div className="muted" style={{ fontSize: '0.8rem' }}>
                    {isAr ? probe.evidenceAr : probe.evidenceEn}
                  </div>
                </div>
              );
            })}
          </div>
        ) : null}

        {activeTab === 'QUOTA' ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <label className="row-between m3-subsurface" style={{ flexDirection: 'row', cursor: 'pointer' }}>
              <span style={{ fontWeight: 600 }}>{strings.testModeHudToggle}</span>
              <input
                type="checkbox"
                checked={Boolean(quotaStats.testModeEnabled)}
                onChange={(e) => setTestModeEnabled(e.target.checked)}
                style={{ width: '18px', height: '18px' }}
              />
            </label>

            <div className="m3-subsurface">
              <div style={{ fontWeight: 700 }}>
                {isAr
                  ? `قراءات الجلسة: ${quotaStats.sessionReads} / 50,000 Spark (${quotaStats.sparkReadPct}%)`
                  : `Session Reads: ${quotaStats.sessionReads} / 50,000 Spark (${quotaStats.sparkReadPct}%)`}
              </div>
              <div className="m3-progress-track">
                <div
                  className="m3-progress-fill"
                  style={{ width: `${Math.min(100, quotaStats.sparkReadPct)}%`, background: 'var(--primary)' }}
                />
              </div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>
                {isAr
                  ? `الكتابات: ${quotaStats.sessionWrites} / 20,000 • ضربات الكاش: ${quotaStats.cacheHits} • نبضات موفّرة: ${quotaStats.skippedHeartbeatWrites} • مستمعون: ${quotaStats.activeListeners}`
                  : `Writes: ${quotaStats.sessionWrites} / 20,000 • Cache hits: ${quotaStats.cacheHits} • Saved heartbeats: ${quotaStats.skippedHeartbeatWrites} • Listeners: ${quotaStats.activeListeners}`}
              </div>
            </div>

            {collectionRows.length > 0 ? (
              <div className="m3-subsurface">
                {collectionRows.map(([col, cnt]) => (
                  <div key={col} className="row-between" style={{ fontSize: '0.82rem' }}>
                    <span>{col}</span>
                    <strong style={{ color: 'var(--gold)' }}>{cnt}</strong>
                  </div>
                ))}
              </div>
            ) : null}

            <button type="button" className="btn btn-outlined" onClick={() => resetQuotaStats()}>
              <RefreshCw size={15} />
              <span>{strings.resetCountersAction}</span>
            </button>
          </div>
        ) : null}

        {activeTab === 'JITSI' ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <button
              type="button"
              className="btn btn-primary"
              disabled={probingJitsi}
              onClick={handleRunJitsiProbe}
            >
              {probingJitsi ? <span className="spinner" /> : <Server size={15} />}
              <span>{strings.runJitsiQrProbeBtn}</span>
            </button>

            {jitsiReport ? (
              <>
                <div className="m3-subsurface" style={{ flexDirection: 'row', alignItems: 'center', gap: '10px' }}>
                  <Clock size={18} style={{ color: Math.abs(jitsiReport.clockOffsetMs) <= 8000 ? '#22C55E' : '#F59E0B' }} />
                  <div>
                    <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>
                      {isAr ? 'انحراف ساعة الجهاز للـ QR' : 'QR Server Clock Drift'}: {jitsiReport.clockOffsetMs} ms
                    </div>
                    <div className="muted" style={{ fontSize: '0.78rem' }}>
                      {Math.abs(jitsiReport.clockOffsetMs) <= 8000
                        ? (isAr ? 'متزامن ضمن هامش الأمان' : 'Synced within safe window')
                        : (isAr ? 'انحراف ملحوظ — يتم تعويضه تلقائياً' : 'Skew detected — auto-compensated')}
                    </div>
                  </div>
                </div>

                {jitsiReport.hosts.map((h) => {
                  const color =
                    h.health === 'OPEN_READY'
                      ? '#22C55E'
                      : h.health === 'MODERATOR_REQUIRED'
                        ? '#F59E0B'
                        : 'var(--error)';
                  const badge =
                    h.health === 'OPEN_READY'
                      ? strings.jitsiHostOpenBadge
                      : h.health === 'MODERATOR_REQUIRED'
                        ? strings.jitsiHostModeratorBadge
                        : strings.jitsiHostDownBadge;
                  return (
                    <div key={h.host} className="m3-subsurface" style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                      <div>
                        <div style={{ fontWeight: 700 }}>{h.host}</div>
                        <div className="muted" style={{ fontSize: '0.78rem' }}>{isAr ? h.detailAr : h.detailEn}</div>
                      </div>
                      <span className="pill" style={{ color, borderColor: color }}>{badge}</span>
                    </div>
                  );
                })}

                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() =>
                    onApplyBestJitsiServer?.(jitsiReport.recommendedPrimary, jitsiReport.recommendedFallback)
                  }
                >
                  <span>{`${strings.applyBestServerAction}: ${jitsiReport.recommendedPrimary}`}</span>
                </button>
              </>
            ) : null}
          </div>
        ) : null}
      </div>
    </div>
  );
}

export function SuperAdminTestModeHud({ stats, onOpenDiagnostics, onReset, onDisable }) {
  return (
    <div
      style={{
        position: 'fixed',
        bottom: '76px',
        insetInlineEnd: '14px',
        zIndex: 1100,
        background: 'rgba(18, 21, 38, 0.94)',
        border: '1px solid rgba(251, 191, 36, 0.65)',
        borderRadius: '999px',
        padding: '6px 12px',
        display: 'flex',
        alignItems: 'center',
        gap: '8px',
        boxShadow: '0 8px 24px rgba(0,0,0,0.45)',
        color: '#FFFFFF',
        fontSize: '0.78rem',
        fontWeight: 700
      }}
    >
      <button
        type="button"
        onClick={onOpenDiagnostics}
        style={{
          background: 'transparent',
          border: 'none',
          color: '#FFFFFF',
          cursor: 'pointer',
          display: 'flex',
          alignItems: 'center',
          gap: '6px',
          fontWeight: 700
        }}
      >
        <Activity size={14} style={{ color: '#FBBF24' }} />
        <span>{`R:${stats.sessionReads} W:${stats.sessionWrites} C:${stats.cacheHits} L:${stats.activeListeners}`}</span>
      </button>
      <button
        type="button"
        onClick={onReset}
        title="Reset"
        style={{ background: 'transparent', border: 'none', color: '#FBBF24', cursor: 'pointer', fontWeight: 800 }}
      >
        0
      </button>
      <button
        type="button"
        onClick={onDisable}
        aria-label="Close HUD"
        style={{ background: 'transparent', border: 'none', color: '#FFFFFF', cursor: 'pointer', display: 'flex' }}
      >
        <X size={14} />
      </button>
    </div>
  );
}
