package com.helm.launcher.system

/** Knows when the driver has been at the wheel for too long. A stop of a quarter of an hour counts as a break. */
class BreakWatch(var since: Long = 0L, var movedAt: Long = 0L) {
    private var told = 0L

    /** Minutes driven without a break, when it is time to say so. [after] is in minutes. */
    fun fix(mps: Float, now: Long, after: Int): Int? {
        if (mps < 2f) return null
        // Also when the unit's clock jumped, as it does when the first satellite gives the right time.
        if (movedAt == 0L || now - movedAt > BREAK || now < movedAt) { since = now; told = 0L }
        movedAt = now
        if (after <= 0) return null
        val driven = ((now - since) / 60_000).toInt()
        if (driven < after || told != 0L && now - told < AGAIN) return null
        told = now
        return driven
    }

    companion object { const val BREAK = 15 * 60_000L; const val AGAIN = 45 * 60_000L }
}

/**
 * Turns the music up a little as the road gets louder, and down by the same amount afterwards. It only ever adds to
 * what the driver chose, so the volume buttons keep working as they always do.
 */
class SpeedVolume(var added: Int = 0) {
    /** How many steps to go up (or down) now. [strength] is 0 to 3, [volume] and [most] are in the unit's own steps. */
    fun step(kmh: Float, strength: Int, volume: Int, most: Int): Int {
        if (volume <= 0) return 0 // muted stays muted
        val exact = SHARE[strength.coerceIn(0, 3)] * most * ((kmh - 25f) / 85f).coerceIn(0f, 1f)
        // Half a step of play, or it would go up and down all the time at a steady speed.
        val want = if (Math.abs(exact - added) > 0.75f || exact == 0f) Math.round(exact) else added
        val to = (volume + want - added).coerceIn(1, most)
        val by = to - volume
        // At the top there is no room, and only what was really added is taken away later.
        added = if (want > added) added + by else want
        return by
    }

    private companion object { val SHARE = floatArrayOf(0f, 0.12f, 0.20f, 0.30f) }
}

/**
 * A crash is a hard knock while driving, followed by standing still almost at once. A pothole is a knock too, but the
 * car goes on. Speeds are in m/s and knocks in m/s² on top of gravity.
 */
class CrashWatch(private val hard: Float) {
    private var fastAt = 0L
    private var fast = 0f
    private var hitAt = 0L
    private var hitSpeed = 0f
    private var braked = false

    /** From the motion sensor, many times a second. */
    @Synchronized
    fun knock(force: Float, now: Long) {
        if (force < hard || hitAt != 0L || fast < FAST || now - fastAt > 3_000) return
        hitAt = now; hitSpeed = fast; braked = false
    }

    /** From GPS. True when this looks like a crash. */
    @Synchronized
    fun speed(mps: Float, now: Long): Boolean {
        if (hitAt != 0L) {
            val after = now - hitAt
            if (after <= 4_500 && mps < hitSpeed * 0.4f) braked = true
            if (after > 9_000 || after > 4_500 && !braked) hitAt = 0L
            else if (braked && mps < 1.5f) { hitAt = 0L; fast = 0f; return true }
        }
        if (mps >= fast || now - fastAt > 2_000) { fast = mps; fastAt = now }
        return false
    }

    companion object { const val FAST = 7f }
}
