package com.forestry.counter.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

internal fun captureCubage(compose: ComposeContentTestRule, name: String) {
    val device = InstrumentationRegistry.getInstrumentation()
    val context = device.targetContext
    compose.waitForIdle()
    // Laisser le rendu du canevas et le retour tactile atteindre le compositeur Android.
    device.waitForIdleSync()
    compose.mainClock.advanceTimeBy(600)
    android.os.SystemClock.sleep(300)
    compose.waitForIdle()
    // À la fermeture du dialogue, Compose peut être prêt une image avant la surface Android.
    // Écarter une trame uniforme sans tenir compte des barres système ni du thème.
    repeat(8) { attempt ->
        if (attempt > 0) android.os.SystemClock.sleep(200)
        device.waitForIdleSync()
        val bitmap = device.uiAutomation.takeScreenshot() ?: return@repeat
        try {
            if (!visibleContent(bitmap)) return@repeat
            File(context.cacheDir, "test-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            return
        } finally { bitmap.recycle() }
    }
    error("Capture Android vide après plusieurs essais pour $name")
}

private fun visibleContent(bitmap: Bitmap): Boolean {
    val image = if (bitmap.config == Bitmap.Config.HARDWARE) {
        requireNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false))
    } else bitmap
    try {
        var low = 255
        var high = 0
        for (row in 6..25) for (col in 2..29) {
            val pixel = image.getPixel(image.width * col / 32, image.height * row / 32)
            val brightness = (android.graphics.Color.red(pixel) + 2 * android.graphics.Color.green(pixel) +
                android.graphics.Color.blue(pixel)) / 4
            low = minOf(low, brightness)
            high = maxOf(high, brightness)
            if (high - low > 45) return true
        }
        return false
    } finally { if (image !== bitmap) image.recycle() }
}
