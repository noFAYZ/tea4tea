package app.tea4tea.android.ui

import app.tea4tea.android.categoryLabel
import app.tea4tea.android.testDays
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tea4tea.android.Api
import app.tea4tea.android.Auth
import app.tea4tea.android.Db
import app.tea4tea.android.Member
import app.tea4tea.android.R
import app.tea4tea.android.Table
import app.tea4tea.android.TableDetail
import app.tea4tea.android.VERIFY_DAYS
import app.tea4tea.android.listingUrl
import app.tea4tea.android.shortDate
import app.tea4tea.android.testingUrl
import java.time.LocalTime

// ── Home ──
private val homeOrder = mapOf("installed" to 0, "joined" to 1, "verified" to 2)

@Composable
fun HomeScreen() {
    val tables = rememberLoad("tables") { Db.tables() }
    val mine = rememberLoad("my-tables") { Db.myTables() }
    val first = Auth.user?.name?.split(' ', '@')?.firstOrNull().orEmpty()
    val open = tables.data?.filter { !it.mine && it.myStatus == null && it.filled < it.seats }?.take(5)
    // Active tests first, then finished ones; removed seats aren't worth a spot on Home.
    val tests = mine.data?.joined?.filter { it.myStatus in homeOrder }?.sortedBy { homeOrder[it.myStatus] }
    val greeting = when (LocalTime.now().hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }

    Refreshable(tables.loading || mine.loading) {
        LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Welcome(greeting, first) }
            (tables.error ?: mine.error)?.let { item { Box(Modifier.padding(horizontal = 16.dp)) { ErrorNote(it) { Bus.changed() } } } }
            item { Shelf("Your tests", tests, "Join a table", { Nav.tab(Route.Tables) }) { ProfileTab.index = 0; Nav.tab(Route.Profile) } }
            item { Shelf("Your tables", mine.data?.hosting, "Host a table", { Nav.go(Route.NewTable()) }) { ProfileTab.index = 1; Nav.tab(Route.Profile) } }
            item { HomeHead("Open tables", open?.size) { Nav.tab(Route.Tables) } }
            item { OpenList(open) }
        }
    }
}

@Composable
private fun HomeHead(title: String, count: Int?, onAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (count != null && count > 0) Text("  $count", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f).height(48.dp))
        if (count != null && count > 0) TextButton(onClick = onAll) {
            Text("See all")
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
        }
    }
}

/** Header + a sideways row of compact app tiles, ending in a "+" tile (the whole empty state). */
@Composable
private fun Shelf(title: String, list: List<Table>?, add: String, onAdd: () -> Unit, onAll: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HomeHead(title, list?.size, onAll)
        if (list?.isEmpty() == true) AddTile(add, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(64.dp), wide = true, onClick = onAdd)
        else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (list == null) items(3) { Skeleton(TILE_H, Modifier.width(TILE_W)) }
            else {
                items(list, key = { it.id }) { AppTile(it) }
                item(key = "add") { AddTile(add, Modifier.size(TILE_W, TILE_H), onClick = onAdd) }
            }
        }
    }
}

private val TILE_W = 116.dp
private val TILE_H = 146.dp

@Composable
private fun AppTile(t: Table) {
    val c = MaterialTheme.colorScheme
    val s = t.myStatus
    val days = s?.let { testDays(it, t.myStreak) } ?: 0
    // One short line + one bar: seats for hosts, days for testers.
    val (label, fraction, color) = when {
        t.mine -> Triple("${t.filled}/${t.seats} seats", t.filled / t.seats.toFloat(), c.primary)
        s == "verified" -> Triple("Verified", 1f, c.primary)
        s == "installed" -> Triple("Day ${days + 1}/$VERIFY_DAYS", (days + 1) / VERIFY_DAYS.toFloat(), c.primary)
        else -> Triple("Install it", 0f, c.onSurfaceVariant)
    }
    Surface(onClick = { Nav.go(Route.Table(t.id)) }, Modifier.size(TILE_W, TILE_H), shape = RoundedCornerShape(24.dp), color = c.surfaceContainerLow) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 4.dp)) { AppIcon(t.app.name, t.app.pkg, t.app.icon, 52.dp) }
            Spacer(Modifier.height(12.dp))
            Text(t.app.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (fraction > 0f) color else c.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(5.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).background(c.surfaceContainerHighest, CircleShape)) {
                Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color, CircleShape))
            }
        }
    }
}

@Composable
private fun AddTile(label: String, modifier: Modifier, wide: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val plus = @Composable {
        Box(Modifier.size(if (wide) 36.dp else 44.dp).background(c.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, null, tint = c.onPrimaryContainer)
        }
    }
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(if (wide) 20.dp else 24.dp), color = Color.Transparent, border = BorderStroke(1.5.dp, c.outlineVariant)) {
        if (wide) Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            plus()
            Spacer(Modifier.width(14.dp))
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.onSurfaceVariant)
        } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            plus()
            Spacer(Modifier.height(10.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
        }
    }
}

/** Open tables as one grouped list of slim rows. */
@Composable
private fun OpenList(open: List<Table>?) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.padding(horizontal = 16.dp)) {
        when {
            open == null -> Skeleton(200.dp)
            open.isEmpty() -> Text("No open tables right now.", Modifier.padding(4.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            else -> Surface(shape = RoundedCornerShape(24.dp), color = c.surfaceContainerLow) {
                Column {
                    open.forEachIndexed { i, t ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 76.dp), color = c.outlineVariant.copy(alpha = .5f))
                        Row(
                            Modifier.fillMaxWidth().clickable { Nav.go(Route.Table(t.id)) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(t.app.name, t.app.pkg, t.app.icon, 44.dp)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.app.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(t.app.category?.let(::categoryLabel), "${t.seats - t.filled} seats left").joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            RewardBadge()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Welcome(greeting: String, first: String) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer)), RoundedCornerShape(28.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting.uppercase(), style = MaterialTheme.typography.labelMedium, color = c.onPrimaryContainer, letterSpacing = 1.sp)
                Text("$first.", style = MaterialTheme.typography.headlineMedium, fontStyle = FontStyle.Italic, color = c.primary)
            }
            Image(painterResource(R.drawable.logo), null, Modifier.width(68.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { Nav.tab(Route.Tables) }, Modifier.weight(1f)) { Text("Find a table") }
            OutlinedButton(onClick = { Nav.go(Route.NewTable()) }, Modifier.weight(1f)) { Text("Host a table") }
        }
    }
}

// ── Tables ──
private val tabs = listOf("Open", "Joined", "Hosting")
private fun inTab(tab: Int, t: Table) = when (tab) { 0 -> !t.mine && t.myStatus == null; 1 -> t.myStatus != null; else -> t.mine }

@Composable
fun TablesScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val load = rememberLoad("tables") { Db.tables() }
    val all = load.data.orEmpty()
    Box(Modifier.fillMaxSize()) {
        Refreshable(load.loading) {
            LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        tabs.forEachIndexed { i, label ->
                            SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, tabs.size)) {
                                Text(if (load.data == null) label else "$label ${all.count { inTab(i, it) }}", maxLines = 1)
                            }
                        }
                    }
                }
                load.error?.let { item { ErrorNote(it) { Bus.changed() } } }
                val list = all.filter { inTab(tab, it) }
                when {
                    load.data == null -> items(3) { Skeleton() }
                    list.isEmpty() -> item {
                        when (tab) {
                            0 -> Empty("No open tables", "Check back soon, or host one for your own app.")
                            1 -> Empty("You haven’t joined a table", "Join an open table to test an app and earn a credit.", "Browse open tables") { tab = 0 }
                            else -> Empty("You’re not hosting yet", "Open a table for one of your apps.", "New table") { Nav.go(Route.NewTable()) }
                        }
                    }
                    else -> items(list, key = { it.id }) { TableCard(it) }
                }
            }
        }
    }
}
