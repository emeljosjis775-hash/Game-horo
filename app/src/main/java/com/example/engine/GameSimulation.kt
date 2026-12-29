package com.example.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class MonsterType(
    val displayName: String,
    val baseSpeed: Float,
    val chaseSpeed: Float,
    val hearingRange: Float,
    val sightRange: Float,
    val damage: Int,
    val heightScale: Float,
    val widthScale: Float
) {
    STALKER("Bayangan", 2.9f, 5.45f, 22f, 20f, 34, 1.15f, 0.85f),
    BRUTE("Penjaga", 2.1f, 4.15f, 16f, 16f, 48, 1.3f, 1.45f),
    WRAITH("Pengintai", 3.1f, 5.05f, 18f, 24f, 28, 1.08f, 0.9f)
}

enum class MonsterAIState { PATROL, INVESTIGATE, CHASE, ATTACK, SEARCH, STUNNED }

enum class MatchPhase { PLAYING, VICTORY, DEFEAT }

enum class DifficultyMode(val displayName: String, val speedMult: Float, val damageMult: Float, val batteryDrainMult: Float) {
    NORMAL("Normal", 1.0f, 1.0f, 1.0f),
    HARD("Sulit", 1.16f, 1.25f, 1.25f),
    NIGHTMARE("Mimpi Buruk", 1.3f, 1.55f, 1.45f)
}

data class MonsterState(
    val id: String,
    val type: MonsterType,
    var x: Float,
    var y: Float,
    var z: Float,
    var yaw: Float = 0f,
    var aiState: MonsterAIState = MonsterAIState.PATROL,
    var waypointIndex: Int = 0,
    var targetX: Float = 0f,
    var targetZ: Float = 0f,
    var searchTimer: Float = 0f,
    var attackCooldown: Float = 0f,
    var stunTimer: Float = 0f,
    var animTime: Float = 0f,
    var hp: Int = 120,
    var maxHp: Int = 120,
    var banishTimer: Float = 0f,
    var hitFlash: Float = 0f,
    var stuckTimer: Float = 0f
)

data class RemotePlayerRender(
    val uid: String,
    val displayName: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val yaw: Float,
    val hp: Int,
    val crouching: Boolean,
    val sprinting: Boolean,
    val flashlightOn: Boolean,
    val hidden: Boolean,
    val downed: Boolean,
    val alive: Boolean,
    val bleedOutSec: Int,
    val voiceActive: Boolean,
    val distMeters: Float
)

data class MissionItem(
    val id: String,
    val title: String,
    val done: Boolean,
    val isSide: Boolean = false
)

data class InteractionPrompt(
    val label: String,
    val kind: String,
    val targetId: String,
    val progress: Float = 0f
)

data class GameHudSnapshot(
    val phase: MatchPhase = MatchPhase.PLAYING,
    val hp: Int = 100,
    val stamina: Int = 100,
    val battery: Int = 100,
    val flashlightOn: Boolean = true,
    val crouching: Boolean = false,
    val sprinting: Boolean = false,
    val hidden: Boolean = false,
    val downed: Boolean = false,
    val bleedOutSec: Int = 60,
    val zoneName: String = MapZone.DESA_TERBENGKALAI.displayName,
    val elapsedSec: Int = 0,
    val monsterState: MonsterAIState = MonsterAIState.PATROL,
    val nearestMonsterDist: Float = 99f,
    val jumpScareFlash: Float = 0f,
    val damageFlash: Float = 0f,
    val toastMessage: String? = null,
    val prompt: InteractionPrompt? = null,
    val inventory: List<ItemType> = emptyList(),
    val missions: List<MissionItem> = emptyList(),
    val relicsCollected: Int = 0,
    val tunnelGateUnlocked: Boolean = false,
    val generatorOn: Boolean = false,
    val loreFound: Int = 0,
    val revivesDone: Int = 0,
    val zonesVisitedCount: Int = 1,
    val remotePlayers: List<RemotePlayerRender> = emptyList(),
    val playerX: Float = 0f,
    val playerY: Float = 0f,
    val playerZ: Float = 44f,
    val playerYaw: Float = 0f,
    val hidingType: HidingSpotType = HidingSpotType.WARDROBE,
    val equippedWeapon: WeaponType = WeaponType.MACHETE,
    val unlockedWeapons: List<WeaponType> = listOf(WeaponType.MACHETE),
    val weaponSwingProgress: Float = 0f,
    val weaponBlastFlash: Float = 0f,
    val hitConfirmFlash: Float = 0f,
    val nearestMonsterHp: Int = 0,
    val nearestMonsterMaxHp: Int = 0,
    val nearestMonsterName: String = "",
    val monstersDefeated: Int = 0
)

data class WorldSyncDelta(
    val collectedItemId: String? = null,
    val generatorTurnedOn: Boolean = false,
    val ritualCompleted: Boolean = false,
    val reviveTargetUid: String? = null,
    val reviveProgress: Int = 0,
    val revivedNow: Boolean = false
)

/**
 * Core deterministic 3D horror survival simulation decoupled from Android Views & Compose.
 * Drives player physics, controls, flashlight/stamina, inventory, objectives, 3 monster AIs,
 * restrained jump-scare feedback, lightning weather, and multiplayer sync hooks.
 */
class GameSimulation(
    val isMultiplayer: Boolean = false,
    val isHost: Boolean = true,
    val difficulty: DifficultyMode = DifficultyMode.NORMAL,
    spawnIndex: Int = 0,
    private val audio: SpatialAudioEngine? = null
) {
    // Player transform & motion
    private val spawn = WorldMap.spawnPoints[spawnIndex % WorldMap.spawnPoints.size]
    var playerX = spawn.x
    var playerY = spawn.y
    var playerZ = spawn.z
    var playerYaw = 180f // Facing north (-Z) toward village & ritual site!
    var playerPitch = -3f
    private var verticalVel = 0f
    private var onGround = true
    var headBobOffset = 0f
    var currentFov = 68f
    private var stepAccum = 0f

    // Player stats & state
    var hp = 100f
    var stamina = 100f
    private var exhausted = false
    var battery = 100f
    var flashlightOn = true
    var crouching = false
    var sprinting = false
    var hidden = false
    var currentHidingSpotId: String? = null
    var currentHidingType: HidingSpotType = HidingSpotType.WARDROBE
    var downed = false
    var bleedOutTimer = 60f
    var phase = MatchPhase.PLAYING

    // Weapons & Combat
    val unlockedWeapons = mutableSetOf(WeaponType.MACHETE)
    var equippedWeapon: WeaponType = WeaponType.MACHETE
    var weaponSwingTimer: Float = 0f
    var weaponCooldown: Float = 0f
    var weaponBlastFlash: Float = 0f
    var hitConfirmFlash: Float = 0f
    var monstersDefeated: Int = 0
    private var combatHudTimer: Float = 0f
    private var lastHitMonsterId: String? = null

    // Controls input (set from UI thread)
    @Volatile var moveInputX = 0f
    @Volatile var moveInputY = 0f
    @Volatile var sprintHeld = false
    @Volatile var jumpRequested = false

    // World progress
    val collectedIds = linkedSetOf<String>()
    val inventory = mutableListOf<ItemType>()
    var tunnelGateUnlocked = false
    var generatorOn = false
    var ritualProgress = 0
    var revivesDone = 0
    val visitedZones = linkedSetOf<MapZone>(MapZone.DESA_TERBENGKALAI)
    var currentZone = MapZone.DESA_TERBENGKALAI

    // Environment & Juice
    var worldTime = 0f
    var lightningIntensity = 0f
    private var lightningTimer = 9f
    private var thunderDelay = -1f
    var jumpScareFlash = 0f
    var damageFlash = 0f
    var screenShake = 0f
    var toastMessage: String? = null
    private var toastTimer = 0f
    var currentPrompt: InteractionPrompt? = null

    // Monsters (3 distinct archetypes roaming interconnected map zones)
    val monsters = mutableListOf(
        MonsterState("m_stalker", MonsterType.STALKER, -8f, 0f, -12f, waypointIndex = 4, hp = 110, maxHp = 110),
        MonsterState("m_brute", MonsterType.BRUTE, 36f, 0f, -16f, waypointIndex = 6, hp = 180, maxHp = 180),
        MonsterState("m_wraith", MonsterType.WRAITH, 0f, 0f, -44f, waypointIndex = 9, hp = 95, maxHp = 95)
    )

    // Remote teammates snapshot provided by MultiplayerViewModel
    @Volatile var remotePlayers: List<RemotePlayerRender> = emptyList()
    private var activeReviveTarget: String? = null
    private var activeReviveProgress = 0f

    // Event callback for multiplayer Firestore sync
    var onWorldSyncDelta: ((WorldSyncDelta) -> Unit)? = null
    private val rnd = Random(System.nanoTime())

    fun applyLookDelta(dx: Float, dy: Float, sensitivity: Float) {
        if (phase != MatchPhase.PLAYING || downed) return
        val factor = 0.22f * sensitivity
        playerYaw = (playerYaw - dx * factor) % 360f
        playerPitch = (playerPitch - dy * factor).coerceIn(-72f, 72f)
    }

    fun toggleFlashlight() {
        if (phase != MatchPhase.PLAYING || downed) return
        if (battery <= 0.5f) {
            flashlightOn = false
            showToast("Baterai senter habis! Cari baterai.")
            return
        }
        flashlightOn = !flashlightOn
        audio?.triggerFlashlightClick()
    }

    fun toggleCrouch() {
        if (phase != MatchPhase.PLAYING || hidden || downed) return
        crouching = !crouching
        if (crouching) sprintHeld = false
    }

    fun requestJump() {
        if (phase != MatchPhase.PLAYING || hidden || downed) return
        if (crouching) crouching = false
        jumpRequested = true
    }

    fun cycleWeapon() {
        if (phase != MatchPhase.PLAYING || downed || unlockedWeapons.size <= 1) return
        val list = WeaponType.entries.filter { it in unlockedWeapons }
        val nextIdx = (list.indexOf(equippedWeapon) + 1) % list.size
        equippedWeapon = list[nextIdx]
        audio?.triggerFlashlightClick()
        showToast("Senjata: ${equippedWeapon.displayName}")
    }

    fun attackWithWeapon(): Boolean {
        if (phase != MatchPhase.PLAYING || downed || hidden) return false
        if (weaponCooldown > 0f) return false
        val w = equippedWeapon
        if (stamina < w.staminaCost * 0.6f) {
            showToast("Stamina habis untuk menyerang!")
            return false
        }
        stamina = (stamina - w.staminaCost).coerceAtLeast(0f)
        weaponCooldown = w.cooldownSec
        weaponSwingTimer = 0.36f
        if (w == WeaponType.SALT_LANTERN) {
            weaponBlastFlash = 1.0f
            audio?.triggerRitualGong()
        } else {
            audio?.triggerWeaponSwing()
        }
        notifyNoise(playerX, playerZ, if (w == WeaponType.SALT_LANTERN) 22f else 15f)

        val rad = playerYaw * PI.toFloat() / 180f
        val fwdX = sin(rad)
        val fwdZ = cos(rad)
        val minDot = if (w == WeaponType.SALT_LANTERN) 0.25f else 0.45f

        val target = monsters
            .filter { it.banishTimer <= 0f && abs(it.y - playerY) < 2.6f }
            .mapNotNull { m ->
                val dx = m.x - playerX
                val dz = m.z - playerZ
                val d = sqrt(dx * dx + dz * dz)
                if (d > w.range) return@mapNotNull null
                val dot = if (d > 0.01f) (dx * fwdX + dz * fwdZ) / d else 1f
                if (dot < minDot) return@mapNotNull null
                if (!WorldMap.hasLineOfSight(playerX, playerZ, m.x, m.z, tunnelGateUnlocked)) return@mapNotNull null
                m to d
            }
            .minByOrNull { it.second }
            ?.first ?: return false

        target.hp = (target.hp - w.damage).coerceAtLeast(0)
        target.hitFlash = 1.0f
        target.stunTimer = w.stunSec
        target.aiState = MonsterAIState.STUNNED
        hitConfirmFlash = 1.0f
        screenShake = (screenShake + 0.42f).coerceAtMost(1.0f)
        lastHitMonsterId = target.id
        combatHudTimer = 4.5f

        // Knock monster backward cleanly using swept collision
        val kx = target.x - playerX
        val kz = target.z - playerZ
        val kd = sqrt(kx * kx + kz * kz).coerceAtLeast(0.1f)
        val pushDist = if (w == WeaponType.SALT_LANTERN) 3.4f else 2.2f
        val (nx, nz) = WorldMap.resolveCollision(
            target.x, target.y, target.z,
            target.x + (kx / kd) * pushDist,
            target.z + (kz / kd) * pushDist,
            0.55f,
            tunnelGateUnlocked
        )
        target.x = nx
        target.z = nz

        if (target.hp <= 0) {
            target.banishTimer = 18.0f
            target.aiState = MonsterAIState.PATROL
            monstersDefeated++
            audio?.triggerMonsterBanish()
            showToast("${target.type.displayName} diusir! (18 dtk)")
        } else {
            audio?.triggerMonsterHit()
            showToast("Kena ${target.type.displayName}! (${target.hp}/${target.maxHp} HP)")
        }
        return true
    }

    fun useInventoryItem(type: ItemType): Boolean {
        if (phase != MatchPhase.PLAYING || downed) return false
        val idx = inventory.indexOf(type)
        if (idx == -1) return false
        return when (type) {
            ItemType.BATTERY -> {
                battery = (battery + 55f).coerceAtMost(100f)
                inventory.removeAt(idx)
                flashlightOn = true
                audio?.triggerPickup()
                showToast("Baterai diisi ulang (+55%)")
                true
            }
            ItemType.MEDKIT -> {
                hp = (hp + 55f).coerceAtMost(100f)
                stamina = (stamina + 45f).coerceAtMost(100f)
                inventory.removeAt(idx)
                audio?.triggerPickup()
                showToast("Luka pulih (+55 HP)")
                true
            }
            else -> {
                showToast(type.description)
                false
            }
        }
    }

    /** Executes context-sensitive interaction (pickup, hide, unlock gate, generator, ritual, revive). */
    fun triggerInteract(): Boolean {
        if (phase != MatchPhase.PLAYING || downed) return false

        // Exit hiding spot first
        if (hidden) {
            val spot = WorldMap.hidingSpots.firstOrNull { it.id == currentHidingSpotId }
            if (spot != null) {
                playerX = spot.exitX
                playerY = spot.y
                playerZ = spot.exitZ
            }
            hidden = false
            currentHidingSpotId = null
            currentHidingType = HidingSpotType.WARDROBE
            audio?.triggerFlashlightClick()
            showToast("Keluar dari persembunyian")
            return true
        }

        val prompt = currentPrompt ?: return false
        return when (prompt.kind) {
            "REVIVE" -> {
                val target = remotePlayers.firstOrNull { it.uid == prompt.targetId && it.downed }
                    ?: return false
                activeReviveTarget = target.uid
                activeReviveProgress = (activeReviveProgress + 34f).coerceAtMost(100f)
                audio?.triggerPickup()
                if (activeReviveProgress >= 100f) {
                    revivesDone++
                    activeReviveProgress = 0f
                    activeReviveTarget = null
                    showToast("${target.displayName} berhasil diselamatkan!")
                    onWorldSyncDelta?.invoke(
                        WorldSyncDelta(reviveTargetUid = target.uid, reviveProgress = 100, revivedNow = true)
                    )
                } else {
                    showToast("Menyelamatkan ${target.displayName}: ${activeReviveProgress.toInt()}%")
                    onWorldSyncDelta?.invoke(
                        WorldSyncDelta(reviveTargetUid = target.uid, reviveProgress = activeReviveProgress.toInt(), revivedNow = false)
                    )
                }
                true
            }
            "ITEM" -> {
                val item = WorldMap.items.firstOrNull { it.id == prompt.targetId } ?: return false
                if (item.id in collectedIds) return false
                collectedIds.add(item.id)
                inventory.add(item.type)
                when (item.type) {
                    ItemType.WEAPON_SPEAR -> {
                        unlockedWeapons.add(WeaponType.SPEAR)
                        equippedWeapon = WeaponType.SPEAR
                        showToast("Senjata baru: Tombak Besi! (Siap dipakai)")
                    }
                    ItemType.WEAPON_SALT_LANTERN -> {
                        unlockedWeapons.add(WeaponType.SALT_LANTERN)
                        equippedWeapon = WeaponType.SALT_LANTERN
                        showToast("Senjata baru: Lentera Suci! (Cahaya pembakar)")
                    }
                    else -> showToast("Didapat: ${item.type.displayName}")
                }
                audio?.triggerPickup()
                // Noise slightly alerts very nearby monsters
                notifyNoise(item.x, item.z, 13f)
                onWorldSyncDelta?.invoke(WorldSyncDelta(collectedItemId = item.id))
                true
            }
            "HIDE" -> {
                val spot = WorldMap.hidingSpots.firstOrNull { it.id == prompt.targetId } ?: return false
                hidden = true
                crouching = true
                sprintHeld = false
                currentHidingSpotId = spot.id
                currentHidingType = spot.spotType
                playerX = spot.x
                playerY = spot.y
                playerZ = spot.z
                playerYaw = spot.lookYaw
                playerPitch = if (spot.spotType == HidingSpotType.UNDER_BED) 2f else 0f
                audio?.triggerFlashlightClick()
                showToast("Bersembunyi di ${spot.label}")
                true
            }
            "TUNNEL_GATE" -> {
                if (tunnelGateUnlocked) {
                    showToast("Gerbang sudah terbuka")
                    return false
                }
                if (inventory.contains(ItemType.HOUSE_KEY)) {
                    tunnelGateUnlocked = true
                    audio?.triggerRitualGong()
                    notifyNoise(promptTargetX(prompt), promptTargetZ(prompt), 26f)
                    showToast("Gerbang Terowongan Terbuka!")
                    onWorldSyncDelta?.invoke(WorldSyncDelta(collectedItemId = "gate_unlocked"))
                    true
                } else {
                    showToast("Butuh Kunci Gerbang Besi (cari di gubuk Desa)")
                    false
                }
            }
            "GENERATOR" -> {
                if (generatorOn) {
                    showToast("Genset sudah aktif")
                    return false
                }
                if (inventory.contains(ItemType.GENERATOR_FUSE)) {
                    generatorOn = true
                    audio?.triggerThunder()
                    notifyNoise(-6.7f, 17.3f, 34f)
                    showToast("Genset menyala! Lampu desa aktif.")
                    onWorldSyncDelta?.invoke(WorldSyncDelta(generatorTurnedOn = true))
                    true
                } else {
                    showToast("Butuh Sekering Genset (cari di Rumah Sakit)")
                    false
                }
            }
            "RITUAL_ALTAR" -> {
                val relics = countRelics()
                if (relics < 3) {
                    showToast("Butuh 3 Jimat Ritual ($relics/3 terkumpul)")
                    false
                } else {
                    ritualProgress = 3
                    phase = MatchPhase.VICTORY
                    audio?.triggerRitualGong()
                    showToast("Kutukan Desa Kelam telah dihancurkan!")
                    onWorldSyncDelta?.invoke(WorldSyncDelta(ritualCompleted = true))
                    true
                }
            }
            else -> false
        }
    }

    private fun promptTargetX(prompt: InteractionPrompt): Float =
        WorldMap.stations.firstOrNull { it.id == prompt.targetId }?.x ?: playerX

    private fun promptTargetZ(prompt: InteractionPrompt): Float =
        WorldMap.stations.firstOrNull { it.id == prompt.targetId }?.z ?: playerZ

    /** Syncs world state received from Firestore multiplayer room. */
    fun applyNetworkRoomState(
        remoteCollectedIds: List<String>,
        remoteGeneratorOn: Boolean,
        remoteRitualProgress: Int,
        remoteMonsterX: Float?,
        remoteMonsterZ: Float?,
        remoteMonsterState: MonsterAIState?
    ) {
        remoteCollectedIds.forEach { id ->
            if (id == "gate_unlocked") {
                tunnelGateUnlocked = true
            } else if (id !in collectedIds) {
                collectedIds.add(id)
            }
        }
        if (remoteGeneratorOn) generatorOn = true
        if (remoteRitualProgress > ritualProgress) ritualProgress = remoteRitualProgress
        if (!isHost && remoteMonsterX != null && remoteMonsterZ != null) {
            val stalker = monsters.firstOrNull()
            if (stalker != null) {
                // Smooth interpolation towards host authoritative monster position
                stalker.x += (remoteMonsterX - stalker.x) * 0.35f
                stalker.z += (remoteMonsterZ - stalker.z) * 0.35f
                if (remoteMonsterState != null) stalker.aiState = remoteMonsterState
            }
        }
    }

    /** Called by host when a teammate revives us in multiplayer. */
    fun receiveRevive(newHp: Int) {
        if (downed) {
            downed = false
            hp = newHp.coerceIn(30, 100).toFloat()
            bleedOutTimer = 60f
            audio?.triggerPickup()
            showToast("Rekan menyelamatkanmu!")
        }
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        worldTime += dt

        if (toastTimer > 0f) {
            toastTimer -= dt
            if (toastTimer <= 0f) toastMessage = null
        }
        jumpScareFlash = (jumpScareFlash - dt * 1.45f).coerceAtLeast(0f)
        damageFlash = (damageFlash - dt * 1.8f).coerceAtLeast(0f)
        screenShake = (screenShake - dt * 3.2f).coerceAtLeast(0f)
        weaponCooldown = (weaponCooldown - dt).coerceAtLeast(0f)
        weaponSwingTimer = (weaponSwingTimer - dt).coerceAtLeast(0f)
        weaponBlastFlash = (weaponBlastFlash - dt * 3.5f).coerceAtLeast(0f)
        hitConfirmFlash = (hitConfirmFlash - dt * 3.2f).coerceAtLeast(0f)
        if (combatHudTimer > 0f) combatHudTimer = (combatHudTimer - dt).coerceAtLeast(0f)

        updateWeather(dt)

        // Slow recovery while hiding, capped so hiding is not a full heal
        if (hidden && !downed && hp < 60f) hp = (hp + dt * 3f).coerceAtMost(60f)

        if (phase != MatchPhase.PLAYING) {
            audio?.mood = MusicMood.EXPLORE
            audio?.monsterProximity = 0f
            audio?.monsterGrowlLevel = 0f
            return
        }

        // Handle downed bleed-out timer in multiplayer
        if (downed) {
            bleedOutTimer = (bleedOutTimer - dt).coerceAtLeast(0f)
            if (bleedOutTimer <= 0f) {
                val anyAlive = remotePlayers.any { it.alive && !it.downed }
                if (!anyAlive) {
                    phase = MatchPhase.DEFEAT
                }
            }
        }

        updatePlayer(dt)
        updateInteractionPrompt()

        // Host (or Singleplayer) simulates monster AI
        if (!isMultiplayer || isHost) {
            updateMonsters(dt)
        } else {
            // Clients still animate monster walk cycle & evaluate spatial danger cues
            monsters.forEach { it.animTime += dt * 4f }
        }

        updateSpatialAudio()
    }

    private fun updateWeather(dt: Float) {
        lightningIntensity = (lightningIntensity - dt * 3.2f).coerceAtLeast(0f)
        lightningTimer -= dt
        if (lightningTimer <= 0f) {
            lightningIntensity = 1.0f
            thunderDelay = rnd.nextFloat() * 1.4f + 0.4f
            lightningTimer = rnd.nextFloat() * 14f + 11f
        }
        if (thunderDelay >= 0f) {
            thunderDelay -= dt
            if (thunderDelay < 0f) {
                audio?.triggerThunder()
            }
        }
    }

    private fun updatePlayer(dt: Float) {
        if (hidden || downed) {
            sprinting = false
            headBobOffset *= 0.9f
            currentFov += (62f - currentFov) * dt * 6f
            return
        }

        val mx = moveInputX.coerceIn(-1f, 1f)
        val my = moveInputY.coerceIn(-1f, 1f)
        val mag = sqrt(mx * mx + my * my)
        val moving = mag > 0.08f

        // Exhaustion: after running out, stamina must recover before sprinting again
        if (stamina <= 1f) exhausted = true else if (stamina >= 25f) exhausted = false
        sprinting = sprintHeld && moving && !crouching && !exhausted
        val baseSpeed = when {
            crouching -> 2.15f
            sprinting -> 6.35f
            else -> 3.85f
        }

        // Stamina drain / recovery
        if (sprinting) {
            stamina = (stamina - dt * 21f).coerceAtLeast(0f)
            if (stamina <= 1f) sprintHeld = false
        } else {
            val regen = if (moving) 11f else 22f
            stamina = (stamina + dt * regen).coerceAtMost(100f)
        }

        // Flashlight battery drain
        if (flashlightOn) {
            battery = (battery - dt * 0.48f * difficulty.batteryDrainMult).coerceAtLeast(0f)
            if (battery <= 0.1f) {
                flashlightOn = false
                audio?.triggerFlashlightClick()
                showToast("Baterai senter habis!")
            }
        }

        // Forward/right XZ basis from yaw (0 deg = +Z, 180 deg = -Z)
        val rad = playerYaw * PI.toFloat() / 180f
        val forwardX = sin(rad)
        val forwardZ = cos(rad)
        val rightX = -cos(rad)
        val rightZ = sin(rad)

        val moveForward = my
        val moveRight = mx
        val norm = if (mag > 1f) 1f / mag else 1f
        val vx = (forwardX * moveForward + rightX * moveRight) * norm * baseSpeed
        val vz = (forwardZ * moveForward + rightZ * moveRight) * norm * baseSpeed

        val (nx, nz) = WorldMap.resolveCollision(
            playerX, playerY, playerZ,
            playerX + vx * dt, playerZ + vz * dt,
            WorldMap.PLAYER_RADIUS,
            tunnelGateUnlocked
        )
        playerX = nx
        playerZ = nz

        // Jump & Gravity + Ramp/2nd floor height tracking
        val floorY = WorldMap.getFloorHeight(playerX, playerZ, playerY)
        if (jumpRequested && onGround) {
            verticalVel = 5.4f
            onGround = false
        }
        jumpRequested = false

        verticalVel -= 14.5f * dt
        playerY += verticalVel * dt
        if (playerY <= floorY) {
            playerY = floorY
            verticalVel = 0f
            onGround = true
        }

        // Head-bob & FOV sprint juice
        if (moving && onGround) {
            val bobRate = if (sprinting) 12.5f else if (crouching) 5.5f else 8.5f
            val bobAmp = if (sprinting) 0.085f else if (crouching) 0.025f else 0.045f
            headBobOffset = sin(worldTime * bobRate) * bobAmp
            stepAccum += dt * (if (sprinting) 2.6f else if (crouching) 0.9f else 1.5f)
            if (stepAccum >= 1f) {
                stepAccum = 0f
                val loudness = if (sprinting) 0.95f else if (crouching) 0.2f else 0.5f
                audio?.triggerFootstep(loudness)
                notifyNoise(playerX, playerZ, if (sprinting) 24f else if (crouching) 3.5f else 9.5f)
            }
        } else {
            headBobOffset *= 0.85f
        }

        val targetFov = if (sprinting) 75f else if (crouching) 64f else 68f
        currentFov += (targetFov - currentFov) * dt * 6f

        val zone = WorldMap.getZoneAt(playerX, playerZ)
        if (zone != currentZone) {
            currentZone = zone
            if (visitedZones.add(zone)) {
                showToast("Memasuki: ${zone.displayName}")
            }
        }
    }

    private fun updateInteractionPrompt() {
        if (hidden) {
            currentPrompt = InteractionPrompt("Keluar dari Persembunyian", "HIDE_EXIT", currentHidingSpotId ?: "")
            return
        }
        val pPos = Vec3(playerX, playerY, playerZ)

        // Priority 1: Downed multiplayer teammate revive
        val downedMate = remotePlayers.firstOrNull {
            it.downed && it.alive && pPos.distXZ(Vec3(it.x, it.y, it.z)) < 3.0f
        }
        if (downedMate != null) {
            val prog = if (activeReviveTarget == downedMate.uid) activeReviveProgress / 100f else 0f
            currentPrompt = InteractionPrompt("Selamatkan ${downedMate.displayName}", "REVIVE", downedMate.uid, prog)
            return
        }

        // Priority 2: Nearby collectible item
        val nearItem = WorldMap.items.firstOrNull { item ->
            item.id !in collectedIds &&
                abs(item.y - (playerY + 0.9f)) < 2.2f &&
                pPos.distXZ(Vec3(item.x, item.y, item.z)) < 2.6f
        }
        if (nearItem != null) {
            currentPrompt = InteractionPrompt("Ambil ${nearItem.type.displayName}", "ITEM", nearItem.id)
            return
        }

        // Priority 3: Interactive stations (Gate, Generator, Ritual Altar)
        val nearStation = WorldMap.stations.firstOrNull { st ->
            pPos.distXZ(Vec3(st.x, st.y, st.z)) < 3.4f &&
                !(st.kind == StationKind.TUNNEL_GATE && tunnelGateUnlocked) &&
                !(st.kind == StationKind.GENERATOR && generatorOn)
        }
        if (nearStation != null) {
            val lbl = when (nearStation.kind) {
                StationKind.TUNNEL_GATE -> if (inventory.contains(ItemType.HOUSE_KEY)) "Buka Gerbang Terowongan" else "Terkunci: Butuh Kunci"
                StationKind.GENERATOR -> if (inventory.contains(ItemType.GENERATOR_FUSE)) "Pasang Sekering & Nyalakan" else "Genset Mati: Butuh Sekering"
                StationKind.RITUAL_ALTAR -> if (countRelics() >= 3) "Lakukan Ritual Penutup!" else "Altar Ritual (${countRelics()}/3 Jimat)"
            }
            currentPrompt = InteractionPrompt(lbl, nearStation.kind.name, nearStation.id)
            return
        }

        // Priority 4: Hiding spot (check Y level too so 2nd-floor bed works!)
        val nearHide = WorldMap.hidingSpots.firstOrNull {
            abs(it.y - playerY) < 2.1f && pPos.distXZ(Vec3(it.x, it.y, it.z)) < 2.9f
        }
        if (nearHide != null) {
            currentPrompt = InteractionPrompt("Sembunyi: ${nearHide.label}", "HIDE", nearHide.id)
            return
        }

        currentPrompt = null
    }

    private fun notifyNoise(nx: Float, nz: Float, radius: Float) {
        if (isMultiplayer && !isHost) return
        for (m in monsters) {
            if (m.banishTimer > 0f || m.aiState == MonsterAIState.CHASE || m.aiState == MonsterAIState.STUNNED) continue
            val d = sqrt((m.x - nx) * (m.x - nx) + (m.z - nz) * (m.z - nz))
            val effectiveHear = (radius + m.type.hearingRange) * 0.55f
            if (d <= effectiveHear) {
                m.aiState = MonsterAIState.INVESTIGATE
                m.targetX = nx
                m.targetZ = nz
                m.searchTimer = 4.5f
            }
        }
    }

    private fun updateMonsters(dt: Float) {
        // Tension rises: each ritual relic found makes monsters 6% faster
        val rage = 1f + countRelics() * 0.06f
        for (m in monsters) {
            m.hitFlash = (m.hitFlash - dt * 3.6f).coerceAtLeast(0f)
            if (m.banishTimer > 0f) {
                m.banishTimer -= dt
                if (m.banishTimer <= 0f) {
                    // Respawn at a distant waypoint with full HP
                    val wp = WorldMap.patrolWaypoints
                        .sortedByDescending { (it.x - playerX) * (it.x - playerX) + (it.z - playerZ) * (it.z - playerZ) }
                        .take(4)
                        .random(rnd)
                    m.x = wp.x
                    m.y = wp.y
                    m.z = wp.z
                    m.hp = m.maxHp
                    m.aiState = MonsterAIState.PATROL
                    m.stuckTimer = 0f
                }
                continue
            }
            m.attackCooldown = (m.attackCooldown - dt).coerceAtLeast(0f)
            if (m.stunTimer > 0f) {
                m.stunTimer -= dt
                m.aiState = MonsterAIState.STUNNED
                if (m.stunTimer <= 0f) {
                    m.aiState = if (hidden) MonsterAIState.SEARCH else MonsterAIState.PATROL
                }
                continue
            }

            val dx = playerX - m.x
            val dz = playerZ - m.z
            val dist = sqrt(dx * dx + dz * dz)

            // Detection checks (respecting hiding spots & flashlight risk!)
            val sightRange = m.type.sightRange * (if (flashlightOn) 1.25f else 0.72f) * (if (crouching) 0.78f else 1.0f)
            val canSeePlayer = !hidden && !downed && dist < sightRange &&
                abs(playerY - m.y) < 3.0f &&
                WorldMap.hasLineOfSight(m.x, m.z, playerX, playerZ, tunnelGateUnlocked)

            if (canSeePlayer) {
                m.aiState = MonsterAIState.CHASE
                m.targetX = playerX
                m.targetZ = playerZ
                m.searchTimer = 5.0f
            } else if (m.aiState == MonsterAIState.CHASE) {
                m.aiState = MonsterAIState.SEARCH
                m.searchTimer = 4.5f
            }

            val speed: Float
            when (m.aiState) {
                MonsterAIState.PATROL -> {
                    speed = m.type.baseSpeed * difficulty.speedMult * rage
                    val wp = WorldMap.patrolWaypoints[m.waypointIndex % WorldMap.patrolWaypoints.size]
                    m.targetX = wp.x
                    m.targetZ = wp.z
                    if (sqrt((m.x - wp.x) * (m.x - wp.x) + (m.z - wp.z) * (m.z - wp.z)) < 2.2f) {
                        m.waypointIndex = (m.waypointIndex + 1 + rnd.nextInt(2)) % WorldMap.patrolWaypoints.size
                    }
                }
                MonsterAIState.INVESTIGATE -> {
                    speed = m.type.baseSpeed * 1.18f * difficulty.speedMult * rage
                    m.searchTimer -= dt
                    if (sqrt((m.x - m.targetX) * (m.x - m.targetX) + (m.z - m.targetZ) * (m.z - m.targetZ)) < 2.0f || m.searchTimer <= 0f) {
                        m.aiState = MonsterAIState.SEARCH
                        m.searchTimer = 3.5f
                    }
                }
                MonsterAIState.CHASE -> {
                    speed = m.type.chaseSpeed * difficulty.speedMult * rage
                    if (dist < 1.95f && m.attackCooldown <= 0f && !hidden && !downed) {
                        m.aiState = MonsterAIState.ATTACK
                        performMonsterAttack(m)
                    }
                }
                MonsterAIState.ATTACK -> {
                    speed = 0f
                    m.aiState = MonsterAIState.STUNNED
                    m.stunTimer = 1.65f
                }
                MonsterAIState.SEARCH -> {
                    speed = m.type.baseSpeed * 0.85f * difficulty.speedMult * rage
                    m.searchTimer -= dt
                    m.yaw += dt * 75f
                    if (m.searchTimer <= 0f) {
                        m.aiState = MonsterAIState.PATROL
                    }
                }
                MonsterAIState.STUNNED -> speed = 0f
            }

            if (speed > 0f) {
                val tx = m.targetX - m.x
                val tz = m.targetZ - m.z
                val td = sqrt(tx * tx + tz * tz)
                if (td > 0.05f) {
                    val stepX = (tx / td) * speed * dt
                    val stepZ = (tz / td) * speed * dt
                    val (nx, nz) = WorldMap.resolveCollision(
                        m.x, m.y, m.z,
                        m.x + stepX, m.z + stepZ,
                        0.55f,
                        tunnelGateUnlocked
                    )
                    val moved = sqrt((nx - m.x) * (nx - m.x) + (nz - m.z) * (nz - m.z))
                    if (moved < speed * dt * 0.22f) {
                        m.stuckTimer += dt
                        // Sidestep perpendicular to target direction to slide around corners & beds
                        val perpX = -tz / td
                        val perpZ = tx / td
                        val sideSign = if ((m.id.hashCode() and 1) == 0) 1f else -1f
                        val (sx, sz) = WorldMap.resolveCollision(
                            nx, m.y, nz,
                            nx + perpX * speed * dt * sideSign,
                            nz + perpZ * speed * dt * sideSign,
                            0.55f,
                            tunnelGateUnlocked
                        )
                        m.x = sx
                        m.z = sz
                        if (m.stuckTimer > 1.2f && m.aiState != MonsterAIState.CHASE) {
                            m.waypointIndex = (m.waypointIndex + 1 + rnd.nextInt(3)) % WorldMap.patrolWaypoints.size
                            m.stuckTimer = 0f
                        }
                    } else {
                        m.stuckTimer = 0f
                        m.x = nx
                        m.z = nz
                    }
                    val targetYaw = atan2(tx, tz) * 180f / PI.toFloat()
                    var diffYaw = (targetYaw - m.yaw) % 360f
                    if (diffYaw > 180f) diffYaw -= 360f
                    if (diffYaw < -180f) diffYaw += 360f
                    m.yaw += diffYaw * (dt * 7.5f).coerceAtMost(1f)
                    m.animTime += dt * speed * 1.9f
                }
            }
            m.y = WorldMap.getFloorHeight(m.x, m.z, m.y)
        }
    }

    private fun performMonsterAttack(m: MonsterState) {
        m.attackCooldown = 2.6f
        val dmg = (m.type.damage * difficulty.damageMult).toInt()
        hp = (hp - dmg).coerceAtLeast(0f)
        // Restrained thrilling jump-scare flash + brief knockback + audio sting
        jumpScareFlash = 0.88f
        damageFlash = 1.0f
        screenShake = 1.0f
        audio?.triggerJumpScare()

        // Slight jolt turning camera toward the monster so it feels shocking
        val angleToMonster = atan2(m.x - playerX, m.z - playerZ) * 180f / PI.toFloat()
        playerYaw = angleToMonster

        // Push player slightly away for fair chase recovery
        val pushX = (playerX - m.x)
        val pushZ = (playerZ - m.z)
        val pd = sqrt(pushX * pushX + pushZ * pushZ).coerceAtLeast(0.1f)
        val (rx, rz) = WorldMap.resolveCollision(
            playerX, playerY, playerZ,
            playerX + (pushX / pd) * 2.2f,
            playerZ + (pushZ / pd) * 2.2f,
            WorldMap.PLAYER_RADIUS,
            tunnelGateUnlocked
        )
        playerX = rx
        playerZ = rz

        if (hp <= 0f) {
            if (isMultiplayer && remotePlayers.any { it.alive && !it.downed }) {
                downed = true
                bleedOutTimer = 60f
                showToast("Kamu terluka parah! Tunggu rekan menyelamatkanmu.")
            } else {
                phase = MatchPhase.DEFEAT
                showToast("${m.type.displayName} menangkapmu!")
            }
        } else {
            showToast("${m.type.displayName} menyerang! Lari!")
        }
    }

    private fun updateSpatialAudio() {
        val closest = monsters.filter { it.banishTimer <= 0f }.minByOrNull {
            sqrt((it.x - playerX) * (it.x - playerX) + (it.z - playerZ) * (it.z - playerZ))
        } ?: run {
            audio?.monsterProximity = 0f
            audio?.monsterGrowlLevel = 0f
            audio?.mood = if (currentZone == MapZone.AREA_RITUAL) MusicMood.RITUAL else MusicMood.EXPLORE
            return
        }

        val dx = closest.x - playerX
        val dz = closest.z - playerZ
        val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
        val prox = (1f - (dist / 28f)).coerceIn(0f, 1f)

        // Relative stereo panning from player right vector
        val rad = playerYaw * PI.toFloat() / 180f
        val rightX = -cos(rad)
        val rightZ = sin(rad)
        val dotRight = (dx / dist) * rightX + (dz / dist) * rightZ

        audio?.monsterProximity = prox
        audio?.monsterPan = dotRight.coerceIn(-1f, 1f)
        audio?.monsterGrowlLevel = if (closest.aiState == MonsterAIState.CHASE) (prox * 1.1f).coerceAtMost(1f) else prox * 0.4f
        audio?.rainIntensity = if (currentZone == MapZone.TEROWONGAN || currentZone == MapZone.RUMAH_SAKIT || currentZone == MapZone.RUMAH_TUA) 0.25f else 0.78f
        audio?.mood = when {
            monsters.any { it.aiState == MonsterAIState.CHASE } -> MusicMood.CHASE
            currentZone == MapZone.AREA_RITUAL -> MusicMood.RITUAL
            prox > 0.35f -> MusicMood.TENSION
            else -> MusicMood.EXPLORE
        }
    }

    fun countRelics(): Int = listOf(ItemType.RELIC_BLOOD, ItemType.RELIC_BONE, ItemType.RELIC_ASH)
        .count { it in inventory || itemCollectedId(it) in collectedIds }

    private fun itemCollectedId(type: ItemType): String =
        WorldMap.items.firstOrNull { it.type == type }?.id ?: ""

    private fun countLore(): Int = listOf(ItemType.LORE_DOCTOR, ItemType.LORE_VILLAGE)
        .count { it in inventory || itemCollectedId(it) in collectedIds }

    fun showToast(msg: String) {
        toastMessage = msg
        toastTimer = 2.8f
    }

    fun snapshot(): GameHudSnapshot {
        val activeMonsters = monsters.filter { it.banishTimer <= 0f }
        val nearest = activeMonsters.minOfOrNull {
            sqrt((it.x - playerX) * (it.x - playerX) + (it.z - playerZ) * (it.z - playerZ))
        } ?: 99f
        val activeState = activeMonsters.firstOrNull { it.aiState == MonsterAIState.CHASE }?.aiState
            ?: activeMonsters.firstOrNull()?.aiState ?: MonsterAIState.PATROL
        val focusMonster = if (combatHudTimer > 0f) {
            monsters.firstOrNull { it.id == lastHitMonsterId && it.banishTimer <= 0f }
        } else {
            activeMonsters.minByOrNull { sqrt((it.x - playerX) * (it.x - playerX) + (it.z - playerZ) * (it.z - playerZ)) }
                ?.takeIf { sqrt((it.x - playerX) * (it.x - playerX) + (it.z - playerZ) * (it.z - playerZ)) < 12f }
        }

        val missions = listOf(
            MissionItem("m_key", "Kunci Gerbang Besi (Desa)", inventory.contains(ItemType.HOUSE_KEY) || tunnelGateUnlocked),
            MissionItem("m_fuse", "Sekering Genset (Rumah Sakit)", inventory.contains(ItemType.GENERATOR_FUSE) || generatorOn),
            MissionItem("m_relics", "Kumpulkan Jimat Ritual (${countRelics()}/3)", countRelics() >= 3),
            MissionItem("m_altar", "Tutup Kutukan di Area Ritual", phase == MatchPhase.VICTORY),
            MissionItem("s_lore", "Sampingan: Temukan Catatan (${countLore()}/2)", countLore() >= 2, isSide = true)
        )

        return GameHudSnapshot(
            phase = phase,
            hp = hp.toInt(),
            stamina = stamina.toInt(),
            battery = battery.toInt(),
            flashlightOn = flashlightOn,
            crouching = crouching,
            sprinting = sprinting,
            hidden = hidden,
            downed = downed,
            bleedOutSec = bleedOutTimer.toInt(),
            zoneName = currentZone.displayName,
            elapsedSec = worldTime.toInt(),
            monsterState = activeState,
            nearestMonsterDist = nearest,
            jumpScareFlash = jumpScareFlash,
            damageFlash = damageFlash,
            toastMessage = toastMessage,
            prompt = currentPrompt,
            inventory = inventory.toList(),
            missions = missions,
            relicsCollected = countRelics(),
            tunnelGateUnlocked = tunnelGateUnlocked,
            generatorOn = generatorOn,
            loreFound = countLore(),
            revivesDone = revivesDone,
            zonesVisitedCount = visitedZones.size,
            remotePlayers = remotePlayers,
            playerX = playerX,
            playerY = playerY,
            playerZ = playerZ,
            playerYaw = playerYaw,
            hidingType = currentHidingType,
            equippedWeapon = equippedWeapon,
            unlockedWeapons = WeaponType.entries.filter { it in unlockedWeapons },
            weaponSwingProgress = (1f - (weaponSwingTimer / 0.36f)).coerceIn(0f, 1f).let { if (weaponSwingTimer > 0f) it else 0f },
            weaponBlastFlash = weaponBlastFlash,
            hitConfirmFlash = hitConfirmFlash,
            nearestMonsterHp = focusMonster?.hp ?: 0,
            nearestMonsterMaxHp = focusMonster?.maxHp ?: 0,
            nearestMonsterName = focusMonster?.type?.displayName ?: "",
            monstersDefeated = monstersDefeated
        )
    }
}
