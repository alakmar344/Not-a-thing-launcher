package com.nothinglauncher.feature.space

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import com.nothinglauncher.core.data.CollectorItemEntity
import com.nothinglauncher.core.data.NothingDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Nothing OS 5 **Collector** sticker shelf store (zero cloud AI, zero storage permission —
 * imports via `PickVisualMedia` URI and crops/mattes cleanly offline into `filesDir/collector/`).
 *
 * Security invariant: EVERY file lookup passes through [resolveSafeFile] canonical confinement so
 * corrupted DB rows or malicious paths containing `../` can never escape `filesDir/collector/`.
 */
object CollectorStore {

    private const val DIR_NAME = "collector"
    private const val MAX_DIMENSION_PX = 512
    private val SAFE_NAME_REGEX = Regex("^[a-zA-Z0-9_-]+\\.png$")

    fun collectorDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    /**
     * Strictly resolves [fileName] inside [baseDir] using canonical path confinement.
     * Returns `null` on traversal attempts, separators, or unexpected extensions.
     */
    fun resolveSafeFile(baseDir: File, fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        if (!SAFE_NAME_REGEX.matches(fileName)) return null
        return try {
            val canonicalBase = baseDir.canonicalFile
            val candidate = File(canonicalBase, fileName).canonicalFile
            if (candidate.parentFile == canonicalBase) candidate else null
        } catch (_: Throwable) {
            null
        }
    }

    /** Generates a clean rounded-matte sticker bitmap (offline crop + subtle border, zero cloud AI). */
    fun createStickerMatte(source: Bitmap, outSizePx: Int = 256): Bitmap {
        val size = outSizePx.coerceIn(64, MAX_DIMENSION_PX)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val pad = size * 0.06f
        val rect = RectF(pad, pad, size - pad, size - pad)
        val radius = size * 0.22f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x26000000
        }
        canvas.drawRoundRect(RectF(pad, pad + size * 0.02f, size - pad, size - pad + size * 0.02f), radius, radius, shadowPaint)

        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val save = canvas.save()
        canvas.clipPath(clip)

        val minSide = minOf(source.width, source.height).coerceAtLeast(1)
        val sx = (source.width - minSide) / 2
        val sy = (source.height - minSide) / 2
        val srcRect = android.graphics.Rect(sx, sy, sx + minSide, sy + minSide)
        canvas.drawBitmap(source, srcRect, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restoreToCount(save)

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.015f).coerceAtLeast(2f)
            color = 0x66FFFFFF
        }
        canvas.drawRoundRect(rect, radius, radius, rimPaint)
        return out
    }

    private fun computeInSampleSize(width: Int, height: Int, targetPx: Int): Int {
        var sample = 1
        var maxDim = maxOf(width, height)
        while (maxDim / 2 >= targetPx) {
            sample *= 2
            maxDim /= 2
        }
        return sample.coerceAtLeast(1)
    }

    /** Imports an image selected via `PickVisualMedia` into canonical local storage + Room. */
    suspend fun importFromUri(context: Context, uri: Uri, label: String = "Collectible"): CollectorItemEntity? =
        withContext(Dispatchers.IO) {
            val db = runCatching { NothingDatabase.get(context) }.getOrNull() ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
                }
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBmp = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } catch (_: Throwable) {
                null
            } ?: return@withContext null
            val matte = createStickerMatte(rawBmp, 256)
            if (rawBmp !== matte) rawBmp.recycle()

            val fileName = "col_${UUID.randomUUID().toString().replace("-", "").take(16)}.png"
            val dest = resolveSafeFile(collectorDir(context), fileName) ?: run {
                matte.recycle()
                return@withContext null
            }
            val saved = try {
                FileOutputStream(dest).use { out -> matte.compress(Bitmap.CompressFormat.PNG, 95, out) }
            } catch (_: Throwable) {
                false
            } finally {
                matte.recycle()
            }
            if (!saved) {
                dest.delete()
                return@withContext null
            }
            val draft = CollectorItemEntity(
                fileName = fileName,
                label = label.take(40).ifBlank { "Collectible" },
            )
            val id = db.collectorDao().insert(draft)
            draft.copy(id = id)
        }

    suspend fun listItems(context: Context): List<CollectorItemEntity> = withContext(Dispatchers.IO) {
        runCatching { NothingDatabase.get(context).collectorDao().getAll() }.getOrDefault(emptyList())
    }

    suspend fun renameItem(context: Context, id: Long, label: String) = withContext(Dispatchers.IO) {
        val clean = label.trim().take(40).ifBlank { "Collectible" }
        runCatching { NothingDatabase.get(context).collectorDao().rename(id, clean) }
    }

    suspend fun reorderItems(context: Context, orderedIds: List<Long>) = withContext(Dispatchers.IO) {
        val dao = runCatching { NothingDatabase.get(context).collectorDao() }.getOrNull() ?: return@withContext
        orderedIds.forEachIndexed { idx, id ->
            runCatching { dao.updateOrder(id, idx) }
        }
    }

    suspend fun removeItem(context: Context, item: CollectorItemEntity) = withContext(Dispatchers.IO) {
        resolveSafeFile(collectorDir(context), item.fileName)?.delete()
        runCatching { NothingDatabase.get(context) }.getOrNull()?.collectorDao()?.delete(item.id)
    }

    fun loadBitmap(context: Context, item: CollectorItemEntity): Bitmap? {
        val file = resolveSafeFile(collectorDir(context), item.fileName) ?: return null
        if (!file.exists()) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Throwable) {
            null
        }
    }
}
