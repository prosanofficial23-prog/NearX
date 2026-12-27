package com.nearx.core.crypto

/**
 * Sliding-window replay protection for monotonic per-peer packet sequence counters.
 * Rejects duplicate sequence numbers and counters older than [windowSize] behind the high-water mark.
 */
class ReplayGuard(private val windowSize: Long = 1024L) {
    private var maxSeen: Long = -1L
    private val seen = HashSet<Long>()

    @Synchronized
    fun accept(sequence: Long): Boolean {
        if (sequence < 0L) return false
        if (maxSeen >= 0L && sequence <= maxSeen - windowSize) return false
        if (!seen.add(sequence)) return false
        if (sequence > maxSeen) {
            maxSeen = sequence
            val cutoff = maxSeen - windowSize
            seen.removeAll { it <= cutoff }
        }
        return true
    }

    @Synchronized
    fun reset() {
        maxSeen = -1L
        seen.clear()
    }
}
