# Design system

How Belay looks and moves, and where each decision is enforced.

The visual source of truth is the Claude Design handoff at
[`app-logo-and-names/project/Habit Challenge.dc.html`](../app-logo-and-names/project/Habit%20Challenge.dc.html).
This document records what was taken from it verbatim, what had to change, and why.

Everything lives in two packages:

- [`theme/`](../app/src/main/java/com/codigitech/belay/theme) — tokens: colour, type, shape, motion.
- [`ui/components/`](../app/src/main/java/com/codigitech/belay/ui/components) — the controls built from them.

Screens compose components. A screen should not reach for a raw colour, a raw `dp` radius, or a
raw animation duration; if it needs one that doesn't exist, the token set is what changes.

## Colour

[`BelayColors`](../app/src/main/java/com/codigitech/belay/theme/Color.kt) is one value per role —
`ink2` is "supporting text", not "grey 600". The names are the prototype's own, so the two can be
diffed.

Material's `ColorScheme` can't hold this set (there's no "the witness is live" green, no "this day
was missed" dot, no separate label/body/sub tints for the warning card), so the full set lives in
`BelayColors` and `BelayTheme` derives a `ColorScheme` from it for the few Material components the
app still uses — text fields, the time picker, dialogs.

### Dynamic colour is off, deliberately

The previous theme opted into Material You. That replaced the dark green and lime the whole design
is built on with whatever the user's wallpaper happened to be, and invalidated every contrast ratio
below. The palette is the product here, not a default.

### Tokens that moved, and why

Several of the prototype's values fail WCAG 2.2 AA. They were darkened or lightened — hue and
saturation kept — until they pass.
[`BelayContrastTest`](../app/src/test/java/com/codigitech/belay/theme/BelayContrastTest.kt) asserts
all 56 pairs the UI actually renders, so a token nudged back toward the prototype fails there
rather than in a store review.

| Token | Prototype | Now | Was | Criterion |
|---|---|---|---|---|
| `ink3` (light) | `#7A8A7C` | `#5E6B60` | 3.15:1 on a card | 1.4.3 |
| `outline` (light) | `#B6C2B7` | `#738A76` | 1.59:1 — outlined buttons had no visible edge | 1.4.11 |
| `dashed` (light) | `#C0C8BF` | `#78897A` | 1.61:1 | 1.4.11 |
| `dim` (light) | `#8A968B` | `#7B8A7D` | 2.66:1 on an unchecked control's ring | 1.4.11 |
| `dotIdle` / `dotMiss` (light) | `#D6D2C6` / `#B9B2A2` | `#8A8165` / `#8C7F63` | 1.30:1 and 1.82:1 | 1.4.11 |
| `warnInk` / `warnLabel` (light) | `#8A6A3E` / `#9A7B4F` | `#7B5F37` / `#77603E` | 4.16:1 and 3.30:1 | 1.4.3 |
| `outline` / `dashed` (dark) | `#4A5648` / `#3B4238` | `#6A7965` | 2.14:1 and 1.77:1 | 1.4.11 |
| `dotIdle` / `dotMiss` (dark) | `#333930` / `#4A5145` | `#626E5F` / `#7A7259` | 1.39:1 and 2.01:1 | 1.4.11 |
| `knob` (dark) | `#8A968B` | `#EEF2EA` | 2.27:1 — an off switch read as empty | 1.4.11 |

Three tokens changed shape rather than value:

- **The tab pill.** The prototype tints the selected tab pale green on a near-white bar: 1.18:1,
  which is not a visible selection state. It's filled now (`tabActiveBg` / `tabActiveFg`), which
  also reads as the more current pattern. Dark mode fills it with the mint instead of the green,
  because `brand` on the dark bar is 2.36:1.
- **The day ring.** The lime accent is 1.06:1 against the light track, so light mode sweeps the ring
  in brand green and dark mode in the accent (`ringFill`). Same for a checked habit's circle
  (`checkFill` / `checkMark`).
- **The state dots.** These are drawn on backgrounds of opposite lightness — the page, a card, the
  amber "not done yet" panel, the dark green "finished" one. In light mode a done dot is brand
  green, which on the green panel is a literal 1:1 match and simply invisible. Each state has two
  candidate tones and `StateDot` picks by measured contrast via
  [`highestContrast`](../app/src/main/java/com/codigitech/belay/theme/Contrast.kt);
  `StateDotContrastTest` checks every theme × surface × state combination.

## Type

[`BelayTypography`](../app/src/main/java/com/codigitech/belay/theme/Type.kt), transcribed from the
prototype's `font:` shorthands.

The prototype sets **Space Grotesk** for display and **DM Sans** for body. Neither is bundled:
shipping them would mean a font dependency or a runtime download, and the brief rules out
third-party libraries. Both roles use the platform sans and the *metrics* carry the distinction —
display styles are semi-bold with negative tracking, body styles keep the prototype's line heights.
Swapping in the real faces later is a change to `displayFamily` / `bodyFamily` and nothing else.

Every size is `sp`, never `dp`. No text container has a fixed height — heights are `defaultMinSize`
minimums, so a control grows rather than clipping. Paragraph styles sit at ≥1.5× line height.

## Shape and space

[`BelayShapes`](../app/src/main/java/com/codigitech/belay/theme/Shape.kt): `xs` 8 → `xxl` 28, plus
`pill`. The radius signals scale — a chip is 12, a row is 18, a hero panel is 28. Screen margin is
`ScreenPadding` (20dp).

## Motion

[`BelayMotion`](../app/src/main/java/com/codigitech/belay/theme/Motion.kt) holds every duration and
curve. Durations are named for what they're for, not how long they are, so a screen never picks
`300` because it felt about right. The `Emphasized` curve is the prototype's own
`cubic-bezier(.2,.8,.2,1)`.

| Token | ms | Used for |
|---|---|---|
| `Press` | 110 | Press and release |
| `Quick` | 180 | A colour change inside a control |
| `Standard` | 240 | A card changing state, a segmented thumb sliding |
| `Enter` | 340 | Content arriving — a screen, a toast, a list row |
| `Ring` | 700 | The day ring and the challenge progress bar |
| `Pulse` | 520 | The completed-day celebration |
| `Shimmer` | 1100 | One sweep of a loading placeholder |

Nothing calls `tween` directly — call `belayTween` / `belaySpring`, which fold in the reduce-motion
setting. Where a spec lambda isn't composable (`AnimatedContent`, `NavDisplay`), the transitions in
[`Transitions.kt`](../app/src/main/java/com/codigitech/belay/ui/components/Transitions.kt) read the
setting out and bake it into plain durations.

**Reduce motion.** Android's switch is Settings → Accessibility → Remove animations, which zeroes
`ANIMATOR_DURATION_SCALE`. `BelayTheme` reads it (and keeps watching it), and every duration routes
through `BelayMotion.duration`, which returns 0 — the state change still happens, the movement
doesn't. Content is never gated on an animation completing: `AnimatedEntrance` starts already
visible when motion is off. `BelayMotionTest` pins this.

Navigation3's default screen transition is a 700ms crossfade, which reads as the app hesitating.
It's overridden with ~340ms forward and ~240ms back.

## Accessibility

The commitments, and where each is enforced rather than assumed.

| Criterion | What the app does | Enforced by |
|---|---|---|
| 1.4.1 Use of Colour | Check state carries a tick glyph, a strikethrough and a card tint; day states differ by shape (filled / dashed ring) as well as hue | `BelayContrastTest` |
| 1.4.3 Contrast | Every text pair ≥4.5:1 in both themes. Large-text relaxations are deliberately never claimed, so a style can be re-used at any size | `BelayContrastTest` |
| 1.4.4 / 1.4.10 Resize & Reflow | All text in `sp`; heights are minimums; four duration chips flow to a second row rather than squeezing | `FontScaleTest` (at 200%) |
| 1.4.11 Non-text Contrast | Control borders and state indicators ≥3:1, including dots on every surface they land on | `BelayContrastTest`, `StateDotContrastTest` |
| 2.2.1 Timing | Nothing dismisses itself — a nudge banner waits to be acknowledged | — |
| 2.3.3 Animation from Interactions | Reduce-motion honoured throughout; the celebration pulse is suppressed | `BelayMotionTest` |
| 2.4.3 Focus Order | Tab content precedes the tab bar in traversal; cards are single traversal groups | — |
| 2.4.7 Focus Visible | `belayInteraction` draws a 2.5dp focus ring on every interactive component — Compose's `clickable` has none of its own | — |
| 2.5.8 Target Size | 48dp minimum, above the criterion's 24dp | `ComponentAccessibilityTest` |
| 3.3.1 / 3.3.2 Errors | Field errors set `semantics { error(...) }` on the field itself; the sign-up password rule is stated before it can be failed | — |
| 4.1.2 Name, Role, Value | `Role.Checkbox` / `RadioButton` / `Tab` / `Switch` with `selected` and `stateDescription`; icon-only buttons take a **non-null** `contentDescription` so the compiler asks | `ComponentAccessibilityTest`, `TodayAccessibilityTest` |
| 4.1.3 Status Messages | The day ring, cheers, nudges and pairing results are polite live regions; submit errors are assertive | `TodayAccessibilityTest` |

Two habits worth keeping:

- **Decorative things clear their semantics.** An avatar is an initial on a disc; the name is always
  next to it. `BelayAvatar`, `StateDot`, `CheckCircle` and `BelayMark` all call
  `clearAndSetSemantics {}`, and whatever wraps them supplies the name.
- **Copy that only a screen reader hears still lives in a `*Copy` object.** `progressRingDescription`,
  `pairCodeDescription` (which spells a pair code out character by character, because four letters in
  wide tracking read as one garbled word) and the rest sit alongside the visible strings, and are
  unit-tested in `AccessibilityCopyTest`.

## Running the checks

```bash
./gradlew testDevDebugUnitTest lintDevDebug
```

```bash
./gradlew connectedDevDebugAndroidTest
```

The instrumented suite needs a device or emulator; it's where the semantics-tree and font-scale
assertions live, because they need a real composition.
