package app.tea4tea.android

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

data class User(val id: String, val email: String, val name: String, val picture: String, val provider: String)

/**
 * Supabase Auth over its REST API (same accounts as the website): email/password, sign-up, and Google via
 * the browser with PKCE (Supabase redirects back to tea4tea://auth?code=…). Tokens live in private app storage.
 */
object Auth {
    private const val BASE = BuildConfig.SUPABASE_URL + "/auth/v1"
    const val REDIRECT = "tea4tea://auth"
    private lateinit var prefs: SharedPreferences

    /** Signed-in user, observable from Compose. */
    var user by mutableStateOf<User?>(null)
        private set

    fun init(c: Context) {
        prefs = c.getSharedPreferences("session", Context.MODE_PRIVATE)
        user = prefs.getString("user", null)?.let { runCatching { parseUser(JSONObject(it)) }.getOrNull() }
    }

    fun headers(token: String? = null) = buildMap {
        put("apikey", BuildConfig.SUPABASE_KEY)
        token?.let { put("Authorization", "Bearer $it") }
    }

    fun signIn(email: String, password: String) = save(
        Http.call("$BASE/token?grant_type=password", "POST", headers(), JSONObject().put("email", email.trim()).put("password", password)) as JSONObject,
    )

    /** true = signed in; false = Supabase wants the email confirmed first. */
    fun signUp(name: String, email: String, password: String): Boolean {
        val body = JSONObject().put("email", email.trim()).put("password", password).put("data", JSONObject().put("display_name", name.trim()))
        val r = Http.call("$BASE/signup", "POST", headers(), body) as JSONObject
        if (!r.has("access_token")) return false
        save(r)
        return true
    }

    private const val PLAY_SCOPES = "https://www.googleapis.com/auth/playdeveloperreporting https://www.googleapis.com/auth/androidpublisher"

    /** Browser URL for Google sign-in. Remembers the PKCE verifier for [exchange]. */
    fun googleUrl(): String {
        val verifier = Base64.encodeToString(ByteArray(48).also { SecureRandom().nextBytes(it) }, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        prefs.edit().putString("pkce", verifier).commit()
        val challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        // Also asks for Google Play access (same scopes as the website's sign-in), so there's no separate Connect step.
        return "$BASE/authorize?provider=google&redirect_to=${URLEncoder.encode(REDIRECT, "UTF-8")}&code_challenge=$challenge&code_challenge_method=s256" +
            "&scopes=${URLEncoder.encode(PLAY_SCOPES, "UTF-8")}&access_type=offline"
    }

    /** Native Google sign-in: the ID token from Android's account sheet (see GoogleAuth). */
    fun signInWithIdToken(idToken: String, nonce: String) {
        save(Http.call("$BASE/token?grant_type=id_token", "POST", headers(),
            JSONObject().put("provider", "google").put("id_token", idToken).put("nonce", nonce)) as JSONObject)
    }

    fun exchange(code: String) {
        val verifier = prefs.getString("pkce", null) ?: throw HttpError(400, "That sign-in expired. Please try again.")
        val session = Http.call("$BASE/token?grant_type=pkce", "POST", headers(), JSONObject().put("auth_code", code).put("code_verifier", verifier)) as JSONObject
        save(session)
        prefs.edit().remove("pkce").apply()
        // Hand Google's offline token to the server as the Play connection (best effort: sign-in already worked).
        runCatching { Api.connectPlayFromSignIn(session.optString("provider_token"), session.optString("provider_refresh_token")) }
    }

    /** A valid access token, refreshed a minute before it expires. */
    @Synchronized
    fun token(): String {
        if (System.currentTimeMillis() / 1000 > prefs.getLong("expires_at", 0) - 60) refresh()
        return prefs.getString("access", null) ?: throw HttpError(401, "Please sign in again.")
    }

    @Synchronized
    fun refresh() {
        val rt = prefs.getString("refresh", null) ?: throw HttpError(401, "Please sign in again.")
        try {
            save(Http.call("$BASE/token?grant_type=refresh_token", "POST", headers(), JSONObject().put("refresh_token", rt)) as JSONObject)
        } catch (e: HttpError) {
            if (e.status in 400..499) { // refresh token revoked or used up: the session is over
                clear()
                throw HttpError(401, "Your session ended. Please sign in again.")
            }
            throw e
        }
    }

    /** Update auth metadata or password, then refresh so the token carries the change. */
    fun updateUser(changes: JSONObject) {
        Http.call("$BASE/user", "PUT", headers(token()), changes)
        refresh()
    }

    fun signOut() {
        runCatching { Http.call("$BASE/logout", "POST", headers(token())) }
        clear()
    }

    private fun save(r: JSONObject) {
        val now = System.currentTimeMillis() / 1000
        val u = r.getJSONObject("user")
        prefs.edit()
            .putString("access", r.getString("access_token"))
            .putString("refresh", r.getString("refresh_token"))
            .putLong("expires_at", r.optLong("expires_at", now + r.optLong("expires_in", 3600)))
            .putString("user", u.toString())
            .commit()
        user = parseUser(u)
    }

    private fun clear() {
        prefs.edit().clear().commit()
        user = null
    }

    private fun parseUser(u: JSONObject): User {
        val meta = u.optJSONObject("user_metadata") ?: JSONObject()
        val email = u.str("email").orEmpty()
        val name = listOf("display_name", "full_name", "name").firstNotNullOfOrNull { meta.str(it)?.takeIf(String::isNotBlank) } ?: email
        val picture = meta.str("avatar_url") ?: meta.str("picture") ?: ""
        val provider = u.optJSONObject("app_metadata")?.str("provider") ?: "email"
        return User(u.getString("id"), email, name, picture, provider)
    }
}
