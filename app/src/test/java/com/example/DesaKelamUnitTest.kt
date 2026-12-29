package com.example

import com.example.engine.DifficultyMode
import com.example.engine.GameSimulation
import com.example.engine.ItemType
import com.example.engine.MapZone
import com.example.engine.MatchPhase
import com.example.engine.MonsterAIState
import com.example.engine.RemotePlayerRender
import com.example.engine.WorldMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive unit test suite verifying Desa Kelam's 3D world map, physics,
 * player controls, stamina/flashlight, inventory, objectives, monster AI,
 * hiding, multiplayer revive, and win/loss conditions.
 */
class DesaKelamUnitTest {

    @Test
    fun allSixZonesAreProperlyMapped() {
        assertEquals(MapZone.DESA_TERBENGKALAI, WorldMap.getZoneAt(0f, 36f))
        assertEquals(MapZone.HUTAN_GELAP, WorldMap.getZoneAt(-50f, 20f))
        assertEquals(MapZone.RUMAH_TUA, WorldMap.getZoneAt(30f, 22f))
        assertEquals(MapZone.RUMAH_SAKIT, WorldMap.getZoneAt(40f, -15f))
        assertEquals(MapZone.TEROWONGAN, WorldMap.getZoneAt(-28f, -28f))
        assertEquals(MapZone.AREA_RITUAL, WorldMap.getZoneAt(0f, -48f))
    }

    @Test
    fun tunnelGateBlocksUntilUnlocked() {
        val blocked = WorldMap.resolveCollision(
            curX = -28f, curY = 0f, curZ = -14.5f,
            targetX = -28f, targetZ = -18.0f,
            radius = WorldMap.PLAYER_RADIUS,
            tunnelGateUnlocked = false
        )
        assertTrue("Player must be stopped before locked gate (got ${blocked.second})", blocked.second > -15.9f)

        val unlocked = WorldMap.resolveCollision(
            curX = -28f, curY = 0f, curZ = -14.5f,
            targetX = -28f, targetZ = -18.0f,
            radius = WorldMap.PLAYER_RADIUS,
            tunnelGateUnlocked = true
        )
        assertEquals(-18.0f, unlocked.second, 0.01f)
    }

    @Test
    fun oldHouseRampElevatesPlayerToSecondFloor() {
        val baseH = WorldMap.getFloorHeight(22.2f, 14.5f, 0f)
        val midH = WorldMap.getFloorHeight(22.2f, 18.15f, 2.0f)
        val topH = WorldMap.getFloorHeight(22.2f, 21.8f, 3.7f)
        assertTrue(baseH < 0.2f)
        assertTrue(midH in 1.2f..2.6f)
        assertTrue(topH >= 3.5f)
    }

    @Test
    fun playerSprintDrainsStaminaAndFlashlightDrainsBattery() {
        val sim = GameSimulation(isMultiplayer = false, difficulty = DifficultyMode.NORMAL)
        sim.moveInputY = 1f
        sim.sprintHeld = true
        val startZ = sim.playerZ
        val startStamina = sim.stamina
        val startBattery = sim.battery

        repeat(40) { sim.step(0.05f) }

        assertTrue("Player should move north (-Z)", sim.playerZ < startZ - 5f)
        assertTrue("Sprint should drain stamina", sim.stamina < startStamina - 20f)
        assertTrue("Flashlight should drain battery", sim.battery < startBattery)
    }

    @Test
    fun inventoryBatteryAndMedkitRestoreStats() {
        val sim = GameSimulation()
        sim.hp = 40f
        sim.battery = 25f
        sim.inventory.add(ItemType.BATTERY)
        sim.inventory.add(ItemType.MEDKIT)

        assertTrue(sim.useInventoryItem(ItemType.BATTERY))
        assertEquals(80f, sim.battery, 0.1f)
        assertTrue(sim.useInventoryItem(ItemType.MEDKIT))
        assertEquals(95f, sim.hp, 0.1f)
    }

    @Test
    fun hidingPreventsMonsterChaseAndFullRitualTriggersVictory() {
        val sim = GameSimulation()
        // Move near hiding spot in Rumah Tua and enter
        val spot = WorldMap.hidingSpots.first()
        sim.playerX = spot.x - 1f
        sim.playerZ = spot.z
        sim.step(0.016f)
        assertNotNull(sim.currentPrompt)
        assertTrue(sim.triggerInteract())
        assertTrue(sim.hidden)

        // Place monster right beside hiding spot -> must NOT chase hidden player
        val m = sim.monsters.first()
        m.x = spot.x
        m.z = spot.z + 2f
        m.aiState = MonsterAIState.PATROL
        sim.step(0.05f)
        assertFalse(m.aiState == MonsterAIState.CHASE)

        // Exit hiding, equip all 3 relics, stand at ritual altar -> VICTORY!
        assertTrue(sim.triggerInteract())
        assertFalse(sim.hidden)
        sim.inventory.add(ItemType.RELIC_BLOOD)
        sim.inventory.add(ItemType.RELIC_BONE)
        sim.inventory.add(ItemType.RELIC_ASH)
        sim.playerX = 0f
        sim.playerZ = -45.5f
        sim.step(0.016f)
        assertTrue(sim.triggerInteract())
        assertEquals(MatchPhase.VICTORY, sim.phase)
    }

    @Test
    fun multiplayerDownedAndReviveWorkflowWorks() {
        val sim = GameSimulation(isMultiplayer = true, isHost = false)
        sim.remotePlayers = listOf(
            RemotePlayerRender(
                uid = "mate_1",
                displayName = "Rina",
                x = sim.playerX + 1.2f,
                y = 0f,
                z = sim.playerZ,
                yaw = 0f,
                hp = 0,
                crouching = false,
                sprinting = false,
                flashlightOn = false,
                hidden = false,
                downed = true,
                alive = true,
                bleedOutSec = 45,
                voiceActive = false,
                distMeters = 1.2f
            )
        )

        var revivedEvent = false
        sim.onWorldSyncDelta = { if (it.revivedNow && it.reviveTargetUid == "mate_1") revivedEvent = true }

        sim.step(0.016f)
        assertEquals("REVIVE", sim.currentPrompt?.kind)
        // 3 interaction presses complete revive (34% -> 68% -> 100%)
        sim.triggerInteract()
        sim.triggerInteract()
        sim.triggerInteract()
        assertTrue("Revive callback should fire at 100%", revivedEvent)
        assertEquals(1, sim.revivesDone)

        // Receive revive when self is downed
        sim.downed = true
        sim.hp = 0f
        sim.receiveRevive(55)
        assertFalse(sim.downed)
        assertEquals(55f, sim.hp, 0.1f)
    }
}
