package pk.khidmat.gharkarobar.data.drive

import android.content.Context
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.GoogleAuthException
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface GoogleAuthorizationStart {
    data class Session(val session: DriveSession) : GoogleAuthorizationStart
    data class Resolution(val request: IntentSenderRequest) : GoogleAuthorizationStart
}

interface GoogleDriveAuth {
    suspend fun silent(email: String): DriveSession

    fun authorizationRequest(context: Context): IntentSenderRequest

    suspend fun completeAuthorization(resultIntent: Intent?): DriveSession?

    /**
     * Starts authorization off the main thread. Implementations may return an
     * already-authorized [GoogleAuthorizationStart.Session] when Google has a
     * cached consent token, or a [GoogleAuthorizationStart.Resolution] to launch.
     */
    suspend fun beginAuthorization(context: Context): GoogleAuthorizationStart =
        GoogleAuthorizationStart.Resolution(authorizationRequest(context))
}

/**
 * Google Play Services implementation. Constructing this object performs no network or auth calls.
 */
class PlayServicesGoogleDriveAuth(context: Context) : GoogleDriveAuth {
    private val appContext = context.applicationContext

    @Suppress("DEPRECATION")
    override suspend fun silent(email: String): DriveSession {
        val token = try {
            withContext(Dispatchers.IO) {
                GoogleAuthUtil.getToken(
                    appContext,
                    email,
                    "oauth2:$DRIVE_APP_DATA_SCOPE $USERINFO_EMAIL_SCOPE",
                )
            }
        } catch (e: UserRecoverableAuthException) {
            throw DriveAuthRequiredException(e)
        } catch (e: GoogleAuthException) {
            throw DriveAuthRequiredException(e)
        }
        if (token.isNullOrBlank()) throw DriveAuthRequiredException()
        return DriveSession(email = email, accessToken = token)
    }

    override fun authorizationRequest(context: Context): IntentSenderRequest {
        val result = blockingAuthorize(context)
        val pendingIntent = result.pendingIntent
        if (!result.hasResolution() || pendingIntent == null) {
            throw DriveBackupException(IllegalStateException("Authorization cannot be resolved"))
        }
        return IntentSenderRequest.Builder(pendingIntent.intentSender).build()
    }

    override suspend fun beginAuthorization(context: Context): GoogleAuthorizationStart =
        withContext(Dispatchers.IO) {
            val result = blockingAuthorize(context)
            val pendingIntent = result.pendingIntent
            if (result.hasResolution() && pendingIntent != null) {
                return@withContext GoogleAuthorizationStart.Resolution(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            }
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                val email = fetchEmail(token)
                    ?: throw DriveBackupException(IllegalStateException("Could not read Google account email"))
                return@withContext GoogleAuthorizationStart.Session(
                    DriveSession(email = email, accessToken = token)
                )
            }
            throw DriveBackupException(IllegalStateException("Authorization cannot be resolved"))
        }

    private fun blockingAuthorize(context: Context): AuthorizationResult {
        val client = Identity.getAuthorizationClient(context.applicationContext)
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(
                listOf(
                    Scope(DRIVE_APP_DATA_SCOPE),
                    Scope(USERINFO_EMAIL_SCOPE),
                )
            )
            .build()
        return try {
            Tasks.await(client.authorize(request))
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw DriveBackupException(e)
        } catch (e: ApiException) {
            throw DriveBackupException(e)
        } catch (e: Exception) {
            throw DriveBackupException(e)
        }
    }

    override suspend fun completeAuthorization(resultIntent: Intent?): DriveSession? {
        if (resultIntent == null) return null
        val result: AuthorizationResult = try {
            Identity.getAuthorizationClient(appContext).getAuthorizationResultFromIntent(resultIntent)
        } catch (e: ApiException) {
            return null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return null
        }
        if (result.hasResolution()) return null
        val token = result.accessToken
        if (token.isNullOrBlank()) return null
        val email = try {
            fetchEmail(token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            null
        } catch (e: Exception) {
            null
        }
        if (email.isNullOrBlank()) return null
        return DriveSession(email = email, accessToken = token)
    }

    private suspend fun fetchEmail(accessToken: String): String? = withContext(Dispatchers.IO) {
        val connection = (URL(USERINFO_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) return@withContext null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.parseToJsonElement(body).jsonObject["email"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = false
        }
        const val DRIVE_APP_DATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val USERINFO_EMAIL_SCOPE = "https://www.googleapis.com/auth/userinfo.email"
        private const val USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v3/userinfo"
        private const val CONNECT_TIMEOUT_MILLIS = 15_000
        private const val READ_TIMEOUT_MILLIS = 15_000
    }
}
