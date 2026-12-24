package com.zolie.app.core.realtime

class RealtimeWatchRegistry(private val send: (posts: List<String>, reels: List<String>) -> Boolean) {
    private data class Watch(val posts: List<String>, val reels: List<String>)

    private val owners = linkedMapOf<String, Watch>()

    @Synchronized
    fun set(owner: String, posts: List<String> = emptyList(), reels: List<String> = emptyList()): Boolean {
        val before = union()
        if (posts.isEmpty() && reels.isEmpty()) owners.remove(owner) else owners[owner] = Watch(posts, reels)
        val after = union()
        return if (after != before) send(after.first, after.second) else true
    }

    @Synchronized
    fun clear(owner: String): Boolean = set(owner)

    @Synchronized
    fun resend(): Boolean {
        val (posts, reels) = union()
        if (posts.isEmpty() && reels.isEmpty()) return true
        return send(posts, reels)
    }

    @Synchronized
    fun union(): Pair<List<String>, List<String>> {
        val recentFirst = owners.values.reversed()
        return recentFirst.flatMap { it.posts }.distinct().take(MAX_PER_KIND) to
            recentFirst.flatMap { it.reels }.distinct().take(MAX_PER_KIND)
    }

    companion object {
        const val MAX_PER_KIND = 50
    }
}
