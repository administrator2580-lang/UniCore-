package com.example.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight zero-cost in-memory Firestore & cache telemetry tracker for SuperAdmin Test Mode.
 * Counts actual billable reads/writes vs local cache hits across navigation.
 */
object FirestoreQuotaTracker {

    private const val SPARK_DAILY_READ_LIMIT = 50_000L
    private const val SPARK_DAILY_WRITE_LIMIT = 20_000L

    data class SessionQuotaSnapshot(
        val sessionReads: Long = 0L,
        val sessionWrites: Long = 0L,
        val cacheHits: Long = 0L,
        val skippedHeartbeatWrites: Long = 0L,
        val activeListeners: Int = 0,
        val testModeEnabled: Boolean = false,
        val serverClockOffsetMs: Long = 0L,
        val lastClockProbeAtMillis: Long = 0L,
        val sessionStartedAtMillis: Long = System.currentTimeMillis(),
        val perCollectionReads: Map<String, Long> = emptyMap()
    ) {
        val sparkReadPct: Float
            get() = (sessionReads.toFloat() / SPARK_DAILY_READ_LIMIT.toFloat()).coerceIn(0f, 1f)
        val sparkWritePct: Float
            get() = (sessionWrites.toFloat() / SPARK_DAILY_WRITE_LIMIT.toFloat()).coerceIn(0f, 1f)
    }

    private val _snapshot = MutableStateFlow(SessionQuotaSnapshot())
    val snapshot: StateFlow<SessionQuotaSnapshot> = _snapshot.asStateFlow()

    private val perCollection = ConcurrentHashMap<String, Long>()

    fun setTestModeEnabled(enabled: Boolean) {
        _snapshot.update { it.copy(testModeEnabled = enabled) }
    }

    fun resetCounters() {
        perCollection.clear()
        _snapshot.update {
            it.copy(
                sessionReads = 0L,
                sessionWrites = 0L,
                cacheHits = 0L,
                skippedHeartbeatWrites = 0L,
                sessionStartedAtMillis = System.currentTimeMillis(),
                perCollectionReads = emptyMap()
            )
        }
    }

    fun recordListenerOpened() {
        _snapshot.update { it.copy(activeListeners = (it.activeListeners + 1).coerceAtLeast(0)) }
    }

    fun recordListenerClosed() {
        _snapshot.update { it.copy(activeListeners = (it.activeListeners - 1).coerceAtLeast(0)) }
    }

    fun recordSnapshot(collectionName: String, docCount: Int, changedCount: Int, fromCache: Boolean) {
        val cleanName = collectionName.ifBlank { "unknown" }
        if (fromCache) {
            if (docCount > 0) recordCacheHit(docCount.toLong())
            return
        }
        val billable = changedCount.coerceAtLeast(0).toLong()
        if (billable <= 0L) return
        val nextCol = (perCollection[cleanName] ?: 0L) + billable
        perCollection[cleanName] = nextCol
        _snapshot.update {
            it.copy(
                sessionReads = it.sessionReads + billable,
                perCollectionReads = perCollection.toMap()
            )
        }
    }

    fun recordRead(collectionName: String, count: Long = 1L, fromCache: Boolean = false) {
        if (count <= 0L) return
        if (fromCache) {
            recordCacheHit(count)
            return
        }
        val cleanName = collectionName.ifBlank { "unknown" }
        perCollection[cleanName] = (perCollection[cleanName] ?: 0L) + count
        _snapshot.update {
            it.copy(
                sessionReads = it.sessionReads + count,
                perCollectionReads = perCollection.toMap()
            )
        }
    }

    fun recordWrite(count: Long = 1L) {
        if (count <= 0L) return
        _snapshot.update { it.copy(sessionWrites = it.sessionWrites + count) }
    }

    fun recordCacheHit(count: Long = 1L) {
        if (count <= 0L) return
        _snapshot.update { it.copy(cacheHits = it.cacheHits + count) }
    }

    fun recordSkippedHeartbeat() {
        _snapshot.update { it.copy(skippedHeartbeatWrites = it.skippedHeartbeatWrites + 1L) }
    }

    fun updateServerClockOffset(offsetMs: Long) {
        _snapshot.update {
            it.copy(
                serverClockOffsetMs = offsetMs,
                lastClockProbeAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun estimatedServerNowMillis(): Long =
        System.currentTimeMillis() + _snapshot.value.serverClockOffsetMs
}
