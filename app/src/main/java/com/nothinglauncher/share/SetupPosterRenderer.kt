package com.nothinglauncher.share

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import java.io.File
import java.io.FileOutputStream

/**
 * Renders Concept 4's museum-minimalist `1080×1350` Share Setup Poster PNG on Android [Canvas]:
 * - Crisp paper/obsidian dot backdrop
 * - Live miniature phone frame matching the user's current look, accent & icon style
 * - Compact `NT2:` recipe badge + scannable dot-matrix QR with Signal Red finder core
 */
object SetupPosterRenderer {

    const val POSTER_WIDTH = 1080
    const val POSTER_HEIGHT = 1350

    fun renderPoster(context: Context, code: String = SetupCodec.encode(context)): Bitmap {
        val payload = SetupCodec.decode(code) ?: SetupCodec.fromPrefs(context)
        val bmp = Bitmap.createBitmap(POSTER_WIDTH, POSTER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val isPaperPoster = payload.surfacePresetName == AccentTheme.SurfacePreset.PAPER.name
        val bgColor = if (isPaperPoster) 0xFFF3F1EC.toInt() else 0xFF0F1014.toInt()
        val cardBg = if (isPaperPoster) 0xFFF8F7F3.toInt() else 0xFF1A1C23.toInt()
        val cardRim = if (isPaperPoster) 0xFFE3E0D8.toInt() else 0xFF282B35.toInt()
        val textPrimary = if (isPaperPoster) 0xFF26272C.toInt() else 0xFFE4E3DE.toInt()
        val textSecondary = if (isPaperPoster) 0xFF72737A.toInt() else 0xFF93949D.toInt()
        val dotOff = if (isPaperPoster) 0xFFE6E3DC.toInt() else 0xFF20222A.toInt()
        val accent = if (payload.accentPalette == AccentTheme.Palette.DYNAMIC) {
            AccentTheme.resolveDynamicAccent(context)
        } else {
            payload.accentPalette.colorHex
        }

        // 1. Matte backdrop + architectural subtle dot field
        canvas.drawColor(bgColor)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotOff }
        var gx = 36f
        while (gx < POSTER_WIDTH) {
            var gy = 36f
            while (gy < POSTER_HEIGHT) {
                canvas.drawCircle(gx, gy, 2.2f, gridPaint)
                gy += 36f
            }
            gx += 36f
        }

        val groteskMed = runCatching {
            androidx.core.content.res.ResourcesCompat.getFont(context, R.font.plus_jakarta_medium)
        }.getOrNull() ?: Typeface.DEFAULT
        val monoReg = runCatching {
            androidx.core.content.res.ResourcesCompat.getFont(context, R.font.plus_jakarta)
        }.getOrNull() ?: Typeface.DEFAULT

        // 2. Top museum eyebrow header + redesigned Pip emblem
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        if (payload.showMascot) {
            val earPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB0BCC5.toInt() }
            canvas.drawRoundRect(RectF(70f, 87f, 77f, 98f), 3f, 3f, earPaint)
            canvas.drawRoundRect(RectF(109f, 87f, 116f, 98f), 3f, 3f, earPaint)
            val stalkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF9AA8B3.toInt()
                strokeWidth = 2.5f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(93f, 75f, 93f, 67f, stalkPaint)
            canvas.drawCircle(93f, 65f, 4.5f, dotPaint)

            val badgeRect = RectF(74f, 75f, 112f, 111f)
            val badgeBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4C6373.toInt() }
            val badgeRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
                color = 0x99B9CEDB.toInt()
            }
            if (payload.iconShape == NothingPrefs.IconShape.CIRCLE) {
                canvas.drawRoundRect(badgeRect, 18f, 18f, badgeBody)
                canvas.drawRoundRect(badgeRect, 18f, 18f, badgeRim)
            } else {
                val badgePath = android.graphics.Path()
                com.nothinglauncher.OpticalShapes.buildSquirclePath(
                    badgePath, badgeRect.left, badgeRect.top, badgeRect.right, badgeRect.bottom
                )
                canvas.drawPath(badgePath, badgeBody)
                canvas.drawPath(badgePath, badgeRim)
            }

            val visorRect = RectF(79f, 80f, 107f, 105f)
            val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF12161E.toInt() }
            if (payload.iconShape == NothingPrefs.IconShape.CIRCLE) {
                canvas.drawRoundRect(visorRect, 12.5f, 12.5f, visorPaint)
            } else {
                val visorPath = android.graphics.Path()
                com.nothinglauncher.OpticalShapes.buildSquirclePath(
                    visorPath, visorRect.left, visorRect.top, visorRect.right, visorRect.bottom
                )
                canvas.drawPath(visorPath, visorPaint)
            }

            val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF6F4EC.toInt() }
            canvas.drawCircle(88f, 92f, 2.6f, eyePaint)
            canvas.drawCircle(98f, 92f, 2.6f, eyePaint)
        } else {
            canvas.drawCircle(92f, 92f, 11f, dotPaint)
        }

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = groteskMed
            textSize = 26f
            letterSpacing = 0.04f
            color = textSecondary
        }
        canvas.drawText("Not a Thing · v${appVersionName(context)}", 122f, 101f, brandPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = groteskMed
            textSize = 54f
            color = textPrimary
        }
        canvas.drawText("Home Setup", 80f, 174f, titlePaint)

        val recipePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = groteskMed
            textSize = 28f
            color = textSecondary
        }
        canvas.drawText(payload.recipeSummary(context), 80f, 220f, recipePaint)

        // 3. Central miniature phone mockup stage
        val phoneRect = RectF(180f, 274f, 900f, 954f)
        val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBg }
        val bezelRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = cardRim
        }
        canvas.drawRoundRect(phoneRect, 56f, 56f, bezelPaint)
        canvas.drawRoundRect(phoneRect, 56f, 56f, bezelRimPaint)

        // Hero Clock widget preview inside mini frame
        val isLiquid = payload.surfacePresetName == AccentTheme.SurfacePreset.LIQUID.name
        val clockRect = RectF(228f, 336f, 852f, 520f)
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (isLiquid) {
                shader = LinearGradient(
                    clockRect.left, clockRect.top, clockRect.left, clockRect.bottom,
                    0xB826262F.toInt(), 0x96121218.toInt(), Shader.TileMode.CLAMP
                )
            } else {
                color = if (isPaperPoster) 0xFFEFEDE7.toInt() else 0xFF1D1D24.toInt()
            }
        }
        canvas.drawRoundRect(clockRect, 36f, 36f, tilePaint)
        canvas.drawRoundRect(clockRect, 36f, 36f, bezelRimPaint)

        val clockTimePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoReg
            textSize = 86f
            color = textPrimary
        }
        canvas.drawText("10:09", 268f, 444f, clockTimePaint)
        canvas.drawCircle(802f, 382f, 9f, dotPaint)

        // Mini pair: Ceramic Battery tile + Glass Weather tile
        val batRect = RectF(228f, 544f, 526f, 706f)
        val weaRect = RectF(554f, 544f, 852f, 706f)
        val batPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3F2ED.toInt() }
        canvas.drawRoundRect(batRect, 34f, 34f, batPaint)
        canvas.drawRoundRect(weaRect, 34f, 34f, tilePaint)
        canvas.drawRoundRect(weaRect, 34f, 34f, bezelRimPaint)

        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoReg
            textSize = 50f
            color = 0xFF141418.toInt()
        }
        canvas.drawText("78%", 262f, 642f, inkPaint)
        val weaTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoReg
            textSize = 50f
            color = textPrimary
        }
        canvas.drawText("21°", 590f, 642f, weaTextPaint)

        // 4 Stylised app disc previews
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val discY = 786f
        val discStartX = 286f
        repeat(4) { idx ->
            val cx = discStartX + idx * 168f
            discPaint.color = when {
                isLiquid -> 0xB8282832.toInt()
                payload.iconStyle == NothingPrefs.IconStyle.COLOR && idx == 1 -> accent
                isPaperPoster -> 0xFFE5E3DC.toInt()
                else -> 0xFF23232B.toInt()
            }
            canvas.drawCircle(cx, discY, 44f, discPaint)
            canvas.drawCircle(cx, discY, 44f, bezelRimPaint)
            val dotCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) accent else textPrimary
            }
            canvas.drawCircle(cx, discY, 10f, dotCorePaint)
        }

        // Frosted Search Pill at bottom of mini screen
        val pillRect = RectF(228f, 858f, 852f, 922f)
        canvas.drawRoundRect(pillRect, 32f, 32f, tilePaint)
        canvas.drawRoundRect(pillRect, 32f, 32f, bezelRimPaint)

        // 4. Museum Footer Card + Scannable Dot-Matrix QR
        val footerRect = RectF(80f, 1004f, 1000f, 1274f)
        canvas.drawRoundRect(footerRect, 36f, 36f, bezelPaint)
        canvas.drawRoundRect(footerRect, 36f, 36f, bezelRimPaint)

        // Left metadata + palette swatches
        canvas.drawText("SCAN TO APPLY", 122f, 1072f, brandPaint)
        canvas.drawText(
            context.getString(payload.accentPalette.labelRes),
            122f,
            1132f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = groteskMed
                textSize = 38f
                color = textPrimary
            }
        )
        val presetLabel = when (payload.surfacePresetName) {
            AccentTheme.SurfacePreset.PAPER.name -> context.getString(R.string.nt_theme_alabaster)
            AccentTheme.SurfacePreset.CONTRAST.name -> context.getString(R.string.nt_theme_monolith)
            AccentTheme.SurfacePreset.LIQUID.name -> context.getString(R.string.nt_theme_crystal)
            else -> context.getString(R.string.nt_theme_obsidian)
        }
        canvas.drawText(
            "$presetLabel · Warm Stationery",
            122f,
            1180f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = groteskMed
                textSize = 24f
                color = textSecondary
            }
        )

        val swatchColors = listOf(bgColor, cardRim, textPrimary, accent)
        swatchColors.forEachIndexed { idx, col ->
            val sx = 140f + idx * 44f
            canvas.drawCircle(sx, 1228f, 13f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
            canvas.drawCircle(sx, 1228f, 13f, bezelRimPaint)
        }

        // Right high-contrast circular dot-matrix QR encoded strictly from the validated payload.
        val canonicalCode = SetupCodec.encodePayload(payload)
        val qrUri = SetupCodec.toUri(canonicalCode)
        val qrBounds = RectF(742f, 1028f, 964f, 1250f)
        val matrix = runCatching { QrMatrixEncoder.encode(qrUri) }.getOrNull()
        if (matrix != null) {
            QrMatrixEncoder.drawDotMatrixQr(
                canvas = canvas,
                matrix = matrix,
                bounds = qrBounds,
                darkColor = 0xFF141418.toInt(),
                accentColor = accent,
                cardBgColor = 0xFFF7F6F2.toInt()
            )
        } else {
            val fallbackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF7F6F2.toInt() }
            canvas.drawRoundRect(qrBounds, 24f, 24f, fallbackBg)
            canvas.drawRoundRect(qrBounds, 24f, 24f, bezelRimPaint)
            val fallbackText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = groteskMed
                textSize = 22f
                textAlign = Paint.Align.CENTER
                color = 0xFF141418.toInt()
            }
            canvas.drawText("LINK", qrBounds.centerX(), qrBounds.centerY() - 6f, fallbackText)
            canvas.drawText("ONLY", qrBounds.centerX(), qrBounds.centerY() + 24f, fallbackText)
        }

        return bmp
    }

    fun exportToShareCacheUri(context: Context, bmp: Bitmap): Uri? = try {
        val dir = File(context.cacheDir, "posters").apply { mkdirs() }
        val file = File(dir, "not-a-thing-setup.png")
        val tmp = File(dir, "not-a-thing-setup.png.tmp")
        val ok = FileOutputStream(tmp).use { out ->
            val compressed = bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
            compressed
        }
        if (!ok || !tmp.renameTo(file)) {
            tmp.delete()
            null
        } else {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    } catch (_: Throwable) {
        null
    }

    fun savePosterToPictures(context: Context, bmp: Bitmap): Uri? {
        val resolver = context.contentResolver
        var inserted: Uri? = null
        return try {
            val name = "NotAThing_Setup_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NotAThing")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            inserted = uri
            val wrote = resolver.openOutputStream(uri)?.use { out ->
                val ok = bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
                ok
            } == true
            if (!wrote) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Throwable) {
            inserted?.let { runCatching { resolver.delete(it, null, null) } }
            null
        }
    }

    fun launchShareIntent(context: Context, uri: Uri, setupCode: String) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Not a Thing setup · ${SetupCodec.toUri(setupCode)}")
            clipData = android.content.ClipData.newUri(context.contentResolver, "Not a Thing setup", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            val chooser = Intent.createChooser(share, context.getString(R.string.nt_share_title)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Throwable) {
            android.widget.Toast.makeText(context, R.string.nt_cannot_open, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun appVersionName(context: Context): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        info.versionName?.takeIf { it.isNotBlank() } ?: com.nothinglauncher.BuildConfig.VERSION_NAME
    } catch (_: Exception) {
        com.nothinglauncher.BuildConfig.VERSION_NAME
    }
}
