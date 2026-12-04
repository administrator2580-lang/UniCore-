import { hasDoctorScope, matchesDoctorScope, matchesStudentScope } from './firestoreService';

export function computeStudentProgress({
  studentProfile,
  allCourses = [],
  allAssignments = [],
  allSubmissions = [],
  allQuizzes = [],
  allAttempts = [],
  allLectures = [],
  allLectureAttendances = [],
  allAttendanceSessions = [],
  allAttendanceRecords = [],
  showAttendanceInProgress = true,
  progressAttendanceWeight = 25,
  doctorProfile = null,
  filterCourseId = null,
  nowMs = Date.now()
}) {
  if (!studentProfile) {
    return {
      overallPct: 0,
      solvedQuizzes: 0,
      totalQuizzes: 0,
      completedAssignments: 0,
      totalAssignments: 0,
      followedLectures: 0,
      totalLectures: 0,
      attendedLiveLectures: 0,
      totalLiveLectures: 0,
      attendedQrSessions: 0,
      totalQrSessions: 0,
      qrAttendancePct: 0,
      overdueAssignments: 0,
      avgQuizScore: null,
      avgAssignmentPct: null,
      isAtRisk: false,
      scopedCourses: [],
      scopedAssignments: [],
      scopedQuizzes: [],
      scopedLectures: [],
      scopedAttendanceSessions: [],
      studentAttempts: [],
      studentSubmissions: [],
      studentAttendances: [],
      studentQrRecords: []
    };
  }

  const restrictToDoctor = Boolean(doctorProfile && hasDoctorScope(doctorProfile));

  const scopedCourses = allCourses.filter(
    (c) =>
      matchesStudentScope(studentProfile, 'STUDENT', c) &&
      (!restrictToDoctor || matchesDoctorScope(doctorProfile, c)) &&
      (!filterCourseId || c.id === filterCourseId)
  );

  const scopedAssignments = allAssignments.filter((a) => {
    const personalOrCourse = a.ownerUid === 'ALL' || a.ownerUid === studentProfile.userId;
    return (
      personalOrCourse &&
      matchesStudentScope(studentProfile, 'STUDENT', a) &&
      (!restrictToDoctor || matchesDoctorScope(doctorProfile, a)) &&
      (!filterCourseId || a.courseId === filterCourseId)
    );
  });

  const scopedQuizzes = allQuizzes.filter(
    (q) =>
      matchesStudentScope(studentProfile, 'STUDENT', q) &&
      (!restrictToDoctor || matchesDoctorScope(doctorProfile, q)) &&
      (!filterCourseId || q.courseId === filterCourseId)
  );

  const scopedLectures = allLectures.filter(
    (lec) =>
      matchesStudentScope(studentProfile, 'STUDENT', lec) &&
      (!restrictToDoctor || matchesDoctorScope(doctorProfile, lec)) &&
      (!filterCourseId || lec.courseId === filterCourseId)
  );

  const scopedAttendanceSessions = allAttendanceSessions.filter(
    (sess) =>
      matchesStudentScope(studentProfile, 'STUDENT', sess) &&
      (!restrictToDoctor || matchesDoctorScope(doctorProfile, sess)) &&
      (!filterCourseId || sess.courseId === filterCourseId)
  );

  const completedSet = new Set(
    Array.isArray(studentProfile.completedAssignmentIds) ? studentProfile.completedAssignmentIds : []
  );
  const watchedSet = new Set(
    Array.isArray(studentProfile.watchedLectureIds) ? studentProfile.watchedLectureIds : []
  );

  const scopedAssignmentIds = new Set(scopedAssignments.map((a) => a.id));
  const studentSubmissions = allSubmissions.filter(
    (s) => s.userId === studentProfile.userId && scopedAssignmentIds.has(s.assignmentId)
  );
  const submittedAssignmentIds = new Set(studentSubmissions.map((s) => s.assignmentId));

  const scopedQuizIds = new Set(scopedQuizzes.map((q) => q.id));
  const studentAttempts = allAttempts.filter(
    (a) =>
      a.userId === studentProfile.userId &&
      a.status !== 'CANCELLED_VIOLATION' &&
      scopedQuizIds.has(a.quizId)
  );
  const attemptedQuizIds = new Set(studentAttempts.map((a) => a.quizId));

  const scopedLectureIds = new Set(scopedLectures.map((l) => l.id));
  const studentAttendances = allLectureAttendances.filter(
    (att) => att.userId === studentProfile.userId && scopedLectureIds.has(att.lectureId)
  );
  const attendedLectureIds = new Set(studentAttendances.map((att) => att.lectureId));

  const scopedSessionIds = new Set(scopedAttendanceSessions.map((s) => s.id));
  const studentQrRecords = allAttendanceRecords.filter(
    (rec) => rec.userId === studentProfile.userId && scopedSessionIds.has(rec.sessionId)
  );
  const attendedQrSessionIds = new Set(studentQrRecords.map((rec) => rec.sessionId));
  const attendedQrSessions = scopedAttendanceSessions.filter((s) => attendedQrSessionIds.has(s.id)).length;
  const totalQrSessions = scopedAttendanceSessions.length;
  const qrAttendancePct =
    totalQrSessions > 0 ? Math.max(0, Math.min(100, Math.round((attendedQrSessions / totalQrSessions) * 100))) : 0;

  const followedLectures = scopedCourses.filter((c) => watchedSet.has(c.id)).length;
  const attendedLiveLectures = scopedLectures.filter((l) => attendedLectureIds.has(l.id)).length;
  const completedAssignments = scopedAssignments.filter(
    (a) => completedSet.has(a.id) || submittedAssignmentIds.has(a.id)
  ).length;
  const solvedQuizzes = scopedQuizzes.filter((q) => attemptedQuizIds.has(q.id)).length;

  const overdueAssignments = scopedAssignments.filter(
    (a) =>
      !completedSet.has(a.id) &&
      !submittedAssignmentIds.has(a.id) &&
      Number(a.dueAtMillis) > 0 &&
      Number(a.dueAtMillis) < nowMs
  ).length;

  const totalUnits =
    scopedCourses.length + scopedAssignments.length + scopedQuizzes.length + scopedLectures.length;
  const doneUnits =
    followedLectures + completedAssignments + solvedQuizzes + attendedLiveLectures;
  const basePct = totalUnits > 0 ? (doneUnits / totalUnits) * 100 : 0;
  const safeWeight = Math.max(0, Math.min(60, Number(progressAttendanceWeight ?? 25)));
  const overallPct =
    showAttendanceInProgress && totalQrSessions > 0 && safeWeight > 0
      ? totalUnits > 0
        ? Math.max(
            0,
            Math.min(100, Math.round(((1 - safeWeight / 100) * basePct) + ((safeWeight / 100) * qrAttendancePct)))
          )
        : qrAttendancePct
      : Math.max(0, Math.min(100, Math.round(basePct)));

  const gradedScores = studentAttempts.filter((a) => a.graded).map((a) => Number(a.score) || 0);
  const avgQuizScore =
    gradedScores.length > 0
      ? Math.round(gradedScores.reduce((acc, s) => acc + s, 0) / gradedScores.length)
      : null;

  const gradedSubPcts = studentSubmissions
    .filter((s) => s.status === 'GRADED' && typeof s.score === 'number')
    .map((s) => {
      const maxPts = Math.max(1, Number(s.maxPoints) || 100);
      return Math.max(0, Math.min(100, Math.round((Number(s.score) * 100) / maxPts)));
    });
  const avgAssignmentPct =
    gradedSubPcts.length > 0
      ? Math.round(gradedSubPcts.reduce((acc, p) => acc + p, 0) / gradedSubPcts.length)
      : null;

  const isAtRisk =
    overdueAssignments > 0 ||
    ((totalUnits > 0 || (showAttendanceInProgress && totalQrSessions > 0)) && overallPct < 50);

  return {
    overallPct,
    solvedQuizzes,
    totalQuizzes: scopedQuizzes.length,
    completedAssignments,
    totalAssignments: scopedAssignments.length,
    followedLectures,
    totalLectures: scopedCourses.length,
    attendedLiveLectures,
    totalLiveLectures: scopedLectures.length,
    attendedQrSessions,
    totalQrSessions,
    qrAttendancePct,
    overdueAssignments,
    avgQuizScore,
    avgAssignmentPct,
    isAtRisk,
    scopedCourses,
    scopedAssignments,
    scopedQuizzes,
    scopedLectures,
    scopedAttendanceSessions,
    studentAttempts,
    studentSubmissions,
    studentAttendances,
    studentQrRecords
  };
}

export function matchesDoctorStudent(doctorProfile, studentProfile, allCourses = []) {
  if (!doctorProfile || !hasDoctorScope(doctorProfile) || !studentProfile) return false;

  const docYears = Array.isArray(doctorProfile.assignedYears) ? doctorProfile.assignedYears : [];
  const docDepts = Array.isArray(doctorProfile.assignedDepartmentIds) ? doctorProfile.assignedDepartmentIds : [];
  const docCourses = Array.isArray(doctorProfile.assignedCourseIds) ? doctorProfile.assignedCourseIds : [];

  const yearMatch =
    Boolean(studentProfile.academicYear) &&
    docYears.some((y) => y.trim().toLowerCase() === String(studentProfile.academicYear).trim().toLowerCase());

  const deptMatch =
    Boolean(studentProfile.departmentId) && docDepts.includes(studentProfile.departmentId);

  const courseMatch =
    docCourses.length > 0 &&
    allCourses.some(
      (c) => docCourses.includes(c.id) && matchesStudentScope(studentProfile, 'STUDENT', c)
    );

  return yearMatch || deptMatch || courseMatch;
}
