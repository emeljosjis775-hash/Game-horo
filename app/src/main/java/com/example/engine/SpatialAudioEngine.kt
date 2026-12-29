package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class MusicMood { EXPLORE, TENSION, CHASE, RITUAL }

/**
 * Real-time procedural 3D spatial audio & adaptive horror music engine using AudioTrack PCM.
 * Produces wind, rain, dynamic horror chord drones, proximity heartbeat, stereo-panned
 * monster presence, footsteps, thunder, pickups, flashlight clicks, and restrained jump-scare stings.
 */
class SpatialAudioEngine {
    private val sampleRate = 22050
    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    @Volatile var masterVolume: Float = 0.85f
    @Volatile var musicVolume: Float = 0.65f
    @Volatile var sfxVolume: Float = 0.9f

    @Volatile var rainIntensity: Float = 0.7f
    @Volatile var mood: MusicMood = MusicMood.EXPLORE
    @Volatile var monsterProximity: Float = 0f // 0 far -> 1 adjacent
    @Volatile var monsterPan: Float = 0f // -1 left -> +1 right
    @Volatile var monsterGrowlLevel: Float = 0f

    // One-shot trigger envelopes (decremented on audio thread)
    @Volatile private var stepTrigger = 0f
    @Volatile private var stepLoudness = 0.5f
    @Volatile private var clickTrigger = 0f
    @Volatile private var pickupTrigger = 0f
    @Volatile private var thunderTrigger = 0f
    @Volatile private var scareTrigger = 0f
    @Volatile private var ritualTrigger = 0f
    @Volatile private var swingTrigger = 0f
    @Volatile private var hitTrigger = 0f
    @Volatile private var banishTrigger = 0f

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            running.set(false)
            return
        }

        audioTrack = track
        runCatching { track.play() }

        workerThread = Thread({
            val frames = 1024
            val pcm = ShortArray(frames * 2)
            val rnd = Random(1337)
            var t = 0.0
            var windLp = 0.0
            var rainLp = 0.0
            var beatPhase = 0.0
            var growlPhase = 0.0
            var scarePhase = 0.0
            var clickPhase = 0.0
            var pickupPhase = 0.0
            var hitPhase = 0.0
            val dt = 1.0 / sampleRate

            while (running.get()) {
                val mv = masterVolume
                val musV = musicVolume
                val sxV = sfxVolume
                val prox = monsterProximity.coerceIn(0f, 1f)
                val pan = monsterPan.coerceIn(-1f, 1f)
                val leftPan = sqrt((1f - pan) * 0.5f)
                val rightPan = sqrt((1f + pan) * 0.5f)
                val curMood = mood

                // Heartbeat tempo scales with danger proximity
                val bpm = 58.0 + prox * 92.0
                val beatHz = bpm / 60.0

                // Drone base frequency by mood
                val baseFreq = when (curMood) {
                    MusicMood.EXPLORE -> 55.0 // A1 dark fifth
                    MusicMood.TENSION -> 51.9 // Ab1 uneasy
                    MusicMood.CHASE -> 61.7 // B1 urgent
                    MusicMood.RITUAL -> 49.0 // G1 ritual chant
                }
                val minorRatio = when (curMood) {
                    MusicMood.CHASE -> 1.06 // dissonant minor 2nd tension
                    MusicMood.RITUAL -> 1.498 // fifth
                    else -> 1.189 // minor 3rd
                }

                for (i in 0 until frames) {
                    t += dt
                    val noise = rnd.nextDouble(-1.0, 1.0)
                    // Wind slow swept low-pass
                    val windCut = 0.015 + 0.008 * sin(t * 0.35)
                    windLp += (noise - windLp) * windCut
                    val wind = windLp * 0.35

                    // Rain filtered hiss
                    rainLp += (noise - rainLp) * 0.28
                    val rain = (noise - rainLp * 0.45) * rainIntensity * 0.09

                    // Dynamic atmospheric music drone
                    val droneMod = 0.72 + 0.28 * sin(t * (if (curMood == MusicMood.CHASE) 3.4 else 0.42))
                    val drone = (
                        sin(2.0 * PI * baseFreq * t) * 0.55 +
                        sin(2.0 * PI * baseFreq * minorRatio * t) * 0.32 +
                        sin(2.0 * PI * baseFreq * 2.0 * t) * 0.12
                    ) * droneMod * (if (curMood == MusicMood.CHASE) 0.16 else 0.09) * musV

                    // Heartbeat double-thump when monster is near
                    beatPhase += beatHz * dt
                    if (beatPhase >= 1.0) beatPhase -= 1.0
                    val hb1 = if (beatPhase < 0.11) sin(beatPhase / 0.11 * PI) else 0.0
                    val hb2 = if (beatPhase in 0.16..0.27) sin((beatPhase - 0.16) / 0.11 * PI) * 0.72 else 0.0
                    val heart = (hb1 + hb2) * prox * prox * 0.48 * sxV

                    // 3D Spatialized Monster Growl
                    growlPhase += (72.0 + sin(t * 5.0) * 14.0) * dt
                    val growl = (sin(2.0 * PI * growlPhase) * 0.6 + noise * 0.4) * monsterGrowlLevel * 0.26 * sxV

                    // One-shot Footstep
                    var stepSample = 0.0
                    if (stepTrigger > 0.001f) {
                        stepSample = (noise * 0.65 + sin(t * 140.0 * PI) * 0.35) * stepTrigger * stepLoudness * 0.35 * sxV
                        stepTrigger *= 0.9965f
                    }
                    // One-shot Flashlight click
                    var clickSample = 0.0
                    if (clickTrigger > 0.001f) {
                        clickPhase += 1200.0 * dt
                        clickSample = sin(2.0 * PI * clickPhase) * clickTrigger * 0.25 * sxV
                        clickTrigger *= 0.985f
                    }
                    // One-shot Pickup chime
                    var pickupSample = 0.0
                    if (pickupTrigger > 0.001f) {
                        pickupPhase += 660.0 * dt
                        pickupSample = (sin(2.0 * PI * pickupPhase) + sin(2.0 * PI * pickupPhase * 1.5)) * 0.14 * pickupTrigger * sxV
                        pickupTrigger *= 0.9992f
                    }
                    // One-shot Thunder rumble
                    var thunderSample = 0.0
                    if (thunderTrigger > 0.001f) {
                        thunderSample = windLp * 2.1 * thunderTrigger * 0.75 * sxV
                        thunderTrigger *= 0.99985f
                    }
                    // Restrained jump-scare sting
                    var scareSample = 0.0
                    if (scareTrigger > 0.001f) {
                        scarePhase += 520.0 * dt
                        val screech = sin(2.0 * PI * scarePhase) * 0.5 + sin(2.0 * PI * scarePhase * 1.09) * 0.5
                        scareSample = (screech * 0.6 + noise * 0.25) * scareTrigger * 0.42 * sxV
                        scareTrigger *= 0.99975f
                    }
                    // Ritual gong resonance
                    var ritualSample = 0.0
                    if (ritualTrigger > 0.001f) {
                        ritualSample = (sin(2.0 * PI * 110.0 * t) * 0.5 + sin(2.0 * PI * 165.0 * t) * 0.35 + sin(2.0 * PI * 277.0 * t) * 0.15) * ritualTrigger * 0.45 * musV
                        ritualTrigger *= 0.9999f
                    }
                    // Weapon swing whoosh
                    var swingSample = 0.0
                    if (swingTrigger > 0.001f) {
                        swingSample = (noise * 0.5 + sin(2.0 * PI * (180.0 + swingTrigger * 260.0) * t) * 0.25) * swingTrigger * 0.36 * sxV
                        swingTrigger *= 0.9986f
                    }
                    // Monster hit meaty thud
                    var hitSample = 0.0
                    if (hitTrigger > 0.001f) {
                        hitPhase += (95.0 + hitTrigger * 160.0) * dt
                        hitSample = (sin(2.0 * PI * hitPhase) * 0.72 + noise * 0.35) * hitTrigger * 0.52 * sxV
                        hitTrigger *= 0.9988f
                    }
                    // Monster banished harmonic chord
                    var banishSample = 0.0
                    if (banishTrigger > 0.001f) {
                        banishSample = (sin(2.0 * PI * 220.0 * t) * 0.4 + sin(2.0 * PI * 330.0 * t) * 0.35 + sin(2.0 * PI * 440.0 * t) * 0.25) * banishTrigger * 0.42 * sxV
                        banishTrigger *= 0.99978f
                    }

                    val mono = (wind + rain) * sxV + drone + heart + stepSample + clickSample + pickupSample + thunderSample + scareSample + ritualSample + swingSample + hitSample + banishSample
                    val outL = ((mono + growl * leftPan) * mv).coerceIn(-0.98, 0.98)
                    val outR = ((mono + growl * rightPan) * mv).coerceIn(-0.98, 0.98)
                    pcm[i * 2] = (outL * 32767.0).toInt().toShort()
                    pcm[i * 2 + 1] = (outR * 32767.0).toInt().toShort()
                }
                if (running.get()) {
                    runCatching { track.write(pcm, 0, pcm.size) }
                }
            }
        }, "DesaKelam-SpatialAudio").apply {
            isDaemon = true
            start()
        }
    }

    fun triggerFootstep(loudness: Float) {
        stepLoudness = loudness.coerceIn(0.15f, 1.0f)
        stepTrigger = 1f
    }

    fun triggerFlashlightClick() {
        clickTrigger = 1f
    }

    fun triggerPickup() {
        pickupTrigger = 1f
    }

    fun triggerThunder() {
        thunderTrigger = 1f
    }

    fun triggerJumpScare() {
        scareTrigger = 1f
    }

    fun triggerRitualGong() {
        ritualTrigger = 1f
    }

    fun triggerWeaponSwing() {
        swingTrigger = 1f
    }

    fun triggerMonsterHit() {
        hitTrigger = 1f
    }

    fun triggerMonsterBanish() {
        banishTrigger = 1f
    }

    fun stop() {
        running.set(false)
        workerThread?.interrupt()
        workerThread = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
    }
}
