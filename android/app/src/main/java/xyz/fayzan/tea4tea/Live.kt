package xyz.fayzan.tea4tea

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import xyz.fayzan.tea4tea.ui.Bus
import xyz.fayzan.tea4tea.ui.Nav
import xyz.fayzan.tea4tea.ui.Route
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.net.Socket
import java.net.URI
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.random.Random

/**
 * Supabase Realtime while the app is open: the same "chat:<me>" channel as the website (messages to me, mine from
 * other devices, read receipts). Each change refreshes the chat screens and the badge; a message for a chat you're
 * not looking at becomes a notification. Reconnects with backoff and resyncs on every (re)join, so a dropped
 * socket misses nothing. While it's up the chat screens stop polling.
 * ponytail: plain WebSocket over SSLSocket (text frames, ping/pong) to avoid adding OkHttp for one socket.
 */
object Live {
    @Volatile var connected = false
        private set
    @Volatile private var thread: Thread? = null
    @Volatile private var ws: Ws? = null
    private val main = Handler(Looper.getMainLooper())

    fun start(c: Context) {
        if (Auth.user == null || thread?.isAlive == true) return
        thread = Thread { loop(c.applicationContext) }.apply { isDaemon = true; start() }
    }

    fun stop() {
        thread?.interrupt(); thread = null
        runCatching { ws?.close() } // unblocks the read
        connected = false
    }

    private fun loop(c: Context) {
        var wait = 1_000L
        while (!Thread.currentThread().isInterrupted) {
            val me = Auth.user?.id ?: return
            try {
                val url = BuildConfig.SUPABASE_URL.replaceFirst("http", "ws") + "/realtime/v1/websocket?apikey=${BuildConfig.SUPABASE_KEY}&vsn=1.0.0"
                Ws(URI(url)).use { socket ->
                    ws = socket
                    val topic = "realtime:chat:$me"
                    var token = Auth.token()
                    fun change(event: String, filter: String) = JSONObject().put("event", event).put("schema", "public").put("table", "messages").put("filter", filter)
                    val config = JSONObject().put("postgres_changes", JSONArray()
                        .put(change("INSERT", "recipient_id=eq.$me")).put(change("INSERT", "sender_id=eq.$me")).put(change("UPDATE", "sender_id=eq.$me")))
                    socket.send(msg(topic, "phx_join", JSONObject().put("config", config).put("access_token", token), "1"))
                    // Phoenix wants a heartbeat every 30s; the token goes along when it was refreshed, so the channel outlives it.
                    val beat = Thread {
                        try {
                            var ref = 2
                            while (true) {
                                Thread.sleep(25_000)
                                socket.send(msg("phoenix", "heartbeat", JSONObject(), "${ref++}"))
                                Auth.token().takeIf { it != token }?.let { token = it; socket.send(msg(topic, "access_token", JSONObject().put("access_token", it), "${ref++}")) }
                            }
                        } catch (_: Exception) { runCatching { socket.close() } }
                    }.apply { isDaemon = true; start() }
                    try {
                        while (true) {
                            val m = JSONObject(socket.read())
                            val p = m.optJSONObject("payload") ?: JSONObject()
                            when (m.optString("event")) {
                                "phx_reply" -> if (m.optString("ref") == "1") {
                                    if (p.optString("status") != "ok") throw IOException("join refused: $p")
                                    connected = true; wait = 1_000L
                                    main.post { Bus.poll() } // catch up on anything sent while we were away
                                }
                                "phx_error", "phx_close" -> throw IOException(m.optString("event"))
                                "system" -> if (p.optString("status") == "error") throw IOException(p.optString("message"))
                                "postgres_changes" -> {
                                    val data = p.optJSONObject("data") ?: continue
                                    main.post { Bus.poll() }
                                    val r = data.optJSONObject("record") ?: continue
                                    if (data.optString("type") == "INSERT" && r.optString("recipient_id") == me) Notify.message(c, r)
                                }
                            }
                        }
                    } finally { beat.interrupt() }
                }
            } catch (_: Exception) {
            } finally { connected = false; ws = null }
            try { Thread.sleep(wait) } catch (_: InterruptedException) { return }
            wait = minOf(wait * 2, 30_000L)
        }
    }

    private fun msg(topic: String, event: String, payload: JSONObject, ref: String) =
        JSONObject().put("topic", topic).put("event", event).put("payload", payload).put("ref", ref).put("join_ref", "1").toString()

    /** Minimal RFC 6455 client: masked text frames out; text (with continuations), ping and close in. */
    private class Ws(uri: URI) : Closeable {
        // Raw SSLSockets skip the hostname check that HttpsURLConnection does: turn it on, the token goes over this socket.
        private val s: Socket = (SSLSocketFactory.getDefault().createSocket(uri.host, if (uri.port > 0) uri.port else 443) as SSLSocket).apply {
            sslParameters = sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            startHandshake()
        }
        private val inp = DataInputStream(s.getInputStream().buffered())
        private val out = s.getOutputStream()

        init {
            s.soTimeout = 70_000 // the server answers every heartbeat: this long without a byte means the link is dead
            val key = Base64.encodeToString(Random.nextBytes(16), Base64.NO_WRAP)
            out.write("GET ${uri.rawPath}?${uri.rawQuery} HTTP/1.1\r\nHost: ${uri.host}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n".toByteArray())
            out.flush()
            val status = line()
            if (!status.startsWith("HTTP/1.1 101")) throw IOException(status)
            while (line().isNotEmpty()) Unit // skip the response headers
        }

        private fun line(): String {
            val b = StringBuilder()
            while (true) {
                val c = inp.read()
                if (c < 0) throw EOFException()
                if (c == '\n'.code) return b.toString().trimEnd('\r')
                b.append(c.toChar())
            }
        }

        fun send(text: String) = frame(0x1, text.toByteArray())

        @Synchronized
        private fun frame(op: Int, p: ByteArray) {
            val f = ByteArrayOutputStream(p.size + 14)
            f.write(0x80 or op)
            when {
                p.size < 126 -> f.write(0x80 or p.size)
                p.size < 65_536 -> { f.write(0x80 or 126); f.write(p.size shr 8); f.write(p.size and 0xff) }
                else -> { f.write(0x80 or 127); for (i in 7 downTo 0) f.write(((p.size.toLong() shr (8 * i)) and 0xff).toInt()) }
            }
            val mask = Random.nextBytes(4)
            f.write(mask)
            for (i in p.indices) f.write(p[i].toInt() xor mask[i % 4].toInt())
            out.write(f.toByteArray()); out.flush()
        }

        /** The next text message. */
        fun read(): String {
            val msg = ByteArrayOutputStream()
            while (true) {
                val b0 = inp.readUnsignedByte()
                val b1 = inp.readUnsignedByte()
                val len = when (val n = b1 and 0x7f) { 126 -> inp.readUnsignedShort().toLong(); 127 -> inp.readLong(); else -> n.toLong() }
                val p = ByteArray(len.toInt()).also { inp.readFully(it) }
                when (b0 and 0x0f) {
                    0x8 -> throw EOFException("closed by server")
                    0x9 -> frame(0xA, p) // pong
                    0x0, 0x1 -> { msg.write(p); if (b0 and 0x80 != 0) return msg.toString("UTF-8") }
                }
            }
        }

        override fun close() = s.close()
    }
}

/** Message notifications: one per person (a newer message replaces it); tapping opens that chat. */
object Notify {
    private const val CHANNEL = "messages"

    private fun prefs(c: Context) = c.getSharedPreferences("notify", Context.MODE_PRIVATE)

    /** Newest message time already notified, so the background check doesn't repeat what Live showed. */
    fun since(c: Context): String? = prefs(c).getString("since", null)
    fun seen(c: Context, at: String) { if (at > (since(c) ?: "")) prefs(c).edit().putString("since", at).apply() }

    /** A message that just arrived over Realtime: skipped when that chat is on screen. */
    fun message(c: Context, r: JSONObject) {
        val from = r.optString("sender_id")
        seen(c, r.optString("created_at"))
        if (Bus.foreground && Nav.top == Route.Chat(from)) return
        val m = Msg(0, from, "", r.optString("body"), "", false, r.optString("media_path").takeIf { !r.isNull("media_path") }, r.optString("media_type").takeIf { !r.isNull("media_type") })
        val name = runCatching { Db.person(from).name }.getOrDefault("New message")
        post(c, from, name, m.preview, 1)
    }

    fun post(c: Context, from: String, name: String, text: String, count: Int) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Messages", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            c, from.hashCode(), Intent(c, MainActivity::class.java).putExtra("chat", from).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = android.app.Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_chat)
            .setContentTitle(name)
            .setContentText(if (count > 1) "$count new messages · $text" else text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setCategory(android.app.Notification.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(from, 1, n)
    }

    fun clear(c: Context, from: String) = c.getSystemService(NotificationManager::class.java).cancel(from, 1)
}
