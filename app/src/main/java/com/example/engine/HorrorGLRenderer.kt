package com.example.engine

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.GraphicsQuality
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-atmosphere OpenGL ES 2.0/3.0 3D renderer for Desa Kelam featuring:
 * - Dynamic flashlight spotlight with low-battery flicker
 * - Up to 6 closest flickering point lights (lanterns, hospital fluorescents, ritual altar, generator)
 * - Lightning storm sky/ambient flash surge
 * - Exponential-squared height-tinted volumetric fog shifting per zone
 * - Animated rain streaks & floating ritual embers
 * - Articulated 3D monsters (Stalker, Brute, Wraith) and multiplayer teammate avatars
 * - Graphics quality scaling (Low / Medium / High / Ultra)
 */
class HorrorGLRenderer(
    private val sim: GameSimulation,
    @Volatile var quality: GraphicsQuality = GraphicsQuality.HIGH,
    private val onSnapshot: (GameHudSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private var program = 0
    private var lineProgram = 0
    private var textures: Map<TextureId, Int> = emptyMap()

    // Shader uniform & attribute handles
    private var uMvp = 0
    private var uModel = 0
    private var uTex = 0
    private var uTint = 0
    private var uEmissive = 0
    private var uCamPos = 0
    private var uFlashDir = 0
    private var uFlashPower = 0
    private var uFogColor = 0
    private var uFogDensity = 0
    private var uAmbient = 0
    private var uLightPos = 0
    private var uLightCol = 0
    private var uLightCount = 0
    private var aPos = 0
    private var aNorm = 0
    private var aUv = 0

    // Rain/particle shader handles
    private var ulMvp = 0
    private var ulColor = 0
    private var alPos = 0

    private lateinit var cubeBuffer: FloatBuffer
    private lateinit var rainBuffer: FloatBuffer
    private val rainData = FloatArray(600 * 6) // up to 600 rain streaks (2 vertices * 3 floats)
    private val rainOffsets = FloatArray(600 * 3)

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val lightPosArr = FloatArray(6 * 4) // xyz + radius
    private val lightColArr = FloatArray(6 * 4) // rgb + intensity

    private var lastTimeNs = System.nanoTime()
    private var hudEmitAccum = 0f
    private var viewportW = 1280
    private var viewportH = 720
    private val rnd = Random(404)

    init {
        initCubeGeometry()
        initRainSeeds()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        program = buildProgram(WORLD_VERTEX_SHADER, WORLD_FRAGMENT_SHADER)
        uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        uModel = GLES20.glGetUniformLocation(program, "uModel")
        uTex = GLES20.glGetUniformLocation(program, "uTex")
        uTint = GLES20.glGetUniformLocation(program, "uTint")
        uEmissive = GLES20.glGetUniformLocation(program, "uEmissive")
        uCamPos = GLES20.glGetUniformLocation(program, "uCamPos")
        uFlashDir = GLES20.glGetUniformLocation(program, "uFlashDir")
        uFlashPower = GLES20.glGetUniformLocation(program, "uFlashPower")
        uFogColor = GLES20.glGetUniformLocation(program, "uFogColor")
        uFogDensity = GLES20.glGetUniformLocation(program, "uFogDensity")
        uAmbient = GLES20.glGetUniformLocation(program, "uAmbient")
        uLightPos = GLES20.glGetUniformLocation(program, "uLightPos")
        uLightCol = GLES20.glGetUniformLocation(program, "uLightCol")
        uLightCount = GLES20.glGetUniformLocation(program, "uLightCount")
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        aNorm = GLES20.glGetAttribLocation(program, "aNorm")
        aUv = GLES20.glGetAttribLocation(program, "aUv")

        lineProgram = buildProgram(LINE_VERTEX_SHADER, LINE_FRAGMENT_SHADER)
        ulMvp = GLES20.glGetUniformLocation(lineProgram, "uMvp")
        ulColor = GLES20.glGetUniformLocation(lineProgram, "uColor")
        alPos = GLES20.glGetAttribLocation(lineProgram, "aPos")

        val useMipmaps = quality != GraphicsQuality.LOW
        textures = ProceduralTextures.loadAll(useMipmaps)
        lastTimeNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastTimeNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastTimeNs = nowNs

        sim.step(dt)

        hudEmitAccum += dt
        if (hudEmitAccum >= 0.055f) { // ~18 Hz HUD update keeps Compose butter-smooth
            hudEmitAccum = 0f
            onSnapshot(sim.snapshot())
        }

        val zone = sim.currentZone
        val lightning = sim.lightningIntensity
        val fogR = (zone.fogColor[0] + lightning * 0.28f).coerceAtMost(0.65f)
        val fogG = (zone.fogColor[1] + lightning * 0.30f).coerceAtMost(0.68f)
        val fogB = (zone.fogColor[2] + lightning * 0.38f).coerceAtMost(0.75f)
        val fogDensity = zone.fogDensity * when (quality) {
            GraphicsQuality.LOW -> 1.18f
            GraphicsQuality.MEDIUM -> 1.06f
            GraphicsQuality.HIGH -> 0.96f
            GraphicsQuality.ULTRA -> 0.88f
        }

        GLES20.glClearColor(fogR, fogG, fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        val farPlane = when (quality) {
            GraphicsQuality.LOW -> 70f
            GraphicsQuality.MEDIUM -> 90f
            GraphicsQuality.HIGH -> 115f
            GraphicsQuality.ULTRA -> 135f
        }
        Matrix.perspectiveM(projMatrix, 0, sim.currentFov, aspect, 0.15f, farPlane)

        // Camera eye height & restrained shake
        val eyeHeight = when {
            sim.downed -> 0.55f
            sim.crouching -> 1.08f
            else -> 1.66f
        }
        val shakeX = if (sim.screenShake > 0f) (rnd.nextFloat() - 0.5f) * 0.14f * sim.screenShake else 0f
        val shakeY = if (sim.screenShake > 0f) (rnd.nextFloat() - 0.5f) * 0.14f * sim.screenShake else 0f
        val camX = sim.playerX + shakeX
        val camY = sim.playerY + eyeHeight + sim.headBobOffset + shakeY
        val camZ = sim.playerZ

        val yawRad = sim.playerYaw * PI.toFloat() / 180f
        val pitchRad = sim.playerPitch * PI.toFloat() / 180f
        val lookX = sin(yawRad) * cos(pitchRad)
        val lookY = sin(pitchRad)
        val lookZ = cos(yawRad) * cos(pitchRad)

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            camX + lookX, camY + lookY, camZ + lookZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Bind world shader
        GLES20.glUseProgram(program)
        GLES20.glUniform3f(uCamPos, camX, camY, camZ)
        GLES20.glUniform3f(uFlashDir, lookX, lookY, lookZ)
        val lowBatFlicker = if (sim.battery < 18f && sin(sim.worldTime * 37f) > 0.65f) 0.25f else 1f
        val flashPow = if (sim.flashlightOn && !sim.hidden && !sim.downed) (0.75f + (sim.battery / 100f) * 0.65f) * lowBatFlicker else 0f
        GLES20.glUniform1f(uFlashPower, flashPow)
        GLES20.glUniform3f(uFogColor, fogR, fogG, fogB)
        GLES20.glUniform1f(uFogDensity, fogDensity)
        val baseAmbient = if (zone == MapZone.TEROWONGAN) 0.11f else 0.18f
        GLES20.glUniform1f(uAmbient, baseAmbient + lightning * 0.55f)

        // Pick closest active point lights based on graphics quality
        val maxLights = when (quality) {
            GraphicsQuality.LOW -> 2
            GraphicsQuality.MEDIUM -> 4
            GraphicsQuality.HIGH, GraphicsQuality.ULTRA -> 6
        }
        val activeLights = WorldMap.lights
            .filter { !it.requiresGenerator || sim.generatorOn }
            .sortedBy {
                val dx = it.x - camX
                val dz = it.z - camZ
                dx * dx + dz * dz
            }
            .take(maxLights)

        activeLights.forEachIndexed { idx, pl ->
            val flick = if (pl.flicker) (0.78f + 0.22f * sin(sim.worldTime * 9.3f + idx * 3.1f)) else 1f
            lightPosArr[idx * 4] = pl.x
            lightPosArr[idx * 4 + 1] = pl.y
            lightPosArr[idx * 4 + 2] = pl.z
            lightPosArr[idx * 4 + 3] = pl.radius
            lightColArr[idx * 4] = pl.r
            lightColArr[idx * 4 + 1] = pl.g
            lightColArr[idx * 4 + 2] = pl.b
            lightColArr[idx * 4 + 3] = pl.intensity * flick
        }
        GLES20.glUniform1i(uLightCount, activeLights.size)
        GLES20.glUniform4fv(uLightPos, 6, lightPosArr, 0)
        GLES20.glUniform4fv(uLightCol, 6, lightColArr, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(uTex, 0)

        // Enable cube vertex attributes
        cubeBuffer.position(0)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 32, cubeBuffer)
        GLES20.glEnableVertexAttribArray(aPos)
        cubeBuffer.position(3)
        GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, 32, cubeBuffer)
        GLES20.glEnableVertexAttribArray(aNorm)
        cubeBuffer.position(6)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 32, cubeBuffer)
        GLES20.glEnableVertexAttribArray(aUv)

        // 1. Render World Static Boxes
        val drawDistSq = farPlane * farPlane
        for (box in WorldMap.boxes) {
            if (box.gateId == "tunnel_gate" && sim.tunnelGateUnlocked) continue
            val cx = (box.minX + box.maxX) * 0.5f
            val cz = (box.minZ + box.maxZ) * 0.5f
            if (!box.id.startsWith("g_base") && !box.id.startsWith("b_")) {
                val dx = cx - camX
                val dz = cz - camZ
                if (dx * dx + dz * dz > drawDistSq * 1.15f) continue
            }
            val sx = box.maxX - box.minX
            val sy = box.maxY - box.minY
            val sz = box.maxZ - box.minZ
            val cy = (box.minY + box.maxY) * 0.5f
            val emissiveBoost = if (box.id == "gen_beacon" && sim.generatorOn) 2.2f else box.emissive
            val tr = if (box.id == "gen_beacon" && sim.generatorOn) 0.45f else box.tintR
            val tg = if (box.id == "gen_beacon" && sim.generatorOn) 1.0f else box.tintG
            val tb = if (box.id == "gen_beacon" && sim.generatorOn) 0.65f else box.tintB
            drawBox(cx, cy, cz, sx, sy, sz, 0f, box.texture, tr, tg, tb, emissiveBoost)
        }

        // 2. Render Staircase Steps / Ramps for Rumah Tua 2nd Floor
        for (ramp in WorldMap.ramps) {
            val steps = 12
            val dz = (ramp.maxZ - ramp.minZ) / steps
            val dy = (ramp.endY - ramp.startY) / steps
            for (i in 0 until steps) {
                val stepY = ramp.startY + (i + 0.5f) * dy
                val stepZ = ramp.minZ + (i + 0.5f) * dz
                drawBox(
                    (ramp.minX + ramp.maxX) * 0.5f,
                    stepY * 0.5f,
                    stepZ,
                    ramp.maxX - ramp.minX,
                    stepY.coerceAtLeast(0.2f),
                    dz + 0.08f,
                    0f,
                    ramp.texture,
                    0.85f, 0.72f, 0.6f, 0f
                )
            }
        }

        // 3. Render Collectible Glowing World Items
        for (item in WorldMap.items) {
            if (item.id in sim.collectedIds) continue
            val bob = sin(sim.worldTime * 3.1f + item.x) * 0.14f
            val rot = (sim.worldTime * 68f) % 360f
            val (r, g, b) = when (item.type) {
                ItemType.BATTERY -> Triple(0.95f, 0.85f, 0.35f)
                ItemType.MEDKIT -> Triple(0.35f, 0.95f, 0.62f)
                ItemType.HOUSE_KEY -> Triple(1.0f, 0.72f, 0.28f)
                ItemType.GENERATOR_FUSE -> Triple(0.45f, 0.88f, 1.0f)
                ItemType.RELIC_BLOOD, ItemType.RELIC_BONE, ItemType.RELIC_ASH -> Triple(1.0f, 0.25f, 0.25f)
                ItemType.LORE_DOCTOR, ItemType.LORE_VILLAGE -> Triple(0.92f, 0.86f, 0.72f)
            }
            drawBox(item.x, item.y + bob, item.z, 0.42f, 0.42f, 0.42f, rot, TextureId.OBSIDIAN_RUNE, r, g, b, 1.35f)
        }

        // 4. Render Articulated 3D Monsters
        for (m in sim.monsters) {
            drawMonster(m)
        }

        // 5. Render Multiplayer Teammate Avatars
        for (rp in sim.remotePlayers) {
            if (!rp.alive || rp.hidden) continue
            drawTeammate(rp)
        }

        // 6. Render Animated Rain Streaks & Ritual Embers
        if (sim.currentZone != MapZone.TEROWONGAN && sim.currentZone != MapZone.RUMAH_SAKIT) {
            drawRain(camX, camY, camZ, dt)
        }

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNorm)
        GLES20.glDisableVertexAttribArray(aUv)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float,
        texId: TextureId,
        r: Float, g: Float, b: Float,
        emissive: Float
    ) {
        val handle = textures[texId] ?: return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, handle)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniform3f(uTint, r, g, b)
        GLES20.glUniform1f(uEmissive, emissive)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun drawMonster(m: MonsterState) {
        val hs = m.type.heightScale
        val ws = m.type.widthScale
        val swing = sin(m.animTime) * 0.25f
        val isWraith = m.type == MonsterType.WRAITH
        val floatY = if (isWraith) 0.45f + sin(sim.worldTime * 3.2f) * 0.18f else 0f
        val rad = m.yaw * PI.toFloat() / 180f
        val fx = sin(rad)
        val fz = cos(rad)
        val rx = -cos(rad)
        val rz = sin(rad)

        val (bodyR, bodyG, bodyB) = when (m.type) {
            MonsterType.STALKER -> Triple(0.14f, 0.13f, 0.16f)
            MonsterType.BRUTE -> Triple(0.28f, 0.18f, 0.16f)
            MonsterType.WRAITH -> Triple(0.22f, 0.08f, 0.12f)
        }
        val (eyeR, eyeG, eyeB) = when (m.type) {
            MonsterType.STALKER -> Triple(1.0f, 0.85f, 0.4f)
            MonsterType.BRUTE -> Triple(1.0f, 0.2f, 0.15f)
            MonsterType.WRAITH -> Triple(0.9f, 0.18f, 0.9f)
        }

        // Torso
        drawBox(m.x, m.y + 1.2f * hs + floatY, m.z, 0.65f * ws, 1.05f * hs, 0.4f * ws, m.yaw, TextureId.OBSIDIAN_RUNE, bodyR, bodyG, bodyB, 0.08f)
        // Head
        drawBox(m.x, m.y + 1.98f * hs + floatY, m.z, 0.42f * ws, 0.46f * hs, 0.42f * ws, m.yaw, TextureId.CONCRETE_DARK, bodyR * 1.1f, bodyG, bodyB, 0.08f)
        // Glowing Eyes
        val ex = m.x + fx * 0.22f * ws
        val ez = m.z + fz * 0.22f * ws
        drawBox(ex + rx * 0.11f, m.y + 2.02f * hs + floatY, ez + rz * 0.11f, 0.09f, 0.08f, 0.08f, m.yaw, TextureId.OLD_PLASTER, eyeR, eyeG, eyeB, 2.2f)
        drawBox(ex - rx * 0.11f, m.y + 2.02f * hs + floatY, ez - rz * 0.11f, 0.09f, 0.08f, 0.08f, m.yaw, TextureId.OLD_PLASTER, eyeR, eyeG, eyeB, 2.2f)

        // Swinging Arms
        drawBox(m.x + rx * 0.46f * ws + fx * swing, m.y + 1.1f * hs + floatY, m.z + rz * 0.46f * ws + fz * swing, 0.22f * ws, 1.08f * hs, 0.22f * ws, m.yaw, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, 0.05f)
        drawBox(m.x - rx * 0.46f * ws - fx * swing, m.y + 1.1f * hs + floatY, m.z - rz * 0.46f * ws - fz * swing, 0.22f * ws, 1.08f * hs, 0.22f * ws, m.yaw, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, 0.05f)

        // Swinging Legs (non-wraith)
        if (!isWraith) {
            drawBox(m.x + rx * 0.19f * ws - fx * swing, m.y + 0.45f * hs, m.z + rz * 0.19f * ws - fz * swing, 0.24f * ws, 0.9f * hs, 0.24f * ws, m.yaw, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, 0f)
            drawBox(m.x - rx * 0.19f * ws + fx * swing, m.y + 0.45f * hs, m.z - rz * 0.19f * ws + fz * swing, 0.24f * ws, 0.9f * hs, 0.24f * ws, m.yaw, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, 0f)
        }
    }

    private fun drawTeammate(rp: RemotePlayerRender) {
        val hScale = if (rp.downed) 0.35f else if (rp.crouching) 0.72f else 1.0f
        val swing = if (rp.sprinting && !rp.downed) sin(sim.worldTime * 10f) * 0.22f else 0f
        val rad = rp.yaw * PI.toFloat() / 180f
        val fx = sin(rad)
        val fz = cos(rad)
        val rx = -cos(rad)
        val rz = sin(rad)

        val torsoColor = if (rp.downed) Triple(0.95f, 0.25f, 0.25f) else Triple(0.32f, 0.62f, 0.68f)
        drawBox(rp.x, rp.y + 0.95f * hScale, rp.z, 0.52f, 0.85f * hScale, 0.32f, rp.yaw, TextureId.OLD_PLASTER, torsoColor.first, torsoColor.second, torsoColor.third, 0.15f)
        drawBox(rp.x, rp.y + 1.56f * hScale, rp.z, 0.34f, 0.34f, 0.34f, rp.yaw, TextureId.OLD_PLASTER, 0.82f, 0.72f, 0.62f, 0.1f)
        // Headlamp glow if flashlight on
        if (rp.flashlightOn && !rp.downed) {
            drawBox(rp.x + fx * 0.22f, rp.y + 1.58f * hScale, rp.z + fz * 0.22f, 0.14f, 0.12f, 0.12f, rp.yaw, TextureId.OLD_PLASTER, 1f, 0.92f, 0.65f, 2.5f)
        }
        // Overhead teammate beacon diamond (crimson if downed, amber if speaking, teal otherwise)
        val (br, bg, bb) = when {
            rp.downed -> Triple(1.0f, 0.22f, 0.22f)
            rp.voiceActive -> Triple(1.0f, 0.78f, 0.28f)
            else -> Triple(0.38f, 0.88f, 0.92f)
        }
        val beaconBob = sin(sim.worldTime * 4f) * 0.12f
        drawBox(rp.x, rp.y + 2.25f * hScale + beaconBob, rp.z, 0.22f, 0.22f, 0.22f, sim.worldTime * 90f, TextureId.OBSIDIAN_RUNE, br, bg, bb, 2.0f)
        // Legs
        if (!rp.downed) {
            drawBox(rp.x + rx * 0.15f + fx * swing, rp.y + 0.35f * hScale, rp.z + rz * 0.15f + fz * swing, 0.18f, 0.7f * hScale, 0.18f, rp.yaw, TextureId.CONCRETE_DARK, 0.25f, 0.28f, 0.32f, 0f)
            drawBox(rp.x - rx * 0.15f - fx * swing, rp.y + 0.35f * hScale, rp.z - rz * 0.15f - fz * swing, 0.18f, 0.7f * hScale, 0.18f, rp.yaw, TextureId.CONCRETE_DARK, 0.25f, 0.28f, 0.32f, 0f)
        }
    }

    private fun drawRain(camX: Float, camY: Float, camZ: Float, dt: Float) {
        val count = when (quality) {
            GraphicsQuality.LOW -> 80
            GraphicsQuality.MEDIUM -> 180
            GraphicsQuality.HIGH -> 360
            GraphicsQuality.ULTRA -> 560
        }
        var idx = 0
        for (i in 0 until count) {
            val base = i * 3
            rainOffsets[base + 1] -= 19f * dt
            if (rainOffsets[base + 1] < -4f) {
                rainOffsets[base + 1] = 14f + rnd.nextFloat() * 6f
                rainOffsets[base] = (rnd.nextFloat() - 0.5f) * 34f
                rainOffsets[base + 2] = (rnd.nextFloat() - 0.5f) * 34f
            }
            val wx = camX + rainOffsets[base]
            val wy = camY + rainOffsets[base + 1]
            val wz = camZ + rainOffsets[base + 2]
            rainData[idx++] = wx
            rainData[idx++] = wy
            rainData[idx++] = wz
            rainData[idx++] = wx + 0.08f
            rainData[idx++] = wy - 0.85f
            rainData[idx++] = wz + 0.04f
        }
        rainBuffer.position(0)
        rainBuffer.put(rainData, 0, count * 6)
        rainBuffer.position(0)

        GLES20.glUseProgram(lineProgram)
        GLES20.glUniformMatrix4fv(ulMvp, 1, false, vpMatrix, 0)
        val alpha = (0.28f + sim.lightningIntensity * 0.35f).coerceAtMost(0.75f)
        GLES20.glUniform4f(ulColor, 0.68f, 0.78f, 0.88f, alpha)
        GLES20.glVertexAttribPointer(alPos, 3, GLES20.GL_FLOAT, false, 0, rainBuffer)
        GLES20.glEnableVertexAttribArray(alPos)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, count * 2)
        GLES20.glDisableVertexAttribArray(alPos)
        GLES20.glUseProgram(program)
    }

    private fun initRainSeeds() {
        for (i in 0 until 600) {
            rainOffsets[i * 3] = (rnd.nextFloat() - 0.5f) * 34f
            rainOffsets[i * 3 + 1] = rnd.nextFloat() * 18f - 4f
            rainOffsets[i * 3 + 2] = (rnd.nextFloat() - 0.5f) * 34f
        }
        rainBuffer = ByteBuffer.allocateDirect(rainData.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
    }

    private fun initCubeGeometry() {
        // 36 vertices * (pos3 + norm3 + uv2)
        val verts = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 0f, 1f,
            0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 1f, 1f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f, 1f, 0f,
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 0f, 1f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f, 1f, 0f,
            -0.5f, 0.5f, 0.5f, 0f, 0f, 1f, 0f, 0f,
            // Back (-Z)
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, 0f, 1f,
            -0.5f, -0.5f, -0.5f, 0f, 0f, -1f, 1f, 1f,
            -0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 1f, 0f,
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, 0f, 1f,
            -0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 1f, 0f,
            0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 0f, 0f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, 0f, 1f,
            -0.5f, -0.5f, 0.5f, -1f, 0f, 0f, 1f, 1f,
            -0.5f, 0.5f, 0.5f, -1f, 0f, 0f, 1f, 0f,
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, 0f, 1f,
            -0.5f, 0.5f, 0.5f, -1f, 0f, 0f, 1f, 0f,
            -0.5f, 0.5f, -0.5f, -1f, 0f, 0f, 0f, 0f,
            // Right (+X)
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f, 0f, 1f,
            0.5f, -0.5f, -0.5f, 1f, 0f, 0f, 1f, 1f,
            0.5f, 0.5f, -0.5f, 1f, 0f, 0f, 1f, 0f,
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f, 0f, 1f,
            0.5f, 0.5f, -0.5f, 1f, 0f, 0f, 1f, 0f,
            0.5f, 0.5f, 0.5f, 1f, 0f, 0f, 0f, 0f,
            // Top (+Y)
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 0f, 1f,
            0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 1f, 1f,
            0.5f, 0.5f, -0.5f, 0f, 1f, 0f, 1f, 0f,
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 0f, 1f,
            0.5f, 0.5f, -0.5f, 0f, 1f, 0f, 1f, 0f,
            -0.5f, 0.5f, -0.5f, 0f, 1f, 0f, 0f, 0f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 0f, 1f,
            0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 1f, 1f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f, 1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 0f, 1f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f, 1f, 0f,
            -0.5f, -0.5f, 0.5f, 0f, -1f, 0f, 0f, 0f
        )
        cubeBuffer = ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        cubeBuffer.put(verts).position(0)
    }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val WORLD_VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            attribute vec2 aUv;
            varying vec3 vWorldPos;
            varying vec3 vWorldNorm;
            varying vec2 vUv;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vWorldPos = wp.xyz;
                vWorldNorm = normalize(
                    uModel[0].xyz * aNorm.x +
                    uModel[1].xyz * aNorm.y +
                    uModel[2].xyz * aNorm.z
                );
                vUv = aUv;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val WORLD_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uTint;
            uniform float uEmissive;
            uniform vec3 uCamPos;
            uniform vec3 uFlashDir;
            uniform float uFlashPower;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform float uAmbient;
            uniform int uLightCount;
            uniform vec4 uLightPos[6];
            uniform vec4 uLightCol[6];
            varying vec3 vWorldPos;
            varying vec3 vWorldNorm;
            varying vec2 vUv;
            void main() {
                vec3 texCol = texture2D(uTex, vUv).rgb * uTint;
                vec3 N = normalize(vWorldNorm);
                vec3 toCam = uCamPos - vWorldPos;
                float dist = length(toCam);
                vec3 V = toCam / max(dist, 0.0001);

                // Directional moonlight
                vec3 moonDir = normalize(vec3(0.35, 0.85, 0.4));
                float moonDiff = max(dot(N, moonDir), 0.0) * 0.25;
                vec3 lit = vec3(uAmbient + moonDiff * 0.7, uAmbient + moonDiff * 0.82, uAmbient * 1.1 + moonDiff);

                // Dynamic player flashlight spotlight cone
                if (uFlashPower > 0.01) {
                    vec3 toFrag = -V;
                    float spotCos = dot(normalize(uFlashDir), toFrag);
                    float cone = smoothstep(0.76, 0.96, spotCos);
                    float atten = 1.0 / (1.0 + 0.032 * dist + 0.010 * dist * dist);
                    float ndl = max(dot(N, V), 0.15);
                    lit += vec3(1.0, 0.92, 0.76) * (cone * atten * ndl * 2.4 * uFlashPower);
                }

                // Local flickering point lights
                for (int i = 0; i < 6; i++) {
                    if (i >= uLightCount) break;
                    vec3 lv = uLightPos[i].xyz - vWorldPos;
                    float ld = length(lv);
                    float radius = uLightPos[i].w;
                    if (ld < radius) {
                        float att = 1.0 - (ld / radius);
                        att = att * att;
                        float diff = max(dot(N, lv / max(ld, 0.001)), 0.18);
                        lit += uLightCol[i].rgb * (att * diff * uLightCol[i].w * 1.5);
                    }
                }

                vec3 color = texCol * (lit + vec3(uEmissive));

                // Exponential-squared height-tinted volumetric fog
                float heightFade = clamp(1.0 - (vWorldPos.y * 0.055), 0.45, 1.0);
                float fogCoord = dist * uFogDensity * heightFade;
                float fogFactor = 1.0 - exp(-(fogCoord * fogCoord));
                color = mix(color, uFogColor, clamp(fogFactor, 0.0, 1.0));

                gl_FragColor = vec4(color, 1.0);
            }
        """

        private const val LINE_VERTEX_SHADER = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val LINE_FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """
    }
}
