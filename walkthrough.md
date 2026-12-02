# Security Summary

**Reviewed Files**: 36
**Issues Resolved**: 6

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Token Claim Evaluation Guard | `firestore.rules` | 31 | `isBootstrappedSuperAdmin()` read `request.auth.token.email` without checking key presence first, producing undefined-property warnings on test tokens. | Low | Fixed | Added `('email' in request.auth.token) && ('email_verified' in request.auth.token)` before reading email claims. |
| Unpublished Quiz Attempt Guard | `firestore.rules` | 1308 | Students could submit `quiz_attempts` against existing draft quizzes (`published == false`) before staff published them. | Medium | Fixed | Required `published == true` and `matchesStudentYear(...)` on the parent `/quizzes/{quizId}` document for non-staff attempt creation; verified in `firestore.test.js` test 25. |
| Release App Check Separation | `app/build.gradle.kts` | 120 | The debug App Check library was included via `implementation(...)` across both debug and release builds. | Medium | Fixed | Switched to `debugImplementation(libs.firebase.appcheck.debug)` and split `AppCheckProviderInstaller.kt` into `src/debug/` and `src/release/` (release uses `RecaptchaAppCheckProviderFactory` only). |
| Production Build Debug Stripping | `desktop-web/vite.config.js` | 58 | When `NODE_ENV=development` was present in the build shell, production `vite build` bundles could retain debug App Check token inputs, test reCAPTCHA keys, and Firebase Console setup hints. | Medium | Fixed | Added compile-time `__UNICORE_IS_PROD__` and `NODE_ENV='production'` enforcement for production builds plus esbuild `console`/`debugger` dropping, stripping dev-only code paths from `desktop-web/dist/assets/`. |
| Injection & URL Safeguards | `desktop-web/src/security/validators.js` | 20 | Text inputs and optional HTTPS links lacked explicit script/query-operator filtering and strict URL host/credential parsing (`new URL`), and several Firestore delete/submit helpers skipped ID or answer-array validation. | Medium | Fixed | Added `containsInjectionPayload`, hardened `validateOptionalHttpsUrl` (blocking credentials, non-HTTPS, loopback/private/link-local/metadata IPs), and enforced `isValidId` and `selectedIndices` bounds in `firestoreService.js`. |
| Safe Error Sanitization & Logging | `InputValidator.kt` / `validators.js` | 301 | Raw exception messages, stack traces, crash recovery text, and internal HTTP/Drive IPC error snippets could surface in production UI alerts or release logs. | Medium | Fixed | Added `UserValidationException` (Android) and `UserValidationError` (Web) + `safeUserErrorMessage(...)` across repositories, ViewModel, and React views, and gated verbose logs/diagnostics behind `BuildConfig.DEBUG` and non-production builds. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Strict Role Protection | `firestore.rules` | `/super_admins`, `/admins`, `/doctors`, `/role_invites`, and `system_settings` writes are limited to `super_admin`; `/users/{uid}` self-creation forces `role == "STUDENT"`, and any `role`, teaching scope, or `accountDisabled` change requires `isSuperAdmin()`. Non-`super_admin` UI role selectors remain hidden/disabled. |
| Secrets & Credentials | `.env.example`, `AppCheckInit.kt`, `desktop-web/src/firebase/config.js` | Zero private keys, service accounts, admin credentials, or raw `GEMINI_API_KEY` values exist in client bundles; Gemini requests use Firebase AI Logic with App Check attestation. |
| Authentication | `AuthHelper.kt`, `desktop-web/src/firebase/config.js` | Uses Google Sign-In (`CredentialManager` on Android, Firebase Google Auth on Web/Desktop) with no custom password stores or anonymous login. |
| HTTPS & Upload Sandboxing | `network_security_config.xml`, `SecureFileValidator.kt`, `validators.js` | Cleartext traffic disabled; uploads enforce magic-byte verification (PDF/PNG/JPEG), size limits (2 MB–5 MB), SHA-256 hashing, and sanitized filenames. |
| Release Build Flags | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `desktop-web/package.json` | Documented follow-ups for release packaging: enable `isMinifyEnabled = true` (`isShrinkResources = true`) in Android `release`, bump `okhttp` (`4.10.0`), and update `firebase` (`11.4.0`), `electron` (`35.0.0`), and `electron-builder` (`25.1.8`) in `desktop-web`. |

## PoC Verification

### 1. Student Submission to Unpublished Draft Quiz
#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Published-State Authorization Check |
| Impact | Medium |
| Affected File | `firestore.rules:1308` |
| Test Scenario | Authenticated student attempts `create` on `/quiz_attempts/{uid}_{quizId}` when parent `/quizzes/{quizId}` has `published: false`. |

#### How It Was Fixed
Added explicit parent document checks requiring `published == true` and `matchesStudentYear(...)` for non-staff quiz attempt creation.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Student sends `create` for `/quiz_attempts/student1_quizDraft` | Enters `match /quiz_attempts/{attemptId}` at `firestore.rules:1290` |
| 2 | Evaluates parent quiz rule at `firestore.rules:1309-1312` | `isStaff()` is `false`; `published == true` evaluates `false` |
| 3 | Emulator executes `firestore.test.js` test 25 | **Rejected (`PERMISSION_DENIED`) while draft; 25/25 tests passed** |

#### Conclusion
**Fix Verified** - Students cannot submit attempts for unpublished quizzes, while published quizzes matching the student's academic year succeed.

### 2. Private-Network / Credentialed Link & Script Payload Injection
#### Summary
| Field | Value |
|---|---|
| Issue Type | Unsafe URL Host / Injection Input Validation |
| Impact | Medium |
| Affected File | `desktop-web/src/security/validators.js:20` |
| Test Scenario | Submitting `https://169.254.169.254/latest/meta-data/`, `https://user:pass@example.com/`, `javascript:alert(1)`, `<script>alert(1)</script>`, or `{"$gt": ""}` to `validateOptionalHttpsUrl` / `validateBoundedText`. |

#### How It Was Fixed
Added `containsInjectionPayload` pattern checks and strict `new URL(...)` parsing rejecting credentials, non-HTTPS protocols, and local/private/link-local hosts.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Input enters `validateOptionalHttpsUrl` or `validateBoundedText` | Checked by `containsInjectionPayload` (`validators.js:20-30`) |
| 2 | Link enters `new URL(trimmed)` and `isPrivateOrLocalHostname` (`validators.js:47-95`) | Rejects `127.*`, `10.*`, `169.254.*`, `192.168.*`, `172.16-31.*`, `::1`, `user:pass@`, and `javascript:` |
| 3 | Node ESM verification script executes all negative & positive cases | **Handled Safely (`ALL_VALIDATOR_CHECKS_PASSED`)** |

#### Conclusion
**Fix Verified** - Disallowed script/operator strings and private/credentialed URLs are rejected before reaching Firestore writes or UI links.

### 3. Production Bundle Stripping of Dev App Check & Console Hints
#### Summary
| Field | Value |
|---|---|
| Issue Type | Debug Configuration & Diagnostic Leakage in Release Builds |
| Impact | Medium |
| Affected File | `desktop-web/vite.config.js:58` |
| Test Scenario | Running `npm --prefix desktop-web run build` in an environment where `NODE_ENV=development` is set. |

#### How It Was Fixed
Forced `NODE_ENV='production'` and compile-time `__UNICORE_IS_PROD__` inside `vite.config.js` production builds and guarded all dev App Check token inputs, test reCAPTCHA site key, and Console hints behind `__UNICORE_IS_PROD__`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `vite build` invokes `defineConfig({ command: 'build', mode: 'production' })` | `isProdBuild` is `true`; `__UNICORE_IS_PROD__` defined as `true` |
| 2 | Rollup + esbuild bundle `config.js`, `aiTutorService.js`, `AuthView.jsx`, `AccountConsoleView.jsx` | Dev branches folded out and `console`/`debugger` dropped |
| 3 | `grep` scans `desktop-web/dist/assets/*.js` | **Zero matches for test reCAPTCHA key, `FIREBASE_APPCHECK_DEBUG_TOKEN` assignment, or Console `Unenforce` instructions** |

#### Conclusion
**Fix Verified** - Production web/desktop builds strip debug App Check tokens, test keys, and internal setup instructions cleanly.
