# Round-12 audit — hero billboard source mixing, 2.6.1

Reported: *"If I pick two catalogs for the hero, it doesn't mix them. And on Automatic it doesn't take
from all the catalogs either."* Both were real, and both came from the same line of code.

## The bug

`HomeViewModel.selectHeroes` built the billboard like this:

1. take the rails of the chosen catalogs (or every rail on Automatic),
2. flatten them into one pool,
3. **drop every title without widescreen artwork** whenever at least one title in the pool had it,
4. sort the whole pool by an artwork score,
5. cut at the configured limit.

Two consequences:

| Symptom | Cause |
|---|---|
| Two chosen catalogs, only one appears | Step 3 was global. If catalog B carried portrait artwork only, one widescreen title in catalog A removed **all** of B from the pool. Step 4 then ordered what was left by score, so the catalog with the richer artwork took every slot. |
| Automatic "doesn't read all catalogs" | Step 4 sorted the entire pool, not each catalog. Ties keep their input order and the input order is the rail order, so the first rail's backlog filled the limit and later catalogs were cut off by `take()`. |

## The fix

The selection moved into `core/model/HeroSelection.kt` as a pure function and now hands the
billboard out **per catalog**:

- each catalog that feeds the hero is its own bucket, deduplicated, widescreen backdrops first and
  otherwise in the addon's own order (so "Trending #1" stays first);
- the limit is divided fairly between the buckets and slots are handed out one catalog at a time —
  two chosen catalogs alternate `A, B, A, B`; Automatic with three catalogs on Home gives each of
  them a share instead of the first one taking everything;
- a bucket with fewer titles than its share leaves the spare slots to the others (second pass,
  still round-robin);
- portrait-only catalogs are no longer dropped when chosen — they simply contribute after the
  widescreen titles;
- the same title appearing in two catalogs is still shown once, and the duplicate does not eat a slot;
- a choice that cannot be satisfied (addon turned off, first refresh has not reached that rail) still
  falls back to the whole pool rather than blanking the billboard.

`HomeScreen`'s "Widescreen Backdrops Only" switch, the item limit, the advance timer and the
settings copy are unchanged apart from the Automatic subtitle, which no longer describes the old
score-everything behaviour.

## Tests

`core/sources/src/test/.../HeroSelectionTest.kt` — 10 cases: Automatic samples every catalog, two
chosen catalogs alternate, a chosen catalog without widescreen art still contributes, catalogs
outside the choice are ignored, unsatisfiable choice falls back, cross-catalog duplicate shown once,
backdrops lead inside a catalog, short catalog releases its spare slots, limit clamped to 12, empty
pool stays empty.

## Verification

CI on `2.6.1`: unit tests across all modules, Android Lint, `assembleDebug`, web preview build.
The release workflow then builds and publishes the tag.
