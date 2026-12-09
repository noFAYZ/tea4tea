package app.tea4tea.android

import android.accounts.Account
import android.app.Activity
import android.content.Intent
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Native "Sign in with Google": Android's account sheet → ID token → Supabase (grant_type=id_token).
 * Play Console access is a second, skippable consent that yields a one-time code the server swaps for a refresh token.
 * Both use the website's OAuth client as server client ID; Google also needs an Android OAuth client for this
 * package + signing SHA-1 in the same Cloud project, or the sheet fails (we then fall back to the browser flow).
 */
object GoogleAuth {
    class IdToken(val token: String, val nonce: String, val email: String)

    private val PLAY_SCOPES = listOf(
        "https://www.googleapis.com/auth/playdeveloperreporting",
        "https://www.googleapis.com/auth/androidpublisher",
    )

    suspend fun idToken(activity: Activity): IdToken {
        val raw = UUID.randomUUID().toString()
        val hashed = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).setNonce(hashed).build()
        val cred = CredentialManager.create(activity)
            .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) error("Google didn’t return an account.")
        val g = GoogleIdTokenCredential.createFrom(cred.data)
        return IdToken(g.idToken, raw, g.id)
    }

    /** Ask for Play Console access on [email]'s account. If it needs consent, the result has a resolution to launch. */
    suspend fun authorizePlay(activity: Activity, email: String): AuthorizationResult = suspendCancellableCoroutine { cont ->
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(PLAY_SCOPES.map { Scope(it) })
            .setAccount(Account(email, "com.google"))
            .requestOfflineAccess(BuildConfig.GOOGLE_CLIENT_ID, true) // forces a code that yields a refresh token
            .build()
        Identity.getAuthorizationClient(activity).authorize(request)
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    fun resultFrom(activity: Activity, data: Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
}
