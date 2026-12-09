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
)
data class Member(val userId: String, val status: String, val streak: String?, val name: String, val avatar: String)
data class TableDetail(val table: Table, val members: List<Member>, val emails: List<String>)
data class MyApp(val id: String, val app: AppInfo, val shortDescription: String?, val tables: Int)
data class Profile(val name: String, val credits: Int, val onboarded: Boolean, val playEmail: String?)
data class MyTables(val joined: List<Table>, val hosting: List<Table>)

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
    private const val TABLE_COLS = "id,seats,filled,notes,group_email,created_at,owner_id," +
        "app:apps(name,package_name,icon_url,category,description),owner:profiles!tables_owner_id_fkey(display_name)"

    private fun uid() = Auth.user?.id ?: throw HttpError(401, "Please sign in again.")

    private fun call(path: String, method: String = "GET", body: Any? = null): Any? {
        fun send() = Http.call("$REST/$path", method, Auth.headers(Auth.token()), body)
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
        return Profile(p.str("display_name").orEmpty(), p.optInt("credits"), p.str("onboarded_at") != null, p.str("play_email"))
    }

    /** Newest 100 tables + my membership status on each. */
    fun tables(): List<Table> {
        val me = uid()
        val status = rows("table_members?user_id=eq.$me&select=table_id,status,streak_start")
            .associateBy { it.getString("table_id") }
        return rows("tables?select=$TABLE_COLS&order=created_at.desc&limit=100").map {
            val m = status[it.getString("id")]
            table(it, me, m?.str("status"), m?.str("streak_start"))
        }
    }

    fun table(id: String): TableDetail? {
        val me = uid()
        val t = rows("tables?id=eq.$id&select=$TABLE_COLS").firstOrNull() ?: return null
        val mine = t.getString("owner_id") == me
        val my = rows("table_members?table_id=eq.$id&user_id=eq.$me&select=status,streak_start").firstOrNull()
        val members = if (!mine) emptyList() else
            rows("table_members?table_id=eq.$id&select=user_id,status,streak_start,profile:profiles(display_name,avatar_url)&order=joined_at").map {
                val p = it.optJSONObject("profile") ?: JSONObject()
                Member(it.getString("user_id"), it.getString("status"), it.str("streak_start"), p.str("display_name").orEmpty(), p.str("avatar_url").orEmpty())
            }
        val emails = if (!mine) emptyList() else
            (rpc("tester_emails", JSONObject().put("p_table", id)) as? JSONArray)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        return TableDetail(table(t, me, my?.str("status"), my?.str("streak_start")), members, emails)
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
    fun join(tableId: String) { rpc("join_table", JSONObject().put("p_table", tableId)) }

    fun createTable(appId: String, seats: Int, notes: String): String =
        rpc("create_table", JSONObject().put("p_app", appId).put("p_seats", seats).put("p_notes", notes)) as? String
            ?: throw HttpError(500, "The table was created but tea4tea didn’t return it. Check Hosting.")

    fun leave(tableId: String) { rpc("leave_table", JSONObject().put("p_table", tableId)) }
    /** Returns the credits refunded (seats nobody took). */
    fun deleteTable(tableId: String) = (rpc("delete_table", JSONObject().put("p_table", tableId)) as? Number)?.toInt() ?: 0

    /** Host names a Google Group (email or groups.google.com link; the database normalizes it); blank clears it. */
    fun setGroup(tableId: String, group: String) { rpc("set_table_group", JSONObject().put("p_table", tableId).put("p_group", group)) }
    fun reject(tableId: String, userId: String) { rpc("reject_member", JSONObject().put("p_table", tableId).put("p_user", userId)) }

    fun setName(name: String) {
        call("profiles?id=eq.${uid()}", "PATCH", JSONObject().put("display_name", name))
        Auth.updateUser(JSONObject().put("data", JSONObject().put("display_name", name)))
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
