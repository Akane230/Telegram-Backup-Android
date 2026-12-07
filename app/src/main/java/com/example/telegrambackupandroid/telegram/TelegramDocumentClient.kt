package com.example.telegrambackupandroid.telegram

import com.example.telegrambackupandroid.backup.BackupResult
import com.example.telegrambackupandroid.backup.classifyTelegramReply
import com.example.telegrambackupandroid.backup.TelegramUploadResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONException
import org.json.JSONObject

internal class TelegramDocumentClient {
    suspend fun send(file: File, name: String, credentials: StoredTelegramDestination): TelegramUploadResult =
        suspendCancellableCoroutine { continuation ->
            val connection = try {
                URL("https://api.telegram.org/bot${credentials.token}/sendDocument")
                    .openConnection() as HttpsURLConnection
            } catch (_: IOException) {
                continuation.resumeWith(Result.success(TelegramUploadResult(BackupResult.NETWORK_FAILED)))
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation { connection.disconnect() }
            if (!continuation.isActive) return@suspendCancellableCoroutine
            continuation.resumeWith(runCatching { send(connection, file, name, credentials.destination.chatId) })
        }

    private fun send(connection: HttpsURLConnection, file: File, name: String, chatId: Long): TelegramUploadResult {
        val boundary = "telegram-backup-${UUID.randomUUID()}"
        val uploadName = name.map { char ->
            if (char.isISOControl() || char == '"' || char == '\\' || char == '/') '_' else char
        }.joinToString("").ifBlank { "document" }
        val header = (
            "--$boundary\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n$chatId\r\n" +
                "--$boundary\r\nContent-Disposition: form-data; name=\"document\"; filename=\"$uploadName\"\r\n" +
                "Content-Type: application/octet-stream\r\n\r\n"
            ).encodeToByteArray()
        val footer = "\r\n--$boundary--\r\n".encodeToByteArray()

        var mayHaveSent = false
        return try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.doOutput = true
            connection.useCaches = false
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.setFixedLengthStreamingMode(header.size + file.length() + footer.size)
            connection.outputStream.use { output ->
                output.write(header)
                file.inputStream().use { it.copyTo(output) }
                mayHaveSent = true
                output.write(footer)
            }

            val code = connection.responseCode
            val reply = readReply(connection, code)
            val message = reply?.optJSONObject("result")
            val messageId = message?.optLong("message_id")
                ?.takeIf { message.optJSONObject("chat")?.optLong("id") == chatId }
            classifyTelegramReply(code, reply?.opt("ok") as? Boolean, messageId)
        } catch (_: IOException) {
            TelegramUploadResult(if (mayHaveSent) BackupResult.UNCONFIRMED else BackupResult.NETWORK_FAILED)
        } finally {
            connection.disconnect()
        }
    }

    private fun readReply(connection: HttpsURLConnection, code: Int): JSONObject? = try {
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        stream?.use { input ->
            val buffer = ByteArray(4096)
            val data = ByteArrayOutputStream()
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (data.size() + read > 65_536) return null
                data.write(buffer, 0, read)
            }
            JSONObject(data.toByteArray().decodeToString())
        }
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }
}
