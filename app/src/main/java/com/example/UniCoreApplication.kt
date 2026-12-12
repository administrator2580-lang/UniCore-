package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import android.util.Log
import com.example.data.cache.UniCoreCacheManager
import com.example.notifications.UniCoreNotificationManager
import com.google.firebase.FirebaseApp
import java.io.File

/**
 * Tracks cold-start crashes from attachBaseContext through UI startup.
 * - Non-fatal background SDK crashes (e.g., AdMob/WorkManager/WebView workers) are recorded and
 *   isolated cleanly without crashing the UI process.
 * - Main-thread startup crashes require consecutive startup failures before engaging
 *   [SafeRecoveryScreen], auto-reset on app upgrades, and support a genuine stripped [isSafeBootActive]
 *   mode that bypasses optional startup subsystems (App Check reCAPTCHA, alarms, Drive preload, clock probe).
 */
object StartupCrashGuard {
    private const val PREFS_NAME = "unicore_startup_guard"
    private const val KEY_LAST_CRASH = "last_crash_summary"
    private const val KEY_DIAGNOSTIC_CODE = "recovery_diagnostic_code"
    private const val KEY_ISOLATE_ADS = "isolate_ads_safe_mode"
    private const val KEY_FULL_RECOVERY = "full_safe_recovery_mode"
    private const val KEY_SAFE_BOOT = "safe_boot_active"
    private const val KEY_CONSECUTIVE_CRASHES = "consecutive_startup_crashes"
    private const val KEY_LAUNCH_TIMESTAMP = "last_launch_ms"
    private const val KEY_LAST_VERSION_CODE = "last_version_code"
    private const val KEY_STARTUP_STAGE = "last_startup_stage"
    private const val CRASH_FILE_NAME = "unicore_startup_crash.log"

    @Volatile
    private var handlerInstalled = false

    @Volatile
    private var currentStage: String = "attach_base"

    fun installUncaughtHandlerEarly(base: Context) {
        if (handlerInstalled) return
        handlerInstalled = true
        val safeContext = runCatching { base.applicationContext }.getOrNull() ?: base
        resetRecoveryIfAppUpdated(safeContext)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val isMainThread = runCatching {
                Looper.getMainLooper()?.thread === thread
            }.getOrDefault(true)
            val isFatalVmError = throwable is VirtualMachineError

            recordFatalCrash(safeContext, thread.name, throwable, isMainThread)

            if (!isMainThread && !isFatalVmError) {
                if (BuildConfig.DEBUG) {
                    Log.e(
                        "StartupCrashGuard",
                        "Prevented crash from background thread '${thread.name}'",
                        throwable
                    )
                }
                return@setDefaultUncaughtExceptionHandler
            }

            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun resetRecoveryIfAppUpdated(context: Context) {
        runCatching {
            val appCtx = runCatching { context.applicationContext }.getOrNull() ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val storedVersion = prefs.getLong(KEY_LAST_VERSION_CODE, -1L)
            val currentVersion = BuildConfig.VERSION_CODE.toLong()
            if (StartupRecoveryPolicy.shouldResetForVersionUpdate(storedVersion, currentVersion)) {
                runCatching { File(appCtx.filesDir, CRASH_FILE_NAME).delete() }
                prefs.edit()
                    .remove(KEY_LAST_CRASH)
                    .remove(KEY_DIAGNOSTIC_CODE)
                    .putInt(KEY_CONSECUTIVE_CRASHES, 0)
                    .putBoolean(KEY_FULL_RECOVERY, false)
                    .putBoolean(KEY_SAFE_BOOT, false)
                    .putBoolean(KEY_ISOLATE_ADS, false)
                    .putLong(KEY_LAST_VERSION_CODE, currentVersion)
                    .commit()
            }
        }
    }

    fun recordStage(context: Context, stage: String) {
        currentStage = stage
        runCatching {
            val appCtx = runCatching { context.applicationContext }.getOrNull() ?: context
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_STARTUP_STAGE, stage)
                .apply()
        }
    }

    fun recordLaunchStart(context: Context) {
        runCatching {
            val appCtx = runCatching { context.applicationContext }.getOrNull() ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putLong(KEY_LAUNCH_TIMESTAMP, System.currentTimeMillis())
                .putLong(KEY_LAST_VERSION_CODE, BuildConfig.VERSION_CODE.toLong())
                .apply()
        }
    }

    fun recordFatalCrash(
        context: Context,
        threadName: String,
        error: Throwable,
        isMainThread: Boolean = true
    ) {
        runCatching {
            val appCtx = runCatching { context.applicationContext }.getOrNull() ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val launchMs = prefs.getLong(KEY_LAUNCH_TIMESTAMP, 0L)
            val stage = prefs.getString(KEY_STARTUP_STAGE, currentStage).orEmpty().ifBlank { currentStage }
            val root = generateSequence(error) { it.cause }.lastOrNull() ?: error
            val fullTrace = runCatching { error.stackTraceToString() }.getOrDefault("")
            val isAdsRelated = fullTrace.contains("gms.ads", ignoreCase = true) ||
                fullTrace.contains("admob", ignoreCase = true) ||
                fullTrace.contains("MobileAds", ignoreCase = true) ||
                fullTrace.contains("AdView", ignoreCase = true) ||
                fullTrace.contains("dynamite", ignoreCase = true) ||
                threadName.contains("AdWorker", ignoreCase = true)

            val shouldRecord = StartupRecoveryPolicy.shouldRecordDiagnostic(
                isMainThread = isMainThread,
                isFatalVmError = error is VirtualMachineError,
                isDebugBuild = BuildConfig.DEBUG
            )
            if (!shouldRecord) {
                if (isAdsRelated) {
                    prefs.edit().putBoolean(KEY_ISOLATE_ADS, true).apply()
                }
                return@runCatching
            }

            val currentState = StartupRecoveryPolicy.CrashGuardState(
                consecutiveStartupCrashes = prefs.getInt(KEY_CONSECUTIVE_CRASHES, 0),
                fullRecoveryMode = prefs.getBoolean(KEY_FULL_RECOVERY, false),
                safeBootMode = prefs.getBoolean(KEY_SAFE_BOOT, false),
                isolateAds = prefs.getBoolean(KEY_ISOLATE_ADS, false),
                lastVersionCode = prefs.getLong(KEY_LAST_VERSION_CODE, BuildConfig.VERSION_CODE.toLong())
            )
            val evaluation = StartupRecoveryPolicy.evaluateCrash(
                currentState = currentState,
                error = error,
                stage = stage,
                isMainThread = isMainThread,
                isAdsRelated = isAdsRelated,
                lastLaunchMs = launchMs,
                nowMs = System.currentTimeMillis()
            )

            val summary = if (BuildConfig.DEBUG) {
                val trace = root.stackTrace.take(8).joinToString("\n") { frame ->
                    "  at ${frame.className.substringAfterLast('.')}.${frame.methodName}(${frame.fileName}:${frame.lineNumber})"
                }
                buildString {
                    append("${error::class.java.simpleName}: ${error.message ?: "Unknown error"}")
                    if (root !== error) {
                        append("\nCause: ${root::class.java.simpleName}: ${root.message ?: "Unknown"}")
                    }
                    append("\nStage: $stage | Thread: $threadName")
                    if (trace.isNotBlank()) {
                        append("\n$trace")
                    }
                }.take(1800)
            } else {
                evaluation.diagnosticCode
            }

            if (BuildConfig.DEBUG) {
                runCatching {
                    File(appCtx.filesDir, CRASH_FILE_NAME).writeText(summary)
                }
            }

            val next = evaluation.nextState
            prefs.edit()
                .putString(KEY_LAST_CRASH, summary)
                .putString(KEY_DIAGNOSTIC_CODE, evaluation.diagnosticCode)
                .putInt(KEY_CONSECUTIVE_CRASHES, next.consecutiveStartupCrashes)
                .putBoolean(KEY_ISOLATE_ADS, next.isolateAds)
                .putBoolean(KEY_FULL_RECOVERY, next.fullRecoveryMode)
                .putBoolean(KEY_SAFE_BOOT, next.safeBootMode)
                .putLong(KEY_LAST_VERSION_CODE, BuildConfig.VERSION_CODE.toLong())
                .commit()
        }
    }

    fun markHealthyLaunch(context: Context) {
        runCatching {
            val appCtx = context.applicationContext ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val currentState = StartupRecoveryPolicy.CrashGuardState(
                consecutiveStartupCrashes = prefs.getInt(KEY_CONSECUTIVE_CRASHES, 0),
                fullRecoveryMode = prefs.getBoolean(KEY_FULL_RECOVERY, false),
                safeBootMode = prefs.getBoolean(KEY_SAFE_BOOT, false),
                isolateAds = prefs.getBoolean(KEY_ISOLATE_ADS, false),
                lastVersionCode = prefs.getLong(KEY_LAST_VERSION_CODE, BuildConfig.VERSION_CODE.toLong())
            )
            val next = StartupRecoveryPolicy.stateOnHealthyLaunch(currentState)
            val editor = prefs.edit()
                .putInt(KEY_CONSECUTIVE_CRASHES, next.consecutiveStartupCrashes)
                .putBoolean(KEY_FULL_RECOVERY, next.fullRecoveryMode)
            if (!BuildConfig.DEBUG && !next.safeBootMode) {
                editor.remove(KEY_LAST_CRASH).remove(KEY_DIAGNOSTIC_CODE)
            }
            editor.apply()
        }
    }

    fun isAdIsolationActive(context: Context): Boolean {
        return runCatching {
            val appCtx = context.applicationContext ?: context
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ISOLATE_ADS, false)
        }.getOrDefault(false)
    }

    fun isSafeBootActive(context: Context): Boolean {
        return runCatching {
            val appCtx = context.applicationContext ?: context
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_SAFE_BOOT, false)
        }.getOrDefault(false)
    }

    fun isFullRecoveryMode(context: Context): Boolean {
        return runCatching {
            val appCtx = context.applicationContext ?: context
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_FULL_RECOVERY, false)
        }.getOrDefault(false)
    }

    fun getLastDiagnosticCode(context: Context): String? {
        return runCatching {
            val appCtx = context.applicationContext ?: context
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_DIAGNOSTIC_CODE, null)
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun getLastCrashSummary(context: Context): String? {
        return runCatching {
            val appCtx = context.applicationContext ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val fromPrefs = prefs.getString(KEY_LAST_CRASH, null)?.takeIf { it.isNotBlank() }
            if (fromPrefs != null) {
                fromPrefs
            } else if (BuildConfig.DEBUG) {
                val file = File(appCtx.filesDir, CRASH_FILE_NAME)
                if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
            } else {
                getLastDiagnosticCode(appCtx)
            }
        }.getOrNull()
    }

    fun activateSafeBoot(context: Context) {
        runCatching {
            val appCtx = context.applicationContext ?: context
            val next = StartupRecoveryPolicy.stateOnActivateSafeBoot(BuildConfig.VERSION_CODE.toLong())
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ISOLATE_ADS, next.isolateAds)
                .putBoolean(KEY_SAFE_BOOT, next.safeBootMode)
                .putBoolean(KEY_FULL_RECOVERY, next.fullRecoveryMode)
                .putInt(KEY_CONSECUTIVE_CRASHES, next.consecutiveStartupCrashes)
                .putLong(KEY_LAST_VERSION_CODE, next.lastVersionCode)
                .putLong(KEY_LAUNCH_TIMESTAMP, System.currentTimeMillis())
                .commit()
        }
    }

    fun bootWithoutAds(context: Context) {
        activateSafeBoot(context)
    }

    fun clearCrashStateAndResumeAds(context: Context) {
        runCatching {
            val appCtx = context.applicationContext ?: context
            File(appCtx.filesDir, CRASH_FILE_NAME).delete()
            val next = StartupRecoveryPolicy.stateOnClearAndResumeFull(BuildConfig.VERSION_CODE.toLong())
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_CRASH)
                .remove(KEY_DIAGNOSTIC_CODE)
                .putBoolean(KEY_ISOLATE_ADS, next.isolateAds)
                .putBoolean(KEY_SAFE_BOOT, next.safeBootMode)
                .putBoolean(KEY_FULL_RECOVERY, next.fullRecoveryMode)
                .putInt(KEY_CONSECUTIVE_CRASHES, next.consecutiveStartupCrashes)
                .putLong(KEY_LAST_VERSION_CODE, next.lastVersionCode)
                .putLong(KEY_LAUNCH_TIMESTAMP, System.currentTimeMillis())
                .commit()
        }
    }

    fun resetLocalRecoveryCaches(context: Context) {
        runCatching {
            val appCtx = context.applicationContext ?: context
            UniCoreCacheManager.clearTransientCaches(appCtx)
            runCatching { File(appCtx.filesDir, "drive_index.json").delete() }
            runCatching { File(appCtx.filesDir, "schedule_timetables_v1.json").delete() }
            runCatching { appCtx.cacheDir?.deleteRecursively() }
            clearCrashStateAndResumeAds(appCtx)
        }
    }

    fun dismissLastCrashOnly(context: Context) {
        runCatching {
            val appCtx = context.applicationContext ?: context
            File(appCtx.filesDir, CRASH_FILE_NAME).delete()
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_CRASH)
                .remove(KEY_DIAGNOSTIC_CODE)
                .apply()
        }
    }
}

/**
 * Custom Application entry point that hooks early crash protection after super.attachBaseContext
 * and initializes Firebase/notification channels safely.
 */
class UniCoreApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        StartupCrashGuard.installUncaughtHandlerEarly(this)
        StartupCrashGuard.recordStage(this, "attach_base")
        StartupCrashGuard.recordLaunchStart(this)
    }

    override fun onCreate() {
        super.onCreate()
        StartupCrashGuard.installUncaughtHandlerEarly(this)
        StartupCrashGuard.recordStage(this, "app_create")
        StartupCrashGuard.recordLaunchStart(this)

        runCatching {
            com.unicore.core.CoreRuntimeConfig.initialize(
                isDebugBuild = BuildConfig.DEBUG,
                firestoreDatabaseId = getString(R.string.firestore_database_id)
            )
        }

        if (!StartupCrashGuard.isFullRecoveryMode(this)) {
            StartupCrashGuard.recordStage(this, "firebase_app_init")
            runCatching {
                if (FirebaseApp.getApps(this).isEmpty()) {
                    FirebaseApp.initializeApp(this)
                }
            }.onFailure { err ->
                if (BuildConfig.DEBUG) Log.e(TAG, "Safe FirebaseApp initialization failed", err)
            }
        }

        if (!StartupCrashGuard.isSafeBootActive(this)) {
            runCatching {
                UniCoreNotificationManager.ensureChannel(this)
            }.onFailure { err ->
                if (BuildConfig.DEBUG) Log.w(TAG, "Safe notification channel setup failed", err)
            }
        }
    }

    private companion object {
        const val TAG = "UniCoreApplication"
    }
}
