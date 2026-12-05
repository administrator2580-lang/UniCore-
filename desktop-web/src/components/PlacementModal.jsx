import React, { useEffect, useMemo, useState } from 'react';
import { AlertCircle, BookOpen, CheckCircle2, GraduationCap, Info, X } from 'lucide-react';
import { fetchStudentRosterPreview, saveUserAcademicPlacement } from '../data/firestoreService';
import { safeUserErrorMessage } from '../security/validators';
import { sectionsMatch } from '../utils/arabicNormalize';

const DEFAULT_YEARS = ['الفرقة الأولى', 'الفرقة الثانية', 'الفرقة الثالثة', 'الفرقة الرابعة'];
const DEFAULT_SECTIONS = ['سكشن 1', 'سكشن 2', 'سكشن 3', 'سكشن 4'];

export default function PlacementModal({
  strings,
  db,
  auth,
  departments = [],
  academicSections = [],
  userProfile,
  canDismiss = true,
  onClose,
  onSaved,
  onShowToast
}) {
  const isAr = /[\u0600-\u06FF]/.test(strings.savePlacementAction || '');
  const isMandatoryOnboarding = !canDismiss || !userProfile?.placementCompleted;
  const [showGuidelinesStep, setShowGuidelinesStep] = useState(isMandatoryOnboarding);
  const [studentCode, setStudentCode] = useState(userProfile?.studentCode || '');
  const [enteredFullName, setEnteredFullName] = useState(
    userProfile?.displayName || auth.currentUser?.displayName || ''
  );
  const [rosterMatch, setRosterMatch] = useState(null);
  const [selectedDeptId, setSelectedDeptId] = useState(userProfile?.departmentId || departments[0]?.id || '');
  const [academicYear, setAcademicYear] = useState(userProfile?.academicYear || '');
  const [sectionName, setSectionName] = useState(userProfile?.sectionName || '');
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [lookupError, setLookupError] = useState('');

  useEffect(() => {
    if (!selectedDeptId && departments.length > 0) {
      setSelectedDeptId(departments[0].id);
    }
  }, [departments, selectedDeptId]);

  useEffect(() => {
    const clean = studentCode.trim();
    if (clean.length < 2) {
      setRosterMatch(null);
      setLookupError('');
      return undefined;
    }
    let cancelled = false;
    const timer = setTimeout(() => {
      fetchStudentRosterPreview(db, clean)
        .then((entry) => {
          if (cancelled) return;
          setLookupError('');
          setRosterMatch(entry);
          if (entry) {
            if (entry.departmentId) setSelectedDeptId(entry.departmentId);
            else if (entry.departmentName) {
              const foundDept = departments.find(
                (d) => d.name.trim().toLowerCase() === String(entry.departmentName).trim().toLowerCase()
              );
              if (foundDept) setSelectedDeptId(foundDept.id);
            }
            if (entry.academicYear) setAcademicYear(entry.academicYear);
            if (entry.sectionName) setSectionName(entry.sectionName);
          }
        })
        .catch((err) => {
          if (!cancelled) {
            setRosterMatch(null);
            setLookupError(
              safeUserErrorMessage(
                err,
                isAr ? 'تعذر التحقق من الكود في كشف الطلاب.' : 'Could not check student roster.'
              )
            );
          }
        });
    }, 350);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [studentCode, db, departments, isAr]);

  const selectedDept = useMemo(
    () => departments.find((d) => d.id === selectedDeptId) || null,
    [departments, selectedDeptId]
  );

  const yearOptions = useMemo(() => {
    if (selectedDept?.years?.length) return selectedDept.years;
    return DEFAULT_YEARS;
  }, [selectedDept]);

  const sectionOptions = useMemo(() => {
    const scoped = (academicSections || []).filter((sec) => {
      const deptOk = !sec.departmentId || !selectedDeptId || sec.departmentId === selectedDeptId;
      const yearOk =
        !sec.academicYear ||
        !academicYear.trim() ||
        sec.academicYear.trim().toLowerCase() === academicYear.trim().toLowerCase();
      return deptOk && yearOk;
    });
    const pool = scoped.length > 0 ? scoped : academicSections || [];
    const names = Array.from(
      new Set(pool.map((s) => String(s?.name || '').trim()).filter(Boolean))
    );
    return names.length > 0 ? names : DEFAULT_SECTIONS;
  }, [academicSections, selectedDeptId, academicYear]);

  const handleSave = async (e) => {
    e.preventDefault();
    if (saving || showGuidelinesStep) return;

    const cleanCode = studentCode.trim();
    const cleanName = enteredFullName.trim();
    const chosenYear = academicYear.trim();
    const chosenSection = sectionName.trim();

    if (cleanCode.length < 2) {
      setErrorMsg(
        isAr
          ? 'أدخل كود الطالب الجامعي الصحيح (رقمان على الأقل).'
          : 'Enter a valid student code (at least 2 characters).'
      );
      return;
    }
    if (cleanName.length < 2) {
      setErrorMsg(
        isAr
          ? 'يرجى إدخال الاسم الكامل المطابق لكشف الكلية.'
          : 'Please enter your full name matching the student roster.'
      );
      return;
    }
    if (!chosenYear) {
      setErrorMsg(
        isAr ? 'يرجى اختيار أو كتابة الفرقة الدراسية.' : 'Please select or enter your academic year.'
      );
      return;
    }
    if (!chosenSection) {
      setErrorMsg(
        isAr ? 'يرجى اختيار أو كتابة رقم السكشن.' : 'Please select or enter your section.'
      );
      return;
    }

    setErrorMsg('');
    setSaving(true);
    try {
      const savedPatch = await saveUserAcademicPlacement(db, auth, {
        studentCode: cleanCode,
        enteredFullName: cleanName,
        departmentId: selectedDept?.id || null,
        departmentName: selectedDept?.name || rosterMatch?.departmentName || strings.unassignedDept,
        academicYear: chosenYear,
        sectionName: chosenSection
      });
      onSaved?.(savedPatch);
      onShowToast(strings.savePlacementAction);
      onClose?.();
    } catch (err) {
      const safeMsg = safeUserErrorMessage(
        err,
        isAr
          ? 'تعذر التحقق من الكود وحفظ البيانات. تأكد من البيانات والاتصال ثم حاول مجدداً.'
          : 'Could not save academic placement. Please check your details and try again.'
      );
      setErrorMsg(safeMsg);
      onShowToast(safeMsg);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={() => (canDismiss && !saving ? onClose?.() : null)}>
      <form className="modal-panel" onClick={(e) => e.stopPropagation()} onSubmit={handleSave} noValidate>
        <div className="row-between">
          <div className="row-gap">
            <div className="pill pill-primary" style={{ padding: '8px', borderRadius: '10px' }}>
              <GraduationCap size={20} />
            </div>
            <h3 style={{ margin: 0 }}>
              {showGuidelinesStep ? strings.studentGuidelinesCardTitle : strings.academicPlacementTitle}
            </h3>
          </div>
          {canDismiss ? (
            <button type="button" className="icon-btn" disabled={saving} onClick={onClose}>
              <X size={18} />
            </button>
          ) : null}
        </div>

        {showGuidelinesStep ? (
          <>
            <div
              style={{
                background: '#13172A',
                border: '1px solid rgba(245, 158, 11, 0.35)',
                borderRadius: '14px',
                padding: '14px 16px',
                display: 'flex',
                flexDirection: 'column',
                gap: '10px',
                maxHeight: '54vh',
                overflowY: 'auto'
              }}
            >
              <div className="row-gap" style={{ color: '#FDE047', fontWeight: 800, fontSize: '0.98rem' }}>
                <Info size={18} style={{ color: '#F59E0B', flexShrink: 0 }} />
                <span>{strings.studentGuidelinesCardTitle}</span>
              </div>
              <div
                style={{
                  color: '#F1F5F9',
                  fontSize: '0.88rem',
                  lineHeight: 1.7,
                  whiteSpace: 'pre-wrap'
                }}
              >
                {strings.studentGuidelinesBody}
              </div>
            </div>

            <div className="row-between" style={{ justifyContent: 'flex-end', gap: '10px' }}>
              {canDismiss ? (
                <button type="button" className="btn btn-text" onClick={onClose}>
                  {strings.cancelAction}
                </button>
              ) : (
                <span />
              )}
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => setShowGuidelinesStep(false)}
              >
                {strings.understandAndContinuePlacement}
              </button>
            </div>
          </>
        ) : (
          <>
            <div className="row-between" style={{ gap: '8px', flexWrap: 'wrap' }}>
              <p className="muted" style={{ margin: 0, lineHeight: 1.55, flex: 1 }}>
                {strings.studentCodeRosterHelp}
              </p>
              <button
                type="button"
                className="btn btn-outlined"
                style={{ minHeight: '34px', padding: '4px 10px', fontSize: '0.8rem' }}
                onClick={() => setShowGuidelinesStep(true)}
              >
                <BookOpen size={14} />
                <span>{strings.studentGuidelinesCardTitle}</span>
              </button>
            </div>

            {errorMsg ? (
              <div
                className="pill pill-error"
                role="alert"
                style={{
                  borderRadius: '10px',
                  padding: '10px 12px',
                  width: '100%',
                  justifyContent: 'flex-start',
                  lineHeight: 1.45
                }}
              >
                <AlertCircle size={16} style={{ flexShrink: 0 }} />
                <span>{errorMsg}</span>
              </div>
            ) : null}

            <div className="field-group">
              <label className="field-label">{strings.studentCodeLabel}</label>
              <input
                className="m3-input"
                placeholder="2023001"
                value={studentCode}
                disabled={saving}
                onChange={(e) => {
                  setStudentCode(e.target.value);
                  setErrorMsg('');
                }}
              />
              {lookupError ? (
                <span style={{ color: 'var(--error)', fontSize: '0.82rem' }}>{lookupError}</span>
              ) : null}
              {rosterMatch ? (
                <div className="pill pill-secondary" style={{ width: 'fit-content' }}>
                  <CheckCircle2 size={14} />
                  <span>{rosterMatch.studentName}</span>
                </div>
              ) : null}
            </div>

            <div className="field-group">
              <label className="field-label">{strings.fullNameConfirmLabel}</label>
              <input
                className="m3-input"
                placeholder={strings.inviteNameLabel}
                value={enteredFullName}
                disabled={saving}
                onChange={(e) => {
                  setEnteredFullName(e.target.value);
                  setErrorMsg('');
                }}
              />
            </div>

            {departments.length > 0 ? (
              <div className="field-group">
                <span className="field-label">{strings.selectDepartmentLabel}</span>
                <div className="chip-row">
                  {departments.map((d) => (
                    <button
                      key={d.id}
                      type="button"
                      disabled={saving}
                      className={`m3-chip ${selectedDeptId === d.id ? 'selected' : ''}`}
                      onClick={() => {
                        setSelectedDeptId(d.id);
                        if (d.years?.length && !d.years.includes(academicYear)) {
                          setAcademicYear(d.years[0]);
                        }
                        setErrorMsg('');
                      }}
                    >
                      {d.name}
                    </button>
                  ))}
                </div>
              </div>
            ) : null}

            <div className="field-group">
              <span className="field-label">{strings.selectYearLabel}</span>
              <div className="chip-row">
                {yearOptions.map((yr) => (
                  <button
                    key={yr}
                    type="button"
                    disabled={saving}
                    className={`m3-chip ${academicYear === yr ? 'selected' : ''}`}
                    onClick={() => {
                      setAcademicYear(yr);
                      setErrorMsg('');
                    }}
                  >
                    {yr}
                  </button>
                ))}
              </div>
              <input
                className="m3-input"
                placeholder={strings.selectYearLabel}
                value={academicYear}
                disabled={saving}
                onChange={(e) => {
                  setAcademicYear(e.target.value);
                  setErrorMsg('');
                }}
              />
            </div>

            <div className="field-group">
              <span className="field-label">{strings.sectionLabel}</span>
              <div className="chip-row">
                {sectionOptions.map((sec) => (
                  <button
                    key={sec}
                    type="button"
                    disabled={saving}
                    className={`m3-chip ${sectionName.trim() && sectionsMatch(sectionName, sec) ? 'selected' : ''}`}
                    onClick={() => {
                      setSectionName(sec);
                      setErrorMsg('');
                    }}
                  >
                    {sec}
                  </button>
                ))}
              </div>
              <input
                className="m3-input"
                placeholder={strings.sectionHint}
                value={sectionName}
                disabled={saving}
                onChange={(e) => {
                  setSectionName(e.target.value);
                  setErrorMsg('');
                }}
              />
            </div>

            <div className="row-between" style={{ justifyContent: 'flex-end' }}>
              {canDismiss ? (
                <button type="button" className="btn btn-text" disabled={saving} onClick={onClose}>
                  {strings.cancelAction}
                </button>
              ) : (
                <span />
              )}
              <button
                type="submit"
                className="btn btn-primary"
                disabled={saving}
              >
                {saving ? <span className="spinner" /> : strings.savePlacementAction}
              </button>
            </div>
          </>
        )}
      </form>
    </div>
  );
}
