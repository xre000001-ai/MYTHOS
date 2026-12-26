package app.mythos.ai

/**
 * Which wire protocol a provider speaks. Everything that is OpenAI-compatible shares one
 * implementation, so adding a provider later is a registry entry rather than new code.
 */
enum class AiProtocol {
    /** POST {base}/chat/completions, `Authorization: Bearer`, SSE `data: {...}` + `[DONE]`. */
    OPENAI,

    /** POST /v1beta/interactions, `x-goog-api-key`, step-based SSE. */
    GEMINI,

    /** POST {base}/v1/messages, `x-api-key` + `anthropic-version`, message-based SSE. */
    ANTHROPIC,
}

/**
 * One provider MYTHOS can talk to.
 *
 * MYTHOS ships **no** AI of its own and never proxies a request through our servers: the user
 * brings their own key, it is stored encrypted on the device (see [AiKeyStore]) and every request
 * goes straight from the phone to the provider.
 *
 * @param keyUrl the page where the user creates the key. Shown inside the app, so nobody has to
 *   leave it guessing where a key comes from.
 * @param keySteps short, numbered instructions mirrored from that console.
 * @param freeNote what the free tier actually gives, in the provider's own currency of limits.
 * @param suggestedModels model ids verified against each provider's live catalogue. They are
 *   suggestions in an editable field, never a hard-coded assumption.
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
    /** Custom endpoints cannot be listed ahead of time, so the user types everything. */
    val userSuppliedBaseUrl: Boolean = false,
)

object AiProviders {

    val GROQ = AiProviderSpec(
        id = "GROQ",
        label = "Groq",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.groq.com/openai/v1",
        keyPrefixHint = "gsk_…",
        keyUrl = "https://console.groq.com/keys",
        keySteps = listOf(
            "console.groq.com-এ Google বা GitHub দিয়ে সাইন ইন করো।",
            "বাঁ দিকের মেনু থেকে API Keys → Create API Key।",
            "key কপি করো (gsk_ দিয়ে শুরু) — একবারই পুরোটা দেখায়।",
            "কার্ড লাগে না; ফ্রি প্ল্যান এখনই কাজ করবে।",
        ),
        freeNote = "ফ্রি: ১০ RPM, দিনে ১০০ রিকোয়েস্ট প্রতিটি মডেলে (৩টি মডেল = ~৩০০/দিন)। " +
            "Whisper আলাদা: ১০০ রিকোয়েস্ট, ২ ঘণ্টা অডিও/দিন।",
        defaultModel = "openai/gpt-oss-20b",
        suggestedModels = listOf(
            "openai/gpt-oss-20b",
            "openai/gpt-oss-120b",
            "qwen/qwen3.8-27b",
            "openai/gpt-oss-safeguard-20b",
        ),
        modelHint = "openai/gpt-oss-20b",
    )

    val GEMINI = AiProviderSpec(
        id = "GEMINI",
        label = "Google Gemini",
        protocol = AiProtocol.GEMINI,
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyPrefixHint = "AIza…",
        keyUrl = "https://aistudio.google.com/apikey",
        keySteps = listOf(
            "aistudio.google.com/apikey খোলো।",
            "Terms of Service মেনে নাও — নতুন অ্যাকাউন্টে key নিজে থেকেই তৈরি হয়ে যায়।",
            "নাহলে Create API key → project বেছে নিয়ে Create key।",
            "key-এর পাশে Unrestricted লেখা থাকলে Add restrictions → Restrict to Gemini API only করো।",
            "নতুন key চালু হতে ~১ মিনিট লাগতে পারে (প্রথমে 401 এলে আবার চেষ্টা করো)।",
        ),
        freeNote = "ফ্রি: 3.1-flash-lite দিনে ~৫০০ রিকোয়েস্ট, 3.8-flash দিনে ~২০। কার্ড লাগে না। " +
            "লিমিট project-ভিত্তিক — একই project-এ বেশি key বানালে কোটা বাড়ে না।",
        defaultModel = "gemini-3.1-flash-lite",
        suggestedModels = listOf(
            "gemini-3.1-flash-lite",
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-helium",
            "gemini-4-hydrogen",
            "gemini-4-carbon",
        ),
        modelHint = "gemini-3.1-flash-lite",
        trainingWarning = "Gemini-র ফ্রি টিয়ারে পাঠানো লেখা Google তার প্রোডাক্ট উন্নয়নে ব্যবহার করতে পারে " +
            "এবং মানুষের রিভিউয়ার পড়তে পারে। ব্যক্তিগত/সংবেদনশীল তথ্য পাঠাবে না।",
    )

    val ZAI = AiProviderSpec(
        id = "ZAI",
        label = "Z.ai (GLM)",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.z.ai/api/paas/v4",
        keyPrefixHint = "api key",
        keyUrl = "https://z.ai/manage-apikey/apikey-list",
        keySteps = listOf(
            "z.ai-তে অ্যাকাউন্ট খোলো (ইমেইল ভেরিফাই করো)।",
            "Console → API Keys / Manage API Key পেজে যাও।",
            "Create new key → নাম দাও → সাথে সাথে কপি করো।",
            "Standard key নাও (Coding Plan key নয় — সেটা অন্য base URL-এ চলে)।",
        ),
        freeNote = "ফ্রি: glm-4.7-flash (২০০K context, 128K output) ইনপুট/আউটপুট দুটোই \$০। " +
            "সাথে glm-4.5-flash (টেক্সট) আর glm-4.6v-flash (ছবি)ও ফ্রি। কার্ড লাগে না।",
        defaultModel = "glm-4.7-flash",
        suggestedModels = listOf(
            "glm-4.7-flash",
            "glm-4.5-flash",
            "glm-4.6v-flash",
            "glm-4.7",
            "glm-5.3-flash",
        ),
        modelHint = "glm-4.7-flash",
    )

    val OPENAI = AiProviderSpec(
        id = "OPENAI",
        label = "OpenAI",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.openai.com/v1",
        keyPrefixHint = "sk-…",
        keyUrl = "https://platform.openai.com/api-keys",
        keySteps = listOf(
            "platform.openai.com-এ সাইন ইন করো।",
            "Settings → Billing-এ গিয়ে অন্তত \$৫ ক্রেডিট যোগ করো (ফ্রি টিয়ার নেই)।",
            "API keys → Create new secret key → কপি করো।",
        ),
        freeNote = "ফ্রি টিয়ার নেই — \$৫ প্রিপেইড লাগে।",
        defaultModel = "",
        suggestedModels = listOf("gpt-4.1-mini", "gpt-4.1"),
        modelHint = "মডেল ID (কনসোল থেকে দেখো)",
        requiresBilling = true,
    )

    val ANTHROPIC = AiProviderSpec(
        id = "ANTHROPIC",
        label = "Anthropic Claude",
        protocol = AiProtocol.ANTHROPIC,
        baseUrl = "https://api.anthropic.com",
        keyPrefixHint = "sk-ant-…",
        keyUrl = "https://console.anthropic.com/settings/keys",
        keySteps = listOf(
            "console.anthropic.com-এ সাইন ইন করো।",
            "Billing-এ ক্রেডিট যোগ করো (ফ্রি টিয়ার নেই)।",
            "Settings → API Keys → Create Key → কপি করো।",
        ),
        freeNote = "ফ্রি টিয়ার নেই — ক্রেডিট লাগে।",
        defaultModel = "",
        suggestedModels = listOf("claude-sonnet-4-5", "claude-haiku-4-5"),
        modelHint = "মডেল ID (কনসোল থেকে দেখো)",
        requiresBilling = true,
    )

    val OPENROUTER = AiProviderSpec(
        id = "OPENROUTER",
        label = "OpenRouter",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://openrouter.ai/api/v1",
        keyPrefixHint = "sk-or-…",
        keyUrl = "https://openrouter.ai/keys",
        keySteps = listOf(
            "openrouter.ai-এ সাইন ইন করো।",
            "Keys → Create Key → কপি করো।",
            "মডেলের নামের শেষে :free থাকলে সেটা ফ্রি (দিনে ৫০টি)।",
        ),
        freeNote = "ফ্রি: `:free` মডেলে ২০ RPM, দিনে ৫০ রিকোয়েস্ট (একবার \$১০ টপ-আপে দিনে ১,০০০)।",
        defaultModel = "",
        suggestedModels = listOf("openrouter/free", "z-ai/glm-5.3:free", "google/gemma-4-31b-it:free"),
        modelHint = "provider/model:free",
    )

    val CUSTOM = AiProviderSpec(
        id = "CUSTOM",
        label = "Custom (OpenAI-compatible)",
        protocol = AiProtocol.OPENAI,
        baseUrl = "",
        keyPrefixHint = "key…",
        keyUrl = "",
        keySteps = listOf(
            "যে সার্ভিস ব্যবহার করবে তার base URL দাও (…/v1 আকারে)।",
            "key আর মডেলের নাম তার ডকুমেন্টেশন থেকে বসাও।",
        ),
        freeNote = "নিজের হোস্ট করা সার্ভার, LM Studio, Ollama বা অন্য যেকোনো OpenAI-compatible endpoint।",
        defaultModel = "",
        suggestedModels = emptyList(),
        modelHint = "মডেলের নাম",
        userSuppliedBaseUrl = true,
    )

    /** Order matters: the free-first providers come first, so a fresh install lands on a usable key. */
    val all: List<AiProviderSpec> = listOf(GROQ, GEMINI, ZAI, OPENAI, ANTHROPIC, OPENROUTER, CUSTOM)

    fun byId(id: String): AiProviderSpec = all.firstOrNull { it.id == id } ?: GROQ
}
