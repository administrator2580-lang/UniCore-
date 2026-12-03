import React, { useState } from 'react';
import {
  Bell,
  CheckCircle2,
  ClipboardCheck,
  ClipboardList,
  Megaphone,
  School,
  Send,
  Shield,
  ShieldAlert,
  Trash2,
  Video,
  X
} from 'lucide-react';
import { deleteNotification, sendNotification } from '../data/firestoreService';
import { safeUserErrorMessage } from '../security/validators';

export default function NotificationsDrawer({
  strings,
  db,
  auth,
  userRole,
  userProfile,
  departments = [],
  notifications,
  readIds,
  onMarkRead,
  onMarkAllRead,
  onNavigateFromNotification,
  onClose,
  onShowToast
}) {
  const isDoctor = userRole === 'DOCTOR';
  const scopedDepartments = React.useMemo(() => {
    if (!isDoctor) return departments;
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
  }, [departments, isDoctor, userProfile]);

  const [showComposer, setShowComposer] = useState(false);
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [targetDeptId, setTargetDeptId] = useState(
    isDoctor ? userProfile?.assignedDepartmentIds?.[0] || '' : ''
  );
  const [targetYear, setTargetYear] = useState(
    isDoctor ? userProfile?.assignedYears?.[0] || '' : ''
  );
  const [targetSection, setTargetSection] = useState('');

  const chosenDept = scopedDepartments.find((d) => d.id === targetDeptId) || null;
  const hasUnread = notifications.some((n) => !readIds.includes(n.id));

  const categoryIcon = (cat) => {
    switch (cat) {
      case 'COURSE':
        return <School size={18} />;
      case 'QUIZ':
        return <ClipboardCheck size={18} />;
      case 'GRADE':
        return <CheckCircle2 size={18} />;
      case 'ROLE':
        return <Shield size={18} />;
      case 'SECURITY':
        return <ShieldAlert size={18} />;
      case 'ASSIGNMENT':
        return <ClipboardList size={18} />;
      case 'LECTURE':
      case 'ZOOM':
        return <Video size={18} />;
      case 'CHALLENGE':
        return <ClipboardCheck size={18} />;
      default:
        return <Megaphone size={18} />;
    }
  };

  return (
    <div className="drawer-backdrop" onClick={onClose}>
      <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
        <div className="row-between">
          <div className="row-gap">
            <Bell size={20} style={{ color: 'var(--primary)' }} />
            <h3 style={{ margin: 0 }}>{strings.notificationsTitle}</h3>
          </div>
          <div className="row-gap">
            {hasUnread ? (
              <button
                type="button"
                className="btn btn-text"
                onClick={() => onMarkAllRead(notifications.map((n) => n.id))}
              >
                {strings.markAllRead}
              </button>
            ) : null}
            <button type="button" className="icon-btn" onClick={onClose}>
              <X size={18} />
            </button>
          </div>
        </div>

        {userRole !== 'STUDENT' ? (
          <>
            <button
              type="button"
              className="btn btn-outlined"
              onClick={() => setShowComposer(!showComposer)}
            >
              <Megaphone size={16} />
              <span>{strings.sendNotificationTitle}</span>
            </button>
            {showComposer ? (
              <form
                className="m3-subsurface"
                onSubmit={async (e) => {
                  e.preventDefault();
                  try {
                    await sendNotification(db, auth, {
                      title,
                      body,
                      category: 'ANNOUNCEMENT',
                      targetUid: 'ALL',
                      targetDepartmentId: chosenDept?.id || null,
                      targetDepartmentName: chosenDept?.name || null,
                      targetYear: targetYear.trim() || 'ALL',
                      targetSection: targetSection.trim() || null
                    });
                    setTitle('');
                    setBody('');
                    setTargetDeptId('');
                    setTargetYear('');
                    setTargetSection('');
                    setShowComposer(false);
                    onShowToast(strings.sendAction);
                  } catch (err) {
                    onShowToast(safeUserErrorMessage(err, 'Could not send notification.'));
                  }
                }}
              >
                <input
                  className="m3-input"
                  placeholder={strings.notificationTitleLabel}
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  required
                />
                <textarea
                  className="m3-textarea"
                  rows={2}
                  placeholder={strings.notificationBodyLabel}
                  value={body}
                  onChange={(e) => setBody(e.target.value)}
                  required
                />
                <span className="field-label">{strings.targetAudienceLabel}</span>
                {scopedDepartments.length > 0 ? (
                  <select
                    className="m3-input"
                    value={targetDeptId}
                    onChange={(e) => {
                      setTargetDeptId(e.target.value);
                      setTargetYear('');
                    }}
                  >
                    {!isDoctor ? <option value="">{strings.allDepartments}</option> : null}
                    {scopedDepartments.map((d) => (
                      <option key={d.id} value={d.id}>{d.name}</option>
                    ))}
                  </select>
                ) : null}
                <div className="row-gap">
                  <input
                    className="m3-input"
                    list="notif-year-options"
                    placeholder={strings.allYears}
                    value={targetYear}
                    onChange={(e) => setTargetYear(e.target.value)}
                  />
                  {chosenDept?.years?.length ? (
                    <datalist id="notif-year-options">
                      {chosenDept.years.map((yr) => (
                        <option key={yr} value={yr} />
                      ))}
                    </datalist>
                  ) : null}
                  <input
                    className="m3-input"
                    placeholder={strings.allSectionsOption}
                    value={targetSection}
                    onChange={(e) => setTargetSection(e.target.value)}
                  />
                </div>
                <button type="submit" className="btn btn-primary">
                  <Send size={15} />
                  <span>
                    {strings.sendAction} ({strings.sendToAllLabel})
                  </span>
                </button>
              </form>
            ) : null}
          </>
        ) : null}

        {notifications.length === 0 ? (
          <div className="m3-card" style={{ alignItems: 'center', textAlign: 'center', padding: '26px' }}>
            <Bell size={34} style={{ color: 'var(--primary)' }} />
            <div style={{ fontWeight: 700 }}>{strings.noNotificationsTitle}</div>
            <div className="muted">{strings.noNotificationsSub}</div>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            {notifications.map((n) => {
              const unread = !readIds.includes(n.id);
              return (
                <div
                  key={n.id}
                  className="m3-card"
                  style={{
                    cursor: 'pointer',
                    background: unread ? 'color-mix(in srgb, var(--primary-container) 34%, var(--surface))' : undefined,
                    borderColor: unread ? 'color-mix(in srgb, var(--primary) 45%, transparent)' : undefined
                  }}
                  onClick={() => {
                    onMarkRead(n.id);
                    if (onNavigateFromNotification) {
                      onNavigateFromNotification(n);
                    }
                  }}
                >
                  <div className="row-gap" style={{ alignItems: 'flex-start' }}>
                    <div className="pill pill-primary" style={{ padding: '8px', borderRadius: '10px' }}>
                      {categoryIcon(n.category)}
                    </div>
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div className="row-between">
                        <span style={{ fontWeight: unread ? 800 : 600 }}>{n.title}</span>
                        <div className="row-gap" style={{ gap: '6px' }}>
                          {unread ? (
                            <span
                              style={{
                                width: '8px',
                                height: '8px',
                                borderRadius: '50%',
                                background: 'var(--primary)',
                                flexShrink: 0
                              }}
                            />
                          ) : null}
                          {userRole === 'SUPER_ADMIN' ? (
                            <button
                              type="button"
                              className="icon-btn"
                              style={{ width: '28px', height: '28px', color: 'var(--error)' }}
                              title={strings.deleteLabel}
                              onClick={(e) => {
                                e.stopPropagation();
                                deleteNotification(db, auth, n.id).catch((err) =>
                                  onShowToast(safeUserErrorMessage(err, 'Could not delete notification.'))
                                );
                              }}
                            >
                              <Trash2 size={14} />
                            </button>
                          ) : null}
                        </div>
                      </div>
                      <div className="muted" style={{ marginTop: '4px' }}>{n.body}</div>
                      <div style={{ color: 'var(--primary)', fontSize: '0.78rem', fontWeight: 600, marginTop: '4px' }}>
                        {[
                          n.senderName,
                          n.targetDepartmentName,
                          n.targetYear && n.targetYear !== 'ALL' ? n.targetYear : null,
                          n.targetSection
                        ]
                          .filter(Boolean)
                          .join(' • ')}
                      </div>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
