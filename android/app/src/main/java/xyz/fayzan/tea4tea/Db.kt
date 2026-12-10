package xyz.fayzan.tea4tea

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Duration
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ── Models (same shapes as the web's app/(app)/queries.ts) ──────────────────
data class AppInfo(val name: String, val pkg: String, val icon: String?, val category: String?, val description: String?)
data class Table(
    val id: String, val seats: Int, val filled: Int, val notes: String?, val createdAt: String, val ownerId: String,
    val app: AppInfo, val ownerName: String, val mine: Boolean, val myStatus: String?, val myStreak: String?,
    val group: String? = null, // Google Group testers join for access (supabase/008_groups.sql)
    // My sub-steps (supabase/010_steps.sql); lastSeen = last phone check that saw it installed, null = self-reported.
    val myGroup: Boolean = false, val myOptin: Boolean = false, val myLastSeen: String? = null,
    val hostTests: Int = 0, // apps the host is testing for others (supabase/014_credits.sql host_giving)
)
data class Member(
    val userId: String, val status: String, val streak: String?, val name: String, val avatar: String,
    val group: Boolean = false, val optin: Boolean = false, val lastSeen: String? = null,
)
data class TableDetail(val table: Table, val members: List<Member>, val emails: List<String>)
data class MyApp(val id: String, val app: AppInfo, val shortDescription: String?, val tables: Int)
/** [pending]: tests in progress, each +1 credit once it reaches day 14. */
/** Settings → Your stats (supabase/015_stats.sql my_stats). [weeks]: last 8, oldest first: (Monday, in, out). */
data class Stats(
    val credits: Int, val earned: Int, val bonus: Int, val spent: Int, val testsVerified: Int, val testsActive: Int,
    val tables: Int, val seats: Int, val filled: Int, val weeks: List<Triple<String, Int, Int>>,
)
data class Profile(val name: String, val credits: Int, val onboarded: Boolean, val playEmail: String?, val pending: Int = 0)
data class MyTables(val joined: List<Table>, val hosting: List<Table>)
// Chat (supabase/011_messages.sql): you can reach people you share a table with, who wrote to you, or your contacts.
data class Person(val id: String, val name: String, val avatar: String?)
/** [media]: path in the private "chat" bucket (supabase/013_media.sql); [mediaType]: "image" | "video". */
data class Msg(val id: Long, val from: String, val to: String, val body: String, val at: String, val read: Boolean, val media: String? = null, val mediaType: String? = null) {
    /** Inbox preview: the text, or "Photo" / "Video" for a file on its own. */
    val preview get() = body.ifBlank { if (mediaType == "video") "Video" else if (media != null) "Photo" else "" }
}
/** A table that ties two people: [mine] = I host it and they test; [status] is the tester's. */
data class SharedTable(val id: String, val app: AppInfo, val mine: Boolean, val status: String, val streak: String?)
data class Convo(val person: Person, val last: Msg, val unread: Int)
data class Inbox(val convos: List<Convo>, val contacts: List<Person>)
/** [urls]: signed links for the thread's files, by path. */
data class ChatThread(
    val person: Person, val messages: List<Msg>, val isContact: Boolean, val canWrite: Boolean,
    val tables: List<SharedTable>, val urls: Map<String, String>,
)

const val VERIFY_DAYS = 14
fun testingUrl(pkg: String) = "https://play.google.com/apps/testing/${URLEncoder.encode(pkg, "UTF-8")}"
/** Join page of a Google Group, from its email (name@googlegroups.com, or name@domain for Workspace groups). */
fun groupUrl(email: String): String {
    val (name, domain) = email.split('@', limit = 2)
    return if (domain == "googlegroups.com") "https://groups.google.com/g/$name" else "https://groups.google.com/a/$domain/g/$name"
}
fun listingUrl(pkg: String) = "https://play.google.com/store/apps/details?id=${URLEncoder.encode(pkg, "UTF-8")}"
fun shortDate(iso: String): String = runCatching { OffsetDateTime.parse(iso).format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)) }.getOrDefault("")
/** Days done in the current run: 0 until installed, 14 when verified. */
fun testDays(status: String, streak: String?) = when (status) { "verified" -> VERIFY_DAYS; "installed" -> minOf(daysSince(streak), VERIFY_DAYS - 1); else -> 0 }
fun daysSince(iso: String?): Int = iso?.let { runCatching { Duration.between(OffsetDateTime.parse(it), OffsetDateTime.now()).toDays().toInt() }.getOrNull() } ?: 0

/**
 * Supabase data through PostgREST with the user's own token, so the database's RLS + functions apply exactly
 * as on the web (the supabase folder's SQL). Blocking: call from a background thread.
 */
object Db {
    private const val REST = BuildConfig.SUPABASE_URL + "/rest/v1"
    private const val STORAGE = BuildConfig.SUPABASE_URL + "/storage/v1"
    const val MAX_FILE = 50L * 1024 * 1024 // the bucket's limit
    private const val TABLE_COLS = "id,seats,filled,notes,group_email,created_at,owner_id," +
        "app:apps(name,package_name,icon_url,category,description),owner:profiles!tables_owner_id_fkey(display_name)"

    private fun uid() = Auth.user?.id ?: throw HttpError(401, "Please sign in again.")

    private fun call(path: String, method: String = "GET", body: Any? = null) = authed("$REST/$path", method, body)

    private fun authed(url: String, method: String = "GET", body: Any? = null, extra: Map<String, String> = emptyMap()): Any? {
        fun send() = Http.call(url, method, Auth.headers(Auth.token()) + extra, body)
        return try {
            send()
        } catch (e: HttpError) {
            if (e.status != 401) throw e
            Auth.refresh() // token expired mid-flight: refresh once and retry
            send()
        }
    }

    private fun rows(path: String) = (call(path) as? JSONArray ?: JSONArray()).objects()
    private fun rpc(fn: String, args: JSONObject) = call("rpc/$fn", "POST", args)

    // ── Reads ──
    fun profile(): Profile {
        val p = rows("profiles?id=eq.${uid()}&select=display_name,credits,onboarded_at,play_email").firstOrNull()
            ?: throw HttpError(404, "Profile not found. Run the database setup (supabase/schema.sql).")
        val pending = rows("table_members?user_id=eq.${uid()}&status=eq.installed&select=table_id").size
        return Profile(p.str("display_name").orEmpty(), p.optInt("credits"), p.str("onboarded_at") != null, p.str("play_email"), pending)
    }

    fun stats(): Stats {
        val s = rpc("my_stats", JSONObject()) as JSONObject
        return Stats(
            s.optInt("credits"), s.optInt("earned"), s.optInt("bonus"), s.optInt("spent"), s.optInt("tests_verified"), s.optInt("tests_active"),
            s.optInt("tables"), s.optInt("seats"), s.optInt("filled"),
            (s.optJSONArray("weeks") ?: JSONArray()).objects().map { Triple(it.getString("week"), it.optInt("in"), it.optInt("out")) },
        )
    }

    /** Newest 100 tables + my membership status on each. */
    fun tables(): List<Table> {
        val me = uid()
        val status = rows("table_members?user_id=eq.$me&select=table_id,status,streak_start")
            .associateBy { it.getString("table_id") }
        val gives = (rpc("host_giving", JSONObject()) as? JSONArray ?: JSONArray()).objects().associate { it.getString("user_id") to it.optInt("tests") }
        return rows("tables?select=$TABLE_COLS&order=created_at.desc&limit=100").map {
            val m = status[it.getString("id")]
            table(it, me, m?.str("status"), m?.str("streak_start")).copy(hostTests = gives[it.getString("owner_id")] ?: 0)
        }
    }

    fun table(id: String): TableDetail? {
        val me = uid()
        val t = rows("tables?id=eq.$id&select=$TABLE_COLS").firstOrNull() ?: return null
        val mine = t.getString("owner_id") == me
        val my = rows("table_members?table_id=eq.$id&user_id=eq.$me&select=status,streak_start,last_seen,group_at,optin_at").firstOrNull()
        val members = if (!mine) emptyList() else
            rows("table_members?table_id=eq.$id&select=user_id,status,streak_start,last_seen,group_at,optin_at,profile:profiles(display_name,avatar_url)&order=joined_at").map {
                val p = it.optJSONObject("profile") ?: JSONObject()
                Member(
                    it.getString("user_id"), it.getString("status"), it.str("streak_start"), p.str("display_name").orEmpty(), p.str("avatar_url").orEmpty(),
                    it.str("group_at") != null, it.str("optin_at") != null, it.str("last_seen"),
                )
            }
        val emails = if (!mine) emptyList() else
            (rpc("tester_emails", JSONObject().put("p_table", id)) as? JSONArray)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val table = table(t, me, my?.str("status"), my?.str("streak_start"))
            .copy(myGroup = my?.str("group_at") != null, myOptin = my?.str("optin_at") != null, myLastSeen = my?.str("last_seen"))
        return TableDetail(table, members, emails)
    }

    fun myTables(): MyTables {
        val me = uid()
        val joined = rows("table_members?user_id=eq.$me&select=status,streak_start,table:tables($TABLE_COLS)&order=joined_at.desc")
            .mapNotNull { m -> m.optJSONObject("table")?.let { table(it, me, m.str("status"), m.str("streak_start")) } }
        val hosting = rows("tables?owner_id=eq.$me&select=$TABLE_COLS&order=created_at.desc").map { table(it, me, null, null) }
        return MyTables(joined, hosting)
    }

    fun myApps(): List<MyApp> = rows("apps?owner_id=eq.${uid()}&select=id,name,package_name,icon_url,short_description,category,tables(count)&order=created_at")
        .map {
            val count = it.optJSONArray("tables")?.optJSONObject(0)?.optInt("count") ?: 0
            MyApp(it.getString("id"), appInfo(it), it.str("short_description"), count)
        }

    // ── Writes (credit/seat rules live in the database functions) ──
    /** The newest tea4tea table with a free seat that isn't mine, or null: new users start by testing tea4tea itself. */
    fun tea4teaTable(): Pair<String, AppInfo>? {
        val me = uid()
        return rows("tables?select=id,seats,filled,owner_id,app:apps!inner(name,package_name,icon_url,category)" +
            "&app.package_name=eq.${BuildConfig.APPLICATION_ID}&order=created_at.desc&limit=5")
            .firstOrNull { it.getString("owner_id") != me && it.optInt("filled") < it.optInt("seats") }
            ?.let { t ->
                val a = t.getJSONObject("app")
                t.getString("id") to AppInfo(a.getString("name"), a.getString("package_name"), a.str("icon_url"), a.str("category"), null)
            }
    }

    fun join(tableId: String) { rpc("join_table", JSONObject().put("p_table", tableId)) }

    fun createTable(appId: String, seats: Int, notes: String): String =
        rpc("create_table", JSONObject().put("p_app", appId).put("p_seats", seats).put("p_notes", notes)) as? String
            ?: throw HttpError(500, "The table was created but tea4tea didn’t return it. Check Hosting.")

    fun leave(tableId: String) { rpc("leave_table", JSONObject().put("p_table", tableId)) }
    /** Returns the credits refunded (seats nobody took). */
    fun deleteTable(tableId: String) = (rpc("delete_table", JSONObject().put("p_table", tableId)) as? Number)?.toInt() ?: 0

    /** Host names a Google Group (email or groups.google.com link; the database normalizes it); blank clears it. */
    fun setGroup(tableId: String, group: String) { rpc("set_table_group", JSONObject().put("p_table", tableId).put("p_group", group)) }
    /** Tester ticks a sub-step of getting access: group | optin | install (supabase/010_steps.sql). */
    fun setStep(tableId: String, step: String, done: Boolean) { rpc("set_step", JSONObject().put("p_table", tableId).put("p_step", step).put("p_done", done)) }
    /** 14 days after a self-reported install: verified, +1 credit. */
    fun claimCredit(tableId: String) { rpc("claim_credit", JSONObject().put("p_table", tableId)) }
    fun reject(tableId: String, userId: String) { rpc("reject_member", JSONObject().put("p_table", tableId).put("p_user", userId)) }

    fun setName(name: String) {
        call("profiles?id=eq.${uid()}", "PATCH", JSONObject().put("display_name", name))
        Auth.updateUser(JSONObject().put("data", JSONObject().put("display_name", name)))
    }

    // ── Chat ──
    private fun msg(o: JSONObject) = Msg(
        o.getLong("id"), o.getString("sender_id"), o.getString("recipient_id"), o.getString("body"), o.getString("created_at"), !o.isNull("read_at"),
        o.optString("media_path").takeIf { !o.isNull("media_path") && it.isNotEmpty() }, o.optString("media_type").takeIf { !o.isNull("media_type") && it.isNotEmpty() },
    )

    // Signed links last a day; kept for the app's lifetime so images don't reload on every poll.
    // ponytail: a process alive for over a day shows expired links until restarted; re-sign on 400 if that shows up.
    private val signed = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun sign(paths: Collection<String>): Map<String, String> {
        val todo = paths.filter { !signed.containsKey(it) }.distinct()
        if (todo.isNotEmpty()) (authed("$STORAGE/object/sign/chat", "POST", JSONObject().put("expiresIn", 86_400).put("paths", JSONArray(todo))) as? JSONArray)
            ?.objects()?.forEach { o -> o.str("signedURL")?.let { signed[o.getString("path")] = STORAGE + it } }
        return paths.mapNotNull { p -> signed[p]?.let { p to it } }.toMap()
    }

    private const val SHARED = "status,streak_start,table:tables!inner(id,owner_id,app:apps(name,package_name,icon_url,category))"
    private fun shared(rows: List<JSONObject>, mine: Boolean) = rows.map {
        val t = it.getJSONObject("table"); val a = t.getJSONObject("app")
        SharedTable(t.getString("id"), AppInfo(a.getString("name"), a.getString("package_name"), a.str("icon_url"), a.str("category"), null), mine, it.getString("status"), it.str("streak_start"))
    }
    private fun people(ids: Collection<String>): Map<String, Person> = if (ids.isEmpty()) emptyMap() else
        rows("profiles?id=in.(${ids.joinToString(",")})&select=id,display_name,avatar_url")
            .associate { it.getString("id") to Person(it.getString("id"), it.str("display_name") ?: "Someone", it.str("avatar_url")) }

    fun person(id: String) = people(listOf(id))[id] ?: Person(id, "Someone", null)

    /** Unread messages to me after [since] (ISO time; all when null), oldest first: the background notification check. */
    fun unreadSince(since: String?): List<Msg> =
        rows("messages?recipient_id=eq.${uid()}&read_at=is.null&order=created_at&limit=100&select=*" +
            (since?.let { "&created_at=gt.${URLEncoder.encode(it, "UTF-8")}" } ?: "")).map(::msg)

    /** Unread messages to me (capped at 100; the badge shows 99+). */
    fun unread(): Int = rows("messages?recipient_id=eq.${uid()}&read_at=is.null&select=id&limit=100").size

    // ponytail: groups my latest 500 messages here; a SQL view when inboxes get that big.
    fun inbox(): Inbox {
        val me = uid()
        val convos = LinkedHashMap<String, Pair<Msg, Int>>()
        rows("messages?select=*&order=created_at.desc&limit=500").map(::msg).forEach { m ->
            val other = if (m.from == me) m.to else m.from
            val (last, n) = convos[other] ?: (m to 0)
            convos[other] = last to n + if (m.to == me && !m.read) 1 else 0
        }
        val contactIds = rows("contacts?select=contact_id&order=created_at").map { it.getString("contact_id") }
        val byId = people(convos.keys + contactIds)
        fun person(id: String) = byId[id] ?: Person(id, "Someone", null)
        return Inbox(convos.map { (id, v) -> Convo(person(id), v.first, v.second) }, contactIds.map(::person))
    }

    /** One conversation, oldest first; marks what they sent me as read. */
    fun thread(other: String): ChatThread {
        val me = uid()
        val messages = rows("messages?select=*&or=(and(sender_id.eq.$me,recipient_id.eq.$other),and(sender_id.eq.$other,recipient_id.eq.$me))&order=created_at.desc&limit=200")
            .map(::msg).reversed()
        if (messages.any { it.to == me && !it.read })
            call("messages?sender_id=eq.$other&recipient_id=eq.$me&read_at=is.null", "PATCH", JSONObject().put("read_at", OffsetDateTime.now().toString()))
        val isContact = rows("contacts?contact_id=eq.$other&select=contact_id").isNotEmpty()
        val related = rpc("related", JSONObject().put("p_other", other)) == true
        // Tables that tie you: yours they joined, and theirs you joined (RLS shows both).
        val tables = shared(rows("table_members?select=$SHARED&user_id=eq.$other&table.owner_id=eq.$me"), true) +
            shared(rows("table_members?select=$SHARED&user_id=eq.$me&table.owner_id=eq.$other"), false)
        return ChatThread(
            people(listOf(other))[other] ?: Person(other, "Someone", null), messages, isContact, isContact || related,
            tables, sign(messages.mapNotNull { it.media }),
        )
    }

    /** Text, a photo/video ([file] bytes + MIME type), or both. The file uploads first; if the message then fails it's removed. */
    fun send(to: String, body: String, file: Pair<ByteArray, String>? = null) {
        var path: String? = null
        try {
            val msg = JSONObject().put("recipient_id", to).put("body", body.trim().take(2000))
            if (file != null) {
                val (bytes, mime) = file
                val kind = if (mime.startsWith("video/")) "video" else "image"
                val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: if (kind == "video") "mp4" else "jpg"
                path = "${uid()}/$to/${java.util.UUID.randomUUID()}.$ext"
                authed("$STORAGE/object/chat/$path", "POST", bytes, mapOf("Content-Type" to mime))
                msg.put("media_path", path).put("media_type", kind)
            }
            call("messages", "POST", msg)
        } catch (e: HttpError) {
            path?.let { p -> runCatching { authed("$STORAGE/object/chat/$p", "DELETE") } } // no orphan file
            val refused = e.code == "42501" || e.status == 403 || "row-level security" in (e.message ?: "") // storage says 400 + RLS
            throw if (refused) HttpError(403, "You can only message people you share a table with.") else e
        }
    }

    fun setContact(id: String, add: Boolean) {
        if (add) call("contacts", "POST", JSONObject().put("user_id", uid()).put("contact_id", id))
        else call("contacts?user_id=eq.${uid()}&contact_id=eq.$id", "DELETE")
    }

    fun setPlayEmail(email: String?) { call("profiles?id=eq.${uid()}", "PATCH", JSONObject().put("play_email", email ?: JSONObject.NULL)) }
    fun finishOnboarding() { call("profiles?id=eq.${uid()}", "PATCH", JSONObject().put("onboarded_at", OffsetDateTime.now().toString())) }
    fun setCategory(appId: String, category: String) { call("apps?id=eq.$appId", "PATCH", JSONObject().put("category", category)) }

    /** Deletes the app and its tables; returns the credits refunded. */
    fun deleteApp(appId: String) = (rpc("delete_app", JSONObject().put("p_app", appId)) as? Number)?.toInt() ?: 0

    // ── Parsing ──
    private fun appInfo(a: JSONObject) = AppInfo(
        a.str("name").orEmpty(), a.str("package_name").orEmpty(), a.str("icon_url"), a.str("category"), a.str("description"),
    )

    private fun table(t: JSONObject, me: String, status: String?, streak: String?) = Table(
        id = t.getString("id"),
        seats = t.optInt("seats"),
        filled = t.optInt("filled"),
        notes = t.str("notes"),
        createdAt = t.str("created_at").orEmpty(),
        ownerId = t.getString("owner_id"),
        app = appInfo(t.optJSONObject("app") ?: JSONObject()),
        ownerName = t.optJSONObject("owner")?.str("display_name").orEmpty(),
        mine = t.getString("owner_id") == me,
        myStatus = status,
        myStreak = streak,
        group = t.str("group_email"),
    )
}
