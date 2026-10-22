package dev.xrob0t.base.core.drive

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The four Drive REST calls this app makes, on `HttpURLConnection`.
 *
 * Blocking by design — every method here is called from the IO dispatcher by
 * [DefaultDriveBackupStore], which is the layer that owns threading. Keeping
 * these plain makes them readable as the HTTP they are.
 *
 * Non-2xx becomes a [DriveException] rather than a return value: this class is
 * the transport, and deciding what a 403 *means* to the user is not its job.
 */
@Singleton
internal class DriveApi @Inject constructor() {
    /** Newest first, straight from Drive rather than re-sorted here. */
    fun list(token: DriveToken): List<DriveBackup> {
        val query = buildString {
            append("spaces=appDataFolder")
            append("&fields=").append(encode("files(id,name,modifiedTime,size)"))
            append("&orderBy=").append(encode("modifiedTime desc"))
            append("&pageSize=").append(PAGE_SIZE)
        }
        val body = request(URL("$DRIVE_V3/files?$query"), "GET", token)
        return JSON.decodeFromString(FileList.serializer(), body).files.map(DriveFile::toBackup)
    }

    /**
     * Creates a file in the app-data folder in one multipart request.
     *
     * `uploadType=multipart` rather than resumable: resumable is two round trips
     * and exists for uploads big enough to be worth restarting halfway. A whole
     * training history serialises to well under a megabyte.
     */
    fun create(token: DriveToken, name: String, content: String): DriveBackup {
        // A random boundary, so it cannot occur inside the JSON being wrapped.
        val boundary = "boundary-${UUID.randomUUID()}"
        val metadata = JSON.encodeToString(FileMetadata.serializer(), FileMetadata(name, listOf(APP_DATA_FOLDER)))

        val payload = buildString {
            append("--").append(boundary).append(CRLF)
            append("Content-Type: application/json; charset=UTF-8").append(CRLF).append(CRLF)
            append(metadata).append(CRLF)
            append("--").append(boundary).append(CRLF)
            append("Content-Type: ").append(BACKUP_MIME_TYPE).append("; charset=UTF-8").append(CRLF).append(CRLF)
            append(content).append(CRLF)
            append("--").append(boundary).append("--").append(CRLF)
        }.toByteArray()

        val fields = encode("id,name,modifiedTime,size")
        val body = request(
            url = URL("$DRIVE_UPLOAD_V3/files?uploadType=multipart&fields=$fields"),
            method = "POST",
            token = token,
            contentType = "multipart/related; boundary=$boundary",
            payload = payload,
        )
        return JSON.decodeFromString(DriveFile.serializer(), body).toBackup()
    }

    fun download(token: DriveToken, id: String): String =
        request(URL("$DRIVE_V3/files/${encode(id)}?alt=media"), "GET", token)

    fun delete(token: DriveToken, id: String) {
        request(URL("$DRIVE_V3/files/${encode(id)}"), "DELETE", token)
    }

    private fun request(
        url: URL,
        method: String,
        token: DriveToken,
        contentType: String? = null,
        payload: ByteArray? = null,
    ): String {
        val connection = open(url)

        return try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("Authorization", "Bearer ${token.value}")
            contentType?.let { connection.setRequestProperty("Content-Type", it) }

            if (payload != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(payload.size)
                connection.outputStream.use { it.write(payload) }
            }

            val status = connection.responseCode
            if (status in SUCCESS) {
                connection.inputStream.use { it.readBytes().decodeToString() }
            } else {
                // Drained and discarded. Google's error bodies echo the request,
                // and this request's body is the user's training log — the
                // status code is the whole diagnostic.
                connection.errorStream?.use { it.readBytes() }
                throw refusal(status)
            }
        } catch (offline: IOException) {
            throw DriveException.Offline(offline)
        } finally {
            connection.disconnect()
        }
    }

    /** Separate so [request] stays inside its two-throw budget. */
    private fun open(url: URL): HttpURLConnection = try {
        url.openConnection() as HttpURLConnection
    } catch (offline: IOException) {
        throw DriveException.Offline(offline)
    }

    private companion object {
        const val DRIVE_V3 = "https://www.googleapis.com/drive/v3"
        const val DRIVE_UPLOAD_V3 = "https://www.googleapis.com/upload/drive/v3"

        /** Drive's name for the hidden per-app folder. Not a folder id. */
        const val APP_DATA_FOLDER = "appDataFolder"

        const val BACKUP_MIME_TYPE = "application/json"
        const val CRLF = "\r\n"
        const val PAGE_SIZE = 100
        const val TIMEOUT_MILLIS = 30_000

        val SUCCESS = 200..299

        val JSON = Json { ignoreUnknownKeys = true }
    }
}

private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

@Serializable
private data class FileList(val files: List<DriveFile> = emptyList())

/**
 * A Drive file as v3 reports it.
 *
 * `size` is a string in the wire format, not a number — it is an int64 and JSON
 * numbers are doubles, so Google sends every 64-bit field quoted. Parsing it as
 * a `Long` here is what stops that leaking into the rest of the app.
 */
@Serializable
private data class DriveFile(
    val id: String,
    val name: String = "",
    @SerialName("modifiedTime")
    val modifiedTime: String? = null,
    val size: String? = null,
)

private fun DriveFile.toBackup(): DriveBackup = DriveBackup(
    id = id,
    name = name,
    modifiedAtUtcMillis = modifiedTime.toEpochMillis(),
    bytes = size?.toLongOrNull() ?: 0L,
)

/**
 * RFC 3339 to epoch millis, defaulting to 0 rather than throwing.
 *
 * A backup with an unreadable timestamp still restores perfectly; refusing to
 * list it would turn a cosmetic problem into a lost safety net.
 */
private fun String?.toEpochMillis(): Long = try {
    this?.let { Instant.parse(it).toEpochMilli() } ?: 0L
} catch (unreadable: DateTimeParseException) {
    0L
}

@Serializable
private data class FileMetadata(val name: String, val parents: List<String>)

/**
 * What a non-2xx status means to the caller.
 *
 * 401 is an expired token and 403 a revoked or never-granted scope. Both mean
 * the same thing here — ask for consent again — so both map to one case.
 */
private fun refusal(status: Int): DriveException = when (status) {
    HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN -> DriveException.NotAuthorized()
    HttpURLConnection.HTTP_NOT_FOUND -> DriveException.Gone()
    else -> DriveException.Refused(status)
}
