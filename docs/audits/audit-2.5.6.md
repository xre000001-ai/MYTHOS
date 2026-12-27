# 2.5.6 — a full pass, and the two things it actually found

No release. This is the read-everything pass the last round asked for: every file in the app module
(60) and every core module (77) was parsed by the compiler with syntax errors promoted, then the
same files were scanned for the bug classes that have bitten this codebase before. Most of it came
back clean, and saying so is worth more than inventing findings — but two real ones came out.

## 1. Plaintext API keys were going into cloud backup

`AiKeyStore` keeps keys in two SharedPreferences files: `mythos_ai_keys_v1` (AES-GCM, wrapped by a
key in AndroidKeyStore) and `mythos_ai_keys_plain_v1`, which exists for exactly one reason — the
KeyStore refused to wrap, so the key is stored **in cleartext** rather than losing it.

The backup rules excluded `mythos_secrets.xml` and the preferences DataStore, and neither of the two
key files. Cloud backup, device transfer and `adb backup` therefore carried a copy of every key that
had fallen back to plaintext — the one copy with no device lock in front of it, and by definition a
copy of the keys that had already failed once.

`backup_rules.xml` and `data_extraction_rules.xml` now exclude both files, in both the
`cloud-backup` and `device-transfer` sections.

## 2. The dock outgrew the room every screen leaves for it

`MythosLayoutSpec.bottomContentPadding` was a hardcoded `132.dp` with a comment admitting the dock
was tunable. It is: an 84dp bar, a 96dp orb and a 30dp lift are all reachable from
Settings → Layout → Navigation Bar, and that combination is `max(30+84, 30-30+96+11) + 20 = 134dp`
before the navigation inset. At exactly the settings the settings screen invites, the last row of
Home, Search, Library, Live TV and Settings sat behind the dock — the same complaint as the bar that
spanned a rotated screen, arrived at from the other direction.

The geometry is now one function:

```kotlin
fun mythosDockClearance(pillHeight: Dp = 64.dp, orbSize: Dp = 64.dp, orbLift: Dp = 17.dp): Dp
```

`MainActivity` measures it from the same prefs the dock is drawn from, passes it to `MythosTheme`,
which stores it on the layout spec; `bottomContentPadding` returns it, floored at 132dp so the
shipped look at the shipped settings does not move by a single pixel.

## Verified clean (and how)

| Check | Result |
|---|---|
| Syntax, all 137 files | 0 |
| Capitalised symbol vs imports (catches a missing import the parse gate cannot) | 0 |
| `fillMaxWidth/fillMaxSize` before `widthIn`/`heightIn` on the same axis | 0 (all fixed in 2.5.5) |
| `Spacer(Modifier.height())` inside a `Row`, `width` inside a `Column` | 0 |
| `remember { }` capturing a parameter without a key (stale UI) | 0 |
| `.collectAsState()` where the lifecycle-aware version belongs | 0 |
| `LaunchedEffect` keyed on a callback/lambda identity | 0 |
| `LaunchedEffect(Unit)` | 3, all one-shot by design |
| Division by a value that can be zero | 6 sites, 5 guarded, 1 (`maxSystemVol`) coerced to 1 at the source |
| Unguarded `!!` | 8, each behind the `matches()`/null check that makes it safe |
| `String.format` without a `Locale` (timecodes on a device set to Bengali/Arabic digits) | 0 |
| Unused composable parameters | 18 flagged, 18 checked by hand, **0 real** — the scanner breaks on string templates with braces, which is most of them |
| `GlobalScope`, `TODO`, `FIXME`, empty `catch` | 0 |

## Not verified

Behaviour on a device: the new clearance only proves itself on a real screen at max dock settings,
and the backup exclusion only proves itself with `adb backup` or a fresh device transfer. Both are
in the "on the phone" list.
