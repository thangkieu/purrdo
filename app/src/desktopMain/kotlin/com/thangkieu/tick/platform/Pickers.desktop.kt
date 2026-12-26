package com.thangkieu.tick.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.thangkieu.tick.data.DriveAuth
import com.thangkieu.tick.data.DriveConsent
import com.thangkieu.tick.data.GoogleSignIn
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File
import javax.swing.SwingUtilities

private val PHOTO_ENDINGS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "tif", "tiff")

/** Shows one of the Mac's own file windows, once the click that asked for it is over. */
private fun ask(title: String, mode: Int = FileDialog.LOAD, set: FileDialog.() -> Unit = {}, onAnswer: (List<File>) -> Unit) = SwingUtilities.invokeLater {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
    val dialog = FileDialog(owner, title, mode).apply(set)
    dialog.isVisible = true
    onAnswer(dialog.files.toList())
}

@Composable
actual fun rememberCoverPicker(onPicked: (List<String>) -> Unit): () -> Unit {
    val answer by rememberUpdatedState(onPicked)
    return {
        ask("Choose photos", set = {
            isMultipleMode = true
            setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in PHOTO_ENDINGS }
        }) { files -> answer(files.map { it.path }) }
    }
}

@Composable
actual fun rememberSavePicker(onPicked: (String?) -> Unit): (String) -> Unit {
    val answer by rememberUpdatedState(onPicked)
    return { name -> ask("Save backup", FileDialog.SAVE, { file = name }) { answer(it.firstOrNull()?.path) } }
}

@Composable
actual fun rememberOpenPicker(onPicked: (String?) -> Unit): () -> Unit {
    val answer by rememberUpdatedState(onPicked)
    return { ask("Open backup") { answer(it.firstOrNull()?.path) } }
}

@Composable
actual fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit {
    val answer by rememberUpdatedState(onPicked)
    return {
        SwingUtilities.invokeLater {
            // Read when the window opens, so it only counts for this one.
            System.setProperty("apple.awt.fileDialogForDirectories", "true")
            ask("Choose a folder") { answer(it.firstOrNull()?.path) }
            SwingUtilities.invokeLater { System.clearProperty("apple.awt.fileDialogForDirectories") }
        }
    }
}

@Composable
actual fun rememberDriveConsent(onAnswer: (DriveAuth) -> Unit): (DriveConsent) -> Unit {
    val app = LocalAppContext.current
    val scope = rememberCoroutineScope()
    val answer by rememberUpdatedState(onAnswer)
    return { scope.launch { answer(GoogleSignIn.ask(app)) } }
}

@Composable
actual fun rememberMicAsk(onAnswer: (Boolean) -> Unit): () -> Unit = { onAnswer(false) }

actual fun mayUseMic(context: AppContext): Boolean = false
