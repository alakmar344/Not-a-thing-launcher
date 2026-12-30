package com.nothinglauncher.core.design

/** Shared Pip companion customization types owned by `:core:design` so `:feature:pip` stays isolated from `:app`. */
enum class PipFinish { STEEL, OBSIDIAN, CERAMIC, COPPER, SAGE }

enum class PipFlair { BEACON, SPROUT, STAR, HALO }

enum class PipChirp { HAPPY, LOVE, PING, CELEBRATE, STARTLED, DIZZY }

data class PipConfig(
    val accentColor: Int = DesignTokens.SIGNAL_RED_LIGHT,
    val circleShape: Boolean = false,
    val finish: PipFinish = PipFinish.STEEL,
    val flair: PipFlair = PipFlair.BEACON,
    val ambientIdleEnabled: Boolean = true,
)
