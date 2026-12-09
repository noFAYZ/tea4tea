package xyz.fayzan.tea4tea.ui

import xyz.fayzan.tea4tea.categoryLabel
import xyz.fayzan.tea4tea.testDays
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
import xyz.fayzan.tea4tea.Api
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.Db
import xyz.fayzan.tea4tea.Member
import xyz.fayzan.tea4tea.R
import xyz.fayzan.tea4tea.Table
import xyz.fayzan.tea4tea.TableDetail
import xyz.fayzan.tea4tea.VERIFY_DAYS
import xyz.fayzan.tea4tea.listingUrl
import xyz.fayzan.tea4tea.shortDate
import xyz.fayzan.tea4tea.testingUrl
import java.time.LocalTime

// ── Home: greeting + the tables, by tab ──
/** Home's tab (Open / Joined / Hosting): other screens pick it before Nav.tab(Route.Home). */
object HomeTab { var index by mutableStateOf(0) }

private val tabs = listOf("Open", "Joined", "Hosting")
private fun inTab(tab: Int, t: Table) = when (tab) { 0 -> !t.mine && t.myStatus == null; 1 -> t.myStatus != null; else -> t.mine }

@Composable
fun HomeScreen() {
    val load = rememberLoad("tables") { Db.tables() }
    val all = load.data.orEmpty()
    val tab = HomeTab.index
    val first = Auth.user?.name?.split(' ', '@')?.firstOrNull().orEmpty()
    val greeting = when (LocalTime.now().hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    Refreshable(load.loading) {
        LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Welcome(greeting, first) }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    tabs.forEachIndexed { i, label ->
                        SegmentedButton(selected = tab == i, onClick = { HomeTab.index = i }, shape = SegmentedButtonDefaults.itemShape(i, tabs.size)) {
                            Text(if (load.data == null) label else "$label ${all.count { inTab(i, it) }}", maxLines = 1)
                        }
                    }
                }
            }
            load.error?.let { item { Box(Modifier.padding(horizontal = 16.dp)) { ErrorNote(it) { Bus.changed() } } } }
            val list = all.filter { inTab(tab, it) }
            when {
                load.data == null -> items(3) { Box(Modifier.padding(horizontal = 16.dp)) { Skeleton() } }
                list.isEmpty() -> item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        when (tab) {
                            0 -> Empty("No open tables", "Check back soon, or host one for your own app.")
                            1 -> Empty("You haven’t joined a table", "Join an open table to test an app and earn a credit.", "Browse open tables") { HomeTab.index = 0 }
                            else -> Empty("You’re not hosting yet", "Open a table for one of your apps.", "New table") { Nav.go(Route.NewTable()) }
                        }
                    }
                }
                else -> items(list, key = { it.id }) { Box(Modifier.padding(horizontal = 16.dp)) { TableCard(it) } }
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
            Button(onClick = { HomeTab.index = 0 }, Modifier.weight(1f)) { Text("Find a table") }
            OutlinedButton(onClick = { Nav.go(Route.NewTable()) }, Modifier.weight(1f)) { Text("Host a table") }
        }
    }
}
