# Planer 2027

Android app (Kotlin, Compose, no Room/Hilt): a 2027 planner that tracks the day by itself and scores it 0-100.
Clean with subtle pixel art, four looks (purple, forest green, monochrome white and black): follow docs/DESIGN.md. All data stays on the phone. English and Polish.

## Build
`JAVA_HOME=~/.local/share/jdk-21 ./gradlew --console=plain -q :app:testDebugUnitTest :app:assembleDebug`
Release: `PATH=~/.local/share/jdk-21/bin:$PATH JAVA_HOME=~/.local/share/jdk-21 bash scripts/release.sh vX.Y.Z notes.md` (`/app-update`; needs `keystore.properties`, never commit it).

## Map
- `data/` models, `Repository` (SQLite, flows), `Scoring`, `SettingsStore`. Get them with `context.planer.repo` / `.settings`.
- `track/` `HomeReminder` asks about chosen apps at home. `Trail` keeps the places of a day and erases them with its results.
- `track/` `Trackers` is the only entry point; usage stats, sleep estimate, steps, `OutdoorService`, Health Connect.
- `notify/` `WakeAlarm`, one alarm after the sleep goal, forgotten once it rang. 23:00 results alarm and notification with inline reply. `widget/` home screen brief.
- `ui/pixel/` theme, sprites, components. `ui/<screen>/` screens. `ui/Nav.kt` destinations.
- `update/` in-app updates from GitHub releases.

## Rules
- Trackers write with `setAuto`/`addAuto`, people write with `setManual`/`addManual`. Manual always wins.
- Never invent data: unknown is "--", not 0.
- Use `Pixel.*` colours, `MaterialTheme.typography`, components from `ui/pixel`. No Material icons or emoji. Look and wording: docs/DESIGN.md.
- Every visible text is `tr("English", "Polski")` (`Words.kt`), counts use `forms`, dates `Words.locale`. Never keep a text in a top-level `val`, store it or compare it. Polish is informal and gender-neutral.
- Touch targets 48dp, content descriptions on icon buttons, text readable at font scale 1.3.
- Collect with `collectAsStateWithLifecycle`. Writes that must survive leaving the screen go through `context.planer.scope`.
- "Today" changes at midnight and the time zone can change: never cache `LocalDate.now()` for long.
- Database changes need a migration in `Db.onUpgrade`; metric keys, sprite names and score keys are stored, never rename them (a sprite may look different from its name).
- Comments say why, in few words.
