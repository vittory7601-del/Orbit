package com.example.companion2

/**
 * Maps abstract emotional sounds onto Orbit's existing synthesized sound family.
 * No audio files and no new player: [Sounds.play] still owns volume, the master sounds
 * switch and the post-"shh" hush gate.
 */
fun orbitSoundForEmotion(sound: EmotionSound): Sound? = when (sound) {
    EmotionSound.NONE -> null
    EmotionSound.SOFT -> Sound.BLIP
    EmotionSound.BRIGHT -> Sound.CHIRP
    EmotionSound.POP -> Sound.STARTLE
    EmotionSound.CURIOUS -> Sound.BLIP
    EmotionSound.PLAYFUL -> Sound.TWINKLE
}

fun emotionSoundVolume(sound: EmotionSound, intensity: Int): Float {
    val base = when (sound) {
        EmotionSound.NONE -> 0f
        EmotionSound.SOFT -> 0.22f
        EmotionSound.BRIGHT -> 0.34f
        EmotionSound.POP -> 0.30f
        EmotionSound.CURIOUS -> 0.26f
        EmotionSound.PLAYFUL -> 0.30f
    }
    val scale = 0.55f + 0.45f * (intensity.coerceIn(0, 100) / 100f)
    return (base * scale).coerceIn(0f, 0.45f)
}

/** Call only for an accepted emotion decision; rejected/queued emotions stay silent. */
fun Sounds.playEmotion(sound: EmotionSound, intensity: Int, emotionSoundsEnabled: Boolean) {
    if (!emotionSoundsEnabled) return
    val orbitSound = orbitSoundForEmotion(sound) ?: return
    play(orbitSound, emotionSoundVolume(sound, intensity))
}
