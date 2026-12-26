package com.thangkieu.tick.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.thangkieu.tick.data.BackupPack
import com.thangkieu.tick.data.DriveAccess
import com.thangkieu.tick.data.DriveAuth
import com.thangkieu.tick.data.DriveConsent
import com.thangkieu.tick.data.Photos

@Composable
actual fun rememberCoverPicker(onPicked: (List<String>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Photos.MAX)) { uris -> onPicked(uris.map { it.toString() }) }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
}

@Composable
actual fun rememberSavePicker(onPicked: (String?) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupPack.TYPE)) { onPicked(it?.toString()) }
    return { launcher.launch(it) }
}

@Composable
actual fun rememberOpenPicker(onPicked: (String?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { onPicked(it?.toString()) }
    return { launcher.launch(arrayOf(BackupPack.TYPE, "application/json", "application/octet-stream", "text/plain", "*/*")) }
}

@Composable
actual fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { onPicked(it?.toString()) }
    return { launcher.launch(null) }
}

@Composable
actual fun rememberDriveConsent(onAnswer: (DriveAuth) -> Unit): (DriveConsent) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { onAnswer(DriveAccess.afterConsent(context, it.data)) }
    return { launcher.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
}

@Composable
actual fun rememberMicAsk(onAnswer: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer(it) }
    return { launcher.launch(Manifest.permission.RECORD_AUDIO) }
}

actual fun mayUseMic(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
