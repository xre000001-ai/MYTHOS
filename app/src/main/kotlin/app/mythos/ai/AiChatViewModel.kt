package app.mythos.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.preferences.MythosPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One bubble in the transcript. [streaming] is true while tokens are still arriving. */
data class AiMessage(
    val id: Long,
    val role: String,
    val text: String,
    val streaming: Boolean = false,
    val error: String? = null,
) {
    val isUser: Boolean get() = role == "user"
}

data class AiUiState(
    val providerId: String = AiProviders.GROQ.id,
    val model: String = AiProviders.GROQ.defaultModel,
    val customBaseUrl: String = "",
    val messages: List<AiMessage> = emptyList(),
    val sending: Boolean = false,
    val keyConfigured: Boolean = false,
    val notice: String? = null,
    /** Live model list for the active provider, filled the moment a key is saved. */
    val models: List<String> = emptyList(),
    val modelsLoading: Boolean = false,
    val modelNotice: String? = null,
) {
    val provider: AiProviderSpec get() = AiProviders.byId(providerId)
    val modelCount: Int get() = models.size
}

/**
 * The orb's brain. MYTHOS never ships an AI service of its own: the user picks a provider, pastes
 * their own key, and every request goes phone → provider directly. Keys are stored encrypted by
 * [AiKeyStore] and never written into the settings backup.
 */
@HiltViewModel
class AiChatViewModel @Inject constructor(
    private val transport: AiTransport,
    private val keyStore: AiKeyStore,
    private val repo: MythosPreferencesRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AiUiState())
    val state: StateFlow<AiUiState> = _state.asStateFlow()

    private var streamJob: Job? = null
    private var modelsJob: Job? = null
    private var nextId = 1L

    init {
        viewModelScope.launch {
            val ext = repo.preferences.first().extended
            val providerId = AiProviders.all.firstOrNull { it.id == ext.aiProvider }?.id ?: AiProviders.GROQ.id
            val spec = AiProviders.byId(providerId)
            _state.value = _state.value.copy(
                providerId = providerId,
                model = ext.aiModel.ifBlank { spec.defaultModel },
                customBaseUrl = ext.aiCustomBaseUrl,
                keyConfigured = keyStore.has(providerId),
            )
            // A saved key means the model list can load straight away on cold start.
            if (keyStore.has(providerId)) refreshModels(spec, keyStore.get(providerId))
        }
    }

    // --- setup ----------------------------------------------------------------------------

    fun selectProvider(spec: AiProviderSpec) {
        modelsJob?.cancel()
        val hasKey = keyStore.has(spec.id)
        _state.value = _state.value.copy(
            providerId = spec.id,
            model = if (_state.value.providerId == spec.id && _state.value.model.isNotBlank()) {
                _state.value.model
            } else {
                spec.defaultModel
            },
            keyConfigured = hasKey,
            models = emptyList(),
            modelsLoading = false,
            modelNotice = null,
            notice = null,
        )
        persistSelection()
        if (hasKey) refreshModels(spec, keyStore.get(spec.id))
    }

    fun updateModel(value: String) {
        _state.value = _state.value.copy(model = value)
    }

    fun updateCustomBaseUrl(value: String) {
        _state.value = _state.value.copy(customBaseUrl = value)
    }

    fun saveSelection() {
        persistSelection()
        _state.value = _state.value.copy(notice = "Saved")
    }

    /** Saves the key, then immediately asks the provider which models it can call. */
    fun saveKey(spec: AiProviderSpec, value: String): Boolean {
        val ok = keyStore.put(spec.id, value)
        if (!ok) {
            _state.value = _state.value.copy(notice = "Could not save the key — this device's keystore failed")
            return false
        }
        val hasKey = keyStore.has(spec.id)
        _state.value = _state.value.copy(
            keyConfigured = hasKey,
            models = if (hasKey) _state.value.models else emptyList(),
            notice = if (value.isBlank()) "${spec.label}: key removed" else "${spec.label}: key saved",
        )
        if (hasKey) refreshModels(spec, value)
        return true
    }

    fun storedKey(providerId: String): String = keyStore.get(providerId)

    /**
     * Pulls the live model list for [spec]. Called automatically after a key is saved and when the
     * panel opens with a key already present, so nobody has to type a model id by hand.
     */
    fun refreshModels(spec: AiProviderSpec, keyOverride: String = "") {
        val key = keyOverride.ifBlank { keyStore.get(spec.id) }
        if (key.isBlank()) {
            _state.value = _state.value.copy(
                models = emptyList(),
                modelsLoading = false,
                modelNotice = "${spec.label}: add a key to load the model list.",
            )
            return
        }
        modelsJob?.cancel()
        modelsJob = viewModelScope.launch {
            _state.value = _state.value.copy(modelsLoading = true, modelNotice = null)
            val result = transport.listModels(
                spec = spec,
                apiKey = key,
                baseUrlOverride = _state.value.customBaseUrl,
            )
            result.fold(
                onSuccess = { ids ->
                    val current = _state.value.model
                    val stillValid = ids.contains(current)
                    val chosen = when {
                        stillValid -> current
                        ids.contains(spec.defaultModel) -> spec.defaultModel
                        else -> ids.first()
                    }
                    _state.value = _state.value.copy(
                        models = ids,
                        modelsLoading = false,
                        modelNotice = "${ids.size} models found",
                        model = if (_state.value.providerId == spec.id) chosen else _state.value.model,
                    )
                    if (_state.value.providerId == spec.id) persistSelection()
                },
                onFailure = { error ->
                    _state.value = _state.value.copy(
                        modelsLoading = false,
                        modelNotice = error.message ?: "${spec.label}: could not load the model list.",
                    )
                },
            )
        }
    }

    fun testKey(spec: AiProviderSpec, key: String, model: String, baseUrl: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(sending = true, notice = "Testing connection…")
            val effectiveKey = key.ifBlank { keyStore.get(spec.id) }
            val effectiveModel = model.ifBlank { _state.value.models.firstOrNull().orEmpty() }
                .ifBlank { spec.defaultModel }
            val result = transport.probe(
                spec = spec,
                apiKey = effectiveKey,
                model = effectiveModel,
                baseUrl = if (spec.userSuppliedBaseUrl) baseUrl else spec.baseUrl,
            )
            _state.value = _state.value.copy(
                sending = false,
                notice = result.fold(
                    onSuccess = { "${spec.label}: connection OK ✓" },
                    onFailure = { it.message ?: "${spec.label}: connection failed" },
                ),
            )
        }
    }

    fun clearChat() {
        streamJob?.cancel()
        _state.value = _state.value.copy(messages = emptyList(), sending = false)
    }

    fun dismissNotice() {
        _state.value = _state.value.copy(notice = null)
    }

    fun dismissModelNotice() {
        _state.value = _state.value.copy(modelNotice = null)
    }

    // --- chat -----------------------------------------------------------------------------

    fun send(text: String) {
        val prompt = text.trim()
        if (prompt.isEmpty() || _state.value.sending) return
        val spec = _state.value.provider
        val key = keyStore.get(spec.id)
        if (key.isBlank()) {
            _state.value = _state.value.copy(notice = "${spec.label}: add a key first (API key tab).")
            return
        }

        val userMessage = AiMessage(nextId++, "user", prompt)
        val assistant = AiMessage(nextId++, "assistant", "", streaming = true)
        val history = _state.value.messages.filter { it.error == null } + userMessage
        _state.value = _state.value.copy(
            messages = _state.value.messages + userMessage + assistant,
            sending = true,
            notice = null,
        )

        streamJob = viewModelScope.launch {
            val turns = history.map { ChatTurn(it.role, it.text) }
            var accumulated = ""
            var failureText: String? = null
            transport.stream(
                spec = spec,
                apiKey = key,
                model = _state.value.model,
                baseUrlOverride = _state.value.customBaseUrl,
                system = SYSTEM_PROMPT,
                turns = turns,
            ).collect { event ->
                when (event) {
                    is AiEvent.Delta -> {
                        accumulated += event.text
                        updateAssistant(assistant.id, accumulated, streaming = true, error = null)
                    }
                    is AiEvent.Failure -> failureText = event.failure.message
                    AiEvent.Done -> Unit
                }
            }
            updateAssistant(id = assistant.id, text = accumulated, streaming = false, error = failureText)
            _state.value = _state.value.copy(sending = false)
        }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        val messages = _state.value.messages.map { message ->
            if (message.streaming) message.copy(streaming = false) else message
        }
        _state.value = _state.value.copy(messages = messages, sending = false)
    }

    private fun updateAssistant(id: Long, text: String, streaming: Boolean, error: String?) {
        _state.value = _state.value.copy(
            messages = _state.value.messages.map { message ->
                if (message.id == id) message.copy(text = text, streaming = streaming, error = error) else message
            },
        )
    }

    private fun persistSelection() {
        val current = _state.value
        viewModelScope.launch {
            repo.updateExtended { ext ->
                ext.copy(
                    aiProvider = current.providerId,
                    aiModel = current.model.trim(),
                    aiCustomBaseUrl = if (current.provider.userSuppliedBaseUrl) current.customBaseUrl.trim() else "",
                )
            }
        }
    }

    private companion object {
        const val SYSTEM_PROMPT =
            "You are MYTHOS, a concise in-app assistant inside a media streaming app. " +
                "Answer briefly and helpfully. If you do not know something, say so plainly."
    }
}
