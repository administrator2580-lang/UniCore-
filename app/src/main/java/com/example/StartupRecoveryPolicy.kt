package com.example

/**
 * Pure-Kotlin state & diagnostic policy for [StartupCrashGuard].
 * Kept framework-free so startup escalation, Safe Boot recovery, version-upgrade auto-reset,
 * and sanitized diagnostic codes can be verified with offline JVM unit tests.
 */
object StartupRecoveryPolicy {

    const val STARTUP_WINDOW_MS = 8_000L
    const val FULL_RECOVERY_THRESHOLD = 2
    const val SAFE_BOOT_ESCALATION_THRESHOLD = 3

    data class CrashGuardState(
        val consecutiveStartupCrashes: Int = 0,
        val fullRecoveryMode: Boolean = false,
        val safeBootMode: Boolean = false,
        val isolateAds: Boolean = false,
        val lastVersionCode: Long = -1L
    )

    data class CrashEvaluation(
        val nextState: CrashGuardState,
        val diagnosticCode: String,
        val crashedDuringStartup: Boolean
    )

    fun shouldResetForVersionUpdate(
        storedVersionCode: Long,
        currentVersionCode: Long
    ): Boolean {
        if (currentVersionCode <= 0L) return false
        return storedVersionCode != currentVersionCode
    }

    fun isWithinStartupWindow(
        lastLaunchMs: Long,
        nowMs: Long,
        windowMs: Long = STARTUP_WINDOW_MS
    ): Boolean {
        if (lastLaunchMs <= 0L) return true
        val elapsed = nowMs - lastLaunchMs
        return elapsed in 0L..windowMs
    }

    fun buildSanitizedDiagnosticCode(
        error: Throwable,
        stage: String
    ): String {
        val root = generateSequence(error) { it.cause }.lastOrNull() ?: error
        val rawName = root::class.java.simpleName
            .ifBlank { error::class.java.simpleName }
            .ifBlank { "StartupError" }
            .replace(Regex("[^A-Za-z0-9_]"), "")
            .take(36)
            .ifBlank { "StartupError" }
        val cleanStage = stage.trim()
            .replace(Regex("[^A-Za-z0-9_.-]"), "_")
            .take(28)
            .ifBlank { "init" }
        return "Ref: $rawName@$cleanStage"
    }

    fun evaluateCrash(
        currentState: CrashGuardState,
        error: Throwable,
        stage: String,
        isMainThread: Boolean,
        isAdsRelated: Boolean,
        lastLaunchMs: Long,
        nowMs: Long
    ): CrashEvaluation {
        val crashedDuringStartup = isWithinStartupWindow(lastLaunchMs, nowMs)
        val nextCount = if (crashedDuringStartup && isMainThread) {
            (currentState.consecutiveStartupCrashes + 1).coerceAtMost(20)
        } else {
            currentState.consecutiveStartupCrashes
        }

        val shouldLockFullRecovery = if (isMainThread && crashedDuringStartup) {
            if (currentState.safeBootMode) {
                nextCount >= SAFE_BOOT_ESCALATION_THRESHOLD
            } else {
                !isAdsRelated && nextCount >= FULL_RECOVERY_THRESHOLD
            }
        } else {
            currentState.fullRecoveryMode
        }

        val nextState = currentState.copy(
            consecutiveStartupCrashes = nextCount,
            fullRecoveryMode = shouldLockFullRecovery,
            isolateAds = currentState.isolateAds || isAdsRelated || crashedDuringStartup
        )
        return CrashEvaluation(
            nextState = nextState,
            diagnosticCode = buildSanitizedDiagnosticCode(error, stage),
            crashedDuringStartup = crashedDuringStartup
        )
    }

    fun shouldRecordDiagnostic(
        isMainThread: Boolean,
        isFatalVmError: Boolean,
        isDebugBuild: Boolean
    ): Boolean = isDebugBuild || isMainThread || isFatalVmError

    fun shouldShowInAppBanner(
        safeBootActive: Boolean,
        hasCrashSummary: Boolean,
        isDebugBuild: Boolean
    ): Boolean = safeBootActive || (isDebugBuild && hasCrashSummary)

    fun stateOnActivateSafeBoot(currentVersionCode: Long): CrashGuardState = CrashGuardState(
        consecutiveStartupCrashes = 0,
        fullRecoveryMode = false,
        safeBootMode = true,
        isolateAds = true,
        lastVersionCode = currentVersionCode
    )

    fun stateOnClearAndResumeFull(currentVersionCode: Long): CrashGuardState = CrashGuardState(
        consecutiveStartupCrashes = 0,
        fullRecoveryMode = false,
        safeBootMode = false,
        isolateAds = false,
        lastVersionCode = currentVersionCode
    )

    fun stateOnHealthyLaunch(currentState: CrashGuardState): CrashGuardState =
        currentState.copy(
            consecutiveStartupCrashes = 0,
            fullRecoveryMode = false
        )
}
