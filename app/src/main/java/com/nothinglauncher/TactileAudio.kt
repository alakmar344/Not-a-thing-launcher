package com.nothinglauncher

import android.content.Context
import com.nothinglauncher.core.TactileEngine

/**
 * Compatibility facade over [TactileEngine] so existing callers share one pooled daemon audio
 * engine with ringer/vibrate, focus-mode, and Ultra Zero-Idle etiquette gating.
 */
object TactileAudio {
    fun playTick(context: Context) {
        TactileEngine.play(context, TactileEngine.Cue.TICK)
    }

    fun release() {
        TactileEngine.trimMemory()
    }
}
