package com.nothinglauncher

import android.content.Context
import com.nothinglauncher.core.TactileEngine

/**
 * Compatibility facade routing Pip pocket hardware chirps through [TactileEngine]'s single
 * pooled daemon AudioTrack engine (eliminating per-chirp allocations, Thread.sleep stalls, and
 * unmuted Eco/Zen chirps).
 */
object PipChirpEngine {

    enum class Chirp(val cue: TactileEngine.Cue) {
        HAPPY(TactileEngine.Cue.PIP_HAPPY),
        LOVE(TactileEngine.Cue.PIP_LOVE),
        PING(TactileEngine.Cue.PIP_PING),
        CELEBRATE(TactileEngine.Cue.PIP_CELEBRATE),
        STARTLED(TactileEngine.Cue.PIP_STARTLED),
        DIZZY(TactileEngine.Cue.PIP_DIZZY)
    }

    fun play(context: Context?, chirp: Chirp) {
        TactileEngine.play(context, chirp.cue)
    }
}
