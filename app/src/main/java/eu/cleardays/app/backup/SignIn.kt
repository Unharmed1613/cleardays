package eu.cleardays.app.backup

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * What the services know cleardays by. A service without its key is not offered.
 * Nothing here is secret, also not Koofr's "secret": every copy of the app carries it, and Koofr, which has no PKCE yet,
 * allows that for apps without a server.
 */
data class CloudKeys(
    /** Koofr: Preferences > Developer > OAuth applications. */
    val koofrId: String = "",
    val koofrSecret: String = "",
    /** Dropbox App Console: scoped access, type "App folder". */
    val dropboxKey: String = "",
    /** Google knows the app by package name and signature, so there is no key; true once it is registered. */
    val googleDrive: Boolean = false,
) {
    fun offers(service: CloudService): Boolean = when (service) {
        CloudService.KOOFR -> koofrId.isNotEmpty() && koofrSecret.isNotEmpty()
        CloudService.DROPBOX -> dropboxKey.isNotEmpty()
        CloudService.GOOGLE_DRIVE -> googleDrive
    }
}

/** docs/cloud-setup.md says how to get these. */
val CLOUD_KEYS = CloudKeys(
    koofrId = "32VMWBOPKPX6PREEEOVMEI3SALHH45E7",
    koofrSecret = "HPOGMMTXTAABCTE7POGUXVM76YKRXROHAJPW2MFYCFHX5EIHGFWMEN5PUJ65OLQV",
    dropboxKey = "9jd7j0l9j08eph5",
    googleDrive = true,
)

/** A sign-in that is under way in the browser. [state] proves that an answer belongs to it. */
data class PendingSignIn(val service: CloudService, val state: String, val verifier: String)

data class Granted(val accessToken: String, val lifeSeconds: Long, val refreshToken: String?)

/** Sign-in in the browser with Koofr and Dropbox: OAuth 2 with an authorization code. */
class BrowserSignIn(private val http: Http, private val keys: CloudKeys, private val scheme: String) {
    fun begin(service: CloudService): PendingSignIn = PendingSignIn(service, random(24), random(48))

    fun url(pending: PendingSignIn): String = when (pending.service) {
        CloudService.KOOFR -> "https://app.koofr.net/oauth2/auth?" + query(
            "client_id" to keys.koofrId,
            "response_type" to "code",
            "scope" to "mounts.read files.read files.edit",
            "redirect_uri" to redirect(pending.service),
            "state" to pending.state,
        )
        CloudService.DROPBOX -> "https://www.dropbox.com/oauth2/authorize?" + query(
            "client_id" to keys.dropboxKey,
            "response_type" to "code",
            "code_challenge" to base64(MessageDigest.getInstance("SHA-256").digest(pending.verifier.toByteArray())),
            "code_challenge_method" to "S256",
            "token_access_type" to "offline",
            "redirect_uri" to redirect(pending.service),
            "state" to pending.state,
        )
        CloudService.GOOGLE_DRIVE -> error("Google signs in through Play services")
    }

    /** Blocks. Turns the code from the browser into tokens. */
    fun finish(pending: PendingSignIn, code: String): Granted {
        val proof = if (pending.service == CloudService.DROPBOX) arrayOf("code_verifier" to pending.verifier) else emptyArray()
        val granted = token(
            pending.service, "grant_type" to "authorization_code", "code" to code,
            "redirect_uri" to redirect(pending.service), *proof,
        )
        return granted.takeIf { it.refreshToken != null } ?: throw CloudException(CloudProblem.UNAVAILABLE, "no refresh token")
    }

    /** Blocks. */
    fun refresh(service: CloudService, refreshToken: String): Granted =
        token(service, "grant_type" to "refresh_token", "refresh_token" to refreshToken)

    /** Blocks. Ends the access at Dropbox; Koofr has no such call. */
    fun revoke(service: CloudService, accessToken: String) {
        if (service != CloudService.DROPBOX) return
        val headers = mapOf("Authorization" to "Bearer $accessToken", "Content-Type" to "application/json")
        // Without a body, Android would call it a form, which Dropbox does not take.
        http.reply(HttpRequest("POST", "https://api.dropboxapi.com/2/auth/token/revoke", headers, "null".toByteArray()))
    }

    private fun redirect(service: CloudService) = "$scheme://oauth/${service.name.lowercase()}"

    private fun token(service: CloudService, vararg fields: Pair<String, String>): Granted {
        val (url, client) = when (service) {
            CloudService.KOOFR ->
                "https://app.koofr.net/oauth2/token" to arrayOf("client_id" to keys.koofrId, "client_secret" to keys.koofrSecret)
            CloudService.DROPBOX -> "https://api.dropboxapi.com/oauth2/token" to arrayOf("client_id" to keys.dropboxKey)
            CloudService.GOOGLE_DRIVE -> error("Google signs in through Play services")
        }
        val body = query(*client, *fields).toByteArray()
        val reply = http.reply(HttpRequest("POST", url, mapOf("Content-Type" to "application/x-www-form-urlencoded"), body))
        // The user has removed the app from the account.
        if (reply.json.optString("error") == "invalid_grant") throw CloudException(CloudProblem.SIGNED_OUT)
        if (!reply.ok) throw CloudException(CloudProblem.UNAVAILABLE, reply.status.toString())
        val access = reply.json.optString("access_token")
        if (access.isEmpty()) throw CloudException(CloudProblem.UNAVAILABLE, "no token")
        return Granted(access, reply.json.optLong("expires_in", 3600), reply.json.optString("refresh_token").ifEmpty { null })
    }

    private fun random(bytes: Int) = base64(ByteArray(bytes).also(SecureRandom()::nextBytes))

    private fun base64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
