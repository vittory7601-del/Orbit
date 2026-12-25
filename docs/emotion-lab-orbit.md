# Robottino Lab → Orbit mapping

Orbit is ring eyes on a display. Lab concepts are adapted, not copied as a face mask.

| Lab | Orbit |
|---|---|
| 31+ emotion names/synonyms | `EmotionLab.synonyms` (33 names) → 11 core `Emotion` values |
| Mixed primary+secondary with weights | `MixedEmotion` normalized weights, blended `EmotionPoseSpec` |
| Intensity/duration/speed/fade/return-to-neutral | `MixedEmotion` fields + `envelope()` fade in/out |
| Anti-contradiction | Opposite pairs: secondary dropped or reduced to 35% |
| Listen/Speak held | `HeldState.LISTEN/SPEAK` from operational mood, ramped pose weight |
| Manga effects | Max 2 glyphs drawn at left/right edges, never over the ring eyes |
| Calibrated blink | `blinkBrowFor`: interval/duration per emotion and intensity |
| Brows | Conceptual only: brow raise/tilt map to ring squint/lift, no drawn brows |
| Mouth/nose/mask/skin palette (Dolce) | Not imported: Orbit has no mouth, nose, mask or skin |

## Wiring
- `GeminiLive.express` accepts optional `secondary`, `primaryWeight`, `secondaryWeight`, `speed`, `fadeMs`, `returnToNeutral` in addition to legacy `expression`, `intensity`, `durationMs`.
- `Face` pose order: operational mood → emotion snapshot/mixed blend → legacy move. Held Listen grows the rings slightly; Speak raises glow.
- Limits: secondary emotion does not create a second controller state or sound; it only blends pose and effects. Manga glyphs depend on device font/emoji support. Blink calibration adjusts squint contribution; the existing blink loop remains authoritative.
