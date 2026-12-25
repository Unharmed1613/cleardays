package eu.cleardays.app.backup

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Either a token, or a window of Google's in which the user has to agree first. */
data class GoogleGrant(val token: String?, val window: PendingIntent?)

/** Google's sign-in; tests bring their own. All but [available] block and throw [CloudException]. */
interface GoogleAccess {
    val available: Boolean

    /** Without an [account], Google lets the user choose one. */
    fun authorize(account: String?): GoogleGrant

    /** What came of the window. */
    fun answer(data: Intent?): GoogleGrant

    /** Play services would hand out a refused token again. */
    fun forget(token: String)
}

/** Play services keep the permission and the tokens; the app only remembers the account. */
class PlayGoogleAccess(private val context: Context) : GoogleAccess {
    private val client get() = Identity.getAuthorizationClient(context)

    override val available: Boolean
        get() = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    override fun authorize(account: String?): GoogleGrant {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))
        if (account != null) request.setAccount(Account(account, "com.google"))
        // Google remembers what was allowed before, and would silently take the same account again.
        else request.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        return await(client.authorize(request.build())).grant()
    }

    override fun answer(data: Intent?): GoogleGrant = try {
        client.getAuthorizationResultFromIntent(data).grant()
    } catch (e: ApiException) {
        throw e.problem()
    }

    override fun forget(token: String) {
        await(client.clearToken(ClearTokenRequest.builder().setToken(token).build()))
    }

    private fun AuthorizationResult.grant() =
        if (hasResolution()) GoogleGrant(null, pendingIntent) else GoogleGrant(accessToken, null)

    private fun <T> await(task: Task<T>): T = try {
        Tasks.await(task, 30, TimeUnit.SECONDS)
    } catch (e: ExecutionException) {
        throw (e.cause as? ApiException)?.problem() ?: CloudException(CloudProblem.UNAVAILABLE, "Google")
    } catch (_: TimeoutException) {
        throw CloudException(CloudProblem.UNAVAILABLE, "Google is slow")
    }

    private fun ApiException.problem() = when (statusCode) {
        // The account is no longer on the phone, or access was taken back.
        CommonStatusCodes.SIGN_IN_REQUIRED, CommonStatusCodes.INVALID_ACCOUNT -> CloudException(CloudProblem.SIGNED_OUT)
        else -> CloudException(CloudProblem.UNAVAILABLE, "Google $statusCode")
    }

    private companion object {
        /** Only the files of this app, in a part of Google Drive that the user does not see. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
