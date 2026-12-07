package com.example.telegrambackupandroid.telegram

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.telegrambackupandroid.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface TelegramDestinationsState {
    data object Loading : TelegramDestinationsState
    data object Unavailable : TelegramDestinationsState
    data class Ready(val items: List<TelegramDestination>) : TelegramDestinationsState
}

internal class TelegramDestinations(application: Application) : AndroidViewModel(application) {
    private val store = TelegramDestinationStore(application)
    private val operations = Mutex()
    private val mutableState = MutableStateFlow<TelegramDestinationsState>(TelegramDestinationsState.Loading)
    val state = mutableState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            operations.withLock {
                mutableState.value = withContext(Dispatchers.IO) {
                    try {
                        TelegramDestinationsState.Ready(store.read().map { it.destination })
                    } catch (_: Exception) {
                        TelegramDestinationsState.Unavailable
                    }
                }
            }
        }
    }

    fun save(draft: TelegramDestinationDraft, onSaved: (Int?) -> Unit) {
        viewModelScope.launch {
            val error = operations.withLock {
                val (items, error) = withContext(Dispatchers.IO) {
                    try {
                        saveDestination(draft)
                    } catch (_: Exception) {
                        null to R.string.telegram_destination_save_error
                    }
                }
                if (items != null) mutableState.value = TelegramDestinationsState.Ready(items)
                error
            }
            onSaved(error)
        }
    }

    private fun saveDestination(draft: TelegramDestinationDraft): Pair<List<TelegramDestination>?, Int?> {
        val name = draft.name.trim()
        val chatId = parseTelegramChatId(draft.chatId)
            ?: return null to R.string.telegram_destination_invalid_chat
        val records = store.read()
        if (name.isBlank()) return null to R.string.telegram_destination_invalid_name
        if (records.any { it.destination.id != draft.id && it.destination.name.equals(name, ignoreCase = true) }) {
            return null to R.string.telegram_destination_duplicate_name
        }

        val existing = records.firstOrNull { it.destination.id == draft.id }
        val token = draft.token.trim().ifEmpty { existing?.token.orEmpty() }
        if (!isTelegramBotToken(token)) return null to R.string.telegram_destination_invalid_token

        val saved = StoredTelegramDestination(TelegramDestination(draft.id, name, chatId), token)
        val updated = if (existing == null) records + saved else records.map { if (it === existing) saved else it }
        store.write(updated)
        return updated.map { it.destination } to null
    }
}
