# 2.5.3 — landscape, posters, selection and the model list

## The bar in landscape

`modifier.fillMaxWidth().widthIn(max = 520.dp)` cannot cap anything: `fillMaxWidth` has already
fixed the width to the parent's, and `widthIn` applied after it has nothing left to constrain. That
is why a rotated phone drew a bar across the whole screen. The clamp is applied first now, so the
dock is 520dp wide at most and centred, in every orientation.

## Posters

Models offer pictures as `![alt](url)`, which the parser already drew — but just as often they offer
them as `[Title](https://…jpg)`, and that was rendered as a link. Three places now decide the same
thing through `MarkdownParser.isImageUrl`:

- `![alt](url "title")` — a title after the URL, which most models write — parses.
- `[Title](url.jpg)` on its own line draws the picture.
- A `LinkCard` whose target is a picture draws the picture.

A picture that fails to load shows its URL, tappable, instead of an empty 90dp box.

## Selecting and copying

Nothing in a Compose `Text` is selectable unless it is wrapped in a `SelectionContainer`, so an
answer could be read but never long-pressed, selected or copied in part. The bubble content is
inside one now.

## The composer

Three chips beside the message field left it about 160dp wide on a phone — a two-word question
wrapped. The field takes the full width and the controls sit under it, with Send at the right. An
answer bubble also uses the full transcript width now; a question keeps its narrower width.

## The model list

Every list the app draws now goes through `AiModelCatalog.models`, which returns only models that
can answer a chat turn. The catalogue still keeps every model the provider reported — an image or
embedding model is real and paid for — but nothing offers one as a choice where it cannot be used.
That is what "the tool models cannot chat" was: they were listed, chosen, and silent.
