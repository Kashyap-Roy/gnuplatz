package com.gnuplatz.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gnuplatz.data.GnuplatzDatabase
import com.gnuplatz.data.ScriptEntity
import com.gnuplatz.data.ScriptRepository
import com.gnuplatz.data.ScriptTitleRules
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ScriptRepository(GnuplatzDatabase.getInstance(application).scriptDao())

    val scripts: StateFlow<List<ScriptEntity>> = repository.observeScripts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    fun rename(id: Long, titleInput: String) {
        ScriptTitleRules.validate(titleInput)?.let {
            messageChannel.trySend(it)
            return
        }
        val title = ScriptTitleRules.normalize(titleInput)
        viewModelScope.launch {
            val renamed = repository.renameScript(id, title)
            messageChannel.trySend(
                if (renamed) "Renamed to \"$title\"." else "That script no longer exists in the library.",
            )
        }
    }

    fun delete(id: Long, title: String) {
        viewModelScope.launch {
            val deleted = repository.deleteScript(id)
            messageChannel.trySend(
                if (deleted) "Deleted \"$title\"." else "That script no longer exists in the library.",
            )
        }
    }
}
