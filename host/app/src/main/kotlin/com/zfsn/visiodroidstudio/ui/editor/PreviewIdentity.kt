package com.zfsn.visiodroidstudio.ui.editor

import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicLong

data class PreviewIdentity(
    val projectPath: String,
    val sourcePath: String,
    val contentType: String,
    val previewPath: String,
    val runtimeTarget: String
)

data class PreviewDocumentState(
    val identity: PreviewIdentity,
    val contentRevision: Int,
    val loadKey: Int = 0,
    val pageTitle: String? = null,
    val replaceHistoryOnSuccess: Boolean = true
)

fun reducePreviewDocument(
    current: PreviewDocumentState,
    identity: PreviewIdentity,
    contentRevision: Int
): PreviewDocumentState {
    if (current.identity == identity && current.contentRevision == contentRevision) return current
    return PreviewDocumentState(
        identity = identity,
        contentRevision = contentRevision,
        loadKey = current.loadKey + 1,
        pageTitle = current.pageTitle.takeIf { current.identity == identity },
        replaceHistoryOnSuccess = true
    )
}

enum class PreviewBackAction { EXIT, GO_BACK }

fun previewBackAction(hasUserDocumentHistory: Boolean): PreviewBackAction =
    if (hasUserDocumentHistory) PreviewBackAction.GO_BACK else PreviewBackAction.EXIT

data class PreviewLoadingState(
    val activeNavigation: PreviewNavigationSession? = null,
    val runtimeStarting: Boolean = false,
    val preparing: Boolean = false,
    val visibleSinceMillis: Long = 0L,
    val currentToken: Long = 0L,
    val preparationDeadlineMillis: Long = 0L
) {
    val activeCallback: PreviewLoadCallback? get() = activeNavigation?.callback
    val isLoading: Boolean get() = runtimeStarting || activeNavigation != null

    fun runtimeStarted(nowMillis: Long = System.currentTimeMillis()): PreviewLoadingState = copy(
        runtimeStarting = true,
        preparationDeadlineMillis = nowMillis + PREPARATION_TIMEOUT_MILLIS
    )

    fun runtimeSettled(): PreviewLoadingState = copy(runtimeStarting = false)

    fun preparationFinished(token: Long = currentToken): PreviewLoadingState = if (!ownsPreparation(token)) this else copy(
        preparing = false,
        runtimeStarting = false,
        currentToken = 0L,
        preparationDeadlineMillis = 0L
    )

    fun runtimeFailed(token: Long = currentToken): PreviewLoadingState = if (token != currentToken) this else copy(
        activeNavigation = null,
        runtimeStarting = false,
        preparing = false,
        currentToken = 0L,
        preparationDeadlineMillis = 0L
    )

    fun preparationTimedOut(token: Long): PreviewLoadingState = runtimeFailed(token)

    fun ownsPreparation(token: Long): Boolean = token != 0L && token == currentToken &&
        (preparing || runtimeStarting)

    fun started(navigation: PreviewNavigationSession): PreviewLoadingState = copy(
        activeNavigation = navigation,
        preparing = false,
        currentToken = 0L,
        preparationDeadlineMillis = 0L
    )

    fun started(callback: PreviewLoadCallback, isCurrent: Boolean): PreviewLoadingState =
        if (isCurrent) started(PreviewNavigationSession(callback, callback.url, 0, Long.MAX_VALUE)) else this

    fun settled(navigation: PreviewNavigationSession): PreviewLoadingState =
        if (activeNavigation == navigation) copy(activeNavigation = null) else this

    fun settled(callback: PreviewLoadCallback): PreviewLoadingState =
        activeNavigation?.takeIf { it.callback == callback }?.let(::settled) ?: this

    fun failed(navigation: PreviewNavigationSession): PreviewLoadingState =
        if (activeNavigation == navigation) runtimeFailed() else this

    fun timedOut(navigation: PreviewNavigationSession): PreviewLoadingState = failed(navigation)

    fun timedOut(callback: PreviewLoadCallback): PreviewLoadingState =
        activeNavigation?.takeIf { it.callback == callback }?.let(::timedOut) ?: this

    fun reset(nowMillis: Long = System.currentTimeMillis()): PreviewLoadingState = preparing(nowMillis)

    companion object {
        const val PREPARATION_TIMEOUT_MILLIS = 15_000L
        private val nextToken = AtomicLong()

        fun preparing(nowMillis: Long = System.currentTimeMillis()): PreviewLoadingState = PreviewLoadingState(
            preparing = true,
            visibleSinceMillis = nowMillis,
            currentToken = nextToken.incrementAndGet(),
            preparationDeadlineMillis = nowMillis + PREPARATION_TIMEOUT_MILLIS
        )
    }
}

fun ownsPreviewCallback(
    isCurrentView: Boolean,
    currentIdentity: PreviewIdentity,
    currentLoadKey: Int,
    callback: PreviewLoadCallback?,
    eventSession: PreviewNavigationSession?,
    activeSession: PreviewNavigationSession?
): Boolean = isCurrentView && callback != null && eventSession != null && eventSession == activeSession &&
    eventSession.callback == callback && callback.identity == currentIdentity && callback.loadKey == currentLoadKey

fun ownsPreviewGeneration(
    isCurrentView: Boolean,
    expectedIdentity: PreviewIdentity,
    expectedLoadKey: Int,
    expectedToken: Long,
    currentIdentity: PreviewIdentity,
    currentLoadKey: Int,
    currentToken: Long
): Boolean = isCurrentView && expectedIdentity == currentIdentity && expectedLoadKey == currentLoadKey &&
    expectedToken == currentToken

data class PreviewLoadCallback(
    val token: String,
    val identity: PreviewIdentity,
    val loadKey: Int,
    val url: String?
) {
    fun matches(token: String, identity: PreviewIdentity, loadKey: Int, url: String?): Boolean =
        this.token == token && this.identity == identity && this.loadKey == loadKey && this.url == url
}

data class PreviewNavigationSession(
    val callback: PreviewLoadCallback,
    val startedUrl: String?,
    val navigationId: Long,
    val deadlineMillis: Long
)

class PreviewSessionTracker(
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    private enum class NavigationState { ACTIVE, FAILED, COMPLETED, TIMEOUT }

    private val sessionsByToken = mutableMapOf<String, PreviewNavigationSession>()
    private var latest: PreviewNavigationSession? = null
    private var latestCompleted = false
    private var expectedTransition: ExpectedTransition? = null
    private var expectedRedirect: ExpectedRedirect? = null
    private val navigationStates = mutableMapOf<Long, NavigationState>()
    private var nextNavigationId = 0L
    val trackedSessionCount: Int get() = sessionsByToken.size
    var committedMainFrameUrl: String? = null
        private set
    var committedIdentity: PreviewIdentity? = null
        private set

    private data class ExpectedTransition(
        val fromUrl: String,
        val targetUrl: String,
        val callback: PreviewLoadCallback
    )

    private data class ExpectedRedirect(
        val targetUrl: String,
        val navigation: PreviewNavigationSession
    )

    @Synchronized
    fun reset() {
        sessionsByToken.clear()
        latest = null
        latestCompleted = false
        expectedTransition = null
        expectedRedirect = null
        navigationStates.clear()
        committedMainFrameUrl = null
        committedIdentity = null
    }

    @Synchronized
    fun expectTransition(fromUrl: String?, targetUrl: String?, callback: PreviewLoadCallback): Boolean {
        val canProveSource = latestCompleted && latest?.callback == callback &&
            fromUrl == committedMainFrameUrl && callback.identity == committedIdentity
        if (!canProveSource || fromUrl.isNullOrBlank() || targetUrl.isNullOrBlank()) return false
        expectedTransition = ExpectedTransition(fromUrl, targetUrl, callback)
        return true
    }

    @Synchronized
    fun expectRedirect(targetUrl: String?, callback: PreviewLoadCallback): Boolean {
        val current = latest
        if (
            current == null || current.callback != callback ||
            navigationStates[current.navigationId] != NavigationState.ACTIVE ||
            targetUrl.isNullOrBlank()
        ) return false
        expectedRedirect = ExpectedRedirect(targetUrl, current)
        return true
    }

    @Synchronized
    fun onPageStarted(url: String?, callback: PreviewLoadCallback): PreviewNavigationSession? {
        val token = url?.queryParameter("vds_title_token")
        if (token != null && token != callback.token) return null
        val redirect = expectedRedirect
        expectedRedirect = null
        if (
            redirect != null && redirect.targetUrl == url && redirect.navigation === latest &&
            redirect.navigation.callback == callback &&
            navigationStates[redirect.navigation.navigationId] == NavigationState.ACTIVE
        ) {
            return redirect.navigation.copy(startedUrl = url).also { redirected ->
                sessionsByToken[callback.token] = redirected
                latest = redirected
            }
        }
        if (token == null) {
            val expected = expectedTransition
            expectedTransition = null
            if (
                expected == null || expected.callback != callback || expected.targetUrl != url ||
                expected.fromUrl != committedMainFrameUrl || !latestCompleted
            ) return null
        } else {
            expectedTransition = null
        }
        val session = PreviewNavigationSession(
            callback = callback,
            startedUrl = url,
            navigationId = ++nextNavigationId,
            deadlineMillis = nowMillis() + NAVIGATION_TIMEOUT_MILLIS
        )
        sessionsByToken.clear()
        sessionsByToken[callback.token] = session
        latest = session
        latestCompleted = false
        navigationStates[session.navigationId] = NavigationState.ACTIVE
        return session
    }

    @Synchronized
    fun resolveCurrent(url: String?): PreviewNavigationSession? {
        val token = url?.queryParameter("vds_title_token")
        val session = if (token != null) sessionsByToken[token] else latest?.takeIf { it.startedUrl == url }
        return session?.takeIf(::isLatest)
    }

    @Synchronized
    fun isLatest(session: PreviewNavigationSession?): Boolean = session != null && latest === session

    fun markCompleted(session: PreviewNavigationSession?) {
        claimCompletion(session)
    }

    @Synchronized
    fun claimCompletion(session: PreviewNavigationSession?): Boolean {
        if (!isLatest(session) || session == null) return false
        val state = navigationStates[session.navigationId]
        if (state != NavigationState.ACTIVE) return false
        navigationStates[session.navigationId] = NavigationState.COMPLETED
        latestCompleted = true
        committedMainFrameUrl = session.startedUrl
        committedIdentity = session.callback.identity
        return true
    }

    @Synchronized
    fun claimFailure(url: String?, callback: PreviewLoadCallback): PreviewNavigationSession? {
        val token = url?.queryParameter("vds_title_token")
        val session = if (token != null) sessionsByToken[token] else latest?.takeIf { it.startedUrl == url }
        if (
            session == null || latest !== session || session.callback != callback ||
            navigationStates[session.navigationId] != NavigationState.ACTIVE
        ) return null
        navigationStates[session.navigationId] = NavigationState.FAILED
        return session
    }

    @Synchronized
    fun claimTimeout(session: PreviewNavigationSession?): Boolean {
        if (!isLatest(session) || session == null || navigationStates[session.navigationId] != NavigationState.ACTIVE) {
            return false
        }
        navigationStates[session.navigationId] = NavigationState.TIMEOUT
        return true
    }

    fun complete(session: PreviewNavigationSession?) = markCompleted(session)

    private companion object {
        const val NAVIGATION_TIMEOUT_MILLIS = 15_000L
    }
}

data class PreviewHistoryBoundary(
    val rootIndex: Int = -1,
    val rootIdentity: String? = null
) {
    fun recordRoot(currentIndex: Int, currentIdentity: String?): PreviewHistoryBoundary =
        PreviewHistoryBoundary(currentIndex, currentIdentity)

    fun hasUserDocumentHistory(
        currentIndex: Int,
        currentIdentity: String?,
        rootItemIdentity: String?
    ): Boolean = rootIndex >= 0 && rootIdentity != null && rootItemIdentity == rootIdentity &&
        currentIndex > rootIndex && currentIdentity != null
}

data class PreviewActivityRequest<T>(
    val requestId: Long,
    val generation: Int,
    val queue: String,
    val value: T
)

class PreviewActivityRequestTracker<T>(generation: Int) {
    private data class Entry<T>(val request: PreviewActivityRequest<T>, var active: Boolean)

    private var currentGeneration = generation
    private var nextRequestId = 0L
    private val requests = mutableMapOf<Long, Entry<T>>()
    private val requestQueues = mutableMapOf<String, ArrayDeque<Long>>()

    fun start(value: T, queue: String = DEFAULT_QUEUE): PreviewActivityRequest<T> {
        cancelCurrent()
        return PreviewActivityRequest(++nextRequestId, currentGeneration, queue, value).also {
            requests[it.requestId] = Entry(it, active = true)
            requestQueues.getOrPut(queue, ::ArrayDeque).addLast(it.requestId)
        }
    }

    fun advanceGeneration(generation: Int): List<T> {
        if (generation == currentGeneration) return emptyList()
        currentGeneration = generation
        return removeActiveRequests()
    }

    fun cancelCurrent(): List<T> = removeActiveRequests()

    fun peek(requestId: Long, generation: Int): T? = requests[requestId]
        ?.takeIf { it.active && it.request.generation == generation && generation == currentGeneration }
        ?.request?.value

    fun complete(requestId: Long, generation: Int): T? {
        val entry = requests.remove(requestId) ?: return null
        requestQueues[entry.request.queue]?.remove(requestId)
        return entry.takeIf {
            it.active && it.request.generation == generation && generation == currentGeneration
        }?.request?.value
    }

    fun cancel(requestId: Long, generation: Int): T? = complete(requestId, generation)

    fun completeNext(queue: String = DEFAULT_QUEUE): T? {
        val ids = requestQueues[queue] ?: return null
        while (ids.isNotEmpty()) {
            val requestId = ids.removeFirst()
            val entry = requests.remove(requestId) ?: continue
            if (entry.active && entry.request.generation == currentGeneration) return entry.request.value
        }
        return null
    }

    fun cancelFirst(predicate: (T) -> Boolean): T? {
        val entry = requests.values.firstOrNull { it.active && predicate(it.request.value) } ?: return null
        return cancel(entry.request.requestId, entry.request.generation)
    }

    private fun removeActiveRequests(): List<T> {
        val active = requests.values.filter { it.active }
        active.forEach { entry ->
            requests.remove(entry.request.requestId)
            requestQueues[entry.request.queue]?.remove(entry.request.requestId)
        }
        return active.map { it.request.value }
    }

    private companion object {
        const val DEFAULT_QUEUE = "default"
    }
}

private fun String.queryParameter(name: String): String? {
    val query = substringAfter('?', "").substringBefore('#')
    return query.split('&')
        .asSequence()
        .mapNotNull { part ->
            val separator = part.indexOf('=')
            if (separator < 0) null else part.substring(0, separator) to part.substring(separator + 1)
        }
        .firstOrNull { it.first == name }
        ?.second
}
