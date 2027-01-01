# Plan

One foundation (data, scoring, component signatures, manifest) is fixed first. Then parallel work, each part owning its own files:

1. Art: sprites, month scenes, components, launcher icon (`ui/pixel`, icon)
2. Trackers: screen time, unlocks, sleep, steps, outdoors, Health Connect (`track`)
3. Today, day and results screens (`ui/today`)
4. Year and month pages (`ui/year`)
5. Journal and stats (`ui/journal`, `ui/stats`)
6. Settings, onboarding, backup, update card (`ui/settings`, `update`)
7. 23:00 results notification and home screen widget (`notify`, `widget`)

Then: merge, review, run on an emulator, fix, sign, release v1.0.0.
