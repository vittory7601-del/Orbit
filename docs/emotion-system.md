# Orbit emotional system integration

Base: `feat/orbit-emotional-system` at `7a84b62` (EmotionEngine published; CI build, unit
tests, lint and debug APK succeeded; release failed only because its signing secret is
absent). This package adds the integration layer. It does not merge, publish a release, or
change `main`.

## What is included

- `EmotionIntegration.kt`
  - backward-compatible Gemini `express` catalog: all legacy names plus the closed emotion
    catalog;
  - optional `intensity` and `duration_ms`, clamped;
  - legacy gestures (`nod`, `shake_head`, `look_away`) kept on the legacy `MOVES` path;
  - operational mood mapped separately from emotion;
  - personality prompt matched to Friendly/Calm/Cheeky/Curious/Butler modulation;
  - conservative Italian/English local fallback, offline, no transcript retention and no
    second AI call;
  - autonomy planner gated around conversation, timers, privacy/rest, focus, music, hush,
    warmth/battery saving;
  - modest-phone tick policy for Motorola G05-class devices.
- `EmotionSounds.kt`: abstract emotion sounds mapped to Orbit's existing synthesized
  `Sounds` family; master sound switch and hush remain authoritative.
- `EmotionSettingsSection.kt`: system on/off, animation intensity, spontaneous frequency,
  emotional sounds on/off, emotion and operational-state preview.
- `EmotionIntegrationTest.kt`: compatibility, closed catalog, mood separation, personality,
  fallback examples, priority/conflicts, urgent interruption, disabled/resting, settings and
  sound gates, autonomy protection, voice instruction bounds and tick policy.

## Required wiring in existing files

The new files compile as part of the same package once the following small wiring edits are
applied. Keep the existing `express` tool name and `NON_BLOCKING` behaviour.

### 1. `Settings.kt`

Add persisted settings near `expressions`, `soundsOn`, `habits` and `liveliness`:

```kotlin
var emotionSystemOn by switch("emotionSystemOn", true)
var emotionAnimationIntensity by number("emotionAnimationIntensity", 1f) // 0..1.5
var emotionSpontaneousFrequency by number("emotionSpontaneousFrequency", 0.5f) // 0..1
var emotionSoundsOn by switch("emotionSoundsOn", true)

fun emotionSettingsState() = EmotionSettingsState(
    enabled = emotionSystemOn,
    animationIntensity = emotionAnimationIntensity,
    spontaneousFrequency = emotionSpontaneousFrequency,
    soundsEnabled = emotionSoundsOn
).normalized()

fun applyEmotionSettingsState(value: EmotionSettingsState) {
    val normalized = value.normalized()
    emotionSystemOn = normalized.enabled
    emotionAnimationIntensity = normalized.animationIntensity
    emotionSpontaneousFrequency = normalized.spontaneousFrequency
    emotionSoundsOn = normalized.soundsEnabled
}
```

`EXPRESSIONS` stays unchanged for compatibility. Gemini's tool enum should use
`EMOTION_EXPRESS_NAMES`.

### 2. `GeminiLive.kt`

Add one controller owned by the conversation object (or inject the MainActivity-owned one):

```kotlin
val emotions = EmotionController()
```

Before setup / when settings or personality change:

```kotlin
emotions.updateSettings(
    settings.emotionSettingsState(),
    settings.personality,
    System.currentTimeMillis()
)
```

In `setupMessage()`, only declare the tool when both switches allow it:

```kotlin
if (settings.expressions && settings.emotionSystemOn) functions.put(expressTool())
```

Extend `expressTool()` without renaming it or removing the required field:

```kotlin
.put(
    "expression", JSONObject()
        .put("type", "string")
        .put("enum", JSONArray(EMOTION_EXPRESS_NAMES))
)
.put(
    "intensity", JSONObject()
        .put("type", "integer")
        .put("minimum", 0)
        .put("maximum", 100)
        .put("description", "Optional strength, 0 to 100.")
)
.put(
    "duration_ms", JSONObject()
        .put("type", "integer")
        .put("minimum", 350)
        .put("maximum", 10000)
        .put("description", "Optional duration in milliseconds.")
)
```

Required stays only `expression`, so old calls remain valid.

In the tool handler, replace the direct legacy-only branch with validated routing. Gestures
still use `showExpression`; emotions go to the engine. The caller that owns `Sounds` should
play `soundToPlay` only for an accepted decision; if `GeminiLive` does not own `Sounds`,
expose a callback such as `onEmotionSound: ((EmotionSound, Int) -> Unit)?`.

```kotlin
"express" -> {
    val intensity = if (args.has("intensity")) args.optInt("intensity") else null
    val duration = if (args.has("duration_ms")) args.optLong("duration_ms") else null
    when (val result = emotions.requestFromGemini(
        args.optString("expression"), intensity, duration, System.currentTimeMillis()
    )) {
        is EmotionIntegrationResult.LegacyGesture ->
            showExpression(result.name, result.durationMs?.toInt() ?: MOVE_MS[result.name] ?: EXPRESSION_MS)
        is EmotionIntegrationResult.EmotionApplied -> {
            val decision = result.decision
            if (decision is EmotionDecision.Accepted) {
                onEmotionSound?.invoke(result.soundToPlay, decision.active.intensity)
            }
        }
        else -> Unit // closed catalog / disabled: silent, never invent an emotion
    }
}
```

Append voice guidance to `instructions()` only when expressions and the emotional system
are on:

```kotlin
append("\n\n").append(emotionVoiceInstruction())
append(
    " Use intensity and duration_ms only when they genuinely help; " +
        "empathetic for difficult news, enthusiastic for good news, curious for discoveries, " +
        "thoughtful when explaining something not understood."
)
```

This is prompt guidance inside the same Live session: no second AI call, no voice change.

For local fallback, in the existing `inputTranscription` handling, after appending the
user words to the transcript, call:

```kotlin
emotions.requestLocalFallback(words, System.currentTimeMillis())
```

The controller ignores it if Gemini expressed in the previous four seconds. Do not log or
store the words for this feature beyond the existing transcript/diary behaviour.

### 3. `Face.kt`

Own or receive the same `EmotionController`. In the existing mood loop, after `mood` is
computed:

```kotlin
emotions.updateSettings(settings.emotionSettingsState(), settings.personality, clock)
emotions.setOperationalMood(mood, clock)
```

Calling `updateSettings` every 33 ms is unnecessary on a modest phone; call it when the
settings values change or at most once per second. The controller itself is tiny and
synchronized only around in-memory state.

Compose poses in this order:

1. existing mood base pose;
2. emotional snapshot, when the system is on and Orbit is not asleep;
3. legacy Gemini/idle `MOVES` expression, so gestures and established habits still read
   clearly and are not overwritten;
4. existing smile-back, music, drowsy, night and warmth adjustments.

Concretely, after creating `pose` and before/around the legacy move invocation:

```kotlin
val emotionSnapshot = if (settings.emotionSystemOn && mood != Mood.ASLEEP) {
    emotions.tick(clock)
} else null
if (emotionSnapshot != null && shown == null) {
    applyEmotionSnapshot(pose, emotionSnapshot, clock)
}
if (shown != null) MOVES[shown.first]?.invoke(shown.second, pose)
```

If a legacy move is showing, it wins for that short interval; the emotion remains in the
engine and reappears through its normal envelope instead of fighting the gesture. During
dozing, only the existing yawn path should show; operational `RESTING` already dims/closes
the emotional pose. During asleep/privacy, do not apply an emotion pose.

Use `shouldTickEmotion(lastEmotionTick, clock, mood)` if the mood loop is ever made faster;
at the current 33 ms cadence the important G05 saving is not adding another loop/thread.
Blink, glance and existing idle moves remain unchanged.

Autonomy: in the existing once-per-second idle-move effect, before choosing an `IDLE_MOVE`,
build `AutonomyContext` from current state and call `planAutonomousEmotion`. Only on
`ShowEmotion`, call `emotions.requestLocal(request, clock)` and update
`lastAutonomousEmotionAt`. Existing gates for habits, focusing, music, hush and Gemini
activity must remain. Timer gate: `settings.soonestReminder(clock) != null`. Warmth gate:
the existing warm state passed to Face. Battery-saver state should be read by MainActivity
and passed in if available; do not add a permanent receiver for this feature.

### 4. `MainActivity.kt`

Create one controller and pass/share it with GeminiLive and Face, rather than creating
separate engines that could disagree:

```kotlin
private val emotions = EmotionController()
```

Wire `onEmotionSound` to:

```kotlin
sounds.playEmotion(sound, intensity, settings.emotionSoundsOn)
```

Preview from settings: close settings, wait briefly for the eyes as `onTryMove` already
does, then call `emotions.preview(emotion, System.currentTimeMillis())`. Operational-state
preview should set the operational mood temporarily for a few seconds and then restore the
real mood from `gemini.mood()` / sleep state; it must not start a conversation, camera,
microphone or timer.

Conversation interruption: when the user interrupts or the conversation stops, do not clear
the emotion abruptly. Set operational mood back to idle/listening through the normal mood
loop and let duration/transition return it to neutral. Explicit sleep/privacy sets
`RESTING` and blocks non-urgent emotions.

### 5. `SettingsPages.kt`

Inside the Orbit page, add a `MoreOptions("Sistema emozionale")` group containing:

```kotlin
EmotionSettingsSection(
    settings = settings.emotionSettingsState(),
    onSettingsChange = { settings.applyEmotionSettingsState(it) },
    onPreviewEmotion = onPreviewEmotion,
    onPreviewOperationalState = onPreviewOperationalState
)
```

Thread the two preview callbacks through `SettingsScreen`/`OrbitPage` in the same style as
`onTryMove`. Keep the main face screen unchanged: no new permanent buttons.

## Motorola G05 notes

- No new dependency, permission, thread, database, model or audio file.
- Engine/controller state is a few objects; settings are four persisted primitives.
- No per-frame allocation is required beyond the existing `Pose`; snapshot creation is
  already part of the engine and should stay at the existing mood-loop cadence or slower.
- Autonomy is checked in the existing one-second idle loop, not a new timer.
- Emotional sounds reuse short synthesized clips and respect volume/hush.
- Camera, wake word, music and neck behaviour are untouched.

## Verification still required after wiring

Local cloned code was not executed for this package. After the wiring edits are applied on
the branch, CI must run unit tests, lint and debug APK build. Release signing remains a
separate secret/configuration issue and must not be treated as an emotional-system failure.
On-device checks still needed on Motorola G05: conversation interruption, Gemini express
with and without optional fields, fallback examples, preview, autonomy gates, timer due,
privacy/sleep, warmth/battery saver, fluidity and battery use.
