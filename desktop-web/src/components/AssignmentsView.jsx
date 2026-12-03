import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  Award,
  CheckCircle2,
  ClipboardList,
  Clock,
  FileText,
  Paperclip,
  PlayCircle,
  Plus,
  Send,
  Trash2,
  X
} from 'lucide-react';
import {
  canManageAcademicItem,
  createAssignment,
  deleteAssignment,
  gradeAssignmentSubmission,
  matchesStudentScope,
  submitAssignmentWork,
  toggleAssignmentCompleted
} from '../data/firestoreService';
import { openExternalHttpsUrl } from '../utils/externalLink';
import { base64ToUint8, safeUserErrorMessage } from '../security/validators';
import { formatAssignmentCountdown } from '../utils/countdown';

const ALLOWED_ATTACHMENT_MIMES = new Set(['application/pdf', 'image/png', 'image/jpeg']);

function openValidatedAttachment(base64, mimeType, fileName, onShowToast) {
  try {
    const safeMime = ALLOWED_ATTACHMENT_MIMES.has(mimeType) ? mimeType : null;
    if (!safeMime || !base64) {
      throw new Error('Unsupported or unavailable attachment.');
    }
    const bytes = base64ToUint8(base64);
    const blob = new Blob([bytes], { type: safeMime });
    const url = URL.createObjectURL(blob);
    const win = window.open(url, '_blank', 'noopener,noreferrer');
    if (!win) {
      const a = document.createElement('a');
      a.href = url;
      a.download = fileName || 'attachment';
      document.body.appendChild(a);
      a.click();
      a.remove();
    }
    setTimeout(() => URL.revokeObjectURL(url), 60_000);
  } catch (err) {
    onShowToast?.(safeUserErrorMessage(err, 'Could not open attachment.'));
  }
}

export default function AssignmentsView({
  strings,
  db,
  auth,
  userRole,
  userProfile,
  departments = [],
  courses = [],
  assignments = [],
  submissions = [],
  onShowToast
}) {
  const canManage = userRole !== 'STUDENT';
  const currentUid = auth.currentUser?.uid || '';
  const completedIds = Array.isArray(userProfile?.completedAssignmentIds)
    ? userProfile.completedAssignmentIds
    : [];

  const [filter, setFilter] = useState('PENDING'); // PENDING | ALL | DONE | GRADED
  const [selectedDeptId, setSelectedDeptId] = useState(null);
  const [selectedYear, setSelectedYear] = useState(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [submitTarget, setSubmitTarget] = useState(null);
  const [gradingTarget, setGradingTarget] = useState(null);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const isArabic = strings.language !== 'ENGLISH';

  useEffect(() => {
    const id = setInterval(() => setNowMs(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);

  const scopedDepartments = useMemo(() => {
    if (userRole !== 'DOCTOR') return departments;
    const docDepts = Array.isArray(userProfile?.assignedDepartmentIds) ? userProfile.assignedDepartmentIds : [];
    const docYears = Array.isArray(userProfile?.assignedYears) ? userProfile.assignedYears : [];
    return departments
      .filter((d) => docDepts.length === 0 || docDepts.includes(d.id))
      .map((d) => {
        if (docYears.length === 0) return d;
        const yrs = (d.years || []).filter((y) =>
          docYears.some((ay) => ay.trim().toLowerCase() === String(y).trim().toLowerCase())
        );
        return { ...d, years: yrs.length > 0 ? yrs : docYears };
      });
  }, [departments, userRole, userProfile]);

  const scopedCourses = useMemo(() => {
    if (userRole !== 'DOCTOR') return courses;
    return courses.filter((c) =>
      canManageAcademicItem(userProfile, userRole, {
        courseId: c.id,
        departmentId: c.departmentId,
        academicYear: c.academicYear
      })
    );
  }, [courses, userRole, userProfile]);

  const scopedAssignments = useMemo(() => {
    return assignments
      .filter((a) => {
        if (userRole === 'STUDENT') {
          return matchesStudentScope(userProfile, userRole, a);
        }
        if (userRole === 'DOCTOR') {
          const inScope =
            matchesStudentScope(userProfile, userRole, a) ||
            a.createdBy === currentUid ||
            a.ownerUid === currentUid;
          if (!inScope) return false;
        }
        const matchesDept =
          !selectedDeptId ||
          a.departmentId === selectedDeptId ||
          a.departmentId === 'ALL';
        const matchesYear = !selectedYear || a.academicYear === selectedYear || !a.academicYear;
        return matchesDept && matchesYear;
      })
      .map((a) => {
        const mySubmission = submissions.find(
          (s) => s.assignmentId === a.id && s.userId === currentUid
        ) || null;
        const itemSubmissions = submissions.filter((s) => s.assignmentId === a.id);
        const isDone = completedIds.includes(a.id) || Boolean(mySubmission);
        const isGraded = mySubmission?.status === 'GRADED' && typeof mySubmission?.score === 'number';
        const dueMs = Number(a.dueAtMillis) || 0;
        const isOverdue = !isDone && dueMs > 0 && nowMs > dueMs;
        const isDueSoon = !isDone && dueMs >= nowMs && dueMs - nowMs <= 24 * 60 * 60 * 1000;
        return { ...a, isDone, isGraded, mySubmission, itemSubmissions, isOverdue, isDueSoon };
      });
  }, [assignments, submissions, userRole, userProfile, currentUid, selectedDeptId, selectedYear, completedIds, nowMs]);

  const filteredList = useMemo(() => {
    return scopedAssignments.filter((a) => {
      if (filter === 'PENDING') return !a.isDone;
      if (filter === 'DONE') return a.isDone;
      if (filter === 'GRADED') {
        return userRole === 'STUDENT'
          ? a.isGraded
          : a.itemSubmissions.some((s) => s.status === 'GRADED');
      }
      return true;
    });
  }, [scopedAssignments, filter, userRole]);

  const selectedDept = scopedDepartments.find((d) => d.id === selectedDeptId) || null;
  const openExternal = (url) => openExternalHttpsUrl(url, onShowToast);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      {/* Header Bar */}
      <div className="m3-card accent-secondary">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <ClipboardList size={22} style={{ color: 'var(--primary)' }} />
            <div>
              <div style={{ fontWeight: 800, fontSize: '1.1rem' }}>{strings.myDueTitle}</div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.myDueSubtitle}</div>
            </div>
          </div>
          {canManage ? (
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => setShowCreateModal(true)}
            >
              <Plus size={16} />
              <span>{strings.addAssignmentAction}</span>
            </button>
          ) : null}
        </div>
      </div>

      {/* Admin / Doctor Scope Filters */}
      {canManage && scopedDepartments.length > 0 ? (
        <div className="chip-scroll">
          <button
            type="button"
            className={`m3-chip ${selectedDeptId === null ? 'selected' : ''}`}
            onClick={() => {
              setSelectedDeptId(null);
              setSelectedYear(null);
            }}
          >
            {strings.allDepartments}
          </button>
          {scopedDepartments.map((d) => (
            <button
              key={d.id}
              type="button"
              className={`m3-chip ${selectedDeptId === d.id ? 'selected' : ''}`}
              onClick={() => {
                setSelectedDeptId(selectedDeptId === d.id ? null : d.id);
                setSelectedYear(null);
              }}
            >
              {d.name}
            </button>
          ))}
          {selectedDept?.years?.map((yr) => (
            <button
              key={yr}
              type="button"
              className={`m3-chip ${selectedYear === yr ? 'selected' : ''}`}
              onClick={() => setSelectedYear(selectedYear === yr ? null : yr)}
            >
              {yr}
            </button>
          ))}
        </div>
      ) : null}

      {/* Status Filter Chips */}
      <div className="chip-scroll">
        {[
          { id: 'PENDING', label: strings.dueFilterPending },
          { id: 'ALL', label: strings.dueFilterAll },
          { id: 'DONE', label: strings.dueFilterDone },
          { id: 'GRADED', label: strings.dueFilterGraded }
        ].map((chip) => (
          <button
            key={chip.id}
            type="button"
            className={`m3-chip ${filter === chip.id ? 'selected' : ''}`}
            onClick={() => setFilter(chip.id)}
          >
            {chip.label}
          </button>
        ))}
      </div>

      {/* Assignments List */}
      {filteredList.length === 0 ? (
        <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '32px 20px' }}>
          <CheckCircle2 size={42} style={{ color: 'var(--secondary)' }} />
          <div style={{ fontWeight: 700, fontSize: '1.08rem' }}>{strings.noAssignmentsTitle}</div>
          <div className="muted">{strings.noAssignmentsSub}</div>
        </div>
      ) : (
        filteredList.map((item) => {
          const canManageThis =
            canManageAcademicItem(userProfile, userRole, item) ||
            item.createdBy === currentUid;
          const dueText = item.dueAtMillis ? new Date(item.dueAtMillis).toLocaleString() : '—';
          const maxPts = Number(item.maxPoints) || 100;
          const mySub = item.mySubmission;

          return (
            <div
              key={item.id}
              className={`m3-card ${item.isOverdue ? 'accent-error' : ''}`}
              style={item.isDone && !item.isGraded ? { opacity: 0.88 } : undefined}
            >
              <div className="row-between" style={{ flexWrap: 'wrap' }}>
                <div className="chip-row">
                  <span
                    className={`pill ${
                      item.isGraded
                        ? 'pill-secondary'
                        : item.isDone
                          ? 'pill-secondary'
                          : item.isOverdue
                            ? 'pill-error'
                            : item.isDueSoon
                              ? 'pill-tertiary'
                              : 'pill-primary'
                    }`}
                  >
                    {item.isDone ? (
                      <CheckCircle2 size={13} />
                    ) : item.isOverdue || item.isDueSoon ? (
                      <AlertTriangle size={13} />
                    ) : (
                      <Clock size={13} />
                    )}
                    <span>
                      {item.isGraded
                        ? strings.gradedWorkBadge
                        : item.isDone
                          ? strings.completedBadge
                          : item.isOverdue
                            ? strings.overdueBadge
                            : item.isDueSoon
                              ? strings.dueSoonBadge
                              : strings.upcomingBadge}
                    </span>
                  </span>

                  <span className="pill pill-tertiary">
                    <Award size={13} />
                    <span>{maxPts} pts</span>
                  </span>

                  {!item.isDone && item.dueAtMillis > 0 ? (
                    <span className={`pill ${item.isOverdue ? 'pill-error' : item.isDueSoon ? 'pill-tertiary' : 'pill-secondary'}`}>
                      ⏳ {formatAssignmentCountdown(item.dueAtMillis, nowMs, isArabic)}
                    </span>
                  ) : null}

                  {item.courseTitle ? (
                    <span className="pill pill-secondary">{item.courseTitle}</span>
                  ) : null}

                  {item.academicYear || item.sectionName ? (
                    <span className="muted" style={{ fontSize: '0.78rem' }}>
                      {[item.departmentName, item.academicYear, item.sectionName].filter(Boolean).join(' • ')}
                    </span>
                  ) : null}
                </div>

                {canManageThis ? (
                  <button
                    type="button"
                    className="icon-btn"
                    style={{ color: 'var(--error)' }}
                    title={strings.deleteLabel}
                    onClick={() =>
                      deleteAssignment(db, item.id).catch((e) =>
                        onShowToast(safeUserErrorMessage(e, 'Could not delete assignment.'))
                      )
                    }
                  >
                    <Trash2 size={16} />
                  </button>
                ) : null}
              </div>

              <h3
                style={{
                  margin: 0,
                  fontSize: '1.1rem',
                  fontWeight: 700,
                  textDecoration: item.isDone ? 'line-through' : 'none'
                }}
              >
                {item.title}
              </h3>

              <p style={{ margin: 0, color: 'var(--text-secondary)', lineHeight: 1.5 }}>{item.description}</p>

              <div className="muted" style={{ fontSize: '0.84rem', fontWeight: 600 }}>
                <Clock size={14} style={{ verticalAlign: 'middle', marginInlineEnd: '6px' }} />
                {strings.dueDateTimeLabel}: {dueText}
              </div>

              {mySub ? (
                <div className="m3-subsurface" style={{ gap: '6px' }}>
                  <div className="row-between" style={{ flexWrap: 'wrap' }}>
                    <span className="pill pill-primary">
                      {mySub.status === 'GRADED'
                        ? `${strings.gradedWorkBadge}: ${mySub.score} / ${mySub.maxPoints || maxPts}`
                        : strings.submittedWorkBadge}
                    </span>
                    {mySub.attachmentBase64 ? (
                      <button
                        type="button"
                        className="btn btn-text"
                        style={{ minHeight: '30px', padding: '4px 8px', fontSize: '0.82rem' }}
                        onClick={() =>
                          openValidatedAttachment(
                            mySub.attachmentBase64,
                            mySub.attachmentMimeType,
                            mySub.attachmentName,
                            onShowToast
                          )
                        }
                      >
                        <FileText size={14} />
                        <span>{mySub.attachmentName || strings.openAttachmentAction}</span>
                      </button>
                    ) : null}
                  </div>
                  {mySub.answerText ? (
                    <div style={{ fontSize: '0.88rem', whiteSpace: 'pre-wrap' }}>{mySub.answerText}</div>
                  ) : null}
                  {mySub.feedback ? (
                    <div style={{ fontSize: '0.84rem', color: 'var(--secondary)', fontWeight: 600 }}>
                      {strings.feedbackLabel}: {mySub.feedback}
                    </div>
                  ) : null}
                </div>
              ) : null}

              <div className="row-gap" style={{ flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className={`btn ${completedIds.includes(item.id) ? 'btn-secondary' : 'btn-outlined'}`}
                  onClick={() =>
                    toggleAssignmentCompleted(db, auth, item.id, completedIds).catch((e) =>
                      onShowToast(safeUserErrorMessage(e, 'Could not update assignment.'))
                    )
                  }
                >
                  <CheckCircle2 size={15} />
                  <span>{completedIds.includes(item.id) ? strings.completedBadge : strings.markDoneAction}</span>
                </button>

                {userRole === 'STUDENT' && mySub?.status !== 'GRADED' ? (
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={() => setSubmitTarget(item)}
                  >
                    <Send size={15} />
                    <span>{mySub ? strings.resubmitWorkAction : strings.submitWorkAction}</span>
                  </button>
                ) : null}

                {canManageThis ? (
                  <button
                    type="button"
                    className="btn btn-primary"
                    onClick={() => setGradingTarget(item)}
                  >
                    <Award size={15} />
                    <span>
                      {strings.gradeSubmissionsAction} ({item.itemSubmissions.length})
                    </span>
                  </button>
                ) : null}

                {item.attachmentBase64 ? (
                  <button
                    type="button"
                    className="btn btn-tonal"
                    onClick={() =>
                      openValidatedAttachment(
                        item.attachmentBase64,
                        item.attachmentMimeType,
                        item.attachmentName,
                        onShowToast
                      )
                    }
                  >
                    <Paperclip size={15} />
                    <span>{item.attachmentName || strings.openAttachmentAction}</span>
                  </button>
                ) : null}

                {item.videoUrl ? (
                  <button
                    type="button"
                    className="btn btn-tonal"
                    onClick={() => openExternal(item.videoUrl)}
                  >
                    <PlayCircle size={15} />
                    <span>{strings.watchVideoAction}</span>
                  </button>
                ) : null}
              </div>
            </div>
          );
        })
      )}

      {showCreateModal ? (
        <CreateAssignmentModal
          strings={strings}
          userRole={userRole}
          departments={scopedDepartments}
          courses={scopedCourses}
          userProfile={userProfile}
          onClose={() => setShowCreateModal(false)}
          onSubmit={async (payload) => {
            try {
              await createAssignment(db, auth, payload);
              setShowCreateModal(false);
              onShowToast(strings.addAssignmentAction);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not create assignment.'));
            }
          }}
        />
      ) : null}

      {submitTarget ? (
        <SubmitWorkModal
          strings={strings}
          assignment={submitTarget}
          existingSubmission={submitTarget.mySubmission}
          onClose={() => setSubmitTarget(null)}
          onSubmit={async ({ answerText, attachmentFile }) => {
            try {
              await submitAssignmentWork(db, auth, {
                assignment: submitTarget,
                answerText,
                attachmentFile
              });
              setSubmitTarget(null);
              onShowToast(strings.submittedWorkBadge);
            } catch (err) {
              onShowToast(safeUserErrorMessage(err, 'Could not submit assignment.'));
            }
          }}
        />
      ) : null}

      {gradingTarget ? (
        <SubmissionsGradingModal
          strings={strings}
          db={db}
          auth={auth}
          assignment={gradingTarget}
          submissions={submissions.filter((s) => s.assignmentId === gradingTarget.id)}
          onClose={() => setGradingTarget(null)}
          onShowToast={onShowToast}
        />
      ) : null}
    </div>
  );
}

function SubmitWorkModal({ strings, assignment, existingSubmission, onClose, onSubmit }) {
  const [answerText, setAnswerText] = useState(existingSubmission?.answerText || '');
  const [attachmentFile, setAttachmentFile] = useState(null);
  const [saving, setSaving] = useState(false);

  const pickFile = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.pdf,application/pdf,image/png,image/jpeg';
    input.onchange = () => {
      const f = input.files?.[0];
      if (f) setAttachmentFile(f);
    };
    input.click();
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form
        className="modal-panel"
        onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => {
          e.preventDefault();
          setSaving(true);
          await onSubmit({ answerText, attachmentFile });
          setSaving(false);
        }}
      >
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{assignment.title}</h3>
          <button type="button" className="icon-btn" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <div className="field-group">
          <label className="field-label">{strings.answerTextLabel}</label>
          <textarea
            className="m3-textarea"
            rows={4}
            value={answerText}
            onChange={(e) => setAnswerText(e.target.value)}
            placeholder={strings.answerTextLabel}
          />
        </div>

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-outlined" onClick={pickFile}>
            <Paperclip size={15} />
            <span>{strings.attachAssignmentFileAction}</span>
          </button>
          {attachmentFile ? (
            <div className="row-gap pill pill-secondary" style={{ padding: '6px 10px' }}>
              <span>{attachmentFile.name}</span>
              <button
                type="button"
                className="icon-btn"
                style={{ width: '22px', height: '22px' }}
                onClick={() => setAttachmentFile(null)}
              >
                <X size={13} />
              </button>
            </div>
          ) : null}
        </div>

        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button
            type="submit"
            className="btn btn-primary"
            disabled={saving || (!answerText.trim() && !attachmentFile)}
          >
            {saving ? <span className="spinner" /> : strings.submitWorkAction}
          </button>
        </div>
      </form>
    </div>
  );
}

function SubmissionsGradingModal({ strings, db, auth, assignment, submissions, onClose, onShowToast }) {
  const maxPoints = Number(assignment.maxPoints) || 100;
  const [draftScores, setDraftScores] = useState({});
  const [draftFeedback, setDraftFeedback] = useState({});
  const [savingId, setSavingId] = useState(null);

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-panel"
        style={{ maxWidth: '720px', maxHeight: '88vh', overflowY: 'auto' }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="row-between">
          <div>
            <h3 style={{ margin: 0 }}>{strings.gradeSubmissionsAction}</h3>
            <div className="muted" style={{ fontSize: '0.82rem' }}>
              {assignment.title} • {strings.maxPointsLabel}: {maxPoints}
            </div>
          </div>
          <button type="button" className="icon-btn" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        {submissions.length === 0 ? (
          <div className="muted" style={{ padding: '16px 0', textAlign: 'center' }}>
            {strings.noSubmissionsYet}
          </div>
        ) : (
          submissions.map((sub) => {
            const scoreVal = draftScores[sub.id] ?? (typeof sub.score === 'number' ? String(sub.score) : '');
            const fbVal = draftFeedback[sub.id] ?? (sub.feedback || '');
            return (
              <div key={sub.id} className="m3-subsurface" style={{ gap: '8px' }}>
                <div className="row-between" style={{ flexWrap: 'wrap' }}>
                  <div style={{ fontWeight: 700 }}>{sub.studentName}</div>
                  <span className={`pill ${sub.status === 'GRADED' ? 'pill-secondary' : 'pill-primary'}`}>
                    {sub.status === 'GRADED'
                      ? `${sub.score} / ${sub.maxPoints || maxPoints}`
                      : strings.submittedWorkBadge}
                  </span>
                </div>

                {sub.answerText ? (
                  <div style={{ fontSize: '0.9rem', whiteSpace: 'pre-wrap' }}>{sub.answerText}</div>
                ) : null}

                {sub.attachmentBase64 ? (
                  <div>
                    <button
                      type="button"
                      className="btn btn-tonal"
                      style={{ minHeight: '34px', padding: '4px 10px', fontSize: '0.82rem' }}
                      onClick={() =>
                        openValidatedAttachment(
                          sub.attachmentBase64,
                          sub.attachmentMimeType,
                          sub.attachmentName,
                          onShowToast
                        )
                      }
                    >
                      <Paperclip size={14} />
                      <span>{sub.attachmentName || strings.openAttachmentAction}</span>
                    </button>
                  </div>
                ) : null}

                <div className="row-gap" style={{ flexWrap: 'wrap', alignItems: 'flex-end' }}>
                  <div className="field-group" style={{ width: '140px' }}>
                    <label className="field-label">{strings.scoreOutOfLabel} {maxPoints}</label>
                    <input
                      type="number"
                      min={0}
                      max={maxPoints}
                      className="m3-input"
                      value={scoreVal}
                      onChange={(e) => setDraftScores((p) => ({ ...p, [sub.id]: e.target.value }))}
                    />
                  </div>
                  <div className="field-group" style={{ flex: 1, minWidth: '180px' }}>
                    <label className="field-label">{strings.feedbackLabel}</label>
                    <input
                      className="m3-input"
                      value={fbVal}
                      onChange={(e) => setDraftFeedback((p) => ({ ...p, [sub.id]: e.target.value }))}
                    />
                  </div>
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={savingId === sub.id || scoreVal === ''}
                    onClick={async () => {
                      setSavingId(sub.id);
                      try {
                        await gradeAssignmentSubmission(db, auth, {
                          submission: sub,
                          score: Number(scoreVal),
                          maxPoints,
                          feedback: fbVal
                        });
                        onShowToast(`${strings.gradedWorkBadge}: ${sub.studentName}`);
                      } catch (err) {
                        onShowToast(safeUserErrorMessage(err, 'Could not save grade.'));
                      } finally {
                        setSavingId(null);
                      }
                    }}
                  >
                    {savingId === sub.id ? <span className="spinner" /> : strings.saveGradeAction}
                  </button>
                </div>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}

function CreateAssignmentModal({
  strings,
  userRole,
  departments,
  courses = [],
  userProfile,
  onClose,
  onSubmit
}) {
  const defaultLocal = new Date(Date.now() + 2 * 24 * 60 * 60 * 1000);
  const pad = (n) => String(n).padStart(2, '0');
  const defaultDateTime = `${defaultLocal.getFullYear()}-${pad(defaultLocal.getMonth() + 1)}-${pad(defaultLocal.getDate())}T23:59`;
  const isDoctor = userRole === 'DOCTOR';
  const defaultDeptId = isDoctor
    ? userProfile?.assignedDepartmentIds?.[0] || departments[0]?.id || ''
    : userProfile?.departmentId || '';
  const defaultYear = isDoctor
    ? userProfile?.assignedYears?.[0] || departments.find((d) => d.id === defaultDeptId)?.years?.[0] || ''
    : userProfile?.academicYear || '';

  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [courseId, setCourseId] = useState('');
  const [courseTitle, setCourseTitle] = useState('');
  const [dueDateStr, setDueDateStr] = useState(defaultDateTime);
  const [maxPoints, setMaxPoints] = useState(100);
  const [deptId, setDeptId] = useState(defaultDeptId);
  const [year, setYear] = useState(defaultYear);
  const [section, setSection] = useState('');
  const [videoUrl, setVideoUrl] = useState('');
  const [attachmentFile, setAttachmentFile] = useState(null);
  const [saving, setSaving] = useState(false);

  const chosenDept = departments.find((d) => d.id === deptId) || null;

  const pickFile = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.pdf,application/pdf,image/png,image/jpeg';
    input.onchange = () => {
      const f = input.files?.[0];
      if (f) setAttachmentFile(f);
    };
    input.click();
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSaving(true);
    const parsedDue = dueDateStr ? new Date(dueDateStr).getTime() : Date.now() + 86_400_000;
    await onSubmit({
      title,
      description,
      courseId,
      courseTitle,
      departmentId: chosenDept?.id || null,
      departmentName: chosenDept?.name || null,
      academicYear: year || null,
      sectionName: section || null,
      dueAtMillis: Number.isNaN(parsedDue) ? Date.now() + 86_400_000 : parsedDue,
      maxPoints,
      attachmentFile,
      videoUrl,
      ownerUid: 'ALL'
    });
    setSaving(false);
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form className="modal-panel" onClick={(e) => e.stopPropagation()} onSubmit={handleSubmit}>
        <div className="row-between">
          <h3 style={{ margin: 0 }}>{strings.addAssignmentAction}</h3>
          <button type="button" className="icon-btn" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <div className="field-group">
          <label className="field-label">{strings.assignmentTitleLabel}</label>
          <input className="m3-input" value={title} onChange={(e) => setTitle(e.target.value)} required />
        </div>
        <div className="field-group">
          <label className="field-label">{strings.assignmentDescLabel}</label>
          <textarea className="m3-textarea" rows={2} value={description} onChange={(e) => setDescription(e.target.value)} required />
        </div>

        {courses.length > 0 ? (
          <div className="field-group">
            <label className="field-label">{strings.selectCourseLabel}</label>
            <select
              className="m3-input"
              value={courseId}
              onChange={(e) => {
                const c = courses.find((item) => item.id === e.target.value);
                setCourseId(e.target.value);
                if (c) {
                  setCourseTitle(c.title || '');
                  if (c.departmentId) setDeptId(c.departmentId);
                  if (c.academicYear && c.academicYear !== 'ALL') setYear(c.academicYear);
                  if (c.sectionName) setSection(c.sectionName);
                }
              }}
            >
              <option value="">—</option>
              {courses.map((c) => (
                <option key={c.id} value={c.id}>{c.title}</option>
              ))}
            </select>
          </div>
        ) : null}

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <div className="field-group" style={{ flex: '1 1 160px' }}>
            <label className="field-label">{strings.lectureCourseLabel}</label>
            <input className="m3-input" value={courseTitle} onChange={(e) => setCourseTitle(e.target.value)} />
          </div>
          <div className="field-group" style={{ width: '120px' }}>
            <label className="field-label">{strings.maxPointsLabel}</label>
            <input
              type="number"
              min={1}
              max={1000}
              className="m3-input"
              value={maxPoints}
              onChange={(e) => setMaxPoints(e.target.value)}
            />
          </div>
          <div className="field-group" style={{ flex: '1 1 180px' }}>
            <label className="field-label">{strings.dueDateTimeLabel}</label>
            <input
              type="datetime-local"
              className="m3-input"
              value={dueDateStr}
              onChange={(e) => setDueDateStr(e.target.value)}
              required
            />
          </div>
        </div>

        {departments.length > 0 ? (
          <div className="field-group">
            <span className="field-label">{strings.selectDepartmentLabel}</span>
            <div className="chip-scroll">
              {!isDoctor ? (
                <button
                  type="button"
                  className={`m3-chip ${!deptId ? 'selected' : ''}`}
                  onClick={() => {
                    setDeptId('');
                    setYear('');
                  }}
                >
                  {strings.allDepartments}
                </button>
              ) : null}
              {departments.map((d) => (
                <button
                  key={d.id}
                  type="button"
                  className={`m3-chip ${deptId === d.id ? 'selected' : ''}`}
                  onClick={() => {
                    setDeptId(d.id);
                    setYear('');
                  }}
                >
                  {d.name}
                </button>
              ))}
            </div>
          </div>
        ) : null}

        <div className="row-gap">
          <div className="field-group">
            <label className="field-label">{strings.selectYearLabel}</label>
            <input
              className="m3-input"
              placeholder={strings.allYears}
              value={year}
              onChange={(e) => setYear(e.target.value)}
            />
          </div>
          <div className="field-group">
            <label className="field-label">{strings.sectionLabel}</label>
            <input
              className="m3-input"
              placeholder={strings.allSectionsOption}
              value={section}
              onChange={(e) => setSection(e.target.value)}
            />
          </div>
        </div>

        <div className="row-gap" style={{ flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-outlined" onClick={pickFile}>
            <Paperclip size={15} />
            <span>{strings.attachAssignmentFileAction}</span>
          </button>
          {attachmentFile ? (
            <div className="row-gap pill pill-secondary" style={{ padding: '6px 10px' }}>
              <span>{attachmentFile.name}</span>
              <button
                type="button"
                className="icon-btn"
                style={{ width: '22px', height: '22px' }}
                onClick={() => setAttachmentFile(null)}
              >
                <X size={13} />
              </button>
            </div>
          ) : null}
        </div>

        <div className="field-group">
          <label className="field-label">{strings.lectureVideoUrlLabel}</label>
          <input
            className="m3-input"
            placeholder="https://..."
            value={videoUrl}
            onChange={(e) => setVideoUrl(e.target.value)}
          />
        </div>

        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="btn btn-text" onClick={onClose}>
            {strings.cancelAction}
          </button>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? <span className="spinner" /> : strings.publishAction}
          </button>
        </div>
      </form>
    </div>
  );
}
