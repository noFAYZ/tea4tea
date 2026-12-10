package xyz.fayzan.tea4tea

import xyz.fayzan.tea4tea.ui.ChatScreen
import xyz.fayzan.tea4tea.ui.MessagesScreen
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.text.font.FontWeight
import xyz.fayzan.tea4tea.ui.Display
import xyz.fayzan.tea4tea.ui.Glyph
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import xyz.fayzan.tea4tea.ui.BottomBar
import xyz.fayzan.tea4tea.ui.Lime
import xyz.fayzan.tea4tea.ui.OnLime
import xyz.fayzan.tea4tea.ui.TopUpSheet
import androidx.compose.foundation.layout.PaddingValues
import xyz.fayzan.tea4tea.ui.TAB_ROUTES
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import xyz.fayzan.tea4tea.ui.AuthScreen
import xyz.fayzan.tea4tea.ui.Avatar
import xyz.fayzan.tea4tea.ui.Bus
import xyz.fayzan.tea4tea.ui.CreateTableScreen
import xyz.fayzan.tea4tea.ui.ErrorNote
import xyz.fayzan.tea4tea.ui.HomeScreen
import xyz.fayzan.tea4tea.ui.ImportScreen
import xyz.fayzan.tea4tea.ui.LocalSnack
import xyz.fayzan.tea4tea.ui.Nav
import xyz.fayzan.tea4tea.ui.ProfileScreen
import xyz.fayzan.tea4tea.ui.ProfileTab
import xyz.fayzan.tea4tea.ui.Route
import xyz.fayzan.tea4tea.ui.SettingsScreen
import xyz.fayzan.tea4tea.ui.TableScreen
import xyz.fayzan.tea4tea.ui.Tea4teaTheme
import xyz.fayzan.tea4tea.ui.WelcomeScreen
import xyz.fayzan.tea4tea.ui.Poll
import xyz.fayzan.tea4tea.ui.rememberLoad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Small UI preferences (theme). */
object Prefs {
    private lateinit var prefs: SharedPreferences
    private val state = mutableStateOf("system")

    /** "system" | "light" | "dark"; observable and saved. */
    var theme: String
        get() = state.value
        set(v) { state.value = v; prefs.edit().putString("theme", v).apply() }

    fun init(c: Context) {
        prefs = c.getSharedPreferences("ui", Context.MODE_PRIVATE)
        state.value = prefs.getString("theme", "system") ?: "system"
    }
}

class MainActivity : ComponentActivity() {
    /** ?code=… from Google sign-in (tea4tea://auth), handled by the composition. */
    private var authReturn by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Auth.init(applicationContext)
        Api.init(applicationContext)
        Prefs.init(applicationContext)
        enableEdgeToEdge()
        if (savedInstanceState == null) authReturn = intent
        setContent { Tea4teaTheme(Prefs.theme) { Root() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        authReturn = intent
    }

    @Composable
    private fun Root() {
        val snack = remember { SnackbarHostState() }
        val user = Auth.user
        LaunchedEffect(authReturn) {
            // A message notification was tapped: open that chat.
            authReturn?.getStringExtra("chat")?.let { id ->
                authReturn = null
                if (Auth.user != null) { Nav.tab(Route.Home); Nav.go(Route.Chat(id)) }
                return@LaunchedEffect
            }
            val uri = authReturn?.data?.takeIf { it.scheme == "tea4tea" && it.host == "auth" } ?: return@LaunchedEffect
            authReturn = null
            val error = uri.getQueryParameter("error_description")
                ?: uri.getQueryParameter("code")?.let { code -> runCatching { withContext(Dispatchers.IO) { Auth.exchange(code) } }.exceptionOrNull()?.message }
            error?.let { snack.showSnackbar(it) }
        }
        CompositionLocalProvider(LocalSnack provides snack) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                if (user == null) Box(Modifier.fillMaxSize()) {
                    AuthScreen {}
                    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(16.dp))
                } else Signed(user.id, snack)
            }
        }
    }

    /** Check on every open, e.g. coming back from Google Play after installing: the install ticks itself. */
    override fun onPause() {
        super.onPause()
        Bus.foreground = false
        Live.stop() // in the background MessageJob takes over
    }

    override fun onResume() {
        super.onResume()
        Bus.foreground = true
        Live.start(this)
        if (Api.verifying) Thread { runCatching { Api.checkIn(applicationContext) }.onSuccess { runOnUiThread { Bus.changed() } } }.start()
    }

    @Composable
    private fun Signed(userId: String, snack: SnackbarHostState) {
        val context = LocalContext.current
        val profile = rememberLoad("profile") { Db.profile() }
        // Chat goes live for this user; signing out disposes this and closes the socket.
        DisposableEffect(userId) {
            Live.start(context)
            onDispose { Live.stop() }
        }
        // Message notifications need permission on Android 13+; asked once after sign-in.
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        LaunchedEffect(userId) {
            MessageJob.ensureScheduled(context)
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Signed in = this phone verifies tests, unless the user turned it off in Settings.
        LaunchedEffect(userId) {
            withContext(Dispatchers.IO) {
                if (Api.verifying && !Api.linkedTo(userId)) Api.disable(context, keepWanted = true)
                if (Api.verifying) CheckInJob.ensureScheduled(context)
                else if (Api.wanted) runCatching { Api.enable(context) }.onSuccess { Bus.changed() }
            }
        }
        val p = profile.data
        when {
            p == null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                profile.error?.let { ErrorNote(it) { Bus.changed() } } ?: CircularProgressIndicator()
            }
            !p.onboarded -> WelcomeScreen(p.credits) { host ->
                if (host) { ProfileTab.index = 2; Nav.tab(Route.Profile); Nav.go(Route.Import) } else Nav.tab(Route.Home)
            }
            else -> Main(p.credits, p.pending, snack)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Main(credits: Int, pending: Int, snack: SnackbarHostState) {
        val route = Nav.top
        val isTab = route in TAB_ROUTES
        val canGoBack = Nav.stack.size > 1
        BackHandler(enabled = canGoBack) { Nav.back() }
        // Pinned: the bar never hides (a collapsed bar could get stuck after Back on a short page); it tints as the page scrolls.
        val bar = TopAppBarDefaults.pinnedScrollBehavior()
        var topUp by remember { mutableStateOf(false) }
        // Unread chat messages for the top bar; a slow poll keeps it fresh (chat screens poll faster).
        val unread = rememberLoad("unread", poll = true) { Db.unread() }.data ?: 0
        Poll(30_000)
        if (topUp) TopUpSheet(credits, pending) { topUp = false }
        Scaffold(
            modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
            topBar = {
                CenterAlignedTopAppBar(
                    title = { if (isTab) Brand() else Text(titleOf(route)) },
                    navigationIcon = {
                        if (canGoBack) IconButton(onClick = { Nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        else Surface(
                            onClick = { topUp = true }, Modifier.padding(start = 12.dp), shape = CircleShape,
                            color = Lime, contentColor = OnLime,
                        ) {
                            Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Glyph.Coin, "Credits", Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("$credits", fontWeight = FontWeight.Bold)
                                if (pending > 0) Text(" +$pending", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { contentDescription = "$pending pending" })
                            }
                        }
                    },
                    actions = {
                        if (route != Route.Messages && route !is Route.Chat) IconButton(onClick = { Nav.go(Route.Messages) }) {
                            BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                                Icon(Glyph.Chat, if (unread > 0) "Messages, $unread unread" else "Messages")
                            }
                        }
                        if (route != Route.Settings) IconButton(onClick = { Nav.tab(Route.Settings) }) {
                            Auth.user?.let { Avatar(it.name, it.picture, 32.dp) }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.background),
                    scrollBehavior = bar,
                )
            },
            bottomBar = { if (isTab) BottomBar(route) },
            snackbarHost = { SnackbarHost(snack) },
        ) { pad ->
            // Each screen keeps its scroll/tab state when you come back to it.
            val saved = rememberSaveableStateHolder()
            AnimatedContent(
                targetState = route,
                // Tab pages run under the see-through strip above the bottom bar (BottomBar's 18dp top).
                modifier = Modifier.padding(PaddingValues(top = pad.calculateTopPadding(), bottom = (pad.calculateBottomPadding() - if (isTab) 18.dp else 0.dp).coerceAtLeast(0.dp))).fillMaxSize(),
                transitionSpec = {
                    val d = Nav.motion
                    if (d == 0) fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    else (slideInHorizontally(tween(260)) { it * d / 6 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it * d / 10 } + fadeOut(tween(160)))
                },
                label = "screen",
            ) { r ->
                saved.SaveableStateProvider(r.toString()) {
                    when (r) {
                        Route.Home -> HomeScreen()
                        Route.Profile -> ProfileScreen()
                        is Route.Table -> TableScreen(r.id)
                        is Route.NewTable -> CreateTableScreen(r.appId, credits)
                        Route.Import -> ImportScreen()
                        Route.Settings -> SettingsScreen()
                        Route.Messages -> MessagesScreen()
                        is Route.Chat -> ChatScreen(r.userId)
                    }
                }
            }
        }
    }

    /** Same lockup as the web header: the cups logo + "tea4tea" with an accent 4. */
    @Composable
    private fun Brand() = Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), null, Modifier.height(28.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            buildAnnotatedString {
                append("tea")
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("4") }
                append("tea")
            },
            fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = (-0.4).sp,
        )
    }

    private fun titleOf(r: Route) = when (r) {
        Route.Home -> "tea4tea"
        Route.Profile -> "My apps"
        is Route.Table -> "Table"
        is Route.NewTable -> "New table"
        Route.Import -> "Add apps"
        Route.Settings -> "Settings"
        Route.Messages -> "Messages"
        is Route.Chat -> "Messages"
    }
}
