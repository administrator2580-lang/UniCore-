import { hasDoctorScope, matchesStudentScope } from './firestoreService';

export function computeStudentProgress({
  studentProfile,
  allCourses = [],
  allAssignments = [],
  allQuizzes = [],
  allAttempts = [],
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
      overdueAssignments: 0,
      avgQuizScore: null,
      isAtRisk: false,
      scopedCourses: [],
      scopedAssignments: [],
      scopedQuizzes: [],
      studentAttempts: []
    };
  }

  const scopedCourses = allCourses.filter(
    (c) =>
      matchesStudentScope(studentProfile, 'STUDENT', c) &&
      (!filterCourseId || c.id === filterCourseId)
  );

  const scopedAssignments = allAssignments.filter((a) => {
    const personalOrCourse = a.ownerUid === 'ALL' || a.ownerUid === studentProfile.userId;
    return (
      personalOrCourse &&
      matchesStudentScope(studentProfile, 'STUDENT', a) &&
      (!filterCourseId || a.courseId === filterCourseId)
    );
  });

  const scopedQuizzes = allQuizzes.filter(
    (q) =>
      matchesStudentScope(studentProfile, 'STUDENT', q) &&
      (!filterCourseId || q.courseId === filterCourseId)
  );

  const completedSet = new Set(
    Array.isArray(studentProfile.completedAssignmentIds) ? studentProfile.completedAssignmentIds : []
  );
  const watchedSet = new Set(
    Array.isArray(studentProfile.watchedLectureIds) ? studentProfile.watchedLectureIds : []
  );
  const scopedQuizIds = new Set(scopedQuizzes.map((q) => q.id));

  const studentAttempts = allAttempts.filter(
    (a) =>
      a.userId === studentProfile.userId &&
      a.status !== 'CANCELLED_VIOLATION' &&
      (!filterCourseId || scopedQuizIds.has(a.quizId))
  );
  const attemptedQuizIds = new Set(studentAttempts.map((a) => a.quizId));

  const followedLectures = scopedCourses.filter((c) => watchedSet.has(c.id)).length;
  const completedAssignments = scopedAssignments.filter((a) => completedSet.has(a.id)).length;
  const solvedQuizzes = scopedQuizzes.filter((q) => attemptedQuizIds.has(q.id)).length;

  const overdueAssignments = scopedAssignments.filter(
    (a) => !completedSet.has(a.id) && Number(a.dueAtMillis) > 0 && Number(a.dueAtMillis) < nowMs
  ).length;

  const totalUnits = scopedCourses.length + scopedAssignments.length + scopedQuizzes.length;
  const doneUnits = followedLectures + completedAssignments + solvedQuizzes;
  const overallPct =
    totalUnits > 0 ? Math.max(0, Math.min(100, Math.round((doneUnits / totalUnits) * 100))) : 0;

  const gradedScores = studentAttempts.filter((a) => a.graded).map((a) => Number(a.score) || 0);
  const avgQuizScore =
    gradedScores.length > 0
      ? Math.round(gradedScores.reduce((acc, s) => acc + s, 0) / gradedScores.length)
      : null;

  const isAtRisk = overdueAssignments > 0 || (totalUnits > 0 && overallPct < 50);

  return {
    overallPct,
    solvedQuizzes,
    totalQuizzes: scopedQuizzes.length,
    completedAssignments,
    totalAssignments: scopedAssignments.length,
    followedLectures,
    totalLectures: scopedCourses.length,
    overdueAssignments,
    avgQuizScore,
    isAtRisk,
    scopedCourses,
    scopedAssignments,
    scopedQuizzes,
    studentAttempts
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
