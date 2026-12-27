package com.nearx.core.protocol

/**
 * Bounded LRU deduplication cache ensuring reliable idempotent delivery across
 * RFCOMM reconnects and multi-hop group forwarding.
 */
class MessageDeduplicator(private val maxEntries: Int = 5_000) {
    private val map = object : LinkedHashMap<String, Long>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun markAndCheckIsNew(messageId: String, timestamp: Long = System.currentTimeMillis()): Boolean {
        if (map.containsKey(messageId)) return false
        map[messageId] = timestamp
        return true
    }

    @Synchronized
    fun hasSeen(messageId: String): Boolean = map.containsKey(messageId)

    @Synchronized
    fun clear() {
        map.clear()
    }
}
