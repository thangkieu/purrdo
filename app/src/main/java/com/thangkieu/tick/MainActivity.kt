package com.thangkieu.tick

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.ui.Launch
import com.thangkieu.tick.ui.MainViewModel
import com.thangkieu.tick.ui.TickRoot

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_NEW_TASK = "com.thangkieu.tick.NEW_TASK"
        const val ACTION_OPEN_TASK = "com.thangkieu.tick.OPEN_TASK"
    }

    private val vm: MainViewModel by viewModels { viewModelFactory { initializer { MainViewModel(application) } } }
    private var launch by mutableStateOf<Launch?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) launch = launchFrom(intent)
        setContent {
            val settings by vm.settings.collectAsState()
            val dark = settings?.isDark(isSystemInDarkTheme()) ?: isSystemInDarkTheme()
            // Status bar icons follow the app's own light or dark choice, unless the screen asks for
            // white or dark ones to match your photo at the top.
            var whiteIcons by remember { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(dark, whiteIcons) {
                val nav = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                val status = when (whiteIcons ?: dark) {
                    true -> SystemBarStyle.dark(Color.TRANSPARENT)
                    false -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = status, navigationBarStyle = nav)
            }
            TickRoot(vm = vm, launch = launch, onLaunchHandled = { launch = null }, onStatusIcons = { whiteIcons = it })
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launch = launchFrom(intent)
    }

    private fun launchFrom(intent: Intent?): Launch? = when (intent?.action) {
        ACTION_NEW_TASK -> Launch.NewTask
        ACTION_OPEN_TASK -> intent.getLongExtra(Reminders.EXTRA_TASK_ID, -1L).takeIf { it > 0 }?.let { Launch.OpenTask(it) }
            ?: intent.data?.lastPathSegment?.toLongOrNull()?.let { Launch.OpenTask(it) }
        else -> null
    }
}
