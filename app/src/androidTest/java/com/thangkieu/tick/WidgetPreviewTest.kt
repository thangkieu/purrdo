package com.thangkieu.tick

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs on the emulator: the widget picker previews must inflate as RemoteViews (only widget-safe
 * views) in light and dark. Each one is also saved as a picture so the CI log can show it.
 */
@RunWith(AndroidJUnit4::class)
class WidgetPreviewTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext

    private fun render(layout: Int, wDp: Int, hDp: Int, night: Boolean, name: String) {
        val cfg = Configuration(app.resources.configuration)
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        val ctx: Context = app.createConfigurationContext(cfg)
        val d = ctx.resources.displayMetrics.density
        val w = (wDp * d).toInt()
        val h = (hDp * d).toInt()
        val parent = FrameLayout(ctx)
        val v = RemoteViews(app.packageName, layout).apply(ctx, parent)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).also { it.drawColor(if (night) 0xFF303030.toInt() else 0xFFDDDDDD.toInt()) }.let { v.draw(it) }
        val dir = File(app.filesDir, "previews").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(v.width == w && v.height == h)
    }

    @Test
    fun smallPreviewInflatesInLightAndDark() {
        render(R.layout.widget_small_preview, 170, 170, false, "small_light")
        render(R.layout.widget_small_preview, 170, 170, true, "small_dark")
    }

    @Test
    fun widePreviewInflatesInLightAndDark() {
        render(R.layout.widget_wide_preview, 350, 190, false, "wide_light")
        render(R.layout.widget_wide_preview, 350, 190, true, "wide_dark")
    }
}
