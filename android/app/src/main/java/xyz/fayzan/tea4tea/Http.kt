package xyz.fayzan.tea4tea

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** HTTP failure with the server's own message (Supabase, PostgREST or tea4tea). status 0 = couldn't connect. */
class HttpError(val status: Int, message: String, val code: String? = null) : IOException(message)

/** Tiny JSON-over-HTTP helper on HttpURLConnection. Blocking: call from a background thread. */
object Http {
    fun call(url: String, method: String = "GET", headers: Map<String, String> = emptyMap(), body: Any? = null): Any? {
        val target = URL(url)
        val conn = target.openConnection() as HttpURLConnection
        try {
            val status = try {
                conn.requestMethod = method // Android's implementation supports PATCH
                conn.connectTimeout = 15_000
                conn.readTimeout = 45_000 // Play imports fetch store details per app
                conn.useCaches = false
                conn.setRequestProperty("Accept", "application/json")
                headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
                if (body is ByteArray) { // a file upload; its Content-Type comes in [headers]
                    conn.doOutput = true
                    conn.setFixedLengthStreamingMode(body.size)
                    conn.outputStream.use { it.write(body) }
                } else if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                conn.responseCode
            } catch (e: IOException) {
                throw HttpError(0, "Can’t reach ${target.host}. Check your connection.")
            }
            val text = runCatching {
                (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }
            }.getOrNull().orEmpty().trim()
            val parsed: Any? = runCatching {
                when {
                    text.startsWith("{") -> JSONObject(text)
                    text.startsWith("[") -> JSONArray(text)
                    text.startsWith("\"") -> JSONArray("[$text]").getString(0) // scalar, e.g. an RPC returning a uuid
                    text == "true" || text == "false" -> text.toBoolean() // an RPC returning a boolean
                    else -> null
                }
            }.getOrNull()
            if (status !in 200..299) {
                val o = parsed as? JSONObject
                val message = listOf("error_description", "msg", "message", "error")
                    .firstNotNullOfOrNull { k -> o?.str(k)?.takeIf { it.isNotBlank() } }
                throw HttpError(status, message ?: "Something went wrong ($status). Try again.", o?.str("code") ?: o?.str("error_code"))
            }
            return parsed
        } finally {
            conn.disconnect()
        }
    }
}

/** org.json returns "null" for JSON null in optString; this returns a real null. */
fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key)

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
