# Zolie visual language

Zolie behaves like the apps people already know (Instagram, X, Facebook, Reddit): the same gestures, the same places for actions, the same step order. It must never look like them. This page is the short list of what makes a screen recognisably Zolie.

## Signature elements

| Element | What it is | Where |
|---|---|---|
| **Purple gradient ring** | `brandAccent → brandPrimary` linear gradient, 2–3 dp stroke, round caps | Avatars with something new (stories, own avatar in the Home header), selected share targets, the pull-to-refresh ring, story progress |
| **Bubbles** | Shapes come from the logo bubble: fully round chips, `ZolieRadius.xl` cards, message bubbles with one tucked corner | Chips, cards, chat, sheets |
| **Soft tinted surfaces** | Content sits on `surfaceDefault` over a tinted page (`surfaceContainerTint` light / `surfaceBackground` dark). No 1 dp grey borders around content cards | Home cards, modules, insights cards, notification rows |
| **Brand gradient fill** | The same purple gradient as a fill, used sparingly for one "hero" per screen | Your own chat bubbles, trending tags, caught-up card, Find friends |
| **Lotus and sparkle accent** | Small petals or dots in `brandAccent` at low alpha that unfold with motion | Pull-to-refresh petals, empty and caught-up states (✨) |
| **Khmer-friendly type rhythm** | Generous line height (+6 sp on titles), never truncate Khmer names to one character, Khmer greeting beside English | Headers, names, captions |
| **Signature spring** | `dampingRatio ≈ 0.75–0.8`, `StiffnessMediumLow` for moves; quick 1.0 → 1.18 → 1.0 pop for confirmations | Tabs indicator, dock hide, pull-to-refresh, reactions, save |

## Colour

- Purple is the voice. Use `brandPrimary` for the one primary action per area, `brandPrimaryContainer` for soft emphasis.
- Accents (`brandAccent`) only inside gradients or tiny details (dots, petals), never as a large flat area.
- Dark mode uses the same tokens; viewer and story backdrops use a purple-tinted near-black (`#0E0A1A`), never pure `#000`.

## Motion

- Everything that moves uses `graphicsLayer` (translation, scale, alpha), not layout changes.
- Enter: fade + slight rise; exit: fade. Confirmations: the pop. Errors: a short horizontal shake.
- Respect "Remove animations": snap or fade only.
- Haptics: tick at thresholds (pull-to-refresh, swipe-to-reply), confirm on success (match, refresh done), long press for reactions.

## Do

- Reuse `ZolieTheme` tokens for every colour, spacing and radius.
- Give each screen one hero moment (a gradient, a ring) and keep the rest calm.
- Keep tap targets at least 48 dp and announce state changes for TalkBack.
- Show something alive in empty states: an icon in a tinted bubble, a sparkle, and an action.

## Don't

- Don't copy another app's layout grid, iconography arrangement or colour (no blue verified ticks on white, no black/white-only chrome, no Instagram-style gradient rainbow ring).
- Don't wrap content in grey-bordered white boxes.
- Don't use pure black letterboxing; blur the image behind it instead.
- Don't mix more than two radii in one component.
- Don't animate with layout (height/padding) when a transform does the job.

## Chrome (2026 redesign)

- **Dock**: one floating 64 dp pill on a translucent surface with a top highlight and a soft brand glow. A gradient blob springs behind the active tab; only the active tab shows its 12 sp label. The + is part of the pill and opens the Expressive create menu (Post, Story, Clip, Event). The dock, the + and the Home brand bar hide together on scroll.
- **App bars**: large title that collapses into a compact bar (`ZolieTopBar` + `rememberZolieBar()`), turning into a soft frosted surface once content scrolls under it. Bar buttons are 44 dp circles on a light tint.
- **Profiles**: full-bleed cover under the status bar, gradient fallback, the bar stays clear over the cover and shows the small avatar and name only after the hero scrolls away. Pulling down stretches the cover and refreshes everything. Tabs have a sliding gradient underline and pin under the bar.
- **Text posts**: avatar column, words aligned with the name, size by length: ≤40 chars 26 sp semi-bold, ≤140 chars 20 sp, longer 16.5 sp with "…more" after 8 lines, emoji-only 46 sp. Khmer gets a taller line height.
- **Settings**: 60–72 dp rows, 16 sp titles, icons on tinted rounded squares coloured by group, 28 dp cards, a search field.

## Icons

One family: **Material Symbols Rounded** (Apache 2.0), imported as vectors one by one in `core/designsystem/icons/ZolieIcons`. Outline for rest, the `…Filled` twin for active states. The chat bubble is Zolie's own and lives beside them. Screens never use `Icons.*` directly. Licence: THIRD_PARTY_NOTICES.md and Settings → Open-source licences.

## Component catalogue

| Need | Use | Notes |
|---|---|---|
| Dialog | `ZolieAlertDialog` | 28 dp shape, icon on a brand circle, bold title |
| Bottom sheet | `ZolieModalBottomSheet` | 28 dp top corners, soft handle, app background |
| Menu | `ZolieDropdownMenu` | 18 dp corners, hairline border |
| Switch | `ZolieSwitch` | brand track, check in the thumb |
| Slider | `ZolieSlider` | brand thumb and track |
| Text field | `ZolieTextField` | M3 outlined field with Zolie tokens |
| Button | `ZolieButton` (Primary / Tonal / Outline / Destructive) | M3 Button; loading uses the Expressive loader |
| Loading | `ZolieLoadingIndicator` | M3 Expressive shape-morphing loader |
| Upload progress | `LinearWavyProgressIndicator` | brand colour |
| Create | `CreateMenu` | M3 Expressive FAB menu |
| App bar | `ZolieTopBar` | optional collapsing large title |
| Settings rows | `SettingsNavRow`, `SettingsToggleRow`, `SettingsCardGroup` | group tint via `SettingsCardGroup(tint)` |

Allowed raw Material components: the story sticker slider (custom white sticker surface), and in chat two progress rings: the determinate upload ring on a sending video and the 24 dp spinner in a loading voice bubble (`ZolieLoadingIndicator` has no progress value and is too large at that size).
