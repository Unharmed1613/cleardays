package eu.cleardays.app.backup

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import org.json.JSONObject

enum class CloudService(val label: String) { KOOFR("Koofr"), GOOGLE_DRIVE("Google Drive"), DROPBOX("Dropbox") }

enum class CloudProblem {
    /** No network or a service that fails; may pass by itself. */
    UNAVAILABLE,

    /** The user has to connect again. */
    SIGNED_OUT,

    /** No room left in the cloud. */
    FULL,
}

/** The message names only a status: never a token, an address or a name. */
class CloudException(val problem: CloudProblem, detail: String = "") : Exception("$problem $detail")

/** [id] is what the service finds the file by. */
data class CloudFile(val id: String, val name: String)

/** Where one service keeps the backups. All calls block and throw [CloudException]. */
interface CloudStore {
    /** The e-mail address of the account; empty when the service names none. */
    fun account(): String
    fun list(): List<CloudFile>
    fun upload(name: String, bytes: ByteArray)
    fun download(file: CloudFile): ByteArray

    /** A file that is gone already is fine. */
    fun delete(file: CloudFile)
}

interface Tokens {
    fun current(): String

    /** After the service has refused [refused]. */
    fun renewed(refused: String): String
}

/** Requests with a token, which is renewed once when the service no longer takes it. */
class CloudClient(private val http: Http, private val tokens: Tokens) {
    /** Replies with a status in [expected] are returned like good ones. */
    fun call(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        expected: Set<Int> = emptySet(),
    ): HttpReply {
        val token = tokens.current()
        var reply = send(method, url, headers, body, token)
        if (reply.status == 401) reply = send(method, url, headers, body, tokens.renewed(token))
        if (reply.ok || reply.status in expected) return reply
        throw failure(reply)
    }

    private fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?, token: String) =
        http.reply(HttpRequest(method, url, headers + ("Authorization" to "Bearer $token"), body))
}

fun Http.reply(request: HttpRequest): HttpReply = try {
    send(request)
} catch (e: IOException) {
    throw CloudException(CloudProblem.UNAVAILABLE, e.javaClass.simpleName)
}

fun failure(reply: HttpReply): CloudException {
    val text = reply.body.decodeToString()
    val problem = when {
        reply.status == 401 -> CloudProblem.SIGNED_OUT
        reply.status == 507 || FULL.any { it in text } -> CloudProblem.FULL
        else -> CloudProblem.UNAVAILABLE
    }
    return CloudException(problem, reply.status.toString())
}

/** How Dropbox, Google and Koofr say that there is no room left. */
private val FULL = listOf("insufficient_space", "storageQuotaExceeded", "QuotaExceeded")

private val JSON = mapOf("Content-Type" to "application/json")
private const val ZIP = "application/zip"

/** Files in the folder that Dropbox gives the app. */
class DropboxStore(private val client: CloudClient) : CloudStore {
    override fun account(): String = client.call("POST", "$API/users/get_current_account").json.optString("email")

    override fun list(): List<CloudFile> {
        val files = mutableListOf<CloudFile>()
        var page = client.call("POST", "$API/files/list_folder", JSON, JSONObject().put("path", "").bytes()).json
        while (true) {
            val entries = page.getJSONArray("entries")
            for (i in 0 until entries.length()) {
                val entry = entries.getJSONObject(i)
                if (entry.optString(".tag") == "file") files += CloudFile(entry.getString("path_lower"), entry.getString("name"))
            }
            if (!page.optBoolean("has_more")) return files
            val next = JSONObject().put("cursor", page.getString("cursor")).bytes()
            page = client.call("POST", "$API/files/list_folder/continue", JSON, next).json
        }
    }

    override fun upload(name: String, bytes: ByteArray) {
        val what = JSONObject().put("path", "/$name").put("mode", "add").put("autorename", false).put("mute", true)
        val headers = mapOf("Dropbox-API-Arg" to what.toString(), "Content-Type" to "application/octet-stream")
        client.call("POST", "$CONTENT/files/upload", headers, bytes)
    }

    override fun download(file: CloudFile): ByteArray {
        val what = JSONObject().put("path", file.id)
        return client.call("POST", "$CONTENT/files/download", mapOf("Dropbox-API-Arg" to what.toString())).body
    }

    override fun delete(file: CloudFile) {
        val reply = client.call("POST", "$API/files/delete_v2", JSON, JSONObject().put("path", file.id).bytes(), setOf(409))
        if (!reply.ok && !reply.json.optString("error_summary").startsWith("path_lookup/not_found")) throw failure(reply)
    }

    private companion object {
        const val API = "https://api.dropboxapi.com/2"
        const val CONTENT = "https://content.dropboxapi.com/2"
    }
}

/** Files in the part of Google Drive that only this app sees. */
class DriveStore(private val client: CloudClient) : CloudStore {
    override fun account(): String =
        client.call("GET", "$API/about?" + query("fields" to "user(emailAddress)")).json
            .optJSONObject("user")?.optString("emailAddress").orEmpty()

    override fun list(): List<CloudFile> {
        val files = mutableListOf<CloudFile>()
        var next = ""
        do {
            val fields = arrayOf("spaces" to "appDataFolder", "pageSize" to "1000", "fields" to "nextPageToken,files(id,name)")
            val more = if (next.isEmpty()) emptyArray() else arrayOf("pageToken" to next)
            val page = client.call("GET", "$API/files?" + query(*fields, *more)).json
            val found = page.optJSONArray("files")
            for (i in 0 until (found?.length() ?: 0)) {
                val file = found!!.getJSONObject(i)
                files += CloudFile(file.getString("id"), file.getString("name"))
            }
            next = page.optString("nextPageToken")
        } while (next.isNotEmpty())
        return files
    }

    override fun upload(name: String, bytes: ByteArray) {
        val about = JSONObject().put("name", name).put("parents", org.json.JSONArray(listOf("appDataFolder"))).put("mimeType", ZIP)
        val boundary = "cleardays-" + UUID.randomUUID()
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$about\r\n".toByteArray())
            write("--$boundary\r\nContent-Type: $ZIP\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$boundary--".toByteArray())
        }.toByteArray()
        val type = mapOf("Content-Type" to "multipart/related; boundary=$boundary")
        client.call("POST", "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id", type, body)
    }

    override fun download(file: CloudFile): ByteArray = client.call("GET", "$API/files/${encoded(file.id)}?alt=media").body

    override fun delete(file: CloudFile) {
        client.call("DELETE", "$API/files/${encoded(file.id)}", expected = setOf(404))
    }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3"
    }
}

/** Files in the folder "cleardays"; Koofr has no folders that belong to an app. */
class KoofrStore(private val client: CloudClient) : CloudStore {
    /** The user's own storage, not one that is shared or linked. */
    private val mount: String by lazy {
        val places = client.call("GET", "$HOST/api/v2.1/places").json.optJSONArray("places")
        val own = (0 until (places?.length() ?: 0)).map { places!!.getJSONObject(it) }.firstOrNull { it.optBoolean("isPrimary") }
        encoded(own?.getString("id") ?: throw CloudException(CloudProblem.UNAVAILABLE, "no storage"))
    }
    private val api get() = "$HOST/api/v2.1/mounts/$mount/files"
    private val content get() = "$HOST/content/api/v2.1/mounts/$mount/files"

    override fun account(): String = client.call("GET", "$HOST/api/v2.1/user").json.optString("email")

    override fun list(): List<CloudFile> {
        val reply = client.call("GET", "$api/list?" + query("path" to FOLDER), expected = setOf(404))
        val files = if (reply.ok) reply.json.optJSONArray("files") else null
        return (0 until (files?.length() ?: 0)).map { files!!.getJSONObject(it) }
            .filter { it.optString("type") == "file" }
            .map { CloudFile("$FOLDER/${it.getString("name")}", it.getString("name")) }
    }

    override fun upload(name: String, bytes: ByteArray) {
        val boundary = "cleardays-" + UUID.randomUUID()
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$name\"\r\n".toByteArray())
            write("Content-Type: $ZIP\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val where = query(
            "path" to FOLDER, "filename" to name, "info" to "true", "autorename" to "false", "overwrite" to "false",
        )
        val type = mapOf("Content-Type" to "multipart/form-data; boundary=$boundary")
        val reply = client.call("POST", "$content/put?$where", type, body, setOf(404))
        if (reply.ok) return
        // The first backup of all. 409: the folder has come into being meanwhile.
        val folder = JSONObject().put("name", FOLDER.drop(1)).bytes()
        client.call("POST", "$api/folder?" + query("path" to "/"), JSON, folder, setOf(409))
        client.call("POST", "$content/put?$where", type, body)
    }

    override fun download(file: CloudFile): ByteArray =
        client.call("GET", "$content/get/${encoded(file.name)}?" + query("path" to file.id)).body

    override fun delete(file: CloudFile) {
        client.call("DELETE", "$api/remove?" + query("path" to file.id), expected = setOf(404))
    }

    private companion object {
        const val HOST = "https://app.koofr.net"
        const val FOLDER = "/cleardays"
    }
}

private fun JSONObject.bytes() = toString().toByteArray()
