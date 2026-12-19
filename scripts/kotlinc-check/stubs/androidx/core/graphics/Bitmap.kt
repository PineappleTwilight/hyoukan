package androidx.core.graphics

import android.graphics.Bitmap
import android.graphics.ColorSpace

/**
 * Offline stub for check.sh: the AndroidX bitmap factory the extension image decoder uses.
 * Mirrors androidx.core.graphics.createBitmap, which is an extension over Bitmap.createBitmap.
 */
fun createBitmap(
    width: Int,
    height: Int,
    config: Bitmap.Config = Bitmap.Config.ARGB_8888,
    hasAlpha: Boolean = true,
    colorSpace: ColorSpace? = null,
): Bitmap = Bitmap.createBitmap(width, height, config)
