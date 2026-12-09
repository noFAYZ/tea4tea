package app.tea4tea.android.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tea4tea.android.Api
import app.tea4tea.android.Auth
import app.tea4tea.android.BuildConfig
import app.tea4tea.android.Db
import app.tea4tea.android.Prefs
import app.tea4tea.android.VERIFY_DAYS
import app.tea4tea.android.shortDate
import org.json.JSONObject

private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

/** Settings, Android-style: grouped rows; text edits open a dialog. */
@Composable
fun SettingsScreen() {
    val user = Auth.user ?: return
    val context = LocalContext.current
    val runner = rememberRunner()
    val profile = rememberLoad("profile") { Db.profile() }.data
    val play = rememberLoad("play") { Api.playStatus() }
    val version = Bus.version
    val verifying = remember(version) { Api.verifying }
    val rows = remember(version) { Api.cachedRows() }
    val checked = remember(version) { Api.lastCheck() }
    val c = MaterialTheme.colorScheme
    // Which dialog is open: name | email | password | server | disconnect | signout
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer)), RoundedCornerShape(28.dp))
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(user.name, user.picture, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(user.name, style = MaterialTheme.typography.headlineSmall, color = c.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(user.email, style = MaterialTheme.typography.bodySmall, color = c.onPrimaryContainer.copy(alpha = .75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        item {
            Group("Profile") {
                SettingRow(Icons.Filled.Person, "Display name", user.name, onClick = { editing = "name" })
            }
        }

        item {
            Group("Appearance") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RowIcon(Glyph.Sun)
                        Spacer(Modifier.width(14.dp))
                        Text("Theme", style = MaterialTheme.typography.titleSmall)
                    }
                    val modes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, (id, label) ->
                            SegmentedButton(Prefs.theme == id, { Prefs.theme = id }, SegmentedButtonDefaults.itemShape(i, modes.size)) { Text(label) }
                        }
                    }
                }
            }
        }

        item {
            Group("Testing") {
                SettingRow(
                    Glyph.Phone, "Verify tests on this phone",
                    if (verifying) "On · checks your table apps about twice a day" else "Off · your installs can’t be verified",
                    onClick = { if (!runner.busy) toggleVerify(runner, context, !verifying) },
                ) {
                    Switch(checked = verifying, enabled = !runner.busy, onCheckedChange = { toggleVerify(runner, context, it) })
                }
                if (verifying) {
                    Divider()
                    SettingRow(
                        Icons.Filled.Refresh, "Check now",
                        if (checked == 0L) "Not checked yet" else "Last checked ${DateUtils.getRelativeTimeSpanString(checked)}",
                        onClick = { runner.run("Checked.") { Api.checkIn(context) } },
                    )
                    rows.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(start = 70.dp, end = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.app, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (r.status == "installed") Pill("Day ${minOf(r.days + 1, VERIFY_DAYS)} of $VERIFY_DAYS", Tone.Progress, Glyph.Phone)
                            else StatusPill(r.status)
                        }
                    }
                }
                Divider()
                SettingRow(
                    Icons.Filled.Email, "Google Play email",
                    profile?.playEmail ?: "Same as sign-in · ${user.email}",
                    onClick = { editing = "email" },
                )
            }
        }

        item {
            Group("Google Play Console") {
                play.error?.let { Box(Modifier.padding(12.dp)) { ErrorNote(it) { Bus.changed() } } }
                val s = play.data
                when {
                    s == null -> if (play.error == null) SettingRow(null, "Checking…", null, leading = { PlayLogoTile() })
                    s.connected -> {
                        SettingRow(null, "Connected", s.email + (s.since?.let { " · since ${shortDate(it)}" } ?: ""), leading = { PlayLogoTile() }) {
                            Box(Modifier.size(10.dp).background(Color(0xFF34A853), RoundedCornerShape(50)))
                        }
                        Divider()
                        SettingRow(Icons.Filled.Add, "Add apps", "Import apps with their icon, category and description", onClick = { Nav.go(Route.Import) })
                        Divider()
                        SettingRow(Glyph.Close, "Disconnect", "Your apps and tables stay", danger = true, onClick = { editing = "disconnect" })
                    }
                    else -> {
                        SettingRow(null, "Not connected", "Signing in with Google connects it, or connect another account on tea4tea.com", leading = { PlayLogoTile() })
                        Box(Modifier.padding(horizontal = 16.dp)) { PlayApisNote() }
                        SettingRow(Glyph.External, "Connect on the web", "Opens tea4tea in your browser", onClick = { context.open(Api.connectUrl()) })
                        Divider()
                        SettingRow(Icons.Filled.Refresh, "I’ve connected", "Refresh the status", onClick = { Bus.changed() })
                    }
                }
            }
        }

        item {
            Group("Account") {
                SettingRow(Glyph.Shield, "Signed in with", if (user.provider == "email") "Email & password" else "Google")
                Divider()
                SettingRow(Icons.Filled.Lock, if (user.provider == "email") "Change password" else "Set a password", "At least 8 characters", onClick = { editing = "password" })
                Divider()
                SettingRow(Glyph.Logout, "Sign out", "This phone stops verifying until you sign in again", danger = true, onClick = { editing = "signout" })
                Divider()
                SettingRow(Glyph.Close, "Delete account", "Erase your account, apps, tables and credits", danger = true, onClick = { editing = "delete" })
            }
        }

        item {
            Group("About") {
                SettingRow(Glyph.Shield, "Privacy policy", null, onClick = { context.open(Api.webPage("/privacy")) })
                Divider()
                SettingRow(Glyph.External, "Terms of service", null, onClick = { context.open(Api.webPage("/terms")) })
            }
        }

        if (BuildConfig.DEV) item {
            Group("Developer") {
                SettingRow(Icons.Filled.Build, "tea4tea server", Api.server, onClick = { editing = "server" })
            }
        }
    }

    when (editing) {
        "name" -> EditDialog("Display name", user.name, "Name", onDismiss = { editing = null }) { v ->
            editing = null
            runner.run("Name saved.") { Db.setName(v.trim().ifEmpty { error("Enter a name.") }) }
        }
        "email" -> EditDialog(
            "Google Play email", profile?.playEmail.orEmpty(), "Email", KeyboardType.Email,
            supporting = "The Google account in your phone’s Play Store. Leave empty to use ${user.email}.",
            onDismiss = { editing = null },
        ) { v ->
            editing = null
            runner.run("Google Play email saved.") {
                val e = v.trim()
                if (e.isNotEmpty() && !EMAIL.matches(e)) error("Enter a valid email.")
                Db.setPlayEmail(e.ifEmpty { null })
            }
        }
        "password" -> EditDialog("New password", "", "Password", KeyboardType.Password, "At least 8 characters", password = true, onDismiss = { editing = null }) { v ->
            editing = null
            runner.run("Password updated.") {
                if (v.length < 8) error("Use at least 8 characters.")
                Auth.updateUser(JSONObject().put("password", v))
            }
        }
        "server" -> EditDialog(
            "tea4tea server", Api.server, "URL", KeyboardType.Uri,
            "Your PC’s LAN address, e.g. http://192.168.1.5:3000 (10.0.2.2 on the Android Studio emulator).",
            onDismiss = { editing = null },
        ) { v ->
            editing = null
            runner.run("Server saved.") { Api.server = v }
        }
        "disconnect" -> Confirm("Disconnect Google Play?", "Your imported apps and tables stay. You’ll need to connect again to add more apps.", "Disconnect",
            onDismiss = { editing = null }) { editing = null; runner.run("Disconnected.") { Api.disconnectPlay() } }
        "delete" -> Confirm(
            "Delete your account?",
            "Your profile, apps, hosted tables, tests and credits are erased, testers at your tables lose their progress, and Google Play access is revoked. This can’t be undone.",
            "Delete account", onDismiss = { editing = null },
        ) {
            editing = null
            runner.run("Account deleted.", after = { clearLoadCache(); Nav.tab(Route.Home) }) {
                Api.deleteAccount()
                runCatching { Api.disable(context) } // the server already dropped this phone
                Auth.signOut()
            }
        }
        "signout" -> Confirm("Sign out?", "This phone stops verifying your tests until you sign in again.", "Sign out",
            onDismiss = { editing = null }) {
            editing = null
            runner.run(after = { clearLoadCache(); Nav.tab(Route.Home) }) { Api.disable(context, keepWanted = true); Auth.signOut() }
        }
    }
}

private fun toggleVerify(runner: Runner, context: android.content.Context, on: Boolean) =
    if (on) runner.run("This phone now verifies your tests.") { Api.enable(context) }
    else runner.run("Verification is off on this phone.") { Api.disable(context) }

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))

@Composable
private fun RowIcon(icon: ImageVector, danger: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(40.dp).background(if (danger) c.errorContainer else c.secondaryContainer, RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), tint = if (danger) c.onErrorContainer else c.onSecondaryContainer) }
}

@Composable
private fun PlayLogoTile() = Box(
    Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(13.dp)),
    contentAlignment = Alignment.Center,
) { PlatformLogo(Platform.Android, 22.dp) }

/** One settings row: icon tile, title + value, optional trailing control; tappable when [onClick] is set. */
@Composable
private fun SettingRow(
    icon: ImageVector?, title: String, subtitle: String?, danger: Boolean = false,
    leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke() ?: icon?.let { RowIcon(it, danger) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (danger) c.error else c.onSurface)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        when {
            trailing != null -> { Spacer(Modifier.width(8.dp)); trailing() }
            onClick != null && !danger -> Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun EditDialog(
    title: String, initial: String, label: String, keyboard: KeyboardType = KeyboardType.Text, supporting: String? = null,
    password: Boolean = false, onDismiss: () -> Unit, onSave: (String) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value, { value = it }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(16.dp),
                supportingText = supporting?.let { { Text(it) } }, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            )
        },
        confirmButton = { TextButton(onClick = { onSave(value) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Confirm(title: String, body: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(body) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(action, color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)
