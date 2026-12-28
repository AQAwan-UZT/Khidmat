@file:Suppress("DEPRECATION")

package pk.khidmat.gharkarobar.data.drive

import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential
import com.google.api.client.googleapis.json.GoogleJsonResponseException
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.http.HttpResponseException
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.model.File as DriveFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Google Drive v3 REST implementation restricted to the hidden `appDataFolder` space.
 *
 * All network work runs on [Dispatchers.IO]. A Drive client is only built inside a store call,
 * after an access token has been supplied by the user-driven or silent auth path.
 */
@Suppress("DEPRECATION")
class GoogleDriveApiStore : DriveBackupStore {
    override suspend fun list(accessToken: String): List<DriveBackupFile> = withDrive(accessToken) { drive ->
        val files = mutableListOf<DriveBackupFile>()
        var pageToken: String? = null
        do {
            val page = drive.files().list()
                .setSpaces(APP_DATA_FOLDER)
                .setQ(LIST_QUERY)
                .setFields("nextPageToken, files(id, name, size, createdTime, appProperties)")
                .setPageSize(PAGE_SIZE)
                .apply { if (pageToken != null) setPageToken(pageToken) }
                .execute()
            page.files.orEmpty().forEach { file -> files += file.toBackupFile() }
            pageToken = page.nextPageToken?.takeIf { it.isNotBlank() }
        } while (pageToken != null)
        files
    }

    override suspend fun upload(
        accessToken: String,
        name: String,
        bytes: ByteArray,
        appProperties: Map<String, String>,
    ): DriveBackupFile = withDrive(accessToken) { drive ->
        val metadata = DriveFile()
            .setName(name)
            .setParents(listOf(APP_DATA_FOLDER))
            .setAppProperties(appProperties)
        val content = ByteArrayContent(BINARY_CONTENT_TYPE, bytes)
        val created = drive.files().create(metadata, content)
            .setFields("id, name, size, createdTime, appProperties")
            .execute()
        created.toBackupFile()
    }

    override suspend fun download(accessToken: String, fileId: String): ByteArray =
        withDrive(accessToken) { drive ->
            drive.files().get(fileId).executeMediaAsInputStream().use { input -> input.readBytes() }
        }

    override suspend fun delete(accessToken: String, fileId: String) {
        withDrive(accessToken) { drive ->
            drive.files().delete(fileId).execute()
        }
    }

    private suspend fun <T> withDrive(accessToken: String, block: (Drive) -> T): T =
        withContext(Dispatchers.IO) {
            // android-client 2.7.2 no longer ships AndroidHttp; NetHttpTransport uses
            // HttpURLConnection and works on Android minSdk 26.
            val drive = Drive.Builder(
                NetHttpTransport(),
                GsonFactory.getDefaultInstance(),
                GoogleCredential().setAccessToken(accessToken),
            ).setApplicationName(APPLICATION_NAME).build()
            try {
                block(drive)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GoogleJsonResponseException) {
                if (e.statusCode == HTTP_UNAUTHORIZED) throw DriveAuthRequiredException(e)
                throw e
            } catch (e: HttpResponseException) {
                if (e.statusCode == HTTP_UNAUTHORIZED) throw DriveAuthRequiredException(e)
                throw e
            } catch (e: UserRecoverableAuthException) {
                throw DriveAuthRequiredException(e)
            }
        }

    private fun DriveFile.toBackupFile(): DriveBackupFile = DriveBackupFile(
        id = id.orEmpty(),
        name = name.orEmpty(),
        createdAtEpochMillis = createdTime?.value?.toLong() ?: 0L,
        sizeBytes = size?.toLong() ?: 0L,
        appProperties = appProperties ?: emptyMap(),
    )

    private companion object {
        const val APPLICATION_NAME = "Ghar aur Karobar"
        const val APP_DATA_FOLDER = "appDataFolder"
        const val LIST_QUERY = "'appDataFolder' in parents and trashed = false"
        const val BINARY_CONTENT_TYPE = "application/octet-stream"
        const val PAGE_SIZE = 1000
        const val HTTP_UNAUTHORIZED = 401
    }
}
