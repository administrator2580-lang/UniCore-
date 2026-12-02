import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  ClipboardList,
  Clock,
  ExternalLink,
  Link2,
  PlayCircle,
  Plus,
  RefreshCw,
  Trash2,
  X
} from 'lucide-react';
import {
  canManageAcademicItem,
  createAssignment,
  deleteAssignment,
  importClassroomAssignments,
  matchesStudentScope,
  toggleAssignmentCompleted
} from '../data/firestoreService';
import { fetchGoogleClassroomAssignments, requestClassroomAccessToken } from '../firebase/config';
import { openExternalHttpsUrl } from '../utils/externalLink';
import { safeUserErrorMessage } from '../security/validators';
import { formatAssignmentCountdown } from '../utils/countdown';

export default function AssignmentsView({
  strings,
  db,
  auth,
  userRole,
  userProfile,
  departments,
  assignments,
  onShowToast
}) {
  const canManage = userRole !== 'STUDENT';
  const completedIds = Array.isArray(userProfile?.completedAssignmentIds)
    ? userProfile.completedAssignmentIds
    : [];

  const [filter, setFilter] = useState('PENDING');
  const [selectedDeptId, setSelectedDeptId] = useState(null);
  const [selectedYear, setSelectedYear] = useState(null);
  const [syncingClassroom, setSyncingClassroom] = useState(false);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [createMode, setCreateMode] = useState('APP'); // 'APP' or 'CLASSROOM'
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

  const scopedAssignments = useMemo(() => {
    return assignments
      .filter((a) => {
        if (userRole === 'STUDENT') {
          return matchesStudentScope(userProfile, userRole, a);
        }
        if (userRole === 'DOCTOR') {
          const inScope =
            matchesStudentScope(userProfile, userRole, a) ||
            a.createdBy === auth.currentUser?.uid ||
            a.ownerUid === auth.currentUser?.uid;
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
        const isDone = completedIds.includes(a.id);
        const dueMs = Number(a.dueAtMillis) || 0;
        const isOverdue = !isDone && dueMs > 0 && nowMs > dueMs;
        const isDueSoon = !isDone && dueMs >= nowMs && dueMs - nowMs <= 24 * 60 * 60 * 1000;
        return { ...a, isDone, isOverdue, isDueSoon };
      });
  }, [assignments, userRole, userProfile, selectedDeptId, selectedYear, completedIds, nowMs]);

  const filteredList = useMemo(() => {
    return scopedAssignments.filter((a) => {
      if (filter === 'PENDING') return !a.isDone;
      if (filter === 'DONE') return a.isDone;
      if (filter === 'CLASSROOM') return a.sourceType === 'CLASSROOM';
      return true;
    });
  }, [scopedAssignments, filter]);

  const selectedDept = scopedDepartments.find((d) => d.id === selectedDeptId) || null;

  const openExternal = (url) => openExternalHttpsUrl(url, onShowToast);

  const handleSyncClassroom = async () => {
    setSyncingClassroom(true);
    try {
      const token = await requestClassroomAccessToken(auth);
      if (!token) {
        throw new Error('Could not obtain Google Classroom permission token.');
      }
      const fetched = await fetchGoogleClassroomAssignments(token);
      if (fetched.length === 0) {
        onShowToast('Google Classroom connected — 0 active tasks found.');
      } else {
        const savedCount = await importClassroomAssignments(db, auth, fetched, userProfile);
        onShowToast(`${strings.classroomSyncedToast} ${savedCount}`);
      }
    } catch (err) {
      onShowToast(safeUserErrorMessage(err, 'Classroom sync failed.'));
    } finally {
      setSyncingClassroom(false);
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
      {/* Hero & Classroom Integration Bar */}
      <div className="m3-card accent-secondary">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row-gap">
            <ClipboardList size={22} style={{ color: 'var(--primary)' }} />
            <div>
              <div style={{ fontWeight: 800, fontSize: '1.1rem' }}>{strings.myDueTitle}</div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>{strings.myDueSubtitle}</div>
            </div>
          </div>
          <div className="row-gap" style={{ flexWrap: 'wrap' }}>
            <button
              type="button"
              className="btn btn-tonal"
              disabled={syncingClassroom}
              onClick={handleSyncClassroom}
            >
              <RefreshCw size={15} className={syncingClassroom ? 'spin' : ''} />
              <span>{syncingClassroom ? strings.syncingClassroomLabel : strings.syncClassroomAction}</span>
            </button>
            <button
              type="button"
              className="btn btn-outlined"
              onClick={() => {
                setCreateMode('CLASSROOM');
                setShowCreateModal(true);
              }}
            >
              <Link2 size={15} />
              <span>{strings.addManualClassroomTask}</span>
            </button>
            {canManage ? (
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => {
                  setCreateMode('APP');
                  setShowCreateModal(true);
                }}
              >
                <Plus size={16} />
                <span>{strings.addAssignmentAction}</span>
              </button>
            ) : null}
          </div>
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
          { id: 'CLASSROOM', label: strings.dueFilterClassroom }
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
          const canDelete =
            canManageAcademicItem(userProfile, userRole, item) ||
            item.createdBy === auth.currentUser?.uid;
          const dueText = item.dueAtMillis ? new Date(item.dueAtMillis).toLocaleString() : '—';
          return (
            <div
              key={item.id}
              className={`m3-card ${item.isOverdue ? 'accent-error' : ''}`}
              style={item.isDone ? { opacity: 0.78 } : undefined}
            >
              <div className="row-between" style={{ flexWrap: 'wrap' }}>
                <div className="chip-row">
                  <span
                    className={`pill ${
                      item.isDone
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
                      {item.isDone
                        ? strings.completedBadge
                        : item.isOverdue
                          ? strings.overdueBadge
                          : item.isDueSoon
                            ? strings.dueSoonBadge
                            : strings.upcomingBadge}
                    </span>
                  </span>

                  {!item.isDone && item.dueAtMillis > 0 ? (
                    <span className={`pill ${item.isOverdue ? 'pill-error' : item.isDueSoon ? 'pill-tertiary' : 'pill-secondary'}`}>
                      ⏳ {formatAssignmentCountdown(item.dueAtMillis, nowMs, isArabic)}
                    </span>
                  ) : null}

                  {item.sourceType === 'CLASSROOM' ? (
                    <span className="pill pill-tertiary">Google Classroom</span>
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

                {canDelete ? (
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

              <div className="row-gap" style={{ flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className={`btn ${item.isDone ? 'btn-secondary' : 'btn-primary'}`}
                  onClick={() =>
                    toggleAssignmentCompleted(db, auth, item.id, completedIds).catch((e) =>
                      onShowToast(safeUserErrorMessage(e, 'Could not update assignment.'))
                    )
                  }
                >
                  <CheckCircle2 size={15} />
                  <span>{item.isDone ? strings.completedBadge : strings.markDoneAction}</span>
                </button>

                {item.classroomLink ? (
                  <button
                    type="button"
                    className="btn btn-outlined"
                    onClick={() => openExternal(item.classroomLink)}
                  >
                    <ExternalLink size={15} />
                    <span>{strings.openClassroomAction}</span>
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
          mode={createMode}
          userRole={userRole}
          departments={scopedDepartments}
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
    </div>
  );
}

function CreateAssignmentModal({ strings, mode, userRole, departments, userProfile, onClose, onSubmit }) {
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
  const [courseTitle, setCourseTitle] = useState('');
  const [dueDateStr, setDueDateStr] = useState(defaultDateTime);
  const [deptId, setDeptId] = useState(defaultDeptId);
  const [year, setYear] = useState(defaultYear);
  const [section, setSection] = useState(userProfile?.sectionName || '');
  const [classroomLink, setClassroomLink] = useState('');
  const [videoUrl, setVideoUrl] = useState('');
  const [saving, setSaving] = useState(false);

  const chosenDept = departments.find((d) => d.id === deptId) || null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSaving(true);
    const parsedDue = dueDateStr ? new Date(dueDateStr).getTime() : Date.now() + 86_400_000;
    await onSubmit({
      title,
      description,
      courseTitle,
      departmentId: mode === 'CLASSROOM' ? userProfile?.departmentId || null : chosenDept?.id || null,
      departmentName: mode === 'CLASSROOM' ? userProfile?.departmentName || null : chosenDept?.name || null,
      academicYear: mode === 'CLASSROOM' ? userProfile?.academicYear || null : year || null,
      sectionName: mode === 'CLASSROOM' ? userProfile?.sectionName || null : section || null,
      dueAtMillis: Number.isNaN(parsedDue) ? Date.now() + 86_400_000 : parsedDue,
      classroomLink,
      videoUrl,
      sourceType: mode === 'CLASSROOM' ? 'CLASSROOM' : 'APP',
      ownerUid: mode === 'CLASSROOM' ? 'SELF' : 'ALL'
    });
    setSaving(false);
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <form className="modal-panel" onClick={(e) => e.stopPropagation()} onSubmit={handleSubmit}>
        <div className="row-between">
          <h3 style={{ margin: 0 }}>
            {mode === 'CLASSROOM' ? strings.addManualClassroomTask : strings.addAssignmentAction}
          </h3>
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
        <div className="row-gap">
          <div className="field-group">
            <label className="field-label">{strings.selectCourseLabel}</label>
            <input className="m3-input" value={courseTitle} onChange={(e) => setCourseTitle(e.target.value)} />
          </div>
          <div className="field-group">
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

        {mode !== 'CLASSROOM' ? (
          <>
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
          </>
        ) : null}

        <div className="field-group">
          <label className="field-label">{strings.classroomLinkLabel}</label>
          <input
            className="m3-input"
            placeholder="https://classroom.google.com/..."
            value={classroomLink}
            onChange={(e) => setClassroomLink(e.target.value)}
          />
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
