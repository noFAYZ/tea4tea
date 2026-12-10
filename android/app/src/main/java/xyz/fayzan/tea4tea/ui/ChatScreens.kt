package xyz.fayzan.tea4tea.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.Db
import xyz.fayzan.tea4tea.Person
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Chats with hosts and testers (same tables and rules as the web's chat dock, app/(app)/chat.tsx).
// ponytail: polls while a chat screen is open (5s in a conversation, 15s on the list); the web uses Realtime.

/** Today: "3:42 PM"; earlier: "Dec 9". In the phone's own timezone. */
private fun whenText(iso: String, full: Boolean = false): String = runCatching {
    val t = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault())
    val time = t.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    when {
        t.toLocalDate() == LocalDate.now() -> time
        full -> t.format(DateTimeFormatter.ofPattern("MMM d")) + " · " + time
        else -> t.format(DateTimeFormatter.ofPattern("MMM d"))
    }
}.getOrDefault("")

@Composable
fun MessagesScreen() {
    val load = rememberLoad("inbox", poll = true) { Db.inbox() }
    var query by rememberSaveable { mutableStateOf("") }
    Poll(15_000)
    val inbox = load.data
    val q = query.trim().lowercase()
    val convos = inbox?.convos.orEmpty().filter { q in it.person.name.lowercase() }
    val contacts = inbox?.contacts.orEmpty().filter { q in it.name.lowercase() }
    Refreshable(load.loading) {
        LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(bottom = 8.dp), singleLine = true,
                    placeholder = { Text("Search people") }, leadingIcon = { Icon(Glyph.Search, null, Modifier.size(20.dp)) },
                    shape = CircleShape,
                )
            }
            load.error?.let { item { ErrorNote(it) { Bus.changed() } } }
            when {
                inbox == null && load.loading -> items(4) { Skeleton(64.dp) }
                inbox == null -> {}
                convos.isEmpty() && contacts.isEmpty() -> item {
                    Empty(if (q.isEmpty()) "No chats yet" else "Nobody by that name", if (q.isEmpty()) "Message a host or tester from a table." else "Try another name.")
                }
                else -> {
                    items(convos, key = { "c" + it.person.id }) { c ->
                        PersonRow(c.person, 48, sub = (if (c.last.from == Auth.user?.id) "You: " else "") + c.last.body, time = whenText(c.last.at), unread = c.unread)
                    }
                    if (contacts.isNotEmpty()) {
                        item { Text("CONTACTS", Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(contacts, key = { "p" + it.id }) { PersonRow(it, 40) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonRow(p: Person, size: Int, sub: String? = null, time: String? = null, unread: Int = 0) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { Nav.go(Route.Chat(p.id)) }.padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(p.name, p.avatar, size.dp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sub?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (unread > 0) c.onSurface else c.onSurfaceVariant, fontWeight = if (unread > 0) FontWeight.SemiBold else null)
            }
        }
        if (time != null) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(time, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            if (unread > 0) CountBadge(unread)
        }
    }
}

/** Red count, as on the web. */
@Composable
fun CountBadge(n: Int) {
    Box(Modifier.size(20.dp).background(MaterialTheme.colorScheme.error, CircleShape), contentAlignment = Alignment.Center) {
        Text(if (n > 99) "99+" else "$n", color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ChatScreen(userId: String) {
    val load = rememberLoad("chat:$userId", poll = true) { Db.thread(userId) }
    val runner = rememberRunner()
    val me = Auth.user?.id
    var text by rememberSaveable { mutableStateOf("") }
    Poll(5_000)
    val t = load.data
    // Opening the chat marked their messages read: refresh once so the unread badge drops.
    LaunchedEffect(t) { if (t != null && t.messages.any { it.to == me && !it.read }) Bus.poll() }
    val c = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().imePadding()) {
        t?.let { th ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(th.person.name, th.person.avatar, 32.dp)
                Spacer(Modifier.size(10.dp))
                Text(th.person.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FilterChip(
                    selected = th.isContact, enabled = !runner.busy,
                    onClick = { runner.run(if (th.isContact) "Removed from contacts." else "Added to contacts.") { Db.setContact(userId, !th.isContact) } },
                    label = { Text(if (th.isContact) "Contact" else "Add contact") },
                    leadingIcon = { Icon(if (th.isContact) Glyph.UserCheck else Glyph.UserAdd, null, Modifier.size(18.dp)) },
                )
            }
        }
        load.error?.let { Box(Modifier.padding(16.dp)) { ErrorNote(it) { Bus.changed() } } }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), reverseLayout = true,
            contentPadding = PaddingValues(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val msgs = t?.messages.orEmpty()
            if (t != null && msgs.isEmpty()) item {
                Text("Say hi to ${t.person.name}.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = c.onSurfaceVariant)
            }
            items(msgs.indices.reversed().toList(), key = { msgs[it].id }) { i ->
                val m = msgs[i]
                val mine = m.from == me
                val gap = i == 0 || runCatching {
                    java.time.Duration.between(OffsetDateTime.parse(msgs[i - 1].at), OffsetDateTime.parse(m.at)).toMinutes() > 30
                }.getOrDefault(false)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    if (gap) Text(whenText(m.at, full = true), Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    Surface(
                        Modifier.widthIn(max = 300.dp),
                        shape = if (mine) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
                        color = if (mine) c.primary else c.surfaceContainerHighest, contentColor = if (mine) c.onPrimary else c.onSurface,
                    ) { Text(m.body, Modifier.padding(horizontal = 14.dp, vertical = 9.dp), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        if (t != null && !t.canWrite) {
            Text("You can message people you share a table with, or who wrote to you.", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        } else Surface(color = c.surfaceContainer) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(
                    text, { if (it.length <= 2000) text = it }, Modifier.weight(1f), maxLines = 5,
                    placeholder = { Text("Message ${t?.person?.name ?: ""}".trim()) }, shape = RoundedCornerShape(24.dp),
                )
                Spacer(Modifier.size(8.dp))
                FilledIconButton(
                    onClick = { val body = text; runner.run(after = { text = "" }) { Db.send(userId, body) } },
                    enabled = text.isNotBlank() && !runner.busy, modifier = Modifier.size(52.dp),
                ) { Icon(Glyph.Send, "Send", Modifier.size(22.dp)) }
            }
        }
    }
}
