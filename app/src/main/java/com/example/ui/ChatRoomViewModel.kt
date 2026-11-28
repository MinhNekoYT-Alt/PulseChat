package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChatMessage
import com.example.data.model.TypingMember
import com.example.data.model.UiState
import com.example.data.remote.RealtimeChatRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatRoomViewModel(
    val roomId: String,
    private val currentUserId: String,
    private val chatRepository: RealtimeChatRepository
) : ViewModel() {

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = chatRepository.observeMessages(roomId)
        .map { result ->
            result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.localizedMessage ?: "Không thể tải tin nhắn") }
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val typingMembers: StateFlow<List<TypingMember>> = chatRepository.observeTyping(roomId, currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _messageDraft = MutableStateFlow("")
    val messageDraft: StateFlow<String> = _messageDraft.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _sendError = MutableStateFlow<String?>(null)
    val sendError: StateFlow<String?> = _sendError.asStateFlow()

    private var typingTimeoutJob: Job? = null

    fun onDraftChanged(newDraft: String, senderName: String) {
        _messageDraft.value = newDraft
        typingTimeoutJob?.cancel()
        if (newDraft.isBlank()) {
            chatRepository.setTyping(roomId, senderName, false)
        } else {
            chatRepository.setTyping(roomId, senderName, true)
            typingTimeoutJob = viewModelScope.launch {
                delay(4000L)
                chatRepository.setTyping(roomId, senderName, false)
            }
        }
    }

    fun sendMessage(senderName: String, senderAvatarColor: String) {
        val textToSend = _messageDraft.value.trim()
        if (textToSend.isEmpty() || _isSending.value) return

        viewModelScope.launch {
            _isSending.value = true
            _sendError.value = null
            typingTimeoutJob?.cancel()
            val result = chatRepository.sendMessage(
                roomId = roomId,
                senderName = senderName,
                senderAvatarColor = senderAvatarColor,
                text = textToSend
            )
            _isSending.value = false
            result.fold(
                onSuccess = {
                    _messageDraft.value = ""
                },
                onFailure = { error ->
                    _sendError.value = error.localizedMessage ?: "Gửi tin nhắn thất bại"
                }
            )
        }
    }

    fun clearSendError() {
        _sendError.value = null
    }

    fun clearTyping(senderName: String = "") {
        typingTimeoutJob?.cancel()
        chatRepository.setTyping(roomId, senderName, false)
    }

    override fun onCleared() {
        super.onCleared()
        clearTyping()
    }
}
