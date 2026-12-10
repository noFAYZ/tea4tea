package xyz.fayzan.tea4tea.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.PlainTooltip
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.fayzan.tea4tea.Auth
import xyz.fayzan.tea4tea.Member
import xyz.fayzan.tea4tea.R
import xyz.fayzan.tea4tea.Table
import xyz.fayzan.tea4tea.VERIFY_DAYS
import xyz.fayzan.tea4tea.categoryLabel
import xyz.fayzan.tea4tea.shortDate
import xyz.fayzan.tea4tea.daysSince
import xyz.fayzan.tea4tea.testDays
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// ── Navigation: a tiny back stack (process-wide) ──
sealed interface Route {
    data object Home : Route
    data object Profile : Route
    data class Table(val id: String) : Route
    data class NewTable(val appId: String? = null) : Route
    data object Import : Route
    data object Settings : Route
    data object Messages : Route
    data class Chat(val userId: String) : Route
}

object Nav {
    val stack = mutableStateListOf<Route>(Route.Home)
    /** Direction of the last move, for the screen transition: 1 forward, -1 back, 0 tab switch. */
    var motion = 0
        private set
    val top get() = stack.last()
    fun go(r: Route) { motion = 1; stack.add(r) }
    fun tab(r: Route) { motion = 0; stack.clear(); stack.add(r) }
    fun replace(r: Route) { motion = 1; stack.removeAt(stack.lastIndex); stack.add(r) }
    fun back(): Boolean = (stack.size > 1).also { if (it) { motion = -1; stack.removeAt(stack.lastIndex) } }
}

/** Bumped after every change, so every visible screen reloads its data. */
object Bus {
    var version by mutableIntStateOf(0)
        private set
    fun changed() { version++ }

    /** Timer ticks reload only the loads that asked for it (chat, unread badge), not every screen. */
    var polled by mutableIntStateOf(0)
        private set
    fun poll() { polled++ }

    /** False while the app is in the background (MainActivity onPause/onResume): polls skip their ticks. */
    var foreground = true
}

/** Reloads the poll = true loads every [ms] while the app is on screen and the Realtime socket ([Live]) is down. */
@Composable
fun Poll(ms: Long) = LaunchedEffect(ms) { while (true) { delay(ms); if (Bus.foreground && !xyz.fayzan.tea4tea.Live.connected) Bus.poll() } } // Realtime up: it pushes instead

val LocalSnack = staticCompositionLocalOf { SnackbarHostState() }

// ── Loading: show the last result instantly, refresh in the background ──
class Load<T>(val data: T?, val error: String?, val loading: Boolean)

// ponytail: unbounded, but it only holds a handful of screens' rows; cleared on sign-out.
private val loadCache = HashMap<String, Any?>()
private val loadedAt = HashMap<String, Long>()
fun clearLoadCache() { loadCache.clear(); loadedAt.clear() }

/** Runs [fetch] off the main thread on first show and whenever [Bus.version] changes (and on [Poll] ticks when [poll]).
 *  [key] names the data (per user). */
@Suppress("UNCHECKED_CAST")
@Composable
fun <T> rememberLoad(key: String, poll: Boolean = false, fetch: () -> T): Load<T> {
    val k = "${Auth.user?.id}:$key"
    val born = remember(k) { Bus.version to Bus.polled }
    val state = produceState(Load(loadCache[k] as T?, null, loadCache[k] == null), Bus.version, if (poll) Bus.polled else 0, k) {
        // Coming back to a screen (Back, a tab) shows what it had, without refetching, while that's under 30s old.
        // Changes (Bus.changed) and poll ticks still reload.
        val cached = loadCache[k] as T?
        if (cached != null && (Bus.version to Bus.polled) == born && System.currentTimeMillis() - (loadedAt[k] ?: 0L) < 30_000) {
            value = Load(cached, null, false)
            return@produceState
        }
        value = Load(value.data ?: cached, null, true)
        value = try {
            val data = withContext(Dispatchers.IO) { fetch() }
            loadCache[k] = data
            loadedAt[k] = System.currentTimeMillis()
            Load(data, null, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load(value.data, e.message ?: "Something went wrong.", false)
        }
    }
    return state.value
}

/** Runs writes off the main thread, one at a time; errors and confirmations go to the snackbar. */
class Runner(private val scope: CoroutineScope, private val snack: SnackbarHostState) {
    var busy by mutableStateOf(false)
        private set

    // Messages outlive the screen (e.g. "Table deleted." after navigating away), so they run on an app-wide scope.
    private val messages = kotlinx.coroutines.MainScope()

    fun run(done: String? = null, after: () -> Unit = {}, block: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val error = runCatching { withContext(Dispatchers.IO) { block() } }.exceptionOrNull()
            busy = false
            if (error == null) {
                Bus.changed()
                after()
                done?.let { messages.launch { snack.showSnackbar(it) } }
            } else {
                messages.launch { snack.showSnackbar(error.message ?: "Something went wrong.") }
            }
        }
    }
}

@Composable
fun rememberRunner(): Runner {
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    return remember { Runner(scope, snack) }
}

/** Pull to refresh. The spinner shows only for a pull; first loads show skeletons instead. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(loading: Boolean, content: @Composable () -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(loading) { if (!loading) pulled = false }
    PullToRefreshBox(isRefreshing = pulled, onRefresh = { pulled = true; Bus.changed() }, modifier = Modifier.fillMaxSize()) { content() }
}

@Composable
fun Skeleton(height: Dp = 132.dp, modifier: Modifier = Modifier.fillMaxWidth()) {
    val pulse by rememberInfiniteTransition(label = "skeleton")
        .animateFloat(0.45f, 0.9f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
    Box(modifier.height(height).alpha(pulse).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
}

fun Context.open(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

// ── Icons: the web's own stroke glyphs (app/icons.tsx), no icon library ──
private fun glyph(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
    addPathNodes(d), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).build()

object Glyph {
    val Info = glyph("info", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v5M12 8h.01")
    val Edit = glyph("edit", "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4")
    val Copy = glyph("copy", "M9 9h11v11H9zM5 15H4V4h11v1")
    val Trash = glyph("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3")
    val Chat = glyph("chat", "M4 5h16v11H9l-5 4zM8 9.5h8M8 12.5h5")
    val Send = glyph("send", "M4 12 20 4l-4 16-4-7zM12 13l8-9")
    val Image = glyph("image", "M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15.5 9.5h.01")
    val Play = glyph("play", "M8 5v14l11-7z")
    val UserAdd = glyph("userAdd", "M10 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM3 21a7 7 0 0 1 14 0M19 8v6M16 11h6")
    val UserCheck = glyph("userCheck", "M10 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM3 21a7 7 0 0 1 14 0M16 11l2 2 4-4")
    val Search = glyph("search", "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM20 20l-4-4")
    val Coin = glyph("coin", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 7.5l1.4 2.9 3.1.4-2.3 2.2.6 3.1L12 14.6l-2.8 1.5.6-3.1-2.3-2.2 3.1-.4z")
    val Clock = glyph("clock", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 7v5l3 2")
    val Phone = glyph("phone", "M8 2h8a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zM11 18h2")
    val External = glyph("external", "M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5")
    // Same strokes as the web's nav icons (app/icons.tsx).
    val Home = glyph("home", "M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z")
    val Tables = glyph("tables", "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z")
    val Profile = glyph("profile", "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21a8 8 0 0 1 16 0")
    val Apps = glyph("apps", "M12 3l8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9")
    val Settings = glyph("settings", "M12 15.5a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7Zm7.4-2.5a7.6 7.6 0 0 0 0-2l2-1.6-2-3.4-2.4 1a7.5 7.5 0 0 0-1.7-1L15 3.5h-4l-.4 2.5a7.5 7.5 0 0 0-1.7 1l-2.4-1-2 3.4 2 1.6a7.6 7.6 0 0 0 0 2l-2 1.6 2 3.4 2.4-1a7.5 7.5 0 0 0 1.7 1l.4 2.5h4l.4-2.5a7.5 7.5 0 0 0 1.7-1l2.4 1 2-3.4z")
    val Sun = glyph("sun", "M12 16.5a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9zM12 2.5v2M12 19.5v2M4.6 4.6 6 6M18 18l1.4 1.4M2.5 12h2M19.5 12h2M4.6 19.4 6 18M18 6l1.4-1.4")
    val Shield = glyph("shield", "M12 3l7.5 3v5.5c0 4.6-3.2 8.4-7.5 9.5-4.3-1.1-7.5-4.9-7.5-9.5V6z")
    val Logout = glyph("logout", "M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 17l-5-5 5-5M5 12h11")
    val Close = glyph("close", "M6 6l12 12M18 6 6 18")
    val Users = glyph("users", "M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM2 21a7 7 0 0 1 14 0M16 3.5a4 4 0 0 1 0 7.5M22 21a7 7 0 0 0-4.5-6.5")
}

// ── Images: platform decoder, downsampled, cached by bytes ──
private const val IMAGE_PX = 192
private val images = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

private fun fetchImage(url: String, px: Int = IMAGE_PX): ImageBitmap? {
    // Play/Google images resize server-side: ask for what we draw instead of the 512px original.
    val src = if ("googleusercontent.com" in url && '=' !in url.substringAfterLast('/')) "$url=s$IMAGE_PX" else url
    val conn = URL(src).openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 15_000
    val bytes = try { conn.inputStream.use { it.readBytes() } } finally { conn.disconnect() }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

@Composable
fun RemoteImage(url: String, modifier: Modifier, px: Int = IMAGE_PX, scale: ContentScale = ContentScale.Crop) {
    val key = if (px == IMAGE_PX) url else "$px:$url"
    val bitmap by produceState(images.get(key), key) {
        if (value == null) value = withContext(Dispatchers.IO) { runCatching { fetchImage(url, px) }.getOrNull() }?.also { images.put(key, it) }
    }
    val b = bitmap
    if (b != null) Image(b, null, modifier, contentScale = scale)
    else Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

private val tileColors = listOf(0xFF8B4A1F, 0xFF386663, 0xFF4C662B, 0xFF904A47, 0xFF6750A4, 0xFF0B6E99, 0xFF5C4132)

/** Same colour hash as the web's letter tiles, so an app looks the same everywhere. */
private fun tileColor(s: String): Color {
    var h = 7L
    for (c in s) h = (h * 31 + c.code) and 0xFFFFFFFFL
    return Color(tileColors[(h % tileColors.size).toInt()])
}

/** Platforms a table can target; logos come from the web's /public files (rendered to PNG). Only Android is live. */
enum class Platform(val label: String, val store: String, val logo: Int, val live: Boolean, private val light: Long, private val dark: Long) {
    Android("Android", "Google Play", R.drawable.platform_play, true, 0xFF01875F, 0xFF3DDC84),
    Ios("iOS", "App Store", R.drawable.platform_appstore, false, 0xFF1A74E8, 0xFF4FA3FF),
    Windows("Windows", "Microsoft Store", R.drawable.platform_windows, false, 0xFF0078D4, 0xFF4CC2FF),
    MacOs("macOS", "Mac App Store", R.drawable.platform_macos, false, 0xFF1D1D1F, 0xFFE5E5EA),
    Linux("Linux", "Linux", R.drawable.platform_linux, false, 0xFFC58B00, 0xFFF5BD0C);

    /** Brand colour, tuned for the current light/dark scheme (same values as the web's PLATFORMS). */
    @Composable
    fun color() = Color(if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) dark else light)
}

@Composable
fun PlatformLogo(p: Platform, size: Dp = 24.dp, modifier: Modifier = Modifier) =
    Image(painterResource(p.logo), p.label, modifier.size(size))

/** Store icon (or letter tile) with the platform badge on its corner. [ring] = the colour behind it. */
@Composable
fun AppIcon(
    name: String, pkg: String, icon: String?, size: Dp = 48.dp,
    ring: Color = MaterialTheme.colorScheme.surfaceContainerLow, platform: Platform = Platform.Android,
) {
    val shape = RoundedCornerShape(size * 0.3f)
    val c = MaterialTheme.colorScheme
    val badge = maxOf(16.dp, size * 0.36f)
    val tint = platform.color()
    // Platform ring: 2dp stroke, 2dp off the icon, drawn outside its bounds so layouts don't shift (like the web's outline).
    Box(Modifier.size(size).drawBehind {
        val gap = 3.dp.toPx() // 2dp offset + half the stroke
        drawRoundRect(
            tint, Offset(-gap, -gap), Size(this.size.width + gap * 2, this.size.height + gap * 2),
            CornerRadius(size.toPx() * 0.3f + gap), style = Stroke(2.dp.toPx()),
        )
    }) {
        if (!icon.isNullOrBlank()) RemoteImage(icon, Modifier.size(size).clip(shape))
        else Box(Modifier.size(size).clip(shape).background(tileColor(pkg)), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Color.White, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.44f).sp)
        }
        Box(
            Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).size(badge + 5.dp)
                .background(ring, CircleShape).padding(2.5.dp)
                .background(lerp(c.surfaceContainerLowest, tint, 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { PlatformLogo(platform, badge * 0.6f) }
    }
}

@Composable
fun Avatar(name: String, picture: String?, size: Dp = 40.dp) {
    if (!picture.isNullOrBlank()) RemoteImage(picture, Modifier.size(size).clip(CircleShape))
    else Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
    }
}

/** "TOOLS" / "GAMES · PUZZLE" above an app name. */
@Composable
fun Category(id: String?) {
    if (id.isNullOrBlank()) return
    Text(
        ((if (id.startsWith("GAME_")) "Games · " else "") + categoryLabel(id)).uppercase(), style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, maxLines = 1,
    )
}

// ── Chips, status, meters ──
enum class Tone { Neutral, Primary, Reward, Progress, Error }

@Composable
fun Pill(text: String, tone: Tone = Tone.Neutral, icon: ImageVector? = null) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        Tone.Neutral -> c.surfaceContainerHighest to c.onSurfaceVariant
        Tone.Primary -> c.primaryContainer to c.onPrimaryContainer
        Tone.Reward -> c.tertiaryContainer to c.onTertiaryContainer
        Tone.Progress -> c.secondaryContainer to c.onSecondaryContainer
        Tone.Error -> c.errorContainer to c.onErrorContainer
    }
    Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(8.dp)) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, Modifier.size(15.dp)); Spacer(Modifier.width(4.dp)) }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** "+1" with a coin: what a tester earns from a table. */
@Composable
fun RewardBadge(big: Boolean = false) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shape = CircleShape) {
        Row(Modifier.padding(start = 7.dp, end = 10.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Glyph.Coin, "Credit", Modifier.size(if (big) 20.dp else 16.dp))
            Spacer(Modifier.width(3.dp))
            Text("+1", fontWeight = FontWeight.ExtraBold, style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun StatusPill(status: String) = when (status) {
    "joined" -> Pill("Waiting for install", Tone.Neutral, Glyph.Clock)
    "verified" -> Pill("Verified", Tone.Primary, Icons.Filled.Check)
    "rejected" -> Pill("Removed", Tone.Error, Icons.Filled.Close)
    else -> Pill("Testing", Tone.Progress, Glyph.Phone)
}

private data class Look(val label: String, val icon: ImageVector, val bg: Color, val fg: Color)

/** A tester's status on a card: an icon, what it means, and the next step (wraps to two lines, never clipped). */
@Composable
fun StatusPanel(status: String, streak: String?) {
    val c = MaterialTheme.colorScheme
    val (label, icon, bg, fg) = when (status) {
        "joined" -> Look("Waiting for install", Glyph.Clock, c.surfaceContainerHighest, c.onSurfaceVariant)
        "verified" -> Look("Verified", Icons.Filled.Check, c.tertiaryContainer, c.onTertiaryContainer)
        "rejected" -> Look("Removed", Icons.Filled.Close, c.errorContainer, c.onErrorContainer)
        else -> Look("Testing", Glyph.Phone, c.secondaryContainer, c.onSecondaryContainer)
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = bg, contentColor = fg) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(fg.copy(alpha = .12f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(statusHint(status, streak), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = .8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** What happens next for a tester, in one line. */
fun statusHint(status: String, streak: String?, m: Member? = null) = when (status) {
    "verified" -> "+1 credit earned"
    "rejected" -> "Removed by the host"
    "joined" -> if (m?.optin == true) "Opted in · not installed yet" else if (m?.group == true) "Joined the group · not opted in yet" else "Opt in and install from Google Play"
    else -> if (daysSince(streak) >= VERIFY_DAYS) "$VERIFY_DAYS days done · claim your credit" else testDays(status, streak).let {
        "Day ${it + 1} of $VERIFY_DAYS · ${VERIFY_DAYS - it} to go"
    }
}

/** Circular 14-day meter with the day number inside (a check when verified). */
@Composable
fun ProgressRing(status: String, streak: String?, diameter: Dp = 48.dp) {
    val c = MaterialTheme.colorScheme
    val days = testDays(status, streak)
    val color = when (status) { "rejected" -> c.error; "joined" -> c.onSurfaceVariant; else -> c.primary }
    val track = c.surfaceContainerHighest
    val target = when (status) { "rejected" -> 1f; "installed" -> maxOf(days.toFloat(), 0.4f) / VERIFY_DAYS; else -> days.toFloat() / VERIFY_DAYS }
    val sweep by animateFloatAsState(target, tween(700), label = "ring")
    Box(
        Modifier.size(diameter).drawBehind {
            val w = size.minDimension * 0.1f
            val arc = Size(size.width - w, size.height - w)
            val tl = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, tl, arc, style = Stroke(w))
            drawArc(color, -90f, 360f * sweep, false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
        },
        contentAlignment = Alignment.Center,
    ) {
        when (status) {
            "verified" -> Icon(Icons.Filled.Check, "Verified", Modifier.size(diameter * 0.45f), tint = color)
            "rejected" -> Icon(Icons.Filled.Close, "Removed", Modifier.size(diameter * 0.4f), tint = color)
            "joined" -> Icon(Glyph.Clock, "Waiting for install", Modifier.size(diameter * 0.42f), tint = color)
            else -> Text("${days + 1}", color = color, fontWeight = FontWeight.ExtraBold, fontSize = (diameter.value * 0.34f).sp)
        }
    }
}

@Composable
fun Meter(label: String, trailing: String?, fraction: Float, color: Color = MaterialTheme.colorScheme.primary) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600), label = "meter")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            trailing?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        LinearProgressIndicator(
            progress = { animated },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
            gapSize = 0.dp,
        )
    }
}

@Composable
fun SeatBar(filled: Int, seats: Int) {
    val left = seats - filled
    Meter("$filled of $seats seats", if (left > 0) "$left left" else "Full", if (seats > 0) filled / seats.toFloat() else 0f)
}

/** "Day 3 of 14" bar for a tester's current run. */
@Composable
fun TestProgress(status: String, streak: String?) {
    val days = testDays(status, streak)
    val label = when (status) {
        "verified" -> "All 14 days done"
        "installed" -> "Day ${days + 1} of $VERIFY_DAYS"
        "rejected" -> "Removed by the host"
        else -> "Not installed yet"
    }
    Meter(label, if (status == "installed") "${VERIFY_DAYS - days} to go" else null, days / VERIFY_DAYS.toFloat(),
        if (status == "rejected") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
}

/** Table card: badge-ringed icon, category overline, a corner for reward/progress, then seats or your status. */
@Composable
fun TableCard(t: Table, modifier: Modifier = Modifier.fillMaxWidth()) {
    val c = MaterialTheme.colorScheme
    val s = t.myStatus
    val container = c.surfaceContainerLow
    Card(
        onClick = { Nav.go(Route.Table(t.id)) },
        modifier = modifier.alpha(if (s == "rejected") 0.75f else 1f),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        val bg = if (s == "verified") Modifier.background(Brush.linearGradient(listOf(container, c.primaryContainer))) else Modifier
        Column(bg.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                AppIcon(t.app.name, t.app.pkg, t.app.icon, ring = container)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Category(t.app.category)
                    Text(t.app.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        (if (t.mine) "Your table" else "by ${t.ownerName}") + " · " +
                            if (t.hostTests > 0) "tests ${t.hostTests} app${if (t.hostTests == 1) "" else "s"}" else shortDate(t.createdAt),
                        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                when {
                    s != null -> Box(Modifier.align(Alignment.CenterVertically)) { ProgressRing(s, t.myStreak, 44.dp) }
                    t.mine -> Pill("Hosting", Tone.Primary)
                    t.filled >= t.seats -> Pill("Full")
                    else -> RewardBadge()
                }
            }
            if (s != null) StatusPanel(s, t.myStreak) else SeatBar(t.filled, t.seats)
        }
    }
}

@Composable
fun Empty(title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action?.let { OutlinedButton(onClick = onAction, Modifier.padding(top = 8.dp)) { Text(it) } }
        }
    }
}

@Composable
fun ErrorNote(message: String, onRetry: (() -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f).padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            onRetry?.let { TextButton(onClick = it) { Text("Retry") } }
        }
    }
}

/** The web's info icon: details live in a tooltip (tap or long-press), not in the layout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoTip(text: String, modifier: Modifier = Modifier) {
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(TooltipDefaults.rememberPlainTooltipPositionProvider(), tooltip = { PlainTooltip(Modifier.widthIn(max = 280.dp)) { Text(text) } }, state = state, modifier = modifier) {
        Icon(
            Glyph.Info, text, Modifier.size(32.dp).clip(CircleShape).clickable(onClickLabel = "More info") { scope.launch { state.show() } }.padding(7.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A titled card: the building block of every screen. */
@Composable
fun Section(title: String?, modifier: Modifier = Modifier, tip: String? = null, trailing: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                tip?.let { InfoTip(it) }
                Spacer(Modifier.weight(1f))
                trailing()
            }
            content()
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.titleLarge, fontFamily = Display, fontWeight = FontWeight.SemiBold)
}
