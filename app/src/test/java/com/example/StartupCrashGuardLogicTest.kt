package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupCrashGuardLogicTest {

    @Test
    fun evaluateCrash_requiresConsecutiveStartupCrashesBeforeLockingFullRecovery() {
        val err = IllegalStateException("Recaptcha initialization failure for users/secret_uid")
        val launchMs = 10_000L

        val first = StartupRecoveryPolicy.evaluateCrash(
            currentState = StartupRecoveryPolicy.CrashGuardState(lastVersionCode = 1L),
            error = err,
            stage = "app_check",
            isMainThread = true,
            isAdsRelated = false,
            lastLaunchMs = launchMs,
            nowMs = launchMs + 1_500L
        )
        assertEquals(1, first.nextState.consecutiveStartupCrashes)
        assertFalse(first.nextState.fullRecoveryMode)
        assertTrue(first.crashedDuringStartup)
        assertEquals("Ref: IllegalStateException@app_check", first.diagnosticCode)

        val second = StartupRecoveryPolicy.evaluateCrash(
            currentState = first.nextState,
            error = err,
            stage = "app_check",
            isMainThread = true,
            isAdsRelated = false,
            lastLaunchMs = launchMs,
            nowMs = launchMs + 2_500L
        )
        assertEquals(2, second.nextState.consecutiveStartupCrashes)
        assertTrue(second.nextState.fullRecoveryMode)
    }

    @Test
    fun evaluateCrash_ignoresBackgroundThreadForFullRecoveryEscalation() {
        val err = RuntimeException("Background worker socket closed")
        val launchMs = 50_000L
        val res = StartupRecoveryPolicy.evaluateCrash(
            currentState = StartupRecoveryPolicy.CrashGuardState(),
            error = err,
            stage = "compose_root",
            isMainThread = false,
            isAdsRelated = false,
            lastLaunchMs = launchMs,
            nowMs = launchMs + 500L
        )
        assertEquals(0, res.nextState.consecutiveStartupCrashes)
        assertFalse(res.nextState.fullRecoveryMode)
    }

    @Test
    fun safeBootState_resetsLockAndAllowsBootingWithoutImmediateRelock() {
        val safeState = StartupRecoveryPolicy.stateOnActivateSafeBoot(currentVersionCode = 2L)
        assertTrue(safeState.safeBootMode)
        assertTrue(safeState.isolateAds)
        assertFalse(safeState.fullRecoveryMode)
        assertEquals(0, safeState.consecutiveStartupCrashes)

        val firstHitInSafeBoot = StartupRecoveryPolicy.evaluateCrash(
            currentState = safeState,
            error = SecurityException("Restricted background alarm"),
            stage = "compose_safe_boot",
            isMainThread = true,
            isAdsRelated = false,
            lastLaunchMs = 100_000L,
            nowMs = 101_000L
        )
        assertFalse(firstHitInSafeBoot.nextState.fullRecoveryMode)
        assertEquals(1, firstHitInSafeBoot.nextState.consecutiveStartupCrashes)
    }

    @Test
    fun shouldResetForVersionUpdate_detectsAppUpgradeAndIgnoresSameVersion() {
        assertTrue(StartupRecoveryPolicy.shouldResetForVersionUpdate(storedVersionCode = 1L, currentVersionCode = 2L))
        assertTrue(StartupRecoveryPolicy.shouldResetForVersionUpdate(storedVersionCode = -1L, currentVersionCode = 1L))
        assertFalse(StartupRecoveryPolicy.shouldResetForVersionUpdate(storedVersionCode = 2L, currentVersionCode = 2L))
        assertFalse(StartupRecoveryPolicy.shouldResetForVersionUpdate(storedVersionCode = 1L, currentVersionCode = 0L))
    }

    @Test
    fun buildSanitizedDiagnosticCode_masksSensitiveDetailsAndUsesRootCause() {
        val root = SecurityException("token=abc123 path=/data/user/0/secret email=admin@uni.edu")
        val wrapped = RuntimeException("outer failure", root)
        val code = StartupRecoveryPolicy.buildSanitizedDiagnosticCode(wrapped, "app_check/init")
        assertEquals("Ref: SecurityException@app_check_init", code)
        assertFalse(code.contains("token"))
        assertFalse(code.contains("admin@uni.edu"))
        assertFalse(code.contains("/data"))
    }

    @Test
    fun isWithinStartupWindow_respectsEightSecondBoundary() {
        assertTrue(StartupRecoveryPolicy.isWithinStartupWindow(lastLaunchMs = 0L, nowMs = 50_000L))
        assertTrue(StartupRecoveryPolicy.isWithinStartupWindow(lastLaunchMs = 10_000L, nowMs = 18_000L))
        assertFalse(StartupRecoveryPolicy.isWithinStartupWindow(lastLaunchMs = 10_000L, nowMs = 18_001L))
        assertFalse(StartupRecoveryPolicy.isWithinStartupWindow(lastLaunchMs = 20_000L, nowMs = 19_000L))
    }

    @Test
    fun releaseDiagnosticPolicy_ignoresBackgroundExceptionsAndHidesNormalLaunchBanner() {
        // Release build ignores non-fatal background SDK FileNotFoundException for banners
        assertFalse(
            StartupRecoveryPolicy.shouldRecordDiagnostic(
                isMainThread = false,
                isFatalVmError = false,
                isDebugBuild = false
            )
        )
        assertTrue(
            StartupRecoveryPolicy.shouldRecordDiagnostic(
                isMainThread = false,
                isFatalVmError = false,
                isDebugBuild = true
            )
        )
        assertTrue(
            StartupRecoveryPolicy.shouldRecordDiagnostic(
                isMainThread = true,
                isFatalVmError = false,
                isDebugBuild = false
            )
        )

        // Banner only shows in Release when Safe Boot is active; never on normal healthy boots
        assertFalse(
            StartupRecoveryPolicy.shouldShowInAppBanner(
                safeBootActive = false,
                hasCrashSummary = true,
                isDebugBuild = false
            )
        )
        assertTrue(
            StartupRecoveryPolicy.shouldShowInAppBanner(
                safeBootActive = true,
                hasCrashSummary = false,
                isDebugBuild = false
            )
        )
        assertTrue(
            StartupRecoveryPolicy.shouldShowInAppBanner(
                safeBootActive = false,
                hasCrashSummary = true,
                isDebugBuild = true
            )
        )
    }
}
