package xyz.fayzan.tea4tea.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.fayzan.tea4tea.Api
import xyz.fayzan.tea4tea.GoogleAuth

/** Connect Play Console right here: pick the Google account that owns the apps, allow access, done. */
class PlayConnect(val busy: Boolean, val start: () -> Unit)

@Composable
fun rememberPlayConnect(): PlayConnect {
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf<CompletableDeferred<Intent?>?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        wait?.complete(if (it.resultCode == Activity.RESULT_OK) it.data else null)
    }
    return PlayConnect(busy) {
        if (!busy) scope.launch {
            busy = true
            try {
                val account = GoogleAuth.idToken(activity).email // the account sheet: choose who owns the apps
                val r = GoogleAuth.authorizePlay(activity, account)
                val code = if (r.hasResolution()) {
                    val w = CompletableDeferred<Intent?>().also { wait = it }
                    consent.launch(IntentSenderRequest.Builder(r.pendingIntent!!).build())
                    w.await()?.let { GoogleAuth.resultFrom(activity, it).serverAuthCode }
                } else r.serverAuthCode
                if (code != null) {
                    withContext(Dispatchers.IO) { Api.connectPlayCode(code) }
                    Bus.changed()
                    snack.showSnackbar("Google Play connected.")
                }
            } catch (_: GetCredentialCancellationException) {
            } catch (_: GetCredentialException) {
                activity.open(Api.connectUrl()) // no Google account on this phone: the website can still do it
            } catch (e: Exception) {
                snack.showSnackbar(e.message ?: "Couldn’t connect Google Play.")
            } finally {
                busy = false
            }
        }
    }
}
