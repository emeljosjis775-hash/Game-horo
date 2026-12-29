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
 * HD-upgraded OpenGL ES 2.0/3.0 3D renderer for Desa Kelam featuring:
 * - 512x512 crisp procedural textures (256x256 on Low) with mipmaps
 * - Blinn-Phong wet specular highlights, subtle rim lighting, & ground ambient occlusion
 * - Dynamic flashlight spotlight with low-battery flicker & crisp inner/outer cone
 * - Up to 6 closest flickering point lights with soft translucent glowing light halos
 * - Night sky moon disc & storm cloud glow when outdoors
 * - Detailed multi-part articulated monsters (horns, claws, ribcage, glowing eyes, hit flash)
 * - Detailed survivor teammate characters (jacket, collar, backpack, belt, 2-segment limbs, boots)
 * - 3D FPS weapon view-model (Parang Tua, Tombak Besi, Lentera Suci) with swing & bob animations
 * - Low under-bed camera angle when hiding beneath beds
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
    private var uAlpha = 0
    private var uSpecPower = 0
    private var uUvScale = 0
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
    private val rainData = FloatArray(600 * 6)
    private val rainOffsets = FloatArray(600 * 3)

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val fpViewMatrix = FloatArray(16)
    private val fpVpMatrix = FloatArray(16)
    private val lightPosArr = FloatArray(6 * 4)
    private val lightColArr = FloatArray(6 * 4)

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
        uAlpha = GLES20.glGetUniformLocation(program, "uAlpha")
        uSpecPower = GLES20.glGetUniformLocation(program, "uSpecPower")
        uUvScale = GLES20.glGetUniformLocation(program, "uUvScale")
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
        val hdSize = if (quality == GraphicsQuality.LOW) 256 else 512
        textures = ProceduralTextures.loadAll(useMipmaps, hdSize)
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
        if (hudEmitAccum >= 0.055f) {
            hudEmitAccum = 0f
            onSnapshot(sim.snapshot())
        }

        val zone = sim.currentZone
        val lightning = sim.lightningIntensity
        val fogR = (zone.fogColor[0] + lightning * 0.28f).coerceAtMost(0.65f)
        val fogG = (zone.fogColor[1] + lightning * 0.30f).coerceAtMost(0.68f)
        val fogB = (zone.fogColor[2] + lightning * 0.38f).coerceAtMost(0.76f)
        val fogDensity = zone.fogDensity * when (quality) {
            GraphicsQuality.LOW -> 1.15f
            GraphicsQuality.MEDIUM -> 1.02f
            GraphicsQuality.HIGH -> 0.90f
            GraphicsQuality.ULTRA -> 0.80f
        }

        GLES20.glClearColor(fogR, fogG, fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        val farPlane = when (quality) {
            GraphicsQuality.LOW -> 72f
            GraphicsQuality.MEDIUM -> 95f
            GraphicsQuality.HIGH -> 122f
            GraphicsQuality.ULTRA -> 145f
        }
        Matrix.perspectiveM(projMatrix, 0, sim.currentFov, aspect, 0.14f, farPlane)

        // Camera eye height (low peek underneath bed when hiding under a bed!)
        val eyeHeight = when {
            sim.downed -> 0.52f
            sim.hidden && sim.currentHidingType == HidingSpotType.UNDER_BED -> 0.34f
            sim.hidden -> 1.18f
            sim.crouching -> 1.06f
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

        GLES20.glUseProgram(program)
        GLES20.glUniform3f(uCamPos, camX, camY, camZ)
        GLES20.glUniform3f(uFlashDir, lookX, lookY, lookZ)
        val lowBatFlicker = if (sim.battery < 18f && sin(sim.worldTime * 37f) > 0.65f) 0.25f else 1f
        val flashPow = when {
            sim.hidden || sim.downed -> 0f
            sim.flashlightOn -> (0.85f + (sim.battery / 100f) * 0.72f) * lowBatFlicker
            else -> 0f
        } + sim.weaponBlastFlash * 1.4f
        GLES20.glUniform1f(uFlashPower, flashPow)
        GLES20.glUniform3f(uFogColor, fogR, fogG, fogB)
        GLES20.glUniform1f(uFogDensity, fogDensity)
        val baseAmbient = if (zone == MapZone.TEROWONGAN) 0.13f else 0.22f
        GLES20.glUniform1f(uAmbient, baseAmbient + lightning * 0.62f + sim.weaponBlastFlash * 0.35f)
        GLES20.glUniform1f(uAlpha, 1.0f)
        GLES20.glUniform1f(uSpecPower, if (quality == GraphicsQuality.LOW) 0f else 0.48f)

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
        bindCubeAttributes()
        GLES20.glUniform2f(uUvScale, 1f, 1f)

        // 0. Render eerie night sky moon & storm cloud bank outdoors (no depth write)
        if (zone != MapZone.TEROWONGAN && zone != MapZone.RUMAH_SAKIT) {
            drawSkyBackdrop(camX, camY, camZ, lightning)
        }

        // 1. Render World Static Boxes
        val drawDistSq = farPlane * farPlane
        for (box in WorldMap.boxes) {
            if (box.gateId == "tunnel_gate" && sim.tunnelGateUnlocked) continue
            val cx = (box.minX + box.maxX) * 0.5f
            val cz = (box.minZ + box.maxZ) * 0.5f
            if (!box.id.startsWith("g_base") && !box.id.startsWith("b_")) {
                val dx = cx - camX
                val dz = cz - camZ
                if (dx * dx + dz * dz > drawDistSq * 1.18f) continue
            }
            val sx = box.maxX - box.minX
            val sy = box.maxY - box.minY
            val sz = box.maxZ - box.minZ
            val cy = (box.minY + box.maxY) * 0.5f
            val emissiveBoost = if (box.id == "gen_beacon" && sim.generatorOn) 2.2f else box.emissive
            val tr = if (box.id == "gen_beacon" && sim.generatorOn) 0.45f else box.tintR
            val tg = if (box.id == "gen_beacon" && sim.generatorOn) 1.0f else box.tintG
            val tb = if (box.id == "gen_beacon" && sim.generatorOn) 0.65f else box.tintB
            // Higher wet specular sheen on cobblestones, hospital tiles, iron & obsidian
            val spec = when (box.texture) {
                TextureId.COBBLESTONE, TextureId.HOSPITAL_TILE, TextureId.RUSTED_IRON, TextureId.OBSIDIAN_RUNE -> 0.72f
                TextureId.FABRIC_BED, TextureId.FOLIAGE, TextureId.FOREST_MOSS -> 0.14f
                else -> 0.36f
            }
            GLES20.glUniform1f(uSpecPower, if (quality == GraphicsQuality.LOW) 0f else spec)
            val isFlatSlab = sy < 0.7f && (sx > 2.2f || sz > 2.2f)
            val uvU = if (isFlatSlab) (sx * 0.34f).coerceIn(1f, 24f) else (maxOf(sx, sz) * 0.30f).coerceIn(1f, 16f)
            val uvV = if (isFlatSlab) (sz * 0.34f).coerceIn(1f, 24f) else (sy * 0.35f).coerceIn(1f, 8f)
            GLES20.glUniform2f(uUvScale, uvU, uvV)
            drawBox(vpMatrix, cx, cy, cz, sx, sy, sz, 0f, 0f, 0f, box.texture, tr, tg, tb, emissiveBoost, 1f)
        }
        GLES20.glUniform1f(uSpecPower, if (quality == GraphicsQuality.LOW) 0f else 0.45f)

        // 1b. Render Sloped Gable Roof Panels (Hut A, Hut B, Well, Rumah Tua)
        for (panel in WorldMap.roofPanels) {
            val dx = panel.cx - camX
            val dz = panel.cz - camZ
            if (dx * dx + dz * dz > drawDistSq * 1.18f) continue
            GLES20.glUniform2f(uUvScale, (panel.sx * 0.38f).coerceIn(1f, 10f), (panel.sz * 0.38f).coerceIn(1f, 10f))
            drawBox(
                vpMatrix,
                panel.cx, panel.cy, panel.cz,
                panel.sx, panel.sy, panel.sz,
                panel.yawDeg, panel.pitchDeg, panel.rollDeg,
                panel.texture,
                panel.tintR, panel.tintG, panel.tintB,
                0f, 1f
            )
        }
        GLES20.glUniform2f(uUvScale, 1f, 1f)

        // 2. Render Staircase Steps / Ramps for Rumah Tua 2nd Floor
        for (ramp in WorldMap.ramps) {
            val steps = 12
            val dz = (ramp.maxZ - ramp.minZ) / steps
            val dy = (ramp.endY - ramp.startY) / steps
            for (i in 0 until steps) {
                val stepY = ramp.startY + (i + 0.5f) * dy
                val stepZ = ramp.minZ + (i + 0.5f) * dz
                drawBox(
                    vpMatrix,
                    (ramp.minX + ramp.maxX) * 0.5f,
                    stepY * 0.5f,
                    stepZ,
                    ramp.maxX - ramp.minX,
                    stepY.coerceAtLeast(0.2f),
                    dz + 0.08f,
                    0f, 0f, 0f,
                    ramp.texture,
                    0.85f, 0.72f, 0.6f, 0f, 1f
                )
            }
        }

        // 3. Render Collectible Glowing World Items (including weapons!)
        for (item in WorldMap.items) {
            if (item.id in sim.collectedIds) continue
            val bob = sin(sim.worldTime * 3.1f + item.x) * 0.14f
            val rot = (sim.worldTime * 72f) % 360f
            when (item.type) {
                ItemType.WEAPON_SPEAR -> {
                    drawBox(vpMatrix, item.x, item.y + bob, item.z, 0.08f, 1.35f, 0.08f, rot, 0f, 22f, TextureId.WOOD_PLANK, 0.75f, 0.58f, 0.4f, 0.4f, 1f)
                    drawBox(vpMatrix, item.x, item.y + bob + 0.72f, item.z, 0.18f, 0.36f, 0.06f, rot, 0f, 22f, TextureId.RUSTED_IRON, 0.85f, 0.92f, 1.0f, 1.4f, 1f)
                }
                ItemType.WEAPON_SALT_LANTERN -> {
                    drawBox(vpMatrix, item.x, item.y + bob, item.z, 0.32f, 0.44f, 0.32f, rot, 0f, 0f, TextureId.OLD_PLASTER, 1.0f, 0.88f, 0.45f, 2.2f, 1f)
                    drawBox(vpMatrix, item.x, item.y + bob + 0.25f, item.z, 0.4f, 0.08f, 0.4f, rot, 0f, 0f, TextureId.RUSTED_IRON, 0.75f, 0.65f, 0.4f, 0.5f, 1f)
                }
                else -> {
                    val (r, g, b) = when (item.type) {
                        ItemType.BATTERY -> Triple(0.95f, 0.85f, 0.35f)
                        ItemType.MEDKIT -> Triple(0.35f, 0.95f, 0.62f)
                        ItemType.HOUSE_KEY -> Triple(1.0f, 0.72f, 0.28f)
                        ItemType.GENERATOR_FUSE -> Triple(0.45f, 0.88f, 1.0f)
                        ItemType.RELIC_BLOOD, ItemType.RELIC_BONE, ItemType.RELIC_ASH -> Triple(1.0f, 0.25f, 0.25f)
                        else -> Triple(0.92f, 0.86f, 0.72f)
                    }
                    drawBox(vpMatrix, item.x, item.y + bob, item.z, 0.40f, 0.40f, 0.40f, rot, 0f, 0f, TextureId.OBSIDIAN_RUNE, r, g, b, 1.45f, 1f)
                }
            }
        }

        // 4. Render Detailed Articulated 3D Monsters
        for (m in sim.monsters) {
            if (m.banishTimer > 0f) continue
            drawMonster(m)
        }

        // 5. Render Detailed Survivor Teammate Characters
        for (rp in sim.remotePlayers) {
            if (!rp.alive || rp.hidden) continue
            drawTeammate(rp)
        }

        // 6. Soft translucent atmospheric halos around lights & ritual core (no depth write)
        if (quality != GraphicsQuality.LOW) {
            drawLightHalos(activeLights)
        }

        // 7. Animated Rain Streaks
        if (zone != MapZone.TEROWONGAN && zone != MapZone.RUMAH_SAKIT) {
            drawRain(camX, camY, camZ, dt)
        }

        // 8. First-Person 3D Weapon View-Model (drawn in camera space with depth cleared!)
        if (!sim.hidden && !sim.downed) {
            GLES20.glUseProgram(program)
            bindCubeAttributes()
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
            drawFirstPersonWeapon(aspect)
        }

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNorm)
        GLES20.glDisableVertexAttribArray(aUv)
    }

    private fun drawSkyBackdrop(camX: Float, camY: Float, camZ: Float, lightning: Float) {
        GLES20.glDepthMask(false)
        GLES20.glUniform1f(uFogDensity, 0.002f)
        // High eerie pale moon disc in north-west storm sky
        drawBox(
            vpMatrix,
            camX - 28f, camY + 34f, camZ - 68f,
            11f, 11f, 2f,
            22f, 0f, 0f,
            TextureId.OLD_PLASTER,
            0.78f + lightning * 0.2f, 0.86f + lightning * 0.14f, 0.96f,
            1.65f, 0.90f
        )
        // Soft moon halo glow
        drawBox(
            vpMatrix,
            camX - 28f, camY + 34f, camZ - 69f,
            26f, 26f, 1f,
            22f, 0f, 0f,
            TextureId.OLD_PLASTER,
            0.42f, 0.58f, 0.72f,
            0.9f, 0.18f
        )
        // Drifting storm cloud streaks
        val drift = (sim.worldTime * 0.8f) % 40f
        drawBox(
            vpMatrix,
            camX - 18f + drift, camY + 28f, camZ - 58f,
            34f, 4.5f, 6f,
            0f, 0f, 0f,
            TextureId.CONCRETE_DARK,
            0.22f + lightning * 0.3f, 0.28f + lightning * 0.3f, 0.36f + lightning * 0.35f,
            0.15f + lightning * 0.4f, 0.26f
        )
        val zone = sim.currentZone
        val fd = zone.fogDensity * when (quality) {
            GraphicsQuality.LOW -> 1.15f
            GraphicsQuality.MEDIUM -> 1.02f
            GraphicsQuality.HIGH -> 0.90f
            GraphicsQuality.ULTRA -> 0.80f
        }
        GLES20.glUniform1f(uFogDensity, fd)
        GLES20.glDepthMask(true)
    }

    private fun drawLightHalos(activeLights: List<PointLightDef>) {
        GLES20.glDepthMask(false)
        activeLights.forEachIndexed { idx, pl ->
            val pulse = 0.85f + 0.15f * sin(sim.worldTime * 5.2f + idx)
            val s = 1.45f * pulse
            drawBox(
                vpMatrix,
                pl.x, pl.y, pl.z,
                s, s, s,
                sim.worldTime * 25f, 0f, 0f,
                TextureId.OLD_PLASTER,
                pl.r, pl.g, pl.b,
                2.2f, 0.12f
            )
        }
        // Extra halo around uncollected weapons & relics
        for (item in WorldMap.items) {
            if (item.id in sim.collectedIds) continue
            val isSpecial = item.type == ItemType.WEAPON_SPEAR || item.type == ItemType.WEAPON_SALT_LANTERN ||
                item.type == ItemType.RELIC_BLOOD || item.type == ItemType.RELIC_BONE || item.type == ItemType.RELIC_ASH
            if (!isSpecial) continue
            val (r, g, b) = when (item.type) {
                ItemType.WEAPON_SPEAR -> Triple(0.55f, 0.88f, 1.0f)
                ItemType.WEAPON_SALT_LANTERN -> Triple(1.0f, 0.86f, 0.35f)
                else -> Triple(1.0f, 0.25f, 0.22f)
            }
            drawBox(vpMatrix, item.x, item.y, item.z, 1.15f, 1.15f, 1.15f, sim.worldTime * 32f, 0f, 0f, TextureId.OLD_PLASTER, r, g, b, 2.0f, 0.14f)
        }
        GLES20.glDepthMask(true)
    }

    private fun drawMonster(m: MonsterState) {
        val hs = m.type.heightScale
        val ws = m.type.widthScale
        val moving = m.aiState == MonsterAIState.CHASE || m.aiState == MonsterAIState.PATROL || m.aiState == MonsterAIState.INVESTIGATE
        val swing = if (moving) sin(m.animTime) * 0.32f else sin(sim.worldTime * 2.5f) * 0.05f
        val isWraith = m.type == MonsterType.WRAITH
        val floatY = if (isWraith) 0.45f + sin(sim.worldTime * 3.4f) * 0.2f else 0f
        val hunch = when {
            m.aiState == MonsterAIState.STUNNED -> -16f
            m.aiState == MonsterAIState.CHASE -> 18f
            else -> 6f
        }
        val rad = m.yaw * PI.toFloat() / 180f
        val fx = sin(rad)
        val fz = cos(rad)
        val rx = -cos(rad)
        val rz = sin(rad)

        val hf = m.hitFlash
        val (baseR, baseG, baseB) = when (m.type) {
            MonsterType.STALKER -> Triple(0.16f, 0.14f, 0.18f)
            MonsterType.BRUTE -> Triple(0.32f, 0.18f, 0.15f)
            MonsterType.WRAITH -> Triple(0.24f, 0.09f, 0.16f)
        }
        val bodyR = (baseR + hf * 0.9f).coerceAtMost(1f)
        val bodyG = (baseG + hf * 0.25f).coerceAtMost(1f)
        val bodyB = (baseB + hf * 0.25f).coerceAtMost(1f)
        val emissive = 0.10f + hf * 1.4f

        val (eyeR, eyeG, eyeB) = when (m.type) {
            MonsterType.STALKER -> Triple(1.0f, 0.85f, 0.38f)
            MonsterType.BRUTE -> Triple(1.0f, 0.18f, 0.14f)
            MonsterType.WRAITH -> Triple(0.95f, 0.22f, 1.0f)
        }

        // Ribcage / upper chest & lower waist taper
        drawBox(m.x, m.y + 1.32f * hs + floatY, m.z, 0.72f * ws, 0.72f * hs, 0.44f * ws, m.yaw, hunch, 0f, TextureId.OBSIDIAN_RUNE, bodyR, bodyG, bodyB, emissive, 1f)
        drawBox(m.x, m.y + 0.88f * hs + floatY, m.z, 0.46f * ws, 0.44f * hs, 0.34f * ws, m.yaw, 0f, 0f, TextureId.CONCRETE_DARK, bodyR * 0.85f, bodyG * 0.85f, bodyB * 0.85f, emissive * 0.7f, 1f)

        // Glowing cursed chest core / exposed rib mark
        drawBox(m.x + fx * 0.21f * ws, m.y + 1.32f * hs + floatY, m.z + fz * 0.21f * ws, 0.28f * ws, 0.36f * hs, 0.08f, m.yaw, hunch, 0f, TextureId.OBSIDIAN_RUNE, eyeR, eyeG, eyeB, 1.3f + hf * 0.8f, 1f)

        // Hunched shoulders & shoulder spikes (Brute & Stalker)
        drawBox(m.x + rx * 0.44f * ws, m.y + 1.56f * hs + floatY, m.z + rz * 0.44f * ws, 0.28f * ws, 0.26f * hs, 0.30f * ws, m.yaw, 0f, -15f, TextureId.TREE_BARK, bodyR, bodyG, bodyB, emissive, 1f)
        drawBox(m.x - rx * 0.44f * ws, m.y + 1.56f * hs + floatY, m.z - rz * 0.44f * ws, 0.28f * ws, 0.26f * hs, 0.30f * ws, m.yaw, 0f, 15f, TextureId.TREE_BARK, bodyR, bodyG, bodyB, emissive, 1f)

        // Head + lower gaping jaw + curved horns
        val headX = m.x + fx * (if (m.aiState == MonsterAIState.CHASE) 0.14f else 0.04f)
        val headZ = m.z + fz * (if (m.aiState == MonsterAIState.CHASE) 0.14f else 0.04f)
        val headY = m.y + 1.98f * hs + floatY
        drawBox(headX, headY, headZ, 0.44f * ws, 0.42f * hs, 0.44f * ws, m.yaw, hunch * 0.5f, 0f, TextureId.CONCRETE_DARK, bodyR * 1.15f, bodyG * 1.1f, bodyB * 1.1f, emissive, 1f)
        drawBox(headX + fx * 0.16f * ws, headY - 0.18f * hs, headZ + fz * 0.16f * ws, 0.28f * ws, 0.16f * hs, 0.22f * ws, m.yaw, 18f, 0f, TextureId.OLD_PLASTER, eyeR * 0.7f, 0.12f, 0.12f, 0.75f, 1f)
        // Twin horns
        val hornH = if (m.type == MonsterType.BRUTE) 0.55f else 0.38f
        drawBox(headX + rx * 0.22f * ws, headY + 0.34f * hs, headZ + rz * 0.22f * ws, 0.09f * ws, hornH * hs, 0.09f * ws, m.yaw, -18f, -24f, TextureId.OLD_PLASTER, 0.38f, 0.30f, 0.28f, emissive * 0.4f, 1f)
        drawBox(headX - rx * 0.22f * ws, headY + 0.34f * hs, headZ - rz * 0.22f * ws, 0.09f * ws, hornH * hs, 0.09f * ws, m.yaw, -18f, 24f, TextureId.OLD_PLASTER, 0.38f, 0.30f, 0.28f, emissive * 0.4f, 1f)

        // Glowing Eyes
        val ex = headX + fx * 0.23f * ws
        val ez = headZ + fz * 0.23f * ws
        drawBox(ex + rx * 0.11f * ws, headY + 0.04f * hs, ez + rz * 0.11f * ws, 0.095f, 0.085f, 0.08f, m.yaw, 0f, 0f, TextureId.OLD_PLASTER, eyeR, eyeG, eyeB, 2.8f, 1f)
        drawBox(ex - rx * 0.11f * ws, headY + 0.04f * hs, ez - rz * 0.11f * ws, 0.095f, 0.085f, 0.08f, m.yaw, 0f, 0f, TextureId.OLD_PLASTER, eyeR, eyeG, eyeB, 2.8f, 1f)

        // Long Arms + Razor Claws
        val reachFwd = if (m.aiState == MonsterAIState.CHASE) 0.28f else 0.06f
        val armL = 1.15f * hs
        drawBox(m.x + rx * 0.50f * ws + fx * (swing + reachFwd), m.y + 1.05f * hs + floatY, m.z + rz * 0.50f * ws + fz * (swing + reachFwd), 0.20f * ws, armL, 0.20f * ws, m.yaw, -14f + swing * 45f, 0f, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, emissive, 1f)
        drawBox(m.x - rx * 0.50f * ws + fx * (-swing + reachFwd), m.y + 1.05f * hs + floatY, m.z - rz * 0.50f * ws + fz * (-swing + reachFwd), 0.20f * ws, armL, 0.20f * ws, m.yaw, -14f - swing * 45f, 0f, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, emissive, 1f)
        // Claws
        drawBox(m.x + rx * 0.50f * ws + fx * (swing + reachFwd + 0.16f), m.y + 0.44f * hs + floatY, m.z + rz * 0.50f * ws + fz * (swing + reachFwd + 0.16f), 0.14f * ws, 0.34f * hs, 0.08f, m.yaw, 28f, 0f, TextureId.OLD_PLASTER, 0.78f, 0.72f, 0.68f, 0.25f + hf, 1f)
        drawBox(m.x - rx * 0.50f * ws + fx * (-swing + reachFwd + 0.16f), m.y + 0.44f * hs + floatY, m.z - rz * 0.50f * ws + fz * (-swing + reachFwd + 0.16f), 0.14f * ws, 0.34f * hs, 0.08f, m.yaw, 28f, 0f, TextureId.OLD_PLASTER, 0.78f, 0.72f, 0.68f, 0.25f + hf, 1f)

        // Legs or tattered Wraith shroud
        if (isWraith) {
            drawBox(m.x, m.y + 0.48f + floatY * 0.6f, m.z, 0.56f * ws, 0.68f, 0.36f * ws, m.yaw + sin(sim.worldTime * 2f) * 8f, 0f, 0f, TextureId.FABRIC_BED, 0.18f, 0.08f, 0.14f, 0.22f, 0.68f)
        } else {
            drawBox(m.x + rx * 0.19f * ws - fx * swing, m.y + 0.45f * hs, m.z + rz * 0.19f * ws - fz * swing, 0.24f * ws, 0.90f * hs, 0.24f * ws, m.yaw, 0f, 0f, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, emissive * 0.6f, 1f)
            drawBox(m.x - rx * 0.19f * ws + fx * swing, m.y + 0.45f * hs, m.z - rz * 0.19f * ws + fz * swing, 0.24f * ws, 0.90f * hs, 0.24f * ws, m.yaw, 0f, 0f, TextureId.CONCRETE_DARK, bodyR, bodyG, bodyB, emissive * 0.6f, 1f)
        }
    }

    private fun drawTeammate(rp: RemotePlayerRender) {
        val hScale = if (rp.downed) 0.38f else if (rp.crouching) 0.74f else 1.0f
        val swing = if (rp.sprinting && !rp.downed) sin(sim.worldTime * 11f) * 0.26f else 0f
        val rad = rp.yaw * PI.toFloat() / 180f
        val fx = sin(rad)
        val fz = cos(rad)
        val rx = -cos(rad)
        val rz = sin(rad)

        val jacketR = if (rp.downed) 0.95f else 0.78f
        val jacketG = if (rp.downed) 0.25f else 0.88f
        val jacketB = if (rp.downed) 0.25f else 0.92f

        // Tactical jacket torso + collar + belt
        drawBox(rp.x, rp.y + 1.00f * hScale, rp.z, 0.54f, 0.82f * hScale, 0.32f, rp.yaw, 0f, 0f, TextureId.SURVIVOR_JACKET, jacketR, jacketG, jacketB, 0.14f, 1f)
        drawBox(rp.x, rp.y + 1.38f * hScale, rp.z, 0.40f, 0.14f * hScale, 0.34f, rp.yaw, 0f, 0f, TextureId.FABRIC_BED, 0.22f, 0.28f, 0.32f, 0.05f, 1f)
        drawBox(rp.x, rp.y + 0.62f * hScale, rp.z, 0.56f, 0.12f * hScale, 0.35f, rp.yaw, 0f, 0f, TextureId.WOOD_PLANK, 0.32f, 0.24f, 0.18f, 0.04f, 1f)

        // Survivor backpack
        drawBox(rp.x - fx * 0.24f, rp.y + 1.04f * hScale, rp.z - fz * 0.24f, 0.42f, 0.56f * hScale, 0.22f, rp.yaw, 0f, 0f, TextureId.FABRIC_BED, 0.35f, 0.32f, 0.26f, 0.05f, 1f)

        // Head + hair/cap
        drawBox(rp.x, rp.y + 1.62f * hScale, rp.z, 0.33f, 0.34f * hScale, 0.33f, rp.yaw, 0f, 0f, TextureId.OLD_PLASTER, 0.86f, 0.74f, 0.62f, 0.1f, 1f)
        drawBox(rp.x, rp.y + 1.77f * hScale, rp.z, 0.35f, 0.12f * hScale, 0.35f, rp.yaw, 0f, 0f, TextureId.CONCRETE_DARK, 0.18f, 0.16f, 0.16f, 0.05f, 1f)

        // Headlamp + right hand flashlight cylinder
        if (rp.flashlightOn && !rp.downed) {
            drawBox(rp.x + fx * 0.21f, rp.y + 1.70f * hScale, rp.z + fz * 0.21f, 0.14f, 0.09f, 0.10f, rp.yaw, 0f, 0f, TextureId.OLD_PLASTER, 1f, 0.94f, 0.68f, 2.8f, 1f)
        }

        // 2-segment arms
        drawBox(rp.x + rx * 0.36f + fx * swing, rp.y + 1.02f * hScale, rp.z + rz * 0.36f + fz * swing, 0.16f, 0.68f * hScale, 0.16f, rp.yaw, 0f, 0f, TextureId.SURVIVOR_JACKET, jacketR * 0.9f, jacketG * 0.9f, jacketB * 0.9f, 0.1f, 1f)
        drawBox(rp.x - rx * 0.36f - fx * swing, rp.y + 1.02f * hScale, rp.z - rz * 0.36f - fz * swing, 0.16f, 0.68f * hScale, 0.16f, rp.yaw, 0f, 0f, TextureId.SURVIVOR_JACKET, jacketR * 0.9f, jacketG * 0.9f, jacketB * 0.9f, 0.1f, 1f)

        // Legs + boots
        if (!rp.downed) {
            drawBox(rp.x + rx * 0.15f - fx * swing, rp.y + 0.36f * hScale, rp.z + rz * 0.15f - fz * swing, 0.18f, 0.54f * hScale, 0.18f, rp.yaw, 0f, 0f, TextureId.CONCRETE_DARK, 0.24f, 0.28f, 0.34f, 0f, 1f)
            drawBox(rp.x - rx * 0.15f + fx * swing, rp.y + 0.36f * hScale, rp.z - rz * 0.15f + fz * swing, 0.18f, 0.54f * hScale, 0.18f, rp.yaw, 0f, 0f, TextureId.CONCRETE_DARK, 0.24f, 0.28f, 0.34f, 0f, 1f)
            drawBox(rp.x + rx * 0.15f - fx * swing, rp.y + 0.08f, rp.z + rz * 0.15f - fz * swing, 0.20f, 0.16f, 0.28f, rp.yaw, 0f, 0f, TextureId.WOOD_PLANK, 0.16f, 0.14f, 0.12f, 0f, 1f)
            drawBox(rp.x - rx * 0.15f + fx * swing, rp.y + 0.08f, rp.z - rz * 0.15f + fz * swing, 0.20f, 0.16f, 0.28f, rp.yaw, 0f, 0f, TextureId.WOOD_PLANK, 0.16f, 0.14f, 0.12f, 0f, 1f)
        }

        // Overhead beacon diamond (crimson if downed, amber if speaking, teal otherwise)
        val (br, bg, bb) = when {
            rp.downed -> Triple(1.0f, 0.22f, 0.22f)
            rp.voiceActive -> Triple(1.0f, 0.80f, 0.28f)
            else -> Triple(0.38f, 0.90f, 0.94f)
        }
        val beaconBob = sin(sim.worldTime * 4f) * 0.12f
        drawBox(rp.x, rp.y + 2.34f * hScale + beaconBob, rp.z, 0.24f, 0.24f, 0.24f, sim.worldTime * 95f, 45f, 0f, TextureId.OBSIDIAN_RUNE, br, bg, bb, 2.2f, 1f)
    }

    private fun drawFirstPersonWeapon(aspect: Float) {
        Matrix.perspectiveM(projMatrix, 0, 60f, aspect, 0.05f, 10f)
        Matrix.setLookAtM(fpViewMatrix, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
        Matrix.multiplyMM(fpVpMatrix, 0, projMatrix, 0, fpViewMatrix, 0)

        GLES20.glUniform3f(uCamPos, 0f, 0f, 0f)
        GLES20.glUniform3f(uFlashDir, 0f, 0f, -1f)
        GLES20.glUniform1f(uFlashPower, 1.3f)
        GLES20.glUniform1f(uFogDensity, 0f)
        GLES20.glUniform1f(uAmbient, 0.62f)
        GLES20.glUniform1i(uLightCount, 0)
        GLES20.glUniform1f(uSpecPower, 0.72f)

        val bob = sin(sim.worldTime * (if (sim.sprinting) 12f else 3.2f)) * (if (sim.sprinting) 0.032f else 0.008f)
        val swingP = if (sim.weaponSwingTimer > 0f) (1f - sim.weaponSwingTimer / 0.36f).coerceIn(0f, 1f) else 0f
        val swingArc = sin(swingP * PI.toFloat())

        when (sim.equippedWeapon) {
            WeaponType.MACHETE -> {
                val tx = 0.42f - swingArc * 0.36f
                val ty = -0.34f + bob + swingArc * 0.12f
                val tz = -0.78f - swingArc * 0.18f
                val pitch = -28f - swingArc * 42f
                val yaw = -18f + swingArc * 56f
                // Handle
                drawBox(fpVpMatrix, tx, ty - 0.12f, tz + 0.06f, 0.055f, 0.22f, 0.055f, yaw, pitch, 14f, TextureId.WOOD_PLANK, 0.55f, 0.36f, 0.24f, 0.1f, 1f)
                // Guard
                drawBox(fpVpMatrix, tx, ty - 0.02f, tz + 0.02f, 0.13f, 0.035f, 0.06f, yaw, pitch, 14f, TextureId.RUSTED_IRON, 0.5f, 0.46f, 0.42f, 0.15f, 1f)
                // Steel Blade
                drawBox(fpVpMatrix, tx - 0.02f, ty + 0.20f, tz - 0.10f, 0.025f, 0.52f, 0.11f, yaw, pitch, 14f, TextureId.RUSTED_IRON, 0.85f, 0.90f, 0.96f, 0.28f, 1f)
            }
            WeaponType.SPEAR -> {
                val tx = 0.46f - swingArc * 0.16f
                val ty = -0.30f + bob + swingArc * 0.06f
                val tz = -0.82f - swingArc * 0.48f
                // Long Shaft
                drawBox(fpVpMatrix, tx, ty, tz, 0.048f, 0.048f, 1.35f, -10f, 12f, 0f, TextureId.WOOD_PLANK, 0.65f, 0.48f, 0.32f, 0.12f, 1f)
                // Gleaming Spear Tip
                drawBox(fpVpMatrix, tx + 0.08f, ty + 0.12f, tz - 0.68f, 0.09f, 0.06f, 0.34f, -10f, 12f, 0f, TextureId.RUSTED_IRON, 0.90f, 0.95f, 1.0f, 0.65f, 1f)
            }
            WeaponType.SALT_LANTERN -> {
                val tx = 0.40f - swingArc * 0.18f
                val ty = -0.26f + bob + swingArc * 0.16f
                val tz = -0.72f - swingArc * 0.22f
                val glow = 2.0f + swingArc * 2.2f
                drawBox(fpVpMatrix, tx, ty, tz, 0.18f, 0.26f, 0.18f, 0f, 0f, 0f, TextureId.OLD_PLASTER, 1.0f, 0.88f, 0.42f, glow, 0.92f)
                drawBox(fpVpMatrix, tx, ty + 0.15f, tz, 0.24f, 0.04f, 0.24f, 0f, 0f, 0f, TextureId.RUSTED_IRON, 0.72f, 0.58f, 0.34f, 0.35f, 1f)
                drawBox(fpVpMatrix, tx, ty - 0.15f, tz, 0.24f, 0.04f, 0.24f, 0f, 0f, 0f, TextureId.RUSTED_IRON, 0.72f, 0.58f, 0.34f, 0.35f, 1f)
            }
        }
    }

    private fun drawBox(
        activeVp: FloatArray,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        texId: TextureId,
        r: Float, g: Float, b: Float,
        emissive: Float,
        alpha: Float
    ) {
        val handle = textures[texId] ?: return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, handle)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        if (pitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        if (rollDeg != 0f) Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, activeVp, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniform3f(uTint, r, g, b)
        GLES20.glUniform1f(uEmissive, emissive)
        GLES20.glUniform1f(uAlpha, alpha)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float, pitchDeg: Float, rollDeg: Float,
        texId: TextureId,
        r: Float, g: Float, b: Float,
        emissive: Float,
        alpha: Float
    ) {
        drawBox(vpMatrix, x, y, z, sx, sy, sz, yawDeg, pitchDeg, rollDeg, texId, r, g, b, emissive, alpha)
    }

    private fun bindCubeAttributes() {
        cubeBuffer.position(0)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 32, cubeBuffer)
        GLES20.glEnableVertexAttribArray(aPos)
        cubeBuffer.position(3)
        GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, 32, cubeBuffer)
        GLES20.glEnableVertexAttribArray(aNorm)
        cubeBuffer.position(6)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 32, cubeBuffer)
        GLES20.glEnableVertexAttribArray(aUv)
    }

    private fun drawRain(camX: Float, camY: Float, camZ: Float, dt: Float) {
        val count = when (quality) {
            GraphicsQuality.LOW -> 90
            GraphicsQuality.MEDIUM -> 200
            GraphicsQuality.HIGH -> 380
            GraphicsQuality.ULTRA -> 560
        }
        var idx = 0
        for (i in 0 until count) {
            val base = i * 3
            rainOffsets[base + 1] -= 20f * dt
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
            rainData[idx++] = wy - 0.88f
            rainData[idx++] = wz + 0.04f
        }
        rainBuffer.position(0)
        rainBuffer.put(rainData, 0, count * 6)
        rainBuffer.position(0)

        GLES20.glUseProgram(lineProgram)
        GLES20.glUniformMatrix4fv(ulMvp, 1, false, vpMatrix, 0)
        val alpha = (0.30f + sim.lightningIntensity * 0.38f).coerceAtMost(0.78f)
        GLES20.glUniform4f(ulColor, 0.72f, 0.82f, 0.92f, alpha)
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
            uniform vec2 uUvScale;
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
                vUv = aUv * uUvScale;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val WORLD_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uTint;
            uniform float uEmissive;
            uniform float uAlpha;
            uniform float uSpecPower;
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

                // Subtle height-based ambient occlusion near ground corners
                float ao = clamp(0.76 + vWorldPos.y * 0.22, 0.76, 1.0);

                // Directional moonlight + cool rim light for crisp 3D depth separation
                vec3 moonDir = normalize(vec3(0.35, 0.85, 0.4));
                float moonDiff = max(dot(N, moonDir), 0.0) * 0.28;
                float rim = 1.0 - max(dot(N, V), 0.0);
                float rimTerm = rim * rim * rim * 0.20;
                vec3 lit = (vec3(uAmbient + moonDiff * 0.72, uAmbient + moonDiff * 0.86, uAmbient * 1.15 + moonDiff) + vec3(0.36, 0.54, 0.68) * rimTerm) * ao;
                vec3 specAcc = vec3(0.0);

                // Dynamic player flashlight spotlight with crisp inner/outer cone + wet Blinn-Phong sheen
                if (uFlashPower > 0.01) {
                    vec3 toFrag = -V;
                    float spotCos = dot(normalize(uFlashDir), toFrag);
                    float cone = smoothstep(0.74, 0.96, spotCos);
                    float inner = smoothstep(0.92, 0.99, spotCos) * 0.45;
                    float atten = 1.0 / (1.0 + 0.028 * dist + 0.009 * dist * dist);
                    float ndl = max(dot(N, V), 0.16);
                    float fp = (cone + inner) * atten * uFlashPower;
                    lit += vec3(1.0, 0.93, 0.78) * (fp * ndl * 2.55);
                    if (uSpecPower > 0.01) {
                        float sp = max(dot(N, V), 0.0);
                        float s4 = sp * sp;
                        s4 = s4 * s4;
                        s4 = s4 * s4;
                        specAcc += vec3(1.0, 0.95, 0.84) * (s4 * fp * uSpecPower * 0.85);
                    }
                }

                // Local flickering point lights + subtle wet specular
                for (int i = 0; i < 6; i++) {
                    if (i >= uLightCount) break;
                    vec3 lv = uLightPos[i].xyz - vWorldPos;
                    float ld = length(lv);
                    float radius = uLightPos[i].w;
                    if (ld < radius) {
                        vec3 L = lv / max(ld, 0.001);
                        float att = 1.0 - (ld / radius);
                        att = att * att;
                        float diff = max(dot(N, L), 0.18);
                        lit += uLightCol[i].rgb * (att * diff * uLightCol[i].w * 1.55);
                        if (uSpecPower > 0.01) {
                            vec3 H = normalize(L + V);
                            float nh = max(dot(N, H), 0.0);
                            float s8 = nh * nh;
                            s8 = s8 * s8;
                            s8 = s8 * s8;
                            specAcc += uLightCol[i].rgb * (s8 * att * uLightCol[i].w * uSpecPower * 0.52);
                        }
                    }
                }

                vec3 color = texCol * (lit + vec3(uEmissive)) + specAcc;

                // Exponential-squared height-tinted volumetric fog
                float heightFade = clamp(1.0 - (vWorldPos.y * 0.05), 0.42, 1.0);
                float fogCoord = dist * uFogDensity * heightFade;
                float fogFactor = 1.0 - exp(-(fogCoord * fogCoord));
                color = mix(color, uFogColor, clamp(fogFactor, 0.0, 1.0));

                gl_FragColor = vec4(color, uAlpha);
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
