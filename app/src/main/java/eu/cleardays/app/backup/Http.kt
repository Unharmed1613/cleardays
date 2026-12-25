package eu.cleardays.app.backup

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONException
import org.json.JSONObject

class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
)

class HttpReply(val status: Int, val body: ByteArray) {
    val ok get() = status in 200..299

    /** Empty when the body is no JSON object. */
    val json: JSONObject by lazy {
        try {
            JSONObject(body.decodeToString())
        } catch (_: JSONException) {
            JSONObject()
        }
    }
}

/** Blocks; throws [IOException] without a reply. Tests bring their own. */
fun interface Http {
    fun send(request: HttpRequest): HttpReply
}

object UrlHttp : Http {
    override fun send(request: HttpRequest): HttpReply {
        val connection = URL(request.url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.method
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.useCaches = false
            // A token must not follow a redirect to another host.
            connection.instanceFollowRedirects = false
            for ((name, value) in request.headers) connection.setRequestProperty(name, value)
            request.body?.let { body ->
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status < 400) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readLimited() ?: throw IOException("Reply too large") } ?: ByteArray(0)
            return HttpReply(status, body)
        } finally {
            connection.disconnect()
        }
    }
}

fun query(vararg fields: Pair<String, String>): String =
    fields.joinToString("&") { (name, value) -> encoded(name) + "=" + encoded(value) }

/** Also good in a path, where a plus would be a plus. */
fun encoded(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
