package app.mythos.ai.domain

/**
 * Which wire protocol a provider speaks. Each value maps to one [app.mythos.ai.data.wire.AiWire]
 * implementation, so a new OpenAI-compatible provider is a registry entry rather than new code.
 */
enum class AiProtocol {
    /** POST {base}/chat/completions, `Authorization: Bearer`, SSE `data: {...}` + `[DONE]`. */
    OPENAI,

    /** POST {base}/models/{model}:streamGenerateContent?alt=sse, `x-goog-api-key`. */
    GEMINI,

    /** POST {base}/v1/messages, `x-api-key` + `anthropic-version`, message-based SSE. */
    ANTHROPIC,
}

/**
 * One provider MYTHOS can talk to.
 *
 * MYTHOS ships **no** AI of its own and never proxies a request through our servers: the user
 * brings their own key, it is stored encrypted on the device (see AiKeyStore) and every request goes
 * straight from the phone to the provider.
 *
 * @param keyUrl page where the key is created, opened from inside the app.
 * @param keySteps numbered instructions mirrored from that console.
 * @param freeNote what the free tier gives, in the provider's own limits.
 * @param suggestedModels fallback chips used only before the live model list is fetched.
 * @param modelsPath path appended to the base URL for model discovery.
 * @param accent ARGB colour used for this provider's cards, chips and status dot.
 */
data class AiProviderSpec(
    val id: String,
    val label: String,
    val protocol: AiProtocol,
    val baseUrl: String,
    val keyPrefixHint: String,
    val keyUrl: String,
    val keySteps: List<String>,
    val freeNote: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val modelHint: String,
    val requiresBilling: Boolean = false,
    val trainingWarning: String? = null,
    val userSuppliedBaseUrl: Boolean = false,
    val modelsPath: String = "/models",
    val accent: Long,
    /**
     * Whether this provider has an image endpoint at all. Without it, picking an image model is a
     * request to an address that does not exist — Groq, Cerebras, OpenRouter (for the classic
     * endpoint), Anthropic, DeepSeek and Mistral publish text (and audio) APIs only.
     */
    val imageModels: Boolean = false,
    /** Requests per day the free tier allows, when the provider publishes one. */
    val freeDailyLimit: Int? = null,
    /** Short one-liner shown on the capability strip in chat. */
    val speedLabel: String = "fast",
    /**
     * The provider runs a web search for the model, server-side, from a built-in tool the request
     * asks for. Measured on Groq: `{"type":"browser_search"}` in `tools` makes the model search
     * before it answers, with no round trip through this app and no key beyond the one already set.
     * Gemini and Anthropic do the same through their own wires, which is why this flag is only for
     * the OpenAI-shaped providers that have one.
     */
    val nativeSearch: Boolean = false,
) {
    /** Short label for dense chips, e.g. "Google Gemini" -> "Gemini". */
    val shortLabel: String
        get() = when (id) {
            "GEMINI" -> "Gemini"
            "ANTHROPIC" -> "Claude"
            "ZAI" -> "Z.ai"
            "CUSTOM" -> "Custom"
            else -> label
        }
}

object AiProviders {

    val GROQ = AiProviderSpec(
        id = "GROQ",
        label = "Groq",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.groq.com/openai/v1",
        keyPrefixHint = "gsk_…",
        keyUrl = "https://console.groq.com/keys",
        keySteps = listOf(
            "Open console.groq.com and sign in with Google or GitHub.",
            "Left menu → API Keys → Create API Key.",
            "Copy the key (starts with gsk_). It is shown in full only once.",
            "No card needed — the free plan works immediately.",
        ),
        freeNote = "Free per model: 30 requests/min, 1,000 requests/day, 8,000 tokens/min and " +
            "200K tokens/day. The same limits apply to every key on the account, so a second key " +
            "buys you a fresh window only while the first is rate limited.",
        defaultModel = "openai/gpt-oss-20b",
        suggestedModels = listOf("openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b"),
        modelHint = "Suggested: openai/gpt-oss-20b",
        accent = 0xFFF55036,
        freeDailyLimit = 1_000,
        speedLabel = "fastest",
        // Verified against the live API: gpt-oss-20b and gpt-oss-120b both search when asked.
        nativeSearch = true,
    )

    val GEMINI = AiProviderSpec(
        id = "GEMINI",
        label = "Google Gemini",
        protocol = AiProtocol.GEMINI,
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyPrefixHint = "AIza…",
        keyUrl = "https://aistudio.google.com/apikey",
        keySteps = listOf(
            "Open aistudio.google.com/apikey.",
            "Accept the Terms of Service — new accounts get a key automatically.",
            "Otherwise: Create API key → pick a project → Create key.",
            "If the key is marked Unrestricted: Add restrictions → Restrict to Gemini API only.",
            "A brand-new key can take ~1 minute to activate; retry if the first call returns 401.",
        ),
        freeNote = "Free: ~500 requests/day on gemini-3.5-flash-lite (the default here) and " +
            "~20/day on gemini-3.8-flash. No card needed. Limits are per project, so a second key " +
            "from the same project adds no quota — only a key from another project does.",
        defaultModel = "gemini-3.5-flash-lite",
        suggestedModels = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.1-flash-lite"),
        modelHint = "Suggested: gemini-3.5-flash-lite",
        trainingWarning = "On the free tier Google may use what you send to improve its products, " +
            "and human reviewers may read it. Don't send personal or sensitive data.",
        accent = 0xFF4285F4,
        freeDailyLimit = 500,
        speedLabel = "balanced",
        imageModels = true,
    )

    val ZAI = AiProviderSpec(
        id = "ZAI",
        label = "Z.ai (GLM)",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.z.ai/api/paas/v4",
        keyPrefixHint = "api key",
        keyUrl = "https://z.ai/manage-apikey/apikey-list",
        keySteps = listOf(
            "Create an account at z.ai and verify your email.",
            "Console → API Keys (Manage API Key).",
            "Create new key, give it a name, and copy it right away.",
            "Use a Standard key — Coding Plan keys run on a different base URL.",
        ),
        freeNote = "Free: glm-4.7-flash (200K context, 128K output) at \$0 for input and output. " +
            "glm-4.5-flash (text) and glm-4.6v-flash (vision) are free as well. No card.",
        defaultModel = "glm-4.7-flash",
        suggestedModels = listOf("glm-4.7-flash", "glm-4.5-flash", "glm-4.6v-flash"),
        modelHint = "Suggested: glm-4.7-flash",
        accent = 0xFF10B981,
        freeDailyLimit = 1_000,
        speedLabel = "balanced",
        imageModels = true,
    )

    val OPENAI = AiProviderSpec(
        id = "OPENAI",
        label = "OpenAI",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.openai.com/v1",
        keyPrefixHint = "sk-…",
        keyUrl = "https://platform.openai.com/api-keys",
        keySteps = listOf(
            "Sign in at platform.openai.com.",
            "Settings → Billing: add at least \$5 of credit (there is no free tier).",
            "API keys → Create new secret key → copy it.",
        ),
        freeNote = "No free tier — \$5 prepaid credit required.",
        defaultModel = "",
        suggestedModels = emptyList(),
        modelHint = "Add a key to load models",
        requiresBilling = true,
        accent = 0xFF0EA5E9,
        speedLabel = "flagship",
        imageModels = true,
    )

    val ANTHROPIC = AiProviderSpec(
        id = "ANTHROPIC",
        label = "Anthropic Claude",
        protocol = AiProtocol.ANTHROPIC,
        baseUrl = "https://api.anthropic.com",
        keyPrefixHint = "sk-ant-…",
        keyUrl = "https://console.anthropic.com/settings/keys",
        keySteps = listOf(
            "Sign in at console.anthropic.com.",
            "Billing: add credit (there is no free tier).",
            "Settings → API Keys → Create Key → copy it.",
        ),
        freeNote = "No free tier — credit required.",
        defaultModel = "",
        suggestedModels = emptyList(),
        modelHint = "Add a key to load models",
        requiresBilling = true,
        accent = 0xFFD97757,
        speedLabel = "strong",
    )

    val OPENROUTER = AiProviderSpec(
        id = "OPENROUTER",
        label = "OpenRouter",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://openrouter.ai/api/v1",
        keyPrefixHint = "sk-or-…",
        keyUrl = "https://openrouter.ai/keys",
        keySteps = listOf(
            "Sign in at openrouter.ai.",
            "Keys → Create Key → copy it.",
            "Models ending in :free cost nothing (50 requests/day).",
        ),
        freeNote = "Free: 20 RPM and 50 requests/day on :free models (1,000/day after a one-time \$10 top-up).",
        defaultModel = "",
        suggestedModels = emptyList(),
        modelHint = "Add a key to load models",
        accent = 0xFF8B5CF6,
        freeDailyLimit = 50,
        speedLabel = "variety",
    )

    val CEREBRAS = AiProviderSpec(
        id = "CEREBRAS",
        label = "Cerebras",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.cerebras.ai/v1",
        keyPrefixHint = "csk-…",
        keyUrl = "https://cloud.cerebras.ai",
        keySteps = listOf(
            "Sign up at cloud.cerebras.ai (email is enough to start).",
            "API Keys → Create API Key, copy it — it is shown once.",
            "New accounts get $5 of trial credit that lasts 30 days.",
            "After the credit ends, add a payment method or use another provider.",
        ),
        freeNote = "Trial: \$5 credit for 30 days on gpt-oss-120b and qwen-3.8-27b, at 5 requests/min " +
            "and 1M tokens/day. Fastest inference of any provider here — usually first token in under a second.",
        defaultModel = "gpt-oss-120b",
        suggestedModels = listOf("gpt-oss-120b", "qwen-3.8-27b"),
        modelHint = "Suggested: gpt-oss-120b",
        accent = 0xFFFFA116,
        speedLabel = "instant",
    )

    val CUSTOM = AiProviderSpec(
        id = "CUSTOM",
        label = "Custom endpoint",
        protocol = AiProtocol.OPENAI,
        baseUrl = "",
        keyPrefixHint = "key…",
        keyUrl = "",
        keySteps = listOf(
            "Enter the base URL of the server (in the …/v1 form).",
            "Take the key and model name from that server's documentation.",
            "If the server supports /models, the list loads by itself.",
        ),
        freeNote = "Self-hosted servers, LM Studio, Ollama, or any other OpenAI-compatible endpoint.",
        defaultModel = "",
        suggestedModels = emptyList(),
        modelHint = "Add a key to load models",
        userSuppliedBaseUrl = true,
        accent = 0xFF64748B,
        imageModels = true,
    )

    val MISTRAL = AiProviderSpec(
        id = "MISTRAL",
        label = "Mistral",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.mistral.ai/v1",
        keyPrefixHint = "key…",
        keyUrl = "https://console.mistral.ai/api-keys",
        keySteps = listOf(
            "Create an account at console.mistral.ai and verify your phone number.",
            "API Keys → Create new key.",
            "Copy it — it is not shown again.",
        ),
        freeNote = "La Plateforme has a free experiment tier with per-minute and per-month limits on " +
            "the open-weight models (mistral-small, open-mistral-nemo). No card needed.",
        defaultModel = "mistral-small-latest",
        suggestedModels = listOf("mistral-small-latest", "mistral-large-latest", "open-mistral-nemo"),
        modelHint = "Suggested: mistral-small-latest",
        accent = 0xFFFF7000,
        speedLabel = "balanced",
    )

    val DEEPSEEK = AiProviderSpec(
        id = "DEEPSEEK",
        label = "DeepSeek",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.deepseek.com/v1",
        keyPrefixHint = "sk-…",
        keyUrl = "https://platform.deepseek.com/api_keys",
        keySteps = listOf(
            "Sign in at platform.deepseek.com.",
            "Top up a small balance — there is no free tier.",
            "API keys → Create new API key, then copy it.",
        ),
        freeNote = "No free tier. Pay-as-you-go: deepseek-chat is among the cheapest per token, and " +
            "deepseek-reasoner thinks before it answers.",
        defaultModel = "deepseek-chat",
        suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        modelHint = "Suggested: deepseek-chat",
        requiresBilling = true,
        accent = 0xFF4D6BFE,
        speedLabel = "cheap",
    )

    val XAI = AiProviderSpec(
        id = "XAI",
        label = "xAI (Grok)",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.x.ai/v1",
        keyPrefixHint = "xai-…",
        keyUrl = "https://console.x.ai",
        keySteps = listOf(
            "Sign in at console.x.ai with an X account.",
            "API Keys → Create API key.",
            "Copy it: it starts with xai- and is shown once.",
        ),
        freeNote = "No card-free tier on every account; xAI hands out monthly credits to eligible " +
            "accounts. grok-2-image draws pictures on the same key.",
        defaultModel = "grok-3",
        suggestedModels = listOf("grok-3", "grok-3-mini", "grok-2-image-1212"),
        modelHint = "Suggested: grok-3",
        requiresBilling = true,
        accent = 0xFFE5E7EB,
        speedLabel = "flagship",
        imageModels = true,
    )

    /** Free-first order, so a fresh install lands on a provider that works without a card. */
    val all: List<AiProviderSpec> = listOf(
        GROQ, GEMINI, ZAI, CEREBRAS, MISTRAL, OPENROUTER,
        DEEPSEEK, XAI, OPENAI, ANTHROPIC, CUSTOM,
    )

    /** Order the automatic failover tries when several keys exist: free tiers first. */
    val failoverOrder: List<String> = listOf(
        GROQ.id, GEMINI.id, ZAI.id, CEREBRAS.id, MISTRAL.id, OPENROUTER.id,
        DEEPSEEK.id, XAI.id, OPENAI.id, ANTHROPIC.id, CUSTOM.id,
    )

    fun byId(id: String): AiProviderSpec = all.firstOrNull { it.id == id } ?: GROQ

    fun optional(id: String): AiProviderSpec? = all.firstOrNull { it.id == id }

    /** Providers that need a card, so the UI can warn before the user hunts for a free slot. */
    val freeFirst: List<AiProviderSpec> get() = all.filterNot { it.requiresBilling }
}
