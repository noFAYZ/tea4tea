package xyz.fayzan.tea4tea.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import xyz.fayzan.tea4tea.APP_CATEGORIES
import xyz.fayzan.tea4tea.Api
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.Db
import xyz.fayzan.tea4tea.GAME_CATEGORIES
import xyz.fayzan.tea4tea.MyApp
import xyz.fayzan.tea4tea.categoryLabel
import xyz.fayzan.tea4tea.listingUrl

// ── Profile ──
private val profileTabs = listOf("Testing", "Hosting", "Apps")

/** Which Profile tab to show next time (set by onboarding / imports). */
object ProfileTab { var index by mutableStateOf(0) }

@Composable
fun ProfileScreen() {
    val tables = rememberLoad("my-tables") { Db.myTables() }
    val apps = rememberLoad("apps") { Db.myApps() }
    val joined = tables.data?.joined.orEmpty()
    val hosting = tables.data?.hosting.orEmpty()
    val tab = ProfileTab.index
    val counts = listOf(joined.size, hosting.size, apps.data?.size ?: 0)

    Refreshable(tables.loading || apps.loading) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    profileTabs.forEachIndexed { i, label ->
                        SegmentedButton(selected = tab == i, onClick = { ProfileTab.index = i }, shape = SegmentedButtonDefaults.itemShape(i, profileTabs.size)) {
                            Text("$label ${counts[i]}", maxLines = 1)
                        }
                    }
                }
            }
            (tables.error ?: apps.error)?.let { item { ErrorNote(it) { Bus.changed() } } }
            when (tab) {
                0 -> if (tables.data != null && joined.isEmpty()) item {
                    Empty("No tables joined yet", "Join a table, test the app and earn a credit for each verified test.", "Browse open tables") { HomeTab.index = 0; Nav.tab(Route.Home) }
                } else items(joined, key = { it.id }) { TableCard(it) }
                1 -> {
                    item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { Nav.go(Route.NewTable()) }) { Text("New table") } } }
                    if (tables.data != null && hosting.isEmpty()) item {
                        Empty("Not hosting yet", "Open a table for one of your apps and get real testers. One credit per seat.", "Create a table") { Nav.go(Route.NewTable()) }
                    } else items(hosting, key = { it.id }) { TableCard(it) }
                }
                else -> {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            FilledTonalButton(onClick = { Nav.go(Route.Import) }) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Add apps") }
                        }
                    }
                    val list = apps.data
                    if (list != null && list.isEmpty()) item {
                        Empty("No apps yet", "Add your apps from Google Play to get testers for them.", "Add apps from Google Play") { Nav.go(Route.Import) }
                    } else items(list.orEmpty(), key = { it.id }) { AppCard(it) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppCard(a: MyApp) {
    val context = LocalContext.current
    val runner = rememberRunner()
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a.app.name, a.app.pkg, a.app.icon, 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.app.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.app.pkg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            a.shortDescription?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box {
                    Surface(onClick = { menu = true }, shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a.app.category?.let(::categoryLabel) ?: "Choose category", style = MaterialTheme.typography.labelMedium)
                            Icon(Icons.Filled.ArrowDropDown, null)
                        }
                    }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        (APP_CATEGORIES + GAME_CATEGORIES).forEach { id ->
                            DropdownMenuItem(
                                text = { Text((if (id.startsWith("GAME_")) "Games · " else "") + categoryLabel(id)) },
                                onClick = { menu = false; runner.run { Db.setCategory(a.id, id) } },
                            )
                        }
                    }
                }
                Pill(if (a.tables > 0) "${a.tables} table${if (a.tables > 1) "s" else ""}" else "No tables yet")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { Nav.go(Route.NewTable(a.id)) }) { Text("Create table") }
                TextButton(onClick = { context.open(listingUrl(a.app.pkg)) }) { Text("Google Play") }
                TextButton(onClick = { confirm = true }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Remove ${a.app.name}?") },
        text = {
            Text(
                if (a.tables == 0) "It disappears from your apps. You can add it again from Google Play anytime."
                else "Its ${if (a.tables > 1) "${a.tables} tables are" else "table is"} deleted too: testers lose their progress, and seats nobody took come back as credits. You can add the app again from Google Play."
            )
        },
        confirmButton = {
            TextButton(onClick = { confirm = false; runner.run("App removed.") { Db.deleteApp(a.id) } }) {
                Text("Remove app", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

// ── Create table ──
private val seatOptions = listOf(12, 15, 20, 25)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateTableScreen(preselect: String?, credits: Int?) {
    val apps = rememberLoad("apps") { Db.myApps() }
    val runner = rememberRunner()
    var appId by rememberSaveable { mutableStateOf(preselect) }
    var seats by rememberSaveable { mutableStateOf(12) }
    var notes by rememberSaveable { mutableStateOf("") }
    val list = apps.data
    val chosen = list?.firstOrNull { it.id == appId } ?: list?.firstOrNull()
    val after = (credits ?: 0) - seats

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        apps.error?.let { item { ErrorNote(it) { Bus.changed() } } }
        if (list != null && list.isEmpty()) {
            item { Empty("Add an app first", "You can only host tables for apps in your Google Play Console.", "Add apps from Google Play") { Nav.go(Route.Import) } }
            return@LazyColumn
        }
        item {
            Panel("1", "Choose an app") {
                list.orEmpty().forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().clickable { appId = a.id }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(a.app.name, a.app.pkg, a.app.icon, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.app.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.app.pkg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        RadioButton(selected = chosen?.id == a.id, onClick = { appId = a.id })
                    }
                }
            }
        }
        item {
            Panel("2", "Platform") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Platform.entries.forEach { p -> PlatformTile(p) }
                }
            }
        }
        item {
            Panel("3", "Seats") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    seatOptions.forEach { n -> FilterChip(selected = seats == n, onClick = { seats = n }, label = { Text("$n seats") }) }
                }
                Row(Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Filled.Info, null, Modifier.padding(end = 8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("New Google Play developer accounts need at least 12 testers opted in for 14 days before going to production.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Panel("4", "Notes for testers") {
                OutlinedTextField(notes, { if (it.length <= 280) notes = it }, Modifier.fillMaxWidth(), minLines = 3,
                    label = { Text("What should testers focus on? (optional)") }, shape = RoundedCornerShape(16.dp),
                    supportingText = { Text("${notes.length}/280") })
            }
        }
        item {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Summary")
                    SummaryRow("Seats", "$seats")
                    SummaryRow("Cost", "$seats credits")
                    SummaryRow("Your balance", "${credits ?: "…"}")
                    HorizontalDivider()
                    SummaryRow("After hosting", "$after", negative = after < 0)
                    if (after < 0) Notice("You need ${-after} more credits. Test an app to earn them.", true)
                    Button(
                        onClick = {
                            val app = chosen ?: return@Button
                            var newId = ""
                            runner.run("Table opened.", after = { Nav.replace(Route.Table(newId)) }) { newId = Db.createTable(app.id, seats, notes) }
                        },
                        enabled = chosen != null && after >= 0 && !runner.busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text(if (runner.busy) "Opening…" else "Open table · $seats credits") }
                }
            }
        }
    }
}

/** Platform choice: only the live one (Android) is selectable; the rest say "Soon". */
@Composable
private fun PlatformTile(p: Platform) {
    val c = MaterialTheme.colorScheme
    Surface(
        Modifier.width(96.dp).alpha(if (p.live) 1f else 0.5f),
        shape = RoundedCornerShape(20.dp),
        color = if (p.live) c.surfaceContainerHigh else c.surfaceContainer,
        border = if (p.live) androidx.compose.foundation.BorderStroke(2.dp, c.primary) else null,
    ) {
        Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlatformLogo(p, 28.dp)
            Text(p.label, style = MaterialTheme.typography.labelLarge, color = if (p.live) c.primary else c.onSurface)
            Text(if (p.live) p.store else "Soon", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun Panel(step: String, title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(99.dp), color = MaterialTheme.colorScheme.primary) {
                    Text(step, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, negative: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}

// ── Import from Google Play ──
@Composable
fun ImportScreen() {
    val context = LocalContext.current
    val runner = rememberRunner()
    val load = rememberLoad("play-apps") { Api.playApps() }
    val picked = remember { mutableStateListOf<String>() }
    var seeded by remember { mutableStateOf(false) }
    val (status, apps) = load.data ?: (null to emptyList())
    if (!seeded && load.data != null) { // pre-tick apps not on tea4tea yet, once
        picked.addAll(apps.filter { it.state == "new" }.map { it.pkg })
        seeded = true
    }

    Refreshable(load.loading) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            load.error?.let { item { ErrorNote(it) { Bus.changed() } } }
            if (load.loading && load.data == null) item {
                Text("Fetching your apps from Google Play…", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (status != null && !status.connected) item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Connect Google Play Console", style = MaterialTheme.typography.headlineSmall)
                        Text("Connect once on tea4tea.com with the Google account that owns your apps. Then come back here to pick them.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PlayApisNote()
                        Button(onClick = { context.open(Api.connectUrl()) }) { Text("Connect on the web") }
                        TextButton(onClick = { Bus.changed() }) { Text("I’ve connected, refresh") }
                    }
                }
            }
            if (status?.connected == true) {
                item { Text("From ${status.email}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (apps.isEmpty() && load.error == null) item { Empty("No apps on this account", "${status.email} can’t see any apps in Play Console.") }
                items(apps, key = { it.pkg }) { a ->
                    val taken = a.state == "taken"
                    Surface(
                        onClick = { if (!taken) { if (a.pkg in picked) picked.remove(a.pkg) else picked.add(a.pkg) } },
                        enabled = !taken, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(a.name, a.pkg, a.icon, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(a.pkg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            when (a.state) {
                                "taken" -> Pill("Listed by another account")
                                else -> {
                                    if (a.state == "mine") Pill("Added · update")
                                    Checkbox(checked = a.pkg in picked, onCheckedChange = { on -> if (on) picked.add(a.pkg) else picked.remove(a.pkg) })
                                }
                            }
                        }
                    }
                }
                if (apps.isNotEmpty()) item {
                    Button(
                        onClick = {
                            ProfileTab.index = 2
                            runner.run("Imported ${picked.size} app${if (picked.size == 1) "" else "s"}.", after = { Nav.back() }) { Api.importApps(picked.toList()) }
                        },
                        enabled = picked.isNotEmpty() && !runner.busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text(if (runner.busy) "Importing…" else "Import selected (${picked.size})") }
                }
            }
        }
    }
}

/** Which Google Cloud APIs the web's OAuth client needs (same text as the web's info tooltip). */
@Composable
fun PlayApisNote() {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Before connecting", style = MaterialTheme.typography.titleSmall)
            Text("Enable in the Google Cloud project behind tea4tea’s OAuth client:", style = MaterialTheme.typography.bodySmall)
            Text("• Google Play Developer Reporting API\n• Google Play Android Developer API", style = MaterialTheme.typography.bodySmall)
            Text("Use a Google account that can see your apps in Play Console (Users and permissions).", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
