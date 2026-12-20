# Saff (صف): redesign and rebuild of Prayer Reminder

*Design document, 14 December 2026. Decided with the owner in conversation; builder check done and folded in.*

## 1. Intent: what and why

Prayer Reminder works and the owner likes it, but three things push a rebuild:

1. **Too many bugs.** CI failed on 14 pushes in a row. A review found alarms overwriting each other, notifications that never cleared, garbled notification text, and alarms that could be lost after a reboot (fixed in the current code, but the pattern shows the codebase needs a cleaner, well-tested base).
2. **It only really works for Bhatkal.** The scanner, the time checks and the storage all assume Bhatkal's printed timetable. The owner wants anyone, in any town or country, to load their own masjid's timetable and get correct reminders.
3. **Monthly updates.** The owner wants to publish his hometown's (Bhatkal) timetable every month. Users either use that official timetable or add their own.

With that, the app gets a new name and a completely new look: **Saff** (صف, the row worshippers stand in for jamaat). The old logo, colours and layouts are dropped; nothing visual carries over.

**What success looks like:** a user anywhere can photograph their masjid's timetable and trust the reminders; Bhatkal users get each new month without doing anything; the app looks calm and distinct; and bugs are caught by tests before release, not by users.

## 2. Goals, non-goals, anti-goals

**Goals**
- Any masjid's printed timetable, any country, any time zone, Islamic-month or English-month timetables.
- An official Bhatkal timetable, published monthly by the owner, delivered automatically to users who opt in, and still shareable as a file.
- A main place plus an optional second place.
- The complete Saff identity across app, widgets, notifications, icon and opening animation.
- Everything the current app does well stays: jamaat rules, voice reminders in Urdu/Arabic/English, reliability setup, family file sharing, three languages with RTL.

**Non-goals (still out)**
- Calculating prayer times from location (times always come from a timetable). The existing estimated-times fallback stays.
- Qibla, Quran, duas, prayer tracker, accounts, analytics, ads.
- Play Store listing (distribution stays GitHub releases), unless the owner decides otherwise later.
- An official timetable for places other than Bhatkal (the system should allow adding more later, but only Bhatkal is published at launch).

**Anti-goals (failure even if it "works")**
- Any reminder firing at a wrong time, or silently not firing.
- The app sending anything about the user to the internet. Going online is opt-in and only downloads timetable files.
- A busy, gamified or ornamental look; crescent/dome/lantern clichés.
- Two places producing a flood of duplicate alerts.

## 3. Constraints

- **Signing and updates.** Today's release APKs are signed with a throwaway debug key that CI regenerates on every run (`app/build.gradle.kts` uses `signingConfigs.getByName("debug")`; no keystore is stored). So users already cannot update in place between releases. Decision: **Saff is a one-time fresh install** (no data migration from the old app; old `.prtt` timetable files still import). **Phase 0 creates a permanent release key**, kept by the owner and given to CI as secrets, so every Saff release from then on updates in place. Losing that key would force another reinstall, so the owner keeps a backup.
- **App ID** stays `com.syedmsidsm.prayerreminder` (no reason to change it; it is invisible to users).
- Android, Kotlin, Jetpack Compose, Glance widgets, minSdk 26, same as today.
- Offline by default. Internet permission is added only for the opt-in timetable download; nothing works worse when offline.
- Times always shown in the place's own time zone, clearly labelled when it differs from the phone's.
- English, Arabic, Urdu with full RTL; Western digits.
- Indian Android brands that kill background apps (Xiaomi, Vivo, Oppo, Realme…): the reliability setup stays.

## 4. Approaches considered

**How to rebuild**

| | Approach | Trade-off |
|---|---|---|
| **Chosen** | **Fresh project, built in phases like the first time, porting the proven parts with their tests** (alarm planning with this session's fixes, the Bhatkal scanner as one timetable format, voice clips and playback rules, jamaat rules, family file format) | Clean structure for the new multi-place model and the new design, without throwing away logic that already passes tests. The owner asked to "rebuild the app once again the same way". |
| Rejected | Restyle and extend the current code in place | Least work up front, but the current code assumes one place and one month format everywhere, which is where the bugs came from. |
| Rejected | Fresh project with nothing reused | Throws away a working, tested scanner, alarm logic and voice pack. |

**How users get the official monthly timetable**

| | Approach | Trade-off |
|---|---|---|
| **Chosen** | **Both:** opt-in automatic download, *and* the timetable file can still be shared (WhatsApp etc.) | Effortless for those who opt in; the app stays fully offline for those who don't. |
| Rejected | File sharing only | App stays offline, but the owner must reach every user each month. |
| Rejected | Automatic only | Forces everyone online for the core feature. |

**Two places**

| | Approach | Trade-off |
|---|---|---|
| **Chosen** | **Main place + optional second place.** Main drives all reminders and widgets; the second is shown alongside, with optional azan-only reminders | Covers home + family elsewhere, and travel, without doubling alerts. |
| Rejected | Two equal places with full reminders each | Complete but noisy; widgets get crowded. |

**Home screen:** three directions were mocked (day-as-a-row, card-and-list, focus screen). **Chosen: the day as a row.**

## 5. The product, as the user meets it

### 5.1 Identity (done, approved)
- Logo kit: `design/saff/kit/` (masters, lockups LTR/RTL/stacked, app icons, adaptive and themed icons, 24 dp notification icon, PNG exports). Usage rules: `design/saff/kit/GUIDE.md`. Regenerate files with `build_mark.py` / `build_kit.py`.
- Colours: Saff Indigo `#23306B`, Night `#121833`, Dawn `#F2A65A` (accent, only on dark), Dawn Text `#A65A14`, Mist `#F4F5F9`, Ink `#161B33`, Slate `#5B6280`.
- Opening animation: the صف baseline draws right to left (the way it's written), then the Dawn dot rises into place.

Approved mockups are in `docs/superpowers/specs/2026-12-14-saff-mockups/` (open the HTML files in a browser).

### 5.2 Home (approved: "the day as a row")
- Top: logo mark and a pill with the main place and its status ("Bhatkal · official", green dot when up to date). Tapping the pill opens Timetables.
- Date line: weekday and date, Hijri date from the timetable.
- Next prayer: name, large azan time, jamaat time, countdown pill ("Azan in 1 h 24 m"; after the azan it counts to jamaat).
- **The day row:** the five prayers on one straight indigo line. Past stops faded, future stops hollow, the next prayer lifted with the Dawn dot. Times under each.
- A compact list of the whole day (all five prayers and sunrise, azan and jamaat); passed ones are quieter. *(Owner's change after trying phase 1.)*
- **Second place line** (when set): "Dubai · Asr 3:52 PM, in 2 h 47 m, Dubai time now 1:05 PM". Tap for that place's full day.
- Bottom bar: Today · Timetables · Settings.
- **Background follows the sky** (§5.5), same five phases as the widgets.
- The existing banners stay (estimated times, missed reminders, timetable ending).

### 5.3 Timetables (approved: main + second)
- Each timetable is labelled **Main**, **Second** or **Not shown**; tapping the label changes it. Exactly one Main; at most one Second.
- Official timetable card: month, valid until, status, and the switch **"Get new months automatically"**.
- Second place card: switch **"Azan reminders for <place>"**, off by default.
- Ended or unused timetables listed below under "Other timetables"; they can be deleted.
- **"+ Add a timetable"** opens a sheet with: Photo of the printed timetable · A Saff file someone sent you · Type it in · Use the official Bhatkal timetable.

### 5.4 Widgets (approved)
- Sizes: **Small 2×2** (next prayer, azan, jamaat, countdown, the day row as five dots along the bottom), **Wide 4×2** (next prayer left, full day right, second place underneath), **Slim 4×1** (one line). The old Large 4×4 is dropped.
- Colours follow the sky (§5.5). The Dawn dot always marks the next prayer.
- Main place only, plus the second-place line on Wide.
- **Both dates:** Small and Wide have a top line, "Mon 21 Dec · 10 Rajab 1448"; Slim shows the short Islamic date, "10 Rajab". The Islamic date comes from the timetable, or is computed and marked "≈" (§6.1). It moves to the next day at Maghrib and carries a ☾ while it is ahead of the Western date.
- **Azan and jamaat:** two equal lines, "Azan 3:59" and "Jamaat 4:14" (Wide's day list has Azan and Jamaat column headings; Slim puts both on one row). Whichever comes next gets the highlight, a Dawn pill with Ink text (Dawn text alone is under 4.5:1 on several skies).
- **Countdown:** to the azan, then to the jamaat, then on to the next prayer. A silent alarm at jamaat time refreshes the widget even with that reminder off.
- **Friday:** Jumu'ah replaces Dhuhr, with its own jamaat time.
- **Estimated times:** "est." after the prayer name.

### 5.5 Sky phases (widgets and home)
Colours change at the **timetable's prayer times** (not clock times), so they stay in step with the masjid:

| Phase | From → to | Sky | Text |
|---|---|---|---|
| Before dawn | Isha ends (midnight) → Sunrise | deep indigo, warm glow at the bottom | light |
| Morning & midday | Sunrise → Dhuhr | clear sky blue | dark |
| Afternoon | Dhuhr → Asr | warm golden | dark |
| Sunset | Asr → Maghrib | dusk violet into sunset red | light |
| Night | Maghrib → Fajr | Night indigo | light |

Exact gradient values are in `widgets-sky.html`. Each phase must keep text contrast at least 4.5:1 (check in the build). *(The builder decides where "before dawn" starts: midnight is a reasonable default.)*

### 5.6 Notifications (approved)
- Small icon: the صف silhouette; accent Indigo. Every notification names its place.
- Before azan / before jamaat: "Maghrib in 10 minutes", azan and jamaat times; while voice plays, "Speaking in Urdu" with **Stop voice** and **Mute Maghrib today**.
- At azan: the one alert drawn dark with a Dawn icon; "Isha · it's time for azan", jamaat time; **Stop azan** while the azan plays.
- Second place (when its switch is on): azan only, "Dubai · Maghrib azan, 6:29 PM Dubai time".
- "New Bhatkal timetable ready: … already in use" after an automatic update.
- "<Place> timetable ends in 3 days" for user-added places.

### 5.7 Other screens
Setup (onboarding), checking a scanned timetable, typing a timetable, settings (reminders, voice, jamaat, language, reliability) keep their current behaviour and are redesigned with the same pieces. The owner sees each at its build phase. Onboarding gains two steps: **choose your timetable** (official Bhatkal or add your own) and, if official, **"Get new months automatically?"** (the only place the app asks to go online).

## 6. Any timetable, any place

This is the largest new piece of work.

### 6.1 Data model
- A **Place**: id, display name (e.g. "Dubai · Al Barsha"), time zone, source (`official` / `mine`), role (`main` / `second` / `hidden`), auto-update flag (official only), second-place azan-reminder flag.
- A **Timetable** belongs to a place and covers a date range. It is keyed by **place + date range**, not by Hijri month (today two places in the same month overwrite each other).
- A timetable may be **Hijri-month or Gregorian-month** based. The Hijri date is shown from the timetable when it has one; otherwise from Android's Hijri calendar, marked approximate. *(Builder's call; confirm in review.)*
- Optional extra columns a masjid prints (Sehri, Iftar, Zawal, Ishraq, printed jamaat/iqamah times, Jumu'ah) can be stored; **printed jamaat times, when present, take priority** over the jamaat rule for that place. *(Builder's call; see §10.)*
- The family file format (`.prtt`) gains a schema version with place and time zone; old files still import.

### 6.2 Importing an unknown timetable
- The scanner keeps the Bhatkal reader as a known format, and adds a **general reader**: find a header row and time-looking columns, then show a **"which column is which?"** step where the user confirms or fixes column labels (Fajr, Sunrise, Dhuhr…, Date, Day, ignore). Labels it is confident about are pre-filled.
- AM/PM: use it when printed; otherwise infer from prayer order (as today).
- The user confirms the place name, time zone (default: phone's), and the first date.
- **Checks work anywhere:** order within a day, smooth day-to-day change, no gaps, and sanity ranges that depend on the place's latitude band or are wide enough for high latitudes (e.g. UK summer Fajr around 2:30, Isha after 23:00). Bhatkal-only ranges are not used for other places.
- **Scanner scope (owner's decision):** printed timetables with **Western digits and English/Latin headers, one month per page**. Arabic/Urdu headers, Eastern Arabic digits (٥:١٨), yearly sheets and multi-month pages are **out of scope** for the scanner; the importer recognises when it can't read a sheet and sends the user to "Type it in". (Could be added in a later release.)
- Manual entry stays as the fallback for anything the scanner can't read.
- **Test material (received):** `test-fixtures/saff/`. What each one teaches the scanner:
  - **Sharjah, Dec 2023** (3 screenshots of one month): headers `FAJIR, SHUROOQ, ZUHR` (spelling variants of Fajr/Sunrise/Dhuhr); full dates `01/12/2023` (DD/MM/YYYY); AM/PM printed; times can lack minutes (`7 AM`, `7 PM`); an Islamic-date text column that changes month mid-table; **some Day cells are blank** (every Monday), so the date column, not the weekday, is the source of truth; the screenshots **overlap** (rows 12–14 appear twice).
  - **Dubai, January** (2 screenshots): only a day number 1–31 and the month name, **no year**, no AM/PM, no Hijri column; screenshots overlap (rows 14–17). The user confirms the year.
  - **Bhatkal, Rajab 1448** (Dec 2026 – Jan 2027): the current Bhatkal layout, which differs from the Shawwal 1447 sample (`RJ 1` Hijri marker, `10 Dec` / `1 Jan` dates, banner `DEC 2026-JAN 2027`, photo background). It's the golden test for the Bhatkal format going forward, alongside the old sample.
- **One timetable from several photos (builder's call, from the test material):** users often screenshot a long table in parts. The importer accepts **several images for one timetable**, joins them in order and drops duplicated rows (same date) before the checks.
- The builder writes an `expected.json` for each new fixture (by hand from the images) as golden tests.

### 6.3 Correctness across time zones
- All scheduling uses each place's own time zone; reminders for the second place fire at the right absolute moment.
- Daylight-saving changes in the place's zone must not shift or drop reminders.

## 7. Official monthly timetable

- **Publishing (owner):** scan and check the month in Saff as usual, export the file, and upload it to a GitHub location. No server, no login in the app. An index file lists available months per official place. *(Exact repo layout is the builder's call; a separate public repo such as `saff-timetables` keeps it apart from the code.)*
- **Receiving (user, opted in):** a daily background check (WorkManager, network required, battery-friendly) reads the index, downloads any new month for official places the user has, **validates it with the same checks as an import**, saves it, reschedules alarms, and posts "New timetable ready". Failed or invalid downloads are ignored silently and retried next day.
- **Privacy:** requests carry no user data; downloads are plain HTTPS GETs of public files. Turning the switch off stops all network use.
- **Integrity:** files must pass validation and schema checks; anything else is rejected. *(Whether to also sign files is an open question; see §10.)*
- **Offline path:** the same file can be shared on WhatsApp and opened in Saff, exactly like today's family sharing.
- **Optional, same switch:** a "new version of Saff is available" note linking to the GitHub releases page. *(Builder's call; owner can strike it.)*

## 8. Carried over unchanged (from `PrayerReminder-build-spec.md`)
Jamaat rules (§8), reminder kinds and defaults (§10.1), alarm API and replacements (§10.2–10.3, plus this session's fixes: collision-free alarm codes, clearing all before-azan notifications at azan, boot receiver waiting for rescheduling, correct "days left" text), voice reminders and playback rules (§11), reliability layers, checklist and test reminder (§12), estimated-times fallback (§6.6), the three languages (§14). These apply **per main place**; the second place only adds its optional azan reminders.

## 9. Quality bar (why this rebuild exists)
- Every phase ends with unit tests passing in CI, a built APK, and the owner trying it on a phone before the next phase.
- Tests must cover: alarm code uniqueness; reminders across time zones and DST; two places; Gregorian- and Hijri-month tables; the general scanner on at least three real timetables from different places (Bhatkal plus two others the owner provides); downloaded-file validation; widget sky phase selection at each boundary.
- CI must be green before anything merges. No release while CI is red.

## 10. Calls made, and what's left to the builder

**Settled after the builder check (calls made; owner can overrule):**
- **Official files are not signed** at launch. A file is "official" when it carries the official place id (`bhatkal-official`); downloads come over HTTPS from the owner's repo, and every file must pass validation. A WhatsApp-shared copy of an official file attaches to the official Bhatkal place. Spoofing risk is accepted as low-stakes (worst case: wrong times that still pass validation, which the owner would notice and republish).
- **Republishing and overlaps.** Official files carry a **revision number**. A higher revision for the same place and month replaces the older one, **unless the user edited values in it**: then the user's version stays and the Timetables card offers "A corrected version is available · Use it". A user's own Bhatkal timetable is a separate place ("mine") and never collides with the official one. Within one place, one timetable per date; the newest import wins (as today).
- **Settings scope.** **Jamaat rules are per place** (each masjid has its own). **Reminder timings, voice and sound settings are global** and follow whichever place is Main.
- **Second-place reminders.** Azan only: a normal notification with the chime, **no voice and no azan audio**. "Mute <prayer> today" works per place. If a second-place azan falls within 2 minutes of any Main reminder, the two are **merged into one notification** listing both. Planner tests cover this.

**Calls made during design (owner can overrule):**
- Keep the internal app ID (updates in place start with Saff's first properly signed release).
- Printed jamaat times on a timetable override the jamaat rule.
- Non-Hijri timetables show a computed Hijri date marked approximate.
- Second place: azan-only reminders, off by default.
- Old Large 4×4 widget dropped.
- "New version available" note rides on the same online switch.

**Left to the builder:** code structure, the exact column-detection method, GitHub layout for official files, gradient fine-tuning, sky-phase boundary at night, animation timing, screen details for setup and settings within this design system.

**Open items for the owner:**
- Send photos of two non-Bhatkal timetables before the scanner phase.
- Create and safely back up the release signing key in phase 0 (guided during the build).
- Trademark search for "Saff" before public launch.
