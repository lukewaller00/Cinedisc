package com.collector.app.data.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Headers.Companion.headersOf
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Abstraction so additional providers (Dropbox, OneDrive…) can be plugged in later. */
interface CloudSyncProvider {
    val displayName: String
    /** Returns the stored document or null if none exists yet. */
    suspend fun download(): ByteArray?
    suspend fun upload(bytes: ByteArray)
}

/** Thrown when the user must (re-)grant access interactively. */
class ConsentRequiredException(val pendingIntent: PendingIntent?) : IOException("Google Drive access needs to be granted")

/**
 * Stores `collection.json` in the app's private Drive `appDataFolder` (invisible in the Drive UI,
 * scoped to this app). Uses the Google Identity AuthorizationClient for an OAuth access token and
 * calls Drive REST v3 directly via OkHttp – no heavy Google API client libraries needed.
 *
 * Requires an *Android* OAuth client in Google Cloud Console for this package + signing SHA-1.
 */
@Singleton
class GoogleDriveSyncProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
) : CloudSyncProvider {

    override val displayName = "Google Drive"

    private val authClient get() = Identity.getAuthorizationClient(context)

    val authorizationRequest: AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
        .build()

    /** Starts authorization. If [AuthorizationResult.hasResolution] the UI must launch its pending intent. */
    suspend fun authorize(): AuthorizationResult = authClient.authorize(authorizationRequest).await()

    fun resultFromIntent(data: Intent?): AuthorizationResult = authClient.getAuthorizationResultFromIntent(data)

    private suspend fun token(): String {
        val result = authorize()
        if (result.hasResolution()) throw ConsentRequiredException(result.pendingIntent)
        return result.accessToken ?: throw IOException("No access token returned")
    }

    suspend fun accountEmail(accessToken: String? = null): String? = withContext(Dispatchers.IO) {
        val t = accessToken ?: token()
        val req = Request.Builder()
            .url("$DRIVE/drive/v3/about?fields=user(emailAddress)")
            .header("Authorization", "Bearer $t").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val raw = resp.body?.string() ?: return@withContext null
            runCatching {
                json.parseToJsonElement(raw).jsonObject["user"]
                    ?.jsonObject?.get("emailAddress")
                    ?.jsonPrimitive?.content
            }.getOrNull()
        }
    }

    private fun safeFileId(id: String): String {
        require(id.isNotBlank() && !id.contains('/') && !id.contains("..")) {
            "Invalid Drive file identifier"
        }
        return Uri.encode(id)
    }

    private fun findFileId(token: String): String? {
        val url = "$DRIVE/drive/v3/files?spaces=appDataFolder&fields=files(id,name,modifiedTime)&q=" +
            java.net.URLEncoder.encode("name = '$FILE_NAME'", "UTF-8")
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Drive list failed: HTTP ${resp.code}")
            val raw = resp.body?.string() ?: throw IOException("Empty Drive response")
            val files = json.parseToJsonElement(raw).jsonObject["files"]?.jsonArray ?: return null
            return files.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
        }
    }

    override suspend fun download(): ByteArray? = withContext(Dispatchers.IO) {
        val t = token()
        val id = findFileId(t)?.let(::safeFileId) ?: return@withContext null
        val req = Request.Builder().url("$DRIVE/drive/v3/files/$id?alt=media").header("Authorization", "Bearer $t").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Drive download failed: HTTP ${resp.code}")
            resp.body?.bytes() ?: throw IOException("Empty Drive file body")
        }
    }

    override suspend fun upload(bytes: ByteArray): Unit = withContext(Dispatchers.IO) {
        val t = token()
        val jsonType = "application/json; charset=utf-8".toMediaType()
        val existing = findFileId(t)?.let(::safeFileId)
        val req = if (existing != null) {
            Request.Builder()
                .url("$DRIVE/upload/drive/v3/files/$existing?uploadType=media")
                .header("Authorization", "Bearer $t")
                .patch(bytes.toRequestBody(jsonType))
                .build()
        } else {
            val meta = """{"name":"$FILE_NAME","parents":["appDataFolder"],"mimeType":"application/json"}"""
            val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
                .addPart(headersOf("Content-Type", "application/json; charset=UTF-8"), meta.toRequestBody())
                .addPart(headersOf("Content-Type", "application/json"), bytes.toRequestBody())
                .build()
            Request.Builder()
                .url("$DRIVE/upload/drive/v3/files?uploadType=multipart")
                .header("Authorization", "Bearer $t")
                .post(body)
                .build()
        }
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Drive upload failed: HTTP ${resp.code} ${resp.body?.string()?.take(200)}")
        }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val DRIVE = "https://www.googleapis.com"
        private const val FILE_NAME = "collection.json"
    }
}
