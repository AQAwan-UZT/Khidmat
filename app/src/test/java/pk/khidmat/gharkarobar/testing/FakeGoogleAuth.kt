package pk.khidmat.gharkarobar.testing

import android.content.Context
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import pk.khidmat.gharkarobar.data.drive.DriveAuthRequiredException
import pk.khidmat.gharkarobar.data.drive.DriveSession
import pk.khidmat.gharkarobar.data.drive.GoogleDriveAuth

/**
 * Deterministic [GoogleDriveAuth] for JVM/Robolectric tests. It never talks to
 * Play Services or the network. [silent] throws [DriveAuthRequiredException]
 * unless a [session], [silentHandler], or [silentFailure] is configured.
 */
class FakeGoogleAuth(
    var session: DriveSession? = null,
) : GoogleDriveAuth {
    var silentCalls: Int = 0
    var silentEmails: MutableList<String> = mutableListOf()
    var authorizationRequestCalls: Int = 0
    var completeAuthorizationCalls: Int = 0
    var silentHandler: (suspend (String) -> DriveSession)? = null
    var silentFailure: Throwable? = null
    var authorizationRequestHandler: ((Context) -> IntentSenderRequest)? = null
    var completeAuthorizationHandler: (suspend (Intent?) -> DriveSession?)? = null

    override suspend fun silent(email: String): DriveSession {
        silentCalls++
        silentEmails += email
        silentHandler?.let { return it(email) }
        silentFailure?.let { throw it }
        return session ?: throw DriveAuthRequiredException()
    }

    override fun authorizationRequest(context: Context): IntentSenderRequest {
        authorizationRequestCalls++
        return authorizationRequestHandler?.invoke(context)
            ?: throw AssertionError("authorizationRequest must not be called implicitly")
    }

    override suspend fun completeAuthorization(resultIntent: Intent?): DriveSession? {
        completeAuthorizationCalls++
        return completeAuthorizationHandler?.invoke(resultIntent)
    }
}
