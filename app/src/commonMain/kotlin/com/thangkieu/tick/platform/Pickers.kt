package com.thangkieu.tick.platform

import androidx.compose.runtime.Composable
import com.thangkieu.tick.data.DriveAuth
import com.thangkieu.tick.data.DriveConsent

/*
 * The screens the device itself shows. Each one gives back what to call to open it, and calls you when you have
 * answered. What you picked comes back as an address in text, or null when you closed the screen.
 */

@Composable
expect fun rememberCoverPicker(onPicked: (List<String>) -> Unit): () -> Unit

/** Takes the name to suggest for the file. */
@Composable
expect fun rememberSavePicker(onPicked: (String?) -> Unit): (String) -> Unit

@Composable
expect fun rememberOpenPicker(onPicked: (String?) -> Unit): () -> Unit

@Composable
expect fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit

/** Google's screen where you let Purrdo use your Drive. */
@Composable
expect fun rememberDriveConsent(onAnswer: (DriveAuth) -> Unit): (DriveConsent) -> Unit

/** Asks to use the microphone. */
@Composable
expect fun rememberMicAsk(onAnswer: (Boolean) -> Unit): () -> Unit

expect fun mayUseMic(context: AppContext): Boolean
