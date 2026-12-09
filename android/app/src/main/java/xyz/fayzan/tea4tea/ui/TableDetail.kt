package xyz.fayzan.tea4tea.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import xyz.fayzan.tea4tea.Api
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.Db
import xyz.fayzan.tea4tea.Member
import xyz.fayzan.tea4tea.Table
import xyz.fayzan.tea4tea.TableDetail
import xyz.fayzan.tea4tea.VERIFY_DAYS
import xyz.fayzan.tea4tea.listingUrl
import xyz.fayzan.tea4tea.groupUrl
import xyz.fayzan.tea4tea.shortDate
import xyz.fayzan.tea4tea.testDays
import xyz.fayzan.tea4tea.testingUrl

/** Where a tester is: 0 join · 1 verify on this phone · 2 opt in & install · 3 keep 14 days · 5 done · -1 removed. */
private fun testerStep(t: Table, verifying: Boolean) = when (t.myStatus) {
    null -> 0
    "rejected" -> -1
    "verified" -> 5
    "installed" -> 3
    else -> if (verifying) 2 else 1
}

/** The one thing to do next, pinned to the bottom of the screen. */
private class NextAction(val kicker: String, val title: String, val button: String, val done: String, val run: (Context) -> Unit)

@Composable
fun TableScreen(id: String) {
    val load = rememberLoad("table:$id") { Db.table(id) }
    val runner = rememberRunner()
    val context = LocalContext.current
    val verifying = remember(Bus.version) { Api.verifying }
    val d = load.data
    val t = d?.table
    val step = t?.let { testerStep(it, verifying) } ?: -1
    val next = when {
        t == null || t.mine -> null
        step == 0 && t.filled < t.seats -> NextAction("Earn 1 credit", "Keep it installed $VERIFY_DAYS days", "Join table", "You joined. Next: verify on this phone.") { Db.join(id) }
        step == 1 -> NextAction("Step 2 of 5", "Verify on this phone", "Turn on", "This phone now verifies your tests.") { Api.enable(it) }
        step == 2 -> NextAction("Step 3 of 5", "Opt in & install", "Check now", "Checked.") { Api.checkIn(it) }
        else -> null
    }

    Box(Modifier.fillMaxSize()) {
        Refreshable(load.loading) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, if (next != null) 112.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                load.error?.let { item { ErrorNote(it) { Bus.changed() } } }
                when {
                    d == null && load.loading -> { item { Skeleton(280.dp) }; item { Skeleton(84.dp) }; item { Skeleton(300.dp) } }
                    d == null -> if (load.error == null) item { Empty("Table not found", "It may have been removed.", "Back to tables") { Nav.tab(Route.Home) } }
                    else -> {
                        val tb = d.table
                        item { Hero(tb) }
                        item { StatStrip(d) }
                        if (tb.mine) item { Testers(d) }
                        else {
                            tb.myStatus?.let { s -> item { YourTest(s, tb.myStreak) } }
                            item { Journey(tb, step) }
                        }
                        if (!tb.notes.isNullOrBlank() || !tb.app.description.isNullOrBlank()) item { About(tb) }
                        if (tb.mine || (tb.myStatus != null && tb.myStatus != "verified")) item { DangerRow(d) }
                    }
                }
            }
        }
        AnimatedVisibility(next != null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            next?.let { n -> ActionBar(n, runner.busy) { runner.run(n.done) { n.run(context) } } }
        }
    }
}

// ── Hero: gradient stage with the app front and centre ──
@Composable
private fun Hero(t: Table) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
            .background(Brush.verticalGradient(listOf(c.primaryContainer, c.surfaceContainerLow))),
    ) {
        // Soft decorative blobs
        Box(Modifier.size(220.dp).offset((-70).dp, (-90).dp).background(c.tertiaryContainer.copy(alpha = .55f), CircleShape))
        Box(Modifier.size(150.dp).align(Alignment.TopEnd).offset(50.dp, (-30).dp).background(c.primary.copy(alpha = .12f), CircleShape))
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppIcon(t.app.name, t.app.pkg, t.app.icon, 88.dp, ring = c.primaryContainer)
            Spacer(Modifier.height(12.dp))
            Category(t.app.category)
            Text(t.app.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(t.ownerName, null, 20.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    "${if (t.mine) "Your table" else "by ${t.ownerName}"} · opened ${shortDate(t.createdAt)}",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.mine) Pill("Hosting", Tone.Primary)
                if (!t.mine && t.myStatus != null && t.myStatus != "rejected") LinkChip("Opt-in page") { context.open(testingUrl(t.app.pkg)) }
                LinkChip("Google Play") { context.open(listingUrl(t.app.pkg)) }
            }
        }
    }
}

@Composable
private fun LinkChip(label: String, onClick: () -> Unit) = AssistChip(
    onClick = onClick,
    label = { Text(label) },
    trailingIcon = { Icon(Glyph.External, null, Modifier.size(16.dp)) },
    shape = CircleShape,
    colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .7f)),
    border = null,
)

// ── Stat strip (Play-store style): three facts separated by hairlines ──
@Composable
private fun StatStrip(d: TableDetail) {
    val t = d.table
    val left = t.seats - t.filled
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 14.dp)) {
            if (t.mine) {
                Stat("${t.filled}/${t.seats}", "seats taken", null, Modifier.weight(1f))
                Hairline()
                Stat("${d.members.count { it.status == "installed" }}", "testing", Glyph.Phone, Modifier.weight(1f))
                Hairline()
                Stat("${d.members.count { it.status == "verified" }}", "verified", Icons.Filled.Check, Modifier.weight(1f))
            } else {
                Stat("+1", "when verified", Glyph.Coin, Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
                Hairline()
                Stat(if (left > 0) "$left" else "Full", if (left > 0) "of ${t.seats} seats left" else "${t.seats} seats", Glyph.Users, Modifier.weight(1f))
                Hairline()
                Stat("$VERIFY_DAYS", "days to verify", Glyph.Clock, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Hairline() = VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Stat(value: String, label: String, icon: ImageVector?, modifier: Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, Modifier.size(18.dp), tint = tint); Spacer(Modifier.width(4.dp)) }
            Text(value, style = MaterialTheme.typography.headlineSmall, color = tint)
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
    }
}

// ── Your test: big ring + 14-day streak bar ──
@Composable
private fun YourTest(s: String, streak: String?) {
    val c = MaterialTheme.colorScheme
    val days = testDays(s, streak)
    val (bg, headline) = when (s) {
        "verified" -> c.primaryContainer to "Verified · +1 credit"
        "rejected" -> c.errorContainer to "Removed from this table"
        "installed" -> c.surfaceContainerLow to "Day ${days + 1} of $VERIFY_DAYS"
        else -> c.surfaceContainerLow to "Not installed yet"
    }
    Surface(shape = RoundedCornerShape(28.dp), color = bg) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(s, streak, 72.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("YOUR TEST", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
                    Text(headline, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        when (s) {
                            "verified" -> "All $VERIFY_DAYS days done. The credit is in your balance."
                            "rejected" -> "The host removed you, so no credit was added."
                            "installed" -> "${VERIFY_DAYS - days} to go. More than 2 days without a check restarts the count."
                            else -> "Opt in and install from Google Play; this phone confirms it."
                        },
                        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                    )
                }
            }
            if (s == "installed" || s == "verified") StreakBar(days, s == "verified")
        }
    }
}

/** 14 segments: done days filled, today half-lit, the rest waiting. */
@Composable
private fun StreakBar(days: Int, verified: Boolean) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(VERIFY_DAYS) { i ->
                val color = when {
                    verified || i < days -> c.primary
                    i == days -> c.primary.copy(alpha = .4f)
                    else -> c.surfaceContainerHighest
                }
                Box(Modifier.weight(1f).height(10.dp).background(color, RoundedCornerShape(99.dp)))
            }
        }
        Row {
            Text("Day 1", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Text("Day $VERIFY_DAYS", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
}

// ── Journey: vertical timeline; only the current step expands ──
@Composable
private fun Journey(t: Table, step: Int) {
    val context = LocalContext.current
    val playEmail = rememberLoad("profile") { Db.profile() }.data?.playEmail ?: Auth.user?.email.orEmpty()
    val full = t.filled >= t.seats && t.myStatus == null
    val steps = listOf(
        "Join the table" to if (full) "This table is full. Check back later or find another one." else "Grab a seat. Seats are first come, first served.",
        "Verify on this phone" to "This phone confirms your install by itself. It only looks at apps from your tables.",
        if (t.group != null) "Join the group, opt in & install" to "Join the host’s Google Group with the Google account you use on Google Play: that gives you access right away. Then opt in and install."
        else "Opt in & install" to "The host adds $playEmail to their tester list. Opt in with that Google account, then install from Google Play.",
        "Keep it installed $VERIFY_DAYS days" to "Open it now and then. More than 2 days without a check restarts the count.",
        "Get your credit" to "After $VERIFY_DAYS days in a row you’re verified and 1 credit lands in your balance.",
    )
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            SectionTitle("Your path to a credit", Modifier.padding(bottom = 16.dp))
            steps.forEachIndexed { i, (title, body) ->
                TimelineStep(i, step, title, body, last = i == steps.lastIndex) {
                    if (i == 2) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        t.group?.let { g ->
                            Button(onClick = { context.open(groupUrl(g)) }) {
                                Text("Join the group"); Spacer(Modifier.width(6.dp)); Icon(Glyph.External, null, Modifier.size(16.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { context.open(testingUrl(t.app.pkg)) }) {
                                Text("Opt in"); Spacer(Modifier.width(6.dp)); Icon(Glyph.External, null, Modifier.size(16.dp))
                            }
                            OutlinedButton(onClick = { context.open(listingUrl(t.app.pkg)) }) {
                                Text("Install"); Spacer(Modifier.width(6.dp)); Icon(Glyph.External, null, Modifier.size(16.dp))
                            }
                        }
                        if (t.group == null) TextButton(onClick = { Nav.go(Route.Settings) }) { Text("Different Google account? Change email") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineStep(i: Int, current: Int, title: String, body: String, last: Boolean, extra: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val done = current in 0..5 && i < current
    val active = i == current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(32.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                if (active) {
                    val halo by rememberInfiniteTransition(label = "halo")
                        .animateFloat(0.8f, 1.25f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "scale")
                    Box(Modifier.size(32.dp).scale(halo).background(c.primary.copy(alpha = .18f), CircleShape))
                }
                Box(
                    Modifier.size(26.dp).then(
                        when {
                            done -> Modifier.background(c.primary, CircleShape)
                            active -> Modifier.background(c.primaryContainer, CircleShape).border(2.dp, c.primary, CircleShape)
                            else -> Modifier.border(1.5.dp, c.outlineVariant, CircleShape)
                        },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) Icon(Icons.Filled.Check, null, Modifier.size(15.dp), tint = c.onPrimary)
                    else Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = if (active) c.onPrimaryContainer else c.onSurfaceVariant)
                }
            }
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(if (done) c.primary else c.outlineVariant, RoundedCornerShape(1.dp)))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(top = 5.dp, bottom = if (last) 0.dp else 18.dp).animateContentSize()) {
            Text(
                title, style = MaterialTheme.typography.titleSmall,
                color = if (active || done) c.onSurface else c.onSurfaceVariant,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            )
            if (active) Surface(Modifier.padding(top = 8.dp), shape = RoundedCornerShape(16.dp), color = c.secondaryContainer.copy(alpha = .45f)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(body, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    extra()
                }
            }
        }
    }
}

// ── Owner: testers with rings; remove lives in an overflow menu ──
@Composable
private fun Testers(d: TableDetail) {
    val context = LocalContext.current
    val runner = rememberRunner()
    var removing by remember { mutableStateOf<Member?>(null) }
    var editingGroup by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val n = d.emails.size
    val group = d.table.group
    Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Testers")
                Spacer(Modifier.width(8.dp))
                Pill("${d.members.size}")
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Tester emails", d.emails.joinToString(", ")))
                    runner.run("Copied $n email${if (n == 1) "" else "s"}.") {}
                }, enabled = n > 0) { Text("Copy emails") }
            }
            // Google Group: one entry in Play Console instead of every email; testers let themselves in.
            Surface(onClick = { editingGroup = true }, shape = RoundedCornerShape(16.dp), color = c.surfaceContainer) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyph.Users, null, Modifier.size(20.dp), tint = c.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(group ?: "Add a Google Group", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (group != null) "Add it to your closed test’s testers in Play Console. Testers join it themselves."
                            else "Testers join it themselves: add one group in Play Console instead of every email.",
                            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.onSurfaceVariant)
                }
            }
            Surface(shape = RoundedCornerShape(16.dp), color = c.surfaceContainer) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(Glyph.Users, null, Modifier.size(18.dp), tint = c.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text((if (group != null) "Testers who don’t join the group: add their emails" else "Add the emails") + " to your closed test’s tester list in Play Console. Each tester’s phone confirms the install daily; $VERIFY_DAYS days in a row verifies them.",
                        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }
            if (d.members.isEmpty()) Text("No testers yet. Your table is listed under Open tables.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            d.members.forEach { m -> MemberRow(m) { removing = m } }
        }
    }
    if (editingGroup) EditDialog(
        "Google Group", group.orEmpty(), "Group email or link", KeyboardType.Email,
        "Let anyone join it. Leave empty to remove.", onDismiss = { editingGroup = false },
    ) { v -> editingGroup = false; runner.run(if (v.isBlank()) "Group removed." else "Group saved.") { Db.setGroup(d.table.id, v) } }
    removing?.let { m ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${m.name}?") },
            text = { Text("Their seat opens up for someone else. Use this for testers who never opted in or stopped testing. Seats aren’t refunded.") },
            confirmButton = { TextButton(onClick = { removing = null; runner.run("Tester removed.") { Db.reject(d.table.id, m.userId) } }) { Text("Remove tester", color = c.error) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MemberRow(m: Member, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val removable = m.status == "joined" || m.status == "installed"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(m.name, m.avatar, 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(statusHint(m.status, m.streak), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        ProgressRing(m.status, m.streak, 38.dp)
        if (removable) Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Remove tester") }, onClick = { menu = false; onRemove() }, leadingIcon = { Icon(Glyph.Close, null) })
            }
        } else Spacer(Modifier.width(12.dp))
    }
}

// ── About: host's note as a quote + the store description ──
@Composable
private fun About(t: Table) {
    val c = MaterialTheme.colorScheme
    var more by rememberSaveable { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            t.notes?.takeIf { it.isNotBlank() }?.let { note ->
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(c.primary, RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("FROM ${if (t.mine) "YOU" else t.ownerName.uppercase()}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.primary)
                        Text("“$note”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
                    }
                }
            }
            t.app.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("About ${t.app.name}", style = MaterialTheme.typography.titleSmall)
                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                        maxLines = if (more) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
                    if (desc.length > 220) TextButton(onClick = { more = !more }, contentPadding = PaddingValues(0.dp)) { Text(if (more) "Show less" else "Read more") }
                }
            }
        }
    }
}

// ── Leave (tester) / delete (host), always confirmed ──
@Composable
private fun DangerRow(d: TableDetail) {
    val t = d.table
    val c = MaterialTheme.colorScheme
    val runner = rememberRunner()
    var ask by remember { mutableStateOf(false) }
    val refund = t.seats - d.members.size // seats nobody ever took
    val active = d.members.count { it.status == "joined" || it.status == "installed" }
    val (title, sub, body) = if (t.mine) Triple(
        "Delete table",
        if (refund > 0) "$refund unused seat${if (refund > 1) "s" else ""} come${if (refund > 1) "" else "s"} back as credits" else "All seats were used, so nothing is refunded",
        (if (active > 0) "$active tester${if (active > 1) "s are" else " is"} still testing and will lose their progress. " else "") +
            "You get $refund credit${if (refund == 1) "" else "s"} back for seats nobody took. This can’t be undone.",
    ) else Triple(
        "Leave table",
        if (t.myStatus == "rejected") "Clear it from your tables" else "Your seat opens up for someone else",
        if (t.myStatus == "installed") "Your progress so far is lost and you won’t earn the credit. You can uninstall the app afterwards."
        else "You can join again later if a seat is free.",
    )
    Surface(onClick = { ask = true }, enabled = !runner.busy, shape = RoundedCornerShape(24.dp), color = c.errorContainer.copy(alpha = .35f)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(c.errorContainer, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Icon(if (t.mine) Glyph.Close else Glyph.Logout, null, Modifier.size(20.dp), tint = c.onErrorContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.error)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(if (t.mine) "Delete the ${t.app.name} table?" else "Leave ${t.app.name}?") },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = {
                ask = false
                if (t.mine) runner.run("Table deleted.", after = { clearLoadCache(); if (!Nav.back()) Nav.tab(Route.Home) }) { Db.deleteTable(t.id) }
                else runner.run("You left the table.", after = { clearLoadCache(); if (!Nav.back()) Nav.tab(Route.Home) }) { Db.leave(t.id) }
            }) { Text(title, color = c.error) }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
    )
}

// ── Pinned next action ──
@Composable
private fun ActionBar(n: NextAction, busy: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(color = c.surfaceContainer, shadowElevation = 8.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.kicker.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.primary)
                Text(n.title, style = MaterialTheme.typography.titleSmall)
            }
            Button(onClick = onClick, enabled = !busy, modifier = Modifier.height(48.dp)) { Text(if (busy) "Working…" else n.button) }
        }
    }
}

@Composable
fun Notice(text: String, error: Boolean) {
    val c = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = if (error) c.errorContainer else c.primaryContainer) {
        Text(text, Modifier.padding(16.dp), color = if (error) c.onErrorContainer else c.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
    }
}
