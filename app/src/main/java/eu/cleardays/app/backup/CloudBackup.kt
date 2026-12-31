package eu.cleardays.app.backup

import android.app.PendingIntent
import android.content.Intent
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

data class CloudConnection(
    val service: CloudService,
    /** The e-mail address at Google. Empty for the others, as cleardays does not ask them for it. */
    val account: String,
    val lastBackup: Instant?,
    /** Why the last backup did not work. */
    val problem: CloudProblem?,
)

data class CloudState(
    val connection: CloudConnection?,
    val busy: Boolean,
    /** The last try to connect did not work. */
    val connectFailed: Boolean,
)

/** A backup in the cloud, by the phone that wrote it. */
data class CloudCopy(val file: CloudFile, val writtenAt: Instant, val fromThisPhone: Boolean)

private val INTERVAL: Duration = Duration.ofDays(1)

/** Several changes in a row become one backup. */
private val SETTLE: Duration = Duration.ofMinutes(10)
private const val KEPT = 3

private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
private val NAME = Regex("""cleardays-(\d{4}-\d\d-\d\d-\d{6})-([0-9a-f]{8})\.zip""")

/**
 * Backs up to one service of the user's choice: on demand, and by itself at most once a day after a change.
 * Each phone removes only its own old backups, so that a new, still empty phone never pushes out those of the old one.
 */
class CloudBackup(
    private val backups: BackupSource,
    private val secrets: SecretStore,
    private val keys: CloudKeys,
    private val google: GoogleAccess,
    scheme: String,
    private val http: Http,
    /** Asks for [runDue] after a while; null takes that back. Does nothing if it is asked for already. */
    private val schedule: (Duration?) -> Unit,
    private val now: () -> ZonedDateTime,
) {
    private data class Link(
        val id: String,
        val service: CloudService,
        val account: String,
        val refreshToken: String?,
        val lastBackup: Instant? = null,
        val problem: CloudProblem? = null,
    )

    /** [changes] counts what happened to the events, [saved] is how far the last backup got. */
    private data class Stored(
        val phone: String,
        val pending: PendingSignIn? = null,
        val link: Link? = null,
        val changes: Long = 0,
        val saved: Long = 0,
    )

    private data class Access(val linkId: String, val token: String, val until: Instant)

    private val signIn = BrowserSignIn(http, keys, scheme)
    private val stored by lazy { MutableStateFlow(load()) }
    private val busy = MutableStateFlow(false)
    private val connectFailed = MutableStateFlow(false)

    /** Only one talk with the service at a time. */
    private val work = Mutex()

    @Volatile
    private var access: Access? = null

    val state: Flow<CloudState> = flow {
        emitAll(
            combine(stored, busy, connectFailed) { all, busy, failed ->
                CloudState(all.link?.run { CloudConnection(service, account, lastBackup, problem) }, busy, failed)
            },
        )
    }.flowOn(Dispatchers.IO)

    /** What the user can choose from; on a phone without Google's services there is no Google Drive. */
    val offered: List<CloudService>
        get() = CloudService.entries.filter { keys.offers(it) && (it != CloudService.GOOGLE_DRIVE || google.available) }

    /** The page on which the user allows access to Koofr or Dropbox; null when that cannot be begun. */
    suspend fun begin(service: CloudService): String? = withContext(Dispatchers.IO) {
        connectFailed.value = false
        val pending = signIn.begin(service)
        try {
            change { it.copy(pending = pending) }
            signIn.url(pending)
        } catch (_: IOException) {
            connectFailed.value = true
            null
        }
    }

    /** The browser's answer. One that was not asked for is ignored; each is good only once. */
    suspend fun finish(state: String?, code: String?, error: String? = null) {
        connecting { answered(state, code, error) }
    }

    private fun answered(state: String?, code: String?, error: String?) {
        val pending = stored.value.pending
        if (pending == null || pending.state != state) return
        change { it.copy(pending = null) }
        if (code.isNullOrEmpty()) {
            // The user has said no, or the service does not take the app.
            if (error == null || error == "access_denied") return
            throw CloudException(CloudProblem.UNAVAILABLE, "sign-in refused")
        }
        val granted = signIn.finish(pending, code)
        connect(pending.service, granted.accessToken, granted.lifeSeconds, granted.refreshToken)
    }

    /** Returns a window that has to be shown first; its result goes to [finishGoogle]. */
    suspend fun beginGoogle(): PendingIntent? = connecting { useGoogle(google.authorize(null)) }

    suspend fun finishGoogle(data: Intent?): PendingIntent? = connecting { useGoogle(google.answer(data)) }

    /** For a page or window that cannot be shown. */
    fun couldNotAsk() {
        connectFailed.value = true
    }

    private fun useGoogle(grant: GoogleGrant): PendingIntent? {
        val token = grant.token ?: return grant.window ?: throw CloudException(CloudProblem.UNAVAILABLE, "no token")
        connect(CloudService.GOOGLE_DRIVE, token, lifeSeconds = 3000, refreshToken = null)
        return null
    }

    private suspend fun <T> connecting(block: suspend () -> T): T? = withContext(Dispatchers.IO) {
        connectFailed.value = false
        val before = stored.value.link?.id
        val result = try {
            work.withLock { whileBusy { block() } }
        } catch (_: CloudException) {
            connectFailed.value = true
            null
        } catch (_: IOException) {
            connectFailed.value = true
            null
        }
        val connected = stored.value.link
        if (connected != null && connected.id != before) backUp(evenIfEmpty = false)
        result
    }

    private fun connect(service: CloudService, token: String, lifeSeconds: Long, refreshToken: String?) {
        // Google needs the account for every further token. The others would want one more permission for it.
        val account = if (service == CloudService.GOOGLE_DRIVE) DriveStore(CloudClient(http, FixedToken(token))).account() else ""
        if (service == CloudService.GOOGLE_DRIVE && account.isEmpty()) throw CloudException(CloudProblem.UNAVAILABLE, "no account")
        val link = Link(UUID.randomUUID().toString(), service, account, refreshToken)
        change { it.copy(link = link, changes = it.changes + 1) }
        access = Access(link.id, token, until(lifeSeconds))
    }

    /** What is in the cloud stays there. */
    suspend fun disconnect(): Unit = withContext(Dispatchers.IO) {
        schedule(null)
        val link = stored.value.link ?: return@withContext
        val token = access?.takeIf { it.linkId == link.id }?.token
        access = null
        try {
            change { it.copy(link = null, pending = null) }
            // The phone has forgotten the way in already; this only tidies up at Dropbox.
            if (link.refreshToken != null) signIn.revoke(link.service, token ?: signIn.refresh(link.service, link.refreshToken).accessToken)
        } catch (_: CloudException) {
        } catch (_: IOException) {
        }
    }

    suspend fun backUpNow() {
        backUp(evenIfEmpty = true)
        if (stored.value.run { changes == saved }) schedule(null)
    }

    /** After every change of the events. Quick, as saving waits for it. */
    suspend fun eventsChanged(): Unit = withContext(Dispatchers.IO) {
        if (stored.value.link == null) return@withContext
        try {
            change { it.copy(changes = it.changes + 1) }
        } catch (_: IOException) {
            // The next change tries again.
        }
        scheduleIfDue()
    }

    /** At every start of the app, in case the plan was lost. */
    suspend fun scheduleIfDue(): Unit = withContext(Dispatchers.IO) {
        val all = stored.value
        val link = all.link ?: return@withContext
        if (all.changes == all.saved || link.problem == CloudProblem.SIGNED_OUT) return@withContext
        val left = link.lastBackup?.let { Duration.between(now().toInstant(), it + INTERVAL) } ?: SETTLE
        // A clock that was set back must not put it off for long.
        schedule(left.coerceIn(SETTLE, INTERVAL))
    }

    /** Returns whether to try again before the next change. */
    suspend fun runDue(): Boolean {
        val all = withContext(Dispatchers.IO) { stored.value }
        if (all.link == null || all.changes == all.saved) return false
        return backUp(evenIfEmpty = false) == CloudProblem.UNAVAILABLE
    }

    /** Newest first. Throws [CloudException]. */
    suspend fun copies(): List<CloudCopy> = talking { store ->
        val phone = stored.value.phone
        store.list().mapNotNull { file ->
            val (stamp, writer) = NAME.matchEntire(file.name)?.destructured ?: return@mapNotNull null
            try {
                CloudCopy(file, LocalDateTime.parse(stamp, STAMP).toInstant(ZoneOffset.UTC), writer == phone)
            } catch (_: DateTimeParseException) {
                null
            }
        }.sortedByDescending { it.writtenAt }
    }

    /** Throws [CloudException]. */
    suspend fun download(copy: CloudCopy): ByteArray = talking { it.download(copy.file) }

    private suspend fun backUp(evenIfEmpty: Boolean): CloudProblem? {
        var linkId: String? = null
        val problem = try {
            talking { store ->
                val before = stored.value
                linkId = before.link?.id
                if (evenIfEmpty || !backups.isEmpty()) {
                    val time = now().toInstant()
                    store.upload("cleardays-${STAMP.format(time.atOffset(ZoneOffset.UTC))}-${before.phone}.zip", backups.write())
                    changeLink(linkId) { it.copy(lastBackup = time, problem = null) }
                    removeOld(store, before.phone)
                }
                change { it.copy(saved = before.changes) }
            }
            null
        } catch (e: CloudException) {
            e.problem
        } catch (_: IOException) {
            CloudProblem.UNAVAILABLE
        }
        if (problem != null) {
            try {
                withContext(Dispatchers.IO) { changeLink(linkId ?: stored.value.link?.id) { it.copy(problem = problem) } }
            } catch (_: IOException) {
                // Then it is not shown; the next backup tells.
            }
        }
        return problem
    }

    /** The backup itself is safe by now, so a failure here is made up for next time. */
    private fun removeOld(store: CloudStore, phone: String) {
        try {
            // The names begin with the time.
            val own = store.list().filter { NAME.matchEntire(it.name)?.groupValues?.get(2) == phone }.sortedByDescending { it.name }
            own.drop(KEPT).forEach(store::delete)
        } catch (_: CloudException) {
        }
    }

    private suspend fun <T> talking(block: suspend (CloudStore) -> T): T = withContext(Dispatchers.IO) {
        work.withLock {
            val link = stored.value.link ?: throw CloudException(CloudProblem.SIGNED_OUT)
            whileBusy {
                try {
                    block(store(link.service, CloudClient(http, LinkTokens(link))))
                } catch (e: JSONException) {
                    throw CloudException(CloudProblem.UNAVAILABLE, e.javaClass.simpleName)
                }
            }
        }
    }

    private suspend fun <T> whileBusy(block: suspend () -> T): T {
        busy.value = true
        try {
            return block()
        } finally {
            busy.value = false
        }
    }

    private fun store(service: CloudService, client: CloudClient): CloudStore = when (service) {
        CloudService.KOOFR -> KoofrStore(client)
        CloudService.GOOGLE_DRIVE -> DriveStore(client)
        CloudService.DROPBOX -> DropboxStore(client)
    }

    private class FixedToken(private val token: String) : Tokens {
        override fun current() = token
        override fun renewed(refused: String) = throw CloudException(CloudProblem.SIGNED_OUT)
    }

    private inner class LinkTokens(private val link: Link) : Tokens {
        override fun current(): String =
            access?.takeIf { it.linkId == link.id && now().toInstant() < it.until }?.token ?: renew()

        override fun renewed(refused: String): String {
            access = null
            if (link.service == CloudService.GOOGLE_DRIVE) google.forget(refused)
            return renew()
        }

        private fun renew(): String {
            if (link.service == CloudService.GOOGLE_DRIVE) {
                // A window can only be shown when the user connects.
                val token = google.authorize(link.account).token ?: throw CloudException(CloudProblem.SIGNED_OUT)
                access = Access(link.id, token, until(3000))
                return token
            }
            val granted = signIn.refresh(link.service, link.refreshToken.orEmpty())
            granted.refreshToken?.let { new -> changeLink(link.id) { it.copy(refreshToken = new) } }
            access = Access(link.id, granted.accessToken, until(granted.lifeSeconds))
            return granted.accessToken
        }
    }

    private fun until(lifeSeconds: Long): Instant = now().toInstant().plusSeconds(lifeSeconds - 60)

    /** Does nothing when the user has disconnected or connected anew meanwhile. */
    private fun changeLink(id: String?, change: (Link) -> Link) = change { all ->
        if (all.link == null || all.link.id != id) all else all.copy(link = change(all.link))
    }

    @Synchronized
    private fun change(change: (Stored) -> Stored) {
        val new = change(stored.value)
        secrets.write(new.toJson().toString())
        stored.update { new }
    }

    private fun load(): Stored {
        val text = secrets.read()
        return try {
            text?.let { JSONObject(it).toStored() }
        } catch (_: JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: Stored(phone = UUID.randomUUID().toString().take(8))
    }

    private fun Stored.toJson() = JSONObject()
        .put("phone", phone)
        .put("changes", changes)
        .put("saved", saved)
        .put("pending", pending?.let { JSONObject().put("service", it.service.name).put("state", it.state).put("verifier", it.verifier) })
        .put(
            "link",
            link?.let {
                JSONObject()
                    .put("id", it.id)
                    .put("service", it.service.name)
                    .put("account", it.account)
                    .put("refreshToken", it.refreshToken)
                    .put("lastBackup", it.lastBackup?.toEpochMilli())
                    .put("problem", it.problem?.name)
            },
        )

    private fun JSONObject.toStored() = Stored(
        phone = getString("phone"),
        changes = getLong("changes"),
        saved = getLong("saved"),
        pending = optJSONObject("pending")?.let {
            PendingSignIn(CloudService.valueOf(it.getString("service")), it.getString("state"), it.getString("verifier"))
        },
        link = optJSONObject("link")?.let {
            Link(
                id = it.getString("id"),
                service = CloudService.valueOf(it.getString("service")),
                account = it.getString("account"),
                refreshToken = it.optString("refreshToken").ifEmpty { null },
                lastBackup = if (it.has("lastBackup")) Instant.ofEpochMilli(it.getLong("lastBackup")) else null,
                problem = it.optString("problem").ifEmpty { null }?.let(CloudProblem::valueOf),
            )
        },
    )
}
