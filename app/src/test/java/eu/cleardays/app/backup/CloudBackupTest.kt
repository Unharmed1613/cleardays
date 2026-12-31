package eu.cleardays.app.backup

import android.content.Intent
import java.io.IOException
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The three services as far as cleardays uses them, with the addresses and answers of the real ones. */
private class FakeCloud : Http {
    val files = sortedMapOf<String, ByteArray>()
    val requests = mutableListOf<HttpRequest>()
    var offline = false
    var full = false
    var folder = false
    var revoked = false

    /** The only token that is good. */
    var token = "t1"
    private var issued = 1

    override fun send(request: HttpRequest): HttpReply {
        requests += request
        if (offline) throw IOException("offline")
        val url = request.url
        val path = url.substringBefore('?')
        if (path.endsWith("oauth2/token")) {
            if (revoked) return reply(400, JSONObject().put("error", "invalid_grant"))
            token = "t${++issued}"
            val json = JSONObject().put("access_token", token).put("expires_in", 3600)
            if ("authorization_code" in request.body!!.decodeToString()) json.put("refresh_token", "r1")
            return reply(200, json)
        }
        if (request.headers["Authorization"] != "Bearer $token") return reply(401)
        // Android calls a POST without a type a form, which Dropbox does not take.
        if ("dropboxapi.com" in url && request.headers["Content-Type"] == null) return reply(400)
        val arg = request.headers["Dropbox-API-Arg"]?.let(::JSONObject)
        return when {
            path.endsWith("token/revoke") -> reply(200)
            // cleardays is not allowed to ask who the user is.
            path.endsWith("get_current_account") || path.endsWith("v2.1/user") -> reply(403)
            path.endsWith("v3/about") -> reply(200, JSONObject().put("user", JSONObject().put("emailAddress", "a@example.com")))
            // Dropbox
            path.endsWith("files/list_folder") -> reply(
                200,
                JSONObject().put("has_more", false).put("entries", JSONArray(files.keys.map { JSONObject().put(".tag", "file").put("name", it).put("path_lower", "/$it") })),
            )
            path.endsWith("files/upload") -> store(arg!!.getString("path").drop(1), request.body!!)
            path.endsWith("files/download") -> HttpReply(200, files.getValue(arg!!.getString("path").drop(1)))
            path.endsWith("files/delete_v2") -> remove(JSONObject(request.body!!.decodeToString()).getString("path").drop(1))
            // Koofr
            path.endsWith("v2.1/places") -> reply(
                200,
                JSONObject().put("places", JSONArray(listOf(JSONObject().put("id", "other").put("isPrimary", false), JSONObject().put("id", "m-1").put("isPrimary", true)))),
            )
            path.endsWith("mounts/m-1/files/list") ->
                if (!folder) reply(404) else reply(200, JSONObject().put("files", JSONArray(files.keys.map { JSONObject().put("type", "file").put("name", it) })))
            path.endsWith("mounts/m-1/files/folder") -> reply(200).also { folder = true }
            path.endsWith("mounts/m-1/files/put") ->
                if (!folder) reply(404) else store(field(url, "filename"), part(request.body!!))
            "mounts/m-1/files/get/" in path -> HttpReply(200, files.getValue(path.substringAfterLast('/')))
            path.endsWith("mounts/m-1/files/remove") -> remove(field(url, "path").substringAfterLast("%2F"))
            // Google Drive, where the name serves as the id
            path.endsWith("upload/drive/v3/files") -> store(Regex(""""name":"([^"]+)"""").find(request.body!!.decodeToString())!!.groupValues[1], part(request.body, 2))
            path.endsWith("drive/v3/files") -> reply(200, JSONObject().put("files", JSONArray(files.keys.map { JSONObject().put("id", it).put("name", it) })))
            request.method == "DELETE" -> remove(path.substringAfterLast('/'))
            else -> HttpReply(200, files.getValue(path.substringAfterLast('/')))
        }
    }

    private fun store(name: String, bytes: ByteArray): HttpReply {
        if (full) return HttpReply(409, """{"error_summary":"path/insufficient_space/."}""".toByteArray())
        files[name] = bytes
        return reply(200)
    }

    private fun remove(name: String) = if (files.remove(name) != null) reply(200) else reply(404)

    private fun reply(status: Int, json: JSONObject = JSONObject()) = HttpReply(status, json.toString().toByteArray())

    private fun field(url: String, name: String) = url.substringAfter("$name=").substringBefore('&')

    /** The content of the last part, whatever bytes it has. */
    private fun part(body: ByteArray, number: Int = 1): ByteArray {
        val text = body.toString(Charsets.ISO_8859_1)
        val boundary = text.substringBefore("\r\n")
        return text.split(boundary)[number].substringAfter("\r\n\r\n").removeSuffix("\r\n").toByteArray(Charsets.ISO_8859_1)
    }
}

private class FakeSecrets(var text: String? = null) : SecretStore {
    override fun read() = text
    override fun write(text: String) {
        this.text = text
    }
}

private class FakeGoogle(private val cloud: FakeCloud) : GoogleAccess {
    override var available = true
    var signedOut = false
    val accounts = mutableListOf<String?>()
    val forgotten = mutableListOf<String>()

    override fun authorize(account: String?): GoogleGrant {
        accounts += account
        if (signedOut) throw CloudException(CloudProblem.SIGNED_OUT)
        return GoogleGrant(cloud.token, null)
    }

    override fun answer(data: Intent?) = GoogleGrant(cloud.token, null)

    override fun forget(token: String) {
        forgotten += token
    }
}

class CloudBackupTest {
    private val http = FakeCloud()
    private val google = FakeGoogle(http)
    private val secrets = FakeSecrets()
    private var now = ZonedDateTime.parse("2026-12-24T12:00:00+01:00[Europe/Berlin]")
    private val planned = mutableListOf<Duration?>()
    private var empty = false

    // Every byte there is, to see that none is lost on the way.
    private var data = ByteArray(256) { it.toByte() }
    private val source = object : BackupSource {
        override suspend fun isEmpty() = empty
        override suspend fun write() = data
    }
    private val keys = CloudKeys(koofrId = "kid", koofrSecret = "ks", dropboxKey = "dk", googleDrive = true)

    private fun cloud(secrets: SecretStore = this.secrets, keys: CloudKeys = this.keys) =
        CloudBackup(source, secrets, keys, google, "eu.cleardays.app", http, { planned += it }, { now })

    private fun CloudBackup.connect(service: CloudService) = runBlocking {
        if (service == CloudService.GOOGLE_DRIVE) beginGoogle()
        else finish(Regex("state=([^&]+)").find(begin(service)!!)!!.groupValues[1], "code")
    }

    private val CloudBackup.connection get() = runBlocking { state.first().connection }

    @Test
    fun eachServiceTakesAndReturnsTheSameBytes() = runBlocking {
        for (service in CloudService.entries) {
            http.files.clear()
            http.folder = false
            val cloud = cloud(FakeSecrets())
            cloud.connect(service)
            assertEquals(service.name, service, cloud.connection?.service)
            assertEquals(if (service == CloudService.GOOGLE_DRIVE) "a@example.com" else "", cloud.connection?.account)
            assertEquals(now.toInstant(), cloud.connection?.lastBackup)
            val copy = cloud.copies().single()
            assertTrue(copy.fromThisPhone)
            assertEquals(now.toInstant(), copy.writtenAt)
            assertArrayEquals(service.name, data, cloud.download(copy))
        }
    }

    @Test
    fun onlyTheLastThreeOfThisPhoneStay() = runBlocking {
        for (service in CloudService.entries) {
            http.files.clear()
            val other = "cleardays-2020-01-01-000000-0123abcd.zip"
            http.files[other] = data
            http.files["mine.zip"] = data
            http.folder = true
            val cloud = cloud(FakeSecrets())
            cloud.connect(service)
            repeat(4) {
                now = now.plusDays(1)
                cloud.backUpNow()
            }
            assertEquals(service.name, 5, http.files.size)
            assertTrue(other in http.files && "mine.zip" in http.files)
            val copies = cloud.copies()
            assertEquals(4, copies.size)
            assertEquals(now.toInstant(), copies.first().writtenAt)
            assertFalse(copies.last().fromThisPhone)
        }
    }

    @Test
    fun theConnectionOutlivesTheAppAndTheToken() = runBlocking {
        for (service in CloudService.entries) {
            val secrets = FakeSecrets()
            cloud(secrets).connect(service)
            now = now.plusDays(2)
            http.token = "changed at the service"
            val later = cloud(secrets)
            later.backUpNow()
            assertNull(later.connection?.problem)
            assertEquals(now.toInstant(), later.connection?.lastBackup)
        }
        assertEquals("a@example.com", google.accounts.last())
    }

    @Test
    fun aRefusedTokenIsRenewedOnce() = runBlocking {
        val cloud = cloud()
        cloud.connect(CloudService.DROPBOX)
        http.token = "another"
        cloud.backUpNow()
        assertNull(cloud.connection?.problem)
    }

    @Test
    fun accessTakenBackIsSaidAndNotTriedAgain() = runBlocking {
        val cloud = cloud()
        cloud.connect(CloudService.KOOFR)
        http.token = "gone"
        http.revoked = true
        now = now.plusDays(1)
        cloud.eventsChanged()
        assertFalse(cloud.runDue())
        assertEquals(CloudProblem.SIGNED_OUT, cloud.connection?.problem)
        planned.clear()
        cloud.scheduleIfDue()
        assertEquals(emptyList<Duration?>(), planned)
    }

    @Test
    fun googleSignedOutIsSaid() = runBlocking {
        val cloud = cloud()
        cloud.connect(CloudService.GOOGLE_DRIVE)
        google.signedOut = true
        http.token = "gone"
        cloud.backUpNow()
        assertEquals(CloudProblem.SIGNED_OUT, cloud.connection?.problem)
        assertEquals(1, google.forgotten.size)
    }

    @Test
    fun withoutANetworkItIsTriedAgain() = runBlocking {
        val cloud = cloud()
        cloud.connect(CloudService.DROPBOX)
        cloud.eventsChanged()
        http.offline = true
        assertTrue(cloud.runDue())
        assertEquals(CloudProblem.UNAVAILABLE, cloud.connection?.problem)
        http.offline = false
        assertFalse(cloud.runDue())
        assertNull(cloud.connection?.problem)
        // Nothing has changed since.
        val sent = http.requests.size
        assertFalse(cloud.runDue())
        assertEquals(sent, http.requests.size)
    }

    @Test
    fun aFullCloudIsSaid() = runBlocking {
        val cloud = cloud()
        cloud.connect(CloudService.DROPBOX)
        http.full = true
        cloud.backUpNow()
        assertEquals(CloudProblem.FULL, cloud.connection?.problem)
    }

    @Test
    fun changesArePlannedOnceADay() = runBlocking {
        val cloud = cloud()
        cloud.eventsChanged()
        assertEquals("not connected", emptyList<Duration?>(), planned)
        cloud.connect(CloudService.DROPBOX)
        cloud.scheduleIfDue()
        assertEquals("nothing new", emptyList<Duration?>(), planned)
        now = now.plusHours(3)
        cloud.eventsChanged()
        assertEquals(Duration.ofHours(21), planned.last())
        now = now.plusDays(3)
        cloud.eventsChanged()
        assertEquals(Duration.ofMinutes(10), planned.last())
        now = now.minusYears(1)
        cloud.eventsChanged()
        assertEquals(Duration.ofDays(1), planned.last())
    }

    @Test
    fun anEmptyAppBacksUpOnlyWhenAsked() = runBlocking {
        empty = true
        val cloud = cloud()
        cloud.connect(CloudService.DROPBOX)
        assertEquals(0, http.files.size)
        assertNull(cloud.connection?.lastBackup)
        cloud.backUpNow()
        assertEquals(1, http.files.size)
    }

    @Test
    fun anAnswerNobodyAskedForIsIgnored() = runBlocking {
        val cloud = cloud()
        cloud.finish("made up", "code")
        cloud.begin(CloudService.KOOFR)
        cloud.finish("made up", "code")
        cloud.finish(null, "code")
        assertNull(cloud.connection)
        assertEquals(0, http.requests.size)
        assertFalse(cloud.state.first().connectFailed)
    }

    @Test
    fun decliningConnectsNothingAndEndsTheTry() = runBlocking {
        val cloud = cloud()
        val state = Regex("state=([^&]+)").find(cloud.begin(CloudService.DROPBOX)!!)!!.groupValues[1]
        cloud.finish(state, null)
        cloud.finish(state, "code")
        assertNull(cloud.connection)
        assertEquals(0, http.requests.size)
    }

    @Test
    fun koofrIsAskedOnlyForWhatTheAppIsRegisteredFor() = runBlocking {
        val url = cloud().begin(CloudService.KOOFR)!!
        assertEquals("mounts.read%20files.read%20files.edit", Regex("scope=([^&]+)").find(url)!!.groupValues[1])
    }

    @Test
    fun aServiceThatRefusesTheAppIsSaidButAUserWhoDeclinesIsNot() = runBlocking {
        for ((error, said) in listOf("invalid_scope" to true, "access_denied" to false)) {
            val cloud = cloud(FakeSecrets())
            val state = Regex("state=([^&]+)").find(cloud.begin(CloudService.KOOFR)!!)!!.groupValues[1]
            cloud.finish(state, null, error)
            assertNull(cloud.connection)
            assertEquals(error, said, cloud.state.first().connectFailed)
        }
    }

    @Test
    fun aFailedSignInIsSaid() = runBlocking {
        val cloud = cloud()
        http.offline = true
        cloud.connect(CloudService.KOOFR)
        assertNull(cloud.connection)
        assertTrue(cloud.state.first().connectFailed)
    }

    @Test
    fun disconnectingForgetsTheWayInButLeavesTheBackups() = runBlocking {
        val cloud = cloud()
        cloud.connect(CloudService.DROPBOX)
        assertTrue("r1" in secrets.text!!)
        cloud.disconnect()
        assertNull(cloud.connection)
        assertFalse("r1" in secrets.text!!)
        assertEquals(1, http.files.size)
        assertTrue(http.requests.last().url.endsWith("token/revoke"))
        assertNull(planned.last())
    }

    @Test
    fun onlyServicesWithAKeyAreOffered() {
        assertEquals(CloudService.entries, cloud().offered)
        assertEquals(emptyList<CloudService>(), cloud(keys = CloudKeys()).offered)
        google.available = false
        assertEquals(listOf(CloudService.KOOFR, CloudService.DROPBOX), cloud().offered)
    }

    @Test
    fun theVerifierIsSentOnlyWithTheCode() = runBlocking {
        val cloud = cloud()
        val url = cloud.begin(CloudService.DROPBOX)!!
        val verifier = JSONObject(secrets.text!!).getJSONObject("pending").getString("verifier")
        assertFalse(verifier in url)
        assertTrue("code_challenge_method=S256" in url)
        assertTrue("redirect_uri=eu.cleardays.app%3A%2F%2Foauth%2Fdropbox" in url)
        cloud.finish(Regex("state=([^&]+)").find(url)!!.groupValues[1], "code")
        assertTrue("code_verifier=$verifier" in http.requests.first().body!!.decodeToString())
    }
}
