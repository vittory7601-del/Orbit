# Maschera Robottino Lab dentro Orbit

Base: `feat/orbit-emotional-system` at `bd71058` (EmotionEngine + Robottino Lab
emotional integration published; CI unit tests, lint and debug APK succeeded;
release failed only for the missing signing secret). Betty asked on 25 Dec 2026 for
the Robottino Lab mask itself inside Orbit, not only its emotional engine.

This package adds original Compose Canvas modules outside the clone. It does not
merge, publish a release, or change `main`/the original repository. Orbit's original
eyes remain available and selectable; nothing existing is deleted.

## Included files

- `RobottinoLabFaceModel.kt` — pure model, no Compose/Android/Gemini dependency:
  face choice (Orbit originale / Maschera Robottino Lab), modes
  Semplice/Con viso/Dolce, Dolce skin palette with **Medio default** plus presets and
  custom hex, per-emotion Lab pose, mixed-emotion blending with anti-contradiction,
  intensity interpolation (0 = truly neutral), Ascolta/Parla/Riposo layering,
  simulated speaking envelope (honest limit: not phoneme lip-sync), calibrated blink
  (light ~175 ms, heavy ~475 ms, Level-0 concept, no camera), manga effects beside
  the face (closed catalog, maximum two, held state takes a slot), and normalised
  geometry guaranteeing the mouth stays entirely inside the mask with the nose high
  above it.
- `RobottinoLabFace.kt` — native Compose Canvas rendering: big foreground shell with
  soft uniform shading (frontal reading of the approved uniform back/nape), mask
  inside the shell, Semplice glowing eyes with angled lid cuts and no
  mouth/nose/brows/lashes, Con viso donut eyes with gaze pupil, Dolce face surface
  in the chosen skin palette with fringe, cheeks, eyes reduced by 20%, upper-only
  eyelid clip (face surface covering the eye from above), small lashes (3 Con viso,
  4 Dolce, discreet open/readable closed), eyebrows touching and following the
  eyelids (never raised toward the head), small high triangular nose, mouth always
  inside the mask (neutral line at rest, smile/frown/O/asymmetry by emotion, soft D
  with tongue only for strong positive opening, speaking oval preserving the
  emotional curve), manga effects on the sides only.
- `RobottinoLabSettingsSection.kt` — settings UI: face choice, Lab mode, Dolce
  palette presets/custom hex/reset to Medio default, face preview callback.
- `RobottinoLabFaceTest.kt` — pure-logic unit tests (defaults, palette parsing,
  Dolce -20%, approved mode features, neutral mouth, mouth inside mask, speaking
  preserving curve, mixed anti-contradiction, blink timing, effects max two/sides,
  operational layering, distinct clamped poses).

## Required wiring in existing files

Keep the single shared `EmotionController` and the existing mood loop; do not add a
thread, timer, dependency, permission or audio file. `timeMs` comes from the loop
that already ticks Face.

### 1. `Settings.kt`

Persist the face choice near the emotion settings, using the existing delegates:

```kotlin
var faceChoice by text("faceChoice", OrbitFaceChoice.ROBOTTINO_LAB.id)
var labFaceMode by text("labFaceMode", LabFaceMode.CON_VISO.id)
var labPaletteId by text("labPaletteId", LabSkinPalette.DEFAULT.id)
var labPaletteCustomHex by text("labPaletteCustomHex", "")

fun labFaceSettings() = LabFaceSettings(
    choice = OrbitFaceChoice.fromId(faceChoice),
    mode = LabFaceMode.fromId(labFaceMode),
    paletteId = labPaletteId,
    customPaletteHex = labPaletteCustomHex.ifBlank { null }
).normalized()

fun applyLabFaceSettings(value: LabFaceSettings) {
    val normalized = value.normalized()
    faceChoice = normalized.choice.id
    labFaceMode = normalized.mode.id
    labPaletteId = normalized.paletteId
    labPaletteCustomHex = normalized.customPaletteHex ?: ""
}
```

If `Settings.kt` has no `text` delegate, add one beside `switch`/`number` in the same
style (SharedPreferences string). Default is the Lab mask because Betty asked for it;
Orbit originale stays one tap away and a saved choice is never overwritten.

### 2. `Face.kt`

Where the original eyes are drawn, branch on the saved choice. The snapshot, mixed
emotion and held state come from the already-integrated EmotionLab layer; when only
the core snapshot is available, omit the secondary/weights (defaults are safe).

```kotlin
val faceSettings = settings.labFaceSettings()
if (faceSettings.choice == OrbitFaceChoice.ROBOTTINO_LAB) {
    RobottinoLabFace(
        snapshot = emotions.tick(clock),
        settings = faceSettings,
        modifier = Modifier.fillMaxSize(),
        secondary = mixedSecondary,          // from EmotionLab state, or null
        primaryWeight = mixedPrimaryWeight,  // e.g. 70f
        secondaryWeight = mixedSecondaryWeight, // e.g. 30f
        timeMs = clock,
        effectsEnabled = settings.emotionEnabled
    )
} else {
    // existing Orbit eyes drawing, unchanged
}
```

Rules that must stay true in wiring:

- The Lab mask is big, whole and in the foreground; settings/chat/keyboard never
  cover it (existing Orbit layout already keeps the face primary).
- Legacy Gemini gestures (`nod`, `shake_head`, `look_away`) keep the legacy `MOVES`
  path on the original eyes; on the Lab mask they may briefly tilt the head through
  the existing pose, but must not fight the emotional pose.
- During asleep/privacy the snapshot operational state is `RESTING`, which already
  closes the Lab eyes; do not force an emotion pose over it.
- Blink and speaking use the existing ~33 ms Face cadence; no extra loop.

### 3. `MainActivity.kt`

No new controller: reuse the shared `EmotionController`. Face preview from settings
closes settings and shows the current face for a few seconds, exactly like the
existing emotion preview; it must not start conversation, camera, microphone or a
timer. Changing face choice/mode/palette applies immediately through
`settings.applyLabFaceSettings(...)` and persists.

### 4. `SettingsPages.kt` / `SettingsScreen.kt`

Inside the existing Emotions/Orbit settings page, above or below
`EmotionSettingsSection`, add:

```kotlin
RobottinoLabSettingsSection(
    settings = settings.labFaceSettings(),
    onSettingsChange = { settings.applyLabFaceSettings(it) },
    onPreviewFace = onPreviewFace
)
```

Thread `onPreviewFace` like the existing `onPreviewEmotion`. Keep the main face
screen unchanged: no new permanent buttons.

## Motorola G05 notes

- Canvas drawing is a few dozen shapes per frame at the existing Face cadence; no
  bitmap, shader, dependency or allocation-heavy path. Effect glyphs `? ! Z ♪` use a
  single native paint; all other effects are vector shapes.
- Geometry is normalised to the smaller screen side, so the mask stays whole in
  portrait and landscape.
- Palette/mode/choice are four persisted primitives.

## Verification still required after wiring

Local cloned code was not executed for this package. After wiring on the branch, CI
must run unit tests (including `RobottinoLabFaceTest`), lint and debug APK build;
the release signing secret remains a separate issue. On-device checks still needed
on Motorola G05: mask size/foreground, three modes, Dolce palette default Medio and
custom colour, mouth inside mask while speaking, brows touching lids, blink,
mixed emotions, effects on the sides, switching back to Orbit originale, fluidity
and battery use. Betty's phone verdict decides before anything is called finished.
