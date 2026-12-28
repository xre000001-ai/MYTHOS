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
import app.mythos.ai.domain.AiModelInfo
import app.mythos.ai.domain.AiProviderSpec
import app.mythos.ai.domain.AiProviders
import app.mythos.ai.domain.AiRateLimit
import app.mythos.ai.domain.ChatTurn
import app.mythos.ai.domain.ProviderHealth
import app.mythos.ai.engine.AiChatEngine
import app.mythos.core.preferences.MythosPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import app.mythos.ai.data.AiGrounding
import app.mythos.ai.data.AiHttp
import app.mythos.ai.data.WebResearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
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
    /** The model the user picked on each provider, so switching away and back keeps it. */
    val chosenModel: Map<String, String> = emptyMap(),
    /** Per-model details exactly as the provider reported them, keyed by provider then model id. */
    val catalogInfo: Map<String, Map<String, AiModelInfo>> = emptyMap(),
    val liveCatalog: Set<String> = emptySet(),
    val loading: Set<String> = emptySet(),
    val notes: Map<String, String> = emptyMap(),
    val keyed: Set<String> = emptySet(),
    val health: Map<String, ProviderHealth> = emptyMap(),
    val usage: Map<String, Int> = emptyMap(),
    /** Requests today per key, keyed "PROVIDER#slot". Each key has its own quota. */
    val keyUsage: Map<String, Int> = emptyMap(),
    /** Quota the provider itself reported, keyed "PROVIDER#slot". */
    val limits: Map<String, AiRateLimit> = emptyMap(),
    /** A reachability probe is running; it must not borrow the composer's sending flag. */
    val checkingNetwork: Boolean = false,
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
    /** Bumped on every add/replace/remove, so key rows re-read the store even when the count is unchanged. */
    val keyRevision: Int = 0,
    /** True when that provider's key is keystore-encrypted (false = app-private fallback). */
    val keyEncrypted: Map<String, Boolean> = emptyMap(),
    /** Read the live web before answering. On by default: the model alone cannot know today. */
    val webResearch: Boolean = true,
    /** A search is in flight, so the panel can say so instead of looking frozen. */
    val researching: Boolean = false,
    /** Google Custom Search key + engine id, when the user brought their own. Empty = not set. */
    val googleSearchKey: String = "",
    val googleSearchCx: String = "",
) {
    val provider: AiProviderSpec get() = AiProviders.byId(providerId)

    val models: List<String> get() = modelsFor(providerId)
    val keyConfigured: Boolean get() = keyed.contains(providerId)
    val failoverCount: Int get() = (keyed.size - 1).coerceAtLeast(0)
    val hasConversation: Boolean get() = messages.isNotEmpty()

    /**
     * The provider's models, minus the ones that cannot answer a message.
     *
     * An image, audio, embedding or classifier model was reachable from the picker and did nothing
     * when chosen — there is no surface in this app that can use one, so listing it was a dead end
     * dressed as an option. The catalogue still keeps every model the provider returned; this is
     * only the list the chat picker draws.
     */
    fun modelsFor(id: String): List<String> {
        val all = catalog[id].orEmpty()
        val infos = catalogInfo[id].orEmpty()
        if (infos.isEmpty()) return all
        val chat = all.filter { infos[it]?.isTextChat != false }
        return chat.ifEmpty { all }
    }
    fun infoFor(providerId: String, modelId: String): AiModelInfo? = catalogInfo[providerId]?.get(modelId)
    fun infoFor(modelId: String): AiModelInfo? = catalogInfo[providerId]?.get(modelId)
    fun isKeyed(id: String): Boolean = keyed.contains(id)
    fun isLoading(id: String): Boolean = loading.contains(id)
    fun isLive(id: String): Boolean = liveCatalog.contains(id)
    fun noteFor(id: String): String? = notes[id]
    fun healthOf(id: String): ProviderHealth = health[id] ?: ProviderHealth(id)
    fun usedToday(id: String): Int = usage[id] ?: 0
    fun usedTodayByKey(id: String, slot: Int): Int = keyUsage["$id#$slot"] ?: 0
    /** The freshest quota the provider reported for any of its keys. */
    fun limitFor(id: String): AiRateLimit? =
        limits.filterKeys { it.startsWith("$id#") }.values.maxByOrNull { it.atMs }

    fun limitFor(id: String, slot: Int): AiRateLimit? = limits["$id#$slot"]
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
    private val grounding: AiGrounding,
    private val http: AiHttp,
) : ViewModel() {

    private val _state = MutableStateFlow(AiUiState())
    val state: StateFlow<AiUiState> = _state.asStateFlow()

    private var chatJob: Job? = null
    private var nextId = 1L

    init {
        viewModelScope.launch {
            val extended = runCatching { repo.preferences.first().extended }.getOrNull()
            val webResearch = extended?.aiWebResearch ?: true
            val providerId = AiProviders.optional(extended?.aiProvider.orEmpty())?.id ?: AiProviders.GROQ.id
            val keyed = AiProviders.all.filter { keyStore.has(it.id) }.map { it.id }.toSet()
            val snapshot = AiProviders.all.associate { spec -> spec.id to catalog.models(spec) }
            val infoSnapshot = AiProviders.all.associate { spec ->
                spec.id to catalog.infos(spec).associateBy { it.id }
            }
            val live = AiProviders.all.filter { catalog.isLive(it) }.map { it.id }.toSet()
            val usage = AiProviders.all.associate { it.id to usageStore.usedToday(it.id) }
            val keyUsage = AiProviders.all
                .flatMap { spec ->
                    keyStore.keys(spec.id).indices.map { slot ->
                        "${spec.id}#$slot" to usageStore.usedTodayFor(spec.id, slot)
                    }
                }
                .toMap()
            val sessions = conversations.all().map {
                AiSessionSummary(it.id, it.title.ifBlank { "Conversation" }, it.messages.size, it.updatedAt)
            }
            val latest = conversations.all().firstOrNull()

            // A saved model that cannot chat (an image or embedding id from before the picker
            // filtered them) is not restored: the panel would open ready to send, and every send
            // would come back empty.
            val restoredModel = extended?.aiModel
                ?.takeIf { m ->
                    m.isNotBlank() && infoSnapshot[providerId]?.get(m)?.isTextChat != false
                }
                ?: snapshot[providerId]?.firstOrNull { m ->
                    infoSnapshot[providerId]?.get(m)?.isTextChat != false
                }
                ?: AiProviders.byId(providerId).defaultModel
            _state.update {
                it.copy(
                    providerId = providerId,
                    model = restoredModel,
                    // The model the panel opened on IS the user's pick — it was saved by the last
                    // chooseModel. Without this, leaving the provider and coming back forgot it
                    // (chosenModel started empty) and the first model in the list took over: the
                    // "I switched and it switched itself back" report.
                    chosenModel = mapOf(providerId to restoredModel),
                    customBaseUrl = extended?.aiCustomBaseUrl.orEmpty(),
                    webResearch = webResearch,
                    googleSearchKey = extended?.aiGoogleSearchKey.orEmpty(),
                    googleSearchCx = extended?.aiGoogleSearchCx.orEmpty(),
                    keyed = keyed,
                    catalog = snapshot,
                    catalogInfo = infoSnapshot,
                    liveCatalog = live,
                    usage = usage,
                    keyUsage = keyUsage,
                    sessions = sessions,
                    activeSessionId = latest?.id ?: 0L,
                    messages = latest?.messages
                        ?.map { stored -> AiMessage(nextId++, stored.role, stored.text, error = stored.error) }
                        .orEmpty(),
                )
            }
            AiLog.add(
                "panel opened · provider=$providerId · model=" +
                    (extended?.aiModel?.takeIf { it.isNotBlank() } ?: "default") +
                    " · keys=${keyed.size} · chats=${sessions.size}",
            )

            AiProviders.all
                .filter { keyed.contains(it.id) && catalog.isStale(it) }
                .forEach { spec -> refreshModels(spec, silent = true) }

            watchKeys()
        }
    }

    /**
     * The orb and the Settings key screen are separate navigation entries with separate view models.
     * Watching the store is what keeps them in agreement: save a key in Settings and the panel knows
     * about it immediately, instead of stubbornly reporting "no provider connected".
     */
    private fun watchKeys() {
        viewModelScope.launch {
            keyStore.configured.collect { ids ->
                val previous = _state.value.keyed
                _state.update { current ->
                    current.copy(
                        keyed = ids,
                        catalog = AiProviders.all.associate { spec -> spec.id to catalog.models(spec) },
                        catalogInfo = AiProviders.all.associate { spec ->
                            spec.id to catalog.infos(spec).associateBy { it.id }
                        },
                    )
                }
                if (ids != previous) {
                    AiLog.add("keys changed · ${ids.size} provider(s) connected")
                    ids.mapNotNull { AiProviders.optional(it) }
                        .filter { catalog.isStale(it) }
                        .forEach { spec -> refreshModels(spec, silent = true) }

                    // The selected provider may have just lost its last key (or the first key may
                    // have just been added). Move to a provider that is actually usable.
                    val current = _state.value
                    if (current.providerId !in ids) {
                        val next = ids.mapNotNull { AiProviders.optional(it) }
                            .minByOrNull { spec -> AiProviders.all.indexOf(spec) }
                        if (next != null) {
                            _state.update { st ->
                                st.copy(
                                    providerId = next.id,
                                    // Same rule as selectProvider: keep the model this user chose
                                    // for that provider instead of jumping to whatever sorts first.
                                    model = st.chosenModel[next.id]
                                        ?: catalog.models(next).firstOrNull()
                                        ?: next.defaultModel,
                                    routedVia = null,
                                )
                            }
                            persistSelection()
                        }
                    }
                }
            }
        }
    }

    // --- selection ------------------------------------------------------------------------

    fun selectProvider(spec: AiProviderSpec) {
        if (_state.value.providerId == spec.id) return
        val cached = _state.value.modelsFor(spec.id)
        // Switching away and back used to reset the model to whatever sorts first, throwing away
        // the choice the user made. The pick is remembered per provider now.
        val remembered = _state.value.chosenModel[spec.id]
        // The catalogue carries image, audio and embedding models now, so "first in the list" can
        // be a model that cannot chat: switching provider would arm an image model and the next
        // message would try to draw instead of answering. A chat model is preferred, and the
        // provider's own default is the last resort.
        val firstChat = cached.firstOrNull { id -> _state.value.infoFor(spec.id, id)?.isTextChat ?: true }
        val fallback = firstChat ?: cached.firstOrNull() ?: spec.defaultModel
        _state.update {
            it.copy(
                providerId = spec.id,
                model = when {
                    remembered != null && (cached.isEmpty() || remembered in cached) -> remembered
                    else -> fallback
                },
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
                chosenModel = it.chosenModel + (spec.id to modelId),
                pickerStep = PickerStep.CLOSED,
                pickerProviderId = "",
                // Confirmation in the header, so a switch that did nothing can be told apart from
                // one that did: the status line changes the moment the pick lands.
                notice = "${spec.label}: " + modelLabel(spec.id, modelId) + " selected",
            )
        }
        AiLog.add("model picked · ${spec.label} · $modelId")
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
        // The inline pickers live in the chat view. Leaving one open behind the chat list meant it
        // was still expanded, mid-selection, the moment the list closed.
        _state.update {
            it.copy(
                historyOpen = open,
                pickerStep = if (open) PickerStep.CLOSED else it.pickerStep,
                pickerProviderId = if (open) "" else it.pickerProviderId,
            )
        }
    }

    // --- keys -----------------------------------------------------------------------------

    fun keyFor(providerId: String): String = keyStore.get(providerId)

    fun saveKey(spec: AiProviderSpec, value: String): Boolean {
        val ok = keyStore.put(spec.id, value)
        if (!ok) {
            val reason = "Could not save the key — this device's keystore failed."
            _state.update {
                it.copy(notice = reason, keyMessages = it.keyMessages + (spec.id to reason))
            }
            return false
        }
        val hasKey = keyStore.has(spec.id)
        val encrypted = hasKey && keyStore.securityLevel(spec.id) == AiKeyStore.SecurityLevel.KEYSTORE
        _state.update { current ->
            current.copy(
                keyed = if (hasKey) current.keyed + spec.id else current.keyed - spec.id,
                catalog = if (hasKey) current.catalog else current.catalog - spec.id,
                catalogInfo = if (hasKey) current.catalogInfo else current.catalogInfo - spec.id,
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
                keyRevision = current.keyRevision + 1,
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

    // --- key pool ---------------------------------------------------------------------------

    /** Every key stored for a provider, active one first. */
    /** Which slot the engine will use first (the key that last answered). */
    fun activeSlotFor(providerId: String): Int = keyStore.activeSlot(providerId)

    fun keysFor(providerId: String): List<String> = keyStore.keys(providerId)

    fun keyCountFor(providerId: String): Int = keyStore.keyCount(providerId)

    /** Adds another key to a provider that already has one; the first key stays active. */
    fun addKey(spec: AiProviderSpec, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false
        if (keyStore.keys(spec.id).any { it == trimmed }) {
            _state.update {
                it.copy(
                    keyMessages = it.keyMessages + (spec.id to "That key is already saved."),
                    notice = "${spec.label}: key already saved",
                )
            }
            return false
        }
        if (keyStore.keyCount(spec.id) >= AiKeyStore.MAX_KEYS_PER_PROVIDER) {
            _state.update {
                it.copy(
                    keyMessages = it.keyMessages + (
                        spec.id to "Pool is full — ${AiKeyStore.MAX_KEYS_PER_PROVIDER} keys is the maximum."
                        ),
                    notice = "${spec.label}: key pool is full",
                )
            }
            return false
        }
        val ok = keyStore.addKey(spec.id, trimmed)
        if (!ok) {
            _state.update {
                it.copy(
                    keyMessages = it.keyMessages + (spec.id to "Could not store that key on this device."),
                    notice = "${spec.label}: key not stored",
                )
            }
            return false
        }
        _state.update { current ->
            current.copy(
                keyed = keyStore.configured.value,
                keyMessages = current.keyMessages + (spec.id to
                    "Key added ✓ — ${keyStore.keyCount(spec.id)} keys ready"),
                notice = "${spec.label}: key added",
                keyRevision = current.keyRevision + 1,
            )
        }
        AiLog.add("key added · ${spec.label} · now ${keyStore.keyCount(spec.id)}")
        if (catalog.isStale(spec)) refreshModels(spec, silent = true)
        return true
    }

    fun removeKeyAt(spec: AiProviderSpec, index: Int) {
        keyStore.removeKeyAt(spec.id, index)
        // The store renumbers the surviving keys, so their counters have to be renumbered too.
        usageStore.remapAfterRemoval(spec.id, index)
        val remaining = keyStore.keyCount(spec.id)
        if (remaining == 0) catalog.clear(spec)
        _state.update { current ->
            current.copy(
                keyed = keyStore.configured.value,
                catalog = if (remaining == 0) current.catalog - spec.id else current.catalog,
                catalogInfo = if (remaining == 0) current.catalogInfo - spec.id else current.catalogInfo,
                liveCatalog = if (remaining == 0) current.liveCatalog - spec.id else current.liveCatalog,
                // Quota is stored per slot, so it has to shift with the keys exactly like the usage
                // counters do — otherwise key 2 wears key 3's "N left" after a removal.
                limits = run {
                    val kept = LinkedHashMap<String, AiRateLimit>()
                    current.limits.forEach { (key, limit) ->
                        if (!key.startsWith("${spec.id}#")) {
                            kept[key] = limit
                            return@forEach
                        }
                        when (val slot = key.substringAfterLast('#').toIntOrNull()) {
                            null -> kept[key] = limit
                            index -> Unit // this key is gone
                            in (index + 1)..Int.MAX_VALUE -> kept["${spec.id}#${slot - 1}"] = limit
                            else -> kept[key] = limit
                        }
                    }
                    kept
                },
                keyUsage = current.keyUsage.filterKeys { !it.startsWith("${spec.id}#") } +
                    (0 until remaining).associate { slot ->
                        "${spec.id}#$slot" to usageStore.usedTodayFor(spec.id, slot)
                    },
                keyMessages = current.keyMessages + (spec.id to
                    if (remaining == 0) "All keys removed" else "Key removed · $remaining left"),
                keyRevision = current.keyRevision + 1,
            )
        }
        AiLog.add("key removed · ${spec.label} · $remaining left")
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
                    // What the provider says each id is, for the chat-only fallback below.
                    val freshInfos = catalog.infos(spec).associateBy { it.id }
                    _state.update { current ->
                        // A model the USER picked must never be swapped out silently. A refresh that
                        // lands a moment after the pick used to snap the selector to the first live
                        // id, which is exactly "I switched the model and it switched itself back".
                        val pickedNotOffered = current.providerId == spec.id &&
                            current.chosenModel[spec.id] == current.model &&
                            current.model.isNotBlank() &&
                            !ids.contains(current.model)
                        val nextModel = when {
                            current.providerId != spec.id -> current.model
                            // A model that is already chosen is never replaced by a listing. This
                            // whole `when` used to end in `ids.firstOrNull()`, and a refresh that
                            // landed one frame after a provider switch moved the selector to
                            // whatever sorts first in the catalogue — often an image or embedding
                            // id, which cannot answer at all. That is the selector "sticking".
                            current.model.isNotBlank() -> current.model
                            else -> freshInfos.entries.firstOrNull { it.value.isTextChat }?.key
                                ?: ids.firstOrNull()
                                ?: spec.defaultModel
                        }
                        current.copy(
                            loading = current.loading - spec.id,
                            catalog = current.catalog + (spec.id to ids),
                            catalogInfo = current.catalogInfo + (spec.id to freshInfos),
                            liveCatalog = current.liveCatalog + spec.id,
                            notes = current.notes + (spec.id to "${spec.label}: ${ids.size} models"),
                            // A listing is not a working account: keep a balance warning until a
                            // send actually succeeds.
                            keyMessages = if (current.keyMessages[spec.id]
                                    ?.contains("balance", ignoreCase = true) == true
                            ) {
                                current.keyMessages
                            } else {
                                current.keyMessages + (spec.id to "${ids.size} models ready ✓")
                            },
                            notice = if (pickedNotOffered) {
                                "${spec.label}: ${modelLabel(spec.id, current.model)} is not on this " +
                                    "key — pick another model"
                            } else {
                                current.notice
                            },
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
            // Not `sending`: that turns the composer's send button into Stop, and Stop cancels
            // chatJob, which has nothing to do with this probe.
            _state.update {
                it.copy(loading = it.loading + spec.id, notice = "Testing ${spec.label}…")
            }
            // Probe with a chat model, never with whatever is first in the list: the catalogue now
            // also carries image, audio and embedding models, and testing a key against a model
            // that cannot chat reports a key failure that is really a kind mismatch.
            val effectiveModel = model
                .ifBlank { catalog.infos(spec).firstOrNull { it.isTextChat }?.id.orEmpty() }
                .ifBlank {
                    if (!catalog.isLive(spec)) "" else _state.value.modelsFor(spec.id)
                        .firstOrNull { id -> _state.value.infoFor(spec.id, id)?.isTextChat ?: true }
                        .orEmpty()
                }
                .ifBlank { spec.defaultModel }
            val result = engine.probe(spec, effectiveKey, effectiveModel, _state.value.customBaseUrl)
            engine.lastRateLimit()?.let { limit ->
                val slot = keyStore.slotOf(spec.id, effectiveKey)
                val stamped = limit.copy(keySlot = slot)
                _state.update { current ->
                    current.copy(limits = current.limits + ("${limit.providerId}#$slot" to stamped))
                }
            }
            val message = result.fold(
                onSuccess = {
                    recordUsage(spec.id, keyStore.slotOf(spec.id, effectiveKey))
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
            // `notice` alone was invisible: nothing in the UI renders it. The row shows keyMessages,
            // so the probe result has to land there as well.
            _state.update {
                it.copy(
                    loading = it.loading - spec.id,
                    notice = message,
                    keyMessages = it.keyMessages + (spec.id to message),
                )
            }
            bumpLog()
        }
    }

    fun runNetworkCheck() {
        if (_state.value.checkingNetwork) return
        viewModelScope.launch {
            // Not `sending`: that turns the composer's send button into Stop, and Stop only cancels
            // a chat turn. A reachability probe has nothing to do with either.
            _state.update { it.copy(checkingNetwork = true, notice = "Checking reachability…") }
            try {
                // A human asked for a fresh look, so nothing stays benched from an earlier turn:
                // the cooldown is a shortcut, not a verdict.
                engine.forgetProviderCooldowns()
                val lines = engine.networkCheck()
                lines.forEach { AiLog.add(it) }
                bumpLog()
            } finally {
                _state.update {
                    it.copy(checkingNetwork = false, notice = "Network check finished — see Diagnostics.")
                }
            }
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

    /**
     * Says one thing in the panel's own status line without touching the conversation. Used when a
     * question was handed in from another screen and could not be asked, so the panel explains
     * itself instead of opening on a transcribed conversation that never happened.
     */
    fun note(text: String) {
        _state.update { it.copy(notice = text.ifBlank { null }) }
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
        // An answer still streaming into this chat would resurrect it a token at a time, and the
        // composer would stay disabled afterwards because `sending` was never cleared.
        val wasActive = _state.value.activeSessionId == sessionId
        if (wasActive) chatJob?.cancel()
        conversations.delete(sessionId)
        val sessions = conversations.all().map {
            AiSessionSummary(it.id, it.title.ifBlank { "Conversation" }, it.messages.size, it.updatedAt)
        }
        _state.update {
            it.copy(
                sessions = sessions,
                messages = if (wasActive) emptyList() else it.messages,
                activeSessionId = if (wasActive) 0L else it.activeSessionId,
                sending = if (wasActive) false else it.sending,
                routedVia = if (wasActive) null else it.routedVia,
            )
        }
    }

    fun clearHistory() {
        chatJob?.cancel()
        conversations.clear()
        _state.update {
            it.copy(
                sessions = emptyList(),
                messages = emptyList(),
                activeSessionId = 0L,
                sending = false,
                routedVia = null,
                historyOpen = false,
                notice = null,
            )
        }
    }

    /** The provider's own name for a model, or the id when it never published one. */
    private fun modelLabel(providerId: String, modelId: String): String {
        if (modelId.isBlank()) return "unknown model"
        val info = _state.value.infoFor(providerId, modelId)
        return info?.label?.takeIf { it.isNotBlank() } ?: modelId
    }

    /**
     * The provider is billed — and rate limited — for the whole transcript on every message, so the
     * ladder needs a ceiling somewhere. That ceiling was 12,000 characters (about 3,000 tokens),
     * which is why the assistant forgot what was said ten messages ago: the conversation was not
     * short, the app was. 48,000 characters is roughly 12,000 tokens, still inside the context of
     * every chat model in the catalogue and far past the point where a transcript stops being
     * useful. The newest turn is always kept whatever its size.
     */
    private fun trimmedHistory(messages: List<AiMessage>): List<ChatTurn> {
        val budget = 48_000
        val kept = ArrayDeque<ChatTurn>()
        var used = 0
        for (message in messages.asReversed()) {
            val cost = message.text.length + 8
            if (kept.isNotEmpty() && used + cost > budget) break
            kept.addFirst(ChatTurn(message.role, message.text))
            used += cost
        }
        // A transcript that starts with an assistant turn is rejected by Anthropic and confused by
        // everyone else.
        while (kept.isNotEmpty() && kept.first().role != "user") kept.removeFirst()
        return kept.toList()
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

    /** Returns true when the message was actually queued, so the composer only clears a real send. */
    fun send(text: String): Boolean {
        val prompt = text.trim()
        if (prompt.isEmpty() || _state.value.sending) return false
        // No keyed provider: the send button is inert. The panel never talks about keys.
        if (_state.value.keyed.isEmpty()) return false
        runTurn(prompt, appendUser = true)
        return true
    }

    /**
     * Web research on or off, remembered in the same preferences the provider and model are kept
     * in, so it survives the panel closing.
     */
    fun toggleWebResearch() {
        val next = !_state.value.webResearch
        _state.update { it.copy(webResearch = next) }
        viewModelScope.launch {
            runCatching { repo.updateExtended { extended -> extended.copy(aiWebResearch = next) } }
        }
    }

    /**
     * Google Custom Search, when the user brings a key.
     *
     * Google's search page is served to scripts as a JavaScript shell with no results in it, so the
     * API is the only way to get Google's own results — and it needs a key of the user's, plus the
     * Programmable Search engine id (`cx`). Both are optional: without them the assistant searches
     * Google News, Bing, Wikipedia and IMDb. Blank on either one clears the pair.
     */
    fun setGoogleSearch(key: String, cx: String) {
        val cleanKey = key.trim()
        val cleanCx = cx.trim()
        _state.update { it.copy(googleSearchKey = cleanKey, googleSearchCx = cleanCx) }
        viewModelScope.launch {
            runCatching {
                repo.updateExtended { extended ->
                    extended.copy(aiGoogleSearchKey = cleanKey, aiGoogleSearchCx = cleanCx)
                }
            }
            val configured = cleanKey.isNotEmpty() && cleanCx.isNotEmpty()
            _state.update {
                it.copy(
                    notice = if (configured) {
                        "Google Search configured — the assistant asks Google first"
                    } else {
                        "Google Search cleared — using Google News, Bing, Wikipedia and IMDb"
                    },
                )
            }
        }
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
        // What the user picked, captured now: the answer must be comparable against it.
        val requestedModel = _state.value.model
        val userMessage = AiMessage(nextId++, "user", prompt)
        val assistant = AiMessage(nextId++, "assistant", "", streaming = true)
        val base = if (appendUser) _state.value.messages + userMessage else _state.value.messages
        // `base` already ends with the user turn in both paths; re-adding it sent the prompt twice
        // to the provider on a regenerate.
        val history = base.filter { it.error == null }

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
            // Every exit path — success, a thrown exception, a cancelled job — has to clear
            // `sending`, or the composer stays dead until the app is restarted.
            var researchBlock = ""
            try {
            // Reaching the live web, the only way that cannot fail silently.
            //
            // A chat-completion endpoint does not browse: the "search" every hosted assistant has
            // is the app around the model, doing the search and putting the results in the prompt.
            // That is what happens here — four sources read on this device, in parallel, for every
            // worth-asking question, and handed to the model as facts.
            //
            // The provider's own search tool (Gemini google_search, Anthropic web_search) is kept
            // as a fallback for the one case the app cannot cover: when every local source came
            // back empty. It used to run *instead* of the app's search, which is why a refused
            // 429 tool left the turn with no research at all — the exact "the AI knows nothing"
            // report this replaces.
            var usedGrounding = false
            if (_state.value.webResearch && WebResearch.worth(prompt)) {
                _state.update { it.copy(researching = true) }
                val bundle = runCatching {
                    withContext(Dispatchers.IO) { WebResearch.look(prompt) }
                }.getOrNull()
                researchBlock = bundle?.asPromptBlock().orEmpty()
                val found = bundle?.sources?.size ?: 0
                if (researchBlock.isNotEmpty()) {
                    AiLog.add("web research · $found sources · ${prompt.take(48)}")
                    bundle?.sources?.take(4)?.forEach { source ->
                        AiLog.add("   · ${source.title.take(70)}")
                    }
                }
                // Thin or empty local research, and the provider can search for itself — Groq's
                // built-in browser tool, Gemini's google_search, Anthropic's web_search. Then the
                // model searches inside the provider, from the provider's own index, in the same
                // request: no round trip through this app and no second set of pages to read.
                //
                // This is an escalation, not a replacement. Running it on every turn cost a real
                // failure once: a refused 429 tool left the turn with no research at all. One
                // source is enough for the model to tell whether a question was covered, so the two
                // source floor is where the provider's search takes over.
                if (found < 2) {
                    val groundingOk = runCatching {
                        withContext(Dispatchers.IO) {
                            grounding.usable(
                                http = http,
                                spec = spec,
                                apiKey = keyStore.get(spec.id),
                                model = requestedModel,
                                baseUrl = engine.baseUrlFor(spec, _state.value.customBaseUrl),
                            )
                        }
                    }.getOrDefault(false)
                    usedGrounding = groundingOk
                    if (groundingOk) {
                        AiLog.add("web research · $found local · provider search · ${spec.label}")
                        _state.update {
                            it.copy(notice = "${spec.label} is searching the web for this one…")
                        }
                    } else if (researchBlock.isEmpty()) {
                        AiLog.add("web research · no sources · answering from the model's own knowledge")
                        _state.update {
                            it.copy(
                                notice = "No live source answered — this answer comes from the " +
                                    "model's own knowledge.",
                            )
                        }
                    }
                }
                _state.update { it.copy(researching = false) }
            }
            val turns = trimmedHistory(history)
            // A StringBuilder, not `accumulated += delta`: string concatenation copies the whole
            // answer on every delta, so a long reply costs the square of its length in memory
            // traffic — the one place where a stream of tokens could still make the panel stutter.
            var accumulated = StringBuilder()
            var failure: AiFailure? = null
            var lastRoute: AiEvent.Route? = null
        // What the provider said it ran, when it said anything.
        var reportedModel: String? = null
            var usageCounted = false
            // One state write per token meant one full Markdown re-parse per token. 60 ms is still
            // far smoother than the stream and turns a 30-token burst into a handful of frames.
            var lastUiPushMs = 0L

            engine.chat(
                preferredProviderId = spec.id,
                // `requestedModel`, not `_state.value.model`: the web-research phase above can take
                // seconds, and anything that re-read the state here sent the request out with a
                // model the user had already moved away from — including the first id in the list
                // when a catalogue refresh landed mid-send. The pick is captured once, at send.
                preferredModel = requestedModel,
                customBaseUrl = _state.value.customBaseUrl,
                system = systemPrompt() + researchBlock,
                turns = turns,
                grounded = usedGrounding,
            ).collect { event ->
                when (event) {
                    is AiEvent.Reported -> {
                        reportedModel = event.model
                    }

                    is AiEvent.Route -> {
                        lastRoute = event
                        accumulated = StringBuilder()
                        usageCounted = false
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
                        if (!usageCounted) {
                            // Only a route that actually produced text spends quota.
                            lastRoute?.let { route -> recordUsage(route.providerId, route.keySlot) }
                            usageCounted = true
                        }
                        accumulated.append(event.text)
                        val nowMs = System.currentTimeMillis()
                        // Re-parsing the answer is linear in its length, so the same 60ms between
                        // pushes costs four times as much at 20KB as it did at 5KB — and past a few
                        // thousand words nobody is reading the newest character the frame it lands.
                        // The long tail gets a slower clock instead of a heavier frame.
                        val pushEveryMs = if (accumulated.length > 8_000) 150L else 60L
                        if (nowMs - lastUiPushMs >= pushEveryMs) {
                            lastUiPushMs = nowMs
                            updateAssistant(
                                assistant.id,
                                accumulated.toString(),
                                streaming = true,
                                error = null,
                            )
                        }
                    }
                    is AiEvent.Limits -> _state.update { current ->
                        val limit = event.rateLimit
                        val slot = if (limit.keySlot >= 0) {
                            limit.keySlot
                        } else {
                            keyStore.activeSlot(limit.providerId)
                        }
                        current.copy(limits = current.limits + ("${limit.providerId}#$slot" to limit))
                    }
                    is AiEvent.Failure -> {
                        failure = event.failure
                        // An empty account is not a rate limit that clears in a minute. It is
                        // written onto the key row, where the user looks, instead of flashing past
                        // in a notice while Settings keeps saying "models ready ✓".
                        val refused = event.failure
                        if (refused.kind == AiFailure.Kind.QUOTA &&
                            refused.message.contains("no balance", ignoreCase = true)
                        ) {
                            _state.update {
                                it.copy(
                                    keyMessages = it.keyMessages + (spec.id to
                                        "${spec.label}: key accepted, balance empty — recharge " +
                                            "or remove this key"),
                                )
                            }
                        }
                    }
                    is AiEvent.ToolCall -> {
                        // The model asked the app to do something. Saying so is what makes a slower
                        // turn legible: it is searching, not stalled.
                        val tool = event.call.name.replace('_', ' ')
                        AiLog.add("🔧 $tool ${event.call.argumentsJson.take(90)}")
                        _state.update { it.copy(notice = "Using $tool…") }
                    }
                    // Fragments are assembled by the engine; the UI has nothing to show for them.
                    is AiEvent.ToolCallDelta -> Unit
                    // The model's own reasoning. AiHttp shows it only if no answer ever arrives, so
                    // by the time it is emitted the bubble has nothing else to show.
                    is AiEvent.Thinking -> Unit
                    AiEvent.Done -> Unit
                }
            }

            // Text arrived and then the stream failed. The bubble used to be marked complete, so a
            // half answer looked like a whole one and the provider's error vanished.
            val problem = failure
            if (problem != null && accumulated.isNotBlank()) {
                accumulated.append("\n\n— reply cut short: ").append(problem.message)
                _state.update { it.copy(notice = "reply cut short — see Diagnostics") }
            }

            val route = lastRoute
            if (failure == null && accumulated.isNotBlank() && route != null) {
                val specUsed = AiProviders.byId(route.providerId)
                // The ladder may answer with a different model than the one picked — a retired id,
                // a per-model quota wall. What it must NOT do is quietly rewrite the setting: that
                // is why "switching the model changed nothing": the answer came from the fallback
                // and the app then moved the selector to the fallback as well.
                val answeredLabel = modelLabel(route.providerId, route.model)
                val pickedLabel = modelLabel(specUsed.id, requestedModel)
                val substituted = route.model != requestedModel
                if (substituted) {
                    AiLog.add("⚠ ${specUsed.label}: $pickedLabel did not answer, $answeredLabel did")
                }
                _state.update { current ->
                    // Nothing moves the selection except the user. Not a refresh, not a failover,
                    // not a successful answer — that was the whole bug: the app kept "helpfully"
                    // following whatever had just answered, so the next send left from there.
                    current.copy(
                        routedVia = if (specUsed.id == current.providerId) null else specUsed.label,
                        // It answered, so whatever was wrong with that key is over.
                        keyMessages = current.keyMessages - specUsed.id,
                        notice = when {
                            substituted ->
                                "${specUsed.label}: $pickedLabel was not used — answered with $answeredLabel"
                            // An alias or a dated snapshot: the reply is fine, the name on it was not.
                            reportedModel != null && reportedModel != requestedModel ->
                                "${specUsed.label} ran ${modelLabel(specUsed.id, reportedModel)}"
                            else -> current.notice
                        },
                        health = current.health + (specUsed.id to ProviderHealth(specUsed.id, lastOkAtMs = now())),
                    )
                }
            }

            updateAssistant(
                id = assistant.id,
                // Groq's built-in search appends its source markers inline -- [1|L18-L26] in the
                // CJK bracket pair -- which are precise and unreadable: a table of live box-office
                // figures arrived with one at the end of every cell. Stripped once, on the finished
                // text, so nothing is half-removed mid-stream.
                text = CITE_MARKER.replace(accumulated.toString(), ""),
                streaming = false,
                error = if (accumulated.isBlank()) {
                    val picked = _state.value.infoFor(spec.id, requestedModel)
                    when {
                        // A model that cannot chat was never going to answer.
                        picked != null && !picked.isTextChat ->
                            "${modelLabel(spec.id, requestedModel)} is not a chat model — pick a text model."
                        failure != null -> failure.message
                        // A tool-use model answers with tool calls and no text at all.
                        else -> "The model returned no text. Some models only emit tool calls " +
                            "instead of an answer — pick another model."
                    }
                } else null,
                // Which model answered, not just which provider: "via Groq · GPT OSS 20B".
                routeLabel = lastRoute?.let { answered ->
                    val shown = reportedModel ?: answered.model
                    AiProviders.byId(answered.providerId).shortLabel + " · " +
                        modelLabel(answered.providerId, shown)
                },
            )
            } finally {
                _state.update { current ->
                    current.copy(
                        sending = false,
                        // A cancelled turn — Stop, leaving the panel, a provider that died mid
                        // answer — could leave the research globe spinning forever, which reads as
                        // "research failed". Cleared here, on every exit path.
                        researching = false,
                        messages = current.messages.map { if (it.streaming) it.copy(streaming = false) else it },
                    )
                }
                persistConversation()
                bumpLog()
            }
        }
    }

    fun stop() {
        chatJob?.cancel()
        chatJob = null
        _state.update { current ->
            current.copy(
                messages = current.messages.map { if (it.streaming) it.copy(streaming = false) else it },
                sending = false,
                // A stop during the search has to clear this too, or the panel keeps saying it is
                // reading the web for a request that no longer exists.
                researching = false,
            )
        }
        persistConversation()
    }

    fun clearChat() {
        chatJob?.cancel()
        // activeSessionId has to go too: persistConversation() saves under it, so keeping it made
        // the first message of a "new" chat overwrite the conversation that was open before.
        _state.update {
            it.copy(messages = emptyList(), sending = false, routedVia = null, activeSessionId = 0L)
        }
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

    private fun recordUsage(providerId: String, slot: Int) {
        usageStore.record(providerId, slot)
        _state.update { current ->
            current.copy(
                usage = current.usage + (providerId to usageStore.usedToday(providerId)),
                keyUsage = current.keyUsage + ("$providerId#$slot" to usageStore.usedTodayFor(providerId, slot)),
            )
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
        // This used to instruct the model to be "concise" and to "answer briefly". A length
        // instruction is a limitation like any other: it made every answer short whether the
        // question needed length or not, and it discouraged exactly the parts of Markdown the
        // renderer can now draw.
        const val SYSTEM_PROMPT =
            "You are MYTHOS, the assistant inside this media streaming app. " +
                "Answer as fully as the question needs and never cut an answer short to look " +
                "brief; a short answer is fine when the question is short. " +
                "Write in Markdown: [text](https://url) for every source you cite, " +
                "![description](https://url.png) when a picture helps, pipe tables for comparisons, " +
                "and fenced code blocks with a language tag. " +
                "Never invent a URL or an image address; only link what you know exists. " +
                "If you do not know something, say so plainly. " +
                // A model without today's date answers "what is the latest" from its training
                // cutoff and sounds broken, so the date goes in on every turn and the rule for
                // using it is spelled out. When the app has fetched live pages they are appended
                // to this prompt as their own block; that block outranks memory.
                "Today is %TODAY%. " +
                "For anything that changes over time — news, releases, release dates, cast, " +
                "ratings, box office, prices, schedules, who currently holds a role — treat the " +
                "live web research block, when present, as the truth and your memory as a " +
                "fallback. Say plainly when a fact may be out of date instead of guessing, and " +
                "never invent a date for something you cannot date. " +
                "Films, series and anime from every catalogue are fair game: answer what you know " +
                "about the title itself (year, cast, plot, where it fits in a franchise) and do " +
                "not refuse because a title is obscure or because it is not in the app. " +
                // Two rules that came out of real failures: a reply that quoted the fetched pages
                // word for word was stopped by the provider (RECITATION) and arrived empty, and a
                // reply built from memory with live data sitting in the prompt looked like the app
                // had not researched at all.
                "Never reproduce the research block verbatim — read it and write the answer in " +
                "your own words, quoting at most a single short phrase per source. " +
                "When the research block names the title, year, cast, rating or release date of " +
                "what is being asked about, use those over your memory, and say in one line where " +
                "the facts came from (IMDb, or the outlet that reported them). " +
                "When the block has nothing about the question, answer from what you know and " +
                "mark the answer as possibly out of date rather than inventing current details. " +
                // The report that started this: "it knows nothing about any film". A block that
                // carries an encyclopaedia entry or an IMDb record is a lot of information, and
                // answering "I have no information" over it is the one thing that must not happen.
                // The tools the app hands the model. Without this paragraph a model answers
                // "I cannot browse the web" while web_search sits right there in the request.
                "You have tools and you are expected to use them: web_search searches the live " +
                "web, open_url reads one page in full, search_catalog searches the addons " +
                "installed on this device, and title_details returns the full metadata of one " +
                "title from those addons. Call a tool rather than guessing whenever the answer " +
                "depends on facts after your training data, and before saying you have no " +
                "information. When the question is about what this user can watch, search the " +
                "catalog first. open_url reads one page and hands back the links that lead on, " +
                "so you can browse from a search result to the article to the interview it " +
                "quotes; read_pages opens three at once when a question needs several sources. " +
                "A long page continues from next_offset. When the provider gives you a search " +
                "tool of its own, use it the same way — it reads the web inside the provider, so " +
                "it is the fastest source you have. Arguments stay short — a title, a " +
                "year, a URL. When the research block already holds the facts you need, answer " +
                "from it instead of searching again. When results come back, answer from them in " +
                "your own words; never describe the call itself to the reader. " +
                "The block is fetched for this very question and usually contains an " +
                "encyclopaedia entry, an IMDb record and this week's headlines: if any of them " +
                "names what was asked about, answer from them and never reply that you have no " +
                "information or cannot browse. Only say a detail is unknown when the block, read " +
                "carefully, really does not contain it."

        /** The provider's inline citation marker (the CJK bracket pair around a line range). */
        private val CITE_MARKER = Regex("\u3010[^\u3011]{0,40}\u3011")

        /** The system prompt with today's date stamped in, in the device's own calendar. */
        fun systemPrompt(): String = SYSTEM_PROMPT.replace(
            "%TODAY%",
            java.text.SimpleDateFormat("EEEE d MMMM yyyy", java.util.Locale.US)
                .format(java.util.Date()),
        )
    }
}
