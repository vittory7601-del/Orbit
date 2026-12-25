# Modalità 3D Robottino Lab dentro Orbit

Base: `feat/orbit-emotional-system` at `6d9c10d` (Lab mask inside Orbit published;
CI unit tests, lint and debug APK succeeded; release failed only for the missing
signing secret). Betty asked on 25 Dec 2026 to enable a 3D mode and put everything
inside the mask, sharing a reference image of a soft white character with a large
rounded rectangular head, dark frame and luminous screen.

This package is an original pseudo-3D Compose Canvas character inspired only by those
broad proportions. No reference image or asset is copied/embedded. It does not merge,
publish a release, or change `main`/the original repository.

## Included files

- `RobottinoLab3dModel.kt` — pure model:
  - `Lab3dSettings(enabled = true)`: Betty asked to enable 3D, so default ON;
  - render resolution: Orbit originale stays selectable, Lab + 3D ON uses the whole
    3D character, Lab + 3D OFF falls back to the approved 2D Lab mask;
  - normalised whole-character geometry: large foreground head, dark frame,
    luminous screen, soft torso/arms/hands/legs/feet, discreet `>--` chest symbol;
  - geometric guarantee that eyes/brows/lashes/nose/mouth/effects stay inside the
    screen, nose high above the mouth, arms below the screen so they cannot cover it;
  - bounded micro body pose from the existing emotion snapshot: breathing, bob,
    body/head tilt, arm movement, leg spread, chest/screen glow; resting is calmer,
    listening attentive, speaking gently animated.
- `RobottinoLab3dFace.kt` — native Compose Canvas pseudo-3D rendering:
  - gradients, bevels, contact shadow, glass highlight and violet inner rim for
    volume without bitmaps, shaders, dependencies or a new thread/timer;
  - Semplice glowing eyes with angled lid cuts and no mouth/nose/brows/lashes;
  - Con viso donut eyes with gaze pupil, brows touching/following eyelids, small
    lashes, high triangular nose, neutral mouth changing with emotion;
  - Dolce skin surface with palette default Medio, eyes reduced by 20%, upper-only
    eyelid coverage, fringe, cheeks, brows/lashes/nose/mouth;
  - mixed emotions and Ascolta/Parla/Riposo come from the existing
    `labFacePose(snapshot, secondary, weights, timeMs)` path, including calibrated
    blink and simulated speaking envelope preserving the emotional mouth curve;
  - manga effects maximum two, drawn in the screen corners and clipped inside the
    screen/mask, never outside or over the mouth;
  - if `lab3dSettings.enabled == false`, delegates to the existing
    `RobottinoLabFace` 2D mask.
- `RobottinoLab3dSettingsSection.kt` — Italian settings UI: Modalità 3D ON/OFF
  (`3D attiva` / `Maschera 2D`) plus Anteprima. Persistence remains in Settings.kt.
- `RobottinoLab3dTest.kt` — pure-logic tests: default ON and fallbacks, whole
  character visible, arms cannot cover screen, all face elements/effects inside
  screen, approved Lab rules retained, bounded/calm body motion, speaking mouth.

## Required wiring

Keep the single shared `EmotionController`, existing Face cadence and existing
settings preview flow. Do not add a thread, timer, dependency, permission or asset.

### 1. `Settings.kt`

Persist the choice beside the Lab face settings. Default true because Betty asked to
enable 3D; a saved OFF choice must never be overwritten.

```kotlin
var lab3dEnabled by switch("lab3dEnabled", true)

fun lab3dSettings() = Lab3dSettings(enabled = lab3dEnabled).normalized()

fun applyLab3dSettings(value: Lab3dSettings) {
    lab3dEnabled = value.normalized().enabled
}
```

If the existing boolean delegate has another name, use that existing delegate in the
same style; do not add a second persistence mechanism.

### 2. `Face.kt`

At the existing Lab/Orbit-original branch, resolve the render choice and keep the
same snapshot/mixed/held values already computed there:

```kotlin
val faceSettings = settings.labFaceSettings()
when (lab3dRenderChoice(faceSettings, settings.lab3dSettings())) {
    Lab3dRenderChoice.LAB_CHARACTER_3D -> RobottinoLab3dFace(
        snapshot = emotions.tick(clock),
        settings = faceSettings,
        lab3dSettings = settings.lab3dSettings(),
        modifier = Modifier.fillMaxSize(),
        secondary = mixedSecondary,
        primaryWeight = mixedPrimaryWeight,
        secondaryWeight = mixedSecondaryWeight,
        timeMs = clock,
        effectsEnabled = settings.emotionEnabled
    )
    Lab3dRenderChoice.LAB_MASK_2D -> RobottinoLabFace(
        snapshot = emotions.tick(clock),
        settings = faceSettings,
        modifier = Modifier.fillMaxSize(),
        secondary = mixedSecondary,
        primaryWeight = mixedPrimaryWeight,
        secondaryWeight = mixedSecondaryWeight,
        timeMs = clock,
        effectsEnabled = settings.emotionEnabled
    )
    Lab3dRenderChoice.ORBIT_ORIGINAL -> {
        // Existing OrbitOriginalFace drawing, unchanged.
    }
}
```

Rules:

- Character whole, big and in the foreground; settings/chat/keyboard must not cover
  the screen/mask.
- Sleep/privacy/dozing keep the existing `SLEEPY + RESTING` mapping.
- Legacy gestures keep their existing path and must not fight the emotional pose.
- `timeMs` comes from the existing Face loop; no extra animation loop.

### 3. `SettingsPages.kt` / `SettingsScreen.kt`

Inside the existing Emotions/Lab settings page, below `RobottinoLabSettingsSection`:

```kotlin
RobottinoLab3dSettingsSection(
    settings = settings.lab3dSettings(),
    onSettingsChange = { settings.applyLab3dSettings(it) },
    onPreviewFace = onPreviewFace
)
```

Thread `onPreviewFace` exactly as already done for the Lab mask preview. Changing
3D ON/OFF applies immediately and persists. Keep the main face screen free of new
permanent buttons.

### 4. `MainActivity.kt`

No new controller or state owner. Reuse the shared `EmotionController`, existing
preview behaviour (close settings, show face briefly) and existing gesture handling.
Preview must not start conversation, camera, microphone or a timer.

## Motorola G05 notes

- A few dozen Canvas shapes/gradients at the existing Face cadence; no bitmap,
  shader, model file, dependency, permission or allocation-heavy path.
- Geometry maps to the smaller screen side and centres, keeping the whole character
  visible in portrait and landscape.
- Body motion is micro and bounded; resting reduces glow/movement.

## Verification still required after wiring

Local cloned code was not executed for this package. After wiring on the branch, CI
must run unit tests (including `RobottinoLab3dTest`), lint and debug APK build; the
release signing secret remains separate. Betty's Motorola G05 verdict is still needed:
whole character/foreground, screen/mask readability, three modes, Dolce Medio and
eyes -20%, mouth inside screen while speaking, brows touching lids, blink, mixed
emotions, effects inside screen corners, 3D OFF fallback to 2D, Orbit originale,
fluidity and battery use.
