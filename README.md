# Planer 2027

A planner for the whole of 2027 on your Android phone. It tracks most of the day by itself, asks for the rest with one tap, and
gives every day a score from 0 to 100. Clean dark purple, with a little pixel art.

**[Download the latest APK](https://github.com/ttttima/Planer2027/releases/latest)** (Android 8 or newer)

## What it does

- **Today**: score so far, screen time, time outdoors, steps, sleep, water, workout, mood, tasks, habits, and what you learned.
- **Year and months**: all twelve months, a year in pixels, calendars, goals, summaries.
- **Day results at 23:00** local time, as a notification. Answer "What did you learn today?" right there.
- **Widget** with the day in brief, and buttons for water and workout.
- **Journal** and **Stats** for everything you learned and measured.
- **Updates** arrive inside the app.

## Install

1. Open the APK on the phone and allow your browser to install apps.
2. Android blocks usage access for apps from outside the Play Store at first. If it says "Restricted setting": Settings > Apps >
   Planer 2027 > three dots > **Allow restricted settings**, then try again.
3. Each access is optional. What is not allowed can be typed in by hand.

| Access | For |
|---|---|
| Usage access | Screen time, unlocks, and a guess at your sleep |
| Location, all the time | Time outdoors. Shows a permanent notification while it runs |
| Physical activity | Steps |
| Health Connect | Workouts, sleep, steps and water from a watch or other apps |
| Notifications, exact alarms | Day results on time |

Time outdoors is an estimate from GPS reception and movement. You can correct every number, and what you type always wins.

## Privacy

Your data stays on the phone: no account, no ads, no analytics. The app goes online only to ask GitHub for a new version and to
download it. Backups are plain files that you save yourself, and they are not encrypted.

## Build

JDK 21 and the Android SDK: `./gradlew testDebugUnitTest assembleDebug`. A release is published with
`bash scripts/release.sh v1.2.3 notes.md` and needs the signing key, which is not in this repository.
Rules for contributors and agents: [CLAUDE.md](CLAUDE.md), [docs/PLAN.md](docs/PLAN.md), [docs/DESIGN.md](docs/DESIGN.md).

Font: [Inter](licenses/Inter-OFL.txt), SIL Open Font License.
