# STT.ai দিয়ে লাইভ / অটো সাবটাইটেল — MYTHOS প্লেয়ারে কীভাবে বসবে

> গবেষণা ডকুমেন্ট। কোনো কোড পুশ করা হয়নি, কোনো ফাইল বদলানো হয়নি।
> সব "ফাইল:লাইন" MYTHOS repo (head `c0c0879`) থেকে পড়া — সেই জায়গাগুলোই যেখানে বসাতে হবে।

---

## ১. STT.ai আসলে কী

| বিষয় | মান |
|---|---|
| Base URL | `https://api.stt.ai` |
| Auth | `Authorization: Bearer <key>` (key: Account Settings) |
| Anonymous | দিনে ৩টা, IP প্রতি |
| Free (signup) | শুরুতেই **৬০০ মিনিট**, max file 500 MB, **concurrent 2** |
| Paid | credit-ভিত্তিক, max file 2 GB, **concurrent 5**, $5/mo থেকে |
| Credit | **1 credit = 1 মিনিট অডিও** (round up) |
| Model | `large-v3-turbo` (default), `medium`, `small` — ফ্রি; `large-v3` / `stt-ai-enhanced` — paid plan লাগে (না থাকলে চুপচাপ turbo দিয়ে সার্ভ হয়) |
| ভাষা | ১০০+ , ISO 639-1 কোড — **`bn` (বাংলা) আছে** |
| ফরম্যাট | MP3, WAV, FLAC, OGG, M4A, AAC, OPUS, WMA, MP4, WebM, MKV, AVI, MOV… |

তিনটে endpoint যা এখানে লাগবে:

1. **`POST /v1/transcribe`** — **অডিও ফাইল** পাঠাও (ভিডিও লাগে না) → `json` / `txt` / **`srt`** / **`vtt`**, সাথে word-level timestamps, language detect। এটাই "একবার বানিয়ে রাখা" রাস্তা।
2. **`WS wss://api.stt.ai/v1/stream`** — রিয়েল-টাইম। raw PCM **16-bit, 16 kHz, mono**, partial/final টেক্সট।
3. `GET /v1/models`, `GET /v1/languages` — auth ছাড়াই পাওয়া যায় (fetched list দিয়ে picker বানানো যাবে)।

সূত্র: [stt.ai/api](https://stt.ai/api/), [stt.ai](https://stt.ai/)

---

## ২. Streaming protocol — অক্ষরে অক্ষরে

```
1. connect  wss://api.stt.ai/v1/stream      (Authorization: Bearer <key> header)
2. send text {"language":"bn","model":"large-v3-turbo"}
3. recv text {"status":"ready"}              ← এর আগে অডিও পাঠানো যাবে না
4. send binary  raw PCM Int16, 16 kHz, mono  (একটানা chunk, যেমন 100 ms = 3200 bytes)
5. recv text {"partial":"...", "text":"..."}  ← partial = চলমান অনুমান, text = finalized segment
6. send text {"action":"stop"}                → শেষ segment flush হয়, {"is_final":true}
```

যা **নেই** — এবং ডিজাইনে ধরে নিতে হবে:

- stream-এ **word timestamp নেই**, segment-এর start/end-ও নেই। তাই "কোন লাইন কখন দেখাবে" সেটা **আমাদের দিক থেকে** হিসাব করতে হবে (নিচে §৪.৫)।
- `partial` অস্থির — server (Whisper) পুরো বাক্য শুনে আবার লিখে দেয়, তাই শেষ অক্ষরগুলো লাফায়। UI-তে partial আলাদা করে দেখানো ছাড়া উপায় নেই।
- VAD ফোনভিত্তিক; সিনেমার মিউজিক/সাইলেন্সে Whisper-এর bekannt সমস্যা: **hallucination** (হঠাৎ "Thank you for watching" জাতীয় লাইন)। এটা client-side ফিল্টার করতে হবে।

**দেরি (latency)** — ডকুমেন্টে সংখ্যা নেই। Whisper-ভিত্তিক segment-streaming-এ বাস্তবে সাধারণত **১–৩ সেকেন্ড/লাইন**। ঠোঁটের সাথে হুবহু মেলানো যাবে না; "লাইভ সাব" হবে বোঝার মতো, Netflix-এর মতো নয়। এটা device-এ মেপে নিতে হবে।

---

## ৩. দুইটা রাস্তা — সিদ্ধান্তটা এখানেই

| | **A. লাইভ tap** (রিয়েল-টাইম) | **B. আগে থেকে SRT** (batch) |
|---|---|---|
| কী হয় | প্লেয়ারের ডিকোড করা PCM → WS → স্ক্রিনে টেক্সট | পুরো ফাইলের অডিও → `/v1/transcribe` → **SRT** → সাধারণ সাবটাইটেল ট্র্যাক |
| প্রথম লাইন কতক্ষণে | ১–৩ সে | পুরো ফিল্ম: ~৫–১৫ মিনিট (একবার) |
| Sync | এলোমেলো, drift হয় | নিখুঁত (SRT-এর নিজের টাইমকোড) |
| Seek | WS রিসেট করতে হয়, ইতিহাস হারায় | free — ফাইল থাকলে যেকোনো জায়গায় |
| পুনরায় দেখলে | আবার পুরো খরচ | **শূন্য** (cache) |
| MYTHOS-এ বসানো | নতুন অডিও পাইপলাইন + WS + cue render | **`addExternalSubtitleAtRuntime()` — এক লাইন** |
| খরচ | মিনিট-ভিত্তিক, একই | একই (১ credit/মিনিট) |
| ভাঙার ঝুঁকি | বেশি (mpv engine, offload, seek, VAD) | কম |

**সুপারিশ:** দুটোই বানাও, কিন্তু **B আগে** — কারণ MYTHOS-এ ইতিমধ্যেই বাইরের সাবটাইটেলের পুরো ব্যবস্থা আছে (`ExternalSubtitleInput`, `addExternalSubtitleAtRuntime` @ `MythosPlayerController.kt:1864`, sync calculator, SDH filter, font/edge/color/bottom-fraction styling)। SRT ফাইল পেলে **সব কিছু এমনিতেই কাজ করে** — স্টাইল, offset, SDH, ট্র্যাক মেনু।

A তখন B-এর উপরে বোনাস: যেখানে sub নেই / পুরো ফিল্মের জন্য অপেক্ষা করা যায় না (লাইভ TV, স্পোর্টস)।

---

## ৪. রাস্তা A — লাইভ tap, MYTHOS-এর নিজের কোডে

### ৪.১ অডিও কোথা থেকে তুলব

প্লেয়ার বানানোর জায়গা ইতিমধ্যেই আছে:

`core/player/src/main/kotlin/app/mythos/core/player/PlayerDecoderPipeline.kt:133-165`

```kotlin
val builder = DefaultAudioSink.Builder(context)
    .setEnableFloatOutput(enableFloatOutput)
    .setEnableAudioTrackPlaybackParams(enableAudioOutputPlaybackParameters)
...
if (useDownmix) {
    buildDownmixProcessor(config)?.let { proc -> builder.setAudioProcessors(arrayOf(proc)) }
}
```

এখানেই `TeeAudioProcessor` ঢোকাতে হবে — এটা ExoPlayer-এর অফিসিয়াল "নীরবে অডিও কপি নেওয়ার" জায়গা: বাইট বদলায় না, শুধু একটা কপি sink-কে দেয়।

```kotlin
// PlayerDecoderPipeline.buildAudioSink(...)
val processors = buildList {
    if (useDownmix) buildDownmixProcessor(config)?.let(::add)
    liveCaptionSink?.let { add(TeeAudioProcessor(it)) }   // ← নতুন
}
if (processors.isNotEmpty()) builder.setAudioProcessors(processors.toTypedArray())
```

> ⚠️ **Media3 1.8-এর সই (signature) সাবধানে** — 1.8-এ `AudioBufferSink`:
> ```kotlin
> fun flush(sampleRateHz: Int, channelCount: Int, @C.PcmEncoding encoding: Int)
> fun handleBuffer(buffer: ByteBuffer)   // presentationTimeUs আর নেই
> ```
> sample rate / channel count `flush()`-এ আসে, দেখে রাখতে হবে।

> ⚠️ **resampler কখনোই playback chain-এ বসাবে না।** প্লে-ব্যাক চেইনে `SonicAudioProcessor` দিয়ে 16 kHz বানালে **শোনার অডিও-ও** 16 kHz হয়ে যাবে (খারাপ শব্দ)। Tee চেইনে বসিয়ে 48 kHz-তেই ট্যাপ করো, আর **নিজের worker thread-এ** downmix + resample করো।

### ৪.২ Offload বন্ধ করতে হবে (নাহলে tap কিছুই পাবে না)

`MythosPlayerController.kt:855-869` — অ্যাপ এখন শর্তসাপেক্ষে audio offload **চালু** করে:

```kotlin
if (allowOffload) {
    paramsBuilder.setAudioOffloadPreferences(... AUDIO_OFFLOAD_MODE_ENABLED)
} else {
    paramsBuilder.setAudioOffloadPreferences(TrackSelectionParameters.AudioOffloadPreferences.DEFAULT)
}
```

Offload চালু থাকলে ডিকোডিং হার্ডওয়্যারে চলে যায়, PCM প্রসেসর চেইন **বাইপাস** হয় → লাইভ সাব পাবে না। তাই লাইভ সাব চালু থাকলে `allowOffload = false` বাধ্যতামূলক।
(ফল: কিছু ডিভাইসে ব্যাটারি একটু বেশি খরচ — এটা স্বাভাবিক।)

### ৪.৩ PCM → 16 kHz mono

```kotlin
class LiveCaptionTap(
    private val onPcm: (ShortArray) -> Unit,
) : TeeAudioProcessor.AudioBufferSink {

    private var rate = 48_000
    private var channels = 2
    private val resampler = LinearResampler() // target 16 kHz

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        rate = sampleRateHz; channels = channelCount
        resampler.reset(rate, 16_000)
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        // buffer read-only এবং ExoPlayer রি-ইউজ করে → সাথে সাথে কপি করতে হবে,
        // অন্য thread-এ reference পাঠালে corruption হবে
        val shorts = ShortArray(buffer.remaining() / 2)
        buffer.asShortBuffer().get(shorts)          // buffer position নিজে সরাবেন না
        val mono = downmix(shorts, channels)         // (L+R)/2
        onPcm(resampler.resample(mono))              // 48k→16k, linear + 1-pole low-pass
    }
}
```

- ৪৮ kHz → ১৬ kHz: সরল "প্রতি ৩টা স্যাম্পলে ১টা" নিলে aliasing হবে; ছোট low-pass (এক pole) + linear interpolation যথেষ্ট, CPU negligible।
- worker thread = `Dispatchers.Default` single-thread dispatcher; `LinkedBlockingQueue`-এ ByteArray দাও, render thread-এ কাজ নেই।

### ৪.৪ WebSocket ক্লায়েন্ট (OkHttp — অ্যাপে আগেই আছে, 4.12.0)

```kotlin
val ws = OkHttpClient.Builder()
    .pingInterval(20, TimeUnit.SECONDS)
    .build()
    .newWebSocket(
        Request.Builder()
            .url("wss://api.stt.ai/v1/stream")
            .header("Authorization", "Bearer $key")
            .build(),
        listener,
    )
// open → ws.send("""{"language":"bn","model":"large-v3-turbo"}""")
// onMessage {"status":"ready"} → তবেই 3200-byte chunk পাঠানো শুরু
// sending cadence: বাস্তব সময়ের সাথে ~100 ms পিছিয়ে (buffering করবেন না, VAD ভুল হয়)
```

state machine যা লাগবে: `Idle → Connecting → Ready → Streaming → Finalizing → Closed`, সাথে exponential backoff (1s, 2s, 4s, max 3 বার), `onFailure`-এ UI-তে "Live sub বন্ধ হয়ে গেছে"।

### ৪.৫ cue বানানো (timestamp নেই, তাই নিজের হিসাব)

```
segmentStartMs  = যেই player position থেকে আমরা এই utterance-এর অডিও পাঠানো শুরু করেছি
final এলে      = (segmentStartMs → player.currentPosition) উইন্ডোতে cue দেখাও
partial এলে    = শেষ final-এর নিচে ধূসর/italic লাইনে দেখাও (স্থির নয়)
seek/pause     = সব clear, WS stop+reconnect, segmentStartMs রিসেট
```

hallucination গার্ড: ফাইনাল টেক্সট যদি ~১.৫ সে-এর কম স্পিচে ৩+ শব্দ আসে, বা টানা একই লাইন repeat হয় → drop।

### ৪.৬ কোথায় দেখাবে — দুটো অপশন

1. **`PlayerView.subtitleView.setCues(listOf(cue))`** — MYTHOS-এর সাবটাইটেল স্টাইল (font, edge, opacity, bottom fraction, `subBottomFrac`) এমনিতেই প্রযোজ্য হবে, কারণ `PlayerScreen.kt:1247-1290` ওই view-টাই সাজায়।
   শর্ত: ওই সময় **কোনো ইনবিল্ট সাবটাইটেল ট্র্যাক সিলেক্টেড থাকা যাবে না**, নাহলে PlayerView আর আমরা — দু'জনে cue লিখে লড়াই করব (double subtitle)।
2. **Compose overlay** (নিরাপদ): `PlayerScreen`-এ `PlayerView`-এর উপরে `Text`, একই prefs থেকে স্টাইল, `effectiveBottomFrac` ব্যবহার। ইনবিল্ট sub-এর সাথে সংঘর্ষ হয় না। **এইটাই সুপারিশ** — ৪.৬.১-এর ঝুঁকি শূন্য।

### ৪.৭ mpv engine

`MpvPlayerController` (hi10p fallback) ExoPlayer-এর প্রসেসর চেইন ব্যবহার করে না → সেখানে `TeeAudioProcessor` অচল। ওখানে **AudioPlaybackCapture** (API 29+, `AudioRecord` + `AudioPlaybackCaptureConfiguration`, `RECORD_AUDIO` permission) দিয়ে অ্যাপের নিজের playback ধরা যাবে — কিন্তু তখন permission prompt লাগবে, আর minSdk 26 বলে 26–28-এ ওই পথ নেই।
**সমাধান:** লাইভ সাব শুধু ExoPlayer path-এ; mpv-তে বাটনটা disabled + "SRT বানিয়ে নাও" (path B) offer করো।

---

## ৫. রাস্তা B — একবার SRT বানিয়ে রাখা (সুপারিশকৃত মূল পথ)

> **ভিডিও কখনোই আপলোড হয় না।** শুধু অডিও স্ট্রিম, আর সেটাও **রি-এনকোড না করে** —
> শুধু অডিও ট্র্যাকটুকু বের করে পাঠানো। নিচের তিনটা উপায়, খরচ ও গতির ক্রমে।

### ৫.০ তিনটা কৌশল — কোনটা কোথায়

| | কী পাঠাও | কত দ্রুত | কখন |
|---|---|---|---|
| **L1 — লাইভ tap** | কোনো ফাইল নেই; চলার সময় PCM স্ট্রিম | তাৎক্ষণিক | HLS/IPTV, লাইভ খেলা, পুরো ফিল্মের জন্য অপেক্ষা করা যায় না |
| **L2 — lossless extract** | অডিও ট্র্যাকটা **রি-এনকোড ছাড়া** mux করা `.m4a` | **সেকেন্ড** (প্রগতিশীল MP4/MKV) | ডিফল্ট — যেখানে একটাই ফাইল URL আছে |
| **L3 — re-encode** | Transformer দিয়ে AAC-তে রূপান্তর | মিনিট-স্কেল | AC3/EAC3/DTS/TrueHD/FLAC — যা সরাসরি mux হয় না |

**L2 কেন গুরুত্বপূর্ণ:** `MediaExtractor` + `MediaMuxer` দিয়ে শুধু অডিও স্যাম্পলগুলো কপি করা হয় —
কোনো ডিকোড/এনকোড নেই, তাই ২ ঘণ্টার ফিল্মেও **কয়েক সেকেন্ড**, আর কোয়ালিটি হুবহু আসল।
ফাইল সাইজ = আসল অডিও বিটরেট: AAC 128 kbps ≈ **~115 MB / ২ ঘণ্টা**, 256 kbps ≈ 230 MB — ফ্রি tier-এর 500 MB-এ আরামসে।

### ৫.১ L2 — রিমোট URL থেকে সরাসরি অডিও টানা

ভিডিও ডাউনলোড করা লাগে না। OkHttp-র range request দিয়ে একটা seekable `MediaDataSource` বানিয়ে
`MediaExtractor`-কে সেটাই দাও — extractor শুধু যে বাইটগুলো দরকার (moov + অডিও ট্র্যাক) সেগুলোই টানে।

```kotlin
class HttpMediaDataSource(private val url: String, private val client: OkHttpClient) : MediaDataSource() {
    // length() → HEAD/Range দিয়ে content-length
    // readAt(position, buffer, offset, size) → "Range: bytes=p-(p+size-1)"
}

val extractor = MediaExtractor()
extractor.setDataSource(HttpMediaDataSource(streamUrl, client))   // API 23+
val audioTrack = (0 until extractor.trackCount)
    .first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
extractor.selectTrack(audioTrack)

val muxer = MediaMuxer(outPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)  // AAC → .m4a
val dst = muxer.addTrack(extractor.getTrackFormat(audioTrack))
muxer.start()
val buf = ByteBuffer.allocateDirect(256 * 1024)
while (true) {
    val size = extractor.readSampleData(buf, 0)
    if (size < 0) break
    muxer.writeSampleData(dst, buf, extractor.getSampleTime().let { MediaCodec.BufferInfo().apply {
        offset = 0; size = size.also { }; presentationTimeUs = it
    } })
    extractor.advance()
}
muxer.stop(); muxer.release(); extractor.release()
```

- **AAC** → `MUXER_OUTPUT_MPEG_4` → `.m4a` ✔ (stt.ai তে allowed)
- **Opus/Vorbis/FLAC** → `MUXER_OUTPUT_OGG` → `.ogg` ✔ (allowed তালিকায় আছে)
- **AC3/EAC3/DTS/TrueHD** → `MediaMuxer` এই কোডেক মোড়কবন্দি করতে পারে না → **L3** (Transformer → AAC)

### ৫.২ L3 — শুধু যেখানে দরকার

```kotlin
val edited = EditedMediaItem.Builder(mediaItem)
    .setRemoveVideo(true)                       // ← ভিডিও বাদ
    .build()
Transformer.Builder(context)
    .addListener(/* success → file */)
    .build()
    .start(edited, cacheFile)                   // cacheDir/subs/<key>.m4a
```
বর্তমান অডিও কোডেক AC3/DTS হলে এটাই পথ। Transformer অ্যাপের নিজের ডিকোডার ব্যবহার করে,
তাই আলাদা native lib লাগে না।

### ৫.৩ POST

```
POST https://api.stt.ai/v1/transcribe
Authorization: Bearer <key>
multipart: file=<audio only .m4a/.ogg>  model=large-v3-turbo  language=bn
           response_format=srt  diarize=false
→ সোজা SRT টেক্সট
```

### ৫.৪ প্লেয়ারে ঢোকানো — MYTHOS-এ ইতিমধ্যেই আছে

```kotlin
playerController.addExternalSubtitleAtRuntime(
    ExternalSubtitleInput(url = srtFile.toUri().toString(), language = "bn", label = "AI বাংলা"),
)
```
এরপর ট্র্যাক মেনু, sync offset, SDH filter, স্টাইল — সব কাজ করে।

### ৫.৫ cache (আবার টাকা না লাগার জন্য)

key = `sha1(mediaId | streamHost | language | model)` → `cacheDir/subs/<key>.srt`
ফাইল থাকলে ০ ms, খরচ ০। না থাকলে: বাটন → progress → ট্র্যাক যোগ।

### ৫.৬ L1 আর L2 একসাথে (সেরা ব্যবহার)

লাইভ tap চালু থাকলে যেই `final` টেক্সটগুলো আসে সেগুলো **সাথে সাথে SRT-এ জমা করো**
(`presentationTimeUs` = কখন সেই অডিও প্লে হয়েছিল)। ফলে:

- প্রথমবার দেখার সময়ই সাব দেখতে পাও (কোনো অপেক্ষা নেই),
- দেখা শেষে `cacheDir/subs/<key>.srt` তৈরি — **দ্বিতীয়বার থেকে সাধারণ সাবটাইটেল ট্র্যাক, খরচ ০, seek করা যায়**।

এটাই "অডিও পাঠাও, ভিডিও না" — এর সবচেয়ে ভালো রূপ: কোনো ফাইল আপলোড নেই, শুধু শোনা অডিও স্ট্রিম করে
আর ফলাফল জমিয়ে রাখা হয়।

## ৬. UX — "ক্লিক করলেই সাব"

**সাবটাইটেল প্যানেলে** (যেখানে এখন track list):

```
কোনো sub নেই?
  [ AI দিয়ে সাব বানাও ]        ← এক ট্যাপ
      ভাষা: অটো / বাংলা / ইংরেজি
      মডেল: Turbo (দ্রুত) / Large V3 (paid)
```

state গুলো সৎভাবে দেখাও:
`Sub নেই → অডিও বের হচ্ছে (12%) → আপলোড হচ্ছে → ট্রান্সক্রাইব হচ্ছে (আনুমানিক ৪ মিনিট) → প্রস্তুত ✓`
সাথে cancel, আর app বন্ধ হলেও কাজ চলবে (WorkManager) — ২ ঘণ্টার ফিল্মের জন্য এটা জরুরি।

লাইভ (path A) আলাদা টগল: `Live AI captions` — শুধু ExoPlayer path-এ, offload অফ, ব্যাটারি বেশি খরচ, সতর্কবার্তা সহ।

---

## ৭. খরচ, সীমা আর বাস্তবতা

| বিষয় | হিসাব |
|---|---|
| 2h ফিল্ম | 120 credits/min → ফ্রি 600 মিনিটে **৫টা ফিল্ম** |
| পুনরায় দেখা | cache থাকলে **০** |
| Concurrent | ফ্রি ২, paid ৫ — এক ডিভাইসে সমস্যা নেই |
| লাইভ 2h | একই 120 মিনিট + ডেটা (16 kHz mono PCM = **~115 MB/ঘণ্টা** upload) |
| Anonymous | দিনে ৩টা, কিন্তু anonymous-এ key নেই → user-এর নিজের key দরকার |

**গুণমানের সীমা, সৎভাবে:**
- Whisper-ভিত্তিক, তাই বাংলায় WER ইংরেজির চেয়ে বেশি; নাম-বিশেষ্য ভুল হবে।
- মিউজিক/সাইলেন্সে hallucination — ফিল্টার ছাড়া লজ্জার জিনিস দেখাবে।
- লাইভে partial লাফাবে — এটা "প্রায় ঠিক" অনুভূতি, "পারফেক্ট" না।
- **প্রাইভেসি:** পুরো ফিল্মের অডিও তৃতীয় পক্ষের সার্ভারে যাচ্ছে। সেটিংসে স্পষ্ট লেখা দরকার + user-এর নিজের key ছাড়া চালু না হওয়া।

---

## ৮. যদি STT.ai-এর গুণমান/দেরি না জোটে — বিকল্প

| সার্ভিস | কেন | Bengali |
|---|---|---|
| **Deepgram Nova-3** | word timestamps, <300 ms, streaming-এ সেরা | হ্যাঁ (multi) |
| **Soniox stt-rt-v6** | streaming + translation একসাথে, সস্তা | হ্যাঁ |
| **AssemblyAI Universal-Streaming** | partial খুব স্থির | সীমিত |
| **Smallest AI Pulse** | সস্তা, streaming, `bn` লিস্টেড | হ্যাঁ |
| **Gnani Prisma** | ভারতীয় ভাষায় টিউনড, VAD হেডার নিয়ন্ত্রণযোগ্য | হ্যাঁ |
| **Google STT v2 (Chirp)** | বাংলা ভালো, GCP billing | হ্যাঁ |
| **Whisper on-device (sherpa-onnx)** | অফলাইন, খরচ ০, প্রাইভেসি | ছোট মডেলে দুর্বল |

STT.ai-র বড় সুবিধা: **key একটাই, free 600 মিনিট, SRT সরাসরি** — প্রথম ভার্সনের জন্য আদর্শ। পরে provider বদলানোর মতো করে (interface-এর পিছনে) বানানো উচিত, ঠিক যেমন এখন AI provider গুলো করা আছে।

---

## ৯. MYTHOS-এ বাস্তবায়নের ক্রম (প্রস্তাব)

| ধাপ | ফাইল | কাজ | সময় |
|---|---|---|---|
| 1 | `AiSettings` / API-key screen | STT.ai key যোগ (AI key-এর পাশে, আলাদা সেকশন) | ২ ঘণ্টা |
| 2 | নতুন `core/player/.../SubtitleGenerator.kt` | Transformer → m4a → POST → SRT → cache | ১ দিন |
| 3 | player subtitle panel | "AI দিয়ে সাব বানাও" + progress + `addExternalSubtitleAtRuntime` | আধা দিন |
| 4 | WorkManager job | app বন্ধ হলেও চলবে, notification | আধা দিন |
| 5 | `live/` module (path A): tap + WS + overlay | Tee, resampler, WS, cue | ২–৩ দিন |
| 6 | offload গার্ড | `MythosPlayerController.kt:855` — লাইভ সাব অন থাকলে offload বন্ধ | ১ ঘণ্টা |

**প্রথম রিলিজে ১–৪ (path B) দাও** — এটাই "ক্লিক করলেই সাব" চাহিদার ৯০% মেটায়, ঝুঁকি কম, আর MYTHOS-এর বিদ্যমান সাবটাইটেল ব্যবস্থার পুরো সুবিধা পায়। লাইভ (৫–৬) পরের ধাপ।

---

## ১০. device-এ যা মাপতে হবে (পরে)

1. `/v1/transcribe` বাংলায় আসল WER — ১০ মিনিটের ক্লিপে।
2. SRT টাইমকোড প্লেয়ারের সাথে ঠিক বসে কি না (audio-only re-encode করলে টাইমিং সরে না, যাচাই)।
3. Transformer-এ audio-only বের করতে কত সময় (২ ঘণ্টা ফিল্মে)।
4. লাইভ: partial→final দেরি, drift ৩০ মিনিটে কত।
5. free tier-এর ২ concurrent-এ কোনো 429 আসে কি না।

---

### এক লাইনে
> **SRT বানিয়ে বাইরের সাবটাইটেল হিসেবে বসাও** — MYTHOS-এ ওই পথ ইতিমধ্যেই তৈরি; লাইভ tap (TeeAudioProcessor + WS + Compose overlay) পরের ধাপ, আর ওটা ExoPlayer path-এই সীমিত থাকবে।
