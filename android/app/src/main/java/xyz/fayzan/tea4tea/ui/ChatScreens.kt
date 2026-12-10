package xyz.fayzan.tea4tea.ui

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.Db
import xyz.fayzan.tea4tea.Msg
import xyz.fayzan.tea4tea.Notify
import xyz.fayzan.tea4tea.Person
import xyz.fayzan.tea4tea.SharedTable
import xyz.fayzan.tea4tea.VERIFY_DAYS
import xyz.fayzan.tea4tea.testDays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Chats with hosts and testers (same tables and rules as the web's chat dock, app/(app)/chat.tsx).
// Live.kt pushes changes over Realtime; these polls only run while that socket is down (5s in a conversation, 15s on the list).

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
    var contactsView by rememberSaveable { mutableStateOf(false) } // like the web's contacts button: chats, or your contacts
    Poll(15_000)
    val inbox = load.data
    val q = query.trim().lowercase()
    val convos = inbox?.convos.orEmpty().filter { q in it.person.name.lowercase() }
    val contacts = inbox?.contacts.orEmpty().filter { q in it.name.lowercase() }
    Refreshable(load.loading) {
        LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(if (contactsView) "Search contacts" else "Search chats") }, leadingIcon = { Icon(Glyph.Search, null, Modifier.size(20.dp)) },
                    shape = CircleShape,
                )
            }
            item {
                Row(Modifier.padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!contactsView, { contactsView = false }, { Text("Chats") }, leadingIcon = { Icon(Glyph.Chat, null, Modifier.size(18.dp)) })
                    FilterChip(contactsView, { contactsView = true }, { Text("Contacts" + (inbox?.contacts?.size?.takeIf { it > 0 }?.let { " · $it" } ?: "")) },
                        leadingIcon = { Icon(Glyph.Users, null, Modifier.size(18.dp)) })
                }
            }
            load.error?.let { item { ErrorNote(it) { Bus.changed() } } }
            when {
                inbox == null && load.loading -> items(4) { Skeleton(64.dp) }
                inbox == null -> {}
                contactsView && contacts.isEmpty() -> item {
                    Empty(if (q.isEmpty()) "No contacts yet" else "Nobody by that name", if (q.isEmpty()) "Open a chat and tap Add contact." else "Try another name.")
                }
                contactsView -> items(contacts, key = { "p" + it.id }) { PersonRow(it, 44) }
                convos.isEmpty() -> item {
                    Empty(if (q.isEmpty()) "No chats yet" else "Nobody by that name", if (q.isEmpty()) "Message a host or tester from a table." else "Try another name.")
                }
                else -> items(convos, key = { "c" + it.person.id }) { c ->
                    PersonRow(c.person, 48, sub = (if (c.last.from == Auth.user?.id) "You: " else "") + c.last.preview, time = whenText(c.last.at), unread = c.unread)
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
    val context = LocalContext.current
    val me = Auth.user?.id
    var text by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    var viewing by remember { mutableStateOf<Msg?>(null) }
    // System photo picker: no storage permission, photos and videos only.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) picked = uri }
    Poll(5_000)
    val t = load.data
    LaunchedEffect(userId) { Notify.clear(context, userId) }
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
            if (th.tables.isNotEmpty()) Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                th.tables.take(3).forEach { SharedRow(it, th.person.name) }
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
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (gap) Text(whenText(m.at, full = true), Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    m.media?.let { path -> MediaBubble(m.mediaType, t?.urls?.get(path)) { viewing = m } }
                    if (m.body.isNotBlank()) Surface(
                        Modifier.widthIn(max = 300.dp),
                        shape = if (mine) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
                        color = if (mine) c.primary else c.surfaceContainerHighest, contentColor = if (mine) c.onPrimary else c.onSurface,
                    ) { Text(m.body, Modifier.padding(horizontal = 14.dp, vertical = 9.dp), style = MaterialTheme.typography.bodyMedium) }
                    if (mine && m.read && i == msgs.lastIndex) Text("Seen", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
        }
        if (t != null && !t.canWrite) {
            Text("You can message people you share a table with, or who wrote to you.", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        } else Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
            picked?.let { uri -> PickedFile(uri, sending = runner.busy) { picked = null } }
            // One rounded box: attach · text · send. Text and file clear only once the message is saved.
            Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.Bottom) {
                    IconButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, enabled = !runner.busy) {
                        Icon(Glyph.Image, "Attach a photo or video", Modifier.size(22.dp), tint = c.onSurfaceVariant)
                    }
                    TextField(
                        text, { if (it.length <= 2000) text = it }, Modifier.weight(1f), maxLines = 5,
                        placeholder = { Text("Message ${t?.person?.name ?: ""}".trim()) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                        supportingText = if (text.length > 1800) ({ Text("${2000 - text.length} left") }) else null,
                    )
                    FilledIconButton(
                        onClick = {
                            val body = text; val file = picked
                            runner.run(after = { text = ""; picked = null }) { Db.send(userId, body, file?.let { readFile(context, it) }) }
                        },
                        enabled = (text.isNotBlank() || picked != null) && !runner.busy, modifier = Modifier.size(48.dp),
                    ) { Icon(Glyph.Send, "Send", Modifier.size(20.dp)) }
                }
            }
        }
    }
    viewing?.let { m -> MediaViewer(m.mediaType, t?.urls?.get(m.media)) { viewing = null } }
}

/** A table you share with this person: app, who hosts, and where the tester is. Opens the table. */
@Composable
private fun SharedRow(s: SharedTable, name: String) {
    Surface(onClick = { Nav.go(Route.Table(s.id)) }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(s.app.name, s.app.pkg, s.app.icon, 36.dp)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.app.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (s.mine) "You host · $name tests" else "$name hosts · you test", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.size(8.dp))
            if (s.status == "installed") Pill("Day ${testDays(s.status, s.streak) + 1}/$VERIFY_DAYS", Tone.Progress) else StatusPill(s.status)
        }
    }
}

/** A photo (cropped preview) or a video (play tile) in the conversation; tap opens it full screen. */
@Composable
private fun MediaBubble(type: String?, url: String?, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val mod = Modifier.size(220.dp, if (type == "video") 150.dp else 240.dp).clip(shape).clickable(enabled = url != null, onClick = onOpen)
    when {
        url == null -> Box(mod.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Text(if (type == "video") "Video unavailable" else "Photo unavailable", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        type == "video" -> Box(mod.background(Color(0xFF1C1917)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(52.dp).background(Color.White.copy(alpha = .9f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Glyph.Play, "Play video", Modifier.size(24.dp), tint = Color(0xFF1C1917))
            }
        }
        else -> RemoteImage(url, mod, px = 720)
    }
}

/** Full screen: the photo fitted to the screen, or the video playing with system controls. */
@Composable
private fun MediaViewer(type: String?, url: String?, onClose: () -> Unit) {
    if (url == null) return // bubbles only open once their link is signed
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (type == "video") AndroidView(
                factory = { ctx -> VideoView(ctx).apply { setMediaController(MediaController(ctx).also { it.setAnchorView(this) }); setVideoURI(Uri.parse(url)); setOnPreparedListener { start() } } },
                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                onRelease = { it.stopPlayback() },
            ) else RemoteImage(url, Modifier.fillMaxSize(), px = 1600, scale = ContentScale.Fit)
            IconButton(onClose, Modifier.statusBarsPadding().padding(8.dp).align(Alignment.TopEnd).background(Color.Black.copy(alpha = .5f), CircleShape)) {
                Icon(Glyph.Close, "Close", tint = Color.White)
            }
        }
    }
}

/** The picked file above the composer: a thumbnail, and a remove button. */
@Composable
private fun PickedFile(uri: Uri, sending: Boolean, onRemove: () -> Unit) {
    val context = LocalContext.current
    val video = remember(uri) { context.contentResolver.getType(uri)?.startsWith("video/") == true }
    val thumb by produceState<ImageBitmap?>(null, uri) { value = withContext(Dispatchers.IO) { runCatching { thumbnail(context, uri, video) }.getOrNull() } }
    Surface(Modifier.padding(bottom = 8.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                if (video) Icon(Glyph.Play, null, Modifier.size(18.dp), tint = Color.White)
            }
            Spacer(Modifier.size(10.dp))
            Text(if (sending) "Sending…" else if (video) "Video" else "Photo", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onRemove, enabled = !sending) { Icon(Glyph.Close, "Remove attachment", Modifier.size(20.dp)) }
        }
    }
}

private fun thumbnail(context: android.content.Context, uri: Uri, video: Boolean): ImageBitmap? {
    if (video) return MediaMetadataRetriever().run {
        try { setDataSource(context, uri); getFrameAtTime(0)?.asImageBitmap() } finally { release() }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 160 && bounds.outHeight / (sample * 2) >= 160) sample *= 2
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }?.asImageBitmap()
}

/** The picked file's bytes and type, refusing anything over the bucket's 50 MB before reading it. */
private fun readFile(context: android.content.Context, uri: Uri): Pair<ByteArray, String> {
    val r = context.contentResolver
    val size = r.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else -1L } ?: -1L
    if (size > Db.MAX_FILE) error("Files can be up to 50 MB.")
    val mime = r.getType(uri)?.takeIf { it.startsWith("image/") || it.startsWith("video/") } ?: error("Send a photo or a video.")
    val bytes = r.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn’t read that file.")
    if (bytes.size > Db.MAX_FILE) error("Files can be up to 50 MB.")
    return bytes to mime
}
