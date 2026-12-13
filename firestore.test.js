const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const STUDENT_A = "student_alice";
const STUDENT_B = "student_bob";
const ADMIN_UID = "admin_carol";
const SUPER_ADMIN_UID = "super_dave";
const BOOTSTRAP_EMAIL = "fvathyvhmed@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedRolesAndBaseData() {
  const ts = pastDate(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("super_admins").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      email: BOOTSTRAP_EMAIL,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("admins").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: "admin@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(STUDENT_A).set({
      userId: STUDENT_A,
      displayName: "Alice Student",
      role: "STUDENT",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-22",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(STUDENT_B).set({
      userId: STUDENT_B,
      displayName: "Bob Student",
      role: "STUDENT",
      academicYear: "الفرقة الثانية",
      sectionName: "سيكشن 2",
      aiCallsToday: 1,
      writesToday: 2,
      quotaDayKey: "2026-11-22",
      createdAt: ts,
      updatedAt: ts,
    });
    await db
      .collection("users")
      .doc(STUDENT_B)
      .collection("private")
      .doc("pii")
      .set({
        userId: STUDENT_B,
        email: "bob@unicore.edu",
        createdAt: ts,
        updatedAt: ts,
      });
    await db.collection("courses").doc("course_cs101").set({
      title: "Secure Software Engineering",
      description: "Foundations of Zero-Trust Architecture",
      instructorId: ADMIN_UID,
      instructorName: "Dr. Carol",
      materialLink: "https://onedrive.live.com/sample-notes",
      materialType: "ONEDRIVE_LINK",
      academicYear: "ALL",
      published: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("quizzes").doc("quiz_1").set({
      courseId: "course_cs101",
      academicYear: "ALL",
      title: "Zero-Trust Midterm",
      durationMinutes: 30,
      questionPrompts: ["What enforces server-side RBAC in Spark Firestore?"],
      optionBlocks: ["Client UI|Firestore Security Rules|Local SharedPrefs|CSS"],
      published: true,
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db
      .collection("quizzes")
      .doc("quiz_1")
      .collection("private")
      .doc("answer_key")
      .set({
        quizId: "quiz_1",
        correctIndices: [1],
        passingScore: 70,
        updatedBy: ADMIN_UID,
        createdAt: ts,
        updatedAt: ts,
      });
    await db.collection("system_settings").doc("global").set({
      dailyAiLimitPerUser: 20,
      dailyWriteLimitPerUser: 100,
      maxFileUploadBytes: 5242880,
      aiEnabled: true,
      zeroCostLockActive: false,
      updatedBy: SUPER_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("1. Unauthenticated requests are denied across all collections", async () => {
  await seedRolesAndBaseData();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("courses").where("published", "==", true).get());
  await assertFails(unauthDb.collection("quizzes").where("published", "==", true).get());
  await assertFails(unauthDb.collection("users").doc(STUDENT_A).get());
  await assertFails(unauthDb.collection("audit_logs").get());
  await assertFails(unauthDb.collection("system_settings").get());
  await assertFails(unauthDb.collection("system_settings").doc("private_cfg").get());
});

test("2. Student cannot self-assign ADMIN/SUPER_ADMIN or elevate role", async () => {
  const ts = pastDate();
  const studentDb = testEnv
    .authenticatedContext("new_student", { email: "hacker@evil.com", email_verified: true })
    .firestore();

  // Attempt to create profile with role = ADMIN
  await assertFails(
    studentDb.collection("users").doc("new_student").set({
      userId: "new_student",
      displayName: "Hacker",
      role: "ADMIN",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-22",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid STUDENT profile creation succeeds
  await assertSucceeds(
    studentDb.collection("users").doc("new_student").set({
      userId: "new_student",
      displayName: "Legit Student",
      role: "STUDENT",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-22",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Attempt to elevate own role via update fails
  await assertFails(
    studentDb.collection("users").doc("new_student").update({
      role: "SUPER_ADMIN",
      updatedAt: pastDate(1000),
    })
  );
});

test("3. Student cannot access another student's profile, PII, files, or attempts", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(STUDENT_A).get());
  await assertFails(aliceDb.collection("users").doc(STUDENT_B).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_B).collection("private").doc("pii").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_B).update({
      displayName: "Tampered",
      updatedAt: pastDate(1000),
    })
  );
});

test("4. Student cannot access Admin/SuperAdmin collections, system settings writes, or audit logs", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  await assertFails(aliceDb.collection("admins").get());
  await assertFails(aliceDb.collection("super_admins").get());
  await assertFails(aliceDb.collection("audit_logs").get());
  await assertFails(
    aliceDb.collection("admins").doc(STUDENT_A).set({
      userId: STUDENT_A,
      email: "alice@unicore.edu",
      grantedBy: STUDENT_A,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    aliceDb.collection("system_settings").doc("global").update({
      dailyAiLimitPerUser: 100,
      updatedBy: STUDENT_A,
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    aliceDb.collection("courses").doc("fake_course").set({
      title: "Fake Course",
      description: "Unauthorized",
      instructorId: STUDENT_A,
      instructorName: "Alice",
      materialType: "NOTES",
      academicYear: "ALL",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("5. Regular Admin CANNOT access SuperAdmin settings or promote/demote Admins", async () => {
  await seedRolesAndBaseData();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Admin can read courses, CANNOT read audit logs (SuperAdmin only)
  await assertSucceeds(adminDb.collection("courses").get());
  await assertFails(adminDb.collection("audit_logs").get());

  // Admin CANNOT read or write super_admins
  await assertFails(adminDb.collection("super_admins").get());
  await assertFails(
    adminDb.collection("super_admins").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: "admin@unicore.edu",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Admin CANNOT modify system_settings
  await assertFails(
    adminDb.collection("system_settings").doc("global").update({
      aiEnabled: false,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(),
    })
  );

  // Admin CANNOT grant admin privileges or elevate user roles
  await assertFails(
    adminDb.collection("admins").doc(STUDENT_A).set({
      userId: STUDENT_A,
      email: "alice@unicore.edu",
      grantedBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    adminDb.collection("users").doc(STUDENT_A).update({
      role: "ADMIN",
      updatedAt: pastDate(),
    })
  );
});

test("6. Email spoofing with email_verified=false fails Super Admin checks", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", { email: BOOTSTRAP_EMAIL, email_verified: false })
    .firestore();

  await assertFails(
    spoofDb.collection("system_settings").doc("global").set({
      dailyAiLimitPerUser: 50,
      dailyWriteLimitPerUser: 200,
      maxFileUploadBytes: 5242880,
      aiEnabled: true,
      zeroCostLockActive: false,
      updatedBy: "spoof_uid",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("7. Quiz answer keys are hidden from students; students cannot forge grades or duplicate attempts", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Student CANNOT read secret answer key
  await assertFails(
    aliceDb.collection("quizzes").doc("quiz_1").collection("private").doc("answer_key").get()
  );

  // Admin CAN read secret answer key
  await assertSucceeds(
    adminDb.collection("quizzes").doc("quiz_1").collection("private").doc("answer_key").get()
  );

  // Student CANNOT forge score=100 or graded=true on create
  await assertFails(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_1`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_1",
      quizTitle: "Zero-Trust Midterm",
      selectedIndices: [1],
      status: "GRADED",
      score: 100,
      graded: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Valid student submission succeeds with score=0, graded=false, status=SUBMITTED
  await assertSucceeds(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_1`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_1",
      quizTitle: "Zero-Trust Midterm",
      selectedIndices: [1],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT modify their own grade or answers after submission
  await assertFails(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_1`).update({
      score: 100,
      graded: true,
      status: "GRADED",
      updatedAt: pastDate(500),
    })
  );

  // Admin grades the attempt cleanly
  await assertSucceeds(
    adminDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_1`).update({
      score: 100,
      graded: true,
      status: "GRADED",
      gradedBy: ADMIN_UID,
      updatedAt: pastDate(500),
    })
  );

  // Terminal state lock: Regular Admin cannot re-modify once GRADED
  await assertFails(
    adminDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_1`).update({
      score: 40,
      graded: true,
      status: "GRADED",
      gradedBy: ADMIN_UID,
      updatedAt: pastDate(200),
    })
  );
});

test("8. Audit logs are append-only and strictly immutable even for Admins and Super Admins", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("audit_logs").doc("log_001").set({
      actorUid: STUDENT_A,
      actorLabel: "Alice Student",
      action: "UNAUTHORIZED_ADMIN_ATTEMPT",
      severity: "HIGH",
      targetPath: "system_settings/global",
      details: "Blocked attempt to open Super Admin console",
      createdAt: pastDate(),
    })
  );

  // Student AND Regular Admin CANNOT read audit logs (Super Admin only)
  await assertFails(aliceDb.collection("audit_logs").get());
  await assertFails(adminDb.collection("audit_logs").get());

  // Only SuperAdmin can read, and NOBODY can update or delete
  await assertSucceeds(superDb.collection("audit_logs").get());
  await assertFails(
    adminDb.collection("audit_logs").doc("log_001").update({ details: "Erased" })
  );
  await assertFails(adminDb.collection("audit_logs").doc("log_001").delete());
  await assertFails(
    superDb.collection("audit_logs").doc("log_001").update({ details: "Erased" })
  );
  await assertFails(superDb.collection("audit_logs").doc("log_001").delete());
});

test("9. File upload validation, HTTPS-only URLs, ghost fields, and query alignment", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Reject executable MIME type and oversized file
  await assertFails(
    aliceDb
      .collection("users")
      .doc(STUDENT_A)
      .collection("files")
      .doc("bad_exe")
      .set({
        userId: STUDENT_A,
        originalName: "malware.exe",
        storedName: "uuid123.exe",
        mimeType: "application/x-msdownload",
        sizeBytes: 2048,
        sha256Hex: "a".repeat(64),
        status: "VERIFIED",
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(STUDENT_A)
      .collection("files")
      .doc("huge_pdf")
      .set({
        userId: STUDENT_A,
        originalName: "huge.pdf",
        storedName: "uuid123.pdf",
        mimeType: "application/pdf",
        sizeBytes: 10485760,
        sha256Hex: "b".repeat(64),
        status: "VERIFIED",
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );

  // Valid verified PDF metadata succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(STUDENT_A)
      .collection("files")
      .doc("valid_pdf")
      .set({
        userId: STUDENT_A,
        originalName: "lecture_notes.pdf",
        storedName: "safe_uuid_01.pdf",
        mimeType: "application/pdf",
        sizeBytes: 102400,
        sha256Hex: "c".repeat(64),
        status: "VERIFIED",
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );

  // Reject non-HTTPS course link (XSS / insecure HTTP)
  await assertFails(
    adminDb.collection("courses").doc("bad_link").set({
      title: "Bad Link Course",
      description: "Testing HTTPS guard",
      instructorId: ADMIN_UID,
      instructorName: "Dr. Carol",
      materialLink: "javascript:alert(1)",
      materialType: "PDF_LINK",
      academicYear: "ALL",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Reject ghost field on user update
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      displayName: "Alice",
      isVerified: true,
      updatedAt: pastDate(500),
    })
  );

  // Student year-filtered queries succeed, unfiltered fail
  await assertSucceeds(
    aliceDb
      .collection("courses")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertFails(aliceDb.collection("courses").where("published", "==", true).get());
  await assertFails(aliceDb.collection("courses").get());
  await assertSucceeds(
    aliceDb
      .collection("quizzes")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertFails(aliceDb.collection("quizzes").where("published", "==", true).get());
  await assertFails(aliceDb.collection("quizzes").get());
  await assertSucceeds(
    aliceDb.collection("quiz_attempts").where("userId", "==", STUDENT_A).get()
  );
  await assertFails(aliceDb.collection("quiz_attempts").get());
});

test("10. Super Admin manages settings & roles; duplicate quiz attempt & future timestamp fail", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  // Super Admin updates global zero-cost quota settings
  await assertSucceeds(
    superDb.collection("system_settings").doc("global").update({
      dailyAiLimitPerUser: 15,
      aiEnabled: false,
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(500),
    })
  );

  // Super Admin grants Admin role
  await assertSucceeds(
    superDb.collection("admins").doc(STUDENT_B).set({
      userId: STUDENT_B,
      email: "bob@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student submits quiz attempt once
  await assertSucceeds(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_1`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_1",
      quizTitle: "Zero-Trust Midterm",
      selectedIndices: [1],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Duplicate attempt with same deterministic ID fails (existing doc)
  await assertFails(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_1`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_1",
      quizTitle: "Zero-Trust Midterm",
      selectedIndices: [0],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Future timestamp tampered payload fails
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("11. Role protection RBAC: Only Super Admin can manage role_invites or assign/modify roles", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "admin@unicore.edu", email_verified: true })
    .firestore();
  const aliceDb = testEnv
    .authenticatedContext(STUDENT_A, { email: "alice@unicore.edu", email_verified: true })
    .firestore();

  // Regular Admin CANNOT create invites or assign/change roles
  await assertFails(
    adminDb.collection("role_invites").doc("new_student@unicore.edu").set({
      email: "new_student@unicore.edu",
      displayNameHint: "New Student",
      assignedRole: "STUDENT",
      invitedBy: ADMIN_UID,
      invitedByLabel: "Dr. Carol",
      status: "PENDING",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    adminDb.collection("users").doc(STUDENT_A).update({
      role: "DOCTOR",
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    adminDb.collection("users").doc(STUDENT_A).update({
      role: "ADMIN",
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT read/list invites or self-create with non-student role
  await assertFails(aliceDb.collection("role_invites").get());
  await assertFails(
    testEnv.authenticatedContext("sneaky_doc").firestore().collection("users").doc("sneaky_doc").set({
      userId: "sneaky_doc",
      displayName: "Sneaky Doctor",
      role: "DOCTOR",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-01",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Super Admin CAN create role_invites and update any user's role directly
  await assertSucceeds(
    superDb.collection("role_invites").doc("dr_tarek@unicore.edu").set({
      email: "dr_tarek@unicore.edu",
      displayNameHint: "Dr. Tarek",
      assignedRole: "ADMIN",
      invitedBy: SUPER_ADMIN_UID,
      invitedByLabel: "Super Admin",
      status: "PENDING",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    superDb.collection("admins").doc(STUDENT_B).set({
      userId: STUDENT_B,
      email: "bob@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_B).update({
      role: "ADMIN",
      updatedAt: pastDate(500),
    })
  );
});

test("12. Notifications RBAC: Admins send broadcasts/targeted alerts; Students read only ALL or own", async () => {
  await seedRolesAndBaseData();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_all_1").set({
      title: "Midterm Week",
      body: "Review CS101 Zero-Trust notes.",
      category: "COURSE",
      targetUid: "ALL",
      targetYear: "ALL",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      createdAt: pastDate(),
    })
  );

  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_bob_1").set({
      title: "Grade Published",
      body: "Your Midterm grade is ready.",
      category: "GRADE",
      targetUid: STUDENT_B,
      targetYear: "ALL",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      createdAt: pastDate(),
    })
  );

  // Student cannot create broadcast notification
  await assertFails(
    aliceDb.collection("notifications").doc("fake_notif").set({
      title: "Fake Alert",
      body: "Class canceled",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetYear: "ALL",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      createdAt: pastDate(),
    })
  );

  // Alice cannot read Bob's private grade notification directly or via unfiltered list
  await assertFails(aliceDb.collection("notifications").doc("notif_bob_1").get());
  await assertFails(aliceDb.collection("notifications").get());
  await assertFails(aliceDb.collection("notifications").where("targetUid", "==", "ALL").get());

  // Aligned queries succeed for Alice and Bob (split broadcast+year query & personal query)
  await assertSucceeds(
    aliceDb
      .collection("notifications")
      .where("targetUid", "==", "ALL")
      .where("targetYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("notifications").where("targetUid", "==", STUDENT_A).get()
  );
  await assertSucceeds(
    bobDb
      .collection("notifications")
      .where("targetUid", "==", "ALL")
      .where("targetYear", "in", ["ALL", "الفرقة الثانية"])
      .get()
  );
  await assertSucceeds(
    bobDb.collection("notifications").where("targetUid", "==", STUDENT_B).get()
  );
});

test("13. Course file chunks & Drive storage folders RBAC: SuperAdmin manages storage folders, Regular Admin & Students cannot modify", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  // Admin creates FILE course with attachment metadata & chunk
  await assertSucceeds(
    adminDb.collection("courses").doc("course_pdf_1").set({
      title: "Discrete Math Slides",
      description: "Lecture 1 PDF attached directly",
      instructorId: ADMIN_UID,
      instructorName: "Dr. Carol",
      materialType: "FILE",
      academicYear: "ALL",
      hasAttachment: true,
      attachmentName: "lecture1.pdf",
      attachmentMimeType: "application/pdf",
      attachmentSizeBytes: 102400,
      chunkCount: 1,
      attachmentSha256: "a".repeat(64),
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    adminDb.collection("courses").doc("course_pdf_1").collection("chunks").doc("0").set({
      chunkIndex: 0,
      data: "JVBERi0xLjQK",
      createdAt: pastDate(),
    })
  );

  // Student CAN read published course chunks in their year, CANNOT write/delete chunks
  await assertSucceeds(
    aliceDb.collection("courses").doc("course_pdf_1").collection("chunks").get()
  );
  await assertFails(
    aliceDb.collection("courses").doc("course_pdf_1").collection("chunks").doc("1").set({
      chunkIndex: 1,
      data: "AAAA",
      createdAt: pastDate(),
    })
  );

  // Regular Admin CANNOT create drive_folders (Super Admin only)
  await assertFails(
    adminDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").set({
      folderId: "1AbCdEfGhIjKlMnOp",
      title: "Admin Unauthorized Folder",
      folderUrl: "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOp",
      academicYear: "ALL",
      addedBy: ADMIN_UID,
      addedByName: "Dr. Carol",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Non-drive URLs rejected even for Super Admin
  await assertFails(
    superDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").set({
      folderId: "1AbCdEfGhIjKlMnOp",
      title: "Bad Non-Drive Host",
      folderUrl: "https://evil.example.com/folders/1AbCdEfGhIjKlMnOp",
      academicYear: "ALL",
      addedBy: SUPER_ADMIN_UID,
      addedByName: "Super Dave",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Super Admin CAN connect, update, and delete storage folder
  await assertSucceeds(
    superDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").set({
      folderId: "1AbCdEfGhIjKlMnOp",
      title: "NCT 1 Storage",
      folderUrl: "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOp",
      academicYear: "ALL",
      addedBy: SUPER_ADMIN_UID,
      addedByName: "Super Dave",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    superDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").update({
      title: "NCT 1 Updated",
      folderUrl: "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOp?usp=sharing",
      academicYear: "ALL",
      updatedAt: pastDate(100),
    })
  );

  // Regular Admin CANNOT update or delete Super Admin's storage folder
  await assertFails(
    adminDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").update({
      title: "Hijacked",
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    adminDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").delete()
  );

  // Student CAN query year-matched drive_folders for app sync, CANNOT create, update, or delete
  await assertSucceeds(
    aliceDb.collection("drive_folders").where("academicYear", "in", ["ALL", "الفرقة الأولى"]).get()
  );
  await assertFails(aliceDb.collection("drive_folders").get());
  await assertFails(
    aliceDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").delete()
  );

  // Super Admin CAN delete storage folder
  await assertSucceeds(
    superDb.collection("drive_folders").doc("1AbCdEfGhIjKlMnOp").delete()
  );
});

test("14. Super Admin can disable/re-enable accounts without deleting; disabled users are blocked from all collections", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  // Regular Admin CANNOT disable Student Alice
  await assertFails(
    adminDb.collection("users").doc(STUDENT_A).update({
      accountDisabled: true,
      updatedAt: pastDate(),
    })
  );

  // Student Alice CANNOT toggle her own accountDisabled status
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      accountDisabled: true,
      updatedAt: pastDate(),
    })
  );

  // Super Admin CANNOT disable themselves
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      displayName: "Super Dave",
      role: "SUPER_ADMIN",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-22",
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
  });
  await assertFails(
    superDb.collection("users").doc(SUPER_ADMIN_UID).update({
      accountDisabled: true,
      updatedAt: pastDate(),
    })
  );

  // Super Admin disables Student Alice
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_A).update({
      accountDisabled: true,
      updatedAt: pastDate(),
    })
  );

  // Disabled Alice can still read her own profile (to render Suspended banner)
  await assertSucceeds(aliceDb.collection("users").doc(STUDENT_A).get());

  // Disabled Alice is blocked from courses, drive folders, quizzes, attempts, and notifications
  await assertFails(
    aliceDb
      .collection("courses")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertFails(
    aliceDb.collection("drive_folders").where("academicYear", "in", ["ALL", "الفرقة الأولى"]).get()
  );
  await assertFails(
    aliceDb
      .collection("quizzes")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertFails(
    aliceDb
      .collection("notifications")
      .where("targetUid", "==", "ALL")
      .where("targetYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );

  // Super Admin re-enables Alice without losing her record
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_A).update({
      accountDisabled: false,
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("courses")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("drive_folders").where("academicYear", "in", ["ALL", "الفرقة الأولى"]).get()
  );
});

test("15. Support messaging RBAC: Students contact Admins only; Admins ONLY contact Super Admin", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();

  // Student Alice sends message to Admin
  await assertSucceeds(
    aliceDb.collection("support_messages").doc("msg_alice_1").set({
      channel: "STUDENT_TO_ADMIN",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      subject: "Need PDF clarification",
      body: "Can you re-upload slide 4?",
      status: "OPEN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT contact Super Admin directly via ADMIN_TO_SUPER channel
  await assertFails(
    aliceDb.collection("support_messages").doc("msg_alice_illegal").set({
      channel: "ADMIN_TO_SUPER",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      subject: "Bypass",
      body: "Trying to reach super admin",
      status: "OPEN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student Bob CANNOT read Alice's message
  await assertFails(bobDb.collection("support_messages").doc("msg_alice_1").get());

  // Admin CAN read and reply to Student Alice's message
  await assertSucceeds(
    adminDb.collection("support_messages").where("channel", "==", "STUDENT_TO_ADMIN").get()
  );
  await assertSucceeds(
    adminDb.collection("support_messages").doc("msg_alice_1").update({
      status: "REPLIED",
      replyText: "Slide 4 has been updated cleanly.",
      repliedByUid: ADMIN_UID,
      repliedByName: "Dr. Carol",
      updatedAt: pastDate(200),
    })
  );

  // Admin Carol sends ADMIN_TO_SUPER message to Super Admin
  await assertSucceeds(
    adminDb.collection("support_messages").doc("msg_admin_1").set({
      channel: "ADMIN_TO_SUPER",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      senderRole: "ADMIN",
      subject: "Quota increase request",
      body: "Need higher daily write cap for exam week.",
      status: "OPEN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT read Admin-to-SuperAdmin messages
  await assertFails(aliceDb.collection("support_messages").doc("msg_admin_1").get());

  // Regular Admin CANNOT reply to their own ADMIN_TO_SUPER ticket
  await assertFails(
    adminDb.collection("support_messages").doc("msg_admin_1").update({
      status: "REPLIED",
      replyText: "Self-approved",
      repliedByUid: ADMIN_UID,
      repliedByName: "Dr. Carol",
      updatedAt: pastDate(100),
    })
  );

  // Super Admin CAN read and reply to Admin Carol's message
  await assertSucceeds(superDb.collection("support_messages").get());
  await assertSucceeds(
    superDb.collection("support_messages").doc("msg_admin_1").update({
      status: "REPLIED",
      replyText: "Write cap raised to 250.",
      repliedByUid: SUPER_ADMIN_UID,
      repliedByName: "Super Dave",
      updatedAt: pastDate(50),
    })
  );
});

test("16. Academic Departments & Years RBAC: Only Admins and SuperAdmins can create/edit/delete departments", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();

  // Student CANNOT create a department
  await assertFails(
    aliceDb.collection("departments").doc("dept_re").set({
      name: "طاقة متجددة",
      years: ["الفرقة الأولى", "الفرقة الثانية"],
      createdBy: STUDENT_A,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Admin CAN create a department with study years
  await assertSucceeds(
    adminDb.collection("departments").doc("dept_re").set({
      name: "طاقة متجددة",
      years: ["الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة"],
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Active Student CAN read departments
  await assertSucceeds(aliceDb.collection("departments").get());

  // Student CANNOT edit or delete a department
  await assertFails(
    aliceDb.collection("departments").doc("dept_re").update({
      name: "Hacked Dept",
      updatedAt: pastDate(100),
    })
  );
  await assertFails(aliceDb.collection("departments").doc("dept_re").delete());

  // Super Admin CAN edit departments created by Admin
  await assertSucceeds(
    superDb.collection("departments").doc("dept_re").update({
      name: "هندسة الطاقة المتجددة",
      years: ["الفرقة الأولى", "الفرقة الثانية", "الفرقة الثالثة", "الفرقة الرابعة"],
      updatedAt: pastDate(100),
    })
  );

  // Admin CAN assign a course to a Department & Academic Year
  await assertSucceeds(
    adminDb.collection("courses").doc("course_cs101").update({
      departmentId: "dept_re",
      departmentName: "هندسة الطاقة المتجددة",
      academicYear: "الفرقة الأولى",
      updatedAt: pastDate(50),
    })
  );
});

test("17. Flexible Super Admin grants, manual super_admin role recognition, and self-promotion block", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A, { email: "alice@unicore.edu", email_verified: true }).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();

  // Student CANNOT self-assign super_admin or SUPER_ADMIN
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      role: "super_admin",
      updatedAt: pastDate(100),
    })
  );

  // Existing Super Admin can invite a new SUPER_ADMIN
  await assertSucceeds(
    superDb.collection("role_invites").doc("newsuper@unicore.edu").set({
      email: "newsuper@unicore.edu",
      displayNameHint: "New Super",
      assignedRole: "SUPER_ADMIN",
      invitedBy: SUPER_ADMIN_UID,
      invitedByLabel: "Super Dave",
      status: "PENDING",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Invited user CANNOT self-assign super_admins or create a SUPER_ADMIN profile directly;
  // only an existing Super Admin can assign elevated roles
  const newSuperDb = testEnv.authenticatedContext("new_super_uid", {
    email: "newsuper@unicore.edu",
    email_verified: true,
  }).firestore();

  await assertFails(
    newSuperDb.collection("super_admins").doc("new_super_uid").set({
      userId: "new_super_uid",
      email: "newsuper@unicore.edu",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    newSuperDb.collection("users").doc("new_super_uid").set({
      userId: "new_super_uid",
      displayName: "New Super",
      role: "SUPER_ADMIN",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-27",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    superDb.collection("super_admins").doc("new_super_uid").set({
      userId: "new_super_uid",
      email: "newsuper@unicore.edu",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    superDb.collection("users").doc("new_super_uid").set({
      userId: "new_super_uid",
      displayName: "New Super",
      role: "SUPER_ADMIN",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-27",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Manual Firestore Console `role: "super_admin"` on users doc grants Super Admin powers
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc("console_super").set({
      userId: "console_super",
      displayName: "Console Super",
      role: "super_admin",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-27",
      createdAt: pastDate(20000),
      updatedAt: pastDate(20000),
    });
  });
  const consoleSuperDb = testEnv.authenticatedContext("console_super").firestore();
  await assertSucceeds(consoleSuperDb.collection("audit_logs").get());
  await assertSucceeds(
    consoleSuperDb.collection("system_settings").doc("global").update({
      tutorialVideoUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
      tutorialVideoTitle: "UniCore Guide",
      updatedBy: "console_super",
      updatedAt: pastDate(100),
    })
  );
});

test("18. User onboarding placement (Year & Section), favorites, and completed assignments", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_A).update({
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      placementCompleted: true,
      favoriteCourseIds: ["course_cs101"],
      completedAssignmentIds: ["assign_1"],
      classroomConnected: true,
      updatedAt: pastDate(100),
    })
  );

  // Bob CANNOT alter Alice's placement or favorites
  await assertFails(
    bobDb.collection("users").doc(STUDENT_A).update({
      academicYear: "الفرقة الرابعة",
      updatedAt: pastDate(50),
    })
  );
});

test("19. Assignments ('اللي عليا') & Google Classroom isolation rules", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Admin publishes shared assignment
  await assertSucceeds(
    adminDb.collection("assignments").doc("assign_shared").set({
      title: "Circuit Analysis Lab 1",
      description: "Solve problems 1-5",
      courseId: "course_cs101",
      courseTitle: "Circuits",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      dueAtMillis: Date.now() + 86400000,
      sourceType: "APP",
      ownerUid: "ALL",
      published: true,
      createdBy: ADMIN_UID,
      createdByName: "Dr. Carol",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT publish shared 'ALL' assignment
  await assertFails(
    aliceDb.collection("assignments").doc("assign_fake_all").set({
      title: "Fake Assignment",
      description: "Not allowed",
      dueAtMillis: Date.now() + 86400000,
      sourceType: "APP",
      ownerUid: "ALL",
      published: true,
      createdBy: STUDENT_A,
      createdByName: "Alice Student",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CAN import personal Google Classroom assignment scoped to own UID
  await assertSucceeds(
    aliceDb.collection("assignments").doc("assign_gc_alice").set({
      title: "GC Homework",
      description: "Synced from Classroom",
      academicYear: "الفرقة الأولى",
      dueAtMillis: Date.now() + 172800000,
      classroomLink: "https://classroom.google.com/c/123",
      sourceType: "CLASSROOM",
      ownerUid: STUDENT_A,
      published: true,
      createdBy: STUDENT_A,
      createdByName: "Alice Student",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Alice aligned split queries succeed; Bob cannot read Alice's personal Classroom assignment or Year 1 shared assignment
  await assertSucceeds(
    aliceDb
      .collection("assignments")
      .where("ownerUid", "==", "ALL")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("assignments").where("ownerUid", "==", STUDENT_A).get()
  );
  await assertFails(bobDb.collection("assignments").doc("assign_gc_alice").get());
  await assertFails(bobDb.collection("assignments").doc("assign_shared").get());
  await assertFails(bobDb.collection("assignments").where("ownerUid", "==", STUDENT_A).get());
});

test("20. Schedule items, Zoom sessions, Instructions, and Course lecture videos RBAC", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("courses").doc("course_cs101").update({
      sectionName: "سيكشن 1",
      videoUrl: "https://www.youtube.com/watch?v=abc12345",
      videoTitle: "Lecture 1 Video",
      updatedAt: pastDate(100),
    })
  );

  await assertSucceeds(
    adminDb.collection("schedule_items").doc("sched_1").set({
      title: "Power Systems Lecture",
      itemType: "LECTURE",
      dayOfWeek: 0,
      startTimeText: "09:00",
      endTimeText: "11:00",
      locationOrMode: "Hall A",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      videoUrl: "https://www.youtube.com/watch?v=abc12345",
      published: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    adminDb.collection("zoom_sessions").doc("zoom_1").set({
      title: "Live Revision",
      topic: "Midterm Q&A",
      zoomUrl: "https://zoom.us/j/1234567890",
      scheduledAtMillis: Date.now() + 3600000,
      durationMinutes: 60,
      hostName: "Dr. Carol",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      published: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    adminDb.collection("instructions").doc("inst_1").set({
      title: "Exam Rules",
      body: "Bring student ID to all midterm halls.",
      priority: "PINNED",
      academicYear: "ALL",
      sectionName: "ALL",
      published: true,
      createdBy: ADMIN_UID,
      createdByName: "Dr. Carol",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Active student can query published collections matching their academicYear + ALL
  await assertSucceeds(
    aliceDb
      .collection("schedule_items")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("zoom_sessions")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("instructions")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الأولى"])
      .get()
  );

  // Student cannot write or delete schedule/zoom/instructions
  await assertFails(aliceDb.collection("schedule_items").doc("sched_1").delete());
  await assertFails(aliceDb.collection("zoom_sessions").doc("zoom_1").delete());
  await assertFails(aliceDb.collection("instructions").doc("inst_1").delete());
});

test("21. Section messages RBAC: Students post MESSAGE unpinned; Admins post pinned NOTICE", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Student cannot post pinned NOTICE or impersonate ADMIN
  await assertFails(
    aliceDb.collection("section_messages").doc("sec_bad").set({
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      messageType: "NOTICE",
      isPinned: true,
      text: "Fake notice",
      createdAt: pastDate(),
    })
  );

  // Student posts valid section MESSAGE in own academicYear
  await assertSucceeds(
    aliceDb.collection("section_messages").doc("sec_alice_1").set({
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      messageType: "MESSAGE",
      isPinned: false,
      text: "Hello Section 1 classmates!",
      createdAt: pastDate(),
    })
  );

  // Alice cannot post in Year 2 (Bob's year)
  await assertFails(
    aliceDb.collection("section_messages").doc("sec_cross_year").set({
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الثانية",
      sectionName: "سيكشن 2",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      messageType: "MESSAGE",
      isPinned: false,
      text: "Cross year spam",
      createdAt: pastDate(),
    })
  );

  // Same-year different section is strictly blocked for both writes and reads
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(STUDENT_B).update({
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      updatedAt: pastDate(100),
    });
  });

  await assertFails(
    aliceDb.collection("section_messages").doc("sec_cross_section").set({
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      messageType: "MESSAGE",
      isPinned: false,
      text: "Cross section leak",
      createdAt: pastDate(),
    })
  );

  // Admin posts pinned NOTICE for Alice's Section 1 and another for Bob's Section 2
  await assertSucceeds(
    adminDb.collection("section_messages").doc("sec_admin_1").set({
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      sectionKey: "sec_1",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      senderRole: "ADMIN",
      messageType: "NOTICE",
      isPinned: true,
      text: "Lab moved to Room 204.",
      createdAt: pastDate(),
    })
  );

  // Alice can query ONLY Year 1 + Section 1; querying without section filter or querying Section 2 fails
  await assertSucceeds(
    aliceDb
      .collection("section_messages")
      .where("academicYear", "==", "الفرقة الأولى")
      .where("sectionName", "==", "سيكشن 1")
      .get()
  );
  await assertFails(
    aliceDb.collection("section_messages").where("academicYear", "==", "الفرقة الأولى").get()
  );
  await assertFails(
    aliceDb
      .collection("section_messages")
      .where("academicYear", "==", "الفرقة الأولى")
      .where("sectionName", "==", "سيكشن 2")
      .get()
  );
  await assertFails(
    bobDb
      .collection("section_messages")
      .where("academicYear", "==", "الفرقة الأولى")
      .where("sectionName", "==", "سيكشن 1")
      .get()
  );
  await assertSucceeds(
    bobDb
      .collection("section_messages")
      .where("academicYear", "==", "الفرقة الأولى")
      .where("sectionName", "==", "سيكشن 2")
      .get()
  );

  // Bob cannot delete Alice's message; Admin can delete any message
  await assertFails(bobDb.collection("section_messages").doc("sec_alice_1").delete());
  await assertSucceeds(adminDb.collection("section_messages").doc("sec_alice_1").delete());
});

test("22. Strict Year Isolation across courses, quizzes, attempts, drive folders, schedule, zoom, instructions, and targeted notifications", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore(); // الفرقة الأولى
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();   // الفرقة الثانية
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();

  // Year 2 exclusive items
  await assertSucceeds(
    adminDb.collection("courses").doc("course_y2").set({
      title: "Year 2 Control Systems",
      description: "Year 2 only",
      instructorId: ADMIN_UID,
      instructorName: "Dr. Carol",
      materialType: "NOTES",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الثانية",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("courses").doc("course_y2").collection("chunks").doc("0").set({
      chunkIndex: 0,
      data: "JVBERi0xLjQK",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("quizzes").doc("quiz_y2").set({
      courseId: "course_y2",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الثانية",
      sectionName: "سيكشن 2",
      title: "Year 2 Control Quiz",
      durationMinutes: 20,
      questionPrompts: ["Gain margin unit?"],
      optionBlocks: ["dB|Hz|Volt|Ohm"],
      published: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("quizzes").doc("quiz_y2").collection("assets").doc("0").set({
      chunkIndex: 0,
      data: "iVBORw0KGgo=",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    superDb.collection("drive_folders").doc("2XyZaBcDeFgHiJkLm").set({
      folderId: "2XyZaBcDeFgHiJkLm",
      title: "Year 2 Drive",
      folderUrl: "https://drive.google.com/drive/folders/2XyZaBcDeFgHiJkLm",
      academicYear: "الفرقة الثانية",
      addedBy: SUPER_ADMIN_UID,
      addedByName: "Super Dave",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("schedule_items").doc("sched_y2").set({
      title: "Year 2 Lab",
      itemType: "SECTION",
      dayOfWeek: 1,
      startTimeText: "10:00",
      endTimeText: "12:00",
      locationOrMode: "Lab 3",
      academicYear: "الفرقة الثانية",
      sectionName: "سيكشن 2",
      published: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("zoom_sessions").doc("zoom_y2").set({
      title: "Year 2 Zoom",
      zoomUrl: "https://zoom.us/j/9988776655",
      scheduledAtMillis: Date.now() + 3600000,
      durationMinutes: 45,
      hostName: "Dr. Carol",
      academicYear: "الفرقة الثانية",
      published: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("instructions").doc("inst_y2").set({
      title: "Year 2 Notice",
      body: "Year 2 lab report due Thursday.",
      priority: "IMPORTANT",
      academicYear: "الفرقة الثانية",
      published: true,
      createdBy: ADMIN_UID,
      createdByName: "Dr. Carol",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_y2").set({
      title: "Year 2 Assignment",
      body: "Only for Year 2 students.",
      category: "ASSIGNMENT",
      targetUid: "ALL",
      targetDepartmentName: "طاقة متجددة",
      targetYear: "الفرقة الثانية",
      targetSection: "سيكشن 2",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      createdAt: pastDate(),
    })
  );

  // Alice (Year 1) is strictly blocked from reading ANY Year 2 resource or querying Year 2
  await assertFails(aliceDb.collection("courses").doc("course_y2").get());
  await assertFails(aliceDb.collection("courses").doc("course_y2").collection("chunks").get());
  await assertFails(aliceDb.collection("quizzes").doc("quiz_y2").get());
  await assertFails(aliceDb.collection("quizzes").doc("quiz_y2").collection("assets").get());
  await assertFails(aliceDb.collection("drive_folders").doc("2XyZaBcDeFgHiJkLm").get());
  await assertFails(aliceDb.collection("schedule_items").doc("sched_y2").get());
  await assertFails(aliceDb.collection("zoom_sessions").doc("zoom_y2").get());
  await assertFails(aliceDb.collection("instructions").doc("inst_y2").get());
  await assertFails(aliceDb.collection("notifications").doc("notif_y2").get());
  await assertFails(
    aliceDb
      .collection("quizzes")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الثانية"])
      .get()
  );
  await assertFails(
    aliceDb
      .collection("notifications")
      .where("targetUid", "==", "ALL")
      .where("targetYear", "in", ["ALL", "الفرقة الثانية"])
      .get()
  );

  // Alice cannot even submit a quiz attempt for Year 2 quiz
  await assertFails(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_y2`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_y2",
      quizTitle: "Year 2 Control Quiz",
      selectedIndices: [0],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Bob (Year 2) CAN read Year 2 resources and Year 2 targeted notifications via aligned queries
  await assertSucceeds(bobDb.collection("courses").doc("course_y2").get());
  await assertSucceeds(bobDb.collection("quizzes").doc("quiz_y2").get());
  await assertSucceeds(bobDb.collection("quizzes").doc("quiz_y2").collection("assets").get());
  await assertSucceeds(bobDb.collection("notifications").doc("notif_y2").get());
  await assertSucceeds(
    bobDb
      .collection("quizzes")
      .where("published", "==", true)
      .where("academicYear", "in", ["ALL", "الفرقة الثانية"])
      .get()
  );
  await assertSucceeds(
    bobDb
      .collection("notifications")
      .where("targetUid", "==", "ALL")
      .where("targetYear", "in", ["ALL", "الفرقة الثانية"])
      .get()
  );
});

test("23. Placement lock after first selection, Super Admin delete on notifications & messages, and section chat room isolation", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();

  // First-time placement succeeds for Alice
  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_A).update({
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      placementCompleted: true,
      updatedAt: pastDate(100),
    })
  );

  // Alice CANNOT alter her department, academicYear, or sectionName once locked
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      academicYear: "الفرقة الثانية",
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      sectionName: "سيكشن 2",
      updatedAt: pastDate(50),
    })
  );
  // Alice CAN still update her favorite courses and completed assignments
  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_A).update({
      favoriteCourseIds: ["course_cs101"],
      updatedAt: pastDate(40),
    })
  );
  // Super Admin CAN adjust Alice's placement if needed
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_A).update({
      sectionName: "سيكشن 3",
      updatedAt: pastDate(30),
    })
  );

  // Seed a notification and support message
  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_del_test").set({
      title: "Delete Check",
      body: "Notification for deletion check",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetYear: "ALL",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("support_messages").doc("msg_del_test").set({
      channel: "STUDENT_TO_ADMIN",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      subject: "Help Needed",
      body: "Testing delete permissions",
      status: "OPEN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student & Admin CANNOT delete notifications or support messages
  await assertFails(aliceDb.collection("notifications").doc("notif_del_test").delete());
  await assertFails(adminDb.collection("notifications").doc("notif_del_test").delete());
  await assertFails(aliceDb.collection("support_messages").doc("msg_del_test").delete());
  await assertFails(adminDb.collection("support_messages").doc("msg_del_test").delete());

  // Super Admin CAN delete both notifications & support messages
  await assertSucceeds(superDb.collection("notifications").doc("notif_del_test").delete());
  await assertSucceeds(superDb.collection("support_messages").doc("msg_del_test").delete());

  // Set Bob to Year 1 / Section 2
  await assertSucceeds(
    bobDb.collection("users").doc(STUDENT_B).update({
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      placementCompleted: true,
      updatedAt: pastDate(100),
    })
  );

  // Students CANNOT access Department Rooms / General chat_rooms ("شات الطلاب والتخصصات") at all
  await assertFails(
    aliceDb.collection("chat_rooms").doc("general").collection("messages").doc("chat_gen_1").set({
      roomId: "general",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 3",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      text: "Hello general",
      createdAt: pastDate(),
    })
  );
  await assertFails(
    aliceDb.collection("chat_rooms").doc("dept_re_y_0_s_sec2").collection("messages").doc("chat_sec2_1").set({
      roomId: "dept_re_y_0_s_sec2",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      senderRole: "STUDENT",
      text: "Sneaking into section 2",
      createdAt: pastDate(),
    })
  );
  await assertFails(
    bobDb.collection("chat_rooms").doc("dept_re_y_0_s_sec2").collection("messages").doc("chat_sec2_student").set({
      roomId: "dept_re_y_0_s_sec2",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      senderUid: STUDENT_B,
      senderName: "Bob Student",
      senderRole: "STUDENT",
      text: "Student blocked from chat_rooms!",
      createdAt: pastDate(),
    })
  );
  await assertFails(
    bobDb
      .collection("chat_rooms")
      .doc("dept_re_y_0_s_sec2")
      .collection("messages")
      .where("academicYear", "==", "الفرقة الأولى")
      .where("sectionName", "==", "سيكشن 2")
      .get()
  );
  await assertFails(bobDb.collection("chat_rooms").doc("dept_re_y_0_s_sec2").collection("messages").get());
  await assertFails(aliceDb.collection("chat_rooms").doc("dept_re_y_0_s_sec2").collection("messages").get());

  // Staff (Admin & Super Admin) retain full chat_rooms moderation and posting access
  await assertSucceeds(
    adminDb.collection("chat_rooms").doc("dept_re_y_0_s_sec2").collection("messages").doc("chat_sec2_admin").set({
      roomId: "dept_re_y_0_s_sec2",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      senderRole: "ADMIN",
      text: "Staff room check",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(adminDb.collection("chat_rooms").doc("dept_re_y_0_s_sec2").collection("messages").get());
  await assertSucceeds(
    superDb.collection("chat_rooms").doc("dept_re_y_0_s_sec2").collection("messages").doc("chat_sec2_admin").delete()
  );
});

test("24. Doctor role assigned strictly by Super Admin, scoped teaching permissions, governance isolation, and student progress tracking", async () => {
  await seedRolesAndBaseData();
  const DOCTOR_UID = "doctor_omar";
  const DOCTOR_EMAIL = "omar.doctor@unicore.edu";
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  const doctorDb = testEnv
    .authenticatedContext(DOCTOR_UID, { email: DOCTOR_EMAIL, email_verified: true })
    .firestore();

  // Regular Admin CANNOT invite or assign DOCTOR role
  await assertFails(
    adminDb.collection("role_invites").doc(DOCTOR_EMAIL).set({
      email: DOCTOR_EMAIL,
      displayNameHint: "Dr. Omar",
      assignedRole: "DOCTOR",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      invitedBy: ADMIN_UID,
      invitedByLabel: "Dr. Carol",
      status: "PENDING",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    adminDb.collection("doctors").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      email: DOCTOR_EMAIL,
      grantedBy: ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // User self-creates with student role only; Super Admin promotes to DOCTOR
  await assertSucceeds(
    doctorDb.collection("users").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      displayName: "Dr. Omar",
      role: "student",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-30",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    doctorDb.collection("users").doc(DOCTOR_UID).update({
      role: "doctor",
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    superDb.collection("doctors").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      email: DOCTOR_EMAIL,
      grantedBy: SUPER_ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    superDb.collection("users").doc(DOCTOR_UID).update({
      role: "DOCTOR",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      updatedAt: pastDate(100),
    })
  );

  // Doctor CANNOT self-expand assignedYears or change own role on /users or /doctors
  await assertFails(
    doctorDb.collection("users").doc(DOCTOR_UID).update({
      assignedYears: ["الفرقة الأولى", "الفرقة الثانية"],
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    doctorDb.collection("users").doc(DOCTOR_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    doctorDb.collection("doctors").doc(DOCTOR_UID).update({
      assignedYears: ["الفرقة الأولى", "الفرقة الثانية"],
      updatedAt: pastDate(100),
    })
  );

  // Regular Admin CANNOT edit Doctor scopes; Super Admin CAN update Doctor's scope
  await assertFails(
    adminDb.collection("doctors").doc(DOCTOR_UID).update({
      assignedCourseIds: ["course_y1_doc"],
      grantedBy: ADMIN_UID,
      updatedAt: pastDate(90),
    })
  );
  await assertSucceeds(
    superDb.collection("doctors").doc(DOCTOR_UID).update({
      assignedCourseIds: ["course_y1_doc"],
      grantedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(90),
    })
  );

  // Doctor CAN create & update a Course in their assigned Year (الفرقة الأولى)
  await assertSucceeds(
    doctorDb.collection("courses").doc("course_y1_doc").set({
      title: "Solar Thermal Lab",
      description: "Year 1 solar collectors lecture",
      instructorId: DOCTOR_UID,
      instructorName: "Dr. Omar",
      materialType: "NOTES",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Doctor CANNOT create a Course in Year 2 (outside assignedYears/assignedDepartmentIds)
  await assertFails(
    doctorDb.collection("courses").doc("course_y2_forbidden").set({
      title: "Year 2 Secret Course",
      description: "Outside doctor scope",
      instructorId: DOCTOR_UID,
      instructorName: "Dr. Omar",
      materialType: "NOTES",
      academicYear: "الفرقة الثانية",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Doctor CAN manage assignment, zoom, instruction, schedule, and quiz in assigned Year 1
  await assertSucceeds(
    doctorDb.collection("assignments").doc("assign_y1_doc").set({
      title: "Week 1 Report",
      description: "Submit PDF report",
      courseId: "course_y1_doc",
      courseTitle: "Solar Thermal Lab",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      dueAtMillis: Date.now() + 86400000,
      sourceType: "APP",
      ownerUid: "ALL",
      published: true,
      createdBy: DOCTOR_UID,
      createdByName: "Dr. Omar",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    doctorDb.collection("assignments").doc("assign_y2_forbidden").set({
      title: "Year 2 Report",
      description: "Not assigned",
      academicYear: "الفرقة الثانية",
      dueAtMillis: Date.now() + 86400000,
      sourceType: "APP",
      ownerUid: "ALL",
      published: true,
      createdBy: DOCTOR_UID,
      createdByName: "Dr. Omar",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    doctorDb.collection("zoom_sessions").doc("zoom_y1_doc").set({
      title: "Office Hours Y1",
      zoomUrl: "https://zoom.us/j/123456789",
      scheduledAtMillis: Date.now() + 3600000,
      durationMinutes: 45,
      hostName: "Dr. Omar",
      departmentId: "dept_re",
      academicYear: "الفرقة الأولى",
      courseId: "course_y1_doc",
      published: true,
      createdBy: DOCTOR_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  await assertSucceeds(
    doctorDb.collection("quizzes").doc("quiz_y1_doc").set({
      courseId: "course_y1_doc",
      departmentId: "dept_re",
      academicYear: "الفرقة الأولى",
      title: "Solar Basics Quiz",
      durationMinutes: 15,
      questionPrompts: ["Collector efficiency unit?"],
      optionBlocks: ["Percent|Watt|Volt|Joule"],
      published: true,
      createdBy: DOCTOR_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    doctorDb.collection("quizzes").doc("quiz_y1_doc").collection("private").doc("answer_key").set({
      quizId: "quiz_y1_doc",
      correctIndices: [0],
      passingScore: 60,
      updatedBy: DOCTOR_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Doctor CANNOT write Admin governance collections or delete notifications
  await assertFails(
    doctorDb.collection("departments").doc("dept_illegal").set({
      name: "Illegal Dept",
      years: ["الفرقة الأولى"],
      createdBy: DOCTOR_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    doctorDb.collection("system_settings").doc("global").update({
      dailyAiLimitPerUser: 99,
      updatedBy: DOCTOR_UID,
      updatedAt: pastDate(),
    })
  );
  await assertFails(doctorDb.collection("audit_logs").get());

  // Doctor CAN view Students directory & quiz attempts, while Students remain blocked from peers
  await assertSucceeds(doctorDb.collection("users").get());
  await assertSucceeds(doctorDb.collection("quiz_attempts").get());
  await assertFails(aliceDb.collection("users").doc(STUDENT_B).get());
  await assertFails(aliceDb.collection("users").get());

  // Student Alice CAN update watchedLectureIds & lastActiveAtMillis on her own profile
  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_A).update({
      watchedLectureIds: ["course_y1_doc"],
      lastActiveAtMillis: Date.now(),
      updatedAt: pastDate(50),
    })
  );
  // Alice submits quiz_y1_doc and Doctor CAN grade it, while Doctor CANNOT grade Year 2 quiz_1
  await assertSucceeds(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_y1_doc`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_y1_doc",
      quizTitle: "Solar Basics Quiz",
      selectedIndices: [0],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    doctorDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_y1_doc`).update({
      score: 100,
      graded: true,
      status: "GRADED",
      gradedBy: DOCTOR_UID,
      updatedAt: pastDate(20),
    })
  );

  // Seed Year 2 attempt by Bob — Doctor CANNOT grade outside scope
  await assertSucceeds(
    adminDb.collection("quizzes").doc("quiz_y2_locked").set({
      courseId: "course_cs101",
      academicYear: "الفرقة الثانية",
      title: "Year 2 Locked",
      durationMinutes: 10,
      questionPrompts: ["Q1?"],
      optionBlocks: ["A|B"],
      published: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    bobDb.collection("quiz_attempts").doc(`${STUDENT_B}_quiz_y2_locked`).set({
      userId: STUDENT_B,
      studentName: "Bob Student",
      quizId: "quiz_y2_locked",
      quizTitle: "Year 2 Locked",
      selectedIndices: [0],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    doctorDb.collection("quiz_attempts").doc(`${STUDENT_B}_quiz_y2_locked`).update({
      score: 100,
      graded: true,
      status: "GRADED",
      gradedBy: DOCTOR_UID,
      updatedAt: pastDate(10),
    })
  );

  // Doctor CAN send STUDENT_TO_ADMIN support ticket and CANNOT send ADMIN_TO_SUPER
  await assertSucceeds(
    doctorDb.collection("support_messages").doc("doc_ticket_1").set({
      channel: "STUDENT_TO_ADMIN",
      senderUid: DOCTOR_UID,
      senderName: "Dr. Omar",
      senderRole: "DOCTOR",
      subject: "Need dept update",
      body: "Please add Year 3 course permission.",
      status: "OPEN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    doctorDb.collection("support_messages").doc("doc_ticket_illegal").set({
      channel: "ADMIN_TO_SUPER",
      senderUid: DOCTOR_UID,
      senderName: "Dr. Omar",
      senderRole: "ADMIN",
      subject: "Spoof",
      body: "Should fail.",
      status: "OPEN",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Regular Admin CANNOT promote/demote Bob; Super Admin CAN promote Bob (STUDENT -> DOCTOR) and demote back
  await assertFails(
    adminDb.collection("doctors").doc(STUDENT_B).set({
      userId: STUDENT_B,
      email: "bob@unicore.edu",
      grantedBy: ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    adminDb.collection("users").doc(STUDENT_B).update({
      role: "DOCTOR",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      updatedAt: pastDate(5),
    })
  );
  await assertSucceeds(
    superDb.collection("doctors").doc(STUDENT_B).set({
      userId: STUDENT_B,
      email: "bob@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_B).update({
      role: "DOCTOR",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: [],
      updatedAt: pastDate(5),
    })
  );
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_B).update({
      role: "DOCTOR",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الثانية"],
      assignedCourseIds: [],
      updatedAt: pastDate(4),
    })
  );
  await assertSucceeds(superDb.collection("doctors").doc(STUDENT_B).delete());
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_B).update({
      role: "STUDENT",
      assignedDepartmentIds: [],
      assignedYears: [],
      assignedCourseIds: [],
      updatedAt: pastDate(3),
    })
  );
});

test("25. Students cannot submit quiz_attempts for unpublished draft quizzes", async () => {
  await seedRolesAndBaseData();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("quizzes").doc("quiz_draft_1").set({
      courseId: "course_cs101",
      academicYear: "الفرقة الأولى",
      title: "Draft Quiz",
      durationMinutes: 15,
      questionPrompts: ["Q1?"],
      optionBlocks: ["A|B"],
      published: false,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT submit an attempt for an unpublished draft quiz
  await assertFails(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_draft_1`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_draft_1",
      quizTitle: "Draft Quiz",
      selectedIndices: [0],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Once Admin publishes the quiz, Student CAN submit an attempt
  await assertSucceeds(
    adminDb.collection("quizzes").doc("quiz_draft_1").update({
      published: true,
      updatedAt: pastDate(2),
    })
  );
  await assertSucceeds(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_draft_1`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_draft_1",
      quizTitle: "Draft Quiz",
      selectedIndices: [0],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("26. Live Lectures (Jitsi rooms) & attendance enforce super_admin, admin, doctor, and student live-join gates", async () => {
  await seedRolesAndBaseData();
  const DOCTOR_UID = "doctor_omar";
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const doctorDb = testEnv.authenticatedContext(DOCTOR_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(15000);
    await db.collection("users").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      displayName: "Dr. Omar",
      role: "DOCTOR",
      academicYear: "الفرقة الأولى",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-22",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("doctors").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      email: "omar@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Doctor CAN create Year 1 scheduled lecture with valid Jitsi roomName
  await assertSucceeds(
    doctorDb.collection("lectures").doc("lec_y1_1").set({
      title: "Thermodynamics Live",
      courseName: "Solar Thermal Lab",
      courseId: "course_y1_doc",
      doctorId: DOCTOR_UID,
      doctorName: "Dr. Omar",
      year: "الفرقة الأولى",
      academicYear: "الفرقة الأولى",
      section: "سيكشن 1",
      sectionName: "سيكشن 1",
      departmentId: "dept_re",
      scheduledAt: Date.now() + 3600000,
      durationMinutes: 60,
      status: "scheduled",
      roomName: "unicore-lec-y1-1",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Doctor CANNOT create a lecture outside their assigned year
  await assertFails(
    doctorDb.collection("lectures").doc("lec_y2_forbidden").set({
      title: "Year 2 Lecture",
      courseName: "Advanced Bio",
      doctorId: DOCTOR_UID,
      doctorName: "Dr. Omar",
      year: "الفرقة الثانية",
      academicYear: "الفرقة الثانية",
      section: "سيكشن 2",
      scheduledAt: Date.now() + 3600000,
      status: "scheduled",
      roomName: "unicore-lec-y2-bad",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT create/delete lectures or log attendance before status == 'live'
  await assertFails(
    aliceDb.collection("lectures").doc("lec_student_bad").set({
      title: "Fake Live",
      courseName: "Hack",
      doctorId: STUDENT_A,
      doctorName: "Alice Student",
      year: "الفرقة الأولى",
      section: "سيكشن 1",
      scheduledAt: Date.now(),
      status: "live",
      roomName: "unicore-fake-room",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    aliceDb.collection("lectures").doc("lec_y1_1").collection("attendance").doc(STUDENT_A).set({
      userId: STUDENT_A,
      lectureId: "lec_y1_1",
      studentName: "Alice Student",
      courseId: "course_y1_doc",
      courseName: "Solar Thermal Lab",
      doctorId: DOCTOR_UID,
      year: "الفرقة الأولى",
      section: "سيكشن 1",
      joinedAtMillis: Date.now(),
    })
  );

  // Doctor starts lecture -> 'live' and can regenerate a safe Jitsi roomName
  await assertSucceeds(
    doctorDb.collection("lectures").doc("lec_y1_1").update({
      status: "live",
      roomName: "unicore-restarted-room-901",
      updatedAt: pastDate(50),
    })
  );
  // Student cannot tamper with roomName
  await assertFails(
    aliceDb.collection("lectures").doc("lec_y1_1").update({
      roomName: "unicore-hijacked-room",
      updatedAt: pastDate(49),
    })
  );

  // Alice (Year 1) CAN read & join attendance while 'live'; Bob (Year 2) CANNOT read or join
  await assertSucceeds(aliceDb.collection("lectures").doc("lec_y1_1").get());
  await assertFails(bobDb.collection("lectures").doc("lec_y1_1").get());
  await assertSucceeds(
    aliceDb.collection("lectures").doc("lec_y1_1").collection("attendance").doc(STUDENT_A).set({
      userId: STUDENT_A,
      lectureId: "lec_y1_1",
      studentName: "Alice Student",
      courseId: "course_y1_doc",
      courseName: "Solar Thermal Lab",
      doctorId: DOCTOR_UID,
      year: "الفرقة الأولى",
      section: "سيكشن 1",
      joinedAtMillis: Date.now(),
    })
  );
  await assertFails(
    bobDb.collection("lectures").doc("lec_y1_1").collection("attendance").doc(STUDENT_B).set({
      userId: STUDENT_B,
      lectureId: "lec_y1_1",
      studentName: "Bob Student",
      joinedAtMillis: Date.now(),
    })
  );

  // Admin can end any lecture; Super Admin has unrestricted control (reassign doctor, restart, delete)
  await assertSucceeds(
    adminDb.collection("lectures").doc("lec_y1_1").update({
      status: "ended",
      updatedAt: pastDate(20),
    })
  );
  await assertSucceeds(
    superDb.collection("lectures").doc("lec_y1_1").update({
      status: "live",
      updatedAt: pastDate(10),
    })
  );
  await assertSucceeds(superDb.collection("lectures").doc("lec_y1_1").delete());
});

test("27. Built-in Assignments & Submissions enforce student submission + doctor-scoped grading", async () => {
  await seedRolesAndBaseData();
  const DOCTOR_UID = "doctor_omar";
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const doctorDb = testEnv.authenticatedContext(DOCTOR_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(15000);
    await db.collection("users").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      displayName: "Dr. Omar",
      role: "DOCTOR",
      academicYear: "الفرقة الأولى",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-11-22",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("doctors").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      email: "omar@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("assignments").doc("assign_y1_builtin").set({
      title: "Circuit Analysis Report",
      description: "Upload summary and notes.",
      courseId: "course_y1_doc",
      courseTitle: "Solar Thermal Lab",
      departmentId: "dept_re",
      academicYear: "الفرقة الأولى",
      dueAtMillis: Date.now() + 86400000,
      maxPoints: 20,
      attachmentName: "template.pdf",
      attachmentMimeType: "application/pdf",
      attachmentBase64: "JVBERi0xLjQK",
      sourceType: "APP",
      ownerUid: "ALL",
      published: true,
      createdBy: DOCTOR_UID,
      createdByName: "Dr. Omar",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("assignments").doc("assign_y2_other").set({
      title: "Year 2 Paper",
      description: "Out of Dr Omar scope",
      academicYear: "الفرقة الثانية",
      dueAtMillis: Date.now() + 86400000,
      maxPoints: 100,
      sourceType: "APP",
      ownerUid: "ALL",
      published: true,
      createdBy: ADMIN_UID,
      createdByName: "Admin Carol",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Alice CAN submit Year 1 assignment; Bob (Year 2) CANNOT submit Year 1 assignment
  await assertSucceeds(
    aliceDb.collection("assignment_submissions").doc(`${STUDENT_A}_assign_y1_builtin`).set({
      assignmentId: "assign_y1_builtin",
      assignmentTitle: "Circuit Analysis Report",
      userId: STUDENT_A,
      studentName: "Alice Student",
      courseId: "course_y1_doc",
      courseTitle: "Solar Thermal Lab",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      answerText: "Here is my completed analysis.",
      maxPoints: 20,
      status: "SUBMITTED",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    bobDb.collection("assignment_submissions").doc(`${STUDENT_B}_assign_y1_builtin`).set({
      assignmentId: "assign_y1_builtin",
      assignmentTitle: "Circuit Analysis Report",
      userId: STUDENT_B,
      studentName: "Bob Student",
      answerText: "Trying to submit Y1",
      status: "SUBMITTED",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT self-grade
  await assertFails(
    aliceDb.collection("assignment_submissions").doc(`${STUDENT_A}_assign_y1_builtin`).update({
      status: "GRADED",
      score: 20,
      gradedBy: STUDENT_A,
      updatedAt: pastDate(10),
    })
  );

  // Doctor CAN grade Alice's Year 1 submission
  await assertSucceeds(
    doctorDb.collection("assignment_submissions").doc(`${STUDENT_A}_assign_y1_builtin`).update({
      status: "GRADED",
      score: 18,
      maxPoints: 20,
      feedback: "Great calculations",
      gradedBy: DOCTOR_UID,
      updatedAt: pastDate(10),
    })
  );

  // Bob submits Year 2 assignment; Doctor Omar CANNOT grade Year 2 submission, Admin CAN
  await assertSucceeds(
    bobDb.collection("assignment_submissions").doc(`${STUDENT_B}_assign_y2_other`).set({
      assignmentId: "assign_y2_other",
      assignmentTitle: "Year 2 Paper",
      userId: STUDENT_B,
      studentName: "Bob Student",
      academicYear: "الفرقة الثانية",
      answerText: "Year 2 submission",
      maxPoints: 100,
      status: "SUBMITTED",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    doctorDb.collection("assignment_submissions").doc(`${STUDENT_B}_assign_y2_other`).update({
      status: "GRADED",
      score: 90,
      gradedBy: DOCTOR_UID,
      updatedAt: pastDate(5),
    })
  );
  await assertSucceeds(
    adminDb.collection("assignment_submissions").doc(`${STUDENT_B}_assign_y2_other`).update({
      status: "GRADED",
      score: 92,
      feedback: "Well written",
      gradedBy: ADMIN_UID,
      updatedAt: pastDate(5),
    })
  );
});

test("28. Only Super Admin can delete non-self user accounts and log USER_DELETED", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  // Student and Admin CANNOT delete user docs or private PII
  await assertFails(aliceDb.collection("users").doc(STUDENT_B).delete());
  await assertFails(adminDb.collection("users").doc(STUDENT_B).delete());
  await assertFails(adminDb.collection("users").doc(STUDENT_B).collection("private").doc("pii").delete());

  // Super Admin CANNOT delete own /users doc
  await assertFails(superDb.collection("users").doc(SUPER_ADMIN_UID).delete());

  // Super Admin CAN delete Bob's user + private PII + write USER_DELETED audit log
  await assertSucceeds(superDb.collection("users").doc(STUDENT_B).collection("private").doc("pii").delete());
  await assertSucceeds(superDb.collection("users").doc(STUDENT_B).delete());
  await assertSucceeds(
    superDb.collection("audit_logs").doc("log_user_del_1").set({
      actorUid: SUPER_ADMIN_UID,
      actorLabel: "Super Dave",
      action: "USER_DELETED",
      severity: "HIGH",
      targetPath: `users/${STUDENT_B}`,
      details: "Deleted user account",
      createdAt: pastDate(),
    })
  );
});

test("29. Super Admin exclusively controls Pomodoro timer durations and global Footer Credits", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Super Admin CAN set Pomodoro focus/break + Footer credits & placements on global settings
  await assertSucceeds(
    superDb.collection("system_settings").doc("global").update({
      pomodoroFocusMinutes: 45,
      pomodoroBreakMinutes: 10,
      footerDevelopedBy: "Developed by UniCore Team",
      footerPoweredBy: "Powered by UniCore Engineering",
      footerDirectedBy: "Directed by Academic Board",
      creditsTypewriterEnabled: true,
      creditsPlacements: ["LOGIN", "HOME", "PROFILE"],
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(),
    })
  );

  // Regular Admin CANNOT modify ANY system_settings or Student App settings (Super Admin ONLY)
  await assertFails(
    adminDb.collection("system_settings").doc("global").update({
      pomodoroFocusMinutes: 30,
      footerDevelopedBy: "Admin Updated Credits",
      tutorialVideoTitle: "Admin Override",
      scheduleImportUrl: "https://example.com/sheet.csv",
      showAttendanceInProgress: false,
      progressAttendanceWeight: 10,
      creditsTypewriterEnabled: false,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(5),
    })
  );
  await assertFails(
    adminDb.collection("system_settings").doc("global").update({
      zeroCostLockActive: true,
      dailyAiLimitPerUser: 99,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(4),
    })
  );
  await assertFails(
    aliceDb.collection("system_settings").doc("global").update({
      footerPoweredBy: "Hacked",
      updatedBy: STUDENT_A,
      updatedAt: pastDate(5),
    })
  );
  await assertFails(
    unauthDb.collection("system_settings").doc("global").update({
      footerDevelopedBy: "Spoofed",
      updatedAt: pastDate(5),
    })
  );
  await assertFails(adminDb.collection("system_settings").get());

  // Out-of-range Pomodoro values rejected even for Super Admin
  await assertFails(
    superDb.collection("system_settings").doc("global").update({
      pomodoroFocusMinutes: 500,
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(3),
    })
  );
  await assertFails(
    superDb.collection("system_settings").doc("global").update({
      pomodoroBreakMinutes: 0,
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(3),
    })
  );

  // Public Splash/Login (global doc only) and active users can read credits/Pomodoro global settings
  await assertSucceeds(unauthDb.collection("system_settings").doc("global").get());
  await assertSucceeds(aliceDb.collection("system_settings").doc("global").get());
});

test("30. Monthly quiz archive metadata and LECTURE/CHALLENGE deep-link notifications succeed", async () => {
  await seedRolesAndBaseData();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  await assertSucceeds(
    adminDb.collection("quizzes").doc("quiz_arch_1").set({
      courseId: "course_cs101",
      courseTitle: "Intro CS",
      academicYear: "الفرقة الأولى",
      archiveMonthKey: "2026-12",
      archiveMonthLabel: "ديسمبر 2026",
      title: "December Archive Quiz",
      durationMinutes: 15,
      questionPrompts: ["Q1?"],
      optionBlocks: ["A|B"],
      published: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("quiz_attempts").doc(`${STUDENT_A}_quiz_arch_1`).set({
      userId: STUDENT_A,
      studentName: "Alice Student",
      quizId: "quiz_arch_1",
      quizTitle: "December Archive Quiz",
      archiveMonthKey: "2026-12",
      archiveMonthLabel: "ديسمبر 2026",
      selectedIndices: [0],
      status: "SUBMITTED",
      score: 0,
      graded: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_lecture_1").set({
      title: "Live Lecture Started",
      body: "Join Solar Thermal Lab now",
      category: "LECTURE",
      targetUid: "ALL",
      targetYear: "الفرقة الأولى",
      targetRoute: "LIVE_LECTURES",
      targetEntityId: "lec_y1_1",
      senderUid: ADMIN_UID,
      senderName: "Admin Carol",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_challenge_1").set({
      title: "New 12h Challenge",
      body: "Fresh challenge cycle is unlocked",
      category: "CHALLENGE",
      targetUid: "ALL",
      targetYear: "ALL",
      targetRoute: "CHALLENGES",
      senderUid: ADMIN_UID,
      senderName: "Admin Carol",
      createdAt: pastDate(),
    })
  );
});

test("31. Student Roster verification, single-claim lock, and Super Admin placement/code editing", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  // Students CANNOT create/modify/delete student_roster
  await assertFails(
    aliceDb.collection("student_roster").doc("2026001").set({
      studentCode: "2026001",
      studentName: "Alice Student",
      normalizedName: "alice student",
      updatedBy: STUDENT_A,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Regular Admin CAN create/update roster entries (import/edit) but CANNOT delete entries
  await assertSucceeds(
    adminDb.collection("student_roster").doc("2026002_admin").set({
      studentCode: "2026002_admin",
      studentName: "أحمد علي محمد",
      normalizedName: "احمد علي محمد",
      updatedBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(adminDb.collection("student_roster").doc("2026002_admin").delete());
  await assertSucceeds(superDb.collection("student_roster").doc("2026002_admin").delete());

  // Super Admin creates roster entry for Alice
  await assertSucceeds(
    superDb.collection("student_roster").doc("2026001").set({
      studentCode: "2026001",
      studentName: "أليس طارق محمد",
      normalizedName: "اليس طارق محمد",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      updatedBy: SUPER_ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Student CANNOT list entire roster, but CAN get exact code doc
  await assertFails(aliceDb.collection("student_roster").get());
  await assertSucceeds(aliceDb.collection("student_roster").doc("2026001").get());

  // Alice claims 2026001 once and completes placement
  await assertSucceeds(
    aliceDb.collection("student_roster").doc("2026001").update({
      claimedByUid: STUDENT_A,
      claimedAtMillis: Date.now(),
      updatedAt: pastDate(50),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(STUDENT_A).update({
      studentCode: "2026001",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      placementCompleted: true,
      updatedAt: pastDate(40),
    })
  );

  // Bob CANNOT hijack Alice's claimed studentCode
  await assertFails(
    bobDb.collection("student_roster").doc("2026001").update({
      claimedByUid: STUDENT_B,
      claimedAtMillis: Date.now(),
      updatedAt: pastDate(20),
    })
  );

  // Alice CANNOT alter her studentCode or placement once completed
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      studentCode: "9999999",
      updatedAt: pastDate(10),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(STUDENT_A).update({
      sectionName: "سيكشن 4",
      updatedAt: pastDate(10),
    })
  );

  // Super Admin CAN update student's department, academicYear, sectionName, and studentCode
  await assertSucceeds(
    superDb.collection("users").doc(STUDENT_A).update({
      departmentId: "dept_cs",
      departmentName: "تكنولوجيا المعلومات",
      academicYear: "الفرقة الثانية",
      sectionName: "سيكشن 3",
      studentCode: "2026099",
      updatedAt: pastDate(5),
    })
  );
});

test("32. Dynamic 15s QR Attendance sessions, token expiry/replay guard, single-device lock, and Doctor scoping", async () => {
  await seedRolesAndBaseData();
  const DOCTOR_UID = "doctor_omar";
  const superDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  const doctorDb = testEnv.authenticatedContext(DOCTOR_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(15000);
    await db.collection("users").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      displayName: "Dr. Omar",
      role: "DOCTOR",
      academicYear: "الفرقة الأولى",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-04",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("doctors").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      email: "omar@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(STUDENT_A).update({
      studentCode: "2026001",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      placementCompleted: true,
    });
    await db.collection("users").doc(STUDENT_B).update({
      studentCode: "2026002",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      placementCompleted: true,
    });
  });

  // Super Admin updates progress attendance settings & schedule link
  await assertSucceeds(
    superDb.collection("system_settings").doc("global").update({
      showAttendanceInProgress: true,
      progressAttendanceWeight: 30,
      scheduleImportUrl: "https://docs.google.com/spreadsheets/d/e/sample/pub?output=csv",
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(100),
    })
  );

  // Doctor starts active dynamic QR attendance session for Year 1 course
  const futureExp = Date.now() + 25000;
  await assertSucceeds(
    doctorDb.collection("attendance_sessions").doc("att_sess_1").set({
      courseId: "course_y1_doc",
      courseName: "Solar Thermal Lab",
      hostUid: DOCTOR_UID,
      hostName: "Dr. Omar",
      hostEmail: "omar@unicore.edu",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      sessionDateKey: "2026-12-04",
      startedAtMillis: Date.now() - 2000,
      status: "active",
      activeToken: "tok_live_0001",
      previousToken: "",
      tokenSeq: 1,
      tokenExpiresAtMillis: futureExp,
      attendanceCount: 0,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Student CANNOT start a QR attendance session
  await assertFails(
    aliceDb.collection("attendance_sessions").doc("att_fake").set({
      courseId: "course_y1_doc",
      courseName: "Fake",
      hostUid: STUDENT_A,
      hostName: "Alice Student",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      sessionDateKey: "2026-12-04",
      startedAtMillis: Date.now(),
      status: "active",
      activeToken: "tok_fake_0001",
      tokenSeq: 1,
      tokenExpiresAtMillis: futureExp,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Wrong token is REJECTED
  await assertFails(
    aliceDb.collection("attendance_sessions").doc("att_sess_1").collection("records").doc(STUDENT_A).set({
      sessionId: "att_sess_1",
      courseId: "course_y1_doc",
      courseName: "Solar Thermal Lab",
      userId: STUDENT_A,
      studentCode: "2026001",
      studentName: "Alice Student",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      checkInMillis: Date.now(),
      status: "PRESENT",
      scannedToken: "wrong_token_999",
      deviceId: "dev_hash_alice",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Out-of-scope Year 2 student Bob is REJECTED even with valid token
  await assertFails(
    bobDb.collection("attendance_sessions").doc("att_sess_1").collection("records").doc(STUDENT_B).set({
      sessionId: "att_sess_1",
      courseId: "course_y1_doc",
      courseName: "Solar Thermal Lab",
      userId: STUDENT_B,
      studentCode: "2026002",
      studentName: "Bob Student",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الثانية",
      sectionName: "سيكشن 2",
      checkInMillis: Date.now(),
      status: "PRESENT",
      scannedToken: "tok_live_0001",
      deviceId: "dev_hash_bob",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Valid check-in + write-once device lock SUCCEED for Alice
  await assertSucceeds(
    aliceDb.collection("attendance_sessions").doc("att_sess_1").collection("devices").doc("dev_hash_alice").set({
      userId: STUDENT_A,
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("attendance_sessions").doc("att_sess_1").collection("records").doc(STUDENT_A).set({
      sessionId: "att_sess_1",
      courseId: "course_y1_doc",
      courseName: "Solar Thermal Lab",
      userId: STUDENT_A,
      studentCode: "2026001",
      studentName: "Alice Student",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      checkInMillis: Date.now(),
      status: "PRESENT",
      scannedToken: "tok_live_0001",
      deviceId: "dev_hash_alice",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Same device CANNOT be reused by another student in the same session
  await assertFails(
    bobDb.collection("attendance_sessions").doc("att_sess_1").collection("devices").doc("dev_hash_alice").set({
      userId: STUDENT_B,
      createdAt: pastDate(),
    })
  );

  // Student CANNOT update or delete their own record after check-in
  await assertFails(
    aliceDb.collection("attendance_sessions").doc("att_sess_1").collection("records").doc(STUDENT_A).update({
      status: "EXCUSED",
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    aliceDb.collection("attendance_sessions").doc("att_sess_1").collection("records").doc(STUDENT_A).delete()
  );

  // Doctor rotates QR token & later ends session
  await assertSucceeds(
    doctorDb.collection("attendance_sessions").doc("att_sess_1").update({
      previousToken: "tok_live_0001",
      activeToken: "tok_live_0002",
      tokenSeq: 2,
      tokenExpiresAtMillis: Date.now() + 25000,
      updatedAt: pastDate(50),
    })
  );
  await assertSucceeds(
    doctorDb.collection("attendance_sessions").doc("att_sess_1").update({
      status: "ended",
      endedAtMillis: Date.now(),
      attendanceCount: 1,
      archiveReportName: "Solar_Thermal_2026-12-04.xlsx",
      updatedAt: pastDate(10),
    })
  );
});

test("33. Student direct placement create, incomplete legacy placement completion, and strict role-elevation guard", async () => {
  await seedRolesAndBaseData();
  const NEW_STUDENT = "student_new_placement";
  const LEGACY_STUDENT = "student_legacy_incomplete";
  const newDb = testEnv.authenticatedContext(NEW_STUDENT).firestore();
  const legacyDb = testEnv.authenticatedContext(LEGACY_STUDENT).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  // Brand-new student CANNOT self-create with elevated role or for another UID
  await assertFails(
    newDb.collection("users").doc(NEW_STUDENT).set({
      userId: NEW_STUDENT,
      displayName: "New Student",
      role: "SUPER_ADMIN",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-05",
      studentCode: "2026100",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 1",
      placementCompleted: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    newDb.collection("users").doc("other_uid_123").set({
      userId: "other_uid_123",
      displayName: "Other User",
      role: "STUDENT",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-05",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Brand-new student CAN directly create users/{uid} with complete placement fields
  await assertSucceeds(
    newDb.collection("users").doc(NEW_STUDENT).set({
      userId: NEW_STUDENT,
      displayName: "New Student",
      role: "STUDENT",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-05",
      studentCode: "2026100",
      departmentId: "",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 1",
      placementCompleted: true,
      lastActiveAtMillis: Date.now(),
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Once created with complete placement, student CANNOT change role or section/code
  await assertFails(
    newDb.collection("users").doc(NEW_STUDENT).update({
      role: "ADMIN",
      updatedAt: pastDate(10),
    })
  );
  await assertFails(
    newDb.collection("users").doc(NEW_STUDENT).update({
      sectionName: "سكشن 2",
      updatedAt: pastDate(10),
    })
  );

  // Legacy incomplete student profile (placementCompleted=true but missing academicYear/sectionName/studentCode & createdAt)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(LEGACY_STUDENT).set({
      userId: LEGACY_STUDENT,
      displayName: "Legacy Student",
      role: "STUDENT",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-05",
      placementCompleted: true,
      updatedAt: pastDate(5000),
    });
  });

  // Legacy student CANNOT elevate role while completing placement
  await assertFails(
    legacyDb.collection("users").doc(LEGACY_STUDENT).update({
      role: "DOCTOR",
      studentCode: "2026101",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الثانية",
      sectionName: "سكشن 3",
      placementCompleted: true,
      updatedAt: pastDate(50),
    })
  );

  // Legacy student CAN complete placement once (including backfilling createdAt)
  await assertSucceeds(
    legacyDb.collection("users").doc(LEGACY_STUDENT).update({
      studentCode: "2026101",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الثانية",
      sectionName: "سكشن 3",
      placementCompleted: true,
      createdAt: pastDate(10),
      updatedAt: pastDate(10),
    })
  );

  // After completion, legacy student CANNOT alter placement again or touch Alice's doc
  await assertFails(
    legacyDb.collection("users").doc(LEGACY_STUDENT).update({
      sectionName: "سكشن 4",
      updatedAt: pastDate(5),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(LEGACY_STUDENT).update({
      displayName: "Hacked",
      updatedAt: pastDate(5),
    })
  );
});

test("34. QR attendance session deletion is restricted strictly to SUPER_ADMIN", async () => {
  await seedRolesAndBaseData();
  const DOCTOR_UID = "doctor_omar";
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const doctorDb = testEnv.authenticatedContext(DOCTOR_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("doctors").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      email: "omar@unicore.edu",
      grantedBy: SUPER_ADMIN_UID,
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("attendance_sessions").doc("att_del_1").set({
      courseId: "course_y1_doc",
      courseName: "Power Systems",
      hostUid: DOCTOR_UID,
      hostName: "Dr. Omar",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 1",
      sectionKey: "sec_1",
      sessionDateKey: "2026-12-05",
      startedAtMillis: Date.now() - 10000,
      status: "ended",
      activeToken: "tok_del_0001",
      tokenSeq: 1,
      tokenExpiresAtMillis: Date.now(),
      attendanceCount: 1,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("attendance_sessions").doc("att_del_1").collection("records").doc(STUDENT_A).set({
      sessionId: "att_del_1",
      courseId: "course_y1_doc",
      courseName: "Power Systems",
      userId: STUDENT_A,
      studentCode: "2026001",
      studentName: "Alice Student",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 1",
      sectionKey: "sec_1",
      checkInMillis: Date.now() - 5000,
      status: "PRESENT",
      scannedToken: "tok_del_0001",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("attendance_sessions").doc("att_del_1").collection("devices").doc("dev_del_1").set({
      userId: STUDENT_A,
      createdAt: pastDate(),
    });
  });

  // STUDENT, DOCTOR, and ADMIN are ALL denied deleting sessions, records, or devices
  await assertFails(aliceDb.collection("attendance_sessions").doc("att_del_1").delete());
  await assertFails(doctorDb.collection("attendance_sessions").doc("att_del_1").delete());
  await assertFails(adminDb.collection("attendance_sessions").doc("att_del_1").delete());

  await assertFails(aliceDb.collection("attendance_sessions").doc("att_del_1").collection("records").doc(STUDENT_A).delete());
  await assertFails(doctorDb.collection("attendance_sessions").doc("att_del_1").collection("records").doc(STUDENT_A).delete());
  await assertFails(adminDb.collection("attendance_sessions").doc("att_del_1").collection("records").doc(STUDENT_A).delete());

  await assertFails(adminDb.collection("attendance_sessions").doc("att_del_1").collection("devices").doc("dev_del_1").delete());
  await assertFails(doctorDb.collection("attendance_sessions").doc("att_del_1").collection("devices").doc("dev_del_1").delete());

  // ADMIN and DOCTOR can still update attendance record status (e.g. EXCUSED)
  await assertSucceeds(
    adminDb.collection("attendance_sessions").doc("att_del_1").collection("records").doc(STUDENT_A).update({
      status: "EXCUSED",
      updatedAt: pastDate(100),
    })
  );

  // SUPER_ADMIN can delete records, devices, and the attendance session
  await assertSucceeds(superDb.collection("attendance_sessions").doc("att_del_1").collection("records").doc(STUDENT_A).delete());
  await assertSucceeds(superDb.collection("attendance_sessions").doc("att_del_1").collection("devices").doc("dev_del_1").delete());
  await assertSucceeds(superDb.collection("attendance_sessions").doc("att_del_1").delete());
});

test("35. Managed academic_sections CRUD, normalized section isolation, and configurable Jitsi domains", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const peerSec2Uid = "student_y1_sec2";
  const peerSec2Db = testEnv.authenticatedContext(peerSec2Uid).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(STUDENT_A).update({
      studentCode: "2026001",
      sectionName: "سيكشن 1",
      sectionKey: "sec_1",
      placementCompleted: true,
    });
    await db.collection("users").doc(peerSec2Uid).set({
      userId: peerSec2Uid,
      displayName: "Omar Sec2",
      role: "STUDENT",
      studentCode: "2026099",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 2",
      sectionKey: "sec_2",
      placementCompleted: true,
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-05",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("lectures").doc("lec_sec1_only").set({
      title: "Sec 1 Live",
      courseName: "Circuits",
      doctorId: ADMIN_UID,
      doctorName: "Dr. Carol",
      year: "الفرقة الأولى",
      academicYear: "الفرقة الأولى",
      section: "سكشن 1",
      sectionName: "سكشن 1",
      sectionKey: "sec_1",
      scheduledAt: Date.now(),
      status: "live",
      roomName: "unicore-sec1-live",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("attendance_sessions").doc("att_sec1_only").set({
      courseId: "course_cs101",
      courseName: "Circuits",
      hostUid: ADMIN_UID,
      hostName: "Dr. Carol",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 1",
      sectionKey: "sec_1",
      sessionDateKey: "2026-12-05",
      startedAtMillis: Date.now(),
      status: "active",
      activeToken: "tok_sec1_live_1",
      tokenSeq: 1,
      tokenExpiresAtMillis: Date.now() + 30000,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
  });

  // Super Admin CRUD on academic_sections; regular Admin/Student denied write
  await assertSucceeds(
    superDb.collection("academic_sections").doc("sec_doc_1").set({
      name: "سكشن 1",
      sectionKey: "sec_1",
      orderIndex: 1,
      createdBy: SUPER_ADMIN_UID,
      updatedBy: SUPER_ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    adminDb.collection("academic_sections").doc("sec_doc_2").set({
      name: "سكشن 2",
      sectionKey: "sec_2",
      orderIndex: 2,
      updatedBy: ADMIN_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(aliceDb.collection("academic_sections").get());

  // Normalized sectionKey allows "سيكشن 1" (Alice) to get & join "سكشن 1" lecture & QR check-in
  await assertSucceeds(aliceDb.collection("lectures").doc("lec_sec1_only").get());
  await assertSucceeds(
    aliceDb.collection("lectures").doc("lec_sec1_only").collection("attendance").doc(STUDENT_A).set({
      userId: STUDENT_A,
      lectureId: "lec_sec1_only",
      studentName: "Alice Student",
      joinedAtMillis: Date.now(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("attendance_sessions").doc("att_sec1_only").collection("records").doc(STUDENT_A).set({
      sessionId: "att_sec1_only",
      courseId: "course_cs101",
      courseName: "Circuits",
      userId: STUDENT_A,
      studentCode: "2026001",
      studentName: "Alice Student",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      sectionKey: "sec_1",
      checkInMillis: Date.now(),
      status: "PRESENT",
      scannedToken: "tok_sec1_live_1",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Same academic year but different section ("sec_2") is strictly BLOCKED from "sec_1"
  await assertFails(peerSec2Db.collection("lectures").doc("lec_sec1_only").get());
  await assertFails(
    peerSec2Db.collection("lectures").doc("lec_sec1_only").collection("attendance").doc(peerSec2Uid).set({
      userId: peerSec2Uid,
      lectureId: "lec_sec1_only",
      studentName: "Omar Sec2",
      joinedAtMillis: Date.now(),
    })
  );
  await assertFails(peerSec2Db.collection("attendance_sessions").doc("att_sec1_only").get());
  await assertFails(
    peerSec2Db.collection("attendance_sessions").doc("att_sec1_only").collection("records").doc(peerSec2Uid).set({
      sessionId: "att_sec1_only",
      courseId: "course_cs101",
      courseName: "Circuits",
      userId: peerSec2Uid,
      studentCode: "2026099",
      studentName: "Omar Sec2",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 2",
      sectionKey: "sec_2",
      checkInMillis: Date.now(),
      status: "PRESENT",
      scannedToken: "tok_sec1_live_1",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Super Admin can configure jitsiDomain & jitsiFallbackDomain; invalid host is rejected
  await assertSucceeds(
    superDb.collection("system_settings").doc("global").update({
      jitsiDomain: "meet.ffmuc.net",
      jitsiFallbackDomain: "meet.jit.si",
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(50),
    })
  );
  await assertFails(
    superDb.collection("system_settings").doc("global").update({
      jitsiDomain: "https://meet.jit.si/bad",
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: pastDate(40),
    })
  );
});

test("36. Curriculum challenge_questions RBAC: Super Admin & scoped Doctor CRUD, regular Admin & Student write denied", async () => {
  await seedRolesAndBaseData();
  const DOCTOR_UID = "doctor_eve";
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const doctorDb = testEnv.authenticatedContext(DOCTOR_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  // Seed Doctor assigned exclusively to course_y1_doc / dept_ee / الفرقة الأولى
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("doctors").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      email: "dr@uni.edu",
      grantedBy: SUPER_ADMIN_UID,
      assignedDepartmentIds: ["dept_ee"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("users").doc(DOCTOR_UID).set({
      userId: DOCTOR_UID,
      displayName: "Dr. EE",
      role: "DOCTOR",
      assignedDepartmentIds: ["dept_ee"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_y1_doc"],
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-05",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
  });

  // Scoped Doctor can create an AI/manual curriculum question for their assigned course
  await assertSucceeds(
    doctorDb.collection("challenge_questions").doc("cq_doc_1").set({
      courseId: "course_y1_doc",
      courseTitle: "Power Systems",
      departmentId: "dept_ee",
      departmentName: "Electrical",
      academicYear: "الفرقة الأولى",
      question: "What is the unit of electrical resistance?",
      options: ["Volt", "Ohm", "Ampere", "Watt"],
      correctIdx: 1,
      explanation: "Electrical resistance is measured in Ohms according to Ohm's Law.",
      sourceType: "AI_GENERATED",
      published: true,
      createdBy: DOCTOR_UID,
      createdByName: "Dr. EE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Doctor CANNOT create a question outside their assigned scope
  await assertFails(
    doctorDb.collection("challenge_questions").doc("cq_doc_unscoped").set({
      courseId: "course_y4_other",
      courseTitle: "Compiler Design",
      departmentId: "dept_cs",
      academicYear: "الفرقة الرابعة",
      question: "What phase comes after lexical analysis?",
      options: ["Syntax Analysis", "Linking"],
      correctIdx: 0,
      explanation: "Parsing (syntax analysis) consumes tokens produced by the lexer.",
      sourceType: "MANUAL",
      published: true,
      createdBy: DOCTOR_UID,
      createdByName: "Dr. EE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Super Admin can create questions across any course/year
  await assertSucceeds(
    superDb.collection("challenge_questions").doc("cq_super_y2").set({
      courseId: "course_y2_algo",
      courseTitle: "Algorithms",
      academicYear: "الفرقة الثانية",
      question: "What is the average complexity of binary search?",
      options: ["O(1)", "O(log n)", "O(n)"],
      correctIdx: 1,
      explanation: "Binary search halves the search interval on each comparison.",
      sourceType: "MANUAL",
      published: true,
      createdBy: SUPER_ADMIN_UID,
      createdByName: "Super Admin",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Regular ADMIN and STUDENT CANNOT create/update/delete challenge_questions
  await assertFails(
    adminDb.collection("challenge_questions").doc("cq_admin_blocked").set({
      courseId: "course_y1_doc",
      courseTitle: "Power Systems",
      academicYear: "الفرقة الأولى",
      question: "Admin question attempt?",
      options: ["Yes", "No"],
      correctIdx: 0,
      explanation: "Should be blocked by rules.",
      sourceType: "MANUAL",
      published: true,
      createdBy: ADMIN_UID,
      createdByName: "Admin",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    aliceDb.collection("challenge_questions").doc("cq_student_blocked").set({
      courseId: "course_y1_doc",
      courseTitle: "Power Systems",
      academicYear: "الفرقة الأولى",
      question: "Student hack attempt?",
      options: ["Yes", "No"],
      correctIdx: 0,
      explanation: "Students cannot author official challenge bank questions.",
      sourceType: "MANUAL",
      published: true,
      createdBy: STUDENT_A,
      createdByName: "Alice",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(adminDb.collection("challenge_questions").doc("cq_doc_1").delete());
  await assertFails(aliceDb.collection("challenge_questions").doc("cq_doc_1").delete());

  // Year 1 student (Alice) can read Year 1 question but NOT Year 2 question; Year 2 student (Bob) reads Year 2
  await assertSucceeds(aliceDb.collection("challenge_questions").doc("cq_doc_1").get());
  await assertFails(aliceDb.collection("challenge_questions").doc("cq_super_y2").get());
  await assertSucceeds(bobDb.collection("challenge_questions").doc("cq_super_y2").get());

  // Doctor can delete their scoped question; Super Admin can delete any
  await assertSucceeds(doctorDb.collection("challenge_questions").doc("cq_doc_1").delete());
  await assertSucceeds(superDb.collection("challenge_questions").doc("cq_super_y2").delete());
});

test("37. Leaderboard entries: active students can read rankings and safely sync bounded own XP/streak without tampering", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();

  // Alice creates her own leaderboard entry with valid initial XP
  await assertSucceeds(
    aliceDb.collection("leaderboard_entries").doc(STUDENT_A).set({
      userId: STUDENT_A,
      displayName: "Alice Student",
      role: "STUDENT",
      departmentId: "dept_cs",
      departmentName: "CS",
      academicYear: "الفرقة الأولى",
      sectionName: "سكشن 1",
      sectionKey: "sec_1",
      totalXp: 15,
      streakCount: 1,
      roundsCompleted: 0,
      lastRoundId: 100,
      updatedAtMillis: Date.now(),
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Alice can increment XP within allowed delta (+40) and reset streak to 0 on wrong answer
  await assertSucceeds(
    aliceDb.collection("leaderboard_entries").doc(STUDENT_A).update({
      totalXp: 55,
      streakCount: 0,
      roundsCompleted: 1,
      lastRoundId: 100,
      updatedAtMillis: Date.now(),
      updatedAt: pastDate(10),
    })
  );

  // Anti-cheat: Alice CANNOT jump XP by +100 without advancing roundsCompleted, nor +1000
  await assertFails(
    aliceDb.collection("leaderboard_entries").doc(STUDENT_A).update({
      totalXp: 155,
      updatedAtMillis: Date.now() + 50,
      updatedAt: pastDate(5),
    })
  );
  await assertFails(
    aliceDb.collection("leaderboard_entries").doc(STUDENT_A).update({
      totalXp: 1055,
      updatedAtMillis: Date.now() + 50,
      updatedAt: pastDate(5),
    })
  );

  // Anti-cheat: Alice CANNOT spoof her academicYear to compete in another year's leaderboard
  await assertFails(
    aliceDb.collection("leaderboard_entries").doc(STUDENT_A).update({
      academicYear: "الفرقة الرابعة",
      updatedAtMillis: Date.now() + 50,
      updatedAt: pastDate(5),
    })
  );

  // Bob CANNOT overwrite Alice's leaderboard entry or seed 99999 XP on create
  await assertFails(
    bobDb.collection("leaderboard_entries").doc(STUDENT_A).update({
      totalXp: 60,
      updatedAtMillis: Date.now() + 50,
      updatedAt: pastDate(5),
    })
  );
  await assertFails(
    bobDb.collection("leaderboard_entries").doc(STUDENT_B).set({
      userId: STUDENT_B,
      displayName: "Bob Cheater",
      role: "STUDENT",
      academicYear: "الفرقة الثانية",
      totalXp: 9999,
      streakCount: 100,
      roundsCompleted: 50,
      lastRoundId: 100,
      updatedAtMillis: Date.now(),
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Anti-cheat: Alice CANNOT exceed cumulative round XP/streak ceiling or fake future roundId,
  // nor advance roundsCompleted again without advancing lastRoundId
  await assertFails(
    aliceDb.collection("leaderboard_entries").doc(STUDENT_A).update({
      totalXp: 90,
      roundsCompleted: 2,
      lastRoundId: 100,
      updatedAtMillis: Date.now() + 60,
      updatedAt: pastDate(5),
    })
  );
  await assertFails(
    aliceDb.collection("leaderboard_entries").doc(STUDENT_A).update({
      totalXp: 70,
      roundsCompleted: 2,
      lastRoundId: 99999999,
      updatedAtMillis: Date.now() + 60,
      updatedAt: pastDate(5),
    })
  );

  // Super Admin CANNOT bypass anti-cheat on arbitrary or oversized leaderboard writes
  await assertFails(
    superDb.collection("leaderboard_entries").doc("diag_cap_probe").set({
      userId: "diag_cap_probe",
      displayName: "Diag Probe",
      role: "STUDENT",
      totalXp: 500,
      streakCount: 99,
      roundsCompleted: 0,
      lastRoundId: 100,
      updatedAtMillis: Date.now(),
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Cross-year isolation: Bob (Year 2) CANNOT list unfiltered leaderboard or get Alice (Year 1),
  // but CAN query Year 2 leaderboard; Super Admin can read all and delete
  await assertFails(bobDb.collection("leaderboard_entries").get());
  await assertFails(bobDb.collection("leaderboard_entries").doc(STUDENT_A).get());
  await assertSucceeds(
    bobDb.collection("leaderboard_entries").where("academicYear", "==", "الفرقة الثانية").limit(80).get()
  );
  await assertSucceeds(superDb.collection("leaderboard_entries").limit(80).get());
  await assertFails(aliceDb.collection("leaderboard_entries").doc(STUDENT_A).delete());
  await assertSucceeds(superDb.collection("leaderboard_entries").doc(STUDENT_A).delete());
});

test("38. Security hardening PoC: QR token TTL upper cap & challenge options[2..3] bounds", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();

  // Reject oversized QR token expiration (> 60s ahead)
  await assertFails(
    superDb.collection("attendance_sessions").doc("att_long_ttl").set({
      courseId: "course_cs101",
      courseName: "Secure Software Engineering",
      hostUid: SUPER_ADMIN_UID,
      hostName: "Super Dave",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 1",
      sessionDateKey: "2026-12-06",
      startedAtMillis: Date.now(),
      status: "active",
      activeToken: "tok_long_0001",
      previousToken: "",
      tokenSeq: 1,
      tokenExpiresAtMillis: Date.now() + 3600000,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Reject malformed 3rd/4th challenge option (e.g., empty string or integer injection)
  await assertFails(
    superDb.collection("challenge_questions").doc("cq_bad_opt").set({
      courseId: "course_cs101",
      courseTitle: "Secure Software Engineering",
      academicYear: "الفرقة الأولى",
      question: "Which option format is valid?",
      options: ["Valid A", "Valid B", ""],
      correctIdx: 0,
      explanation: "Options must be non-empty strings.",
      sourceType: "MANUAL",
      published: true,
      createdBy: SUPER_ADMIN_UID,
      createdByName: "Super Dave",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("39. Cohort schedule_timetables: Super Admin write-only, 1-read Year/Section/Dept isolation", async () => {
  await seedRolesAndBaseData();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore(); // الفرقة الأولى، سيكشن 1
  const bobDb = testEnv.authenticatedContext(STUDENT_B).firestore();   // الفرقة الثانية، سيكشن 2

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(STUDENT_A).update({
      departmentName: "طاقة متجددة",
      sectionName: "Sec 1",
      sectionKey: "sec_1",
    });
    await db.collection("users").doc("stu_sec9").set({
      userId: "stu_sec9",
      displayName: "Sec 9 Student",
      role: "STUDENT",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "Sec 9",
      sectionKey: "sec_9",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-10",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
    await db.collection("users").doc("stu_civil").set({
      userId: "stu_civil",
      displayName: "Civil Student",
      role: "STUDENT",
      departmentName: "هندسة مدنية",
      academicYear: "الفرقة الأولى",
      sectionName: "Sec 1",
      sectionKey: "sec_1",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-10",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    });
  });

  const reDocPayload = {
    title: "الجدول الدراسي للفرقة الأولى (1st Year) — قسم الطاقة المتجددة (2026–2027)",
    universitySubtitle: "جامعة القاهرة الجديدة التكنولوجية — كلية تكنولوجيا الصناعة والطاقة (Sec 1 – Sec 8)",
    departmentName: "طاقة متجددة",
    academicYear: "الفرقة الأولى",
    academicSeason: "2026-2027",
    sectionScope: "Sec 1 – Sec 8",
    sectionKey: "sec_1_8",
    allowedScopeKeys: [
      "الفرقة الأولى__ALL",
      "الفرقة الأولى__sec_1",
      "الفرقة الأولى__sec_2",
      "الفرقة الأولى__sec_3",
      "الفرقة الأولى__sec_4",
      "الفرقة الأولى__sec_5",
      "الفرقة الأولى__sec_6",
      "الفرقة الأولى__sec_7",
      "الفرقة الأولى__sec_8",
    ],
    entries: [
      {
        id: "re_y1_1",
        academicYear: "الفرقة الأولى",
        sectionScope: "Sec 1 – Sec 8",
        sectionKey: "sec_1_8",
        dayOfWeek: 0,
        dayName: "Saturday",
        subject: "Renewable Energy",
        itemType: "SECTION",
        instructorName: "Eng. Asmaa Hamada / Eng. Sara Naiem",
        roomOrLab: "RE Lab / Lab A208",
        periodOrder: 1,
      },
      {
        id: "re_y1_4",
        academicYear: "الفرقة الأولى",
        sectionScope: "محاضرة عامة / السكاشن",
        sectionKey: "ALL",
        dayOfWeek: 1,
        dayName: "Sunday",
        subject: "Mathematics",
        itemType: "LECTURE",
        instructorName: "Prof. Dr. Khaled Sharkawy / Eng. Doaa",
        roomOrLab: "C 208 / B 201 / B 403",
        periodOrder: 4,
      },
    ],
    totalPeriods: 2,
    version: 1,
    published: true,
    createdBy: SUPER_ADMIN_UID,
    updatedBy: SUPER_ADMIN_UID,
    updatedByName: "Super Dave",
    createdAt: pastDate(),
    updatedAt: pastDate(),
  };

  // Student CANNOT create/publish schedule_timetables
  await assertFails(aliceDb.collection("schedule_timetables").doc("re_y1_2026_2027").set({ ...reDocPayload, createdBy: STUDENT_A, updatedBy: STUDENT_A }));

  // Regular Admin CAN publish and update cohort schedule_timetables, CANNOT delete
  await assertSucceeds(adminDb.collection("schedule_timetables").doc("re_y1_admin_pub").set({ ...reDocPayload, createdBy: ADMIN_UID, updatedBy: ADMIN_UID, updatedByName: "Admin Carol" }));
  await assertSucceeds(adminDb.collection("schedule_timetables").doc("re_y1_admin_pub").update({ version: 2, updatedBy: ADMIN_UID, updatedAt: pastDate(5) }));
  await assertFails(adminDb.collection("schedule_timetables").doc("re_y1_admin_pub").delete());
  await assertSucceeds(superDb.collection("schedule_timetables").doc("re_y1_admin_pub").delete());

  // Super Admin publishes in 1 single document write
  await assertSucceeds(superDb.collection("schedule_timetables").doc("re_y1_2026_2027").set(reDocPayload));

  // Alice (Year 1, Sec 1, Renewable Energy) reads in 1 single get/list query
  await assertSucceeds(aliceDb.collection("schedule_timetables").doc("re_y1_2026_2027").get());
  await assertSucceeds(
    aliceDb.collection("schedule_timetables").where("allowedScopeKeys", "array-contains", "الفرقة الأولى__sec_1").get()
  );

  // Alice CANNOT query another section or another year
  await assertFails(
    aliceDb.collection("schedule_timetables").where("allowedScopeKeys", "array-contains", "الفرقة الأولى__sec_2").get()
  );
  await assertFails(
    aliceDb.collection("schedule_timetables").where("allowedScopeKeys", "array-contains", "الفرقة الثانية__sec_1").get()
  );

  // Bob (Year 2) & Sec 9 student & Civil student are all blocked
  await assertFails(bobDb.collection("schedule_timetables").doc("re_y1_2026_2027").get());
  const sec9Db = testEnv.authenticatedContext("stu_sec9").firestore();
  await assertFails(sec9Db.collection("schedule_timetables").doc("re_y1_2026_2027").get());
  const civilDb = testEnv.authenticatedContext("stu_civil").firestore();
  await assertFails(civilDb.collection("schedule_timetables").doc("re_y1_2026_2027").get());

  // Student cannot update or delete; Super Admin can update & delete
  await assertFails(aliceDb.collection("schedule_timetables").doc("re_y1_2026_2027").update({ version: 2, updatedBy: STUDENT_A, updatedAt: pastDate(5) }));
  await assertSucceeds(superDb.collection("schedule_timetables").doc("re_y1_2026_2027").update({ version: 2, updatedAt: pastDate(5) }));
  await assertFails(adminDb.collection("schedule_timetables").doc("re_y1_2026_2027").delete());
  await assertSucceeds(superDb.collection("schedule_timetables").doc("re_y1_2026_2027").delete());
});

test("40. Unified 4-role RBAC (student, ta/instructor, admin, super_admin), scoped TA isolation, and audit log actions", async () => {
  await seedRolesAndBaseData();
  const TA_UID = "ta_mahmoud";
  const INSTRUCTOR_UID = "inst_nadia";
  const taDb = testEnv.authenticatedContext(TA_UID).firestore();
  const instDb = testEnv.authenticatedContext(INSTRUCTOR_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: BOOTSTRAP_EMAIL, email_verified: true }).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(10000);
    await db.collection("users").doc(TA_UID).set({
      userId: TA_UID,
      displayName: "Eng. Mahmoud TA",
      role: "ta",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_re_101"],
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-12",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(INSTRUCTOR_UID).set({
      userId: INSTRUCTOR_UID,
      displayName: "Dr. Nadia Instructor",
      role: "instructor",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_re_101"],
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-12",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // TA ('role: "ta"') and Instructor ('role: "instructor"') can manage scoped lectures & assignments
  await assertSucceeds(
    taDb.collection("lectures").doc("lec_ta_re_1").set({
      title: "RE Sec 1 Tutorial",
      courseName: "Renewable Energy",
      courseId: "course_re_101",
      doctorId: TA_UID,
      doctorName: "Eng. Mahmoud TA",
      year: "الفرقة الأولى",
      academicYear: "الفرقة الأولى",
      section: "سكشن 1",
      sectionName: "سكشن 1",
      sectionKey: "sec_1",
      departmentId: "dept_re",
      scheduledAt: Date.now() + 60000,
      status: "scheduled",
      roomName: "unicore-ta-re-1",
      published: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // TA CANNOT touch Admin/SuperAdmin domains (roster, timetables, academic_sections, audit_logs, role_invites)
  await assertFails(
    taDb.collection("student_roster").doc("2026777").set({
      studentCode: "2026777",
      studentName: "Unauthorized Student",
      normalizedName: "unauthorized student",
      updatedBy: TA_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    instDb.collection("academic_sections").doc("sec_hack").set({
      name: "Hack Sec",
      sectionKey: "sec_hack",
      updatedBy: INSTRUCTOR_UID,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(taDb.collection("audit_logs").get());
  await assertFails(adminDb.collection("audit_logs").get());

  // Super Admin can write ROSTER_CLEARED & TIMETABLE_UPDATED & read audit_logs
  await assertSucceeds(
    superDb.collection("audit_logs").doc("log_roster_cleared").set({
      actorUid: SUPER_ADMIN_UID,
      actorLabel: "Super Dave",
      action: "ROSTER_CLEARED",
      severity: "CRITICAL",
      targetPath: "student_roster",
      details: "Cleared all 120 student roster records.",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("audit_logs").doc("log_tt_updated").set({
      actorUid: ADMIN_UID,
      actorLabel: "Admin Carol",
      action: "TIMETABLE_UPDATED",
      severity: "INFO",
      targetPath: "schedule_timetables/re_y1",
      details: "Updated cohort timetable.",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(superDb.collection("audit_logs").get());
});

test("41. Urgent section alerts isolation & Doctor/TA notification scope enforcement", async () => {
  await seedRolesAndBaseData();
  const TA_UID = "ta_mahmoud";
  const STU_Y1_SEC2 = "student_y1_sec2";
  const aliceDb = testEnv.authenticatedContext(STUDENT_A).firestore();
  const sec2Db = testEnv.authenticatedContext(STU_Y1_SEC2).firestore();
  const taDb = testEnv.authenticatedContext(TA_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(10000);
    await db.collection("users").doc(STUDENT_A).update({
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      sectionKey: "sec_1",
    });
    await db.collection("users").doc(STU_Y1_SEC2).set({
      userId: STU_Y1_SEC2,
      displayName: "Student Y1 Sec2",
      role: "STUDENT",
      departmentId: "dept_re",
      departmentName: "طاقة متجددة",
      academicYear: "الفرقة الأولى",
      sectionName: "سيكشن 2",
      sectionKey: "sec_2",
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-13",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(TA_UID).set({
      userId: TA_UID,
      displayName: "Eng. Mahmoud TA",
      role: "ta",
      assignedDepartmentIds: ["dept_re"],
      assignedYears: ["الفرقة الأولى"],
      assignedCourseIds: ["course_re_101"],
      aiCallsToday: 0,
      writesToday: 0,
      quotaDayKey: "2026-12-13",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Scoped Doctor/TA CAN create urgent alert for their assigned dept/year/section
  await assertSucceeds(
    taDb.collection("notifications").doc("notif_y1_sec1_urgent").set({
      title: "تغيير موعد سكشن 1",
      body: "تم نقل السكشن إلى الساعة 12 ظهراً في قاعة A208",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetDepartmentId: "dept_re",
      targetDepartmentName: "طاقة متجددة",
      targetYear: "الفرقة الأولى",
      targetSection: "سيكشن 1",
      targetSectionKey: "sec_1",
      courseId: "course_re_101",
      targetRoute: "SCHEDULE",
      isUrgent: true,
      urgentType: "TIME_CHANGE",
      senderUid: TA_UID,
      senderName: "Eng. Mahmoud TA",
      createdAt: pastDate(),
    })
  );

  // Admin creates an urgent alert specifically for Year 1 Section 2 & one for Year 1 ALL sections
  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_y1_sec2_urgent").set({
      title: "بدء بث مباشر لسكشن 2",
      body: "انضموا الآن لغرفة البث المباشر",
      category: "LECTURE",
      targetUid: "ALL",
      targetDepartmentId: "dept_re",
      targetDepartmentName: "طاقة متجددة",
      targetYear: "الفرقة الأولى",
      targetSection: "سيكشن 2",
      targetSectionKey: "sec_2",
      targetRoute: "LIVE_LECTURES",
      isUrgent: true,
      urgentType: "LIVE_STARTED",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      createdAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_y1_all_urgent").set({
      title: "إلغاء محاضرة اليوم",
      body: "تأجلت محاضرة اليوم لجميع السكاشن",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetYear: "الفرقة الأولى",
      targetSectionKey: "ALL",
      isUrgent: true,
      urgentType: "CANCELLED",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      createdAt: pastDate(),
    })
  );

  // Strict Section Isolation on get: Alice (sec_1) CANNOT read sec_2 urgent alert, CAN read sec_1 & ALL
  await assertFails(aliceDb.collection("notifications").doc("notif_y1_sec2_urgent").get());
  await assertSucceeds(aliceDb.collection("notifications").doc("notif_y1_sec1_urgent").get());
  await assertSucceeds(aliceDb.collection("notifications").doc("notif_y1_all_urgent").get());
  await assertSucceeds(sec2Db.collection("notifications").doc("notif_y1_sec2_urgent").get());
  await assertFails(sec2Db.collection("notifications").doc("notif_y1_sec1_urgent").get());

  // Unscoped Doctor/TA alert (ALL years with no assigned course/dept) is REJECTED
  await assertFails(
    taDb.collection("notifications").doc("notif_unscoped_fail").set({
      title: "Unscoped Global Alert",
      body: "Trying to notify everyone across all departments",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetYear: "ALL",
      isUrgent: true,
      urgentType: "CUSTOM",
      senderUid: TA_UID,
      senderName: "Eng. Mahmoud TA",
      createdAt: pastDate(),
    })
  );

  // Cross-department & cross-year Doctor/TA alert is REJECTED
  await assertFails(
    taDb.collection("notifications").doc("notif_cross_dept_fail").set({
      title: "Cross Dept Alert",
      body: "Outside assigned dept and year",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetDepartmentId: "dept_civil",
      targetYear: "الفرقة الثالثة",
      isUrgent: true,
      urgentType: "ROOM_CHANGE",
      senderUid: TA_UID,
      senderName: "Eng. Mahmoud TA",
      createdAt: pastDate(),
    })
  );

  // Invalid urgentType enum is REJECTED even from Admin
  await assertFails(
    adminDb.collection("notifications").doc("notif_bad_urgent_enum").set({
      title: "Invalid Type",
      body: "Testing strict urgentType enum validation",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetYear: "الفرقة الأولى",
      isUrgent: true,
      urgentType: "INVALID_ENUM",
      senderUid: ADMIN_UID,
      senderName: "Dr. Carol",
      createdAt: pastDate(),
    })
  );

  // Student CANNOT create any notification
  await assertFails(
    aliceDb.collection("notifications").doc("notif_student_hack").set({
      title: "Student Fake Alert",
      body: "Should never succeed",
      category: "ANNOUNCEMENT",
      targetUid: "ALL",
      targetYear: "الفرقة الأولى",
      isUrgent: true,
      urgentType: "CANCELLED",
      senderUid: STUDENT_A,
      senderName: "Alice Student",
      createdAt: pastDate(),
    })
  );
});
