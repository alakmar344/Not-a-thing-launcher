/*
 * Derivative override of third_party/aosp/systemui/iconloaderlib/src/com/android/launcher3/icons/BitmapRenderer.java.
 * Falls back to createSoftwareBitmap() whenever Bitmap.createBitmap(Picture) returns null or throws
 * (e.g., devices/emulators where Gralloc4/HWUI cannot allocate a HARDWARE bitmap), preventing fatal
 * NPE crashes in DotRenderer.<init> and other icon/shadow renderers.
 */
package com.android.launcher3.icons;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.Bitmap.Config;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Build.VERSION_CODES;

/**
 * Interface representing a bitmap draw operation.
 */
public interface BitmapRenderer {

    boolean USE_HARDWARE_BITMAP = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;

    static Bitmap createSoftwareBitmap(int width, int height, BitmapRenderer renderer) {
        GraphicsUtils.noteNewBitmapCreated();
        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        renderer.draw(new Canvas(result));
        return result;
    }

    @TargetApi(Build.VERSION_CODES.P)
    static Bitmap createHardwareBitmap(int width, int height, BitmapRenderer renderer) {
        if (!USE_HARDWARE_BITMAP) {
            return createSoftwareBitmap(width, height, renderer);
        }

        GraphicsUtils.noteNewBitmapCreated();
        try {
            Picture picture = new Picture();
            renderer.draw(picture.beginRecording(width, height));
            picture.endRecording();
            Bitmap hardware = Bitmap.createBitmap(picture);
            if (hardware != null) {
                return hardware;
            }
        } catch (RuntimeException ignored) {
            // Fall through to software bitmap allocation below.
        }
        return createSoftwareBitmap(width, height, renderer);
    }

    /**
     * Returns a bitmap from subset of the source bitmap. The new bitmap may be the
     * same object as source, or a copy may have been made.
     */
    static Bitmap createBitmap(Bitmap source, int x, int y, int width, int height) {
        if (Build.VERSION.SDK_INT >= VERSION_CODES.O && source.getConfig() == Config.HARDWARE) {
            return createHardwareBitmap(width, height, c -> c.drawBitmap(source,
                    new Rect(x, y, x + width, y + height), new RectF(0, 0, width, height), null));
        } else {
            GraphicsUtils.noteNewBitmapCreated();
            return Bitmap.createBitmap(source, x, y, width, height);
        }
    }

    void draw(Canvas out);
}
