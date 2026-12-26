package com.dashpilotauto.app.engine

/** Opening a conversation is not a send. Retry only failed opens, with fresh
 * order/recipient evidence supplied by the adapter. Never retry a send. */
class RealChatOpeningPolicy {
    private data class Entry(val attempts: Int, val at: Long, val terminal: Boolean)
    private val entries = linkedMapOf<String, Entry>()
    fun canOpen(key: String, now: Long): Boolean {
        entries.entries.removeAll { now >= it.value.at && now - it.value.at >= 4 * 60 * 60 * 1000L }
        val previous = entries[key]
        return if (previous == null) entries.size < 1024 else
            !previous.terminal && previous.attempts < 2 && now - previous.at >= 2500L
    }
    fun recordOpen(key: String, now: Long): Boolean {
        if (!canOpen(key, now)) return false
        entries[key] = Entry((entries[key]?.attempts ?: 0) + 1, now, false)
        return true
    }
    fun terminal(key: String, now: Long) {
        val previous = entries[key] ?: return
        entries[key] = previous.copy(at = now, terminal = true)
    }
}
