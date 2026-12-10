package xyz.fayzan.tea4tea.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import xyz.fayzan.tea4tea.GoogleAuth
import xyz.fayzan.tea4tea.Api
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.Intent
import android.app.Activity
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.Db
import xyz.fayzan.tea4tea.R

/** Sign in / create account: Google (native account sheet) or email + password. Same accounts as the website. */
@Composable
fun AuthScreen(onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val activity = context as Activity
    val runner = rememberRunner()
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    val c = MaterialTheme.colorScheme
    var signUp by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var info by rememberSaveable { mutableStateOf<String?>(null) }
    var googleBusy by remember { mutableStateOf(false) }
    // Play consent sheet result, awaited inside the Google flow.
    var consent by remember { mutableStateOf<CompletableDeferred<Intent?>?>(null) }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { consent?.complete(it.data) }

    fun submit() {
        info = null
        runner.run(after = { if (Auth.user != null) onSignedIn() }) {
            when {
                email.isBlank() || password.isBlank() -> error("Enter your email and password.")
                signUp && name.isBlank() -> error("Tell us your name.")
                signUp && password.length < 8 -> error("Use at least 8 characters for your password.")
                signUp -> if (!Auth.signUp(name, email, password)) info = "Check your email to confirm your account, then sign in."
                else -> Auth.signIn(email, password)
            }
        }
    }

    // One step like the website: pick an account, optionally allow Play Console access, signed in.
    fun google() = scope.launch {
        googleBusy = true
        try {
            val g = GoogleAuth.idToken(activity)
            // Before the session is saved (saving swaps this screen away). Skippable: no code → not connected.
            val code = runCatching {
                val r = GoogleAuth.authorizePlay(activity, g.email)
                if (r.hasResolution()) {
                    val wait = CompletableDeferred<Intent?>().also { consent = it }
                    consentLauncher.launch(IntentSenderRequest.Builder(r.pendingIntent!!).build())
                    GoogleAuth.resultFrom(activity, wait.await()).serverAuthCode
                } else r.serverAuthCode
            }.getOrNull()
            withContext(Dispatchers.IO) {
                Auth.signInWithIdToken(g.token, g.nonce)
                code?.let { runCatching { Api.connectPlayCode(it) } }
            }
            onSignedIn()
        } catch (_: GetCredentialCancellationException) {
        } catch (_: GetCredentialException) {
            context.open(Auth.googleUrl()) // no Google account / sheet unavailable: browser sign-in instead
        } catch (e: Exception) {
            snack.showSnackbar(e.message ?: "Google sign-in failed.")
        } finally {
            googleBusy = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(150.dp, 96.dp).background(Brush.radialGradient(listOf(c.primary.copy(alpha = .28f), Color.Transparent)), CircleShape))
                Image(painterResource(R.drawable.logo), null, Modifier.height(60.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text("Swap tests.", style = MaterialTheme.typography.headlineLarge)
            Text("Ship sooner.", style = MaterialTheme.typography.headlineLarge, color = c.primary, fontStyle = FontStyle.Italic)
            Spacer(Modifier.height(20.dp))

            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to "Sign in", true to "Create account").forEachIndexed { i, (mode, label) ->
                        SegmentedButton(signUp == mode, { signUp = mode; info = null }, SegmentedButtonDefaults.itemShape(i, 2), icon = {}) { Text(label) }
                    }
                }
                Surface(
                    onClick = { if (!googleBusy) google() }, Modifier.fillMaxWidth().height(50.dp),
                    shape = CircleShape, color = c.surfaceContainerHigh,
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Image(GoogleG, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(if (googleBusy) "Connecting…" else "Continue with Google", style = MaterialTheme.typography.titleSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f), color = c.outlineVariant)
                    Text("  or with email  ", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.weight(1f), color = c.outlineVariant)
                }
                AnimatedVisibility(signUp) {
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
                        shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                }
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
                OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(),
                    label = { Text(if (signUp) "Password (8+ characters)" else "Password") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }))
                info?.let { Surface(color = c.primaryContainer, shape = RoundedCornerShape(16.dp)) {
                    Text(it, Modifier.padding(14.dp), color = c.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                } }
                Button(onClick = ::submit, enabled = !runner.busy, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text(if (runner.busy) "Please wait…" else if (signUp) "Create account" else "Sign in")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("By continuing you agree to the", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    TextButton(onClick = { context.open(Api.webPage("/terms")) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text("Terms", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("&", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    TextButton(onClick = { context.open(Api.webPage("/privacy")) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text("Privacy", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Google's four-colour "G" (same paths as the website's button). */
private val GoogleG: ImageVector = ImageVector.Builder("google", 20.dp, 20.dp, 48f, 48f).apply {
    listOf(
        0xFFEA4335 to "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z",
        0xFF4285F4 to "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z",
        0xFFFBBC05 to "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z",
        0xFF34A853 to "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z",
    ).forEach { (color, d) -> addPath(addPathNodes(d), fill = SolidColor(Color(color))) }
}.build()

/** First run: what brings you here? Sets profiles.onboarded_at like the web's /welcome. */
@Composable
fun WelcomeScreen(credits: Int, onDone: (host: Boolean) -> Unit) {
    val runner = rememberRunner()
    val first = Auth.user?.name?.split(' ', '@')?.firstOrNull().orEmpty()
    val tea = rememberLoad("tea4tea-table") { Db.tea4teaTable() }.data
    val c = MaterialTheme.colorScheme
    // Join tea4tea's own table; its page walks through group, opt-in and install. "Already joined" is fine too.
    val startTest = { id: String ->
        runner.run(after = { Nav.tab(Route.Home); Nav.go(Route.Table(id)) }) { Db.finishOnboarding(); runCatching { Db.join(id) } }
    }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text("WELCOME, ${first.uppercase()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text("What brings you to the table?", style = MaterialTheme.typography.headlineLarge)
        Text(if (credits > 0) "You start with $credits credits. Pick one to begin, you can always do both."
            else "Test apps to earn credits: +1 for each test that reaches day 14. Then spend them on testers for yours.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        tea?.let { (id, app) ->
            Surface(onClick = { startTest(id) }, enabled = !runner.busy, shape = RoundedCornerShape(28.dp), color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app.name, app.pkg, app.icon, 52.dp, ring = c.primaryContainer)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Start by testing tea4tea", style = MaterialTheme.typography.titleLarge)
                        Text("Opt in, keep it 14 days · +1 credit", style = MaterialTheme.typography.bodySmall, color = c.onPrimaryContainer.copy(alpha = .8f))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { startTest(id) }, enabled = !runner.busy) { Text("Join") }
                }
            }
        }
        Choice(Icons.Filled.Add, "Get testers for my app", "Connect Google Play, add your apps and open a table. 1 credit per seat.", true, !runner.busy) {
            runner.run(after = { onDone(true) }) { Db.finishOnboarding() }
        }
        Choice(Icons.AutoMirrored.Filled.List, "Test apps & earn credits", "Join a table and keep the app installed for 14 days. +1 credit per verified test.", false, !runner.busy) {
            runner.run(after = { onDone(false) }) { Db.finishOnboarding() }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, title: String, text: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Card(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = c.surfaceContainerLow)) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(color = if (primary) c.primaryContainer else c.secondaryContainer, shape = RoundedCornerShape(18.dp)) {
                Icon(icon, null, Modifier.padding(14.dp).size(26.dp), tint = if (primary) c.onPrimaryContainer else c.onSecondaryContainer)
            }
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
    }
}
