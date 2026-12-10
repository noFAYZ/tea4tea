package xyz.fayzan.tea4tea.ui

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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import xyz.fayzan.tea4tea.Api
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.BuildConfig
import xyz.fayzan.tea4tea.Db
import xyz.fayzan.tea4tea.Prefs
import xyz.fayzan.tea4tea.VERIFY_DAYS
import xyz.fayzan.tea4tea.shortDate
import org.json.JSONObject
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.runtime.LaunchedEffect

private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

/** Settings, Android-style: who you are on top, then this phone, Google Play, look, account, and the risky bits last. */
@Composable
fun SettingsScreen() {
    val user = Auth.user ?: return
    val context = LocalContext.current
    val runner = rememberRunner()
    val profile = rememberLoad("profile") { Db.profile() }.data
    val play = rememberLoad("play") { Api.playStatus() }
    val playConnect = rememberPlayConnect()
    val version = Bus.version
    val verifying = remember(version) { Api.verifying }
    val rows = remember(version) { Api.cachedRows() }
    val checked = remember(version) { Api.lastCheck() }
    val c = MaterialTheme.colorScheme
    val idle = !runner.busy
    // Which dialog is open: name | email | password | server | disconnect | signout | delete
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item(key = "me") {
            Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainerLow, onClick = { editing = "name" }, enabled = idle) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(user.name, user.picture, 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(user.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Glyph.Edit, "Edit name", Modifier.size(20.dp), tint = c.onSurfaceVariant)
                }
            }
        }

        item(key = "stats") { StatsCard() }

        item(key = "phone") {
            Group("Verification") {
                SettingRow(
                    Glyph.Phone, "Verify my tests", if (verifying) "On" else "Off",
                    enabled = idle, onClick = { toggleVerify(runner, context, !verifying) },
                ) { Switch(checked = verifying, enabled = idle, onCheckedChange = { toggleVerify(runner, context, it) }) }
                if (verifying) {
                    Divider()
                    SettingRow(Glyph.Clock, "Last check", if (checked == 0L) "Never" else DateUtils.getRelativeTimeSpanString(checked).toString()) {
                        TextButton(onClick = { runner.run("Checked.") { Api.checkIn(context) } }, enabled = idle) { Text(if (runner.busy) "Checking…" else "Check now") }
                    }
                    if (rows.isNotEmpty()) Column(
                        Modifier.fillMaxWidth().padding(start = 70.dp, end = 16.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rows.forEach { r ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.app, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (r.status == "installed") Pill("Day ${minOf(r.days + 1, VERIFY_DAYS)}/$VERIFY_DAYS", Tone.Progress)
                                else StatusPill(r.status)
                            }
                        }
                    }
                }
                Divider()
                SettingRow(Icons.Filled.Email, "Play Store email", profile?.playEmail ?: user.email, enabled = idle, onClick = { editing = "email" })
            }
        }

        item(key = "play") {
            Group("Google Play Console") {
                play.error?.let { Box(Modifier.padding(12.dp)) { ErrorNote(it) { Bus.changed() } } }
                val s = play.data
                when {
                    s == null -> if (play.error == null) SettingRow(null, "Checking…", null, leading = { PlayLogoTile() })
                    s.connected -> {
                        SettingRow(null, s.email ?: "Connected", if (s.email != null) "Connected" else null, leading = { PlayLogoTile() }) {
                            Box(Modifier.size(10.dp).background(Color(0xFF34A853), RoundedCornerShape(50)))
                        }
                        Divider()
                        SettingRow(Icons.Filled.Add, "Add apps", null, enabled = idle, onClick = { Nav.go(Route.Import) })
                        Divider()
                        SettingRow(Glyph.Close, "Disconnect", null, danger = true, enabled = idle, onClick = { editing = "disconnect" })
                    }
                    else -> {
                        SettingRow(null, "Not connected", null, leading = { PlayLogoTile() }) {
                            FilledTonalButton(onClick = playConnect.start, enabled = !playConnect.busy) { Text(if (playConnect.busy) "Connecting…" else "Connect") }
                        }
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { PlayApisNote() }
                    }
                }
            }
        }

        item(key = "look") {
            Group("Theme") {
                val modes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(12.dp)) {
                    modes.forEachIndexed { i, (id, label) ->
                        SegmentedButton(Prefs.theme == id, { Prefs.theme = id }, SegmentedButtonDefaults.itemShape(i, modes.size)) { Text(label) }
                    }
                }
            }
        }

        item(key = "account") {
            Group("Account") {
                SettingRow(Icons.Filled.Lock, if (user.provider == "email") "Change password" else "Set a password", null, enabled = idle, onClick = { editing = "password" })
                Divider()
                SettingRow(Glyph.Shield, "Privacy policy", null, onClick = { context.open(Api.webPage("/privacy")) })
                Divider()
                SettingRow(Glyph.External, "Terms of service", null, onClick = { context.open(Api.webPage("/terms")) })
                if (BuildConfig.DEV) {
                    Divider()
                    SettingRow(Icons.Filled.Build, "tea4tea server", Api.server, enabled = idle, onClick = { editing = "server" })
                }
                Divider()
                SettingRow(Glyph.Logout, "Sign out", null, danger = true, enabled = idle, onClick = { editing = "signout" })
                Divider()
                SettingRow(Glyph.Trash, "Delete account", null, danger = true, enabled = idle, onClick = { editing = "delete" })
            }
        }

        item(key = "version") {
            Text(
                "tea4tea ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
    }

    when (editing) {
        "name" -> EditDialog("Display name", user.name, "Name", onDismiss = { editing = null },
            check = { if (it.isBlank()) "Enter a name." else if (it.trim().length > 60) "Keep it under 60 characters." else null },
        ) { v ->
            editing = null
            runner.run("Name saved.") { Db.setName(v.trim()) }
        }
        "email" -> EditDialog(
            "Play Store email", profile?.playEmail.orEmpty(), "Email", KeyboardType.Email,
            supporting = "The Google account in your phone’s Play Store. Leave empty to use ${user.email}.",
            check = { if (it.isNotBlank() && !EMAIL.matches(it.trim())) "Enter a valid email." else null },
            allowEmpty = true, onDismiss = { editing = null },
        ) { v ->
            editing = null
            runner.run("Play Store email saved.") { Db.setPlayEmail(v.trim().ifEmpty { null }) }
        }
        "password" -> EditDialog("New password", "", "Password", KeyboardType.Password, "At least 8 characters", password = true,
            check = { if (it.length < 8) "Use at least 8 characters." else null }, onDismiss = { editing = null },
        ) { v ->
            editing = null
            runner.run("Password updated.") { Auth.updateUser(JSONObject().put("password", v)) }
        }
        "server" -> EditDialog(
            "tea4tea server", Api.server, "URL", KeyboardType.Uri,
            "Your PC’s LAN address, e.g. http://192.168.1.5:3000 (10.0.2.2 on the Android Studio emulator).",
            check = { if (!it.trim().startsWith("http")) "Start with http:// or https://" else null }, onDismiss = { editing = null },
        ) { v ->
            editing = null
            runner.run("Server saved.") { Api.server = v.trim() }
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
private fun Group(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        title?.let { Text(it, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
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

/** One settings row: icon tile, title + value, optional trailing control; tappable when [onClick] is set and [enabled]. */
@Composable
private fun SettingRow(
    icon: ImageVector?, title: String, subtitle: String?, danger: Boolean = false, enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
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

/** Text edit in a dialog. [check] returns an error to show under the field; Save stays off until the value is valid and changed,
 *  so a typo never closes the dialog and loses what you typed. Enter saves. */
@Composable
private fun EditDialog(
    title: String, initial: String, label: String, keyboard: KeyboardType = KeyboardType.Text, supporting: String? = null,
    password: Boolean = false, allowEmpty: Boolean = false, check: (String) -> String? = { null }, onDismiss: () -> Unit, onSave: (String) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    var shown by rememberSaveable { mutableStateOf(false) }
    val error = if (value == initial && !allowEmpty) null else check(value)
    val ok = error == null && value != initial && (allowEmpty || value.isNotBlank())
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value, { value = it }, Modifier.fillMaxWidth().focusRequester(focus), label = { Text(label) }, singleLine = true,
                shape = RoundedCornerShape(16.dp), isError = error != null,
                supportingText = (error ?: supporting)?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (ok) onSave(value) }),
                visualTransformation = if (password && !shown) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = if (password) ({ TextButton(onClick = { shown = !shown }) { Text(if (shown) "Hide" else "Show") } }) else null,
            )
        },
        confirmButton = { TextButton(onClick = { onSave(value) }, enabled = ok) { Text("Save") } },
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

// ── Your stats: four tiles + credits per week ──
@Composable
private fun StatsCard() {
    val load = rememberLoad("stats") { Db.stats() }
    val s = load.data
    val c = MaterialTheme.colorScheme
    Group("Your stats") {
        when {
            s == null && load.error != null -> Box(Modifier.padding(12.dp)) { ErrorNote(load.error.orEmpty()) { Bus.changed() } }
            s == null -> Skeleton(220.dp, Modifier.fillMaxWidth().padding(12.dp))
            else -> Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("${s.credits}", "balance", Modifier.weight(1f), Color(0xFFD9F46A), Color(0xFF243000))
                    StatTile("${s.earned}", "earned", Modifier.weight(1f))
                    StatTile("${s.spent}", "spent", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("${s.testsVerified}", "tests done", Modifier.weight(1f))
                    StatTile("${s.testsActive}", "testing now", Modifier.weight(1f))
                    StatTile("${s.filled}/${s.seats}", "seats filled", Modifier.weight(1f))
                }
                WeeksChart(s.weeks)
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier, bg: Color = MaterialTheme.colorScheme.surfaceContainer, fg: Color = MaterialTheme.colorScheme.onSurface) {
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = bg, contentColor = fg) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = .72f), maxLines = 1)
        }
    }
}

/** Credits in (up, blue) and out (down, orange) per week. Colours checked for colour-blind contrast, light and dark steps
 *  (same pair as the web, app/globals.css .credit-chart). Tap a week to read its numbers. */
@Composable
private fun WeeksChart(weeks: List<Triple<String, Int, Int>>) {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < .5f
    val inC = if (dark) Color(0xFF338CED) else Color(0xFF257DE0)
    val outC = if (dark) Color(0xFFD9782F) else Color(0xFFC2681F)
    val max = maxOf(1, weeks.maxOfOrNull { maxOf(it.second, it.third) } ?: 0)
    var picked by remember(weeks) { mutableStateOf(weeks.lastIndex) }
    val label = { iso: String -> runCatching { java.time.LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.ENGLISH)) }.getOrDefault(iso) }
    Surface(shape = RoundedCornerShape(18.dp), color = c.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Credits per week", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Box(Modifier.size(10.dp).background(inC, RoundedCornerShape(3.dp))); Text(" In  ", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Box(Modifier.size(10.dp).background(outC, RoundedCornerShape(3.dp))); Text(" Out", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
            if (weeks.all { it.second == 0 && it.third == 0 }) {
                Text("No credit activity in the last 8 weeks.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                return@Column
            }
            val hl = c.onSurface.copy(alpha = .06f)
            val base = c.outlineVariant
            androidx.compose.foundation.Canvas(
                Modifier.fillMaxWidth().height(120.dp).pointerInput(weeks) {
                    detectTapGestures { o -> picked = (o.x / (size.width / weeks.size)).toInt().coerceIn(0, weeks.lastIndex) }
                },
            ) {
                val slot = size.width / weeks.size
                val bw = minOf(22.dp.toPx(), slot * .55f)
                val mid = size.height / 2
                val half = mid - 2.dp.toPx()
                val r = CornerRadius(4.dp.toPx())
                weeks.forEachIndexed { i, (_, inN, outN) ->
                    val x = i * slot + (slot - bw) / 2
                    if (i == picked) drawRoundRect(hl, Offset(i * slot, 0f), Size(slot, size.height), CornerRadius(8.dp.toPx()))
                    val up = inN / max.toFloat() * half
                    val dn = outN / max.toFloat() * half
                    // data ends rounded, baseline end square: draw rounded then square off the baseline side
                    if (up > 0) { drawRoundRect(inC, Offset(x, mid - 1.dp.toPx() - up), Size(bw, up), r); drawRect(inC, Offset(x, mid - 1.dp.toPx() - minOf(up, r.y)), Size(bw, minOf(up, r.y))) }
                    if (dn > 0) { drawRoundRect(outC, Offset(x, mid + 1.dp.toPx()), Size(bw, dn), r); drawRect(outC, Offset(x, mid + 1.dp.toPx()), Size(bw, minOf(dn, r.y))) }
                }
                drawLine(base, Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
            }
            weeks.getOrNull(picked)?.let { (w, inN, outN) ->
                Text(
                    "${if (picked == weeks.lastIndex) "This week" else "Week of ${label(w)}"} · +$inN in · −$outN out",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                )
            }
        }
    }
}
