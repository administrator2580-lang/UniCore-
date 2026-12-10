import React, { useEffect, useMemo, useState } from 'react';
import {
  CloudUpload,
  Copy,
  MapPin,
  QrCode,
  RefreshCw,
  Trash2,
  Upload,
  UserCheck,
  X
} from 'lucide-react';
import {
  OFFICIAL_RENEWABLE_DEPT,
  OFFICIAL_RENEWABLE_SEASON,
  OFFICIAL_RENEWABLE_SECTION_SCOPE,
  OFFICIAL_RENEWABLE_TIMETABLE_ID,
  OFFICIAL_RENEWABLE_YEAR,
  buildOfficialRenewable2026Timetable
} from '../data/timetablePreset';
import {
  fetchTimetableInputFromUrl,
  parseTimetableFromRows,
  parseTimetableInput,
  readSpreadsheetFile,
  serializeTimetableToCsv,
  serializeTimetableToJson
} from '../utils/excelUtils';
import { normalizeSectionKey, sectionsMatch } from '../utils/arabicNormalize';
import { safeUserErrorMessage } from '../security/validators';

const TIMETABLE_DAYS = [
  { id: 0, ar: 'السبت', en: 'Saturday' },
  { id: 1, ar: 'الأحد', en: 'Sunday' },
  { id: 2, ar: 'الاثنين', en: 'Monday' },
  { id: 3, ar: 'الثلاثاء', en: 'Tuesday' },
  { id: 4, ar: 'الأربعاء', en: 'Wednesday' },
  { id: 5, ar: 'الخميس', en: 'Thursday' },
  { id: 6, ar: 'الجمعة', en: 'Friday' }
];

export default function CohortTimetableSection({
  strings,
  language,
  userRole,
  userProfile,
  systemSettings,
  canManage,
  timetableState,
  onRefreshTimetable,
  onPublishTimetable,
  onDeleteTimetable,
  onStartAttendanceForSlot,
  onShowToast
}) {
  const isAr = language !== 'ENGLISH';
  const isSuperAdmin = userRole === 'SUPER_ADMIN';
  const isStudent = userRole === 'STUDENT';
  const bundles = Array.isArray(timetableState?.bundles) ? timetableState.bundles : [];

  const [selectedBundleId, setSelectedBundleId] = useState('');
  const [selectedDayFilter, setSelectedDayFilter] = useState(null);
  const [selectedSectionFilter, setSelectedSectionFilter] = useState(isStudent ? 'MY_ALL' : 'STAFF_ALL');
  const [showImportModal, setShowImportModal] = useState(false);

  const activeBundle = useMemo(
    () => bundles.find((b) => b.id === selectedBundleId) || bundles[0] || null,
    [bundles, selectedBundleId]
  );

  useEffect(() => {
    setSelectedSectionFilter(isStudent ? 'MY_ALL' : 'STAFF_ALL');
  }, [isStudent]);

  const availableDays = useMemo(() => {
    const present = new Set((activeBundle?.entries || []).map((e) => Number(e.dayOfWeek)));
    return TIMETABLE_DAYS.filter((d) => d.id < 6 || present.has(d.id));
  }, [activeBundle]);

  const staffSectionScopes = useMemo(() => {
    const set = new Set();
    (activeBundle?.entries || []).forEach((slot) => {
      const sc = String(slot.sectionScope || '').trim();
      if (sc && normalizeSectionKey(sc) !== 'ALL') set.add(sc);
    });
    return Array.from(set);
  }, [activeBundle]);

  const filteredSlots = useMemo(() => {
    if (!activeBundle) return [];
    const studentSec = String(userProfile?.sectionName || '').trim();
    return [...(activeBundle.entries || [])]
      .filter((slot) => {
        const dayOk = selectedDayFilter === null || Number(slot.dayOfWeek) === selectedDayFilter;
        const isGeneral = normalizeSectionKey(slot.sectionScope) === 'ALL';
        let sectionOk = true;
        if (isStudent) {
          const isolated = isGeneral || !studentSec || sectionsMatch(studentSec, slot.sectionScope);
          if (!isolated) return false;
          if (selectedSectionFilter === 'GENERAL_ONLY') sectionOk = isGeneral;
          else if (selectedSectionFilter === 'MY_SECTION_ONLY') sectionOk = !isGeneral;
        } else if (selectedSectionFilter === 'GENERAL_ONLY') {
          sectionOk = isGeneral;
        } else if (selectedSectionFilter && selectedSectionFilter !== 'STAFF_ALL') {
          sectionOk =
            normalizeSectionKey(slot.sectionScope) === normalizeSectionKey(selectedSectionFilter) ||
            String(slot.sectionScope || '').toLowerCase() === selectedSectionFilter.toLowerCase();
        }
        return dayOk && sectionOk;
      })
      .sort((a, b) => Number(a.dayOfWeek) - Number(b.dayOfWeek) || Number(a.orderIndex) - Number(b.orderIndex));
  }, [activeBundle, selectedDayFilter, selectedSectionFilter, isStudent, userProfile?.sectionName]);

  const badgeText = timetableState?.isBundledFallback
    ? strings.bundledPresetBadge
    : timetableState?.isFromCache
      ? strings.cacheTtl60Badge
      : strings.liveServerBadge;

  const badgeClass = timetableState?.isBundledFallback ? 'pill-tertiary' : 'pill-secondary';

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
      <div
        style={{
          background: '#13172A',
          border: '1px solid rgba(245, 158, 11, 0.42)',
          borderRadius: '14px',
          padding: '14px 16px',
          display: 'flex',
          flexDirection: 'column',
          gap: '10px'
        }}
      >
        <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px', alignItems: 'flex-start' }}>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '2px', flex: 1, minWidth: '220px' }}>
            <div style={{ color: '#FDE047', fontWeight: 800, fontSize: '1rem' }}>
              {strings.weeklyTimetableTitle}
            </div>
            {activeBundle ? (
              <>
                <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>{activeBundle.title}</div>
                {activeBundle.universitySubtitle ? (
                  <div className="muted" style={{ fontSize: '0.78rem' }}>
                    {activeBundle.universitySubtitle}
                  </div>
                ) : null}
              </>
            ) : null}
          </div>

          <span className={`pill ${badgeClass}`}>{badgeText}</span>
        </div>

        {activeBundle ? (
          <div className="chip-row" style={{ flexWrap: 'wrap' }}>
            {[
              activeBundle.departmentName,
              activeBundle.academicYear,
              activeBundle.academicSeason,
              activeBundle.sectionScope,
              `${(activeBundle.entries || []).length} ${strings.periodsCountSuffix}`,
              !activeBundle.isBundledFallback ? `v${activeBundle.version || 1}` : null
            ]
              .filter(Boolean)
              .map((tag, idx) => (
                <span key={idx} className="pill" style={{ background: 'rgba(255,255,255,0.06)' }}>
                  {tag}
                </span>
              ))}
          </div>
        ) : null}

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-tonal"
            disabled={Boolean(timetableState?.isRefreshing)}
            onClick={() => onRefreshTimetable?.()}
          >
            <RefreshCw size={15} className={timetableState?.isRefreshing ? 'spin' : ''} />
            <span>{strings.refreshTimetableAction}</span>
          </button>

          {isSuperAdmin ? (
            <button
              type="button"
              className="btn"
              style={{ background: '#F59E0B', color: '#0E0C1D', fontWeight: 700 }}
              onClick={() => setShowImportModal(true)}
            >
              <Upload size={15} />
              <span>{strings.quickTimetableImportAction}</span>
            </button>
          ) : null}
        </div>

        {bundles.length > 1 ? (
          <div className="chip-scroll">
            {bundles.map((b) => (
              <button
                key={b.id}
                type="button"
                className={`m3-chip ${activeBundle?.id === b.id ? 'selected' : ''}`}
                onClick={() => setSelectedBundleId(b.id)}
              >
                {b.academicYear} • {b.departmentName}
              </button>
            ))}
          </div>
        ) : null}

        {timetableState?.error ? (
          <div style={{ color: 'var(--error)', fontSize: '0.84rem' }}>{timetableState.error}</div>
        ) : null}

        {/* Day Filter */}
        <div className="chip-scroll">
          <button
            type="button"
            className={`m3-chip ${selectedDayFilter === null ? 'selected' : ''}`}
            onClick={() => setSelectedDayFilter(null)}
          >
            {strings.allDaysFilter}
          </button>
          {availableDays.map((d) => (
            <button
              key={d.id}
              type="button"
              className={`m3-chip ${selectedDayFilter === d.id ? 'selected' : ''}`}
              onClick={() => setSelectedDayFilter(d.id)}
            >
              {isAr ? d.ar : d.en}
            </button>
          ))}
        </div>

        {/* Section Filter */}
        <div className="chip-scroll">
          {isStudent ? (
            <>
              <button
                type="button"
                className={`m3-chip ${selectedSectionFilter === 'MY_ALL' ? 'selected' : ''}`}
                onClick={() => setSelectedSectionFilter('MY_ALL')}
              >
                {strings.mySectionAndGeneralFilter}
              </button>
              <button
                type="button"
                className={`m3-chip ${selectedSectionFilter === 'GENERAL_ONLY' ? 'selected' : ''}`}
                onClick={() => setSelectedSectionFilter('GENERAL_ONLY')}
              >
                {strings.generalLecturesOnlyFilter}
              </button>
              {userProfile?.sectionName ? (
                <button
                  type="button"
                  className={`m3-chip ${selectedSectionFilter === 'MY_SECTION_ONLY' ? 'selected' : ''}`}
                  onClick={() => setSelectedSectionFilter('MY_SECTION_ONLY')}
                >
                  {userProfile.sectionName}
                </button>
              ) : null}
            </>
          ) : (
            <>
              <button
                type="button"
                className={`m3-chip ${selectedSectionFilter === 'STAFF_ALL' ? 'selected' : ''}`}
                onClick={() => setSelectedSectionFilter('STAFF_ALL')}
              >
                {strings.allTypes}
              </button>
              <button
                type="button"
                className={`m3-chip ${selectedSectionFilter === 'GENERAL_ONLY' ? 'selected' : ''}`}
                onClick={() => setSelectedSectionFilter('GENERAL_ONLY')}
              >
                {strings.generalLecturesOnlyFilter}
              </button>
              {staffSectionScopes.map((scope) => (
                <button
                  key={scope}
                  type="button"
                  className={`m3-chip ${selectedSectionFilter === scope ? 'selected' : ''}`}
                  onClick={() => setSelectedSectionFilter(scope)}
                >
                  {scope}
                </button>
              ))}
            </>
          )}
        </div>
      </div>

      {timetableState?.isLoading && !activeBundle ? (
        <div className="m3-card" style={{ alignItems: 'center', padding: '24px' }}>
          <span className="spinner" />
        </div>
      ) : !activeBundle || filteredSlots.length === 0 ? (
        <div className="m3-card" style={{ padding: '18px' }}>
          <div className="muted">{strings.noScheduleTitle}</div>
        </div>
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(290px, 1fr))', gap: '10px' }}>
          {filteredSlots.map((slot, idx) => {
            const dayMeta = TIMETABLE_DAYS.find((d) => d.id === Number(slot.dayOfWeek)) || TIMETABLE_DAYS[0];
            const isSection = slot.slotType === 'SECTION';
            const isGeneral = normalizeSectionKey(slot.sectionScope) === 'ALL';
            return (
              <div
                key={`${activeBundle.id}_${slot.dayOfWeek}_${slot.orderIndex}_${idx}`}
                className={`m3-card ${isGeneral ? 'accent-primary' : ''}`}
                style={{
                  gap: '8px',
                  borderColor: isGeneral ? 'rgba(245, 158, 11, 0.42)' : undefined
                }}
              >
                <div className="chip-row" style={{ flexWrap: 'wrap' }}>
                  <span className="pill" style={{ background: 'rgba(245,158,11,0.16)', color: '#FDE047' }}>
                    {isAr ? dayMeta.ar : dayMeta.en}
                  </span>
                  <span className={`pill ${isSection ? 'pill-secondary' : 'pill-primary'}`}>
                    {isSection ? strings.scheduleTypeSection : strings.generalLecturesOnlyFilter}
                  </span>
                  <span className="pill" style={{ background: 'rgba(255,255,255,0.06)' }}>
                    {slot.sectionScope}
                  </span>
                </div>

                <div style={{ fontWeight: 700, fontSize: '1.02rem' }}>{slot.subject}</div>

                <div className="row-gap muted" style={{ fontSize: '0.84rem', alignItems: 'flex-start' }}>
                  <UserCheck size={14} style={{ color: '#FDE047', flexShrink: 0, marginTop: '2px' }} />
                  <span>
                    {strings.instructorRoleLabel}: {slot.instructorName}
                  </span>
                </div>

                <div className="row-between" style={{ gap: '8px', alignItems: 'center' }}>
                  <div className="row-gap" style={{ fontSize: '0.84rem', color: 'var(--primary)', fontWeight: 600 }}>
                    <MapPin size={14} style={{ flexShrink: 0 }} />
                    <span>
                      {strings.hallOrLabLabel}: {slot.roomOrLab}
                    </span>
                  </div>
                  {canManage && onStartAttendanceForSlot ? (
                    <button
                      type="button"
                      className="btn btn-tonal"
                      style={{ minHeight: '36px', padding: '4px 10px' }}
                      onClick={() => onStartAttendanceForSlot(slot, activeBundle)}
                    >
                      <QrCode size={14} />
                      <span>QR</span>
                    </button>
                  ) : null}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {showImportModal && isSuperAdmin ? (
        <SuperAdminQuickTimetableModal
          strings={strings}
          activeBundle={activeBundle}
          initialSheetUrl={systemSettings?.scheduleImportUrl || ''}
          onClose={() => setShowImportModal(false)}
          onPublish={onPublishTimetable}
          onDelete={onDeleteTimetable}
          onShowToast={onShowToast}
        />
      ) : null}
    </div>
  );
}

function SuperAdminQuickTimetableModal({
  strings,
  activeBundle,
  initialSheetUrl = '',
  onClose,
  onPublish,
  onDelete,
  onShowToast
}) {
  const preset = useMemo(() => buildOfficialRenewable2026Timetable(), []);
  const seed = activeBundle || preset;

  const [timetableId, setTimetableId] = useState(seed.id || OFFICIAL_RENEWABLE_TIMETABLE_ID);
  const [academicYear, setAcademicYear] = useState(seed.academicYear || OFFICIAL_RENEWABLE_YEAR);
  const [departmentName, setDepartmentName] = useState(seed.departmentName || OFFICIAL_RENEWABLE_DEPT);
  const [academicSeason, setAcademicSeason] = useState(seed.academicSeason || OFFICIAL_RENEWABLE_SEASON);
  const [sectionScope, setSectionScope] = useState(seed.sectionScope || OFFICIAL_RENEWABLE_SECTION_SCOPE);
  const [titleOverride, setTitleOverride] = useState(seed.title || '');
  const [urlInput, setUrlInput] = useState(initialSheetUrl);
  const [rawText, setRawText] = useState(() => serializeTimetableToCsv(seed));
  const [busy, setBusy] = useState(false);

  const parsedPreview = useMemo(() => {
    try {
      const p = parseTimetableInput(rawText, {
        defaultDepartment: departmentName,
        defaultYear: academicYear,
        defaultSeason: academicSeason,
        defaultSectionScope: sectionScope
      });
      return { ok: Array.isArray(p.entries) && p.entries.length > 0, payload: p };
    } catch {
      return { ok: false, payload: null };
    }
  }, [rawText, departmentName, academicYear, academicSeason, sectionScope]);

  const handlePublishPayload = async (payload) => {
    setBusy(true);
    try {
      await onPublish?.({
        timetableId: timetableId.trim() || OFFICIAL_RENEWABLE_TIMETABLE_ID,
        title: titleOverride.trim() || payload.title,
        universitySubtitle: payload.universitySubtitle || '',
        departmentName: departmentName.trim() || payload.departmentName,
        academicYear: academicYear.trim() || payload.academicYear,
        academicSeason: academicSeason.trim() || payload.academicSeason,
        sectionScope: sectionScope.trim() || payload.sectionScope,
        entries: payload.entries
      });
      onClose();
    } catch (err) {
      onShowToast?.(safeUserErrorMessage(err, 'Could not publish timetable.'));
    } finally {
      setBusy(false);
    }
  };

  const handlePickFile = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.csv,.json,.xlsx,.txt';
    input.onchange = async () => {
      const f = input.files?.[0];
      if (!f) return;
      setBusy(true);
      try {
        const lower = String(f.name || '').toLowerCase();
        if (lower.endsWith('.json')) {
          const text = await f.text();
          setRawText(text);
        } else if (lower.endsWith('.csv') || lower.endsWith('.txt')) {
          const text = await f.text();
          setRawText(text);
        } else {
          const rows = await readSpreadsheetFile(f);
          const payload = parseTimetableFromRows(rows, {
            defaultDepartment: departmentName,
            defaultYear: academicYear,
            defaultSeason: academicSeason,
            defaultSectionScope: sectionScope
          });
          setRawText(serializeTimetableToJson({ ...payload, entries: payload.entries }));
        }
      } catch (err) {
        onShowToast?.(safeUserErrorMessage(err, 'Could not read timetable file.'));
      } finally {
        setBusy(false);
      }
    };
    input.click();
  };

  const handleSyncUrl = async () => {
    if (!urlInput.trim()) return;
    setBusy(true);
    try {
      const payload = await fetchTimetableInputFromUrl(urlInput.trim(), {
        defaultDepartment: departmentName,
        defaultYear: academicYear,
        defaultSeason: academicSeason,
        defaultSectionScope: sectionScope
      });
      await handlePublishPayload(payload);
    } catch (err) {
      onShowToast?.(safeUserErrorMessage(err, 'Could not fetch timetable from URL.'));
      setBusy(false);
    }
  };

  const copyText = async (txt, label) => {
    try {
      await navigator.clipboard.writeText(txt);
      onShowToast?.(label);
    } catch {
      onShowToast?.(label);
    }
  };

  return (
    <div className="modal-backdrop" onClick={() => (!busy ? onClose() : null)}>
      <div
        className="modal-panel"
        style={{ maxWidth: '680px', maxHeight: '90vh', overflowY: 'auto' }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{strings.quickTimetableImportAction}</h3>
          <button type="button" className="icon-btn" onClick={onClose} disabled={busy}>
            <X size={18} />
          </button>
        </div>

        <div className="muted" style={{ fontSize: '0.84rem' }}>{strings.timetableJsonCsvHint}</div>

        <button
          type="button"
          className="btn"
          style={{ background: '#F59E0B', color: '#0E0C1D', fontWeight: 700 }}
          disabled={busy}
          onClick={async () => {
            setBusy(true);
            try {
              await onPublish?.(preset);
              onClose();
            } catch (err) {
              onShowToast?.(safeUserErrorMessage(err, 'Could not publish official timetable.'));
            } finally {
              setBusy(false);
            }
          }}
        >
          <CloudUpload size={16} />
          <span>{strings.publishOfficial2026Btn}</span>
        </button>

        <div className="field-grid">
          <label>
            <span className="muted">{strings.academicYearLabel}</span>
            <input className="input" value={academicYear} onChange={(e) => setAcademicYear(e.target.value)} />
          </label>
          <label>
            <span className="muted">{strings.departmentNameLabel}</span>
            <input className="input" value={departmentName} onChange={(e) => setDepartmentName(e.target.value)} />
          </label>
          <label>
            <span className="muted">{strings.sectionScopeLabel}</span>
            <input className="input" value={sectionScope} onChange={(e) => setSectionScope(e.target.value)} />
          </label>
          <label>
            <span className="muted">Season</span>
            <input className="input" value={academicSeason} onChange={(e) => setAcademicSeason(e.target.value)} />
          </label>
          <label style={{ gridColumn: '1 / -1' }}>
            <span className="muted">{strings.courseTitleLabel}</span>
            <input className="input" value={titleOverride} onChange={(e) => setTitleOverride(e.target.value)} />
          </label>
          <label style={{ gridColumn: '1 / -1' }}>
            <span className="muted">Timetable ID</span>
            <input className="input" value={timetableId} onChange={(e) => setTimetableId(e.target.value)} />
          </label>
        </div>

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-secondary" disabled={busy} onClick={handlePickFile}>
            <Upload size={15} />
            <span>CSV / JSON / XLSX</span>
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={busy}
            onClick={() => {
              const json = serializeTimetableToJson(seed);
              setRawText(json);
              copyText(json, strings.copyJsonAction);
            }}
          >
            <Copy size={15} />
            <span>{strings.copyJsonAction}</span>
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={busy}
            onClick={() => {
              const csv = serializeTimetableToCsv(seed);
              setRawText(csv);
              copyText(csv, strings.copyCsvAction);
            }}
          >
            <Copy size={15} />
            <span>{strings.copyCsvAction}</span>
          </button>
        </div>

        <div className="row-gap" style={{ alignItems: 'flex-end' }}>
          <label style={{ flex: 1 }}>
            <span className="muted">{strings.scheduleImportUrlLabel}</span>
            <input
              className="input"
              placeholder="https://docs.google.com/spreadsheets/d/..."
              value={urlInput}
              onChange={(e) => setUrlInput(e.target.value)}
            />
          </label>
          <button type="button" className="btn btn-tonal" disabled={busy || !urlInput.trim()} onClick={handleSyncUrl}>
            {strings.syncScheduleAction}
          </button>
        </div>

        <label>
          <span className="muted">CSV / JSON</span>
          <textarea
            className="input"
            rows={7}
            style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}
            value={rawText}
            onChange={(e) => setRawText(e.target.value)}
          />
        </label>

        <div style={{ fontSize: '0.84rem', color: parsedPreview.ok ? 'var(--secondary)' : 'var(--error)' }}>
          {parsedPreview.ok
            ? `✓ ${parsedPreview.payload.entries.length} ${strings.periodsCountSuffix} (${parsedPreview.payload.academicYear} • ${parsedPreview.payload.departmentName})`
            : '⚠️ تعذر قراءة الصيغة الحالية — راجع CSV أو JSON.'}
        </div>

        <div className="row-between" style={{ flexWrap: 'wrap', gap: '8px' }}>
          {activeBundle && !activeBundle.isBundledFallback ? (
            <button
              type="button"
              className="btn"
              style={{ background: 'rgba(220,38,38,0.16)', color: 'var(--error)' }}
              disabled={busy}
              onClick={async () => {
                setBusy(true);
                try {
                  await onDelete?.(activeBundle.id);
                  onClose();
                } catch (err) {
                  onShowToast?.(safeUserErrorMessage(err, 'Could not delete timetable.'));
                } finally {
                  setBusy(false);
                }
              }}
            >
              <Trash2 size={15} />
              <span>{strings.deleteTimetableAction}</span>
            </button>
          ) : (
            <span />
          )}

          <div className="row-gap">
            <button type="button" className="btn btn-text" disabled={busy} onClick={onClose}>
              {strings.cancelAction}
            </button>
            <button
              type="button"
              className="btn btn-primary"
              disabled={busy || !parsedPreview.ok}
              onClick={() => handlePublishPayload(parsedPreview.payload)}
            >
              {busy ? <span className="spinner" /> : strings.publishTimetableAction}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
