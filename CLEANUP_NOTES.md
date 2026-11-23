# Cleanup notes (2026-11-23)

Nothing here is committed. Review with `git status` / `git diff`, then commit or revert as you like.
About 345 files changed: roughly 15,400 lines deleted and 1,000 added (most of the added lines are ktlint reformatting of touched files).

## 1. What was removed

### Round 1: dead code
- ~600 unused imports, ~390 unused declarations, ~25 unused private members.
- 65 unused `PlayerPreferences` flows.
- 11 drawables, plus the `androidx.biometric` dependencies.
- `QueuePersistence`, `DownloadUtil`, and the Chromecast stub.

### Round 2: what you asked for

- **Donation prompt and Support page:**
  - Deleted `ui/components/donation/` and `DonationsScreen`.
  - Removed the "Support" row in Settings (phone and TV), the `donations` routes, and the 3 donation preferences.
  - Deleted `LaunchPrompts`, which existed only to keep the update page and the donation prompt from showing on the same launch.
- **Notes:**
  - Deleted `data/notes/` (`NotesRepository`, `NoteMoments`) and `NoteDao`.
  - Removed the notes preferences and notes from backup export/restore.
  - Removed notes from device sync. The `notes` collection is no longer offered or accepted, and capability negotiation keeps older peers working.
  - Old backups that contain notes still restore; that field is skipped.
  - **The Room table `notes` (`NoteEntity`) stays.** Dropping it is a database schema change (version 33 to 34 with a `@DeleteTable` auto-migration). Project rules require explicit approval for that, so I did not do it. Say so and I will add it.
- **First-run onboarding:**
  - Deleted `ui/screens/onboarding/` and `OnboardingCompleter`.
  - The app now opens straight on the default tab once start-up data (profile seed, linked-device catch-up) is ready.
  - Removed the `onboarding_done` preference and its profile-seed entry, the route, and the benchmark "bypass onboarding" extra.
  - "Reset taste" no longer sends you back into onboarding.
  - Topics, Discover channels, notifications and import are all still in Settings.
- **Test-only code:**
  - Deleted 31 functions/classes that only tests used, plus whatever became dead after them (e.g. `SearchSummaryPage`, `TimedLyricLine`, `YouTubeConstants`, the cover-shape and mini-bar parsers, `StreamHostFallback`, `SongFileIdentity`, `MusicPlayerUtils`). Their tests went with them.
  - **Kept on purpose:**
    - `QualityManager.getCurrentStream`: 8 quality-switching tests of live player code read their result through it.
    - `wrapEpochKeyWithEphemeral` and `nextLiveCounter`: linked-device sync crypto test vectors.
    - Deleting those would have dropped real coverage.
- **Unused English strings:**
  - Removed 1,557 entries from `values/strings.xml` (4,910 down to 3,353).
  - The other 34 locale files are untouched: editing them was blocked by project rules. Their orphan entries are harmless here because release lint is off (`checkReleaseBuilds = false`), and Weblate drops them on its next sync.
- **Cast:** the DLNA cast manager polled the TV every second for position/duration that nothing read any more. I removed that poll; casting itself is unchanged.

## 2. How it was verified

- `:app:assembleGithubDebug`, `:app:compileFossDebugKotlin`, `:benchmark:compileBenchmarkReleaseKotlin`, `:app:compileGithubDebugAndroidTestKotlin`: all pass.
- `ktlint` (spotlessCheck) passes on every changed file. To run it, I temporarily pointed `ratchetFrom` at `abe7696`, then put it back. In `build.gradle.kts` it still points to `52c4928…`, which is not in this repo, so `./gradlew ktlintCheck` cannot run until you change it.
- `:app:testGithubDebugUnitTest`: **5,779 tests, 7 failed** (before: 48 failed). The 7 are explained in section 3.
- Fixed tests that were already failing on `main`:
  - Updated tests that still described the removed Music tab, music player, lock-screen player and stemmer.
  - Deleted 28 tests of the removed language tables and regenerated 2 golden files under `app/src/test/resources/neuro/`.
  - Removed stale `store_inventory.tsv` rows.
  - Deleted 6 instrumented tests of the removed `ui/components/music` package.
- **Not done:**
  - Running the app on a phone or TV box. Please smoke-test start-up (first launch especially), playback, downloads, sync, cast, backup/restore.
  - Instrumented tests compile but were not run (no device).
  - Baseline profile not regenerated: removing onboarding touched the cold-start path, so regenerate before the next release (`./gradlew :app:generateGithubReleaseBaselineProfile`, physical device, ~20 min).
  - `graphify` is not installed, so `graphify update .` was not run.

## 3. Recommendation engine restored

Commit `abe7696` had emptied `FlowNeuroEngine.rank()` and `selectRelatedSeeds()`, which left the Home feed unranked and blocked or hidden videos unfiltered. It had also removed the language tables (Snowball stemmers and the stop, frequency, fold and run-break lists).
- Both functions and the language tables (`app/src/main/resources/neuro/`, `org/tartarus/snowball/`) are restored from `abe7696^`, along with their tests (`NeuroStemmerTest`, `NeuroSeenGateTest`).
- Without the tables, function words like "the" or "de" became interests, so they are needed.
- The removed music engine was not restored.

## 4. Round 3 (after your answers)

- **Notes table dropped:** `NoteEntity` removed, database version 33 to 34, with an auto-migration (`Migration33To34`, `@DeleteTable("notes")`). `app/schemas/.../34.json` was generated.
- **English only:** all 34 `values-*` language folders deleted (`values-night` kept). The build derives `localeFilters` and `APP_LANGUAGE_TAGS` from the folders, so only English ships now. The language picker in Settings now offers only System default and English; it could be removed in a follow-up.
- **Final state:** both flavors build, `androidTest` and the benchmark compile, ktlint passes, and **5,821 unit tests pass with 0 failures**.

## 5. Other features you could still remove

| Feature | Size | Note |
| --- | --- | --- |
| In-app updater (`github` flavor) | ~1,300 lines | Checks the upstream `Flow-Tube/Flow` releases, not your fork. Build `foss`, or point it at your repo. |
| Recap (yearly stats) | ~3,800 lines | Optional. |
| AI-content list filter | ~1,500 lines | Downloads a third-party list. |
| Home-screen widgets | ~2,900 lines | Phone only. |
| Translation server settings | ~340 lines | Only for a self-hosted server. |
| Music graph tables | DB schema | Never written. Removing them needs a Room migration. |

Keep: both sync systems, DLNA cast, Play on, TV UI, downloads, local media, backup.

## 6. Round 4

- **foss flavor removed:** the `foss` product flavor, `app/src/foss/`, and every foss step in `.github/workflows/build.yml` (build, signing check, size budget, uploads, release assets) are gone. The `github` flavor stays, so task names such as `assembleGithubDebug` are unchanged. On regular CI runs only the nightly is built now; release APKs are built on `v*` tags.
- **Updater points at `GayanChinthaka/Flow`:** `UpdateRepository` (latest release and the `nightly` tag) and the issue links in release notes. The updater only finds something once that repo has releases with a `flow*.apk` asset signed with the same key as the installed app.
- Still pointing at `Flow-Tube/Flow`: the About page, changelog, "report a crash" links and the file header comments. `AGENTS.md` still mentions foss tasks; I did not edit it.
- Verified: github build, benchmark and `androidTest` compile, 5,821 unit tests passing, ktlint clean.

## 7. Round 5

- About page (GitHub and licence links), changelog "all releases", crash "report a bug" links and `.github/ISSUE_TEMPLATE/config.yml` now point at `GayanChinthaka/Flow`. Still upstream on purpose: the website, Reddit and original-author credit links on the About page, and the copyright headers.
- `AGENTS.md` updated: one `github` flavor, English only, graphify optional when not installed, current versions (material3 1.5.0-rc01, Glance 1.2.0), current debt counts, the real position-polling contract (`PositionTrackingEffect`), current shared ViewModel accessors, and example component names that exist. Removed foss, music player and lyrics references.
- `build.gradle.kts`: Spotless `ratchetFrom` now points at `abe7696` (a commit that exists), so `./gradlew ktlintCheck` works again.
- The committed baseline profile still lists removed classes (e.g. `EnhancedMusicPlayerManager`); regenerate it on a device before a release.
