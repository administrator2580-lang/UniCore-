package com.example.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.preferences.AppLanguage

@Immutable
interface UniCoreStrings {
    val language: AppLanguage
    val languageName: String
    val switchLanguageShort: String
    val appName: String
    val appSubtitle: String
    val continueWithGoogle: String
    val roleStudent: String
    val roleAdmin: String
    val roleSuperAdmin: String
    val navCourses: String
    val navQuizzes: String
    val navTutor: String
    val navFiles: String
    val navAccount: String
    val themeSystem: String
    val themeDark: String
    val themeLight: String
    val languageLabel: String
    val themeLabel: String
    val appearanceCardTitle: String
    val searchCoursesHint: String
    val allTypes: String
    val publishCourse: String
    val noCoursesTitle: String
    val noCoursesStudentSub: String
    val noCoursesAdminSub: String
    val openResource: String
    val deleteLabel: String
    val byInstructor: String
    val courseTitleLabel: String
    val courseDescLabel: String
    val courseLinkLabel: String
    val publishAction: String
    val cancelAction: String
    val quizzesTitle: String
    val quizzesSubtitle: String
    val createQuizAction: String
    val noQuizzesTitle: String
    val noQuizzesStudentSub: String
    val noQuizzesAdminSub: String
    val takeQuizAction: String
    val submittedLocked: String
    val mySubmissionsTitle: String
    val adminGradingTitle: String
    val noAttemptsYet: String
    val autoGradeAction: String
    val verifiedScoreLabel: String
    val minutesShort: String
    val submitQuizAction: String
    val questionWord: String
    val ofWord: String
    val nextQuestion: String
    val prevQuestion: String
    val selectCourseLabel: String
    val durationLabel: String
    val addQuestionAction: String
    val saveQuizAction: String
    val tutorBannerTitle: String
    val tutorBannerSubtitle: String
    val dailyAiQuota: String
    val askPromptLabel: String
    val askPromptPlaceholder: String
    val askTutorButton: String
    val tutorIdleTitle: String
    val tutorIdleSub: String
    val tutorConnecting: String
    val copyAnswer: String
    val clearLabel: String
    val quickPrompt1: String
    val quickPrompt2: String
    val quickPrompt3: String
    val filesVaultTitle: String
    val filesVaultSub: String
    val verifyPdf: String
    val verifyImage: String
    val noFilesTitle: String
    val noFilesSub: String
    val notificationsTitle: String
    val markAllRead: String
    val noNotificationsTitle: String
    val noNotificationsSub: String
    val sendNotificationTitle: String
    val notificationTitleLabel: String
    val notificationBodyLabel: String
    val sendToAllLabel: String
    val sendAction: String
    val enableSystemNotifications: String
    val notificationsEnabledLabel: String
    val signOutAction: String
    val dailyWritesLabel: String
    val accountsSectionTitle: String
    val accountsSectionSub: String
    val addAccountAction: String
    val inviteEmailLabel: String
    val inviteNameLabel: String
    val selectRoleLabel: String
    val registeredUsersTitle: String
    val searchUsersHint: String
    val promoteToAdmin: String
    val demoteToStudent: String
    val pendingInvitesTitle: String
    val pendingStatus: String
    val claimedStatus: String
    val revokeInvite: String
    val governanceTitle: String
    val enableAiTutorSwitch: String
    val emergencyZeroCostLock: String
    val aiCapPerDay: String
    val writesCapPerDay: String
    val savePolicyButton: String
    val auditLogsTitle: String
    val auditLogsSubtitle: String
    val loadingText: String
    val attachPdfButton: String
    val attachImageButton: String
    val uploadFileHint: String
    val downloadAndOpenFile: String
    val downloadingLabel: String
    val optionalLinkAndNotes: String
    val driveSyncTitle: String
    val driveSyncSubtitle: String
    val linkDriveFolder: String
    val driveFolderTitleLabel: String
    val driveFolderUrlLabel: String
    val driveSharingNote: String
    val refreshDrive: String
    val noDriveFilesYet: String
    val accountStatusActive: String
    val accountStatusDisabled: String
    val disableAccountAction: String
    val enableAccountAction: String
    val accountSuspendedTitle: String
    val accountSuspendedBody: String
    val stopAiAction: String
    val supportSectionTitle: String
    val contactAdminAction: String
    val contactSuperAdminAction: String
    val studentInquiriesTitle: String
    val adminToSuperInboxTitle: String
    val mySentMessagesTitle: String
    val supportSubjectLabel: String
    val supportBodyLabel: String
    val replyAction: String
    val replyHint: String
    val statusOpen: String
    val statusReplied: String
    val noSupportMessages: String
    val departmentsTitle: String
    val allDepartments: String
    val allYears: String
    val addDepartmentAction: String
    val editDepartmentAction: String
    val departmentNameLabel: String
    val studyYearsLabel: String
    val studyYearsHint: String
    val selectDepartmentLabel: String
    val selectYearLabel: String
    val unassignedDept: String
    val quickRenewablePreset: String
    val editCourseAction: String
    val navChat: String
    val chatTitle: String
    val chatSubtitle: String
    val chatGeneralRoom: String
    val chatPlaceholder: String
    val noChatMessages: String
    val banUserAction: String
    val unbanUserAction: String
    val timedBanTitle: String
    val banReasonLabel: String
    val bannedUntilTitle: String
    val bannedUntilBody: String
    val quizStartLabel: String
    val quizEndLabel: String
    val quizScheduleAnytime: String
    val quizNotStartedYet: String
    val quizEndedLocked: String
    val quizAttachImageAction: String
    val addOptionAction: String
    val quizAntiCheatWarning: String
    val quizCancelledViolationTitle: String
    val quizCancelledViolationBadge: String
    val resetCancelledAttemptAction: String
    val optionWord: String
    val inAppPreviewTitle: String
    val openExternallyAction: String
    val aiSourceAuto: String
    val aiSourceNone: String
    val aiSourcesPickerTitle: String
    val aiSourcesUsedPrefix: String
    val manageStorageVault: String
    val storageVaultSubtitle: String
    val addStorageSource: String
    val editStorageSource: String
    val noStorageSourcesYet: String
    val saveOfflineAction: String
    val offlineReadyBadge: String
    val openOfflineAction: String
    val removeOfflineAction: String
    val saveAllOfflineAction: String
    val offlineOnlyFilter: String
    // UniCore 17-point upgrade strings
    val navDue: String
    val navCampus: String
    val favoritesFilter: String
    val mySectionFilter: String
    val sectionLabel: String
    val videoUrlLabel: String
    val videoTitleLabel: String
    val watchVideoAction: String
    val placementTitle: String
    val placementSubtitle: String
    val placementDepartmentHint: String
    val placementYearHint: String
    val placementSectionHint: String
    val savePlacementAction: String
    val editPlacementAction: String
    val myAcademicInfoLabel: String
    val assignmentsTitle: String
    val assignmentsSubtitle: String
    val addAssignmentAction: String
    val allAssignmentsFilter: String
    val pendingAssignmentsFilter: String
    val doneAssignmentsFilter: String
    val gradedAssignmentsFilter: String
    val dueInPrefix: String
    val overdueBadge: String
    val completedBadge: String
    val dueSoonBadge: String
    val markDoneAction: String
    val markPendingAction: String
    val noAssignmentsTitle: String
    val noAssignmentsSub: String
    val dueHoursFromNowLabel: String
    val campusScheduleTab: String
    val campusLecturesTab: String
    val campusInstructionsTab: String
    val campusTutorialTab: String
    val campusFunTab: String
    val scheduleTitle: String
    val addScheduleAction: String
    val scheduleTypeLecture: String
    val scheduleTypeSection: String
    val scheduleTypeAssignment: String
    val scheduleTypeExam: String
    val startTimeLabel: String
    val endTimeLabel: String
    val locationHallLabel: String
    val noScheduleTitle: String
    val noScheduleSub: String
    val liveLecturesTitle: String
    val createLectureAction: String
    val joinLectureAction: String
    val leaveClassAction: String
    val startLiveAction: String
    val endLiveAction: String
    val startLiveImmediatelyLabel: String
    val lectureCourseNameLabel: String
    val cameraMicPermissionRequired: String
    val liveNowBadge: String
    val upcomingBadge: String
    val endedBadge: String
    val noLecturesTitle: String
    val noLecturesSub: String
    val instructionsTitle: String
    val addInstructionAction: String
    val priorityNormal: String
    val priorityImportant: String
    val priorityPinned: String
    val noInstructionsTitle: String
    val noInstructionsSub: String
    val tutorialTitle: String
    val tutorialSubtitle: String
    val watchTutorialButton: String
    val tutorialNotSetYet: String
    val editTutorialVideoUrl: String
    val editTutorialVideoTitle: String
    val forFunTitle: String
    val forFunSubtitle: String
    val pomodoroTitle: String
    val pomodoroStart: String
    val pomodoroPause: String
    val pomodoroReset: String
    val triviaTitle: String
    val triviaNextQuestion: String
    val triviaScoreLabel: String
    val sectionMessagesTab: String
    val departmentRoomsTab: String
    val sectionMessagesTitle: String
    val sectionChatLabel: String
    val sectionChatLockedHint: String
    val publishStudentSettingsButton: String
    val sectionAnnouncementType: String
    val sectionPinnedBadge: String
    val noSectionMessages: String
    val soundNotificationsLabel: String
    val testSoundAction: String
    val lectureRemindersLabel: String
    val lectureRemindersSubtitle: String
    val liveAlertsLabel: String
    val liveAlertsSubtitle: String
    val urgentAlertToggleLabel: String
    val urgentAlertBadge: String
    val urgentReasonLabel: String
    val urgentReasonTimeChange: String
    val urgentReasonRoomChange: String
    val urgentReasonCancelled: String
    val urgentReasonLiveStarted: String
    val urgentReasonCustom: String
    val sendUrgentAlertAction: String
    val promoteToSuperAdmin: String
    val demoteToAdmin: String
    val deleteAccountAction: String
    val deleteAccountConfirmTitle: String
    val deleteAccountConfirmBody: String
    val aiCoursesFoldersTitle: String
    val aiFilesInCourseTitle: String
    val aiBackToCourses: String
    val quizMonthArchiveTitle: String
    val reviewAnswersAction: String
    val correctAnswerLabel: String
    val studentAnswerLabel: String
    val submitAssignmentAction: String
    val resubmitAssignmentAction: String
    val viewSubmissionsAction: String
    val maxPointsLabel: String
    val attachFileOptional: String
    val answerTextLabel: String
    val scoreLabel: String
    val feedbackLabel: String
    val saveGradeAction: String
    val gradedStatusLabel: String
    val submittedStatusLabel: String
    val pomodoroFocusMinutesLabel: String
    val pomodoroBreakMinutesLabel: String
    val pomodoroFocusPhase: String
    val pomodoroBreakPhase: String
    val footerPoweredByLabel: String
    val footerDirectedByLabel: String
    val scheduleAssignmentsSection: String
    val targetAudienceLabel: String
    val allYearsOption: String
    val allSectionsOption: String
    val navHome: String
    val navChallenges: String
    val navProfile: String
    val progressCardTitle: String
    val completedQuizzesLabel: String
    val assignmentsLabel: String
    val lectureScheduleTitle: String
    val challengeModeTitle: String
    val livePillLabel: String
    val viewAllLabel: String
    val roleSuperAdminOnlyNote: String
    val lecturesStatLabel: String
    val welcomeGreetingPrefix: String
    val menuSettingsLabel: String
    val footerDevelopedByLabel: String
    val creditsTypewriterLabel: String
    val creditsPlacementsLabel: String
    val placementAllLabel: String
    val placementLoginLabel: String
    val placementHomeLabel: String
    val placementCoursesLabel: String
    val placementChallengesLabel: String
    val placementProfileLabel: String
    val placementNoneLabel: String
    val retryRoomAction: String
    val restartRoomAction: String
    val jitsiWaitingStudentNote: String
    val jitsiWaitingHostNote: String
    // Comprehensive 6-part upgrade strings
    val studentCodeLabel: String
    val fullNameConfirmLabel: String
    val studentCodeRosterHelp: String
    val rosterManagementTitle: String
    val importRosterAction: String
    val addRosterEntryAction: String
    val unlinkRosterClaimAction: String
    val downloadRosterTemplateAction: String
    val rosterClaimedByLabel: String
    val rosterUnclaimedLabel: String
    val editStudentPlacementAction: String
    val importScheduleAction: String
    val syncScheduleAction: String
    val downloadScheduleTemplateAction: String
    val scheduleImportUrlLabel: String
    val startAttendanceQrAction: String
    val scanAttendanceQrAction: String
    val attendanceSessionTitle: String
    val attendanceQrCodeDesc: String
    val qrAutoRotateNote: String
    val refreshQrAction: String
    val attendeesCountLabel: String
    val manualCheckInAction: String
    val statusPresent: String
    val statusLate: String
    val statusExcused: String
    val noAttendeesYet: String
    val endAndExportAttendanceAction: String
    val exportAttendanceReportAction: String
    val scanQrInstructions: String
    val cameraPermissionDeniedNote: String
    val cameraPermissionPromptNote: String
    val grantCameraPermissionAction: String
    val qrPasteFallbackHint: String
    val confirmAction: String
    val attendanceRateLabel: String
    val showAttendanceInProgressLabel: String
    val progressAttendanceWeightLabel: String
    val qrAttendanceHistoryTitle: String
    val noAttendanceSessionsYet: String

    val scanQrAttendanceAction: String get() = scanAttendanceQrAction
    val startQrAttendanceAction: String get() = startAttendanceQrAction
    val attendanceStatLabel: String get() = attendanceRateLabel
    val attendancePresent: String get() = statusPresent
    val attendanceLate: String get() = statusLate
    val attendanceExcused: String get() = statusExcused
    val scheduleUrlLabel: String get() = scheduleImportUrlLabel
    val downloadExcelTemplateAction: String get() = downloadScheduleTemplateAction
    val uploadExcelCsvAction: String
        get() = if (language == AppLanguage.ARABIC) "استيراد ملف Excel / CSV" else "Upload Excel / CSV"
    val studentCodePlaceholder: String get() = "20250123"
    val verifyRosterAction: String
        get() = if (language == AppLanguage.ARABIC) "مطابقة" else "Verify"
    val attendanceActiveBadge: String
        get() = if (language == AppLanguage.ARABIC) "مفتوح الآن" else "Active"
    val attendanceEndedBadge: String
        get() = if (language == AppLanguage.ARABIC) "منتهي" else "Ended"
    val scheduleImportHint: String
        get() = if (language == AppLanguage.ARABIC) {
            "ارفع ملف Excel (.xlsx) أو CSV، أو الصق رابط Google Sheet بعد ضبط مشاركته: «أي شخص لديه الرابط — عارض (Viewer)» أو نشره كـ CSV."
        } else {
            "Upload an Excel (.xlsx) or CSV file, or paste a Google Sheet link shared as 'Anyone with the link — Viewer' (or Published CSV)."
        }

    val studentGuidelinesCardTitle: String
        get() = if (language == AppLanguage.ARABIC) {
            "تعليمات هامة لطلاب UniCore"
        } else {
            "Important UniCore Student Guidelines"
        }

    val studentGuidelinesBody: String
        get() = if (language == AppLanguage.ARABIC) {
            """📌 تعليمات هامة لطلاب UniCore لضمان انتظام الدراسة واستخدام التطبيق بشكل صحيح:

1️⃣ التسجيل وتحديد القسم والسكشن:
- يُرجى التأكد من إدخال كود الطالب الصحيح والاسم الكامل المطابق لكشوف الكلية عند التسجيل.
- التزم باختيار القسم والفرقة والسكشن الفعلي المسجل به؛ حيث لن تتمكن من دخول محاضرات أو سكاشن أو تسجيل حضور في سكشن غير سكشنك.
- في حال وجود خطأ في بياناتك أو رغبتك في تعديل السكشن، تواصل مع (الادمن) لمراجعة البيانات وتحديثها.

2️⃣ الحضور والغياب الذكي (QR Code):
- يتم تسجيل الحضور إلكترونياً داخل المحاضرة أو السكشن عبر مسح رمز الـ QR من شاشة الدكتور/المعيد.
- الرمز متغير تلقائياً كل 15 ثانية ويُستخدم لمرة واحدة فقط لكل طالب؛ لذا لا جدوى من تصوير الشاشة أو مشاركة الكود خارج القاعة.
- تأكد من تفعيل الكاميرا واتصال الإنترنت قبل بدء أخذ الحضور، وتابع نسبة حضورك وتقدمك الدراسي باستمرار من "لوحة معلومات التقدم" في الصفحة الرئيسية.

3️⃣ الجداول والمقررات والبث المباشر:
- تابع "جدول المحاضرات والسكاشن" يومياً لمعرفة مواعيد المحاضرات والسكاشن والقاعات أو روابط البث المباشر.
- عند دخول البث المباشر، التزم بالهدوء وكتم الميكروفون (Mute) إلا عند الإذن بالمشاركة، والدخول باسمك الحقيقي.
- جميع ملفات المقررات متاحة للتحميل والمراجعة في أي وقت، ويمكنك استخدام المساعد الذكي للبحث السريع داخل موادك.

4️⃣ التحديات والالتزام العام:
- احرص على حل تحديات الكويزات المتجددة كل 12 ساعة لرفع مستواك وتقييمك في المواد.
- يُمنع مشاركة حسابك الشخصي مع أي طالب آخر؛ فكل حساب مرتبط بكود طالب وجهاز محدد.

مع تمنياتنا لكم بالتوفيق والنجاح الدائم 🎓✨"""
        } else {
            """📌 Important UniCore Student Guidelines:

1️⃣ Registration, Department & Section:
- Ensure you enter your accurate Student Code and Full Name matching your faculty sheet.
- Select your true department, academic year, and section; you cannot join lectures, sections, or QR attendance outside your registered section.
- If there is an error in your details or you need a section update, contact your Admin.

2️⃣ Smart QR Attendance:
- Attendance is recorded in-class by scanning the live QR code displayed by your instructor.
- The code rotates automatically every 15 seconds and is single-use per student and device.
- Keep your camera and internet active before check-in, and monitor your attendance percentage from the Home Progress Dashboard.

3️⃣ Schedules, Courses & Live Rooms:
- Check your Lecture & Section Schedule daily for rooms, timings, and live lecture sessions.
- Keep your microphone muted during live sessions unless permitted to speak, and join with your real name.
- All course materials are available for download anytime, and you can search them quickly via AI Tutor.

4️⃣ Challenges & Account Integrity:
- Solve the refreshing 12-hour challenge rounds to boost your mastery and standing.
- Never share your personal account; each account is locked to one student code and device.

Wishing you continued success 🎓✨"""
        }

    val understandAndContinuePlacement: String
        get() = if (language == AppLanguage.ARABIC) {
            "فهمت والمتابعة لتسجيل الكود والسكشن"
        } else {
            "I Understand & Continue to Registration"
        }

    val deleteSessionAction: String
        get() = if (language == AppLanguage.ARABIC) "حذف الجلسة" else "Delete Session"

    val deleteSessionConfirmTitle: String
        get() = if (language == AppLanguage.ARABIC) "تأكيد حذف جلسة الحضور" else "Delete Attendance Session?"

    val deleteSessionConfirmBody: String
        get() = if (language == AppLanguage.ARABIC) {
            "سيتم حذف جلسة الحضور وجميع سجلات حضور الطلاب المرتبطة بها نهائياً. هل تريد المتابعة؟"
        } else {
            "This will permanently delete the attendance session and all recorded student check-ins. Continue?"
        }

    val sessionDeletedToast: String
        get() = if (language == AppLanguage.ARABIC) "تم حذف جلسة الحضور وسجلاتها بنجاح." else "Attendance session and records deleted."

    val sectionsManagementTitle: String
        get() = if (language == AppLanguage.ARABIC) "إدارة السكاشن المعتمدة" else "Managed Academic Sections"

    val sectionsManagementSub: String
        get() = if (language == AppLanguage.ARABIC) {
            "إضافة وتعديل وحذف السكاشن الرسمية وربطها بالأقسام والفرق لعزل الغرف والحضور."
        } else {
            "Create, edit, or delete official sections tied to departments and years for strict isolation."
        }

    val addSectionAction: String
        get() = if (language == AppLanguage.ARABIC) "إضافة سكشن" else "Add Section"

    val sectionNameInputLabel: String
        get() = if (language == AppLanguage.ARABIC) "اسم السكشن (مثال: سكشن 1)" else "Section Name (e.g. Section 1)"

    val sectionOrderLabel: String
        get() = if (language == AppLanguage.ARABIC) "الترتيب" else "Order"

    val saveSectionAction: String
        get() = if (language == AppLanguage.ARABIC) "حفظ السكشن" else "Save Section"

    val noSectionsDefinedYet: String
        get() = if (language == AppLanguage.ARABIC) "لم تتم إضافة سكاشن مخصصة بعد." else "No custom sections added yet."

    val sectionMismatchLectureError: String
        get() = if (language == AppLanguage.ARABIC) {
            "غير مسموح: هذه المحاضرة أو الجلسة مخصصة لسكشن آخر غير سكشنك المعتمد."
        } else {
            "Access denied: this lecture or session is restricted to a different section."
        }

    val jitsiPrimaryDomainLabel: String
        get() = if (language == AppLanguage.ARABIC) "نطاق سيرفر البث الرئيسي (Jitsi)" else "Primary Jitsi Server Domain"

    val jitsiFallbackDomainLabel: String
        get() = if (language == AppLanguage.ARABIC) "نطاق سيرفر البث الاحتياطي" else "Fallback Jitsi Server Domain"

    val switchBackupServerAction: String
        get() = if (language == AppLanguage.ARABIC) "تبديل للسيرفر الاحتياطي" else "Switch Backup Server"

    val leaderboardTabTitle: String
        get() = if (language == AppLanguage.ARABIC) "الترتيب" else "Leaderboard"

    val leaderboardHeaderTitle: String
        get() = if (language == AppLanguage.ARABIC) "لوحة الترتيب والمنافسة" else "XP & Streak Leaderboard"

    val leaderboardSectionScope: String
        get() = if (language == AppLanguage.ARABIC) "السكشن" else "My Section"

    val leaderboardYearScope: String
        get() = if (language == AppLanguage.ARABIC) "الفرقة بالكامل" else "Full Year"

    val leaderboardAllScope: String
        get() = if (language == AppLanguage.ARABIC) "الكل" else "All"

    val myRankTitle: String
        get() = if (language == AppLanguage.ARABIC) "ترتيبي الحالي" else "My Current Rank"

    val leaderboardEmpty: String
        get() = if (language == AppLanguage.ARABIC) {
            "لا توجد نقاط مسجلة في هذا النطاق بعد. ابدأ حل التحديات لتتصدر القائمة!"
        } else {
            "No XP scores recorded in this scope yet. Solve challenges to climb the ranks!"
        }

    val showMoreRankings: String
        get() = if (language == AppLanguage.ARABIC) "عرض باقي الترتيب" else "Show Full Rankings"

    val showLessRankings: String
        get() = if (language == AppLanguage.ARABIC) "تصغير القائمة" else "Show Top 5"

    val questionExplanationLabel: String
        get() = if (language == AppLanguage.ARABIC) "توضيح الإجابة" else "Answer Explanation"

    val questionBankTitle: String
        get() = if (language == AppLanguage.ARABIC) "بنك أسئلة المنهج" else "Curriculum Question Bank"

    val manageQuestionBankAction: String
        get() = if (language == AppLanguage.ARABIC) "بنك الأسئلة" else "Question Bank"

    val addManualQuestionTab: String
        get() = if (language == AppLanguage.ARABIC) "إضافة يدوية" else "Manual Add"

    val generateAiQuestionsTab: String
        get() = if (language == AppLanguage.ARABIC) "توليد بالذكاء الاصطناعي" else "AI Generate"

    val generateFromCourseBtn: String
        get() = if (language == AppLanguage.ARABIC) "توليد أسئلة من ملفات ومحتوى المادة" else "Generate MCQs from Course Files"

    val saveQuestionAction: String
        get() = if (language == AppLanguage.ARABIC) "حفظ السؤال" else "Save Question"

    val saveGeneratedQuestionsAction: String
        get() = if (language == AppLanguage.ARABIC) "حفظ جميع الأسئلة المولدة" else "Save Generated Questions"

    val questionPromptInputLabel: String
        get() = if (language == AppLanguage.ARABIC) "نص السؤال" else "Question Text"

    val explanationInputLabel: String
        get() = if (language == AppLanguage.ARABIC) "توضيح الإجابة الصحيحة" else "Short Explanation"

    val noCurriculumQuestionsBankYet: String
        get() = if (language == AppLanguage.ARABIC) {
            "لا توجد أسئلة مضافة بعد لهذه المواد. أضف سؤالاً يدوياً أو ولّد أسئلة من ملفات المادة."
        } else {
            "No questions in the curriculum bank yet. Add manually or generate from course files."
        }

    val viewLeaderboardAction: String
        get() = if (language == AppLanguage.ARABIC) "عرض الترتيب" else "View Leaderboard"


    val forceRefreshAction: String
        get() = if (language == AppLanguage.ARABIC) "تحديث فوري" else "Force Refresh"

    val forceRefreshSuccessToast: String
        get() = if (language == AppLanguage.ARABIC) {
            "تم تحديث البيانات ومسح الكاش القديم من السيرفر."
        } else {
            "Data refreshed from server and stale caches cleared."
        }

    val openDiagnosticsAction: String
        get() = if (language == AppLanguage.ARABIC) "فحص الجاهزية ووضع الاختبار (Test Mode)" else "Diagnostics & Test Mode"
    val diagnosticsTitle: String
        get() = if (language == AppLanguage.ARABIC) "فحص جاهزية التطبيق (1,000 مستخدم)" else "App Readiness & Diagnostics (1,000 Users)"
    val diagnosticsSubtitle: String
        get() = if (language == AppLanguage.ARABIC) {
            "فحص مجاني 100% لصلاحيات الأمان، عداد قراءات الجلسة، وسيرفرات البث المجانية والـ QR."
        } else {
            "100% free probes for Firestore security rules, session quota reads, free Jitsi hosts & QR clock."
        }
    val securityCheckTab: String
        get() = if (language == AppLanguage.ARABIC) "فحص الأمان" else "Security Check"
    val quotaMonitorTab: String
        get() = if (language == AppLanguage.ARABIC) "عداد الجلسة" else "Session Counter"
    val jitsiQrTab: String
        get() = if (language == AppLanguage.ARABIC) "البث والـ QR" else "Jitsi & QR"
    val runSecurityCheckBtn: String
        get() = if (language == AppLanguage.ARABIC) "تشغيل فحص الصلاحيات والأمان" else "Run Security & Isolation Check"
    val runJitsiQrProbeBtn: String
        get() = if (language == AppLanguage.ARABIC) "فحص سيرفرات Jitsi والـ QR" else "Probe Jitsi Hosts & QR Clock"
    val securitySecuredBadge: String
        get() = if (language == AppLanguage.ARABIC) "مؤمّن" else "Secured"
    val securityVulnBadge: String
        get() = if (language == AppLanguage.ARABIC) "ثغرة مكتشفة" else "Vulnerability Detected"
    val testModeHudToggle: String
        get() = if (language == AppLanguage.ARABIC) "إظهار شريط عداد القراءات العائم (Test Mode)" else "Show Floating Session Counter (Test Mode)"
    val resetCountersAction: String
        get() = if (language == AppLanguage.ARABIC) "تصفير العداد" else "Reset Counters"
    val applyBestServerAction: String
        get() = if (language == AppLanguage.ARABIC) "اعتماد الأفضل للبث" else "Apply Best Server"
    val nextServerAction: String
        get() = if (language == AppLanguage.ARABIC) "السيرفر التالي" else "Next Server"
    val autoFailoverNotice: String
        get() = if (language == AppLanguage.ARABIC) "تأخر السيرفر الحالي، تم التحويل تلقائياً إلى:" else "Current server stalled — auto-switched to:"
    val jitsiHostOpenBadge: String
        get() = if (language == AppLanguage.ARABIC) "يعمل ومفتوح" else "Open & Ready"
    val jitsiHostModeratorBadge: String
        get() = if (language == AppLanguage.ARABIC) "يطلب مشرف (Moderator)" else "Moderator Login"
    val jitsiHostDownBadge: String
        get() = if (language == AppLanguage.ARABIC) "متوقف / بطيء" else "Down / Timeout"

    val weeklyTimetableTitle: String
        get() = if (language == AppLanguage.ARABIC) "جدول المحاضرات والسكاشن الأسبوعي" else "Weekly Lectures & Sections"
    val refreshTimetableAction: String
        get() = if (language == AppLanguage.ARABIC) "تحديث" else "Refresh"
    val cacheTtl60Badge: String
        get() = if (language == AppLanguage.ARABIC) "كاش محلي 60د" else "60m Cache"
    val liveServerBadge: String
        get() = if (language == AppLanguage.ARABIC) "محدّث الآن" else "Server Fresh"
    val bundledPresetBadge: String
        get() = if (language == AppLanguage.ARABIC) "الجدول الرسمي 2026-2027" else "Official 2026–2027"
    val quickTimetableImportAction: String
        get() = if (language == AppLanguage.ARABIC) "استيراد / تحديث JSON أو CSV" else "Quick Import JSON / CSV"
    val publishOfficial2026Btn: String
        get() = if (language == AppLanguage.ARABIC) "نشر جدول طاقة متجددة (الفرقة الأولى 2026-2027)" else "Publish Renewable Energy Y1 (2026–2027)"
    val allDaysFilter: String
        get() = if (language == AppLanguage.ARABIC) "كل الأيام" else "All Days"
    val mySectionAndGeneralFilter: String
        get() = if (language == AppLanguage.ARABIC) "جدولي (عام + سكشني)" else "My Schedule"
    val generalLecturesOnlyFilter: String
        get() = if (language == AppLanguage.ARABIC) "محاضرة عامة" else "General Lectures"
    val instructorRoleLabel: String
        get() = if (language == AppLanguage.ARABIC) "المحاضر / المعيد" else "Lecturer / TA"
    val hallOrLabLabel: String
        get() = if (language == AppLanguage.ARABIC) "القاعة / المعمل" else "Hall / Lab"
    val sectionScopeLabel: String
        get() = if (language == AppLanguage.ARABIC) "السكشن / النطاق" else "Section / Scope"
    val academicYearLabel: String
        get() = if (language == AppLanguage.ARABIC) "الفرقة" else "Academic Year"
    val timetableJsonCsvHint: String
        get() = if (language == AppLanguage.ARABIC) {
            "ارفع ملف CSV أو JSON أو Excel، أو الصق بيانات الجدول مباشرة لتحديث الفرقة بضغطة واحدة (قراءة واحدة فقط في Firestore)."
        } else {
            "Upload CSV, JSON, or Excel, or paste raw CSV/JSON below to update the cohort timetable in one click (1 Firestore doc)."
        }
    val copyJsonAction: String
        get() = if (language == AppLanguage.ARABIC) "نسخ JSON" else "Copy JSON"
    val copyCsvAction: String
        get() = if (language == AppLanguage.ARABIC) "نسخ CSV" else "Copy CSV"
    val publishTimetableAction: String
        get() = if (language == AppLanguage.ARABIC) "حفظ ونشر الجدول" else "Save & Publish"
    val deleteTimetableAction: String
        get() = if (language == AppLanguage.ARABIC) "حذف النسخة المنشورة" else "Delete Published"
    val periodsCountSuffix: String
        get() = if (language == AppLanguage.ARABIC) "فترة دراسية" else "periods"
}

@Immutable
object EnglishStrings : UniCoreStrings {
    override val language = AppLanguage.ENGLISH
    override val languageName = "English"
    override val switchLanguageShort = "العربية"
    override val appName = "UniCore"
    override val appSubtitle = "Your smart university portal for courses, quizzes & AI study"
    override val continueWithGoogle = "Continue with Google"
    override val roleStudent = "Student"
    override val roleAdmin = "Admin"
    override val roleSuperAdmin = "Super Admin"
    override val navCourses = "Courses"
    override val navQuizzes = "Quizzes"
    override val navTutor = "AI Tutor"
    override val navFiles = "Files"
    override val navAccount = "Account"
    override val themeSystem = "Auto"
    override val themeDark = "Dark"
    override val themeLight = "Light"
    override val languageLabel = "App Language"
    override val themeLabel = "Appearance Theme"
    override val appearanceCardTitle = "Language, Theme & Alerts"
    override val searchCoursesHint = "Search courses..."
    override val allTypes = "All"
    override val publishCourse = "Add Course"
    override val noCoursesTitle = "No Courses Yet"
    override val noCoursesStudentSub = "Courses published by your instructors will appear here."
    override val noCoursesAdminSub = "Tap 'Add Course' to publish materials or OneDrive links."
    override val openResource = "Open Material"
    override val deleteLabel = "Delete"
    override val byInstructor = "By"
    override val courseTitleLabel = "Course Title"
    override val courseDescLabel = "Description"
    override val courseLinkLabel = "Study Link (HTTPS / OneDrive, optional)"
    override val publishAction = "Publish"
    override val cancelAction = "Cancel"
    override val quizzesTitle = "Quizzes & Assessments"
    override val quizzesSubtitle = "Timed assessments with instant instructor grading."
    override val createQuizAction = "Create Quiz"
    override val noQuizzesTitle = "No Quizzes Yet"
    override val noQuizzesStudentSub = "Active quizzes from your courses will appear here."
    override val noQuizzesAdminSub = "Publish a course first, then tap 'Create Quiz'."
    override val takeQuizAction = "Start Quiz"
    override val submittedLocked = "Submitted"
    override val mySubmissionsTitle = "My Grades & Submissions"
    override val adminGradingTitle = "Grading Queue"
    override val noAttemptsYet = "No quiz submissions yet."
    override val autoGradeAction = "Grade Now"
    override val verifiedScoreLabel = "Score"
    override val minutesShort = "min"
    override val submitQuizAction = "Submit Answers"
    override val questionWord = "Question"
    override val ofWord = "of"
    override val nextQuestion = "Next"
    override val prevQuestion = "Back"
    override val selectCourseLabel = "Course"
    override val durationLabel = "Duration (min)"
    override val addQuestionAction = "+ Add Question"
    override val saveQuizAction = "Save Quiz"
    override val tutorBannerTitle = "UniCore Study Tutor"
    override val tutorBannerSubtitle = "Smart Academic Assistant"
    override val dailyAiQuota = "Daily Free AI Usage"
    override val askPromptLabel = "Ask anything about your courses"
    override val askPromptPlaceholder = "Summarize today's lecture or explain a concept..."
    override val askTutorButton = "Ask Tutor"
    override val tutorIdleTitle = "Ask Your AI Tutor"
    override val tutorIdleSub = "Choose a quick topic above or type your own study question."
    override val tutorConnecting = "Thinking..."
    override val copyAnswer = "Copy"
    override val clearLabel = "Clear"
    override val quickPrompt1 = "Summarize key concepts in bullet points"
    override val quickPrompt2 = "Give me 3 practice questions"
    override val quickPrompt3 = "Explain this simply with an example"
    override val filesVaultTitle = "Academic File Vault"
    override val filesVaultSub = "Safely verify and store PDFs and lecture images on your device."
    override val verifyPdf = "Add PDF"
    override val verifyImage = "Add Image"
    override val noFilesTitle = "No Saved Files"
    override val noFilesSub = "Select a PDF or image to verify and keep it organized here."
    override val notificationsTitle = "Notifications"
    override val markAllRead = "Mark all read"
    override val noNotificationsTitle = "You're All Caught Up"
    override val noNotificationsSub = "Course announcements, new quizzes, and grades will appear here."
    override val sendNotificationTitle = "Send Announcement"
    override val notificationTitleLabel = "Notification Title"
    override val notificationBodyLabel = "Message"
    override val sendToAllLabel = "Broadcast to All Users"
    override val sendAction = "Send"
    override val enableSystemNotifications = "Enable Phone Notifications"
    override val notificationsEnabledLabel = "Phone notifications active"
    override val signOutAction = "Sign Out"
    override val dailyWritesLabel = "Daily Sync Activity"
    override val accountsSectionTitle = "Accounts & Role Management"
    override val accountsSectionSub = "Pre-add Student or Admin emails, or promote signed-in users."
    override val addAccountAction = "Add Account"
    override val inviteEmailLabel = "Google Email Address"
    override val inviteNameLabel = "Full Name"
    override val selectRoleLabel = "Assign Role"
    override val registeredUsersTitle = "Registered Users"
    override val searchUsersHint = "Search by name, email, or code..."
    override val promoteToAdmin = "Make Admin"
    override val demoteToStudent = "Set Student"
    override val pendingInvitesTitle = "Added / Pending Accounts"
    override val pendingStatus = "Pending Sign-In"
    override val claimedStatus = "Active"
    override val revokeInvite = "Remove"
    override val governanceTitle = "Super Admin Controls"
    override val enableAiTutorSwitch = "Enable AI Tutor"
    override val emergencyZeroCostLock = "Zero-Cost Safe Lock (Pause Writes)"
    override val aiCapPerDay = "AI Cap/Day"
    override val writesCapPerDay = "Writes Cap/Day"
    override val savePolicyButton = "Save Settings"
    override val auditLogsTitle = "Security Audit Logs"
    override val auditLogsSubtitle = "Immutable activity history restricted exclusively to Super Admin."
    override val loadingText = "Loading..."
    override val attachPdfButton = "Upload PDF"
    override val attachImageButton = "Upload Image"
    override val uploadFileHint = "Attach a PDF or image directly (up to 2 MB), or add an optional external link."
    override val downloadAndOpenFile = "Open / Download"
    override val downloadingLabel = "Downloading..."
    override val optionalLinkAndNotes = "External Link (Optional)"
    override val driveSyncTitle = "Course Files Library"
    override val driveSyncSubtitle = "Uploaded study files and lectures ready to open or download directly."
    override val linkDriveFolder = "Manage Storage"
    override val driveFolderTitleLabel = "Storage Label"
    override val driveFolderUrlLabel = "Cloud Storage Folder URL"
    override val driveSharingNote = "Super Admin only: link a shared Drive folder as background storage. Students only see its files natively in-app."
    override val refreshDrive = "Refresh"
    override val noDriveFilesYet = "No study files available in this section yet."
    override val accountStatusActive = "Active"
    override val accountStatusDisabled = "Disabled"
    override val disableAccountAction = "Disable"
    override val enableAccountAction = "Enable"
    override val accountSuspendedTitle = "Account Temporarily Disabled"
    override val accountSuspendedBody = "A Super Admin temporarily disabled this account without deleting your data. Please contact administration to restore access."
    override val stopAiAction = "Cancel"
    override val supportSectionTitle = "Support & Messaging"
    override val contactAdminAction = "Message Admin"
    override val contactSuperAdminAction = "Message Super Admin"
    override val studentInquiriesTitle = "Student Messages"
    override val adminToSuperInboxTitle = "Admin Messages"
    override val mySentMessagesTitle = "My Messages"
    override val supportSubjectLabel = "Subject"
    override val supportBodyLabel = "Message"
    override val replyAction = "Send Reply"
    override val replyHint = "Write your reply..."
    override val statusOpen = "Pending"
    override val statusReplied = "Replied"
    override val noSupportMessages = "No messages yet."
    override val departmentsTitle = "Departments & Study Years"
    override val allDepartments = "All Departments"
    override val allYears = "All Years"
    override val addDepartmentAction = "Add Dept"
    override val editDepartmentAction = "Edit Department"
    override val departmentNameLabel = "Department Name (e.g. Renewable Energy)"
    override val studyYearsLabel = "Study Years / Levels (one per line or comma)"
    override val studyYearsHint = "Year 1, Year 2, Year 3, Year 4"
    override val selectDepartmentLabel = "Department (Optional)"
    override val selectYearLabel = "Academic Year"
    override val unassignedDept = "General"
    override val quickRenewablePreset = "Add 'Renewable Energy (Years 1-4)'"
    override val editCourseAction = "Edit"
    override val navChat = "Chat"
    override val chatTitle = "Student & Department Chat"
    override val chatSubtitle = "Collaborate with classmates by Department & Academic Year."
    override val chatGeneralRoom = "General Hall"
    override val chatPlaceholder = "Write a message..."
    override val noChatMessages = "No messages in this room yet. Say hello!"
    override val banUserAction = "Timed Ban"
    override val unbanUserAction = "Unban"
    override val timedBanTitle = "Temporary Timed Ban"
    override val banReasonLabel = "Ban Reason (optional)"
    override val bannedUntilTitle = "Account Temporarily Banned"
    override val bannedUntilBody = "Access is paused until:"
    override val quizStartLabel = "Opens At"
    override val quizEndLabel = "Closes At"
    override val quizScheduleAnytime = "Always Open"
    override val quizNotStartedYet = "Not Started Yet"
    override val quizEndedLocked = "Window Closed"
    override val quizAttachImageAction = "Attach Quiz Image"
    override val addOptionAction = "+ Option"
    override val quizAntiCheatWarning = "Anti-Cheat Active: Leaving the app or switching windows will immediately cancel your quiz."
    override val quizCancelledViolationTitle = "Quiz Cancelled"
    override val quizCancelledViolationBadge = "Cancelled (Violation)"
    override val resetCancelledAttemptAction = "Unlock Attempt"
    override val optionWord = "Option"
    override val inAppPreviewTitle = "In-App File Viewer"
    override val openExternallyAction = "Open with External App"
    override val aiSourceAuto = "Auto from Uploaded Files"
    override val aiSourceNone = "General (No File)"
    override val aiSourcesPickerTitle = "Study File Source"
    override val aiSourcesUsedPrefix = "Source"
    override val manageStorageVault = "File Storage (Super Admin)"
    override val storageVaultSubtitle = "Manage linked cloud storage folders. Only Super Admin can view, edit, or delete storage links."
    override val addStorageSource = "Add Storage Link"
    override val editStorageSource = "Edit Storage Link"
    override val noStorageSourcesYet = "No storage folders connected yet."
    override val saveOfflineAction = "Save Offline"
    override val offlineReadyBadge = "Offline Ready"
    override val openOfflineAction = "Open Offline"
    override val removeOfflineAction = "Remove Offline Copy"
    override val saveAllOfflineAction = "Save All Offline"
    override val offlineOnlyFilter = "Offline Ready"
    override val navDue = "Due"
    override val navCampus = "Campus"
    override val favoritesFilter = "Favorites"
    override val mySectionFilter = "My Group"
    override val sectionLabel = "Section (e.g. S1)"
    override val videoUrlLabel = "Lecture Video URL (YouTube / HTTPS)"
    override val videoTitleLabel = "Video Title (optional)"
    override val watchVideoAction = "Watch Lecture"
    override val placementTitle = "Select Your Academic Group"
    override val placementSubtitle = "Choose your department, academic year, and section so UniCore shows only your courses, schedule, and alerts."
    override val placementDepartmentHint = "Department (e.g. Renewable Energy)"
    override val placementYearHint = "Academic Year"
    override val placementSectionHint = "Section (e.g. Section 1)"
    override val savePlacementAction = "Save & Continue"
    override val editPlacementAction = "Change Year / Section"
    override val myAcademicInfoLabel = "Academic Group"
    override val assignmentsTitle = "My Assignments"
    override val assignmentsSubtitle = "Course assignments, file submissions, and instructor grading in one place."
    override val addAssignmentAction = "Add Assignment"
    override val allAssignmentsFilter = "All"
    override val pendingAssignmentsFilter = "Pending"
    override val doneAssignmentsFilter = "Done"
    override val gradedAssignmentsFilter = "Graded"
    override val dueInPrefix = "Due"
    override val overdueBadge = "Overdue"
    override val completedBadge = "Completed"
    override val dueSoonBadge = "Due Soon"
    override val markDoneAction = "Mark Done"
    override val markPendingAction = "Reopen"
    override val noAssignmentsTitle = "No Assignments Due"
    override val noAssignmentsSub = "You're caught up! New course assignments will appear here."
    override val dueHoursFromNowLabel = "Deadline (hours from now)"
    override val campusScheduleTab = "Schedule"
    override val campusLecturesTab = "Live Classes"
    override val campusInstructionsTab = "Notices"
    override val campusTutorialTab = "How-To"
    override val campusFunTab = "For Fun"
    override val scheduleTitle = "Section Schedule"
    override val addScheduleAction = "Add Slot"
    override val scheduleTypeLecture = "Lecture"
    override val scheduleTypeSection = "Section"
    override val scheduleTypeAssignment = "Assignment"
    override val scheduleTypeExam = "Exam"
    override val startTimeLabel = "Start (e.g. 09:00 AM)"
    override val endTimeLabel = "End (e.g. 11:00 AM)"
    override val locationHallLabel = "Hall / Room / Online"
    override val noScheduleTitle = "No Schedule Slots Yet"
    override val noScheduleSub = "Weekly lectures and section timetables appear here once published."
    override val liveLecturesTitle = "Embedded Live Classrooms"
    override val createLectureAction = "Schedule Live"
    override val joinLectureAction = "Join Lecture"
    override val leaveClassAction = "Leave Class"
    override val startLiveAction = "Start Live"
    override val endLiveAction = "End Lecture"
    override val startLiveImmediatelyLabel = "Start Live Immediately"
    override val lectureCourseNameLabel = "Course Name"
    override val cameraMicPermissionRequired = "Camera and Microphone access is needed to join the live classroom."
    override val liveNowBadge = "LIVE NOW"
    override val upcomingBadge = "Scheduled"
    override val endedBadge = "Ended"
    override val noLecturesTitle = "No Live Lectures Scheduled"
    override val noLecturesSub = "Upcoming and live in-app classrooms for your year and section will appear here."
    override val instructionsTitle = "Instructions for Everyone"
    override val addInstructionAction = "New Notice"
    override val priorityNormal = "General"
    override val priorityImportant = "Important"
    override val priorityPinned = "Pinned"
    override val noInstructionsTitle = "No Instructions Yet"
    override val noInstructionsSub = "Campus-wide & group announcements appear here."
    override val tutorialTitle = "How to Use UniCore"
    override val tutorialSubtitle = "Watch the official walkthrough video & quick tips to get the most out of every feature."
    override val watchTutorialButton = "Watch Tutorial Video"
    override val tutorialNotSetYet = "Tutorial video link not configured yet. A Super Admin can set it in Account Governance."
    override val editTutorialVideoUrl = "App Tutorial Video URL (HTTPS)"
    override val editTutorialVideoTitle = "Tutorial Video Title"
    override val forFunTitle = "Student Break Zone"
    override val forFunSubtitle = "Recharge between lectures with quick brain trivia & a 25/5 Pomodoro focus timer."
    override val pomodoroTitle = "Study Focus Timer (Pomodoro)"
    override val pomodoroStart = "Start Focus"
    override val pomodoroPause = "Pause"
    override val pomodoroReset = "Reset"
    override val triviaTitle = "Quick Academic & Tech Trivia"
    override val triviaNextQuestion = "Next Question"
    override val triviaScoreLabel = "Streak"
    override val sectionMessagesTab = "Section Feed"
    override val departmentRoomsTab = "Dept Chat"
    override val sectionMessagesTitle = "Section Messages & Alerts"
    override val sectionChatLabel = "Section Chat"
    override val sectionChatLockedHint = "Complete your department, academic year, and section placement to access your Section Chat."
    override val publishStudentSettingsButton = "Save & Publish to Student App"
    override val sectionAnnouncementType = "Section Notice"
    override val sectionPinnedBadge = "Pinned"
    override val noSectionMessages = "No messages for this section yet."
    override val soundNotificationsLabel = "UniCore Chime Sound"
    override val testSoundAction = "Test Sound"
    override val lectureRemindersLabel = "Class & Section Reminders (30m before)"
    override val lectureRemindersSubtitle = "Local device alerts 30 minutes before your lectures & sections"
    override val liveAlertsLabel = "Live Broadcast Alerts"
    override val liveAlertsSubtitle = "Notify 30m before scheduled live sessions and when a live starts"
    override val urgentAlertToggleLabel = "Mark as Urgent Alert"
    override val urgentAlertBadge = "Urgent Alert"
    override val urgentReasonLabel = "Alert Type"
    override val urgentReasonTimeChange = "Time Change"
    override val urgentReasonRoomChange = "Room Change"
    override val urgentReasonCancelled = "Cancelled"
    override val urgentReasonLiveStarted = "Live Started"
    override val urgentReasonCustom = "Urgent Notice"
    override val sendUrgentAlertAction = "Urgent Alert"
    override val promoteToSuperAdmin = "Make Super Admin"
    override val demoteToAdmin = "Set Admin"
    override val deleteAccountAction = "Delete Account"
    override val deleteAccountConfirmTitle = "Delete User Account?"
    override val deleteAccountConfirmBody = "This permanently removes this user's profile and role records. This cannot be undone."
    override val aiCoursesFoldersTitle = "Course Folders"
    override val aiFilesInCourseTitle = "Course Files"
    override val aiBackToCourses = "All Courses"
    override val quizMonthArchiveTitle = "Monthly Quiz Archive"
    override val reviewAnswersAction = "Review Answers"
    override val correctAnswerLabel = "Correct Answer"
    override val studentAnswerLabel = "Student Pick"
    override val submitAssignmentAction = "Submit Work"
    override val resubmitAssignmentAction = "Update Submission"
    override val viewSubmissionsAction = "Grade Submissions"
    override val maxPointsLabel = "Max Points"
    override val attachFileOptional = "Attach File (PDF/Image ≤ 500 KB)"
    override val answerTextLabel = "Your Answer / Submission Notes"
    override val scoreLabel = "Score"
    override val feedbackLabel = "Feedback"
    override val saveGradeAction = "Save Grade"
    override val gradedStatusLabel = "Graded"
    override val submittedStatusLabel = "Submitted"
    override val pomodoroFocusMinutesLabel = "Pomodoro Focus (min)"
    override val pomodoroBreakMinutesLabel = "Pomodoro Break (min)"
    override val pomodoroFocusPhase = "Focus"
    override val pomodoroBreakPhase = "Break"
    override val footerPoweredByLabel = "Footer: Powered By"
    override val footerDirectedByLabel = "Footer: Directed By"
    override val scheduleAssignmentsSection = "Active Assignments & Deadlines"
    override val targetAudienceLabel = "Target Audience"
    override val allYearsOption = "All Years"
    override val allSectionsOption = "All Sections"
    override val navHome = "Home"
    override val navChallenges = "Challenges"
    override val navProfile = "Profile"
    override val progressCardTitle = "Progress Dashboard"
    override val completedQuizzesLabel = "Completed Quizzes"
    override val assignmentsLabel = "Assignments"
    override val lectureScheduleTitle = "Lecture Schedule"
    override val challengeModeTitle = "Challenge Mode"
    override val livePillLabel = "LIVE"
    override val viewAllLabel = "View All"
    override val roleSuperAdminOnlyNote = "Role assignment is restricted exclusively to Super Admin."
    override val lecturesStatLabel = "Lectures"
    override val welcomeGreetingPrefix = "Welcome"
    override val menuSettingsLabel = "Menu & Settings"
    override val footerDevelopedByLabel = "Footer: Developed By"
    override val creditsTypewriterLabel = "Startup Typewriter Animation (Login)"
    override val creditsPlacementsLabel = "Credits Display Screens"
    override val placementAllLabel = "All Screens"
    override val placementLoginLabel = "Login"
    override val placementHomeLabel = "Home"
    override val placementCoursesLabel = "Courses"
    override val placementChallengesLabel = "Challenges"
    override val placementProfileLabel = "Profile"
    override val placementNoneLabel = "Hidden"
    override val retryRoomAction = "Retry / Refresh"
    override val restartRoomAction = "Restart Room"
    override val jitsiWaitingStudentNote = "Waiting for the Doctor/Moderator to start the conference. If Jitsi pauses for moderator arrival, stay here or tap Retry / Refresh."
    override val jitsiWaitingHostNote = "You are Host/Moderator. If Jitsi asks for moderator log-in or stalls, tap Restart Room to launch a fresh room for everyone."
    override val studentCodeLabel = "Student Code / University ID"
    override val fullNameConfirmLabel = "Full Name (as registered in sheet)"
    override val studentCodeRosterHelp = "Enter your official Student Code and full name to match your university roster."
    override val rosterManagementTitle = "Student Code & Name Roster"
    override val importRosterAction = "Import Roster (Excel/CSV)"
    override val addRosterEntryAction = "Add Student Record"
    override val unlinkRosterClaimAction = "Unlink Device/Account"
    override val downloadRosterTemplateAction = "Download Roster Template (.xlsx)"
    override val rosterClaimedByLabel = "Claimed"
    override val rosterUnclaimedLabel = "Unclaimed"
    override val editStudentPlacementAction = "Edit Dept / Year / Section / Code"
    override val importScheduleAction = "Import Schedule (Excel / Link)"
    override val syncScheduleAction = "Refresh / Sync Schedule"
    override val downloadScheduleTemplateAction = "Download Template (.xlsx)"
    override val scheduleImportUrlLabel = "Direct Schedule Link (Google Sheet / CSV URL)"
    override val startAttendanceQrAction = "Start QR Attendance"
    override val scanAttendanceQrAction = "Scan Attendance QR"
    override val attendanceSessionTitle = "Smart QR Attendance"
    override val attendanceQrCodeDesc = "Dynamic Attendance QR Code"
    override val qrAutoRotateNote = "Auto-rotates every 20s"
    override val refreshQrAction = "Rotate Now"
    override val attendeesCountLabel = "Attendees"
    override val manualCheckInAction = "Manual Check-in"
    override val statusPresent = "Present"
    override val statusLate = "Late"
    override val statusExcused = "Excused"
    override val noAttendeesYet = "No students scanned yet."
    override val endAndExportAttendanceAction = "End Attendance & Export Report"
    override val exportAttendanceReportAction = "Export Report (.xlsx)"
    override val scanQrInstructions = "Point the camera at your instructor’s dynamic QR code."
    override val cameraPermissionDeniedNote = "Camera permission denied or unavailable. Grant permission or paste payload below."
    override val cameraPermissionPromptNote = "Camera permission is needed to scan the live attendance QR code."
    override val grantCameraPermissionAction = "Enable Camera"
    override val qrPasteFallbackHint = "Or paste QR payload"
    override val confirmAction = "Confirm"
    override val attendanceRateLabel = "QR Attendance"
    override val showAttendanceInProgressLabel = "Include QR Attendance in Home Progress"
    override val progressAttendanceWeightLabel = "Attendance Weight in Progress (%)"
    override val qrAttendanceHistoryTitle = "QR Attendance Sessions"
    override val noAttendanceSessionsYet = "No QR attendance sessions recorded yet."
}

@Immutable
object ArabicStrings : UniCoreStrings {
    override val language = AppLanguage.ARABIC
    override val languageName = "العربية"
    override val switchLanguageShort = "EN"
    override val appName = "UniCore"
    override val appSubtitle = "بوابتك الجامعية للمقررات والاختبارات والمساعد الذكي"
    override val continueWithGoogle = "المتابعة بحساب Google"
    override val roleStudent = "طالب"
    override val roleAdmin = "أدمن"
    override val roleSuperAdmin = "سوبر أدمن"
    override val navCourses = "المقررات"
    override val navQuizzes = "الاختبارات"
    override val navTutor = "المساعد"
    override val navFiles = "ملفاتي"
    override val navAccount = "حسابي"
    override val themeSystem = "تلقائي"
    override val themeDark = "داكن"
    override val themeLight = "فاتح"
    override val languageLabel = "لغة التطبيق"
    override val themeLabel = "مظهر التطبيق (الثيم)"
    override val appearanceCardTitle = "اللغة والمظهر والإشعارات"
    override val searchCoursesHint = "ابحث عن مقرر..."
    override val allTypes = "الكل"
    override val publishCourse = "إضافة مقرر"
    override val noCoursesTitle = "لا توجد مقررات بعد"
    override val noCoursesStudentSub = "ستظهر هنا المقررات التي ينشرها المحاضرون."
    override val noCoursesAdminSub = "اضغط «إضافة مقرر» لنشر المواد أو روابط OneDrive."
    override val openResource = "فتح المادة العلمية"
    override val deleteLabel = "حذف"
    override val byInstructor = "بواسطة"
    override val courseTitleLabel = "اسم المقرر"
    override val courseDescLabel = "الوصف"
    override val courseLinkLabel = "رابط المادة (HTTPS أو OneDrive - اختياري)"
    override val publishAction = "نشر"
    override val cancelAction = "إلغاء"
    override val quizzesTitle = "الاختبارات والتقييمات"
    override val quizzesSubtitle = "اختبارات مؤقتة بتصحيح فوري من المحاضر."
    override val createQuizAction = "إنشاء اختبار"
    override val noQuizzesTitle = "لا توجد اختبارات بعد"
    override val noQuizzesStudentSub = "ستظهر هنا الاختبارات المتاحة لمقرراتك."
    override val noQuizzesAdminSub = "أضف مقرراً أولاً ثم اضغط «إنشاء اختبار»."
    override val takeQuizAction = "بدء الاختبار"
    override val submittedLocked = "تم التسليم"
    override val mySubmissionsTitle = "درجاتي وتسليماتي"
    override val adminGradingTitle = "طلبات التصحيح"
    override val noAttemptsYet = "لا توجد محاولات مسجلة حتى الآن."
    override val autoGradeAction = "تصحيح الآن"
    override val verifiedScoreLabel = "الدرجة"
    override val minutesShort = "دقيقة"
    override val submitQuizAction = "إرسال الإجابات"
    override val questionWord = "سؤال"
    override val ofWord = "من"
    override val nextQuestion = "التالي"
    override val prevQuestion = "السابق"
    override val selectCourseLabel = "المقرر"
    override val durationLabel = "المدة (بالدقائق)"
    override val addQuestionAction = "+ إضافة سؤال"
    override val saveQuizAction = "حفظ الاختبار"
    override val tutorBannerTitle = "مساعد UniCore الدراسي"
    override val tutorBannerSubtitle = "مساعد ذكي مجاني للمذاكرة"
    override val dailyAiQuota = "الحد المجاني اليومي للذكاء الاصطناعي"
    override val askPromptLabel = "اسأل عن أي جزء في المنهج"
    override val askPromptPlaceholder = "لخّص المحاضرة أو اشرح مفهوماً بأسلوب مبسط..."
    override val askTutorButton = "اسأل المساعد"
    override val tutorIdleTitle = "اسأل المساعد الذكي"
    override val tutorIdleSub = "اختر اقتراحاً سريعاً أو اكتب سؤالك الدراسي."
    override val tutorConnecting = "جاري التحضير..."
    override val copyAnswer = "نسخ"
    override val clearLabel = "مسح"
    override val quickPrompt1 = "لخّص المفاهيم الأساسية في نقاط"
    override val quickPrompt2 = "اعطني 3 أسئلة تدريبية"
    override val quickPrompt3 = "اشرح ببساطة مع مثال عملي"
    override val filesVaultTitle = "حافظة الملفات الدراسية"
    override val filesVaultSub = "فحص وحفظ ملفات PDF والصور الدراسية بأمان على جهازك."
    override val verifyPdf = "إضافة PDF"
    override val verifyImage = "إضافة صورة"
    override val noFilesTitle = "لا توجد ملفات محفوظة"
    override val noFilesSub = "اختر ملف PDF أو صورة لفحصها وحفظها هنا."
    override val notificationsTitle = "الإشعارات والتنبيهات"
    override val markAllRead = "تحديد الكل كمقروء"
    override val noNotificationsTitle = "لا توجد إشعارات جديدة"
    override val noNotificationsSub = "ستصل هنا تنبيهات المقررات والاختبارات والدرجات."
    override val sendNotificationTitle = "إرسال إشعار جديد"
    override val notificationTitleLabel = "عنوان الإشعار"
    override val notificationBodyLabel = "نص الإشعار"
    override val sendToAllLabel = "إرسال لجميع المستخدمين"
    override val sendAction = "إرسال"
    override val enableSystemNotifications = "تفعيل إشعارات الهاتف"
    override val notificationsEnabledLabel = "إشعارات الهاتف مفعلة"
    override val signOutAction = "تسجيل الخروج"
    override val dailyWritesLabel = "الاستهلاك اليومي للمزامنة"
    override val accountsSectionTitle = "إدارة الحسابات والصلاحيات"
    override val accountsSectionSub = "أضف حسابات الطلاب أو الأدمن بالإيميل أو رقّ المستخدمين المسجلين."
    override val addAccountAction = "إضافة حساب"
    override val inviteEmailLabel = "البريد الإلكتروني (Google)"
    override val inviteNameLabel = "الاسم"
    override val selectRoleLabel = "الدور المطلوب"
    override val registeredUsersTitle = "المستخدمون المسجلون"
    override val searchUsersHint = "ابحث بالاسم أو الإيميل أو الكود..."
    override val promoteToAdmin = "ترقية لأدمن"
    override val demoteToStudent = "إرجاع لطالب"
    override val pendingInvitesTitle = "الحسابات المضافة / المعلقة"
    override val pendingStatus = "بانتظار الدخول"
    override val claimedStatus = "مفعّل"
    override val revokeInvite = "حذف"
    override val governanceTitle = "إعدادات السوبر أدمن"
    override val enableAiTutorSwitch = "تفعيل المساعد الذكي"
    override val emergencyZeroCostLock = "قفل الأمان المجاني (إيقاف الكتابة)"
    override val aiCapPerDay = "حد المساعد/يوم"
    override val writesCapPerDay = "حد الكتابة/يوم"
    override val savePolicyButton = "حفظ الإعدادات"
    override val auditLogsTitle = "سجل الأمان والمراقبة"
    override val auditLogsSubtitle = "سجل نشاط محمي مخصص للسوبر أدمن فقط."
    override val loadingText = "جاري التحميل..."
    override val attachPdfButton = "رفع ملف PDF"
    override val attachImageButton = "رفع صورة"
    override val uploadFileHint = "اختر ملف PDF أو صورة لرفعه مباشرة (حتى 2 ميجابايت) أو أضف رابطاً اختيارياً."
    override val downloadAndOpenFile = "فتح / تحميل الملف"
    override val downloadingLabel = "جاري التحميل..."
    override val optionalLinkAndNotes = "رابط خارجي (اختياري)"
    override val driveSyncTitle = "مكتبة المقررات والملفات"
    override val driveSyncSubtitle = "جميع الملفات والمحاضرات متاحة للمعاينة والتحميل مباشرة داخل التطبيق."
    override val linkDriveFolder = "إدارة مخزن الملفات"
    override val driveFolderTitleLabel = "اسم المخزن / الفرقة"
    override val driveFolderUrlLabel = "رابط مجلد التخزين السحابي (Drive)"
    override val driveSharingNote = "مخصص للسوبر أدمن فقط: يتم سحب الملفات وعرضها للطلاب مباشرة داخل التطبيق دون إظهار رابط Drive."
    override val refreshDrive = "تحديث"
    override val noDriveFilesYet = "لا توجد ملفات متاحة في هذا القسم حالياً."
    override val accountStatusActive = "نشط"
    override val accountStatusDisabled = "موقوف"
    override val disableAccountAction = "إيقاف"
    override val enableAccountAction = "تفعيل"
    override val accountSuspendedTitle = "تم إيقاف الحساب مؤقتاً"
    override val accountSuspendedBody = "قام السوبر أدمن بإيقاف هذا الحساب مؤقتاً دون حذف بياناتك. تواصل مع الإدارة لإعادة تفعيل الحساب."
    override val stopAiAction = "إيقاف"
    override val supportSectionTitle = "التواصل والرسائل"
    override val contactAdminAction = "تواصل مع الأدمن"
    override val contactSuperAdminAction = "تواصل مع السوبر أدمن"
    override val studentInquiriesTitle = "رسائل واستفسارات الطلاب"
    override val adminToSuperInboxTitle = "رسائل الأدمن للسوبر أدمن"
    override val mySentMessagesTitle = "رسائلي المرسلة"
    override val supportSubjectLabel = "الموضوع"
    override val supportBodyLabel = "نص الرسالة"
    override val replyAction = "إرسال الرد"
    override val replyHint = "اكتب ردك هنا..."
    override val statusOpen = "بانتظار الرد"
    override val statusReplied = "تم الرد"
    override val noSupportMessages = "لا توجد رسائل بعد."
    override val departmentsTitle = "الأقسام والفرق الدراسية"
    override val allDepartments = "كل الأقسام"
    override val allYears = "كل الفرق"
    override val addDepartmentAction = "إضافة قسم"
    override val editDepartmentAction = "تعديل القسم"
    override val departmentNameLabel = "اسم القسم (مثلاً: طاقة متجددة)"
    override val studyYearsLabel = "الفرق الدراسية (افصل بفاصلة أو سطر)"
    override val studyYearsHint = "الفرقة الأولى، الفرقة الثانية، الفرقة الثالثة، الفرقة الرابعة"
    override val selectDepartmentLabel = "القسم (اختياري)"
    override val selectYearLabel = "الفرقة الدراسية"
    override val unassignedDept = "عام"
    override val quickRenewablePreset = "إضافة قسم «طاقة متجددة» (١ - ٤)"
    override val editCourseAction = "تعديل"
    override val navChat = "الشات"
    override val chatTitle = "شات الطلاب والتخصصات"
    override val chatSubtitle = "تواصل مباشر بين طلاب كل قسم وفرقة بمشاركة الأدمن والسوبر أدمن."
    override val chatGeneralRoom = "الشات العام"
    override val chatPlaceholder = "اكتب رسالتك هنا..."
    override val noChatMessages = "لا توجد رسائل في هذه الغرفة بعد. ابدأ المحادثة!"
    override val banUserAction = "حظر مؤقت"
    override val unbanUserAction = "فك الحظر"
    override val timedBanTitle = "حظر الحساب لمدة محددة"
    override val banReasonLabel = "سبب الحظر (اختياري)"
    override val bannedUntilTitle = "الحساب محظور مؤقتاً"
    override val bannedUntilBody = "سيتم فك الحظر تلقائياً في:"
    override val quizStartLabel = "يبدأ في"
    override val quizEndLabel = "ينتهي في"
    override val quizScheduleAnytime = "متاح دائماً"
    override val quizNotStartedYet = "لم يبدأ بعد"
    override val quizEndedLocked = "انتهى الوقت"
    override val quizAttachImageAction = "إرفاق صورة للاختبار"
    override val addOptionAction = "+ اختيار"
    override val quizAntiCheatWarning = "تنبيه المراقبة: الخروج من التطبيق أو فتح تطبيق آخر أثناء الاختبار سيؤدي إلى إلغائه فوراً."
    override val quizCancelledViolationTitle = "تم إلغاء الاختبار"
    override val quizCancelledViolationBadge = "ملغي (مخالفة)"
    override val resetCancelledAttemptAction = "إعادة السماح"
    override val optionWord = "اختيار"
    override val inAppPreviewTitle = "عارض الملفات الداخلي"
    override val openExternallyAction = "فتح بتطبيق خارجي"
    override val aiSourceAuto = "تلقائي من الملفات المرفوعة"
    override val aiSourceNone = "عام (بدون ملفات)"
    override val aiSourcesPickerTitle = "مصدر الشرح من الملفات"
    override val aiSourcesUsedPrefix = "المصدر المرفوع"
    override val manageStorageVault = "مخزن الملفات (سوبر أدمن)"
    override val storageVaultSubtitle = "إدارة روابط التخزين السحابي. السوبر أدمن فقط يمكنه الإضافة أو التعديل أو الحذف."
    override val addStorageSource = "إضافة رابط مخزن"
    override val editStorageSource = "تعديل رابط المخزن"
    override val noStorageSourcesYet = "لا توجد مجلدات تخزين مربوطة حالياً."
    override val saveOfflineAction = "تنزيل بدون نت"
    override val offlineReadyBadge = "متاح بدون نت"
    override val openOfflineAction = "فتح بدون نت"
    override val removeOfflineAction = "حذف النسخة المحفوظة"
    override val saveAllOfflineAction = "تنزيل الكل بدون نت"
    override val offlineOnlyFilter = "المتاح بدون نت"
    override val navDue = "اللي عليا"
    override val navCampus = "الجامعة"
    override val favoritesFilter = "المفضلة"
    override val mySectionFilter = "فرقتي"
    override val sectionLabel = "السكشن (مثال: S1)"
    override val videoUrlLabel = "رابط فيديو المحاضرة (يوتيوب / HTTPS)"
    override val videoTitleLabel = "عنوان الفيديو (اختياري)"
    override val watchVideoAction = "مشاهدة المحاضرة"
    override val placementTitle = "تحديد الفرقة والسكشن"
    override val placementSubtitle = "اختر التخصص والفرقة الدراسية والسكشن لتظهر لك موادك وجدولك وإشعاراتك فقط دون تداخل."
    override val placementDepartmentHint = "التخصص / القسم (مثال: طاقة متجددة)"
    override val placementYearHint = "الفرقة الدراسية"
    override val placementSectionHint = "السكشن (مثال: سكشن 1)"
    override val savePlacementAction = "حفظ ومتابعة"
    override val editPlacementAction = "تغيير الفرقة أو السكشن"
    override val myAcademicInfoLabel = "بياناتي الدراسية"
    override val assignmentsTitle = "اللي عليا (التكليفات)"
    override val assignmentsSubtitle = "جميع التكليفات والتسليمات والتصحيح والدرجات في مكان واحد داخل UniCore."
    override val addAssignmentAction = "إضافة أسينمنت"
    override val allAssignmentsFilter = "الكل"
    override val pendingAssignmentsFilter = "قيد التنفيذ"
    override val doneAssignmentsFilter = "مكتمل"
    override val gradedAssignmentsFilter = "مصحح"
    override val dueInPrefix = "الموعد"
    override val overdueBadge = "متأخر"
    override val completedBadge = "تم التسليم"
    override val dueSoonBadge = "قريب التسليم"
    override val markDoneAction = "تم الإنجاز"
    override val markPendingAction = "إعادة للعمل"
    override val noAssignmentsTitle = "لا توجد تكليفات عليك الآن"
    override val noAssignmentsSub = "أنت منجز! التكليفات الجديدة ستظهر هنا فور نشرها."
    override val dueHoursFromNowLabel = "التسليم بعد (عدد الساعات)"
    override val campusScheduleTab = "الجدول"
    override val campusLecturesTab = "البث المباشر"
    override val campusInstructionsTab = "تعليمات للكل"
    override val campusTutorialTab = "شرح التطبيق"
    override val campusFunTab = "للمتعة"
    override val scheduleTitle = "جدول المحاضرات والسكاشن"
    override val addScheduleAction = "إضافة موعد"
    override val scheduleTypeLecture = "محاضرة"
    override val scheduleTypeSection = "سكشن"
    override val scheduleTypeAssignment = "أسينمنت"
    override val scheduleTypeExam = "امتحان"
    override val startTimeLabel = "من (مثال: 09:00 ص)"
    override val endTimeLabel = "إلى (مثال: 11:00 ص)"
    override val locationHallLabel = "المدرج / المعمل / أونلاين"
    override val noScheduleTitle = "لا توجد مواعيد مضافة بعد"
    override val noScheduleSub = "سيظهر جدول محاضرات وسكاشن فرقتك هنا فور نشره."
    override val liveLecturesTitle = "غرفة المحاضرات المباشرة"
    override val createLectureAction = "جدولة محاضرة مباشرة"
    override val joinLectureAction = "انضم للمحاضرة"
    override val leaveClassAction = "مغادرة المحاضرة"
    override val startLiveAction = "بدء البث"
    override val endLiveAction = "إنهاء المحاضرة"
    override val startLiveImmediatelyLabel = "بدء البث مباشرة الآن"
    override val lectureCourseNameLabel = "اسم المادة"
    override val cameraMicPermissionRequired = "يرجى السماح بصلاحية الكاميرا والميكروفون للدخول إلى غرفة المحاضرة."
    override val liveNowBadge = "مباشر الآن"
    override val upcomingBadge = "مجدولة"
    override val endedBadge = "انتهت"
    override val noLecturesTitle = "لا توجد محاضرات مباشرة حالياً"
    override val noLecturesSub = "المحاضرات المباشرة المدمجة لفرقتك وسكشنك ستظهر هنا."
    override val instructionsTitle = "تعليمات للكل"
    override val addInstructionAction = "نشر تعليمات"
    override val priorityNormal = "عام"
    override val priorityImportant = "مهم"
    override val priorityPinned = "مثبّت"
    override val noInstructionsTitle = "لا توجد تعليمات حالياً"
    override val noInstructionsSub = "التنبيهات العامة وتنبيهات الفرق والسكاشن تظهر هنا."
    override val tutorialTitle = "فيديو شرح استخدام التطبيق"
    override val tutorialSubtitle = "شاهد الفيديو الإرشادي وتعرف على جميع أقسام UniCore بسهولة."
    override val watchTutorialButton = "مشاهدة فيديو الشرح"
    override val tutorialNotSetYet = "لم يتم تعيين فيديو شرح بعد. يمكن للسوبر أدمن إضافته من الإعدادات."
    override val editTutorialVideoUrl = "رابط فيديو شرح التطبيق (HTTPS)"
    override val editTutorialVideoTitle = "عنوان فيديو الشرح"
    override val forFunTitle = "استراحة الطالب"
    override val forFunSubtitle = "جدد نشاطك بين المحاضرات بأسئلة ذكاء ومؤقت تركيز بومودورو 25/5."
    override val pomodoroTitle = "مؤقت التركيز (Pomodoro)"
    override val pomodoroStart = "بدء التركيز"
    override val pomodoroPause = "إيقاف مؤقت"
    override val pomodoroReset = "إعادة ضبط"
    override val triviaTitle = "أسئلة وتحديات سريعة"
    override val triviaNextQuestion = "السؤال التالي"
    override val triviaScoreLabel = "النقاط"
    override val sectionMessagesTab = "رسائل السكشن"
    override val departmentRoomsTab = "شات الفرق"
    override val sectionMessagesTitle = "رسائل وتنبيهات السكشن"
    override val sectionChatLabel = "شات السكشن"
    override val sectionChatLockedHint = "يرجى استكمال تحديد التخصص والفرقة والسكشن من بياناتك الدراسية لفتح شات السكشن الخاص بك."
    override val publishStudentSettingsButton = "حفظ ونشر لتطبيق الطلاب"
    override val sectionAnnouncementType = "تنبيه سكشن"
    override val sectionPinnedBadge = "مثبّت"
    override val noSectionMessages = "لا توجد رسائل لهذا السكشن بعد."
    override val soundNotificationsLabel = "نغمة إشعارات UniCore"
    override val testSoundAction = "تجربة الصوت"
    override val lectureRemindersLabel = "تذكير المحاضرات والسكاشن (قبل 30 دقيقة)"
    override val lectureRemindersSubtitle = "تنبيه محلي على جهازك قبل بداية المحاضرة أو السكشن بـ 30 دقيقة"
    override val liveAlertsLabel = "إشعارات البث المباشر"
    override val liveAlertsSubtitle = "تنبيه قبل بدء البث بـ 30 دقيقة وإشعار فوري عند بدء البث"
    override val urgentAlertToggleLabel = "إرسال كتنبيه عاجل"
    override val urgentAlertBadge = "تنبيه عاجل"
    override val urgentReasonLabel = "نوع التنبيه العاجل"
    override val urgentReasonTimeChange = "تغيير موعد"
    override val urgentReasonRoomChange = "نقل قاعة"
    override val urgentReasonCancelled = "إلغاء الحصة"
    override val urgentReasonLiveStarted = "بدء بث مباشر"
    override val urgentReasonCustom = "تنبيه عاجل"
    override val sendUrgentAlertAction = "تنبيه عاجل"
    override val promoteToSuperAdmin = "ترقية لسوبر أدمن"
    override val demoteToAdmin = "تعديل لأدمن"
    override val deleteAccountAction = "حذف الحساب"
    override val deleteAccountConfirmTitle = "تأكيد حذف الحساب"
    override val deleteAccountConfirmBody = "سيتم حذف ملف المستخدم وبيانات دوره نهائياً ولا يمكن التراجع عن هذا الإجراء."
    override val aiCoursesFoldersTitle = "مجلدات المواد"
    override val aiFilesInCourseTitle = "ملفات المادة"
    override val aiBackToCourses = "كل المواد"
    override val quizMonthArchiveTitle = "أرشيف الكويزات الشهري"
    override val reviewAnswersAction = "مراجعة الإجابات"
    override val correctAnswerLabel = "الإجابة الصحيحة"
    override val studentAnswerLabel = "إجابة الطالب"
    override val submitAssignmentAction = "تسليم الواجب"
    override val resubmitAssignmentAction = "تعديل التسليم"
    override val viewSubmissionsAction = "عرض وتصحيح التسليمات"
    override val maxPointsLabel = "الدرجة الكاملة"
    override val attachFileOptional = "إرفاق ملف (PDF/صورة ≤ 500 ك.ب)"
    override val answerTextLabel = "إجابتك / ملاحظات التسليم"
    override val scoreLabel = "الدرجة"
    override val feedbackLabel = "ملاحظات التصحيح"
    override val saveGradeAction = "حفظ الدرجة"
    override val gradedStatusLabel = "تم التصحيح"
    override val submittedStatusLabel = "تم التسليم"
    override val pomodoroFocusMinutesLabel = "مدة تركيز بومودورو (دقيقة)"
    override val pomodoroBreakMinutesLabel = "مدة استراحة بومودورو (دقيقة)"
    override val pomodoroFocusPhase = "تركيز"
    override val pomodoroBreakPhase = "استراحة"
    override val footerPoweredByLabel = "تذييل: Powered by"
    override val footerDirectedByLabel = "تذييل: Directed by"
    override val scheduleAssignmentsSection = "المهام والواجبات النشطة"
    override val targetAudienceLabel = "الجمهور المستهدف"
    override val allYearsOption = "كل الفرق"
    override val allSectionsOption = "كل السكاشن"
    override val navHome = "الرئيسية"
    override val navChallenges = "التحديات"
    override val navProfile = "الملف الشخصي"
    override val progressCardTitle = "لوحة معلومات التقدم"
    override val completedQuizzesLabel = "الكويزات المكتملة"
    override val assignmentsLabel = "الواجبات"
    override val lectureScheduleTitle = "جدول المحاضرات"
    override val challengeModeTitle = "وضع التحدي"
    override val livePillLabel = "LIVE"
    override val viewAllLabel = "عرض الكل"
    override val roleSuperAdminOnlyNote = "تعيين وتعديل الصلاحيات مخصص للسوبر أدمن فقط."
    override val lecturesStatLabel = "المحاضرات"
    override val welcomeGreetingPrefix = "مرحباً"
    override val menuSettingsLabel = "القائمة والإعدادات"
    override val footerDevelopedByLabel = "تذييل: Developed By"
    override val creditsTypewriterLabel = "تأثير الكتابة التلقائية عند فتح التطبيق"
    override val creditsPlacementsLabel = "أماكن ظهور الحقوق"
    override val placementAllLabel = "كل الشاشات"
    override val placementLoginLabel = "الدخول"
    override val placementHomeLabel = "الرئيسية"
    override val placementCoursesLabel = "المقررات"
    override val placementChallengesLabel = "التحديات"
    override val placementProfileLabel = "الملف الشخصي"
    override val placementNoneLabel = "إخفاء"
    override val retryRoomAction = "إعادة المحاولة"
    override val restartRoomAction = "تجديد الغرفة"
    override val jitsiWaitingStudentNote = "في انتظار بدء البث من الدكتور أو المشرف. إذا ظهرت شاشة انتظار المشرف من Jitsi يمكنك الانتظار أو الضغط على إعادة المحاولة."
    override val jitsiWaitingHostNote = "أنت مضيف المحاضرة. إذا طلب خادم Jitsi تسجيل دخول المشرف أو علقت الجلسة اضغط «تجديد الغرفة» لفتح غرفة جديدة للجميع فوراً."
    override val studentCodeLabel = "كود الطالب / الرقم الجامعي"
    override val fullNameConfirmLabel = "الاسم الكامل (كما بالكشف)"
    override val studentCodeRosterHelp = "أدخل كودك الجامعي واسمك الكامل للمطابقة مع كشف الطلاب المعتمد."
    override val rosterManagementTitle = "كشف أكواد وأسماء الطلاب"
    override val importRosterAction = "استيراد الكشف (Excel / CSV)"
    override val addRosterEntryAction = "إضافة طالب للكشف"
    override val unlinkRosterClaimAction = "فك ارتباط الحساب/الجهاز"
    override val downloadRosterTemplateAction = "تحميل نموذج الكشف (.xlsx)"
    override val rosterClaimedByLabel = "مربوط بحساب"
    override val rosterUnclaimedLabel = "غير مربوط"
    override val editStudentPlacementAction = "تعديل القسم / الفرقة / السكشن / الكود"
    override val importScheduleAction = "استيراد جدول (Excel / رابط)"
    override val syncScheduleAction = "تحديث / مزامنة الجدول"
    override val downloadScheduleTemplateAction = "تحميل قالب الجدول (.xlsx)"
    override val scheduleImportUrlLabel = "رابط جدول مباشر (Google Sheet / CSV URL)"
    override val startAttendanceQrAction = "بدء تسجيل الحضور (QR)"
    override val scanAttendanceQrAction = "مسح كود الحضور"
    override val attendanceSessionTitle = "تسجيل الحضور الذكي (QR)"
    override val attendanceQrCodeDesc = "كود الحضور المتغير"
    override val qrAutoRotateNote = "يتجدد تلقائياً كل ٢٠ ثانية"
    override val refreshQrAction = "تجديد الكود الآن"
    override val attendeesCountLabel = "عدد الحضور"
    override val manualCheckInAction = "تسجيل يدوي"
    override val statusPresent = "حاضر"
    override val statusLate = "متأخر"
    override val statusExcused = "بعذر"
    override val noAttendeesYet = "لم يتم مسح أي طالب بعد."
    override val endAndExportAttendanceAction = "إنهاء الحضور وتصدير التقرير"
    override val exportAttendanceReportAction = "تصدير تقرير الحضور (.xlsx)"
    override val scanQrInstructions = "وجّه الكاميرا نحو كود الحضور الظاهر لدى المحاضر."
    override val cameraPermissionDeniedNote = "صلاحية الكاميرا مرفوضة أو غير متاحة. فعّل الصلاحية أو الصق الكود أدناه."
    override val cameraPermissionPromptNote = "صلاحية الكاميرا مطلوبة لمسح كود الحضور المباشر."
    override val grantCameraPermissionAction = "تفعيل الكاميرا"
    override val qrPasteFallbackHint = "أو الصق نص الكود يدوياً"
    override val confirmAction = "تأكيد"
    override val attendanceRateLabel = "حضور QR"
    override val showAttendanceInProgressLabel = "تضمين نسبة حضور QR في تقدم الرئيسية"
    override val progressAttendanceWeightLabel = "وزن الحضور في نسبة التقدم (%)"
    override val qrAttendanceHistoryTitle = "جلسات حضور QR"
    override val noAttendanceSessionsYet = "لا توجد جلسات حضور QR مسجلة بعد."
}

fun stringsFor(language: AppLanguage): UniCoreStrings = when (language) {
    AppLanguage.ARABIC -> ArabicStrings
    AppLanguage.ENGLISH -> EnglishStrings
}

val LocalAppStrings = staticCompositionLocalOf<UniCoreStrings> { EnglishStrings }
