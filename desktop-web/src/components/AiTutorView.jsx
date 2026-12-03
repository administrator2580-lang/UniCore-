import React, { useMemo, useRef, useState } from 'react';
import { ArrowLeft, Copy, FileText, FolderOpen, PauseCircle, Send, Sparkles, Square, X } from 'lucide-react';
import { askAiTutorStream } from '../data/aiTutorService';
import { incrementDailyCounter } from '../data/firestoreService';
import {
  buildCandidateList,
  findBestMatches,
  loadMatchedMaterialsForAi,
  SOURCE_AUTO,
  SOURCE_NONE
} from '../data/studyMaterialMatcher';
import { safeUserErrorMessage } from '../security/validators';

export default function AiTutorView({
  strings,
  language,
  clients,
  userProfile,
  systemSettings,
  courses = [],
  driveFiles = [],
  vaultFiles = [],
  onShowToast
}) {
  const [prompt, setPrompt] = useState('');
  const [selectedSourceId, setSelectedSourceId] = useState(SOURCE_AUTO);
  const [activeFolderName, setActiveFolderName] = useState(null);
  const [status, setStatus] = useState('IDLE'); // IDLE | LOADING | STREAMING | SUCCESS | ERROR | PAUSED
  const [loadingDetail, setLoadingDetail] = useState('');
  const [answerText, setAnswerText] = useState('');
  const [usedSources, setUsedSources] = useState([]);
  const [errorMsg, setErrorMsg] = useState('');
  const abortRef = useRef(null);
  const answerTextRef = useRef('');

  const candidates = useMemo(
    () => buildCandidateList(courses, driveFiles, vaultFiles),
    [courses, driveFiles, vaultFiles]
  );

  const courseFolders = useMemo(() => {
    const map = new Map();
    for (const c of candidates) {
      const folder = String(c.courseName || 'General').trim() || 'General';
      if (!map.has(folder)) map.set(folder, []);
      map.get(folder).push(c);
    }
    return Array.from(map.entries()).map(([courseName, items]) => ({ courseName, items }));
  }, [candidates]);

  const activeFolderFiles = useMemo(() => {
    if (!activeFolderName) return [];
    return courseFolders.find((f) => f.courseName === activeFolderName)?.items || [];
  }, [courseFolders, activeFolderName]);

  const aiUsedToday = Number(userProfile?.aiCallsToday || 0);
  const aiCap = Math.max(1, Number(systemSettings?.dailyAiLimitPerUser || 20));
  const aiDisabledGlobally = systemSettings?.aiEnabled === false || systemSettings?.zeroCostLockActive === true;
  const limitReached = aiUsedToday >= aiCap || aiDisabledGlobally;
  const pct = Math.min(100, Math.round((aiUsedToday / aiCap) * 100));
  const isBusy = status === 'LOADING' || status === 'STREAMING';

  const handleAsk = async () => {
    const clean = prompt.trim();
    if (!clean) return;
    if (limitReached) {
      setStatus('PAUSED');
      return;
    }

    abortRef.current?.abort();
    const controller = new AbortController();
    abortRef.current = controller;

    const matched = findBestMatches(clean, candidates, selectedSourceId, 2);
    setStatus('LOADING');
    setLoadingDetail(
      matched.length > 0
        ? `${strings.aiReadingPrefix} ${matched.map((m) => m.fileName || m.displayTitle).join(' • ')}`
        : strings.tutorConnecting
    );
    answerTextRef.current = '';
    setAnswerText('');
    setUsedSources([]);
    setErrorMsg('');

    try {
      const materials = await loadMatchedMaterialsForAi({
        db: clients.db,
        matchedCandidates: matched
      });
      if (controller.signal.aborted) {
        throw new DOMException('Cancelled', 'AbortError');
      }

      const sourceLabels = Array.from(new Set(materials.map((m) => m.sourceLabel).filter(Boolean)));
      setUsedSources(sourceLabels);

      const catalogSummary =
        materials.length === 0 && candidates.length > 0
          ? candidates
              .slice(0, 25)
              .map(
                (c) =>
                  `- ${c.displayTitle} (${c.fileName})${c.contextSubtitle ? `: ${c.contextSubtitle}` : ''}`
              )
              .join('\n')
          : '';

      const finalAnswer = await askAiTutorStream({
        app: clients.app,
        config: clients.config,
        prompt: clean,
        language,
        materials,
        catalogSummary,
        signal: controller.signal,
        onPartial: (partial) => {
          setStatus('STREAMING');
          answerTextRef.current = partial;
          setAnswerText(partial);
        }
      });
      answerTextRef.current = finalAnswer;
      setAnswerText(finalAnswer);
      setStatus('SUCCESS');
      if (clients.auth.currentUser?.uid) {
        incrementDailyCounter(clients.db, clients.auth.currentUser.uid, true).catch(() => {});
      }
    } catch (err) {
      if (err?.name === 'AbortError') {
        setStatus(answerTextRef.current ? 'SUCCESS' : 'IDLE');
        return;
      }
      setStatus('ERROR');
      setErrorMsg(safeUserErrorMessage(err, 'AI Tutor could not complete this request.'));
    }
  };

  const handleCancel = () => {
    abortRef.current?.abort();
    setStatus(answerTextRef.current ? 'SUCCESS' : 'IDLE');
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      <div className="tutor-banner">
        <img src="/assets/img_ai_tutor_banner.jpg" alt={strings.tutorBannerTitle} />
        <div className="tutor-banner-overlay">
          <div style={{ color: 'var(--secondary)', fontSize: '0.82rem', fontWeight: 700 }}>
            {strings.tutorBannerSubtitle}
          </div>
          <div style={{ color: '#FFFFFF', fontSize: '1.45rem', fontWeight: 800 }}>
            {strings.tutorBannerTitle}
          </div>
        </div>
      </div>

      <div className="m3-card">
        <div className="row-between">
          <span style={{ fontWeight: 700 }}>{strings.dailyAiQuota}</span>
          <span
            style={{
              fontWeight: 700,
              color: limitReached
                ? 'var(--error)'
                : pct >= 80
                  ? 'var(--tertiary)'
                  : 'var(--secondary)'
            }}
          >
            {aiUsedToday} / {aiCap}
          </span>
        </div>
        <div className="m3-progress-track">
          <div
            className="m3-progress-fill"
            style={{
              width: `${pct}%`,
              background: limitReached
                ? 'var(--error)'
                : pct >= 80
                  ? 'var(--tertiary)'
                  : 'var(--secondary)'
            }}
          />
        </div>
      </div>

      {candidates.length > 0 ? (
        <div className="m3-card" style={{ gap: '10px' }}>
          <div className="row-between" style={{ flexWrap: 'wrap' }}>
            <div className="field-label">
              {activeFolderName ? `${strings.aiCourseFoldersTitle}: ${activeFolderName}` : strings.aiCourseFoldersTitle}
            </div>
            <div className="row-gap" style={{ flexWrap: 'wrap' }}>
              <button
                type="button"
                className={`m3-chip ${selectedSourceId === SOURCE_AUTO ? 'selected' : ''}`}
                onClick={() => {
                  setSelectedSourceId(SOURCE_AUTO);
                  setActiveFolderName(null);
                }}
              >
                <Sparkles size={14} />
                <span>{strings.aiSourceAuto}</span>
              </button>
              <button
                type="button"
                className={`m3-chip ${selectedSourceId === SOURCE_NONE ? 'selected' : ''}`}
                onClick={() => {
                  setSelectedSourceId(SOURCE_NONE);
                  setActiveFolderName(null);
                }}
              >
                <span>{strings.aiSourceNone}</span>
              </button>
            </div>
          </div>

          {!activeFolderName ? (
            <div className="ai-folders-grid">
              {courseFolders.map((folder) => {
                const hasSelectedInside = folder.items.some((it) => it.sourceId === selectedSourceId);
                return (
                  <button
                    key={folder.courseName}
                    type="button"
                    className={`ai-folder-card ${hasSelectedInside ? 'active' : ''}`}
                    onClick={() => {
                      setActiveFolderName(folder.courseName);
                      if (folder.items.length === 1) {
                        setSelectedSourceId(folder.items[0].sourceId);
                      }
                    }}
                  >
                    <div className="row-between" style={{ width: '100%' }}>
                      <div className="ai-folder-icon">
                        <FolderOpen size={18} />
                      </div>
                      <span className="pill pill-primary" style={{ fontSize: '0.72rem' }}>
                        {folder.items.length} {strings.aiFilesCountSuffix}
                      </span>
                    </div>
                    <div style={{ fontWeight: 700, fontSize: '0.9rem', lineHeight: 1.3 }}>
                      {folder.courseName}
                    </div>
                  </button>
                );
              })}
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              <button
                type="button"
                className="btn btn-outlined"
                style={{ alignSelf: 'flex-start', minHeight: '36px', padding: '6px 12px' }}
                onClick={() => setActiveFolderName(null)}
              >
                <ArrowLeft size={15} />
                <span>{strings.backToCoursesAction}</span>
              </button>
              <div className="chip-scroll">
                {activeFolderFiles.map((c) => (
                  <button
                    key={c.sourceId}
                    type="button"
                    className={`m3-chip ${selectedSourceId === c.sourceId ? 'selected' : ''}`}
                    onClick={() => setSelectedSourceId(c.sourceId)}
                    title={c.contextSubtitle}
                  >
                    <FileText size={14} />
                    <span>{c.fileName || c.displayTitle}</span>
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>
      ) : null}

      <div className="chip-scroll">
        {[strings.quickPrompt1, strings.quickPrompt2, strings.quickPrompt3].map((q) => (
          <button key={q} type="button" className="m3-chip" onClick={() => setPrompt(q)}>
            {q}
          </button>
        ))}
      </div>

      <div className="field-group" style={{ position: 'relative' }}>
        <label className="field-label">{strings.askPromptLabel}</label>
        <textarea
          className="m3-textarea"
          rows={3}
          placeholder={strings.askPromptPlaceholder}
          value={prompt}
          onChange={(e) => setPrompt(e.target.value)}
        />
        {prompt ? (
          <button
            type="button"
            className="icon-btn"
            style={{ position: 'absolute', bottom: '8px', insetInlineEnd: '8px' }}
            onClick={() => {
              setPrompt('');
              setStatus('IDLE');
              answerTextRef.current = '';
              setAnswerText('');
              setUsedSources([]);
            }}
            title={strings.clearLabel}
          >
            <X size={16} />
          </button>
        ) : null}
      </div>

      <div className="row-gap">
        <button
          type="button"
          className="btn btn-primary"
          style={{ flex: 1, minHeight: '48px' }}
          disabled={isBusy || limitReached || !prompt.trim()}
          onClick={handleAsk}
        >
          {isBusy ? (
            <>
              <span className="spinner" />
              <span>{strings.tutorConnecting}</span>
            </>
          ) : (
            <>
              <Send size={17} />
              <span>{strings.askTutorButton}</span>
            </>
          )}
        </button>

        {isBusy ? (
          <button
            type="button"
            className="btn btn-outlined"
            style={{ minHeight: '48px' }}
            onClick={handleCancel}
          >
            <Square size={16} />
            <span>{strings.stopAiAction}</span>
          </button>
        ) : null}
      </div>

      {status === 'LOADING' && loadingDetail ? (
        <div className="muted" style={{ fontWeight: 600, color: 'var(--primary)' }}>
          {loadingDetail}
        </div>
      ) : null}

      {status === 'IDLE' ? (
        <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '26px' }}>
          <Sparkles size={36} style={{ color: 'var(--primary)' }} />
          <div style={{ fontWeight: 700 }}>{strings.tutorIdleTitle}</div>
          <div className="muted">{strings.tutorIdleSub}</div>
        </div>
      ) : null}

      {status === 'PAUSED' ? (
        <div className="m3-card pill-tertiary" style={{ flexDirection: 'row', alignItems: 'center' }}>
          <PauseCircle size={20} />
          <span>{strings.dailyAiQuota}: {aiUsedToday}/{aiCap}</span>
        </div>
      ) : null}

      {status === 'ERROR' ? (
        <div className="m3-card accent-error" style={{ color: 'var(--on-error-container)' }}>
          {errorMsg}
        </div>
      ) : null}

      {(status === 'STREAMING' || status === 'SUCCESS') && answerText ? (
        <div className="m3-card" style={{ borderColor: 'color-mix(in srgb, var(--primary) 35%, transparent)' }}>
          <div className="row-between" style={{ alignItems: 'flex-start', flexWrap: 'wrap', gap: '8px' }}>
            <div className="row-gap" style={{ flexWrap: 'wrap' }}>
              <span className="pill pill-primary">{strings.tutorBannerTitle}</span>
              {usedSources.map((src) => (
                <span key={src} className="pill pill-secondary">
                  <FileText size={13} />
                  <span>{strings.aiSourcesUsedPrefix}: {src}</span>
                </span>
              ))}
            </div>
            <button
              type="button"
              className="btn btn-text"
              onClick={() => {
                navigator.clipboard?.writeText(answerText);
                onShowToast(strings.copyAnswer);
              }}
            >
              <Copy size={15} />
              <span>{strings.copyAnswer}</span>
            </button>
          </div>
          <div style={{ whiteSpace: 'pre-wrap', lineHeight: 1.7 }}>{answerText}</div>
        </div>
      ) : null}
    </div>
  );
}
