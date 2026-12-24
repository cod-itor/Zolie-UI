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
