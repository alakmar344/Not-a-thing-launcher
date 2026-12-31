package com.nothinglauncher.share

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Compact aesthetic setup encoder (`NT2:` prefix) & `nothing://setup?c=...` deep link codec.
 *
 * Security & privacy contract: ONLY aesthetic and layout preferences are serialized
 * (zero hidden Vault packages, custom private labels, or personal notes).
 */
object SetupCodec {

    private const val PREFIX = "NT2:"
    private const val MAGIC = 0x4E54
    private const val FORMAT_VERSION = 2
    private const val MAX_DECOMPRESSED_BYTES = 1024
    private const val MAX_RAW_INPUT_LEN = 4352
    private const val MAX_INFLATE_ITERS = 16
    private val PACKAGE_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    data class SetupPayload(
        val background: NothingPrefs.Background,
        val accentPalette: AccentTheme.Palette,
        val iconStyle: NothingPrefs.IconStyle,
        val drawerLayoutMode: NothingPrefs.DrawerLayoutMode,
        val showSeconds: Boolean,
        val hideHomeLabels: Boolean,
        val showSearchPill: Boolean,
        val lockHomeLayout: Boolean,
        val focusAutoSound: Boolean,
        val showDrawerRecents: Boolean,
        val nightDimDots: Boolean,
        val clockFaceMode: Int,
        val visualQuality: NothingPrefs.VisualQuality,
        val bentoStackPage: Int,
        val surfacePresetName: String,
        val iconPackPackage: String,
        val explicitSurfaces: Map<String, AccentTheme.WidgetSurface>,
        val iconShape: NothingPrefs.IconShape = NothingPrefs.IconShape.SQUIRCLE,
        val showMascot: Boolean = false,
        val pipFinish: com.nothinglauncher.core.design.PipFinish = com.nothinglauncher.core.design.PipFinish.STEEL,
        val pipFlair: com.nothinglauncher.core.design.PipFlair = com.nothinglauncher.core.design.PipFlair.BEACON,
        val pipStageSize: NothingPrefs.PipStageSize = NothingPrefs.PipStageSize.STANDARD
    ) {
        fun recipeSummary(context: Context): String {
            val lookName = when (surfacePresetName) {
                AccentTheme.SurfacePreset.PAPER.name -> context.getString(com.nothinglauncher.R.string.nt_theme_alabaster)
                AccentTheme.SurfacePreset.CONTRAST.name -> context.getString(com.nothinglauncher.R.string.nt_theme_monolith)
                AccentTheme.SurfacePreset.LIQUID.name -> context.getString(com.nothinglauncher.R.string.nt_theme_crystal)
                else -> context.getString(com.nothinglauncher.R.string.nt_theme_obsidian)
            }
            val iconName = when (iconStyle) {
                NothingPrefs.IconStyle.MONO -> context.getString(com.nothinglauncher.R.string.icons_mono)
                NothingPrefs.IconStyle.DOTS -> context.getString(com.nothinglauncher.R.string.nt_icon_dots)
                NothingPrefs.IconStyle.GLASS -> context.getString(com.nothinglauncher.R.string.nt_chip_glass)
                NothingPrefs.IconStyle.COLOR -> context.getString(com.nothinglauncher.R.string.icons_color)
            }
            val accentName = context.getString(accentPalette.labelRes)
            return "$lookName · $iconName · $accentName"
        }
    }

    fun fromPrefs(context: Context): SetupPayload {
        val prefs = NothingPrefs.get(context)
        val preset = AccentTheme.activeSurfacePreset(context)
        val explicit = LinkedHashMap<String, AccentTheme.WidgetSurface>()
        for ((k, _) in AccentTheme.WIDGET_SURFACE_KEYS) {
            val s = prefs.widgetSurface(k)
            if (s != AccentTheme.WidgetSurface.DEFAULT) explicit[k] = s
        }
        return SetupPayload(
            background = prefs.background,
            accentPalette = prefs.accentPalette,
            iconStyle = prefs.iconStyle,
            drawerLayoutMode = prefs.drawerLayoutMode,
            showSeconds = prefs.showSeconds,
            hideHomeLabels = prefs.hideHomeLabels,
            showSearchPill = prefs.showSearchPill,
            lockHomeLayout = prefs.lockHomeLayout,
            focusAutoSound = prefs.focusAutoSound,
            showDrawerRecents = prefs.showDrawerRecents,
            nightDimDots = prefs.nightDimDots,
            clockFaceMode = prefs.clockFaceMode,
            visualQuality = prefs.visualQuality,
            bentoStackPage = prefs.bentoStackPage,
            surfacePresetName = preset.name,
            iconPackPackage = prefs.iconPackPackage.take(120),
            explicitSurfaces = explicit,
            iconShape = prefs.iconShape,
            showMascot = prefs.showMascot,
            pipFinish = prefs.pipFinish,
            pipFlair = prefs.pipFlair,
            pipStageSize = prefs.pipStageSize
        )
    }

    fun encode(context: Context): String = encodePayload(fromPrefs(context))

    fun encodePayload(p: SetupPayload): String {
        val raw = ByteArrayOutputStream()
        DataOutputStream(raw).use { out ->
            out.writeShort(MAGIC)
            out.writeByte(FORMAT_VERSION)
            out.writeByte(p.background.ordinal)
            out.writeByte(p.accentPalette.ordinal)
            out.writeByte(p.iconStyle.ordinal)
            out.writeByte(p.drawerLayoutMode.ordinal)
            var flags = 0
            if (p.showSeconds) flags = flags or 1
            if (p.hideHomeLabels) flags = flags or 2
            if (p.showSearchPill) flags = flags or 4
            if (p.lockHomeLayout) flags = flags or 8
            if (p.focusAutoSound) flags = flags or 16
            if (p.showDrawerRecents) flags = flags or 32
            if (p.nightDimDots) flags = flags or 64
            if (p.iconShape == NothingPrefs.IconShape.CIRCLE) flags = flags or 128
            out.writeByte(flags)
            val clockByte = (p.clockFaceMode and 0x07) or (if (!p.showMascot) 0x10 else 0)
            out.writeByte(clockByte)
            out.writeByte(p.visualQuality.ordinal)
            out.writeByte(p.bentoStackPage.coerceIn(0, 4))
            val presetIdx = AccentTheme.SurfacePreset.entries
                .indexOfFirst { it.name == p.surfacePresetName }
                .coerceAtLeast(0)
            out.writeByte(presetIdx)
            out.writeUTF(p.iconPackPackage.take(120))
            val keys = AccentTheme.WIDGET_SURFACE_KEYS
            out.writeByte(p.explicitSurfaces.size.coerceAtMost(32))
            var written = 0
            for ((k, s) in p.explicitSurfaces) {
                if (written++ >= 32) break
                val idx = keys.indexOfFirst { it.first == k }
                if (idx >= 0) {
                    out.writeByte(idx)
                    out.writeByte(s.ordinal)
                } else {
                    out.writeByte(0xFF)
                    out.writeByte(0)
                }
            }
            val pipLookByte = (p.pipFinish.ordinal and 0x07) or
                ((p.pipFlair.ordinal and 0x03) shl 3) or
                ((p.pipStageSize.ordinal and 0x03) shl 5)
            out.writeByte(pipLookByte)
        }

        val input = raw.toByteArray()
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        val compOut = ByteArrayOutputStream()
        try {
            deflater.setInput(input)
            deflater.finish()
            val buf = ByteArray(256)
            var iters = 0
            while (!deflater.finished() && iters++ < MAX_INFLATE_ITERS) {
                val n = deflater.deflate(buf)
                if (n <= 0) break
                compOut.write(buf, 0, n)
            }
        } finally {
            deflater.end()
        }

        val b64 = Base64.encodeToString(
            compOut.toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$PREFIX$b64"
    }

    fun toUri(code: String): String {
        val clean = extractCode(code) ?: code.trim()
        return "nothing://setup?c=${Uri.encode(clean)}"
    }

    fun extractCode(rawInput: String?): String? {
        if (rawInput.isNullOrBlank() || rawInput.length > MAX_RAW_INPUT_LEN) return null
        val trimmed = rawInput.trim()
        if (trimmed.startsWith("nothing://", ignoreCase = true)) {
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
            if (!uri.scheme.equals("nothing", ignoreCase = true)) return null
            if (!uri.host.equals("setup", ignoreCase = true)) return null
            if (!uri.path.isNullOrEmpty() && uri.path != "/") return null
            val c = uri.getQueryParameter("c")
            return c?.trim()?.takeIf { it.startsWith(PREFIX) && it.length <= MAX_RAW_INPUT_LEN }
        }
        if (trimmed.startsWith(PREFIX) && trimmed.length <= MAX_RAW_INPUT_LEN) return trimmed
        return null
    }

    fun decode(rawInput: String?): SetupPayload? {
        val code = extractCode(rawInput) ?: return null
        val b64 = code.removePrefix(PREFIX)
        if (b64.isBlank() || b64.length > 4096) return null
        return try {
            val compressed = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val inflater = Inflater(true)
            val decompressed = ByteArrayOutputStream()
            try {
                val outBuf = ByteArray(256)
                inflater.setInput(compressed)
                var total = 0
                var iters = 0
                while (!inflater.finished()) {
                    if (++iters > MAX_INFLATE_ITERS) return null
                    val n = inflater.inflate(outBuf)
                    if (n <= 0) {
                        if (inflater.needsInput() || inflater.needsDictionary() || inflater.remaining == 0) break
                        return null
                    }
                    total += n
                    if (total > MAX_DECOMPRESSED_BYTES) return null
                    decompressed.write(outBuf, 0, n)
                }
            } finally {
                inflater.end()
            }

            DataInputStream(decompressed.toByteArray().inputStream()).use { inp ->
                val magic = inp.readUnsignedShort()
                if (magic != MAGIC) return null
                val ver = inp.readUnsignedByte()
                if (ver != FORMAT_VERSION) return null
                val bg = NothingPrefs.Background.entries.getOrNull(inp.readUnsignedByte())
                    ?: return null
                val pal = AccentTheme.Palette.entries.getOrNull(inp.readUnsignedByte())
                    ?: return null
                val icon = NothingPrefs.IconStyle.entries.getOrNull(inp.readUnsignedByte())
                    ?: return null
                val drawer = NothingPrefs.DrawerLayoutMode.entries.getOrNull(inp.readUnsignedByte())
                    ?: return null
                val flags = inp.readUnsignedByte()
                val rawClockByte = inp.readUnsignedByte()
                val clockFace = (rawClockByte and 0x07).coerceIn(0, 4)
                val showMascot = (rawClockByte and 0x10) == 0
                val quality = NothingPrefs.VisualQuality.entries.getOrNull(inp.readUnsignedByte())
                    ?: NothingPrefs.VisualQuality.AUTO
                val bentoPage = inp.readUnsignedByte().coerceIn(0, 4)
                val presetIdx = inp.readUnsignedByte()
                val preset = AccentTheme.SurfacePreset.entries.getOrNull(presetIdx)
                    ?: AccentTheme.SurfacePreset.DEFAULT
                val rawPackPkg = inp.readUTF().trim().take(120)
                val packPkg = if (rawPackPkg.isEmpty() || PACKAGE_REGEX.matches(rawPackPkg)) rawPackPkg else ""
                val surfCount = inp.readUnsignedByte().coerceAtMost(32)
                val surfaces = LinkedHashMap<String, AccentTheme.WidgetSurface>()
                val keys = AccentTheme.WIDGET_SURFACE_KEYS
                repeat(surfCount) {
                    val kIdx = inp.readUnsignedByte()
                    val sIdx = inp.readUnsignedByte()
                    val key = keys.getOrNull(kIdx)?.first
                    val surf = AccentTheme.WidgetSurface.entries.getOrNull(sIdx)
                    if (key != null && surf != null) surfaces[key] = surf
                }
                val pipLookByte = if (inp.available() > 0) inp.readUnsignedByte() else 0
                val pipFinish = com.nothinglauncher.core.design.PipFinish.entries.getOrElse(pipLookByte and 0x07) {
                    com.nothinglauncher.core.design.PipFinish.STEEL
                }
                val pipFlair = com.nothinglauncher.core.design.PipFlair.entries.getOrElse((pipLookByte ushr 3) and 0x03) {
                    com.nothinglauncher.core.design.PipFlair.BEACON
                }
                val pipStageSize = NothingPrefs.PipStageSize.entries.getOrElse((pipLookByte ushr 5) and 0x03) {
                    NothingPrefs.PipStageSize.STANDARD
                }
                SetupPayload(
                    background = bg,
                    accentPalette = pal,
                    iconStyle = icon,
                    drawerLayoutMode = drawer,
                    showSeconds = (flags and 1) != 0,
                    hideHomeLabels = (flags and 2) != 0,
                    showSearchPill = (flags and 4) != 0,
                    lockHomeLayout = (flags and 8) != 0,
                    focusAutoSound = (flags and 16) != 0,
                    showDrawerRecents = (flags and 32) != 0,
                    nightDimDots = (flags and 64) != 0,
                    clockFaceMode = clockFace,
                    visualQuality = quality,
                    bentoStackPage = bentoPage,
                    surfacePresetName = preset.name,
                    iconPackPackage = packPkg,
                    explicitSurfaces = surfaces,
                    iconShape = if ((flags and 128) != 0) NothingPrefs.IconShape.CIRCLE else NothingPrefs.IconShape.SQUIRCLE,
                    showMascot = showMascot,
                    pipFinish = pipFinish,
                    pipFlair = pipFlair,
                    pipStageSize = pipStageSize
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Applies aesthetic setup fields cleanly WITHOUT modifying Vault hiddenPackages, notes,
     * custom app labels, or custom icon paths outside valid bounds.
     */
    fun applyTo(context: Context, payload: SetupPayload) {
        val prefs = NothingPrefs.get(context)
        val safePack = payload.iconPackPackage.trim().let {
            if (it.isEmpty() || PACKAGE_REGEX.matches(it)) it else ""
        }
        prefs.editBatch {
            background = payload.background
            accentPalette = payload.accentPalette
            iconStyle = payload.iconStyle
            drawerLayoutMode = payload.drawerLayoutMode
            showSeconds = payload.showSeconds
            hideHomeLabels = payload.hideHomeLabels
            showSearchPill = payload.showSearchPill
            lockHomeLayout = payload.lockHomeLayout
            focusAutoSound = payload.focusAutoSound
            showDrawerRecents = payload.showDrawerRecents
            nightDimDots = payload.nightDimDots
            clockFaceMode = payload.clockFaceMode
            visualQuality = payload.visualQuality
            bentoStackPage = payload.bentoStackPage
            iconPackPackage = safePack
            iconShape = payload.iconShape
            showMascot = payload.showMascot
            pipFinish = payload.pipFinish
            pipFlair = payload.pipFlair
            pipStageSize = payload.pipStageSize
            clearAllWidgetSurfaces()
            AccentTheme.SurfacePreset.entries.firstOrNull { it.name == payload.surfacePresetName }?.let {
                AccentTheme.applySurfacePreset(context, it)
            }
            payload.explicitSurfaces.forEach { (k, s) -> setWidgetSurface(k, s) }
        }
        AccentTheme.notifyThemeChanged()
    }
}
