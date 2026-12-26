package com.thangkieu.tick.platform

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.widgets.WidgetUpdater
import java.io.File

actual typealias AppContext = Context

actual val LocalAppContext: ProvidableCompositionLocal<Context> get() = LocalContext

actual val Context.whole: Context get() = applicationContext

actual val Context.filesFolder: File get() = filesDir
actual val Context.cacheFolder: File get() = cacheDir
actual val Context.localFolder: File get() = noBackupFilesDir

actual fun Context.deviceLabel(): String =
    Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME)?.trim()?.ifBlank { null } ?: Build.MODEL

actual object Device {
    actual val name = "phone"
    actual val isPhone = true
    actual val canTalk = true
    actual val canPlayVideo = true
    actual val canShake = true
    actual val hasWallpaperColours: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

actual fun Context.uses24Hours(): Boolean = DateFormat.is24HourFormat(this)

actual suspend fun refreshWidgets(context: Context) = WidgetUpdater.refresh(context)

actual fun toastNow(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

@Composable
actual fun screenSize(): DpSize = LocalConfiguration.current.let { DpSize(it.screenWidthDp.dp, it.screenHeightDp.dp) }

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

@OptIn(ExperimentalLayoutApi::class)
@Composable
actual fun keyboardShown(): Boolean = WindowInsets.isImeVisible

/** True when the phone's "Remove animations" (animator duration scale 0) is on. */
@Composable
actual fun animationsRemoved(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
