package takagi.ru.monica.ui

internal class TotpCountdownVibrationGate {
    private var lastConsideredSecond: Long? = null
    private var lastPulseMillis: Long? = null

    fun shouldVibrate(epochSecond: Long, elapsedMillis: Long, remainingSeconds: Collection<Int>): Boolean {
        if (remainingSeconds.none { it in 1..5 } || lastConsideredSecond == epochSecond) return false
        // Drop a beat too close to a late tick, even if the list changes again this second.
        lastConsideredSecond = epochSecond
        val previous = lastPulseMillis
        if (previous != null && elapsedMillis - previous < MIN_INTERVAL_MS) return false
        lastPulseMillis = elapsedMillis
        return true
    }

    private companion object {
        const val MIN_INTERVAL_MS = 750L
    }
}
