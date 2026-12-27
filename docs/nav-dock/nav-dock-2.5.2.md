# 2.5.2 — the nine things the screenshots showed

## Discover and Home, with nothing installed

- **Discover**: the sentence under *No addons installed* is gone. The title and the button were
  already saying it.
- **Home**: the app mark, *Ready to stream* and *Add a Stremio manifest to populate your catalog*
  are gone. Home now shows Discover's empty state — the circular extension icon, *No addons
  installed*, *Open Addons* — because it is the same situation.

## Settings

- The profile card at the top of the list is gone. Which profile is active is stated inside
  **Account**, where profiles are switched; it was repeating itself in front of every category.

## The navigation bar

| Reported | Cause | Fix |
|---|---|---|
| "Corner radius does nothing" | The radius was applied only to the two corners *beside the orb* — and the orb is drawn over that gap, so nothing visible ever changed. | All four corners of each pill take the radius, capped at half the bar's height. The default moved to 32dp, which at a 64dp bar is exactly the semicircular end the bar always had, and 0 is now a square bar. Range 0–32. |
| "Colours work but the ones on the right can't be seen" | Eight 30dp swatches plus gaps is 310dp in a row that could not wrap. | Wrapped in a `FlowRow`: they flow onto a second line instead of off the screen. |
| Full check | The dock is tunable up to a 96dp orb, which makes a bar 127dp tall, but every screen reserved a flat 112dp. | `bottomContentPadding` is 132dp, so the last row of a list clears the tallest bar the settings can build. |

## The assistant

- **Pictures**: `![shot](https://x/y.png "Screenshot")` — the title form, which is what most models
  write — failed to parse and arrived as text. A bare image URL on its own line was a plain link.
  Both render as pictures now.
- **"Tool models can't chat"**: the picker offered every model the provider returned, including
  image, audio, embedding and classifier ones, none of which can answer a message — and a saved
  choice of one was restored at launch. The picker now lists text-chat models only, a saved
  non-chat model is not restored, and a reply that comes back empty says which of the two
  happened instead of a bare "No reply".
- **Reasoning models**: DeepSeek R1, QwQ, vLLM and Groq's gpt-oss at higher effort stream their text
  in `reasoning_content` and leave `content` empty, which produced an empty bubble. That text is
  read now.
- The panel is the **full screen** rather than 92% of it, and the transcript has 12dp between turns
  and wider gutters — a turn is a paragraph, not a list row.

## Launch

The home skeleton's shimmer ran from `#0E0E13` to `#1D1D26` on a `#000000`-ish canvas, which is
indistinguishable from a black screen. It now runs `#16161E` to `#2A2A38`, so the first second
reads as loading.
