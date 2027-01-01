# Design: clean dark purple, subtle pixel art

Modern first, pixelated second: 70% minimalist product design, 20% dark purple atmosphere, 10% pixel-art detail.
Calm, premium, creative. Not a game, not a gaming dashboard, nothing medieval, gothic or fantasy.

**Colour** Only the tokens in `ui/pixel/Theme.kt`. Dark purple always dominates. Magenta (`Accent`), `Pink`, `Danger`, `Warm` are
small marks, never surfaces. Charts: one violet hue per chart, accent for today or the selected bar. Text contrast at least 4.5:1:
`Text`, `TextSoft`, `Pink`, and `Light` only for large or bold text and icons. `TextMuted` for placeholders only.

**Looks** Four, chosen in Settings: Midnight (purple), Forest (green, with amber as accent and brown bark), and the monochrome White (light) and
Black: greys only, except red for errors; main buttons are filled with `Text`, and scenes are the purple ones in greys (`SceneArt.grey`). Token names are roles:
`Pink` is amber in Forest. A new look needs a `Palette`, a sprite palette, a `Dye` in `SceneArt`, and the `widget_*` drawables.

**Type** Inter (`MaterialTheme.typography`) for every letter and number. Hierarchy from size and weight, not colour or boxes.
Labels are quiet. Never pixelate text, buttons, forms or controls.

**Shape** `Round.Card` 16dp, `Round.Control` 12dp, `Round.Small` 8dp. One thin `Border` line, or none. No bevels, double frames, corner
notches or ornaments. Shadows soft or absent.

**Space** Screen sides 16dp, between cards 12dp, inside cards 16-20dp, sections 24dp. Steps of 4dp. Let things breathe.

**Pixel art** Only pictures: month covers, backgrounds (`atmosphere`), empty states, onboarding, loading, icons, small dithered accents
such as the end of a progress bar. Crisp pixels, controlled dithering, purple night palette. Landscapes, water, sky, weather, plants, modern
city lights, abstract geometry. No castles, towers, swords, shields, potions, scrolls, skulls, crowns, runes.

**Interaction** Press and hover: slightly brighter purple, gentle 120-200ms colour change. Focus: a `Light` outline. Selected: purple fill or a
magenta mark. No movement tricks, no neon.

**Words** Plain and warm, no fantasy: Journal, Stats, Tasks, Results, Done. Everything that was there stays there.

**Size** Phones first. On wide windows content stays centred, at most 720dp wide.
