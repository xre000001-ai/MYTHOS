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
import kotlinx.coroutines.flow.update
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
    val notice: String? = null,
    /** Live model list per provider, fetched from the provider itself the moment a key is saved. */
    val modelsByProvider: Map<String, List<String>> = emptyMap(),
    val loadingProvider: String? = null,
    val providerNotes: Map<String, String> = emptyMap(),
    val keyedProviders: Set<String> = emptySet(),
    val logVersion: Int = 0,
) {
    val provider: AiProviderSpec get() = AiProviders.byId(providerId)
    val models: List<String> get() = modelsByProvider[providerId].orEmpty()
    val modelsLoading: Boolean get() = loadingProvider == providerId
    val modelNotice: String? get() = providerNotes[providerId]
    val keyConfigured: Boolean get() = keyedProviders.contains(providerId)

    fun modelsFor(id: String): List<String> = modelsByProvider[id].orEmpty()
    fun noteFor(id: String): String? = providerNotes[id]
    fun keySet(id: String): Boolean = keyedProviders.contains(id)
    fun isLoading(id: String): Boolean = loadingProvider == id
}

/**
 * The orb's brain. MYTHOS never ships an AI service of its own: the user picks a provider, pastes
 * their own key, and every request goes phone → provider directly. Keys live encrypted in
 * [AiKeyStore] and never enter the settings backup.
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
            val extended = runCatching { repo.preferences.first().extended }.getOrNull()
            val providerId = AiProviders.all.firstOrNull { it.id == extended?.aiProvider }?.id
                ?: AiProviders.GROQ.id
            val spec = AiProviders.byId(providerId)
            val keyed = AiProviders.all.filter { keyStore.has(it.id) }.map { it.id }.toSet()
            _state.update {
                it.copy(
                    providerId = providerId,
                    model = extended?.aiModel?.ifBlank { spec.defaultModel } ?: spec.defaultModel,
                    customBaseUrl = extended?.aiCustomBaseUrl.orEmpty(),
                    keyedProviders = keyed,
                )
            }
            AiLog.add("panel opened · provider=$providerId · keys=${keyed.size}")
            // Any provider with a saved key can fill its list immediately, not just the active one.
            AiProviders.all.filter { keyed.contains(it.id) }.forEach { refreshModels(it) }
        }
    }

    // --- setup ----------------------------------------------------------------------------

    fun selectProvider(spec: AiProviderSpec) {
        if (_state.value.providerId == spec.id) return
        modelsJob?.cancel()
        _state.update {
            it.copy(
                providerId = spec.id,
                model = it.modelsFor(spec.id).firstOrNull() ?: spec.defaultModel,
                notice = null,
            )
        }
        persistSelection()
        if (keyStore.has(spec.id)) refreshModels(spec)
    }

    /** Used by the picker: a model choice belongs to its provider, so it activates that provider too. */
    fun chooseModel(spec: AiProviderSpec, modelId: String) {
        _state.update {
            it.copy(providerId = spec.id, model = modelId, notice = "${spec.label}: model set to $modelId")
        }
        persistSelection()
        if (keyStore.has(spec.id) && _state.value.modelsFor(spec.id).isEmpty()) refreshModels(spec)
    }

    fun updateModel(value: String) {
        _state.update { it.copy(model = value) }
    }

    fun updateCustomBaseUrl(value: String) {
        _state.update { it.copy(customBaseUrl = value) }
    }

    fun saveSelection() {
        persistSelection()
        _state.update { it.copy(notice = "Saved") }
    }

    /** Saves the key, then immediately asks the provider which models it can call. */
    fun saveKey(spec: AiProviderSpec, value: String): Boolean {
        val ok = keyStore.put(spec.id, value)
        if (!ok) {
            _state.update { it.copy(notice = "Could not save the key — the keystore on this device failed.") }
            return false
        }
        val hasKey = keyStore.has(spec.id)
        val keyed = _state.value.keyedProviders.toMutableSet().apply {
            if (hasKey) add(spec.id) else remove(spec.id)
        }
        _state.update {
            it.copy(
                keyedProviders = keyed,
                modelsByProvider = if (hasKey) it.modelsByProvider else it.modelsByProvider - spec.id,
                notice = if (value.isBlank()) "${spec.label}: key removed" else "${spec.label}: key saved",
            )
        }
        AiLog.add("key ${if (hasKey) "saved" else "removed"} for ${spec.label}")
        if (hasKey) {
            if (_state.value.providerId != spec.id) selectProvider(spec)
            refreshModels(spec)
        }
        return true
    }

    fun storedKey(providerId: String): String = keyStore.get(providerId)

    /**
     * Pulls the live model list for [spec] — called after a key is saved, when the panel opens, and
     * whenever the user taps reload. This is what removes the need to type a model id.
     */
    fun refreshModels(spec: AiProviderSpec, keyOverride: String = "") {
        val key = keyOverride.ifBlank { keyStore.get(spec.id) }
        if (key.isBlank()) {
            _state.update {
                it.copy(
                    loadingProvider = null,
                    providerNotes = it.providerNotes + (spec.id to "${spec.label}: add a key to load models."),
                )
            }
            return
        }
        modelsJob?.cancel()
        modelsJob = viewModelScope.launch {
            _state.update { it.copy(loadingProvider = spec.id) }
            val result = transport.listModels(
                spec = spec,
                apiKey = key,
                baseUrlOverride = _state.value.customBaseUrl,
            )
            bumpLog()
            result.fold(
                onSuccess = { ids ->
                    val current = _state.value.model
                    val chosen = when {
                        _state.value.providerId != spec.id -> _state.value.model
                        ids.contains(current) -> current
                        ids.contains(spec.defaultModel) -> spec.defaultModel
                        else -> ids.firstOrNull() ?: spec.defaultModel
                    }
                    _state.update {
                        it.copy(
                            modelsByProvider = it.modelsByProvider + (spec.id to ids),
                            loadingProvider = null,
                            providerNotes = it.providerNotes +
                                (spec.id to "${spec.label}: ${ids.size} models loaded from the provider"),
                            model = chosen,
                        )
                    }
                    persistSelection()
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            loadingProvider = null,
                            providerNotes = it.providerNotes +
                                (spec.id to (error.message ?: "${spec.label}: could not load models.")),
                        )
                    }
                },
            )
        }
    }

    fun testKey(spec: AiProviderSpec, key: String, model: String, baseUrl: String) {
        viewModelScope.launch {
            val effectiveKey = key.ifBlank { keyStore.get(spec.id) }
            val effectiveModel = model.ifBlank { _state.value.modelsFor(spec.id).firstOrNull().orEmpty() }
                .ifBlank { spec.defaultModel }
            _state.update { it.copy(sending = true, notice = "Testing ${spec.label}…") }
            val result = transport.probe(
                spec = spec,
                apiKey = effectiveKey,
                model = effectiveModel,
                baseUrl = if (spec.userSuppliedBaseUrl) baseUrl else spec.baseUrl,
            )
            bumpLog()
            _state.update {
                it.copy(
                    sending = false,
                    notice = result.fold(
                        onSuccess = { reply -> "${spec.label}: works ✓ (${effectiveModel}) ${reply.take(60)}" },
                        onFailure = { error -> error.message ?: "${spec.label}: connection failed" },
                    ),
                )
            }
        }
    }

    // --- diagnostics ----------------------------------------------------------------------

    fun diagnostics(): List<String> = AiLog.snapshot()

    fun clearDiagnostics() {
        AiLog.clear()
        bumpLog()
    }

    /** Resolves and TLS-connects every provider host, so a blocked network is obvious. */
    fun runNetworkCheck() {
        viewModelScope.launch {
            _state.update { it.copy(sending = true, notice = "Checking network reachability…") }
            val hosts = listOf("api.groq.com", "generativelanguage.googleapis.com", "api.z.ai", "api.openai.com")
            val results = hosts.map { host -> transport.reachable(host) }
            results.forEach { AiLog.add(it) }
            AiLog.add("network check finished · ${results.count { it.startsWith("ok") }}/${hosts.size} reachable")
            bumpLog()
            _state.update { it.copy(sending = false, notice = "Network check finished — see Diagnostics.") }
        }
    }

    private fun bumpLog() {
        _state.update { it.copy(logVersion = it.logVersion + 1) }
    }

    fun clearChat() {
        streamJob?.cancel()
        _state.update { it.copy(messages = emptyList(), sending = false) }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun dismissModelNotice() {
        _state.update { it.copy(notice = null) }
    }

    // --- chat -----------------------------------------------------------------------------

    fun send(text: String) {
        val prompt = text.trim()
        if (prompt.isEmpty() || _state.value.sending) return
        val spec = _state.value.provider
        val key = keyStore.get(spec.id)
        if (key.isBlank()) {
            _state.update { it.copy(notice = "${spec.label}: add a key first — API keys tab.") }
            return
        }

        val firstChoice = _state.value.model.ifBlank {
            _state.value.modelsFor(spec.id).firstOrNull() ?: spec.defaultModel
        }
        val userMessage = AiMessage(nextId++, "user", prompt)
        val assistant = AiMessage(nextId++, "assistant", "", streaming = true)
        val history = _state.value.messages.filter { it.error == null } + userMessage
        _state.update {
            it.copy(
                messages = it.messages + userMessage + assistant,
                sending = true,
                notice = null,
                model = firstChoice,
            )
        }

        streamJob = viewModelScope.launch {
            val turns = history.map { ChatTurn(it.role, it.text) }
            var failed = attempt(spec, key, firstChoice, turns, assistant.id)

            // A dead model id is the single most common failure, and the list is already on screen.
            if (failed != null && (failed.kind == AiFailure.Kind.MODEL || failed.kind == AiFailure.Kind.CONFIG)) {
                val alternatives = _state.value.modelsFor(spec.id).filterNot { it == firstChoice }
                val next = alternatives.firstOrNull()
                if (next != null) {
                    AiLog.add("retrying with $next after ${failed.kind}")
                    _state.update {
                        it.copy(model = next, notice = "${spec.label}: $firstChoice failed — switched to $next")
                    }
                    persistSelection()
                    updateAssistant(assistant.id, "", streaming = true, error = null)
                    failed = attempt(spec, key, next, turns, assistant.id)
                }
            }

            updateAssistant(
                id = assistant.id,
                text = _state.value.messages.firstOrNull { it.id == assistant.id }?.text.orEmpty(),
                streaming = false,
                error = failed?.message,
            )
            _state.update { it.copy(sending = false) }
            bumpLog()
        }
    }

    /** Streams one turn into the bubble, returning the failure if the answer never arrived. */
    private suspend fun attempt(
        spec: AiProviderSpec,
        key: String,
        model: String,
        turns: List<ChatTurn>,
        assistantId: Long,
    ): AiFailure? {
        var accumulated = ""
        var failure: AiFailure? = null
        transport.stream(
            spec = spec,
            apiKey = key,
            model = model,
            baseUrlOverride = _state.value.customBaseUrl,
            system = SYSTEM_PROMPT,
            turns = turns,
        ).collect { event ->
            when (event) {
                is AiEvent.Delta -> {
                    accumulated += event.text
                    updateAssistant(assistantId, accumulated, streaming = true, error = null)
                }
                is AiEvent.Failure -> failure = event.failure
                AiEvent.Done -> Unit
            }
        }
        val problem = failure
        if (problem != null && accumulated.isBlank()) return problem
        if (accumulated.isBlank()) {
            return AiFailure(AiFailure.Kind.SERVER, "${spec.label}: the model replied with nothing.")
        }
        return null
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        _state.update { current ->
            current.copy(
                messages = current.messages.map { if (it.streaming) it.copy(streaming = false) else it },
                sending = false,
            )
        }
    }

    private fun updateAssistant(id: Long, text: String, streaming: Boolean, error: String?) {
        _state.update { current ->
            current.copy(
                messages = current.messages.map { message ->
                    if (message.id == id) message.copy(text = text, streaming = streaming, error = error)
                    else message
                },
            )
        }
    }

    private fun persistSelection() {
        val current = _state.value
        viewModelScope.launch {
            runCatching {
                repo.updateExtended { ext ->
                    ext.copy(
                        aiProvider = current.providerId,
                        aiModel = current.model.trim(),
                        aiCustomBaseUrl = if (current.provider.userSuppliedBaseUrl) {
                            current.customBaseUrl.trim()
                        } else {
                            ""
                        },
                    )
                }
            }
        }
    }

    private companion object {
        const val SYSTEM_PROMPT =
            "You are MYTHOS, a concise in-app assistant inside a media streaming app. " +
                "Answer briefly and helpfully. If you do not know something, say so plainly."
    }
}
