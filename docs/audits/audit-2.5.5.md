# 2.5.5 — the scroll, the closing sheet, the delay, and a whole-APK pass

## The chat no longer drags you down

Following the stream used to be decided by index arithmetic — "is the reader within a message or
two of the newest?" — and one long answer is a *single* item, so being halfway up it still counted
as being at the bottom. Every token then pulled the transcript back down, and there was no way to
read the beginning of an answer while it was still being written.

It is a flag now, and the reader owns it:

- Touching the transcript (`collectIsDraggedAsState`) turns following **off**.
- Scrolling back to the bottom (`firstVisibleItemIndex == 0 && offset == 0`) turns it **on**.
- Sending a question turns it **on** — that one is not negotiable.
- While it is off, a small **"New text below"** pill sits above the composer; tapping it jumps to
  the newest message. "Jump to newest" once the answer has finished.

## The sheet stopped swallowing the scroll

`ModalBottomSheet` consumes a vertical drag the moment its content cannot. Reading further up a
transcript therefore pulled the sheet down with the thumb, and a chat short enough to have nothing
to scroll was dismissed outright by the gesture meant to scroll it — the list had nothing to
consume, so the sheet took the whole drag.

`confirmValueChange = { it != SheetValue.Hidden }` on the panel's sheet state. It leaves by its
close button, a tap on the scrim, or back — never by a scroll. The same fall-through was found and
fixed in the model picker (40 rows, so it scrolls) and the addon manage sheet (scrollable content).

## No added delay

Web research stands between the question and the first token, so it now has a hard budget:
`withTimeoutOrNull(5_500)` around the whole job, and 3s connect / 4s read / 5s call per request.
A host that hangs costs a fraction of a second instead of the turn. When the budget runs out the
answer is exactly what it would have been without research.

## Whole-APK pass

- **Syntax gate**: all 60 files in `app/src/main` and all 77 in `core/*/src/main` were parsed by the
  compiler with syntax errors promoted — zero findings. That catches unbalanced braces and broken
  expressions in files that are not otherwise touched by the build path.
- **Modifier order** (the bug that made the bar span a rotated screen): every `fillMaxWidth()` /
  `fillMaxSize()` followed by `widthIn`/`heightIn` on the *same axis* was found and corrected —
  the model picker's 560dp cap, the prompt sheet's 560dp, the panel's 780dp and the details page's
  760dp were all inert on a tablet for the same reason.
- **`LaunchedEffect(Unit)`**: three, all one-shot by design (entrance animation, pop-back, initial
  IO read).
- **`!!` outside tests**: eight, each immediately preceded by the `matches()`/null check that makes
  it safe; two are in a JavaScript source string.
- **Empty `catch`**: two, both inside the plugin runtime's own error path.
- **`GlobalScope`, `TODO`, `FIXME`**: none.
- **Content behind the dock**: every nav destination that draws the dock (Home, Search, Library,
  Live TV, Settings) reserves `bottomContentPadding`; the screens without it are full-screen
  destinations that never draw the dock.
