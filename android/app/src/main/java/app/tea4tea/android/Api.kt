package app.tea4tea.android

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

data class CheckRow(val app: String, val status: String, val days: Int)
data class PlayStatus(val connected: Boolean, val email: String?, val since: String?)
data class PlayApp(val pkg: String, val name: String, val icon: String?, val state: String) // state: new | mine | taken

/**
 * tea4tea's own server (Next.js /api): this phone's test verification + Google Play import.
 * Blocking: call from a background thread.
 */
object Api {
    private lateinit var prefs: SharedPreferences

    fun init(c: Context) {
        prefs = c.getSharedPreferences("device", Context.MODE_PRIVATE)
    }

    /** Debug builds can point at a dev server (Settings → Developer); release builds always use SERVER_URL. */
    var server: String
        get() = (if (BuildConfig.DEV) prefs.getString("server", null) else null) ?: BuildConfig.SERVER_URL
        set(v) { prefs.edit().putString("server", v.trim().trimEnd('/')).apply() }

    // ── Test verification on this phone ─────────────────────────────────────
    val verifying get() = prefs.getString("token", null) != null
    /** The account this phone verifies for (a different sign-in re-links it). */
    fun linkedTo(userId: String) = prefs.getString("owner", null) == userId
    /** The user's choice; on by default so tests verify without setup. */
    val wanted get() = prefs.getBoolean("wanted", true)
    fun lastCheck() = prefs.getLong("checked", 0L)
    fun cachedRows(): List<CheckRow> = parseRows(JSONArray(prefs.getString("rows", "[]")))

    /** Register this phone for the signed-in user (needs the server). */
    fun enable(c: Context) {
        prefs.edit().putBoolean("wanted", true).apply()
        if (verifying) return
        val name = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val r = Http.call("$server/api/device/register", "POST", Auth.headers(Auth.token()), JSONObject().put("name", name)) as JSONObject
        prefs.edit().putString("token", r.getString("token")).putString("owner", Auth.user?.id).commit()
        CheckInJob.ensureScheduled(c)
        runCatching { checkIn(c) }
    }

    /** Stop verifying here: forget the device on the server too (best effort). */
    fun disable(c: Context, keepWanted: Boolean = false) {
        prefs.getString("token", null)?.let { t -> runCatching { Http.call("$server/api/device/checkin", "DELETE", mapOf("Authorization" to "Bearer $t")) } }
        prefs.edit().remove("token").remove("owner").remove("rows").remove("checked").putBoolean("wanted", keepWanted && wanted).commit()
        CheckInJob.cancel(c)
    }

    /**
     * Ask which apps to look for, check only those, report back. Never sends the rest of the phone's apps.
     * Synchronized: the background job and the screen can't overlap.
     */
    @Synchronized
    fun checkIn(c: Context): List<CheckRow> {
        val token = prefs.getString("token", null) ?: throw HttpError(401, "This phone isn’t verifying tests. Turn it on in Settings.")
        val auth = mapOf("Authorization" to "Bearer $token")
        try {
            val packages = (Http.call("$server/api/device/checkin", "GET", auth) as JSONObject).getJSONArray("packages")
            val installed = JSONArray()
            for (i in 0 until packages.length()) packages.getString(i).let { if (installedFromPlay(c, it)) installed.put(it) }
            val tables = (Http.call("$server/api/device/checkin", "POST", auth, JSONObject().put("installed", installed)) as JSONObject).getJSONArray("tables")
            prefs.edit().putString("rows", tables.toString()).putLong("checked", System.currentTimeMillis()).apply()
            return parseRows(tables)
        } catch (e: HttpError) {
            if (e.status == 401) { // removed on the web: forget it; the app re-registers while signed in
                prefs.edit().remove("token").commit()
                CheckInJob.cancel(c)
            }
            throw e
        }
    }

    /** Installed, and by the Play Store (a closed-test install from Play proves the tester opted in). */
    fun installedFromPlay(c: Context, pkg: String): Boolean = try {
        val pm = c.packageManager
        @Suppress("DEPRECATION") pm.getPackageInfo(pkg, 0)
        val installer = if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
        installer == "com.android.vending"
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun parseRows(a: JSONArray) = a.objects().map { CheckRow(it.str("app_name") ?: "App", it.str("status").orEmpty(), it.optInt("days")) }

    // ── Google Play import (connecting happens once on the web) ─────────────
    private fun play(method: String = "GET", query: String = "", body: JSONObject? = null) =
        Http.call("$server/api/play/apps$query", method, Auth.headers(Auth.token()), body) as? JSONObject ?: JSONObject()

    fun playStatus(): PlayStatus = play().let { PlayStatus(it.optBoolean("connected"), it.str("email"), it.str("since")) }

    fun playApps(): Pair<PlayStatus, List<PlayApp>> {
        val r = play(query = "?list=1")
        val apps = r.optJSONArray("apps")?.objects()?.map {
            PlayApp(it.getString("packageName"), it.str("name") ?: it.getString("packageName"), it.str("iconUrl"), it.str("state") ?: "new")
        }.orEmpty()
        return PlayStatus(r.optBoolean("connected"), r.str("email"), r.str("since")) to apps
    }

    fun importApps(packages: List<String>) { play("POST", body = JSONObject().put("packages", JSONArray(packages))) }
    fun disconnectPlay() { play("DELETE") }
    /** One-time code from Android's Play consent (GoogleAuth.authorizePlay) → server keeps the refresh token. */
    fun connectPlayCode(code: String) { play("PUT", body = JSONObject().put("code", code)) }
    fun deleteAccount() { Http.call("$server/api/account", "DELETE", Auth.headers(Auth.token())) }
    fun webPage(path: String) = "$server$path"
    fun connectPlayFromSignIn(access: String, refresh: String) {
        if (access.isNotEmpty() && refresh.isNotEmpty()) play("PUT", body = JSONObject().put("access_token", access).put("refresh_token", refresh))
    }
    fun connectUrl() = "$server/settings#play"
}
