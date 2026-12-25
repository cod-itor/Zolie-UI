package com.zolie.app.core.ui

/**
 * One thing worth telling the person about while the app is open. A newer banner with the same [key]
 * (another message in the same chat) replaces the older one.
 */
data class InAppBanner<out T>(
    val key: String,
    val isMessage: Boolean,
    val title: String,
    val body: String,
    val avatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val target: T,
    /** How many things this banner stands for: messages in one chat add up. */
    val count: Int = 1,
    /** Order of arrival: looking things up takes a different time for each, and the newest message must win. */
    val order: Long = 0
)

/** What is on screen: a single banner, or several that arrived together, shown as "3 new notifications". */
data class BannerGroup<T>(val banners: List<InAppBanner<T>>, val firstAt: Long, val lastAt: Long) {
    val single: InAppBanner<T>? get() = banners.singleOrNull()
    val count: Int get() = banners.sumOf { it.count }
    val allMessages: Boolean get() = banners.all { it.isMessage }

    fun plus(banner: InAppBanner<T>, at: Long): BannerGroup<T> {
        val older = banners.firstOrNull { it.key == banner.key }
        val newest = when {
            older == null || (!older.isMessage && !banner.isMessage) -> banner
            older.isMessage && banner.isMessage ->
                (if (older.order > banner.order) older else banner).copy(count = older.count + banner.count)
            // The same thing told twice, as a message and as an activity: the message says more, and it counts once.
            else -> if (banner.isMessage) banner else older
        }
        return BannerGroup(banners.filterNot { it.key == banner.key } + newest, firstAt, maxOf(lastAt, at))
    }

    fun plus(other: BannerGroup<T>): BannerGroup<T> =
        other.banners.fold(this) { group, banner -> group.plus(banner, other.lastAt) }
            .copy(firstAt = minOf(firstAt, other.firstAt))
}

/**
 * Decides which banner is on screen, so there is never a pile: one at a time, things that arrive together
 * share a banner, and after [MAX_IN_ROW] in a row the rest becomes one summary. No clock and no Compose of its own.
 */
class InAppBannerQueue<T> {
    var current: BannerGroup<T>? = null
        private set
    private val waiting = ArrayDeque<BannerGroup<T>>()
    private var inRow = 0

    val hasWaiting: Boolean get() = waiting.isNotEmpty()

    fun add(banner: InAppBanner<T>, now: Long) {
        val shown = current
        if (shown != null && (shown.has(banner.key) || shown.takesIn(now))) {
            current = shown.plus(banner, now)
            return
        }
        val index = waiting.indexOfFirst { it.has(banner.key) }.takeIf { it >= 0 }
            ?: waiting.lastIndex.takeIf { it >= 0 && waiting[it].takesIn(now) }
        if (index != null) waiting[index] = waiting[index].plus(banner, now) else waiting.addLast(BannerGroup(listOf(banner), now, now))
    }

    /** Shows the next banner if the screen is free. Banners held back for longer than [STALE_MS] are dropped. */
    fun showNext(now: Long, blocked: Boolean) {
        if (blocked || current != null) return
        waiting.removeAll { now - it.lastAt > STALE_MS }
        if (waiting.isEmpty()) return
        if (inRow >= MAX_IN_ROW) {
            current = waiting.reduce { all, next -> all.plus(next) }
            waiting.clear()
            inRow = 0
        } else {
            current = waiting.removeFirst()
            inRow++
        }
    }

    fun dismiss() {
        current = null
        // Nothing left to follow it, so the next banner starts a new row.
        if (waiting.isEmpty()) inRow = 0
    }

    /** Forgets banners that no longer make sense, for example when their chat was just opened. */
    fun remove(matches: (InAppBanner<T>) -> Boolean) {
        current = current?.without(matches)
        val kept = waiting.mapNotNull { it.without(matches) }
        waiting.clear()
        waiting.addAll(kept)
    }

    private fun BannerGroup<T>.has(key: String) = banners.any { it.key == key }
    private fun BannerGroup<T>.takesIn(now: Long) = now - firstAt <= TOGETHER_MS
    private fun BannerGroup<T>.without(matches: (InAppBanner<T>) -> Boolean): BannerGroup<T>? =
        banners.filterNot(matches).takeIf { it.isNotEmpty() }?.let { copy(banners = it) }

    companion object {
        const val TOGETHER_MS = 2_000L
        const val STALE_MS = 30_000L
        const val MAX_IN_ROW = 3
    }
}
