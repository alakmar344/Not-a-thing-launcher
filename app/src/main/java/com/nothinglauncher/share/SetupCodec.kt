package com.nothinglauncher.share

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Compact aesthetic setup encoder (`NT3:` v1.5 format) & `nothing://setup?c=...` deep link codec.
 *
 * `NT3:` encodes ALL global `NothingEnv` axes (`themeMode`, `lookPreset`, `frostLevelPct`,
 * `fontFamily`, `cornerLanguage`, `densityMode`, `wallpaperTintIcons`, `clockFrameless`,
 * `accentHueDeg`, `accentIntensityPct`) cleanly under the 213-byte QR ceiling, while maintaining
 * 100% backward decode compatibility with `NT2:` codes.
 *
 * Security & privacy contract: ONLY aesthetic and layout preferences are serialized
 * (zero hidden Vault packages, custom private labels, or personal notes).
 */
object SetupCodec {

    private const val PREFIX_V3 = "NT3:"
    private const val PREFIX_V2 = "NT2:"
    private const val MAGIC = 0x4E54
    private const val FORMAT_VERSION_V2 = 2
    private const val FORMAT_VERSION_V3 = 3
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
        val nightDimDots: Boolean,
        val clockFaceMode: Int,
        val visualQuality: NothingPrefs.VisualQuality,
        val bentoStackPage: Int,
        val surfacePresetName: String,
        val iconPackPackage: String,
        val explicitSurfaces: Map<String, AccentTheme.WidgetSurface>,
        val iconShape: NothingPrefs.IconShape = NothingPrefs.IconShape.SQUIRCLE,
        // v1.5 NothingEnv axes (defaulted safely when decoding legacy NT2:)
        val themeMode: BootPrefs.ThemeMode = BootPrefs.ThemeMode.DARK,
        val lookPreset: BootPrefs.LookPreset = BootPrefs.LookPreset.LUCENT,
        val frostLevelPct: Int = BootPrefs.DEFAULT_FROST_PCT,
        val fontFamily: BootPrefs.FontFamily = BootPrefs.FontFamily.GEIST,
        val cornerLanguage: BootPrefs.CornerLanguage = BootPrefs.CornerLanguage.BALANCED,
        val densityMode: BootPrefs.DensityMode = BootPrefs.DensityMode.STANDARD,
        val wallpaperTintIcons: Boolean = false,
        val clockFrameless: Boolean = false,
        val accentHueDeg: Float = -1f,
        val accentIntensityPct: Int = BootPrefs.DEFAULT_INTENSITY_PCT,
    ) {
        fun recipeSummary(context: Context): String {
            val lookName = when (themeMode) {
                BootPrefs.ThemeMode.LIGHT -> context.getString(com.nothinglauncher.R.string.nt_theme_alabaster)
                BootPrefs.ThemeMode.BLACK -> context.getString(com.nothinglauncher.R.string.nt_theme_monolith)
                else -> when (lookPreset) {
                    BootPrefs.LookPreset.LUCENT -> context.getString(com.nothinglauncher.R.string.nt_theme_crystal)
                    BootPrefs.LookPreset.ADAPTIVE -> "Adaptive"
                    else -> context.getString(com.nothinglauncher.R.string.nt_theme_obsidian)
                }
            }
            val iconName = when (iconStyle) {
                NothingPrefs.IconStyle.MONO -> context.getString(com.nothinglauncher.R.string.icons_mono)
                NothingPrefs.IconStyle.DOTS -> context.getString(com.nothinglauncher.R.string.nt_icon_dots)
                NothingPrefs.IconStyle.GLASS -> context.getString(com.nothinglauncher.R.string.nt_chip_glass)
                NothingPrefs.IconStyle.COLOR -> context.getString(com.nothinglauncher.R.string.icons_color)
            }
            val accentName = if (accentHueDeg >= 0f) {
                "Hue ${accentHueDeg.toInt()}°"
            } else {
                context.getString(accentPalette.labelRes)
            }
            return "$lookName · $iconName · $accentName"
        }
    }

    fun fromPrefs(context: Context): SetupPayload {
        val prefs = NothingPrefs.get(context)
        val bp = BootPrefs.snapshot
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
            nightDimDots = prefs.nightDimDots,
            clockFaceMode = prefs.clockFaceMode,
            visualQuality = prefs.visualQuality,
            bentoStackPage = prefs.bentoStackPage,
            surfacePresetName = preset.name,
            iconPackPackage = prefs.iconPackPackage.take(120),
            explicitSurfaces = explicit,
            iconShape = prefs.iconShape,
            themeMode = bp.themeMode,
            lookPreset = bp.lookPreset,
            frostLevelPct = bp.frostLevelPct,
            fontFamily = bp.fontFamily,
            cornerLanguage = bp.cornerLanguage,
            densityMode = bp.densityMode,
            wallpaperTintIcons = bp.wallpaperTintIcons,
            clockFrameless = bp.clockFrameless,
            accentHueDeg = bp.accentHueDeg,
            accentIntensityPct = bp.accentIntensityPct,
        )
    }

    fun encode(context: Context): String = encodePayload(fromPrefs(context))

    fun encodePayload(p: SetupPayload): String {
        val raw = ByteArrayOutputStream()
        DataOutputStream(raw).use { out ->
            out.writeShort(MAGIC)
            out.writeByte(FORMAT_VERSION_V3)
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
            if (p.nightDimDots) flags = flags or 64
            if (p.iconShape == NothingPrefs.IconShape.CIRCLE) flags = flags or 128
            out.writeByte(flags)
            val clockByte = (p.clockFaceMode and 0x07) or 0x10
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
            // Compact bit-packed v1.5 trailer (6 bytes fixed!)
            val packedAxes = (p.themeMode.ordinal and 0x03) or
                ((p.lookPreset.ordinal and 0x03) shl 2) or
                ((p.fontFamily.ordinal and 0x03) shl 4) or
                ((p.cornerLanguage.ordinal and 0x03) shl 6)
            val packedAxes2 = (p.densityMode.ordinal and 0x03) or
                (if (p.wallpaperTintIcons) 4 else 0) or
                (if (p.clockFrameless) 8 else 0)
            out.writeByte(packedAxes)
            out.writeByte(packedAxes2)
            out.writeByte(p.frostLevelPct.coerceIn(0, 100))
            out.writeShort(if (p.accentHueDeg >= 0f && p.accentHueDeg.isFinite()) p.accentHueDeg.toInt().coerceIn(0, 359) else 0xFFFF)
            out.writeByte(p.accentIntensityPct.coerceIn(0, 100))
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
        return "$PREFIX_V3$b64"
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
            val c = uri.getQueryParameter("c")?.trim()
            return c?.takeIf { (it.startsWith(PREFIX_V3) || it.startsWith(PREFIX_V2)) && it.length <= MAX_RAW_INPUT_LEN }
        }
        if ((trimmed.startsWith(PREFIX_V3) || trimmed.startsWith(PREFIX_V2)) && trimmed.length <= MAX_RAW_INPUT_LEN) {
            return trimmed
        }
        return null
    }

    fun decode(rawInput: String?): SetupPayload? {
        val code = extractCode(rawInput) ?: return null
        val isV3 = code.startsWith(PREFIX_V3)
        val b64 = code.removePrefix(if (isV3) PREFIX_V3 else PREFIX_V2)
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
                if (ver != FORMAT_VERSION_V2 && ver != FORMAT_VERSION_V3) return null
                val bg = NothingPrefs.Background.entries.getOrNull(inp.readUnsignedByte()) ?: return null
                val pal = AccentTheme.Palette.entries.getOrNull(inp.readUnsignedByte()) ?: return null
                val icon = NothingPrefs.IconStyle.entries.getOrNull(inp.readUnsignedByte()) ?: return null
                val drawer = NothingPrefs.DrawerLayoutMode.entries.getOrNull(inp.readUnsignedByte()) ?: return null
                val flags = inp.readUnsignedByte()
                val rawClockByte = inp.readUnsignedByte()
                val clockFace = (rawClockByte and 0x07).coerceIn(0, 4)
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

                var themeMode = when (preset) {
                    AccentTheme.SurfacePreset.PAPER -> BootPrefs.ThemeMode.LIGHT
                    AccentTheme.SurfacePreset.CONTRAST -> BootPrefs.ThemeMode.BLACK
                    else -> BootPrefs.ThemeMode.DARK
                }
                var lookPreset = if (preset == AccentTheme.SurfacePreset.LIQUID) BootPrefs.LookPreset.LUCENT else BootPrefs.LookPreset.CLASSIC
                var fontFamily = BootPrefs.FontFamily.GEIST
                var cornerLanguage = BootPrefs.CornerLanguage.BALANCED
                var densityMode = BootPrefs.DensityMode.STANDARD
                var wallpaperTintIcons = false
                var clockFrameless = false
                var frostPct = BootPrefs.DEFAULT_FROST_PCT
                var hueDeg = -1f
                var intensityPct = BootPrefs.DEFAULT_INTENSITY_PCT

                if (ver == FORMAT_VERSION_V3 && inp.available() >= 6) {
                    val p1 = inp.readUnsignedByte()
                    val p2 = inp.readUnsignedByte()
                    themeMode = BootPrefs.ThemeMode.entries.getOrNull(p1 and 0x03) ?: themeMode
                    lookPreset = BootPrefs.LookPreset.entries.getOrNull((p1 shr 2) and 0x03) ?: lookPreset
                    fontFamily = BootPrefs.FontFamily.entries.getOrNull((p1 shr 4) and 0x03) ?: fontFamily
                    cornerLanguage = BootPrefs.CornerLanguage.entries.getOrNull((p1 shr 6) and 0x03) ?: cornerLanguage
                    densityMode = BootPrefs.DensityMode.entries.getOrNull(p2 and 0x03) ?: densityMode
                    wallpaperTintIcons = (p2 and 4) != 0
                    clockFrameless = (p2 and 8) != 0
                    frostPct = inp.readUnsignedByte().coerceIn(0, 100)
                    val rawHue = inp.readUnsignedShort()
                    hueDeg = if (rawHue in 0..359) rawHue.toFloat() else -1f
                    intensityPct = inp.readUnsignedByte().coerceIn(0, 100)
                } else if (inp.available() > 0) {
                    // Consume legacy trailing pipLookByte safely.
                    inp.readUnsignedByte()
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
                    nightDimDots = (flags and 64) != 0,
                    clockFaceMode = clockFace,
                    visualQuality = quality,
                    bentoStackPage = bentoPage,
                    surfacePresetName = preset.name,
                    iconPackPackage = packPkg,
                    explicitSurfaces = surfaces,
                    iconShape = if ((flags and 128) != 0) NothingPrefs.IconShape.CIRCLE else NothingPrefs.IconShape.SQUIRCLE,
                    themeMode = themeMode,
                    lookPreset = lookPreset,
                    frostLevelPct = frostPct,
                    fontFamily = fontFamily,
                    cornerLanguage = cornerLanguage,
                    densityMode = densityMode,
                    wallpaperTintIcons = wallpaperTintIcons,
                    clockFrameless = clockFrameless,
                    accentHueDeg = hueDeg,
                    accentIntensityPct = intensityPct,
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
            nightDimDots = payload.nightDimDots
            clockFaceMode = payload.clockFaceMode
            visualQuality = payload.visualQuality
            bentoStackPage = payload.bentoStackPage
            iconPackPackage = safePack
            iconShape = payload.iconShape
            clockFrameless = payload.clockFrameless
            clearAllWidgetSurfaces()
            AccentTheme.SurfacePreset.entries.firstOrNull { it.name == payload.surfacePresetName }?.let {
                AccentTheme.applySurfacePreset(context, it)
            }
            payload.explicitSurfaces.forEach { (k, s) -> setWidgetSurface(k, s) }
        }
        LauncherDataStore.applySnapshot(context) { cur ->
            cur.copy(
                themeMode = payload.themeMode,
                lookPreset = payload.lookPreset,
                frostLevelPct = payload.frostLevelPct,
                fontFamily = payload.fontFamily,
                cornerLanguage = payload.cornerLanguage,
                densityMode = payload.densityMode,
                wallpaperTintIcons = payload.wallpaperTintIcons,
                clockFrameless = payload.clockFrameless,
                accentHueDeg = payload.accentHueDeg,
                accentIntensityPct = payload.accentIntensityPct,
                iconStyle = payload.iconStyle.name,
                iconShape = payload.iconShape.name,
            )
        }
        AccentTheme.notifyThemeChanged()
    }
}
