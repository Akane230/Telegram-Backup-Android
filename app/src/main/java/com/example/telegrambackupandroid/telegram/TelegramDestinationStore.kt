package com.example.telegrambackupandroid.telegram

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

internal class StoredTelegramDestination(val destination: TelegramDestination, val token: String)

internal class TelegramDestinationStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "telegram-destinations"))

    fun readVersioned(): Pair<List<StoredTelegramDestination>, Long> =
        synchronized(LOCK) { read() to revision }

    fun isCurrent(version: Long): Boolean = synchronized(LOCK) { version == revision }

    fun read(): List<StoredTelegramDestination> = synchronized(LOCK) {
        val encrypted = try {
            file.readFully()
        } catch (exception: FileNotFoundException) {
            if (file.baseFile.exists()) throw exception
            return@synchronized emptyList()
        }

        val headerSize = 1 + NONCE_SIZE
        check(encrypted.size > headerSize && encrypted[0] == FORMAT_VERSION)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val key = checkNotNull(openKeyStore().getKey(KEY_ALIAS, null) as? SecretKey)
        val nonce = encrypted.copyOfRange(1, headerSize)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce))
        val plaintext = cipher.doFinal(encrypted, headerSize, encrypted.size - headerSize)
        val data = try {
            JSONArray(plaintext.decodeToString())
        } finally {
            plaintext.fill(0)
        }

        List(data.length()) { index ->
            val entry = data.getJSONObject(index)
            StoredTelegramDestination(
                destination = TelegramDestination(
                    id = entry.getString("id"),
                    name = entry.getString("name"),
                    chatId = entry.getLong("chatId")
                ),
                token = entry.getString("token")
            )
        }
    }

    fun write(entries: List<StoredTelegramDestination>) = synchronized(LOCK) {
        val data = JSONArray()
        for (entry in entries) {
            data.put(JSONObject().apply {
                put("id", entry.destination.id)
                put("name", entry.destination.name)
                put("chatId", entry.destination.chatId)
                put("token", entry.token)
            })
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        check(cipher.iv.size == NONCE_SIZE)
        val plaintext = data.toString().encodeToByteArray()
        val encrypted = try {
            cipher.doFinal(plaintext)
        } finally {
            plaintext.fill(0)
        }

        val output = file.startWrite()
        try {
            output.write(FORMAT_VERSION.toInt())
            output.write(cipher.iv)
            output.write(encrypted)
            file.finishWrite(output)
            revision++
        } catch (exception: Exception) {
            file.failWrite(output)
            throw exception
        }
    }

    private fun openKeyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun encryptionKey(): SecretKey {
        val existing = openKeyStore().getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    private companion object {
        val LOCK = Any()
        var revision = 0L
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "telegram-destination-key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT_VERSION: Byte = 1
        const val NONCE_SIZE = 12
    }
}
