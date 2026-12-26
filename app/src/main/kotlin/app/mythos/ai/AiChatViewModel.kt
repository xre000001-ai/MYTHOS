package app.mythos.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.ai.data.AiConversationStore
import app.mythos.ai.data.AiKeyStore
import app.mythos.ai.data.AiModelCatalog
import app.mythos.ai.data.AiUsageStore
import app.mythos.ai.data.StoredConversation
import app.mythos.ai.data.StoredMessage
import app.mythos.ai.domain.AiEvent
import app.mythos.ai.domain.AiFailure
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.ChatTurn
import app.mythos.ai.domain.ProviderHealth
import app.mythos.ai.engine.AiChatEngine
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
    val routeLabel: String? = null,
) {
    val isUser: Boolean get() = role == "user"
    val tokenEstimate: Int get() = (text.length / 4).coerceAtLeast(if (text.isBlank()) 0 else 1)
}

/** Where the inline picker is: closed, choosing a provider, or choosing a model. */
enum class PickerStep { CLOSED, PROVIDER, MODEL }

/** A row in the history list. */
data class AiSessionSummary(
    val id: Long,
    val title: String,
    val messageCount: Int,
    val updatedAt: Long,
)

/**
 * Everything the panel renders. One immutable snapshot, so Compose never has to ask the network,
 * the keystore or the disk anything mid-frame — which is what keeps the panel at frame rate while a
 * stream is arriving.
 */
data class AiUiState(
    val providerId: String = AiProviders.GROQ.id,
    val model: String = AiProviders.GROQ.defaultModel,
    val customBaseUrl: String = "",
    val messages: List<AiMessage> = emptyList(),
    val sending: Boolean = false,
    val notice: String? = null,
    val catalog: Map<String, List<String>> = emptyMap(),
    val liveCatalog: Set<String> = emptySet(),
    val loading: Set<String> = emptySet(),
    val notes: Map<String, String> = emptyMap(),
    val keyed: Set<String> = emptySet(),
    val health: Map<String, ProviderHealth> = emptyMap(),
    val usage: Map<String, Int> = emptyMap(),
    val sessions: List<AiSessionSummary> = emptyList(),
    val activeSessionId: Long = 0L,
    val routedVia: String? = null,
    val logVersion: Int = 0,
    /** Two-step inline picker: provider first, then that provider's models. */
    val pickerStep: PickerStep = PickerStep.CLOSED,
    val pickerProviderId: String = "",
    /** Inline conversation history inside the panel. */
    val historyOpen: Boolean = false,
    /** Per-provider result line shown right next to the key field. */
    val keyMessages: Map<String, String> = emptyMap(),
    /** True when that provider's key is keystore-encrypted (false = app-private fallback). */
    val keyEncrypted: Map<String, Boolean> = emptyMap(),
) {
    val provider: AiProviderSpec get() = AiProviders.byId(providerId)
    val models: List<String> get() = catalog[providerId].orEmpty()
    val keyConfigured: Boolean get() = keyed.contains(providerId)
    val failoverCount: Int get() = (keyed.size - 1).coerceAtLeast(0)
    val hasConversation: Boolean get() = messages.isNotEmpty()

    fun modelsFor(id: String): List<String> = catalog[id].orEmpty()
    fun isKeyed(id: String): Boolean = keyed.contains(id)
    fun isLoading(id: String): Boolean = loading.contains(id)
    fun isLive(id: String): Boolean = liveCatalog.contains(id)
    fun noteFor(id: String): String? = notes[id]
    fun healthOf(id: String): ProviderHealth = health[id] ?: ProviderHealth(id)
    fun usedToday(id: String): Int = usage[id] ?: 0
    fun keyMessageFor(id: String): String? = keyMessages[id]
    fun keyIsEncrypted(id: String): Boolean = keyEncrypted[id] ?: true
    fun dailyLimitFor(id: String): Int? = AiProviders.byId(id).freeDailyLimit
}

/**
 * The orb's brain.
 *
 * MYTHOS ships no AI service: the user brings a key, it is stored encrypted on device, and every
 * request goes phone → provider. This view model adds the orchestration around that — a cached model
 * catalogue per provider, request counters against the free tiers, saved conversations, and the
 * automatic failover ladder owned by [AiChatEngine].
 */
@HiltViewModel
class AiChatViewModel @Inject constructor(
    private val engine: AiChatEngine,
    private val catalog: AiModelCatalog,
    private val keyStore: AiKeyStore,
    private val usageStore: AiUsageStore,
    private val conversations: AiConversationStore,
    private val repo: MythosPreferencesRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AiUiState())
    val state: StateFlow<AiUiState> = _state.asStateFlow()

    private var chatJob: Job? = null
    private var nextId = 1L

    init {
        viewModelScope.launch {
            val extended = runCatching { repo.preferences.first().extended }.getOrNull()
            val providerId = AiProviders.optional(extended?.aiProvider.orEmpty())?.id ?: AiProviders.GROQ.id
            val keyed = AiProviders.all.filter { keyStore.has(it.id) }.map { it.id }.toSet()
            val snapshot = AiProviders.all.associate { spec -> spec.id to catalog.models(spec) }
            val live = AiProviders.all.filter { catalog.isLive(it) }.map { it.id }.toSet()
            val usage = AiProviders.all.associate { it.id to usageStore.usedToday(it.id) }
            val sessions = conversations.all().map {
                AiSessionSummary(it.id, it.title.ifBlank { "Conversation" }, it.messages.size, it.updatedAt)
            }
            val latest = conversations.all().firstOrNull()

            _state.update {
                it.copy(
                    providerId = providerId,
                    model = extended?.aiModel?.takeIf { m -> m.isNotBlank() }
                        ?: snapshot[providerId]?.firstOrNull()
                        ?: AiProviders.byId(providerId).defaultModel,
                    customBaseUrl = extended?.aiCustomBaseUrl.orEmpty(),
                    keyed = keyed,
                    catalog = snapshot,
                    liveCatalog = live,
                    usage = usage,
                    sessions = sessions,
                    activeSessionId = latest?.id ?: 0L,
                    messages = latest?.messages
                        ?.map { stored -> AiMessage(nextId++, stored.role, stored.text, error = stored.error) }
                        .orEmpty(),
                )
            }
            AiLog.add("panel opened · provider=$providerId · keys=${keyed.size} · chats=${sessions.size}")

            AiProviders.all
                .filter { keyed.contains(it.id) && catalog.isStale(it) }
                .forEach { spec -> refreshModels(spec, silent = true) }
        }
    }

    // --- selection ------------------------------------------------------------------------

    fun selectProvider(spec: AiProviderSpec) {
        if (_state.value.providerId == spec.id) return
        val cached = _state.value.modelsFor(spec.id)
        _state.update {
            it.copy(
                providerId = spec.id,
                model = cached.firstOrNull() ?: spec.defaultModel,
                notice = null,
            )
        }
        persistSelection()
        if (keyStore.has(spec.id) && catalog.isStale(spec)) refreshModels(spec, silent = true)
    }

    fun chooseModel(spec: AiProviderSpec, modelId: String) {
        _state.update {
            it.copy(
                providerId = spec.id,
                model = modelId,
                pickerStep = PickerStep.CLOSED,
                pickerProviderId = "",
            )
        }
        persistSelection()
        if (keyStore.has(spec.id) && !catalog.isLive(spec)) refreshModels(spec, silent = true)
    }

    fun updateModel(value: String) {
        _state.update { it.copy(model = value) }
    }

    fun updateCustomBaseUrl(value: String) {
        _state.update { it.copy(customBaseUrl = value) }
    }

    /** Step 1: pick the provider. */
    fun openProviderPicker() {
        _state.update { it.copy(pickerStep = PickerStep.PROVIDER, pickerProviderId = "") }
    }

    /** Step 2: that provider is chosen, now show only its models. */
    fun openModelPicker(providerId: String) {
        val spec = AiProviders.byId(providerId)
        _state.update { it.copy(pickerStep = PickerStep.MODEL, pickerProviderId = providerId) }
        if (keyStore.has(spec.id) && catalog.isStale(spec)) refreshModels(spec, silent = true)
    }

    fun closePicker() {
        _state.update { it.copy(pickerStep = PickerStep.CLOSED, pickerProviderId = "") }
    }

    fun setHistoryOpen(open: Boolean) {
        _state.update { it.copy(historyOpen = open) }
    }

    // --- keys -----------------------------------------------------------------------------

    fun keyFor(providerId: String): String = keyStore.get(providerId)

    fun saveKey(spec: AiProviderSpec, value: String): Boolean {
        val ok = keyStore.put(spec.id, value)
        if (!ok) {
            _state.update { it.copy(notice = "Could not save the key — this device's keystore failed.") }
            return false
        }
        val hasKey = keyStore.has(spec.id)
        val encrypted = hasKey && keyStore.securityLevel(spec.id) == AiKeyStore.SecurityLevel.KEYSTORE
        _state.update { current ->
            current.copy(
                keyed = if (hasKey) current.keyed + spec.id else current.keyed - spec.id,
                catalog = if (hasKey) current.catalog else current.catalog - spec.id,
                liveCatalog = if (hasKey) current.liveCatalog else current.liveCatalog - spec.id,
                keyEncrypted = current.keyEncrypted + (spec.id to encrypted),
                keyMessages = current.keyMessages + (
                    spec.id to if (hasKey) {
                        if (encrypted) "Key saved ✓ — fetching models…" else "Key saved ✓ (app storage) — fetching models…"
                    } else {
                        "Key removed"
                    }
                    ),
                notice = if (hasKey) "${spec.label}: key saved" else "${spec.label}: key removed",
            )
        }
        AiLog.add("key ${if (hasKey) "saved" else "removed"} · ${spec.label}")
        if (!hasKey) catalog.clear(spec)
        if (hasKey) refreshModels(spec)
        return true
    }

    fun removeKey(spec: AiProviderSpec) {
        saveKey(spec, "")
    }

    // --- catalogue ------------------------------------------------------------------------

    fun refreshModels(spec: AiProviderSpec, silent: Boolean = false) {
        if (!keyStore.has(spec.id)) {
            if (!silent) {
                _state.update { it.copy(notes = it.notes + (spec.id to "${spec.label}: add a key first.")) }
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = it.loading + spec.id) }
            val result = engine.refreshModels(spec, _state.value.customBaseUrl)
            result.fold(
                onSuccess = { ids ->
                    _state.update { current ->
                        val nextModel = when {
                            current.providerId != spec.id -> current.model
                            ids.contains(current.model) -> current.model
                            else -> ids.firstOrNull() ?: spec.defaultModel
                        }
                        current.copy(
                            loading = current.loading - spec.id,
                            catalog = current.catalog + (spec.id to ids),
                            liveCatalog = current.liveCatalog + spec.id,
                            notes = current.notes + (spec.id to "${spec.label}: ${ids.size} models"),
                            keyMessages = current.keyMessages + (spec.id to "${ids.size} models ready ✓"),
                            model = nextModel,
                        )
                    }
                    if (_state.value.providerId == spec.id) persistSelection()
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            loading = it.loading - spec.id,
                            notes = it.notes + (spec.id to (error.message ?: "${spec.label}: model list failed.")),
                            keyMessages = it.keyMessages + (
                                spec.id to (error.message ?: "Key saved, but the model list failed.")
                                ),
                        )
                    }
                },
            )
            bumpLog()
        }
    }

    fun refreshAll() {
        AiProviders.all.filter { keyStore.has(it.id) }.forEach { refreshModels(it) }
    }

    // --- testing --------------------------------------------------------------------------

    fun testProvider(spec: AiProviderSpec, key: String, model: String) {
        viewModelScope.launch {
            val effectiveKey = key.ifBlank { keyStore.get(spec.id) }
            if (effectiveKey.isBlank()) {
                _state.update { it.copy(notice = "${spec.label}: add a key first.") }
                return@launch
            }
            _state.update { it.copy(sending = true, notice = "Testing ${spec.label}…") }
            val effectiveModel = model.ifBlank { _state.value.modelsFor(spec.id).firstOrNull().orEmpty() }
                .ifBlank { spec.defaultModel }
            val result = engine.probe(spec, effectiveKey, effectiveModel, _state.value.customBaseUrl)
            val message = result.fold(
                onSuccess = {
                    recordUsage(spec.id)
                    _state.update { current ->
                        current.copy(health = current.health + (spec.id to ProviderHealth(spec.id, lastOkAtMs = now())))
                    }
                    "${spec.label}: works ✓ ($effectiveModel)"
                },
                onFailure = { error ->
                    val text = error.message ?: "${spec.label}: failed"
                    _state.update { current ->
                        current.copy(
                            health = current.health + (spec.id to ProviderHealth(
                                spec.id,
                                lastFailure = text,
                                lastFailureAtMs = now(),
                            )),
                        )
                    }
                    text
                },
            )
            _state.update { it.copy(sending = false, notice = message) }
            bumpLog()
        }
    }

    fun runNetworkCheck() {
        viewModelScope.launch {
            _state.update { it.copy(sending = true, notice = "Checking reachability…") }
            val lines = engine.networkCheck()
            lines.forEach { AiLog.add(it) }
            bumpLog()
            _state.update { it.copy(sending = false, notice = "Network check finished — see Diagnostics.") }
        }
    }

    fun diagnostics(): List<String> = AiLog.snapshot()

    fun clearDiagnostics() {
        AiLog.clear()
        bumpLog()
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun bumpLog() {
        _state.update { it.copy(logVersion = it.logVersion + 1) }
    }

    // --- history --------------------------------------------------------------------------

    fun newChat() {
        chatJob?.cancel()
        persistConversation()
        _state.update {
            it.copy(
                messages = emptyList(),
                sending = false,
                activeSessionId = 0L,
                routedVia = null,
                historyOpen = false,
                notice = null,
            )
        }
    }

    fun openChat(sessionId: Long) {
        chatJob?.cancel()
        persistConversation()
        val conversation = conversations.find(sessionId) ?: return
        _state.update {
            it.copy(
                messages = conversation.messages.map { stored ->
                    AiMessage(nextId++, stored.role, stored.text, error = stored.error)
                },
                sending = false,
                activeSessionId = conversation.id,
                routedVia = null,
                historyOpen = false,
            )
        }
    }

    fun deleteChat(sessionId: Long) {
        conversations.delete(sessionId)
        val sessions = conversations.all().map {
            AiSessionSummary(it.id, it.title.ifBlank { "Conversation" }, it.messages.size, it.updatedAt)
        }
        val wasActive = _state.value.activeSessionId == sessionId
        _state.update {
            it.copy(
                sessions = sessions,
                messages = if (wasActive) emptyList() else it.messages,
                activeSessionId = if (wasActive) 0L else it.activeSessionId,
            )
        }
    }

    fun clearHistory() {
        conversations.clear()
        _state.update { it.copy(sessions = emptyList(), messages = emptyList(), activeSessionId = 0L) }
    }

    private fun persistConversation() {
        val current = _state.value
        val visible = current.messages.filter { it.error == null && it.text.isNotBlank() }
        if (visible.isEmpty()) return
        val title = visible.firstOrNull { it.isUser }?.text?.trim()?.take(60)
            ?: "Conversation ${current.activeSessionId}"
        val stored = StoredConversation(
            id = current.activeSessionId.takeIf { it != 0L } ?: System.currentTimeMillis(),
            title = title,
            updatedAt = System.currentTimeMillis(),
            providerId = current.providerId,
            model = current.model,
            messages = visible.map { StoredMessage(it.role, it.text, it.error) },
        )
        conversations.save(stored)
        val sessions = conversations.all().map {
            AiSessionSummary(it.id, it.title.ifBlank { "Conversation" }, it.messages.size, it.updatedAt)
        }
        _state.update { it.copy(sessions = sessions, activeSessionId = stored.id) }
    }

    // --- chat -----------------------------------------------------------------------------

    fun send(text: String) {
        val prompt = text.trim()
        if (prompt.isEmpty() || _state.value.sending) return
        if (_state.value.keyed.isEmpty()) {
            _state.update { it.copy(notice = "Add an API key first — Settings → AI providers & keys.") }
            return
        }
        runTurn(prompt, appendUser = true)
    }

    /** Re-runs the last user message, replacing the failed or unwanted answer. */
    fun regenerate() {
        val messages = _state.value.messages
        val lastUser = messages.lastOrNull { it.isUser }?.text?.trim().orEmpty()
        if (lastUser.isEmpty() || _state.value.sending) return
        val trimmed = messages.dropLastWhile { !it.isUser }
        _state.update { it.copy(messages = trimmed) }
        runTurn(lastUser, appendUser = false)
    }

    private fun runTurn(prompt: String, appendUser: Boolean) {
        val spec = _state.value.provider
        val userMessage = AiMessage(nextId++, "user", prompt)
        val assistant = AiMessage(nextId++, "assistant", "", streaming = true)
        val base = if (appendUser) _state.value.messages + userMessage else _state.value.messages
        val history = (base + if (appendUser) emptyList() else listOf(userMessage))
            .filter { it.error == null }

        _state.update {
            it.copy(
                messages = base + assistant,
                sending = true,
                notice = null,
                pickerStep = PickerStep.CLOSED,
                historyOpen = false,
            )
        }

        chatJob = viewModelScope.launch {
            val turns = history.map { ChatTurn(it.role, it.text) }
            var accumulated = ""
            var failure: AiFailure? = null
            var answeredBy: String? = null
            var lastRoute: Pair<String, String>? = null

            engine.chat(
                preferredProviderId = spec.id,
                preferredModel = _state.value.model,
                customBaseUrl = _state.value.customBaseUrl,
                system = SYSTEM_PROMPT,
                turns = turns,
            ).collect { event ->
                when (event) {
                    is AiEvent.Route -> {
                        lastRoute = event.providerId to event.model
                        accumulated = ""
                        recordUsage(event.providerId)
                        updateAssistant(assistant.id, "", streaming = true, error = null)
                    }
                    is AiEvent.Failover -> {
                        AiLog.add("failover ${event.fromProvider} → ${event.toProvider}")
                        val fromId = providerIdOfLabel(event.fromProvider)
                        _state.update { current ->
                            current.copy(
                                health = current.health + (
                                    fromId to ProviderHealth(
                                        fromId,
                                        lastFailure = event.reason,
                                        lastFailureAtMs = now(),
                                    )
                                    ),
                            )
                        }
                    }
                    is AiEvent.Delta -> {
                        accumulated += event.text
                        answeredBy = lastRoute?.first
                        updateAssistant(assistant.id, accumulated, streaming = true, error = null)
                    }
                    is AiEvent.Failure -> failure = event.failure
                    AiEvent.Done -> Unit
                }
            }

            val route = lastRoute
            if (failure == null && accumulated.isNotBlank() && route != null) {
                val specUsed = AiProviders.byId(route.first)
                _state.update { current ->
                    current.copy(
                        providerId = specUsed.id,
                        model = route.second,
                        routedVia = specUsed.label,
                        health = current.health + (specUsed.id to ProviderHealth(specUsed.id, lastOkAtMs = now())),
                    )
                }
                persistSelection()
            }

            updateAssistant(
                id = assistant.id,
                text = accumulated,
                streaming = false,
                error = if (accumulated.isBlank()) (failure?.message ?: "No reply.") else null,
                routeLabel = answeredBy?.let { AiProviders.byId(it).shortLabel },
            )
            _state.update { it.copy(sending = false) }
            persistConversation()
            bumpLog()
        }
    }

    fun stop() {
        chatJob?.cancel()
        chatJob = null
        _state.update { current ->
            current.copy(
                messages = current.messages.map { if (it.streaming) it.copy(streaming = false) else it },
                sending = false,
            )
        }
        persistConversation()
    }

    fun clearChat() {
        chatJob?.cancel()
        _state.update { it.copy(messages = emptyList(), sending = false, routedVia = null) }
    }

    private fun updateAssistant(
        id: Long,
        text: String,
        streaming: Boolean,
        error: String?,
        routeLabel: String? = null,
    ) {
        _state.update { current ->
            current.copy(
                messages = current.messages.map { message ->
                    if (message.id == id) {
                        message.copy(text = text, streaming = streaming, error = error, routeLabel = routeLabel)
                    } else {
                        message
                    }
                },
            )
        }
    }

    private fun recordUsage(providerId: String) {
        usageStore.record(providerId)
        _state.update { current ->
            current.copy(usage = current.usage + (providerId to usageStore.usedToday(providerId)))
        }
    }

    private fun persistSelection() {
        val current = _state.value
        viewModelScope.launch {
            runCatching {
                repo.updateExtended { extended ->
                    extended.copy(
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

    private fun providerIdOfLabel(label: String): String =
        AiProviders.all.firstOrNull { it.label == label }?.id ?: label

    private fun now(): Long = System.currentTimeMillis()

    private companion object {
        const val SYSTEM_PROMPT =
            "You are MYTHOS, a concise in-app assistant inside a media streaming app. " +
                "Answer briefly and helpfully. Use simple Markdown when it helps. " +
                "If you do not know something, say so plainly."
    }
}
