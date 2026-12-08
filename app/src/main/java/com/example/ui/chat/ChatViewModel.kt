package com.example.ui.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FirebaseAiTranslationService
import com.example.data.ai.MessageTranslationService
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.GalleryPhoto
import com.example.data.model.UserProfile
import com.example.data.repository.SogoDataSource
import com.example.data.repository.SogoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val partnerProfile: UserProfile? = null,
    val conversationId: String? = null,
    val activeConversation: Conversation? = null,
    val messages: List<ChatMessage> = emptyList(),
    val partnerGalleryPhotos: List<GalleryPhoto> = emptyList(),
    val isPartnerTyping: Boolean = false,
    val inputText: String = "",
    val replyingToMessage: ChatMessage? = null,
    val messageSearchQuery: String = "",
    val translatingMessageIds: Set<String> = emptySet(),
    val translatedMessagesById: Map<String, String> = emptyMap(),
    val translationErrorsById: Map<String, String> = emptyMap(),
    val isSending: Boolean = false,
    val isLoadingOlderMessages: Boolean = false,
    val hasMoreOlderMessages: Boolean = false,
    val isBlocked: Boolean = false,
    val isBlockedByMe: Boolean = false,
    val reportSubmitted: Boolean = false,
    val isSubmittingContentReport: Boolean = false,
    val contentReportSubmitted: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    application: Application,
    private val repository: SogoDataSource,
    private val translationService: MessageTranslationService = FirebaseAiTranslationService()
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, SogoRepository(application))

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val activePartner = MutableStateFlow<UserProfile?>(null)
    private val _olderMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _blockedUserIds = MutableStateFlow<Set<String>>(emptySet())
    private val _myBlockedUserIds = MutableStateFlow<Set<String>>(emptySet())
    private val markedReadMessageIds = mutableSetOf<String>()

    private var typingIdleJob: Job? = null
    private var lastTypingSentAtMs: Long = 0L
    private var partnerGalleryJob: Job? = null

    init {
        if (repository.getCurrentUserId() != null) {
            viewModelScope.launch {
                try {
                    repository.observeBlockedUserIds().collect { blocked ->
                        _blockedUserIds.value = blocked
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            viewModelScope.launch {
                try {
                    repository.observeMyBlockedUserIds().collect { myBlocked ->
                        _myBlockedUserIds.value = myBlocked
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }

        // Keep isBlocked / isBlockedByMe synced reactively with active partner
        viewModelScope.launch {
            combine(
                activePartner,
                _blockedUserIds,
                _myBlockedUserIds
            ) { partner, blocked, myBlocked ->
                Triple(partner?.userId, blocked, myBlocked)
            }.collect { (partnerId, blocked, myBlocked) ->
                if (partnerId == null) return@collect
                val blockedPair = blocked.contains(partnerId)
                val blockedByMe = myBlocked.contains(partnerId)
                _uiState.update { state ->
                    if (state.partnerProfile?.userId == partnerId) {
                        state.copy(
                            isBlocked = blockedPair,
                            isBlockedByMe = blockedByMe,
                            isPartnerTyping = if (blockedPair) false else state.isPartnerTyping,
                            messages = if (blockedPair) {
                                state.messages.filterNot { it.senderId == partnerId || blocked.contains(it.senderId) }
                            } else {
                                state.messages.filterNot { blocked.contains(it.senderId) }
                            }
                        )
                    } else state
                }
            }
        }

        // Observe messages only when partner is non-null AND not blocked
        viewModelScope.launch {
            combine(
                activePartner,
                _blockedUserIds
            ) { partner, blocked ->
                val isBlocked = partner != null && blocked.contains(partner.userId)
                partner to isBlocked
            }
                .distinctUntilChanged { old, new ->
                    old.first?.userId == new.first?.userId && old.second == new.second
                }
                .flatMapLatest { (partner, isBlocked) ->
                    if (partner == null) {
                        emptyFlow()
                    } else if (isBlocked) {
                        flow {
                            emit(emptyList<ChatMessage>())
                        }
                    } else {
                        flow {
                            repository.getCurrentUserId() ?: return@flow
                            val convId = repository.ensureConversationExists(partner.userId)
                            if (activePartner.value?.userId != partner.userId) return@flow
                            _uiState.update { state ->
                                if (state.partnerProfile?.userId == partner.userId) {
                                    state.copy(conversationId = convId)
                                } else state
                            }
                            try {
                                repository.markConversationRead(convId)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {}
                            emitAll(repository.observeMessages(convId))
                        }.catch { error ->
                            if (error is CancellationException) throw error
                            if (activePartner.value?.userId == partner.userId) {
                                val blockedNow = _blockedUserIds.value.contains(partner.userId)
                                _uiState.update {
                                    it.copy(
                                        isBlocked = it.isBlocked || blockedNow,
                                        messages = if (blockedNow) emptyList() else it.messages,
                                        errorMessage = if (blockedNow) null else (error.message ?: "Unable to load messages.")
                                    )
                                }
                            }
                        }
                    }
                }.collect { msgList ->
                    val partnerId = activePartner.value?.userId ?: return@collect
                    val convId = _uiState.value.conversationId
                    val blockedNow = _blockedUserIds.value
                    val isBlockedPair = blockedNow.contains(partnerId)
                    val mergedMessages = if (isBlockedPair) {
                        emptyList()
                    } else {
                        (_olderMessages.value + msgList)
                            .associateBy { it.messageId }
                            .values
                            .filterNot { blockedNow.contains(it.senderId) }
                            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    }

                    _uiState.update { state ->
                        if (state.partnerProfile?.userId == partnerId) {
                            state.copy(
                                isBlocked = isBlockedPair,
                                messages = mergedMessages,
                                hasMoreOlderMessages = !isBlockedPair && (msgList.size >= 100 || state.hasMoreOlderMessages)
                            )
                        } else state
                    }

                    val filteredMessages = mergedMessages

                    // Do not mark messages from a blocked user as read
                    if (convId != null && !isBlockedPair) {
                        var hasUnreadIncoming = false
                        filteredMessages
                            .filter { it.senderId == partnerId && !it.isRead }
                            .forEach { msg ->
                                hasUnreadIncoming = true
                                if (markedReadMessageIds.add(msg.messageId)) {
                                    viewModelScope.launch {
                                        try {
                                            repository.markMessageAsRead(convId, msg.messageId)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            markedReadMessageIds.remove(msg.messageId)
                                        }
                                    }
                                }
                            }
                        if (hasUnreadIncoming) {
                            viewModelScope.launch {
                                try {
                                    repository.markConversationRead(convId)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }
        }

        // Observe live conversation metadata & partner typing indicator
        viewModelScope.launch {
            _uiState
                .map { it.conversationId to (it.partnerProfile?.userId to it.isBlocked) }
                .distinctUntilChanged()
                .flatMapLatest { (convId, pair) ->
                    val partnerId = pair.first
                    val isBlocked = pair.second
                    if (convId.isNullOrBlank() || partnerId.isNullOrBlank() || isBlocked) {
                        emptyFlow()
                    } else {
                        repository.observeConversation(convId)
                            .map { conv ->
                                val ts = conv?.typingByUid?.get(partnerId)?.toDate()?.time
                                val typing = ts != null && (System.currentTimeMillis() - ts) <= TYPING_TTL_MS
                                conv to typing
                            }
                            .catch { err ->
                                if (err is CancellationException) throw err
                                emit(null to false)
                            }
                    }
                }.collect { (conv, typing) ->
                    _uiState.update { it.copy(activeConversation = conv, isPartnerTyping = typing) }
                }
        }
    }

    fun initializeChat(partner: UserProfile, myProfile: UserProfile? = null) {
        val previousPartnerId = activePartner.value?.userId
        val blockedNow = _blockedUserIds.value.contains(partner.userId)
        val blockedByMe = _myBlockedUserIds.value.contains(partner.userId)
        if (previousPartnerId != partner.userId) {
            markedReadMessageIds.clear()
            typingIdleJob?.cancel()
            lastTypingSentAtMs = 0L
            _olderMessages.value = emptyList()
            _uiState.value = ChatUiState(
                partnerProfile = partner,
                isBlocked = blockedNow,
                isBlockedByMe = blockedByMe
            )
            activePartner.value = partner

            partnerGalleryJob?.cancel()
            partnerGalleryJob = viewModelScope.launch {
                try {
                    repository.observeGalleryPhotos(partner.userId).collect { photos ->
                        if (activePartner.value?.userId == partner.userId) {
                            _uiState.update { it.copy(partnerGalleryPhotos = photos) }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            if (!blockedNow && myProfile != null) {
                viewModelScope.launch {
                    try {
                        repository.recordProfileVisit(partner.userId, myProfile)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    partnerProfile = partner,
                    isBlocked = blockedNow,
                    isBlockedByMe = blockedByMe
                )
            }
        }
    }

    fun clearActiveChat() {
        val prevConvId = _uiState.value.conversationId
        typingIdleJob?.cancel()
        partnerGalleryJob?.cancel()
        markedReadMessageIds.clear()
        _olderMessages.value = emptyList()
        activePartner.value = null
        _uiState.value = ChatUiState()
        if (!prevConvId.isNullOrBlank()) {
            viewModelScope.launch {
                try {
                    repository.setTypingStatus(prevConvId, false)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearReportSubmitted() {
        _uiState.update { it.copy(reportSubmitted = false) }
    }

    fun clearContentReportSubmitted() {
        _uiState.update { it.copy(contentReportSubmitted = false) }
    }

    fun onInputTextChanged(text: String) {
        _uiState.update { it.copy(inputText = text) }
        val convId = _uiState.value.conversationId ?: return
        if (_uiState.value.isBlocked) return

        val now = System.currentTimeMillis()
        typingIdleJob?.cancel()
        if (text.isBlank()) {
            lastTypingSentAtMs = 0L
            viewModelScope.launch {
                try {
                    repository.setTypingStatus(convId, false)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        } else {
            if (now - lastTypingSentAtMs >= TYPING_THROTTLE_MS) {
                lastTypingSentAtMs = now
                viewModelScope.launch {
                    try {
                        repository.setTypingStatus(convId, true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}
                }
            }
            typingIdleJob = viewModelScope.launch {
                delay(TYPING_IDLE_CLEAR_MS)
                lastTypingSentAtMs = 0L
                try {
                    repository.setTypingStatus(convId, false)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
    }

    fun setReplyingToMessage(message: ChatMessage?) {
        _uiState.update { it.copy(replyingToMessage = message) }
    }

    fun updateMessageSearchQuery(query: String) {
        _uiState.update { it.copy(messageSearchQuery = query) }
    }

    fun acceptMessageRequest() {
        val convId = _uiState.value.conversationId ?: return
        viewModelScope.launch {
            try {
                repository.respondToMessageRequest(convId, accept = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Could not accept message request.") }
            }
        }
    }

    fun declineMessageRequest(onDeclined: () -> Unit = {}) {
        val convId = _uiState.value.conversationId ?: return
        viewModelScope.launch {
            try {
                repository.respondToMessageRequest(convId, accept = false)
                onDeclined()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Could not decline message request.") }
            }
        }
    }

    fun translateMessage(messageId: String, text: String, targetLanguageCode: String) {
        if (messageId.isBlank() || text.isBlank()) return
        if (_uiState.value.translatingMessageIds.contains(messageId)) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    translatingMessageIds = it.translatingMessageIds + messageId,
                    translationErrorsById = it.translationErrorsById - messageId
                )
            }
            val result = translationService.translateMessage(text, targetLanguageCode)
            _uiState.update { state ->
                val remaining = state.translatingMessageIds - messageId
                result.fold(
                    onSuccess = { translated ->
                        state.copy(
                            translatingMessageIds = remaining,
                            translatedMessagesById = state.translatedMessagesById + (messageId to translated),
                            translationErrorsById = state.translationErrorsById - messageId
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            translatingMessageIds = remaining,
                            translationErrorsById = state.translationErrorsById + (
                                messageId to (error.message ?: "Translation failed.")
                                )
                        )
                    }
                )
            }
        }
    }

    fun clearTranslatedMessage(messageId: String) {
        _uiState.update { state ->
            state.copy(
                translatedMessagesById = state.translatedMessagesById - messageId,
                translationErrorsById = state.translationErrorsById - messageId
            )
        }
    }

    fun sendTextMessage() {
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty()) return
        val partner = _uiState.value.partnerProfile ?: return
        val partnerId = partner.userId
        if (_uiState.value.isBlocked || _blockedUserIds.value.contains(partnerId)) {
            _uiState.update { it.copy(errorMessage = "Messaging is restricted because this user is blocked.") }
            return
        }
        val convId = _uiState.value.conversationId ?: return
        val replyTarget = _uiState.value.replyingToMessage

        typingIdleJob?.cancel()
        lastTypingSentAtMs = 0L
        _uiState.update {
            it.copy(
                inputText = "",
                replyingToMessage = null,
                isSending = true,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            try {
                if (replyTarget != null) {
                    val replySenderName = if (replyTarget.senderId == partnerId) {
                        partner.displayName
                    } else {
                        "You"
                    }
                    repository.sendReplyMessage(
                        conversationId = convId,
                        receiverId = partnerId,
                        content = text,
                        type = "TEXT",
                        mediaUrl = null,
                        replyToMessageId = replyTarget.messageId,
                        replyToSenderName = replySenderName,
                        replyToContent = replyTarget.content
                    )
                } else {
                    repository.sendMessage(
                        conversationId = convId,
                        receiverId = partnerId,
                        content = text,
                        type = "TEXT"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        inputText = if (state.inputText.isBlank()) text else state.inputText,
                        replyingToMessage = state.replyingToMessage ?: replyTarget,
                        errorMessage = e.message ?: "Failed to send message."
                    )
                }
            } finally {
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    fun sendImageMessage(imageDataUri: String, caption: String = "") {
        val safeUri = imageDataUri.trim()
        if (safeUri.isBlank() || safeUri.length > 65000) {
            _uiState.update { it.copy(errorMessage = "Selected image is too large or invalid.") }
            return
        }
        val partnerId = _uiState.value.partnerProfile?.userId ?: return
        if (_uiState.value.isBlocked || _blockedUserIds.value.contains(partnerId)) {
            _uiState.update { it.copy(errorMessage = "Messaging is restricted because this user is blocked.") }
            return
        }
        val convId = _uiState.value.conversationId ?: return

        _uiState.update { it.copy(isSending = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                repository.sendMessage(
                    conversationId = convId,
                    receiverId = partnerId,
                    content = caption.trim().ifBlank { "📷 Photo" },
                    type = "IMAGE",
                    mediaUrl = safeUri
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Failed to send photo.") }
            } finally {
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    fun getCurrentUserId(): String? = repository.getCurrentUserId()

    fun toggleMessageReaction(messageId: String, emoji: String) {
        val partnerId = _uiState.value.partnerProfile?.userId ?: return
        if (_uiState.value.isBlocked || _blockedUserIds.value.contains(partnerId)) return
        val convId = _uiState.value.conversationId ?: return
        viewModelScope.launch {
            try {
                repository.toggleChatMessageReaction(convId, messageId, emoji)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Could not add emoji reaction.") }
            }
        }
    }

    fun loadOlderMessages() {
        val convId = _uiState.value.conversationId ?: return
        if (_uiState.value.isBlocked || _uiState.value.isLoadingOlderMessages) return
        val earliestTimestamp = _uiState.value.messages
            .mapNotNull { it.createdAt }
            .minByOrNull { it.toDate().time }
            ?: return

        _uiState.update { it.copy(isLoadingOlderMessages = true) }
        viewModelScope.launch {
            try {
                val olderBatch = repository.loadOlderMessages(
                    conversationId = convId,
                    beforeCreatedAt = earliestTimestamp,
                    pageSize = OLDER_MESSAGES_PAGE_SIZE
                )
                if (olderBatch.isNotEmpty()) {
                    _olderMessages.value = (olderBatch + _olderMessages.value)
                        .associateBy { it.messageId }
                        .values
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    _uiState.update { state ->
                        val merged = (_olderMessages.value + state.messages)
                            .associateBy { it.messageId }
                            .values
                            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                        state.copy(
                            messages = merged,
                            hasMoreOlderMessages = olderBatch.size >= OLDER_MESSAGES_PAGE_SIZE.toInt()
                        )
                    }
                } else {
                    _uiState.update { it.copy(hasMoreOlderMessages = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Could not load earlier messages.") }
            } finally {
                _uiState.update { it.copy(isLoadingOlderMessages = false) }
            }
        }
    }

    fun unsendMessage(messageId: String) {
        val convId = _uiState.value.conversationId ?: return
        val myUid = repository.getCurrentUserId() ?: return
        val target = _uiState.value.messages.firstOrNull { it.messageId == messageId } ?: return
        if (target.senderId != myUid || target.isDeleted) return

        viewModelScope.launch {
            try {
                repository.unsendMessage(convId, messageId)
                _olderMessages.update { list ->
                    list.map { msg ->
                        if (msg.messageId == messageId) {
                            msg.copy(content = "Message unsent", mediaUrl = null, isDeleted = true)
                        } else msg
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { msg ->
                            if (msg.messageId == messageId) {
                                msg.copy(content = "Message unsent", mediaUrl = null, isDeleted = true)
                            } else msg
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Could not unsend message.") }
            }
        }
    }

    fun sendSticker(sticker: String) {
        val partnerId = _uiState.value.partnerProfile?.userId ?: return
        if (_uiState.value.isBlocked || _blockedUserIds.value.contains(partnerId)) {
            _uiState.update { it.copy(errorMessage = "Messaging is restricted because this user is blocked.") }
            return
        }
        val convId = _uiState.value.conversationId ?: return

        viewModelScope.launch {
            try {
                repository.sendMessage(
                    conversationId = convId,
                    receiverId = partnerId,
                    content = sticker,
                    type = "STICKER"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Failed to send sticker.") }
            }
        }
    }

    // --- Safety: Block & Report ---

    fun blockCurrentMember(onBlocked: () -> Unit = {}) {
        val partnerId = _uiState.value.partnerProfile?.userId ?: return
        viewModelScope.launch {
            try {
                repository.blockUser(partnerId)
                _blockedUserIds.value = _blockedUserIds.value + partnerId
                _myBlockedUserIds.value = _myBlockedUserIds.value + partnerId
                _uiState.update {
                    it.copy(
                        isBlocked = true,
                        isBlockedByMe = true,
                        isPartnerTyping = false,
                        messages = emptyList(),
                        errorMessage = null
                    )
                }
                onBlocked()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Failed to block member.") }
            }
        }
    }

    fun unblockCurrentMember() {
        val partnerId = _uiState.value.partnerProfile?.userId ?: return
        viewModelScope.launch {
            try {
                repository.unblockUser(partnerId)
                _myBlockedUserIds.value = _myBlockedUserIds.value - partnerId
                _blockedUserIds.value = _blockedUserIds.value - partnerId
                _uiState.update {
                    it.copy(
                        isBlocked = _blockedUserIds.value.contains(partnerId),
                        isBlockedByMe = false,
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Failed to unblock member.") }
            }
        }
    }

    fun reportCurrentMember(reason: String, details: String) {
        val partnerId = _uiState.value.partnerProfile?.userId ?: return
        viewModelScope.launch {
            try {
                repository.reportUser(partnerId, reason, details)
                _uiState.update { it.copy(reportSubmitted = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Failed to submit report.") }
            }
        }
    }

    fun reportMessageContent(message: ChatMessage, reason: String, details: String) {
        val convId = _uiState.value.conversationId ?: message.conversationId
        if (convId.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Conversation is not ready yet. Please try again.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingContentReport = true, errorMessage = null) }
            try {
                repository.reportChatContent(
                    conversationId = convId,
                    message = message,
                    reason = reason,
                    details = details
                )
                _uiState.update { it.copy(contentReportSubmitted = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "Failed to report content for moderation.")
                }
            } finally {
                _uiState.update { it.copy(isSubmittingContentReport = false) }
            }
        }
    }

    companion object {
        private const val TYPING_TTL_MS = 12_000L
        private const val TYPING_THROTTLE_MS = 3_000L
        private const val TYPING_IDLE_CLEAR_MS = 4_000L
        private const val OLDER_MESSAGES_PAGE_SIZE = 50L
    }
}
