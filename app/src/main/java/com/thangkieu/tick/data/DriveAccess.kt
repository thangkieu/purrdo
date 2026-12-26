package com.thangkieu.tick.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual typealias DriveConsent = PendingIntent

actual object DriveAccess {
    actual suspend fun authorize(context: Context, pick: Boolean): DriveAuth = try {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DriveBackup.SCOPE)))
        val email = SettingsStore(context).current().driveEmail
        if (pick) request.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        else if (email != null) request.setAccount(Account(email, "com.google"))
        val r: AuthorizationResult = Identity.getAuthorizationClient(context).authorize(request.build()).await()
        val pending = r.pendingIntent
        val token = r.accessToken
        when {
            r.hasResolution() && pending != null -> DriveAuth.NeedsYou(pending)
            token != null -> DriveAuth.Token(token)
            else -> DriveAuth.Failed("Google didn't give Purrdo access to Drive. Try again.")
        }
    } catch (e: ApiException) {
        DriveAuth.Failed(explain(e))
    } catch (e: Exception) {
        DriveAuth.Failed("Purrdo couldn't reach Google. Check your connection and try again.")
    }

    /** Reads the answer from Google's permission screen. */
    fun afterConsent(context: Context, data: Intent?): DriveAuth {
        if (data == null) return DriveAuth.Failed("Google Drive isn't connected.")
        return try {
            val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
            if (token != null) DriveAuth.Token(token) else DriveAuth.Failed("Google didn't give Purrdo access to Drive. Try again.")
        } catch (e: ApiException) {
            DriveAuth.Failed(explain(e))
        }
    }

    private fun explain(e: ApiException): String = when (e.statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR -> "Google Drive isn't set up for Purrdo yet (Google's code 10)."
        CommonStatusCodes.CANCELED, 12501 -> "Google Drive isn't connected."
        CommonStatusCodes.NETWORK_ERROR -> "Purrdo couldn't reach Google. Check your connection and try again."
        else -> "Purrdo couldn't connect to Google Drive (Google's code ${e.statusCode})."
    }

    actual suspend fun forget(context: Context, token: String) {
        runCatching { Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    /** Nothing to do: Android keeps the tokens, and Google's permission stays for your other devices. */
    actual suspend fun disconnect(context: Context) {}

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }
}
