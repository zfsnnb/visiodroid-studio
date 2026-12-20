package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewIdentityTest {
    private val identity = PreviewIdentity(
        projectPath = "/project",
        sourcePath = "/project/index.html",
        contentType = "HTML",
        previewPath = "/project/index.html",
        runtimeTarget = "local:8080"
    )

    @Test
    fun contentRevisionReloadsSameTargetAndPreservesTitle() {
        val current = PreviewDocumentState(identity, contentRevision = 1, loadKey = 4, pageTitle = "Dashboard")

        val next = reducePreviewDocument(current, identity, contentRevision = 2)

        assertEquals(5, next.loadKey)
        assertEquals("Dashboard", next.pageTitle)
        assertTrue(next.replaceHistoryOnSuccess)
    }

    @Test
    fun targetChangeClearsTitleAndStartsNewLoad() {
        val current = PreviewDocumentState(identity, contentRevision = 1, loadKey = 4, pageTitle = "Dashboard")
        val nextIdentity = identity.copy(sourcePath = "/project/about.html")

        val next = reducePreviewDocument(current, nextIdentity, contentRevision = 1)

        assertEquals(5, next.loadKey)
        assertNull(next.pageTitle)
        assertTrue(next.replaceHistoryOnSuccess)
    }

    @Test
    fun unchangedTargetAndRevisionDoesNotReload() {
        val current = PreviewDocumentState(identity, contentRevision = 2, loadKey = 7, pageTitle = "Dashboard")

        assertEquals(current, reducePreviewDocument(current, identity, contentRevision = 2))
    }

    @Test
    fun firstPreviewRecordsHistoryRootAndRefreshKeepsReplacementPending() {
        val first = PreviewDocumentState(identity, contentRevision = 1)
        val refreshed = reducePreviewDocument(first.copy(replaceHistoryOnSuccess = false), identity, contentRevision = 2)

        assertTrue(first.replaceHistoryOnSuccess)
        assertTrue(refreshed.replaceHistoryOnSuccess)
    }

    @Test
    fun callbackRequiresCurrentTokenUrlIdentityAndLoadKey() {
        val callback = PreviewLoadCallback("token", identity, loadKey = 3, url = "http://127.0.0.1/page")

        assertTrue(callback.matches("token", identity, 3, "http://127.0.0.1/page"))
        assertFalse(callback.matches("old", identity, 3, "http://127.0.0.1/page"))
        assertFalse(callback.matches("token", identity, 2, "http://127.0.0.1/page"))
        assertFalse(callback.matches("token", identity.copy(runtimeTarget = "local:9090"), 3, "http://127.0.0.1/page"))
        assertFalse(callback.matches("token", identity, 3, "http://127.0.0.1/old"))
    }

    @Test
    fun sessionTrackerRejectsOldAndUnprovenTokenlessFinish() {
        val tracker = PreviewSessionTracker()
        val callbackA = PreviewLoadCallback("token-a", identity, loadKey = 3, url = "http://127.0.0.1/a?vds_title_token=token-a")
        val callbackB = PreviewLoadCallback("token-b", identity, loadKey = 4, url = "http://127.0.0.1/b?vds_title_token=token-b")
        val sessionA = tracker.onPageStarted(callbackA.url, callbackA)
        val sessionB = tracker.onPageStarted(callbackB.url, callbackB)

        assertNull(tracker.resolveCurrent(callbackA.url))
        assertEquals(sessionB, tracker.resolveCurrent(callbackB.url))
        assertNull(tracker.resolveCurrent("http://127.0.0.1/redirected"))
        assertFalse(tracker.isLatest(sessionA))
        assertTrue(tracker.isLatest(sessionB))
    }

    @Test
    fun sessionTrackerRejectsStartedUrlWithAnotherLoadToken() {
        val tracker = PreviewSessionTracker()
        val current = PreviewLoadCallback("current", identity, loadKey = 4, url = "http://127.0.0.1/current?vds_title_token=current")

        assertNull(tracker.onPageStarted("http://127.0.0.1/old?vds_title_token=old", current))
        assertFalse(tracker.isLatest(tracker.resolveCurrent(current.url)))
    }

    @Test
    fun sessionTrackerKeepsCompletedCurrentSessionForInternalNavigationDerivation() {
        val tracker = PreviewSessionTracker()
        val callbackA = PreviewLoadCallback("a", identity, 1, "http://127.0.0.1/a?vds_title_token=a")
        val callbackB = PreviewLoadCallback("b", identity, 2, "http://127.0.0.1/b?vds_title_token=b")
        tracker.onPageStarted(callbackA.url, callbackA)
        val current = tracker.onPageStarted(callbackB.url, callbackB)

        assertNull(tracker.resolveCurrent(callbackA.url))
        assertTrue(tracker.trackedSessionCount == 1)
        tracker.complete(current)
        assertTrue(tracker.trackedSessionCount == 1)
    }

    @Test
    fun systemBackExitsAtPreviewRootAndNavigatesOnlyUserHistory() {
        assertEquals(PreviewBackAction.EXIT, previewBackAction(hasUserDocumentHistory = false))
        assertEquals(PreviewBackAction.GO_BACK, previewBackAction(hasUserDocumentHistory = true))
    }

    @Test
    fun staleLoadEventsCannotStartOrSettleCurrentLoadingGeneration() {
        val current = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val stale = PreviewLoadCallback("stale", identity, 3, "http://127.0.0.1/stale")
        val loading = PreviewLoadingState().started(current, isCurrent = true)

        assertEquals(loading, loading.started(stale, isCurrent = false))
        assertEquals(loading, loading.settled(stale))
        assertFalse(loading.settled(current).isLoading)
    }

    @Test
    fun currentLoadFailureAndTimeoutBothSettleLoading() {
        val current = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val loading = PreviewLoadingState().started(current, isCurrent = true)

        assertFalse(loading.settled(current).isLoading)
        assertFalse(loading.timedOut(current).isLoading)
    }

    @Test
    fun runtimePreparationKeepsLoadingVisibleUntilNavigationCompletes() {
        val current = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val preparing = PreviewLoadingState.preparing(nowMillis = 1_000L).runtimeStarted()

        assertTrue(preparing.isLoading)
        val navigating = preparing.started(current, isCurrent = true).runtimeSettled()
        assertTrue(navigating.isLoading)
        assertFalse(navigating.settled(current).isLoading)
    }

    @Test
    fun preparationTokenAloneDoesNotShowLoadingBeforeRealWorkStarts() {
        val preparing = PreviewLoadingState.preparing(nowMillis = 1_000L)

        assertFalse(preparing.isLoading)
        assertTrue(preparing.runtimeStarted(nowMillis = 1_100L).isLoading)
    }

    @Test
    fun runtimeFailureAndResetReachTerminalLoadingState() {
        val preparing = PreviewLoadingState.preparing(nowMillis = 1_000L).runtimeStarted()

        assertFalse(preparing.runtimeSettled().isLoading)
        assertFalse(preparing.runtimeFailed().isLoading)
        assertFalse(preparing.reset(nowMillis = 2_000L).isLoading)
    }

    @Test
    fun navigationStartControlsLoadingAfterRuntimeSettles() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val preparing = PreviewLoadingState.preparing(nowMillis = 1_000L)

        assertFalse(preparing.isLoading)
        val runtimeSettled = preparing.runtimeStarted().runtimeSettled()
        assertFalse(runtimeSettled.isLoading)
        assertTrue(runtimeSettled.started(callback, isCurrent = true).isLoading)
    }

    @Test
    fun fastNavigationEndsLoadingImmediatelyOnCompletion() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val loading = PreviewLoadingState.preparing(nowMillis = 1_000L)
            .started(callback, isCurrent = true)

        assertFalse(loading.settled(callback).isLoading)
    }

    @Test
    fun failureTimeoutAndNewGenerationHaveCorrectTerminalState() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val navigation = PreviewNavigationSession(callback, callback.url, 7L, 16_000L)
        val loading = PreviewLoadingState.preparing(nowMillis = 1_000L).started(navigation)

        assertFalse(loading.failed(navigation).isLoading)
        assertFalse(loading.timedOut(navigation).isLoading)
        assertFalse(loading.reset(nowMillis = 2_000L).isLoading)
    }

    @Test
    fun staleCompletionCannotEndNewNavigationLoading() {
        val first = PreviewLoadCallback("first", identity, 4, "http://127.0.0.1/first")
        val second = PreviewLoadCallback("second", identity, 4, "http://127.0.0.1/second")
        val loadingSecond = PreviewLoadingState.preparing(nowMillis = 1_000L)
            .started(second, isCurrent = true)

        assertEquals(loadingSecond, loadingSecond.settled(first))
        assertTrue(loadingSecond.isLoading)
    }

    @Test
    fun navigationCompletionDoesNotRequireVisualStateCallback() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val navigation = PreviewNavigationSession(callback, callback.url, 7L, 16_000L)
        assertFalse(PreviewLoadingState.preparing(nowMillis = 1_000L).started(navigation).settled(navigation).isLoading)
    }

    @Test
    fun staleNavigationCompletionCannotEndNewLoadingGeneration() {
        val firstCallback = PreviewLoadCallback("first", identity, 4, "http://127.0.0.1/first")
        val secondCallback = PreviewLoadCallback("second", identity, 5, "http://127.0.0.1/second")
        val first = PreviewNavigationSession(firstCallback, firstCallback.url, 7L, 16_000L)
        val second = PreviewNavigationSession(secondCallback, secondCallback.url, 8L, 17_000L)
        val loadingSecond = PreviewLoadingState.preparing(nowMillis = 1_000L).started(second)

        assertEquals(loadingSecond, loadingSecond.settled(first))
        assertTrue(loadingSecond.isLoading)
    }

    @Test
    fun restoredPreparationCompletionCannotEndNavigationThatStartedMeanwhile() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val navigating = PreviewLoadingState.preparing(nowMillis = 1_000L)
            .started(callback, isCurrent = true)

        val afterRestoredFrame = navigating.preparationFinished()

        assertTrue(afterRestoredFrame.isLoading)
        assertEquals(callback, afterRestoredFrame.activeCallback)
    }

    @Test
    fun preparingAndRuntimeHaveDeadlineAndResetCreatesNewToken() {
        val first = PreviewLoadingState.preparing(nowMillis = 1_000L)
        val runtime = first.runtimeStarted(nowMillis = 2_000L)
        val reset = runtime.reset(nowMillis = 3_000L)

        assertEquals(16_000L, first.preparationDeadlineMillis)
        assertEquals(17_000L, runtime.preparationDeadlineMillis)
        assertTrue(first.currentToken != reset.currentToken)
        assertEquals(18_000L, reset.preparationDeadlineMillis)
    }

    @Test
    fun stalePreparationTimeoutCannotEndNewGeneration() {
        val first = PreviewLoadingState.preparing(nowMillis = 1_000L)
        val reset = first.reset(nowMillis = 2_000L)

        assertEquals(reset, reset.preparationTimedOut(first.currentToken))
        assertFalse(reset.preparationTimedOut(reset.currentToken).isLoading)
    }

    @Test
    fun preparationTimeoutInvalidatesTokenAndRejectsLateResult() {
        val preparing = PreviewLoadingState.preparing(nowMillis = 1_000L)
        val token = preparing.currentToken
        val timedOut = preparing.preparationTimedOut(token)

        assertEquals(0L, timedOut.currentToken)
        assertEquals(0L, timedOut.preparationDeadlineMillis)
        assertFalse(timedOut.ownsPreparation(token))
        assertEquals(timedOut, timedOut.preparationFinished(token))
    }

    @Test
    fun currentPreparationResultRequiresLiveToken() {
        val preparing = PreviewLoadingState.preparing(nowMillis = 1_000L)

        assertTrue(preparing.ownsPreparation(preparing.currentToken))
        assertFalse(preparing.ownsPreparation(preparing.currentToken + 1L))
    }

    @Test
    fun timedOutNodeScriptAndPhpUrlResultsCannotOwnPreparationSideEffects() {
        val preparing = PreviewLoadingState.preparing(nowMillis = 1_000L)
        val token = preparing.currentToken
        val timedOut = preparing.preparationTimedOut(token)

        val nodeScriptMayCommit = timedOut.ownsPreparation(token)
        val phpUrlMayLoad = timedOut.ownsPreparation(token)

        assertFalse(nodeScriptMayCommit)
        assertFalse(phpUrlMayLoad)
    }

    @Test
    fun callbackOwnershipRequiresViewGenerationAndSession() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val session = PreviewNavigationSession(callback, callback.url, 7L, 16_000L)

        assertTrue(ownsPreviewCallback(true, identity, 4, callback, session, session))
        assertFalse(ownsPreviewCallback(false, identity, 4, callback, session, session))
        assertFalse(ownsPreviewCallback(true, identity, 5, callback, session, session))
        assertFalse(ownsPreviewCallback(true, identity.copy(sourcePath = "/other"), 4, callback, session, session))
        assertFalse(ownsPreviewCallback(true, identity, 4, callback, session.copy(navigationId = 8L), session))
    }

    @Test
    fun restoredFrameOwnershipRequiresViewIdentityLoadKeyAndToken() {
        assertTrue(ownsPreviewGeneration(true, identity, 4, 9L, identity, 4, 9L))
        assertFalse(ownsPreviewGeneration(false, identity, 4, 9L, identity, 4, 9L))
        assertFalse(ownsPreviewGeneration(true, identity, 4, 9L, identity, 5, 9L))
        assertFalse(ownsPreviewGeneration(true, identity, 4, 9L, identity, 4, 10L))
    }

    @Test
    fun generationChangeImmediatelyResetsOldLoadingAndNavigationProof() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val loading = PreviewLoadingState().started(callback, isCurrent = true)
        val tracker = PreviewSessionTracker()
        tracker.onPageStarted(callback.url, callback)

        assertFalse(loading.reset(nowMillis = 2_000L).isLoading)
        tracker.reset()
        assertNull(tracker.resolveCurrent(callback.url))
        assertNull(tracker.committedMainFrameUrl)
    }

    @Test
    fun everyMainAndCompletedInternalNavigationGetsIndependentIdAndDeadline() {
        var now = 1_000L
        val tracker = PreviewSessionTracker { now }
        val callback = PreviewLoadCallback("token", identity, 4, "http://127.0.0.1/root?vds_title_token=token")

        val root = tracker.onPageStarted(callback.url, callback)!!
        assertEquals(16_000L, root.deadlineMillis)
        tracker.markCompleted(root)
        now = 3_000L
        assertTrue(tracker.expectTransition(root.startedUrl, "http://127.0.0.1/form-result", callback))
        val internal = tracker.onPageStarted("http://127.0.0.1/form-result", callback)!!

        assertTrue(internal.navigationId > root.navigationId)
        assertEquals(18_000L, internal.deadlineMillis)
        assertEquals(internal, tracker.resolveCurrent("http://127.0.0.1/form-result"))
    }

    @Test
    fun tokenlessEventCannotReplaceUncompletedCurrentGeneration() {
        val tracker = PreviewSessionTracker { 1_000L }
        val current = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        val session = tracker.onPageStarted(current.url, current)

        assertNull(tracker.onPageStarted("http://127.0.0.1/stale", current))
        assertEquals(session, tracker.resolveCurrent(current.url))
    }

    @Test
    fun httpRedirectChainKeepsNavigationIdentityDeadlineAndCommitsFinalUrl() {
        var now = 1_000L
        val tracker = PreviewSessionTracker { now }
        val callback = PreviewLoadCallback(
            "current",
            identity,
            4,
            "http://127.0.0.1/start?vds_title_token=current"
        )
        val initial = tracker.onPageStarted(callback.url, callback)!!

        now = 4_000L
        assertTrue(tracker.expectRedirect("http://127.0.0.1/redirect-one", callback))
        val firstRedirect = tracker.onPageStarted("http://127.0.0.1/redirect-one", callback)!!
        assertTrue(tracker.expectRedirect("http://127.0.0.1/final", callback))
        val finalRedirect = tracker.onPageStarted("http://127.0.0.1/final", callback)!!

        assertEquals(initial.navigationId, firstRedirect.navigationId)
        assertEquals(initial.navigationId, finalRedirect.navigationId)
        assertEquals(initial.deadlineMillis, finalRedirect.deadlineMillis)
        assertEquals(finalRedirect, tracker.resolveCurrent("http://127.0.0.1/final"))
        assertTrue(tracker.claimCompletion(finalRedirect))
        assertEquals("http://127.0.0.1/final", tracker.committedMainFrameUrl)
        assertFalse(tracker.claimCompletion(finalRedirect))
    }

    @Test
    fun staleCallbackCannotAuthorizeRedirectForCurrentNavigation() {
        val tracker = PreviewSessionTracker { 1_000L }
        val stale = PreviewLoadCallback("stale", identity, 3, "http://127.0.0.1/stale?vds_title_token=stale")
        val current = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        val currentNavigation = tracker.onPageStarted(current.url, current)

        assertFalse(tracker.expectRedirect("http://127.0.0.1/redirect", stale))
        assertNull(tracker.onPageStarted("http://127.0.0.1/redirect", stale))
        assertEquals(currentNavigation, tracker.resolveCurrent(current.url))
    }

    @Test
    fun timedOutCurrentNavigationRejectsLateSuccessfulCompletion() {
        val tracker = PreviewSessionTracker { 1_000L }
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        val navigation = tracker.onPageStarted(callback.url, callback)!!
        val loading = PreviewLoadingState().started(navigation).timedOut(navigation)

        assertFalse(loading.isLoading)
        assertTrue(tracker.claimTimeout(navigation))
        assertFalse(tracker.claimCompletion(navigation))
        assertNull(tracker.committedMainFrameUrl)
    }

    @Test
    fun failedNavigationRejectsLaterCompletion() {
        val tracker = PreviewSessionTracker { 1_000L }
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        val navigation = tracker.onPageStarted(callback.url, callback)!!

        assertEquals(navigation, tracker.claimFailure(callback.url, callback))
        assertFalse(tracker.claimCompletion(navigation))
        assertNull(tracker.committedMainFrameUrl)
        assertNull(tracker.committedIdentity)
    }

    @Test
    fun completedNavigationRejectsLaterFailure() {
        val tracker = PreviewSessionTracker { 1_000L }
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        val navigation = tracker.onPageStarted(callback.url, callback)!!

        assertTrue(tracker.claimCompletion(navigation))
        assertNull(tracker.claimFailure(callback.url, callback))
        assertEquals(callback.url, tracker.committedMainFrameUrl)
        assertEquals(identity, tracker.committedIdentity)
    }

    @Test
    fun staleFailureCannotSettleCurrentNavigation() {
        val tracker = PreviewSessionTracker { 1_000L }
        val staleCallback = PreviewLoadCallback("stale", identity, 3, "http://127.0.0.1/stale?vds_title_token=stale")
        val currentCallback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        tracker.onPageStarted(staleCallback.url, staleCallback)!!
        val current = tracker.onPageStarted(currentCallback.url, currentCallback)!!

        assertNull(tracker.claimFailure(staleCallback.url, staleCallback))
        assertTrue(tracker.claimCompletion(current))
        assertEquals(currentCallback.url, tracker.committedMainFrameUrl)
    }

    @Test
    fun completedPageRejectsStaleTokenlessEventWithoutExpectedTransition() {
        val tracker = PreviewSessionTracker { 1_000L }
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        val current = tracker.onPageStarted(callback.url, callback)
        tracker.markCompleted(current)

        assertNull(tracker.onPageStarted("http://127.0.0.1/stale", callback))
        assertEquals(callback.url, tracker.committedMainFrameUrl)
        assertEquals(identity, tracker.committedIdentity)
    }

    @Test
    fun expectedTransitionMustStartFromCommittedPageAndIsConsumedOnce() {
        val tracker = PreviewSessionTracker { 1_000L }
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current?vds_title_token=current")
        val current = tracker.onPageStarted(callback.url, callback)
        tracker.markCompleted(current)

        assertFalse(tracker.expectTransition("http://127.0.0.1/other", "http://127.0.0.1/next", callback))
        assertTrue(tracker.expectTransition(callback.url, "http://127.0.0.1/next", callback))
        assertTrue(tracker.onPageStarted("http://127.0.0.1/next", callback) != null)
        assertNull(tracker.onPageStarted("http://127.0.0.1/next", callback))
    }

    @Test
    fun loadingStateUsesNavigationAsItsSingleCurrentSource() {
        val callback = PreviewLoadCallback("current", identity, 4, "http://127.0.0.1/current")
        val first = PreviewNavigationSession(callback, callback.url, navigationId = 7, deadlineMillis = 15_000)
        val second = PreviewNavigationSession(callback, "http://127.0.0.1/next", navigationId = 8, deadlineMillis = 20_000)

        val loading = PreviewLoadingState().started(first).started(second)

        assertTrue(loading.isLoading)
        assertEquals(second, loading.activeNavigation)
        assertEquals(loading, loading.settled(first))
        assertFalse(loading.settled(second).isLoading)
    }

    @Test
    fun historyOnlyGoesBackPastRecordedRefreshRoot() {
        val root = PreviewHistoryBoundary().recordRoot(currentIndex = 2, currentIdentity = "root")

        assertFalse(root.hasUserDocumentHistory(currentIndex = 2, currentIdentity = "root", rootItemIdentity = "root"))
        assertTrue(root.hasUserDocumentHistory(currentIndex = 3, currentIdentity = "details", rootItemIdentity = "root"))
        assertFalse(root.hasUserDocumentHistory(currentIndex = 3, currentIdentity = "details", rootItemIdentity = "replaced"))
        assertFalse(root.hasUserDocumentHistory(currentIndex = 1, currentIdentity = "older", rootItemIdentity = "root"))
    }

    @Test
    fun staleActivityResultCompletesOnlyItsOwnCanceledRequest() {
        val requests = PreviewActivityRequestTracker<String>(generation = 1)
        val old = requests.start("old")
        requests.advanceGeneration(2)
        val current = requests.start("current")

        assertNull(requests.complete(old.requestId, old.generation))
        assertEquals("current", requests.peek(current.requestId, current.generation))
        assertEquals("current", requests.complete(current.requestId, current.generation))
    }

    @Test
    fun canceledOldTicketWithoutResultDoesNotConsumeNewResult() {
        val requests = PreviewActivityRequestTracker<String>(generation = 1)
        requests.start("old", queue = "camera")
        requests.advanceGeneration(2)
        requests.start("current", queue = "camera")

        assertEquals("current", requests.completeNext("camera"))
        assertNull(requests.completeNext("camera"))
    }
}
