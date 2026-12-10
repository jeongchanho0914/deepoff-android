package pony.tothemoon.focusguard.ui.screens.model

/**
 * The instant a confirmed lock starts: read once when the hold completes, shown by the sheet and saved
 * in the lock (wall clock for the end time, monotonic clock for tamper-proof counting).
 */
data class LockStart(val wallMs: Long, val elapsedRealtimeMs: Long)
