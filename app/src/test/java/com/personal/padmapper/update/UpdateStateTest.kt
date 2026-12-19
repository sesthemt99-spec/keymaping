package com.personal.padmapper.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateStateTest {

    @Test fun percentNormalCase() {
        assertEquals(50, DownloadState.Progress(50, 100).percent)
        assertEquals(0, DownloadState.Progress(0, 100).percent)
        assertEquals(100, DownloadState.Progress(100, 100).percent)
    }

    @Test fun percentIsZeroWhenTotalUnknown() {
        // 서버가 Content-Length 를 안 주는 경우(total <= 0) 0%로 처리하고, 나누기 예외도 없어야 한다
        assertEquals(0, DownloadState.Progress(1234, 0).percent)
        assertEquals(0, DownloadState.Progress(0, -1).percent)
    }

    @Test fun percentClampsAboveHundred() {
        // 청크 전송 등으로 bytesRead 가 선언된 total 을 넘는 경우에도 100을 넘지 않아야 한다
        assertEquals(100, DownloadState.Progress(150, 100).percent)
    }

    @Test fun percentRoundsDownToWholeNumber() {
        assertEquals(33, DownloadState.Progress(1, 3).percent)
    }

    // ───────────────────────── UpdateErrorCode.forHttpStatus ─────────────────────────

    @Test fun httpStatusMapsRateLimitCodes() {
        assertEquals(UpdateErrorCode.RATE_LIMITED, UpdateErrorCode.forHttpStatus(403))
        assertEquals(UpdateErrorCode.RATE_LIMITED, UpdateErrorCode.forHttpStatus(429))
    }

    @Test fun httpStatusMapsNotFound() {
        assertEquals(UpdateErrorCode.NOT_FOUND, UpdateErrorCode.forHttpStatus(404))
    }

    @Test fun httpStatusMapsServerErrorsToNetwork() {
        assertEquals(UpdateErrorCode.NETWORK, UpdateErrorCode.forHttpStatus(500))
        assertEquals(UpdateErrorCode.NETWORK, UpdateErrorCode.forHttpStatus(503))
    }

    @Test fun httpStatusMapsUnknownCodesToUnknown() {
        assertEquals(UpdateErrorCode.UNKNOWN, UpdateErrorCode.forHttpStatus(418))
    }

    // ───────────────────────────────── toFlowState ─────────────────────────────────

    private fun release(tag: String) = ReleaseInfo(
        tagName = tag, name = "", body = "", htmlUrl = "", assets = emptyList()
    )

    @Test fun toFlowStateSuccessNewerVersionIsAvailable() {
        val fetch = ReleaseFetchResult.Success(release("v1.8.0"))
        val state = toFlowState(fetch, currentVersionName = "1.7.0", currentVersionCode = 1)
        assertTrue(state is UpdateFlowState.Available)
        assertEquals("v1.8.0", (state as UpdateFlowState.Available).release.tagName)
    }

    @Test fun toFlowStateSuccessSameVersionIsUpToDate() {
        val fetch = ReleaseFetchResult.Success(release("v1.7.0"))
        val state = toFlowState(fetch, currentVersionName = "1.7.0", currentVersionCode = 1)
        assertTrue(state is UpdateFlowState.UpToDate)
        assertEquals("1.7.0", (state as UpdateFlowState.UpToDate).currentVersion)
    }

    @Test fun toFlowStateSuccessWithBlankTagIsInvalidResponse() {
        // GitHub가 응답은 200으로 줬지만 tag_name 이 없는(파싱 실패에 가까운) 손상된 응답
        val fetch = ReleaseFetchResult.Success(release(""))
        val state = toFlowState(fetch, currentVersionName = "1.7.0", currentVersionCode = 1)
        assertTrue(state is UpdateFlowState.Failed)
        assertEquals(UpdateErrorCode.INVALID_RESPONSE, (state as UpdateFlowState.Failed).code)
    }

    @Test fun toFlowStateHttpErrorMapsToMatchingCode() {
        val state403 = toFlowState(ReleaseFetchResult.HttpError(403), "1.7.0", 1)
        assertEquals(UpdateErrorCode.RATE_LIMITED, (state403 as UpdateFlowState.Failed).code)

        val state404 = toFlowState(ReleaseFetchResult.HttpError(404), "1.7.0", 1)
        assertEquals(UpdateErrorCode.NOT_FOUND, (state404 as UpdateFlowState.Failed).code)
    }

    @Test fun toFlowStateNetworkErrorMapsToNetworkCode() {
        val state = toFlowState(ReleaseFetchResult.NetworkError("시간 초과"), "1.7.0", 1)
        assertTrue(state is UpdateFlowState.Failed)
        assertEquals(UpdateErrorCode.NETWORK, (state as UpdateFlowState.Failed).code)
        assertEquals("시간 초과", state.message)
    }

    @Test fun toFlowStateNotModifiedReusesCachedJsonForComparison() {
        // 304 응답(본문 없음)이어도 캐시해 둔 직전 JSON으로 똑같이 새 버전 여부를 판단해야 한다
        val cachedJson = """{"tag_name":"v1.9.0","assets":[]}"""
        val state = toFlowState(ReleaseFetchResult.NotModified, "1.7.0", 1, cachedJsonForNotModified = cachedJson)
        assertTrue(state is UpdateFlowState.Available)
        assertEquals("v1.9.0", (state as UpdateFlowState.Available).release.tagName)
    }

    @Test fun toFlowStateNotModifiedWithoutCacheIsInvalidResponse() {
        // 캐시가 비어 있는데 서버가 304 를 줄 리는 없지만, 방어적으로 처리돼야 한다
        val state = toFlowState(ReleaseFetchResult.NotModified, "1.7.0", 1, cachedJsonForNotModified = "")
        assertTrue(state is UpdateFlowState.Failed)
        assertEquals(UpdateErrorCode.INVALID_RESPONSE, (state as UpdateFlowState.Failed).code)
    }

    // ───────────────────────────── rateLimitCooldownMs ─────────────────────────────
    // 우선순위: Retry-After(초) → X-RateLimit-Reset(epoch 초) → 기본값(15분), 항상 0..6시간으로 clamp.

    @Test fun rateLimitCooldownPrefersRetryAfterOverResetHeader() {
        val ms = rateLimitCooldownMs(retryAfterSeconds = 30, rateLimitResetEpochSeconds = 999_999_999_999L, nowMs = 0L)
        assertEquals(30_000L, ms)
    }

    @Test fun rateLimitCooldownFallsBackToResetHeaderWhenNoRetryAfter() {
        val ms = rateLimitCooldownMs(retryAfterSeconds = null, rateLimitResetEpochSeconds = 100L, nowMs = 40_000L)
        // reset 은 epoch 초(100 * 1000 = 100_000ms) - now(40_000ms) = 60_000ms 남음
        assertEquals(60_000L, ms)
    }

    @Test fun rateLimitCooldownFallsBackToDefaultWhenNeitherHeaderPresent() {
        val ms = rateLimitCooldownMs(retryAfterSeconds = null, rateLimitResetEpochSeconds = null, nowMs = 0L)
        assertEquals(DEFAULT_RATE_LIMIT_COOLDOWN_MS, ms)
    }

    @Test fun rateLimitCooldownClampsToMaxSixHours() {
        // 서버가 비정상적으로 긴 Retry-After(24시간)를 주더라도 6시간을 넘기지 않아야 한다
        val ms = rateLimitCooldownMs(retryAfterSeconds = 24 * 60 * 60, rateLimitResetEpochSeconds = null, nowMs = 0L)
        assertEquals(MAX_RATE_LIMIT_COOLDOWN_MS, ms)
    }

    @Test fun rateLimitCooldownClampsNegativeToZeroWhenResetAlreadyPassed() {
        // X-RateLimit-Reset 이 이미 지난 과거 시각이면 음수가 아니라 0 으로 clamp 돼야 한다
        val ms = rateLimitCooldownMs(retryAfterSeconds = null, rateLimitResetEpochSeconds = 10L, nowMs = 999_999L)
        assertEquals(0L, ms)
    }

    @Test fun rateLimitCooldownIgnoresZeroOrNegativeRetryAfter() {
        // Retry-After: 0 같은 비정상 값은 무시하고 다음 우선순위(기본값)로 넘어가야 한다
        val ms = rateLimitCooldownMs(retryAfterSeconds = 0, rateLimitResetEpochSeconds = null, nowMs = 0L)
        assertEquals(DEFAULT_RATE_LIMIT_COOLDOWN_MS, ms)
    }

    // ───────────────────────────────── planCleanup ─────────────────────────────────

    private val partMax = 24 * 60 * 60 * 1000L
    private val apkMax = 6 * 60 * 60 * 1000L

    @Test fun planCleanupKeepsFreshPartFile() {
        val plan = planCleanup(
            listOf(CleanupCandidate("/u/a.apk.part", "a.apk.part", ageMs = 60_000L)),
            installRequestedPath = "", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertTrue(plan.pathsToDelete.isEmpty())
    }

    @Test fun planCleanupDeletesStalePartFileOlderThan24h() {
        val plan = planCleanup(
            listOf(CleanupCandidate("/u/a.apk.part", "a.apk.part", ageMs = partMax + 1)),
            installRequestedPath = "", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertEquals(listOf("/u/a.apk.part"), plan.pathsToDelete)
    }

    @Test fun planCleanupDeletesCompletedApkOlderThan6h() {
        val plan = planCleanup(
            listOf(CleanupCandidate("/u/a.apk", "a.apk", ageMs = apkMax + 1)),
            installRequestedPath = "", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertEquals(listOf("/u/a.apk"), plan.pathsToDelete)
    }

    @Test fun planCleanupKeepsFreshCompletedApk() {
        val plan = planCleanup(
            listOf(CleanupCandidate("/u/a.apk", "a.apk", ageMs = 60_000L)),
            installRequestedPath = "", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertTrue(plan.pathsToDelete.isEmpty())
    }

    @Test fun planCleanupAlwaysDeletesOrphanedSha256RegardlessOfAge() {
        val plan = planCleanup(
            listOf(CleanupCandidate("/u/a.apk.sha256", "a.apk.sha256", ageMs = 1L)),
            installRequestedPath = "", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertEquals(listOf("/u/a.apk.sha256"), plan.pathsToDelete)
    }

    @Test fun planCleanupDeletesInstallRequestedApkRegardlessOfAgeAndClearsFlag() {
        val plan = planCleanup(
            listOf(CleanupCandidate("/u/a.apk", "a.apk", ageMs = 1L)), // 방금 받았어도
            installRequestedPath = "/u/a.apk", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertEquals(listOf("/u/a.apk"), plan.pathsToDelete)
        assertTrue(plan.clearInstallRequestedFlag)
    }

    @Test fun planCleanupClearsInstallRequestedFlagEvenWhenFileAlreadyGone() {
        // 추적하던 경로가 후보 목록에 아예 없으면(이미 다른 수단으로 사라짐) 그래도 플래그는 비워야 한다
        val plan = planCleanup(
            emptyList(), installRequestedPath = "/u/gone.apk", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertTrue(plan.pathsToDelete.isEmpty())
        assertTrue(plan.clearInstallRequestedFlag)
    }

    @Test fun planCleanupDoesNotTouchFlagWhenNoInstallWasRequested() {
        val plan = planCleanup(
            listOf(CleanupCandidate("/u/a.apk", "a.apk", ageMs = 60_000L)),
            installRequestedPath = "", partMaxAgeMs = partMax, apkMaxAgeMs = apkMax
        )
        assertFalse(plan.clearInstallRequestedFlag)
    }
}
