# Saff (صف) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Work one phase at a time. (15 Dec 2026: the owner asked to run phases 4 to 8 without stopping, with permission to commit and push.) Steps use checkboxes.

**Goal:** Rebuild Prayer Reminder as Saff: any masjid's timetable, two places, new identity, opt-in official Bhatkal updates.

**Architecture:** One Android app module, rebuilt on branch `saff` in the same repo. All rules (resolving, planning, validating, scanning, file format) are pure Kotlin in `core/` and `scan/`, tested on the JVM. Android code is a thin shell around them. Proven code is ported from `main` with its tests (`git show main:<path>`).

**Tech Stack:** Kotlin, Compose, Glance, AlarmManager, WorkManager, DataStore, kotlinx.serialization, ML Kit (Latin OCR). Versions as in `gradle/libs.versions.toml`. No new libraries.

**Spec:** `docs/superpowers/specs/2026-12-14-saff-redesign-design.md` (called "D" below), with `PrayerReminder-build-spec.md` ("S") for carried-over behaviour (D §8). Mockups: `docs/superpowers/specs/2026-12-14-saff-mockups/`. Logo: `design/saff/kit/`.

## Global Constraints

- App ID and namespace `com.syedmsidsm.prayerreminder`; minSdk 26, targetSdk 35; `versionName 4.0.0`, `versionCode 7`.
- A reminder never fires at a wrong time and never silently fails to fire. No value is ever invented or silently "repaired".
- No internet permission until Phase 7; after that, only HTTPS GETs of public files. `index.json` is checked daily for everyone (app updates); timetable files are fetched only while the switch is on or the person taps "Update now".
- English, Arabic, Urdu, full RTL, Western digits. Every new string goes in all three.
- Times shown in the place's zone, labelled when it differs from the phone's.
- Colours: Indigo `#23306B`, Night `#121833`, Dawn `#F2A65A` (only on dark), Dawn Text `#A65A14`, Mist `#F4F5F9`, Ink `#161B33`, Slate `#5B6280`.
- Each phase ends: `./gradlew testDebugUnitTest assembleDebug` green, a note for the owner on what to try, then **wait**.
- Ask the owner before every commit, push, repo creation or key creation.

## Review Focus

1. **Isha printed after midnight** (high latitudes, `00:15`): it belongs to the next calendar day, passes validation and fires then. (Tasks 1.2, 2.1)
2. **A DST change inside a timetable:** the one-hour jump is not flagged, and reminders stay on the printed wall time. (Tasks 2.1, 3.3)
3. **Overlapping screenshots that disagree** on the same date: flagged for the user, never silently picked. (Task 3.2)
4. **An old official file re-shared on WhatsApp** after a newer revision arrived: the newer one stays. (Task 4.2)
5. **Phone in another time zone** (travel): alarms fire at the place's instant and screens say whose time it is. (Tasks 1.3, 2.1)

## Package layout (`app/src/main/java/com/syedmsidsm/prayerreminder/`)

| Folder | Holds |
|---|---|
| `core/` | `Model.kt`, `Resolver.kt`, `SkyPhase.kt`, `Planner.kt`, `Validator.kt`, `TimetableFile.kt` (pure Kotlin) |
| `scan/` | `TableReader.kt`, `ColumnGuess.kt`, `RowMerge.kt`, `DaysBuilder.kt` (pure), `OcrEngine.kt` |
| `data/` | `Store.kt` (places + timetables as JSON files), `Settings.kt` (DataStore) |
| `remind/` | scheduler, receivers, notifications, voice service, daily worker |
| `sync/` | official download (Phase 7) |
| `ui/`, `widget/` | screens and Glance widgets |

## Core types (Task 1.1 creates them; all later tasks use these names)

```kotlin
enum class Prayer { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }
enum class Source { OFFICIAL, MINE }
enum class Role { MAIN, SECOND, HIDDEN }

@Serializable data class Place(
    val id: String, val name: String, val zone: String, val source: Source, val role: Role,
    val autoUpdate: Boolean = false, val secondAzan: Boolean = false,
    val jamaatRules: Map<String, JamaatRule> = emptyMap())      // keys: prayer names + "JUMUAH"

@Serializable data class Day(
    val date: String,                                            // ISO
    val times: Map<Prayer, String>,                              // "HH:mm"
    val hijri: HijriDate? = null,
    val jamaat: Map<Prayer, String> = emptyMap(),                // printed; beats the rule
    val extras: Map<String, String> = emptyMap())                // sehri, iftar, zawal, ishraq, jumuah

@Serializable data class Timetable(
    val schemaVersion: Int = 2, val kind: String = "prayerreminder.timetable",
    val placeId: String, val placeName: String, val timeZone: String,
    val revision: Int = 1, val edited: Boolean = false,
    val importedAt: Long, val days: List<Day>)
```

`DaySchedule`, `JamaatRule`, `HijriDate`, `ScheduleSource` are ported from `main` (`ScheduleSource.CALCULATED` is dropped; `DaySchedule` gains `hijriApproximate: Boolean`).

---

## Phase 0: Safe base and an empty Saff

**Owner sees:** a new app called Saff with the new icon and opening animation. The old app stays installable from `main`.

- [x] **0.1 Save today's work.** With the owner's OK: commit the 5 bug fixes, `design/`, `docs/`, `test-fixtures/saff/` to `main`; then `git switch -c saff`. Check `git status` is clean. Verify first: `./gradlew testDebugUnitTest assembleDebug` PASS (the fixes include the test that keeps CI red today).
- [ ] **0.2 Release key.** Owner runs `keytool -genkeypair` (alias `saff`, RSA 4096, 10000 days) in a folder outside the repo, chooses the password themselves, backs the file up in two places, then adds `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` with `gh secret set` (alias is fixed, PKCS12 uses one password). Give exact commands.
  - `app/build.gradle.kts`: release signing reads those env vars; when absent the release APK is unsigned (never debug-signed). `.gitignore` gains `*.jks`, `*.keystore`, `keystore.properties`.
  - `.github/workflows/ci.yml`: decode the key when the secret exists; publish **only** the signed release APK on `v*` tags.
- [ ] **0.3 Saff shell.** Remove old `app/src/main` sources and resources not being reused (they live on `main`); delete stale `android-resources/` references. New: `ui/MainActivity.kt`, `ui/theme/{Color,Theme,Type}.kt`, adaptive + themed icon and `ic_stat_saff` converted from the kit SVGs, `app_name` = "Saff" / "صف", `ui/Opening.kt` (baseline draws right to left, Dawn dot rises; skipped when animations are off).
  - No unit tests in this phase; the check is build + emulator + phone.
  - Run `./gradlew testDebugUnitTest assembleDebug assembleRelease` → PASS. With OK: push `saff`, open a draft PR so CI runs → green.

## Phase 1: Model, today's times, Home

**Owner sees:** Home as "the day as a row" for Bhatkal (built-in official timetable), sky colours changing with the prayers.

### 1.1 Model and storage
**Files:** `core/Model.kt`, `data/Store.kt`; test `StoreTest`.
**Produces:** `Store(dir: File)` with `places(): List<Place>`, `savePlace(p)`, `timetables(placeId): List<Timetable>`, `save(t: Timetable)`, `delete(placeId, firstDate)`, plus `StateFlow` `state`. Files: `places.json`, `tables/<placeId>/<firstDate>.json`.
- [x] Tests: two places with the same month both survive a reload; saving a place with `role = MAIN` demotes the old main to `HIDDEN`; at most one `SECOND`; a corrupt JSON file is skipped, others load.
- [x] Implement; built-in Bhatkal asset (`bhatkal-official`, converted from `default_timetable.json` and `bhatkal_1448_06.json`) is seeded once.

### 1.2 Resolver
**Files:** `core/Resolver.kt` (port `DayScheduleResolver`); test `ResolverTest` (port `DomainResolverTest`).
**Produces:** `resolve(date: LocalDate, place: Place, tables: List<Timetable>): DaySchedule`; `DaySchedule.at(prayer): ZonedDateTime?` which puts an Isha earlier than Maghrib on `date + 1`.
- [x] Tests: newest `importedAt` wins for a date; printed jamaat beats the rule; missing date ≤7 days after a table carries forward; ±3 days of last year used; otherwise `NONE` (no calculated times); Hijri from table, else `HijrahDate` with `hijriApproximate = true`; `00:15` Isha lands on the next day.

### 1.3 Next prayer and sky phase
**Files:** `core/SkyPhase.kt`, `core/Resolver.kt` (port `NextPrayerResolver`); test `SkyPhaseTest`.
**Produces:** `nextPrayer(now: Instant, days: List<DaySchedule>, zone: ZoneId): NextPrayer?`; `enum SkyPhase { BEFORE_DAWN, MORNING, AFTERNOON, SUNSET, NIGHT }`, `skyPhase(now: Instant, today: DaySchedule, zone: ZoneId): SkyPhase`, `SkyPhase.gradient: List<Pair<Float, Long>>`, `SkyPhase.lightText: Boolean`.
- [x] Tests: phase at 1 s before and exactly at midnight, Sunrise, Dhuhr, Asr, Maghrib; every gradient stop under text has ≥4.5:1 contrast (darken the Sunset bottom stop `#B65E5A` if it fails); the answer is the same whatever the phone's default zone.

Stops: before dawn `151C45, 2B2F66@62%, 6B4B78`; morning `CFE0F5, E6EEF8@60%, F4F5F9`; afternoon `F6E6CF, F8EEDF@55%, F4F5F9`; sunset `2A2457, 5A3A6E@55%, B65E5A`; night `0B1026, 121833@70%, 1A2147`.

### 1.4 Home
**Files:** `ui/home/{HomeScreen,HomeViewModel,DayRow}.kt`, `ui/Nav.kt`, strings ×3.
- [x] Build D §5.2 from `home-directions.html` (day-row direction): place pill, date + Hijri, next prayer with countdown, day row, list, second-place line, bottom bar, estimated/ending banners. Day row mirrors in RTL.
- [x] Test `HomeStateTest`: the view state for a fixed instant (next prayer, past/future flags, countdown text target).

## Phase 2: Reminders, notifications, voice

**Owner tries:** real reminders for a day or two, including after a restart and on silent.

### 2.1 Planner
**Files:** `core/Planner.kt` (port `ReminderPlanner`, `ScheduledReminderEvent`); test `PlannerTest` (port `ReminderPlannerTest`).
**Produces:** `data class PlacePlan(place: Place, days: List<DaySchedule>)`; `plan(now: Instant, main: PlacePlan, second: PlacePlan?, settings: ReminderSettings, muted: Set<String>, lastTableDate: LocalDate?): List<Event>`; mute key `"<placeId>|<date>|<PRAYER>"`; `code = placeSlot * 100_000_000 + <today's code>`.
- [x] Tests: ported ones; codes unique across both places for a full year of offsets; `Asia/Kolkata` main + `Asia/Dubai` second fire at the right instants; `Europe/London` across 2027-03-28 and 2026-10-25 keeps every reminder; second place is azan only and only when `secondAzan`; within 120 s of a main event it merges into that event (`Event.also`); muting one place leaves the other.

### 2.2 Scheduling and receivers
**Files:** `remind/{Scheduler,AlarmReceiver,SystemReceiver,Refresher,FiredLog,Missed,DailyWorker}.kt` (ports), manifest.
- [x] Keep: cancel-then-schedule, `setAlarmClock` with inexact fallback, `goAsync` until rescheduling finishes, re-check at fire time, missed detection, 12 h worker. Refresh runs under one `Mutex` (two alarms must not interleave). `ReliabilityTest` moves to phase 5 with the reliability screen it tests.

### 2.3 Notifications and voice
**Files:** `remind/{Notifications,VoiceService,VoiceClips}.kt`, voice assets (port).
- [x] D §5.6 from `notifications.html`: place name in every one; Stop voice / Mute today / Stop azan actions; dark at-azan layout; second place = chime only, own channel, no voice or azan audio; clear before-azan ones at azan.
- [x] Voice rules S §11.4 unchanged. Tests: port `VoiceAssetsAndResolutionTest`.

## Phase 3: Scanner, checking, typing

**Owner tries:** photograph or screenshot their sheets and any other masjid's.

### 3.1 OCR fixtures
**Files:** `app/src/androidTest/.../DumpOcrTest.kt`; output `app/src/test/resources/ocr/<name>.json`; hand-written `test-fixtures/saff/{sharjah-dec-2023,dubai-jan,bhatkal-rajab-1448}.expected.json`.
- [x] Run on the `Medium_Phone` emulator (not the owner's phone) so JVM tests use real ML Kit tokens. Write the expected files from the images **before** writing the reader.

### 3.2 Table reader
**Files:** `scan/{TableReader,ColumnGuess,RowMerge,DaysBuilder,OcrEngine}.kt`; test `ScanGoldenTest`.
**Produces:**
```kotlin
enum class ColumnRole { DATE, DAY, HIJRI, FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA, SEHRI, IFTAR, ZAWAL, ISHRAQ,
    JAMAAT_FAJR, JAMAAT_DHUHR, JAMAAT_ASR, JAMAAT_MAGHRIB, JAMAAT_ISHA, JUMUAH, IGNORE }
data class Column(val header: String, val guess: ColumnRole?, val confident: Boolean)
data class ScanTable(val columns: List<Column>, val rows: List<List<String>>, val banner: String)
fun readTable(tokens: List<OcrToken>): ScanTable?            // null = unreadable → offer "Type it in"
fun merge(parts: List<ScanTable>): Pair<ScanTable, List<Flag>>
fun buildDays(table: ScanTable, roles: List<ColumnRole>, firstDate: LocalDate): List<Day>
```
- [x] Header aliases include `fajir, shurooq, zuhr`. Dates: `01/12/2023`, `10 Dec`, `1 Jan`, bare `1`. Times: `7 AM`, `7:01 PM`, `5:40` (AM/PM from the column's role). The date column beats the weekday. Bhatkal format keeps `RJ 1` Hijri markers.
- [x] Golden tests: each of the four fixtures (Shawwal 1447 included) equals its expected file cell for cell; Dubai and Sharjah parts merge with duplicates dropped; a changed duplicate is flagged; an Eastern-Arabic-digit sheet returns null.
- [x] **Do not port** the old parser's calculator "repair", forced consecutive dates or forced Hijri numbering.

### 3.3 Checks
**Files:** `core/Validator.kt` (port `TimetableValidator`); test `ValidatorTest`.
**Produces:** `validate(t: Timetable, bhatkal: Boolean = false): List<Flag>` (`Flag(date, field, value, suggestion, reason)`).
- [x] Tests: order with Isha past midnight; no gaps or duplicate dates; 28–31 days; >3 min off neighbours flagged, but not a zone's DST jump; UK summer times pass; wide ranges (Fajr 00:30–07:30, Sunrise 02:30–10:00, Dhuhr 11:00–14:30, Asr 12:30–19:30, Maghrib 14:30–23:59, Isha 16:00–02:00); tight Bhatkal ranges only when `bhatkal`.

### 3.4 Screens
- [x] `ui/importing/{Picker (several images), ColumnMap, Review, FixSheet, ManualEntry, ShareReceiver}`. Confirm place name, time zone (default phone's), first date incl. year. Saving replans alarms.

## Phase 4: Timetables and sharing

**Owner tries:** add a second place; send a timetable to family.

- [x] **4.1** `ui/timetables/TimetablesScreen.kt` from `timetables-v2.html`: Main/Second/Not shown labels, official card (with "A corrected version is available · Use it" on `OFFER`), second-place azan switch, other timetables with delete, "+ Add a timetable" sheet. (Built without the "corrected version" offer: nothing in the app edits a saved month, so it can never arise.) Ending notice: "<Place> timetable ends in 3 days".
- [x] **4.2** `core/TimetableFile.kt` (replaces `FamilyShare`'s parsing): `encode(t): String`, `decode(text): Result<Timetable>`, `shouldReplace(existing: Timetable?, incoming: Timetable): Replace { YES, NO, OFFER }`. Tests (port `FamilyShareTest`): v1 `.prtt` imports as a "mine" Bhatkal place; official id attaches to the official place; higher revision replaces; lower never; higher over a user-edited one returns `OFFER`; files over 1 MB or with bad values are refused.

## Phase 5: Settings, onboarding, reliability

**Owner tries:** a fresh install from the start, in Urdu.

- [x] **5.1** `data/Settings.kt` (a JSON file in `Store`, so a change replans the alarms) + Settings screens: reminders, voice, sound, language (global); jamaat rules (per place). Tests: port `SettingsRepositoryTest`; jamaat change on one place leaves the other.
- [x] **5.2** Onboarding, including "choose your timetable" (official Bhatkal or your own). The "Get new months automatically?" step is added in Phase 7.
- [x] **5.3** Reliability checklist, OEM steps, 60 s test reminder through the real path (S §12).

## Phase 6: Widgets

**Owner tries:** all three sizes on the home screen for a day, in each language.

- [x] `widget/{SmallWidget,WideWidget,SlimWidget,WidgetState}.kt` in Glance from `widgets-sky.html`: 2×2, 4×2 (second-place line), 4×1; sky colours; Dawn dot on next; countdown `Chronometer`; silent phase alarms at every sky boundary and jamaat; RTL by app language. One widget stack only.
- [x] Test `WidgetStateTest` (port `WidgetTest`): state at each phase boundary, Friday Jumu'ah, estimated, no timetable.

Built with plain `RemoteViews` in one `widget/Widgets.kt`, not Glance: its `Chronometer` gives the live countdown with no timer. The state is Home's `homeState`, covered by `HomeStateTest` and `SkyPhaseTest`, so there is no separate `WidgetStateTest`.

## Phase 7: Official monthly timetable

**Owner tries:** publish a month, watch the phone pick it up.

- [x] **7.1** With OK: public repo `SyedMsidsm/saff-timetables`: `index.json` = `{"places":[{"id":"bhatkal-official","name":"Bhatkal","timeZone":"Asia/Kolkata","tables":[{"file":"bhatkal/2026-12-10.prtt","firstDate":"2026-12-10","lastDate":"2027-01-08","revision":1}]}],"app":{"versionCode":7,"url":"…/releases"}}`. Write the owner a plain publishing guide.
- [x] **7.2** `sync/OfficialSync.kt`: daily WorkManager job (network, battery not low), `HttpURLConnection`, HTTPS only, size cap, same validator, `shouldReplace`, replan, "New Bhatkal timetable ready". Failures silent, retried next day. Manifest gains INTERNET. The daily job always runs; the switch only controls automatic timetable downloads.
- [x] **7.3 Update prompts** (owner's decision, 15 Dec 2026). `index.json` `app` gains `"urgent": true|false`. Nothing here blocks prayer times or reminders; prompts stop as soon as the person has updated.
  - Normal app update: popup once per app open (**Update** / **Later**), plus one silent notification a day after Dhuhr.
  - Urgent app update: notification every 3 hours (none between Isha and Fajr), popup without **Later** (still closes if the download cannot start).
  - New official timetable counts as urgent, only for people who use the Bhatkal official timetable. Switch off or download failed: same urgent prompts, **Update now** fetches it in the app. Switch on and downloaded: one "New Bhatkal timetable ready, already in use" notification, nothing repeats.
  - App **Update** opens the download link; the person taps Install.
- [x] Tests with a fake fetcher: new month saved; invalid, oversize or unknown-place files rejected; switch off = no timetable fetch; urgent and normal prompt times; no prompts for people not using the official timetable; "new version" note only for a higher `versionCode`.
- [x] Onboarding step and Timetables switch.

Built: one `sync/UpdateWorker` job every 3 hours (battery not low, no network condition, so waiting prompts also repeat offline) instead of a daily one. ML Kit's log sender is removed from the manifest so that adding `INTERNET` sends nothing to Google. The publishing script and guide are in the `saff-timetables` repository. Not tried: a real new month arriving (none is published yet).

## Phase 8: Polish and release

- [x] RTL and large-font pass on the emulator; channel names follow the app language; every string exists in all three (`TranslationsTest`); tapping the second place shows its day (S 5.2); a heading read as "1SHA" is now Isha.
- [ ] Arabic/Urdu wording read by a fluent reader.
- [ ] Licences: final voice clips (S §11.3, preview voices are not licensed for release) and the right to ship the azan recordings.
- [x] R8 release build run on the emulator (signed with the debug key): setup, test reminder, photo reading, file import.
- [ ] Release build on the phone; 3 days of real use on two phones; trademark search for "Saff".
- [ ] With OK, after the above: merge to `main` (CI green), tag `v4.0.0` (the tag needs the signing key secrets).

## Owner decisions still open

| Before | Question |
|---|---|
| any | Phone fonts are in use. Download Plus Jakarta Sans and Noto Arabic/Urdu instead? (The calculator is dropped, decided in Phase 1.) |
| Phase 8 | Who records or generates the final voice clips? |
