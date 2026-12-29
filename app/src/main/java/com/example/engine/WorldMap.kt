package com.example.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class MapZone(val displayName: String, val fogColor: FloatArray, val fogDensity: Float) {
    DESA_TERBENGKALAI("Desa Terbengkalai", floatArrayOf(0.05f, 0.07f, 0.09f), 0.024f),
    HUTAN_GELAP("Hutan Gelap", floatArrayOf(0.03f, 0.06f, 0.055f), 0.031f),
    RUMAH_TUA("Rumah Tua Bertingkat", floatArrayOf(0.06f, 0.05f, 0.045f), 0.026f),
    RUMAH_SAKIT("Rumah Sakit Terbengkalai", floatArrayOf(0.04f, 0.075f, 0.08f), 0.028f),
    TEROWONGAN("Terowongan Bawah Tanah", floatArrayOf(0.025f, 0.03f, 0.035f), 0.036f),
    AREA_RITUAL("Area Ritual Misterius", floatArrayOf(0.09f, 0.03f, 0.035f), 0.026f)
}

enum class TextureId {
    DIRT_GROUND,
    COBBLESTONE,
    FOREST_MOSS,
    WOOD_PLANK,
    OLD_PLASTER,
    HOSPITAL_TILE,
    CONCRETE_DARK,
    OBSIDIAN_RUNE,
    TREE_BARK,
    FOLIAGE,
    RUSTED_IRON,
    FABRIC_BED,
    SURVIVOR_JACKET
}

data class Vec3(val x: Float, val y: Float, val z: Float) {
    fun distXZ(other: Vec3): Float {
        val dx = x - other.x
        val dz = z - other.z
        return sqrt(dx * dx + dz * dz)
    }
}

/** Axis-aligned 3D geometry box used for both rendering and collision/LOS. */
data class WorldBox(
    val id: String,
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
    val texture: TextureId,
    val texScaleU: Float = 1f,
    val texScaleV: Float = 1f,
    val solid: Boolean = true,
    val blocksSight: Boolean = true,
    val tintR: Float = 1f,
    val tintG: Float = 1f,
    val tintB: Float = 1f,
    val emissive: Float = 0f,
    val gateId: String? = null
)

/** Inclined walkable ramp (e.g., staircase inside the Old Two-Story House). */
data class WorldRamp(
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float,
    val startY: Float,
    val endY: Float,
    val axisAlongZ: Boolean = true,
    val texture: TextureId = TextureId.WOOD_PLANK
)

/** Angled visual roof slab (for realistic sloped gable roofs on huts & Rumah Tua). */
data class WorldRoofPanel(
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val texture: TextureId = TextureId.WOOD_PLANK,
    val tintR: Float = 0.52f,
    val tintG: Float = 0.44f,
    val tintB: Float = 0.38f
)

data class PointLightDef(
    val id: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val radius: Float,
    val intensity: Float,
    val flicker: Boolean = false,
    val requiresGenerator: Boolean = false
)

enum class WeaponType(val displayName: String, val damage: Int, val range: Float, val cooldownSec: Float, val staminaCost: Float, val stunSec: Float) {
    MACHETE("Parang Tua", 28, 3.3f, 0.58f, 12f, 1.4f),
    SPEAR("Tombak Besi", 44, 4.4f, 0.72f, 16f, 2.0f),
    SALT_LANTERN("Lentera Suci", 62, 7.8f, 1.15f, 22f, 2.7f)
}

enum class ItemType(val displayName: String, val isKeyItem: Boolean, val description: String) {
    BATTERY("Baterai Senter", false, "Mengisi ulang daya senter (+55%)"),
    MEDKIT("Kotak Medis", false, "Memulihkan luka dan stamina (+55 HP)"),
    HOUSE_KEY("Kunci Gerbang Besi", true, "Membuka gerbang terowongan bawah tanah"),
    GENERATOR_FUSE("Sekering Genset", true, "Menyalakan genset listrik di Desa"),
    RELIC_BLOOD("Jimat Darah", true, "Relik ritual kuno pertama"),
    RELIC_BONE("Jimat Tulang", true, "Relik ritual kuno kedua"),
    RELIC_ASH("Jimat Abu", true, "Relik ritual kuno ketiga"),
    LORE_DOCTOR("Catatan Dokter", false, "Arsip misterius dari Rumah Sakit"),
    LORE_VILLAGE("Lentera Tua", false, "Relik sampingan di Hutan Gelap"),
    WEAPON_SPEAR("Tombak Besi", true, "Senjata jarak jauh kuat & memukul mundur monster"),
    WEAPON_SALT_LANTERN("Lentera Suci", true, "Memancarkan cahaya suci yang membakar monster")
}

data class WorldItem(
    val id: String,
    val type: ItemType,
    val x: Float,
    val y: Float,
    val z: Float,
    val zone: MapZone
)

enum class HidingSpotType { WARDROBE, UNDER_BED }

data class HidingSpot(
    val id: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val exitX: Float,
    val exitZ: Float,
    val label: String,
    val spotType: HidingSpotType = HidingSpotType.WARDROBE,
    val lookYaw: Float = 180f
)

data class InteractableStation(
    val id: String,
    val kind: StationKind,
    val x: Float,
    val y: Float,
    val z: Float,
    val label: String
)

enum class StationKind {
    TUNNEL_GATE,
    GENERATOR,
    RITUAL_ALTAR
}

/**
 * Complete interconnected 160m x 160m 3D world layout with 6 distinct zones:
 * Desa Terbengkalai, Hutan Gelap, Rumah Tua Bertingkat, Rumah Sakit Terbengkalai,
 * Terowongan Bawah Tanah, and Area Ritual Misterius.
 */
object WorldMap {
    const val HALF_SIZE = 74f
    const val PLAYER_RADIUS = 0.48f

    val spawnPoints = listOf(
        Vec3(0f, 0f, 44f),
        Vec3(-3.5f, 0f, 45f),
        Vec3(3.5f, 0f, 45f),
        Vec3(0f, 0f, 48f)
    )

    val boxes: List<WorldBox>
    val ramps: List<WorldRamp>
    val roofPanels: List<WorldRoofPanel>
    val lights: List<PointLightDef>
    val items: List<WorldItem>
    val hidingSpots: List<HidingSpot>
    val stations: List<InteractableStation>
    val treeTrunks: List<Vec3>
    val patrolWaypoints: List<Vec3>

    init {
        val b = mutableListOf<WorldBox>()
        val r = mutableListOf<WorldRamp>()
        val rp = mutableListOf<WorldRoofPanel>()
        val l = mutableListOf<PointLightDef>()
        val t = mutableListOf<Vec3>()

        fun addWall(
            id: String,
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            tex: TextureId,
            uScale: Float = 0.4f,
            vScale: Float = 0.4f,
            solid: Boolean = true,
            blocksSight: Boolean = true,
            rTint: Float = 1f, gTint: Float = 1f, bTint: Float = 1f,
            emissive: Float = 0f,
            gateId: String? = null
        ) {
            val sx = max(1f, (x2 - x1) * uScale)
            val sy = max(1f, (y2 - y1) * vScale)
            b.add(
                WorldBox(
                    id = id,
                    minX = min(x1, x2), minY = min(y1, y2), minZ = min(z1, z2),
                    maxX = max(x1, x2), maxY = max(y1, y2), maxZ = max(z1, z2),
                    texture = tex,
                    texScaleU = sx,
                    texScaleV = sy,
                    solid = solid,
                    blocksSight = blocksSight,
                    tintR = rTint, tintG = gTint, tintB = bTint,
                    emissive = emissive,
                    gateId = gateId
                )
            )
        }

        // --- GROUND ZONES (visual non-blocking slabs) ---
        addWall("g_base", -80f, -0.4f, -80f, 80f, 0f, 80f, TextureId.FOREST_MOSS, 0.25f, 0.25f, solid = false, blocksSight = false)
        // Main cobblestone road from Village south spawn northwards
        addWall("g_road_main", -3.8f, 0.01f, 6f, 3.8f, 0.05f, 54f, TextureId.COBBLESTONE, 0.45f, 0.45f, solid = false, blocksSight = false)
        // Village central square
        addWall("g_square", -13f, 0.02f, 18f, 13f, 0.06f, 38f, TextureId.DIRT_GROUND, 0.35f, 0.35f, solid = false, blocksSight = false)
        // Side path to Rumah Tua (east)
        addWall("g_road_house", 3.5f, 0.02f, 22f, 24f, 0.06f, 27f, TextureId.COBBLESTONE, 0.45f, 0.45f, solid = false, blocksSight = false)
        // Path north-east to Hospital
        addWall("g_road_hosp", 3.5f, 0.02f, -12f, 26f, 0.06f, -6f, TextureId.COBBLESTONE, 0.4f, 0.4f, solid = false, blocksSight = false)
        addWall("g_road_conn", -2.5f, 0.02f, -20f, 2.5f, 0.06f, 18f, TextureId.DIRT_GROUND, 0.35f, 0.35f, solid = false, blocksSight = false)
        // Path north-west to Tunnel
        addWall("g_road_tunnel", -28f, 0.02f, -16f, -2.5f, 0.06f, -10f, TextureId.COBBLESTONE, 0.4f, 0.4f, solid = false, blocksSight = false)
        // Ritual Circle Floor
        addWall("g_ritual_floor", -16f, 0.03f, -62f, 16f, 0.08f, -34f, TextureId.OBSIDIAN_RUNE, 0.25f, 0.25f, solid = false, blocksSight = false)

        // --- PERIMETER BOUNDARY FENCES / CLIFFS ---
        addWall("b_north", -76f, 0f, -76f, 76f, 7f, -74f, TextureId.CONCRETE_DARK, 0.2f, 0.4f)
        addWall("b_south", -76f, 0f, 74f, 76f, 7f, 76f, TextureId.CONCRETE_DARK, 0.2f, 0.4f)
        addWall("b_west", -76f, 0f, -76f, -74f, 7f, 76f, TextureId.CONCRETE_DARK, 0.2f, 0.4f)
        addWall("b_east", 74f, 0f, -76f, 76f, 7f, 76f, TextureId.CONCRETE_DARK, 0.2f, 0.4f)

        fun addBed(
            id: String,
            cx: Float,
            floorY: Float,
            cz: Float,
            alongX: Boolean,
            frameTex: TextureId = TextureId.WOOD_PLANK,
            blanketR: Float = 0.56f,
            blanketG: Float = 0.24f,
            blanketB: Float = 0.24f
        ) {
            val len = 2.4f
            val wid = 1.25f
            val hx = if (alongX) len * 0.5f else wid * 0.5f
            val hz = if (alongX) wid * 0.5f else len * 0.5f
            val legW = 0.08f
            val legTop = floorY + 0.68f
            // 4 thin legs leaving hollow underneath clearance (y: floorY..floorY+0.68)
            addWall("${id}_leg1", cx - hx, floorY, cz - hz, cx - hx + legW, legTop, cz - hz + legW, frameTex, blocksSight = false)
            addWall("${id}_leg2", cx + hx - legW, floorY, cz - hz, cx + hx, legTop, cz - hz + legW, frameTex, blocksSight = false)
            addWall("${id}_leg3", cx - hx, floorY, cz + hz - legW, cx - hx + legW, legTop, cz + hz, frameTex, blocksSight = false)
            addWall("${id}_leg4", cx + hx - legW, floorY, cz + hz - legW, cx + hx, legTop, cz + hz, frameTex, blocksSight = false)
            // Elevated bed frame & mattress (non-blocking under-bed space so camera can see out clearly)
            addWall("${id}_frame", cx - hx, legTop, cz - hz, cx + hx, legTop + 0.09f, cz + hz, frameTex, blocksSight = false, rTint = 0.62f, gTint = 0.52f, bTint = 0.44f)
            addWall("${id}_mattress", cx - hx + 0.05f, legTop + 0.09f, cz - hz + 0.05f, cx + hx - 0.05f, legTop + 0.28f, cz + hz - 0.05f, TextureId.FABRIC_BED, blocksSight = false, rTint = 0.92f, gTint = 0.90f, bTint = 0.85f)
            // Blanket over lower half
            if (alongX) {
                addWall("${id}_blanket", cx - 0.1f, legTop + 0.28f, cz - hz + 0.04f, cx + hx - 0.04f, legTop + 0.34f, cz + hz - 0.04f, TextureId.FABRIC_BED, solid = false, blocksSight = false, rTint = blanketR, gTint = blanketG, bTint = blanketB)
                // Headboard & pillow at -X side
                addWall("${id}_head", cx - hx, legTop + 0.09f, cz - hz, cx - hx + 0.09f, legTop + 0.85f, cz + hz, frameTex, blocksSight = false, rTint = 0.52f, gTint = 0.42f, bTint = 0.36f)
                addWall("${id}_pillow", cx - hx + 0.18f, legTop + 0.28f, cz - 0.38f, cx - hx + 0.64f, legTop + 0.41f, cz + 0.38f, TextureId.FABRIC_BED, solid = false, blocksSight = false, rTint = 0.95f, gTint = 0.94f, bTint = 0.90f)
            } else {
                addWall("${id}_blanket", cx - hx + 0.04f, legTop + 0.28f, cz - 0.1f, cx + hx - 0.04f, legTop + 0.34f, cz + hz - 0.04f, TextureId.FABRIC_BED, solid = false, blocksSight = false, rTint = blanketR, gTint = blanketG, bTint = blanketB)
                // Headboard & pillow at -Z side
                addWall("${id}_head", cx - hx, legTop + 0.09f, cz - hz, cx + hx, legTop + 0.85f, cz - hz + 0.09f, frameTex, blocksSight = false, rTint = 0.52f, gTint = 0.42f, bTint = 0.36f)
                addWall("${id}_pillow", cx - 0.38f, legTop + 0.28f, cz - hz + 0.18f, cx + 0.38f, legTop + 0.41f, cz - hz + 0.64f, TextureId.FABRIC_BED, solid = false, blocksSight = false, rTint = 0.95f, gTint = 0.94f, bTint = 0.90f)
            }
        }

        fun addGableRoof(
            cx: Float,
            baseY: Float,
            cz: Float,
            widthX: Float,
            depthZ: Float,
            ridgeHeight: Float,
            alongZ: Boolean,
            tex: TextureId = TextureId.WOOD_PLANK,
            rTint: Float = 0.48f,
            gTint: Float = 0.39f,
            bTint: Float = 0.33f
        ) {
            if (alongZ) {
                val halfSpan = widthX * 0.5f
                val slopeLen = sqrt(halfSpan * halfSpan + ridgeHeight * ridgeHeight) + 0.55f
                val angleDeg = kotlin.math.atan2(ridgeHeight, halfSpan) * 180f / kotlin.math.PI.toFloat()
                rp.add(WorldRoofPanel(cx - halfSpan * 0.5f, baseY + ridgeHeight * 0.5f, cz, slopeLen, 0.24f, depthZ, 0f, 0f, angleDeg, tex, rTint, gTint, bTint))
                rp.add(WorldRoofPanel(cx + halfSpan * 0.5f, baseY + ridgeHeight * 0.5f, cz, slopeLen, 0.24f, depthZ, 0f, 0f, -angleDeg, tex, rTint * 0.94f, gTint * 0.94f, bTint * 0.94f))
                // Ridge cap beam
                rp.add(WorldRoofPanel(cx, baseY + ridgeHeight + 0.12f, cz, 0.36f, 0.28f, depthZ + 0.2f, 0f, 0f, 0f, TextureId.TREE_BARK, rTint * 0.7f, gTint * 0.7f, bTint * 0.7f))
            } else {
                val halfSpan = depthZ * 0.5f
                val slopeLen = sqrt(halfSpan * halfSpan + ridgeHeight * ridgeHeight) + 0.55f
                val angleDeg = kotlin.math.atan2(ridgeHeight, halfSpan) * 180f / kotlin.math.PI.toFloat()
                rp.add(WorldRoofPanel(cx, baseY + ridgeHeight * 0.5f, cz - halfSpan * 0.5f, widthX, 0.24f, slopeLen, 0f, -angleDeg, 0f, tex, rTint, gTint, bTint))
                rp.add(WorldRoofPanel(cx, baseY + ridgeHeight * 0.5f, cz + halfSpan * 0.5f, widthX, 0.24f, slopeLen, 0f, angleDeg, 0f, tex, rTint * 0.94f, gTint * 0.94f, bTint * 0.94f))
                rp.add(WorldRoofPanel(cx, baseY + ridgeHeight + 0.12f, cz, widthX + 0.2f, 0.28f, 0.36f, 0f, 0f, 0f, TextureId.TREE_BARK, rTint * 0.7f, gTint * 0.7f, bTint * 0.7f))
            }
        }

        fun addFramedWindow(id: String, cx: Float, cy: Float, cz: Float, alongX: Boolean, width: Float = 1.6f, height: Float = 1.3f, warmGlow: Boolean = false) {
            val glassR = if (warmGlow) 0.52f else 0.14f
            val glassG = if (warmGlow) 0.38f else 0.18f
            val glassB = if (warmGlow) 0.20f else 0.24f
            val glassEmissive = if (warmGlow) 0.45f else 0.04f
            if (alongX) {
                addWall("${id}_glass", cx - width * 0.5f, cy - height * 0.5f, cz - 0.06f, cx + width * 0.5f, cy + height * 0.5f, cz + 0.06f, TextureId.OLD_PLASTER, solid = false, blocksSight = false, rTint = glassR, gTint = glassG, bTint = glassB, emissive = glassEmissive)
                addWall("${id}_sill", cx - width * 0.56f, cy - height * 0.58f, cz - 0.14f, cx + width * 0.56f, cy - height * 0.46f, cz + 0.14f, TextureId.TREE_BARK, solid = false, blocksSight = false)
                addWall("${id}_top", cx - width * 0.56f, cy + height * 0.46f, cz - 0.12f, cx + width * 0.56f, cy + height * 0.56f, cz + 0.12f, TextureId.TREE_BARK, solid = false, blocksSight = false)
                addWall("${id}_bar_v", cx - 0.05f, cy - height * 0.5f, cz - 0.09f, cx + 0.05f, cy + height * 0.5f, cz + 0.09f, TextureId.TREE_BARK, solid = false, blocksSight = false)
                addWall("${id}_bar_h", cx - width * 0.5f, cy - 0.05f, cz - 0.09f, cx + width * 0.5f, cy + 0.05f, cz + 0.09f, TextureId.TREE_BARK, solid = false, blocksSight = false)
            } else {
                addWall("${id}_glass", cx - 0.06f, cy - height * 0.5f, cz - width * 0.5f, cx + 0.06f, cy + height * 0.5f, cz + width * 0.5f, TextureId.OLD_PLASTER, solid = false, blocksSight = false, rTint = glassR, gTint = glassG, bTint = glassB, emissive = glassEmissive)
                addWall("${id}_sill", cx - 0.14f, cy - height * 0.58f, cz - width * 0.56f, cx + 0.14f, cy - height * 0.46f, cz + width * 0.56f, TextureId.TREE_BARK, solid = false, blocksSight = false)
                addWall("${id}_top", cx - 0.12f, cy + height * 0.46f, cz - width * 0.56f, cx + 0.12f, cy + height * 0.56f, cz + width * 0.56f, TextureId.TREE_BARK, solid = false, blocksSight = false)
                addWall("${id}_bar_v", cx - 0.09f, cy - height * 0.5f, cz - 0.05f, cx + 0.09f, cy + height * 0.5f, cz + 0.05f, TextureId.TREE_BARK, solid = false, blocksSight = false)
                addWall("${id}_bar_h", cx - 0.09f, cy - 0.05f, cz - width * 0.5f, cx + 0.09f, cy + 0.05f, cz + width * 0.5f, TextureId.TREE_BARK, solid = false, blocksSight = false)
            }
        }

        // --- ZONE 1: DESA TERBENGKALAI (center-south) ---
        // Village central well
        addWall("well_n", -1.6f, 0f, 26.4f, 1.6f, 1.25f, 27f, TextureId.COBBLESTONE)
        addWall("well_s", -1.6f, 0f, 29f, 1.6f, 1.25f, 29.6f, TextureId.COBBLESTONE)
        addWall("well_w", -1.6f, 0f, 27f, -1.0f, 1.25f, 29f, TextureId.COBBLESTONE)
        addWall("well_e", 1.0f, 0f, 27f, 1.6f, 1.25f, 29f, TextureId.COBBLESTONE)
        addWall("well_p1", -1.5f, 1.25f, 26.5f, -1.3f, 3.0f, 26.7f, TextureId.WOOD_PLANK)
        addWall("well_p2", 1.3f, 1.25f, 26.5f, 1.5f, 3.0f, 26.7f, TextureId.WOOD_PLANK)
        addGableRoof(0f, 2.95f, 28.0f, 3.8f, 4.0f, 0.95f, alongZ = true, rTint = 0.50f, gTint = 0.42f, bTint = 0.35f)

        // Small Abandoned Hut A (west of square) with wooden floor, door trim, windows, interior lamp, & sloped gable roof
        addWall("hutA_floor", -18.5f, 0.02f, 23.5f, -10.8f, 0.08f, 31.5f, TextureId.WOOD_PLANK, solid = false, blocksSight = false, rTint = 0.85f, gTint = 0.78f, bTint = 0.72f)
        addWall("hutA_step", -10.5f, 0.0f, 26.2f, -9.8f, 0.14f, 29.1f, TextureId.COBBLESTONE, solid = false, blocksSight = false)
        addWall("hutA_w", -19f, 0f, 23f, -18.3f, 4.0f, 32f, TextureId.WOOD_PLANK)
        addWall("hutA_n", -19f, 0f, 23f, -10.5f, 4.0f, 23.7f, TextureId.WOOD_PLANK)
        addWall("hutA_s", -19f, 0f, 31.3f, -10.5f, 4.0f, 32f, TextureId.WOOD_PLANK)
        addWall("hutA_e1", -11.2f, 0f, 23f, -10.5f, 4.0f, 26.3f, TextureId.WOOD_PLANK)
        addWall("hutA_e2", -11.2f, 0f, 29.0f, -10.5f, 4.0f, 32f, TextureId.WOOD_PLANK)
        addWall("hutA_lintel", -11.2f, 2.9f, 26.3f, -10.5f, 4.0f, 29.0f, TextureId.WOOD_PLANK)
        // Corner timber beams & doorway frame
        addWall("hutA_c1", -19.15f, 0f, 22.85f, -18.7f, 4.05f, 23.3f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutA_c2", -10.8f, 0f, 22.85f, -10.35f, 4.05f, 23.3f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutA_c3", -19.15f, 0f, 31.7f, -18.7f, 4.05f, 32.15f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutA_c4", -10.8f, 0f, 31.7f, -10.35f, 4.05f, 32.15f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutA_dpost1", -11.28f, 0f, 26.18f, -10.42f, 2.98f, 26.42f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutA_dpost2", -11.28f, 0f, 28.88f, -10.42f, 2.98f, 29.12f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutA_awning", -10.6f, 2.92f, 25.8f, -9.5f, 3.10f, 29.5f, TextureId.WOOD_PLANK, solid = false, blocksSight = false, rTint = 0.48f, gTint = 0.40f, bTint = 0.34f)
        // Framed windows & sloped roof + interior lamp
        addFramedWindow("hutA_win_e1", -10.46f, 1.95f, 24.9f, alongX = false, warmGlow = true)
        addFramedWindow("hutA_win_e2", -10.46f, 1.95f, 30.4f, alongX = false)
        addFramedWindow("hutA_win_s", -14.8f, 1.95f, 32.04f, alongX = true, warmGlow = true)
        addWall("hutA_gable_f", -17.6f, 4.0f, 23.15f, -11.9f, 5.15f, 23.6f, TextureId.WOOD_PLANK, rTint = 0.72f, gTint = 0.64f, bTint = 0.56f)
        addWall("hutA_gable_b", -17.6f, 4.0f, 31.4f, -11.9f, 5.15f, 31.85f, TextureId.WOOD_PLANK, rTint = 0.72f, gTint = 0.64f, bTint = 0.56f)
        addGableRoof(-14.75f, 3.95f, 27.5f, 9.6f, 10.4f, 2.25f, alongZ = true, rTint = 0.50f, gTint = 0.38f, bTint = 0.30f)
        addBed("bed_hutA", -16.6f, 0.08f, 25.2f, alongX = true, blanketR = 0.50f, blanketG = 0.30f, blanketB = 0.25f)
        addWall("hutA_lamp", -14.7f, 2.8f, 27.3f, -14.4f, 3.15f, 27.6f, TextureId.OLD_PLASTER, solid = false, blocksSight = false, rTint = 1f, gTint = 0.80f, bTint = 0.42f, emissive = 1.6f)
        l.add(PointLightDef("hutA_l1", -14.55f, 2.85f, 27.45f, 1.0f, 0.65f, 0.32f, 12f, 1.15f, flicker = true))

        // Small Abandoned Hut B (south-east of square) with floor, door trim, windows, interior lamp, & sloped gable roof
        addWall("hutB_floor", 10.3f, 0.02f, 34.4f, 17.6f, 0.08f, 42.6f, TextureId.WOOD_PLANK, solid = false, blocksSight = false, rTint = 0.82f, gTint = 0.75f, bTint = 0.68f)
        addWall("hutB_step", 9.3f, 0.0f, 37.3f, 10.0f, 0.14f, 40.2f, TextureId.COBBLESTONE, solid = false, blocksSight = false)
        addWall("hutB_e", 17.3f, 0f, 34f, 18f, 3.9f, 43f, TextureId.OLD_PLASTER)
        addWall("hutB_n", 10f, 0f, 34f, 18f, 3.9f, 34.7f, TextureId.OLD_PLASTER)
        addWall("hutB_s", 10f, 0f, 42.3f, 18f, 3.9f, 43f, TextureId.OLD_PLASTER)
        addWall("hutB_w1", 10f, 0f, 34f, 10.7f, 3.9f, 37.4f, TextureId.OLD_PLASTER)
        addWall("hutB_w2", 10f, 0f, 40.1f, 10.7f, 3.9f, 43f, TextureId.OLD_PLASTER)
        addWall("hutB_lintel", 10f, 2.85f, 37.4f, 10.7f, 3.9f, 40.1f, TextureId.OLD_PLASTER)
        addWall("hutB_c1", 9.85f, 0f, 33.85f, 10.3f, 3.95f, 34.3f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutB_c2", 17.7f, 0f, 33.85f, 18.15f, 3.95f, 34.3f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutB_c3", 9.85f, 0f, 42.7f, 10.3f, 3.95f, 43.15f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutB_c4", 17.7f, 0f, 42.7f, 18.15f, 3.95f, 43.15f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutB_dpost1", 9.92f, 0f, 37.28f, 10.78f, 2.94f, 37.52f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutB_dpost2", 9.92f, 0f, 39.98f, 10.78f, 2.94f, 40.22f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("hutB_awning", 9.0f, 2.86f, 36.9f, 10.1f, 3.04f, 40.6f, TextureId.WOOD_PLANK, solid = false, blocksSight = false, rTint = 0.46f, gTint = 0.39f, bTint = 0.32f)
        addFramedWindow("hutB_win_w1", 9.96f, 1.95f, 36.0f, alongX = false, warmGlow = true)
        addFramedWindow("hutB_win_n", 14.0f, 1.95f, 33.96f, alongX = true)
        addWall("hutB_gable_n", 11.4f, 3.9f, 34.15f, 16.6f, 5.0f, 34.6f, TextureId.OLD_PLASTER, rTint = 0.85f, gTint = 0.82f, bTint = 0.78f)
        addWall("hutB_gable_s", 11.4f, 3.9f, 42.4f, 16.6f, 5.0f, 42.85f, TextureId.OLD_PLASTER, rTint = 0.85f, gTint = 0.82f, bTint = 0.78f)
        addGableRoof(14.0f, 3.85f, 38.5f, 9.2f, 10.4f, 2.15f, alongZ = true, rTint = 0.48f, gTint = 0.36f, bTint = 0.28f)
        addBed("bed_hutB", 15.6f, 0.08f, 40.6f, alongX = true, blanketR = 0.34f, blanketG = 0.42f, blanketB = 0.48f)
        addWall("hutB_lamp", 13.8f, 2.75f, 38.3f, 14.1f, 3.1f, 38.6f, TextureId.OLD_PLASTER, solid = false, blocksSight = false, rTint = 1f, gTint = 0.78f, bTint = 0.40f, emissive = 1.6f)
        l.add(PointLightDef("hutB_l1", 13.95f, 2.8f, 38.45f, 1.0f, 0.62f, 0.30f, 12f, 1.1f, flicker = true))

        // Generator shed & machine
        addWall("gen_body", -7.8f, 0f, 16.5f, -5.6f, 1.55f, 18.1f, TextureId.RUSTED_IRON)
        addWall("gen_beacon", -7.0f, 1.6f, 17.0f, -6.4f, 2.0f, 17.6f, TextureId.OBSIDIAN_RUNE, solid = false, blocksSight = false, rTint = 1f, gTint = 0.5f, bTint = 0.2f, emissive = 1.2f)
        // Village wooden lantern posts
        val lanternPositions = listOf(
            Vec3(-4.6f, 0f, 39f),
            Vec3(4.6f, 0f, 31f),
            Vec3(-4.6f, 0f, 18f),
            Vec3(12f, 0f, 22f),
            Vec3(12f, 0f, -10f)
        )
        lanternPositions.forEachIndexed { idx, p ->
            addWall("post_$idx", p.x - 0.14f, 0f, p.z - 0.14f, p.x + 0.14f, 3.8f, p.z + 0.14f, TextureId.WOOD_PLANK)
            addWall("lamp_$idx", p.x - 0.24f, 3.5f, p.z - 0.24f, p.x + 0.24f, 3.95f, p.z + 0.24f, TextureId.OLD_PLASTER, solid = false, blocksSight = false, rTint = 1f, gTint = 0.8f, bTint = 0.45f, emissive = 1.5f)
            l.add(PointLightDef("lamp_l_$idx", p.x, 3.5f, p.z, 1.0f, 0.72f, 0.36f, 15f, 1.25f, flicker = idx % 2 == 0))
        }
        // Generator spotlight activates when generatorOn
        l.add(PointLightDef("gen_light", -6.7f, 3.2f, 17.3f, 0.9f, 0.95f, 0.75f, 26f, 1.8f, flicker = false, requiresGenerator = true))

        // --- ZONE 3: RUMAH TUA BERTINGKAT (East, x: 24..42, z: 14..32) ---
        // Ground floor wooden planking & stone entrance step
        addWall("house_floor1", 24.4f, 0.02f, 14.4f, 41.6f, 0.08f, 31.6f, TextureId.WOOD_PLANK, solid = false, blocksSight = false, rTint = 0.82f, gTint = 0.74f, bTint = 0.66f)
        addWall("house_step", 23.0f, 0.0f, 22.0f, 24.1f, 0.15f, 25.8f, TextureId.COBBLESTONE, solid = false, blocksSight = false)
        // Second floor slab
        addWall("house_floor2", 24f, 3.3f, 14f, 42f, 3.7f, 32f, TextureId.WOOD_PLANK, solid = true, blocksSight = false)
        // Exterior walls (North, South, East)
        addWall("house_n", 24f, 0f, 14f, 42f, 7.2f, 14.7f, TextureId.OLD_PLASTER, rTint = 0.86f, gTint = 0.80f, bTint = 0.72f)
        addWall("house_s", 24f, 0f, 31.3f, 42f, 7.2f, 32f, TextureId.OLD_PLASTER, rTint = 0.86f, gTint = 0.80f, bTint = 0.72f)
        addWall("house_e", 41.3f, 0f, 14f, 42f, 7.2f, 32f, TextureId.OLD_PLASTER, rTint = 0.86f, gTint = 0.80f, bTint = 0.72f)
        // West wall split cleanly so BOTH 1F entrance AND 2F balcony doorway are completely open and walkable!
        addWall("house_w1", 24f, 0f, 14f, 24.7f, 7.2f, 22.1f, TextureId.WOOD_PLANK)
        addWall("house_w2", 24f, 0f, 25.7f, 24.7f, 7.2f, 32f, TextureId.WOOD_PLANK)
        // Thin mid-floor lintel separating 1F door (y:0..3.1) and 2F balcony door (y:3.7..6.5)
        addWall("house_w_lintel_1f", 24f, 3.1f, 22.1f, 24.7f, 3.7f, 25.7f, TextureId.WOOD_PLANK)
        // Upper lintel above 2F doorway (leaving z:22.1..25.7, y:3.7..6.5 wide OPEN!)
        addWall("house_w_lintel_2f", 24f, 6.5f, 22.1f, 24.7f, 7.2f, 25.7f, TextureId.WOOD_PLANK)
        // Doorframe trims for both 1F and 2F entrances
        addWall("house_d1_n", 23.92f, 0f, 21.98f, 24.78f, 3.18f, 22.24f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_d1_s", 23.92f, 0f, 25.56f, 24.78f, 3.18f, 25.82f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_d2_n", 23.92f, 3.7f, 21.98f, 24.78f, 6.58f, 22.24f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_d2_s", 23.92f, 3.7f, 25.56f, 24.78f, 6.58f, 25.82f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        // Exterior corner pillars & horizontal mid-floor trim band
        addWall("house_trim_sw", 23.82f, 0f, 31.12f, 24.35f, 7.28f, 32.18f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_trim_nw", 23.82f, 0f, 13.82f, 24.35f, 7.28f, 14.88f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_trim_se", 41.65f, 0f, 31.12f, 42.18f, 7.28f, 32.18f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_trim_ne", 41.65f, 0f, 13.82f, 42.18f, 7.28f, 14.88f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_band_w", 23.85f, 3.28f, 13.85f, 24.12f, 3.76f, 32.15f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_band_s", 23.85f, 3.28f, 31.88f, 42.15f, 3.76f, 32.15f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        addWall("house_band_n", 23.85f, 3.28f, 13.85f, 42.15f, 3.76f, 14.12f, TextureId.TREE_BARK, solid = false, blocksSight = false)
        // Framed windows on 1F & 2F (West front, South, North)
        addFramedWindow("house_win_w1f_s", 23.96f, 1.9f, 28.6f, alongX = false, width = 2.0f, height = 1.4f, warmGlow = true)
        addFramedWindow("house_win_w2f_n", 23.96f, 5.4f, 18.2f, alongX = false, width = 2.0f, height = 1.4f, warmGlow = true)
        addFramedWindow("house_win_w2f_s", 23.96f, 5.4f, 28.6f, alongX = false, width = 2.0f, height = 1.4f)
        addFramedWindow("house_win_s1", 30.0f, 1.9f, 32.04f, alongX = true, width = 2.2f, height = 1.4f)
        addFramedWindow("house_win_s2", 36.5f, 5.4f, 32.04f, alongX = true, width = 2.2f, height = 1.4f, warmGlow = true)
        addFramedWindow("house_win_n2", 33.0f, 5.4f, 13.96f, alongX = true, width = 2.2f, height = 1.4f)
        // Interior partition wall on ground floor & 2F archway divider
        addWall("house_div1", 31f, 0f, 14.7f, 31.6f, 3.3f, 23.4f, TextureId.OLD_PLASTER)
        addWall("house_div2", 31f, 3.7f, 25.0f, 31.6f, 7.2f, 31.3f, TextureId.OLD_PLASTER)
        // Walkable exterior-to-2nd-floor timber staircase ramp on north-west porch side
        r.add(
            WorldRamp(
                minX = 20.6f, maxX = 23.9f,
                minZ = 14.5f, maxZ = 21.8f,
                startY = 0f, endY = 3.7f,
                axisAlongZ = true,
                texture = TextureId.WOOD_PLANK
            )
        )
        // Balcony landing deck connecting top of ramp directly into 2nd-floor doorway
        addWall("house_porch_top", 20.5f, 3.3f, 21.8f, 24.7f, 3.7f, 26.2f, TextureId.WOOD_PLANK, solid = true, blocksSight = false)
        // Balcony support pillars grounded at y = 0 (leaving front entrance completely wide open!)
        addWall("house_porch_p1", 20.55f, 0f, 21.8f, 20.95f, 3.3f, 22.2f, TextureId.TREE_BARK)
        addWall("house_porch_p2", 20.55f, 0f, 25.75f, 20.95f, 3.3f, 26.15f, TextureId.TREE_BARK)
        // Upper porch canopy posts + roof + safety railings on OUTER edges only (never blocking doorway!)
        addWall("house_porch_up1", 20.55f, 3.7f, 25.75f, 20.90f, 6.8f, 26.10f, TextureId.TREE_BARK)
        addWall("house_porch_rail_w", 20.52f, 3.7f, 21.9f, 20.76f, 4.75f, 26.15f, TextureId.WOOD_PLANK, rTint = 0.65f, gTint = 0.50f, bTint = 0.36f)
        addWall("house_porch_rail_s", 20.52f, 3.7f, 25.92f, 24.0f, 4.75f, 26.18f, TextureId.WOOD_PLANK, rTint = 0.65f, gTint = 0.50f, bTint = 0.36f)
        rp.add(WorldRoofPanel(22.4f, 7.0f, 24.0f, 4.5f, 0.2f, 5.2f, 0f, 0f, 12f, TextureId.WOOD_PLANK, 0.48f, 0.38f, 0.31f))
        // Sloped gable roof & end gable walls for Rumah Tua
        addWall("house_gable_n", 26.8f, 7.2f, 14.1f, 39.2f, 8.9f, 14.65f, TextureId.WOOD_PLANK, rTint = 0.72f, gTint = 0.62f, bTint = 0.54f)
        addWall("house_gable_s", 26.8f, 7.2f, 31.35f, 39.2f, 8.9f, 31.9f, TextureId.WOOD_PLANK, rTint = 0.72f, gTint = 0.62f, bTint = 0.54f)
        addGableRoof(33.0f, 7.15f, 23.0f, 19.6f, 19.6f, 3.2f, alongZ = true, rTint = 0.46f, gTint = 0.35f, bTint = 0.28f)
        // Warm porch beacon lantern & interior ceiling lamps so entrance & staircase are unmistakable
        addWall("house_porch_lamp", 20.6f, 2.55f, 25.65f, 20.92f, 2.9f, 25.97f, TextureId.OLD_PLASTER, solid = false, blocksSight = false, rTint = 1f, gTint = 0.84f, bTint = 0.44f, emissive = 1.9f)
        l.add(PointLightDef("house_porch_l", 20.7f, 2.7f, 25.5f, 1.0f, 0.74f, 0.36f, 16f, 1.45f, flicker = true))
        l.add(PointLightDef("house_l1", 28f, 2.8f, 23f, 1.0f, 0.60f, 0.30f, 15f, 1.25f, flicker = true))
        l.add(PointLightDef("house_l2", 34f, 6.2f, 23f, 1.0f, 0.54f, 0.26f, 17f, 1.25f, flicker = true))
        // Beds with open hiding space underneath in Rumah Tua ground floor & 2nd floor
        addBed("bed_house_1f", 34.0f, 0.08f, 29.3f, alongX = true, blanketR = 0.58f, blanketG = 0.26f, blanketB = 0.22f)
        addBed("bed_house_2f", 38.2f, 3.7f, 18.0f, alongX = false, blanketR = 0.42f, blanketG = 0.24f, blanketB = 0.34f)
        // Wardrobe hiding cabinet inside Rumah Tua ground floor
        addWall("wardrobe_house", 38.5f, 0.08f, 28.2f, 40.8f, 2.58f, 29.8f, TextureId.WOOD_PLANK, rTint = 0.55f, gTint = 0.38f, bTint = 0.25f)

        // --- ZONE 4: RUMAH SAKIT TERBENGKALAI (North-East, x: 24..54, z: -30..-2) ---
        addWall("hosp_floor", 24f, 0.02f, -30f, 54f, 0.08f, -2f, TextureId.HOSPITAL_TILE, 0.4f, 0.4f, solid = false, blocksSight = false)
        addWall("hosp_roof", 23.5f, 4.8f, -30.5f, 54.5f, 5.4f, -1.5f, TextureId.CONCRETE_DARK)
        addWall("hosp_n", 24f, 0f, -30f, 54f, 4.8f, -29.2f, TextureId.OLD_PLASTER, rTint = 0.85f, gTint = 0.92f, bTint = 0.9f)
        addWall("hosp_s", 24f, 0f, -2.8f, 54f, 4.8f, -2f, TextureId.OLD_PLASTER, rTint = 0.85f, gTint = 0.92f, bTint = 0.9f)
        addWall("hosp_e", 53.2f, 0f, -30f, 54f, 4.8f, -2f, TextureId.OLD_PLASTER, rTint = 0.85f, gTint = 0.92f, bTint = 0.9f)
        // West entrance with wide doorway (z: -12..-7)
        addWall("hosp_w1", 24f, 0f, -30f, 24.8f, 4.8f, -12.5f, TextureId.OLD_PLASTER, rTint = 0.85f, gTint = 0.92f, bTint = 0.9f)
        addWall("hosp_w2", 24f, 0f, -6.5f, 24.8f, 4.8f, -2f, TextureId.OLD_PLASTER, rTint = 0.85f, gTint = 0.92f, bTint = 0.9f)
        // Interior corridor walls creating rooms
        addWall("hosp_cor1", 34f, 0f, -29.2f, 34.6f, 4.8f, -16f, TextureId.HOSPITAL_TILE)
        addWall("hosp_cor2", 34f, 0f, -11f, 34.6f, 4.8f, -2.8f, TextureId.HOSPITAL_TILE)
        addWall("hosp_cor3", 44f, 0f, -24f, 44.6f, 4.8f, -12f, TextureId.HOSPITAL_TILE)
        // Hospital beds with hollow hiding space underneath
        addBed("bed_hosp1", 30.2f, 0f, -24.4f, alongX = true, frameTex = TextureId.RUSTED_IRON, blanketR = 0.44f, blanketG = 0.62f, blanketB = 0.64f)
        addBed("bed_hosp2", 39.2f, 0f, -24.4f, alongX = true, frameTex = TextureId.RUSTED_IRON, blanketR = 0.44f, blanketG = 0.62f, blanketB = 0.64f)
        addBed("bed_hosp3", 48.2f, 0f, -8.4f, alongX = true, frameTex = TextureId.RUSTED_IRON, blanketR = 0.48f, blanketG = 0.58f, blanketB = 0.58f)
        // Flickering cold fluorescent hospital lights
        l.add(PointLightDef("hosp_l1", 29f, 4.2f, -10f, 0.55f, 0.92f, 0.88f, 18f, 1.35f, flicker = true))
        l.add(PointLightDef("hosp_l2", 42f, 4.2f, -14f, 0.52f, 0.85f, 0.82f, 18f, 1.25f, flicker = true))
        l.add(PointLightDef("hosp_l3", 49f, 4.2f, -24f, 0.8f, 0.35f, 0.35f, 14f, 1.0f, flicker = true))
        addWall("wardrobe_hosp", 49.5f, 0f, -28.6f, 52.0f, 2.5f, -27.2f, TextureId.RUSTED_IRON)

        // --- ZONE 5: TEROWONGAN BAWAH TANAH (North-West, x: -46..-16, z: -48..-8) ---
        addWall("tun_floor", -46f, 0.02f, -48f, -16f, 0.08f, -8f, TextureId.CONCRETE_DARK, 0.35f, 0.35f, solid = false, blocksSight = false)
        // West & East tunnel walls
        addWall("tun_w", -34f, 0f, -48f, -32.8f, 4.5f, -8f, TextureId.CONCRETE_DARK)
        addWall("tun_e", -23.2f, 0f, -48f, -22f, 4.5f, -16f, TextureId.CONCRETE_DARK)
        addWall("tun_roof", -34.2f, 4.3f, -48f, -21.8f, 5.0f, -8f, TextureId.CONCRETE_DARK)
        // Concrete structural ribs
        for (rz in listOf(-42f, -34f, -26f, -18f, -10f)) {
            addWall("rib_w_$rz", -32.8f, 0f, rz - 0.35f, -31.8f, 4.3f, rz + 0.35f, TextureId.CONCRETE_DARK, rTint = 0.75f, gTint = 0.75f, bTint = 0.78f)
            addWall("rib_e_$rz", -24.2f, 0f, rz - 0.35f, -23.2f, 4.3f, rz + 0.35f, TextureId.CONCRETE_DARK, rTint = 0.75f, gTint = 0.75f, bTint = 0.78f)
        }
        // Locked iron gate at tunnel entrance (unlocked with HOUSE_KEY!)
        addWall(
            id = "tunnel_gate",
            x1 = -32.8f, y1 = 0f, z1 = -16.5f,
            x2 = -23.2f, y2 = 3.8f, z2 = -15.9f,
            tex = TextureId.RUSTED_IRON,
            solid = true, blocksSight = false,
            rTint = 0.7f, gTint = 0.32f, bTint = 0.25f,
            gateId = "tunnel_gate"
        )
        // Tunnel dim ceiling lamps
        l.add(PointLightDef("tun_l1", -28f, 3.8f, -12f, 1.0f, 0.45f, 0.2f, 14f, 1.15f, flicker = true))
        l.add(PointLightDef("tun_l2", -28f, 3.8f, -28f, 0.45f, 0.75f, 0.85f, 15f, 1.1f, flicker = true))
        l.add(PointLightDef("tun_l3", -28f, 3.8f, -43f, 0.95f, 0.28f, 0.22f, 16f, 1.2f, flicker = false))
        // Connecting north-west tunnel exit path to Ritual Site
        addWall("g_tun_ritual", -30f, 0.02f, -52f, -12f, 0.06f, -44f, TextureId.COBBLESTONE, 0.4f, 0.4f, solid = false, blocksSight = false)

        // --- ZONE 6: AREA RITUAL MISTERIUS (Far North, center x: 0, z: -48) ---
        val altarX = 0f
        val altarZ = -48f
        addWall("altar_base", altarX - 2.2f, 0f, altarZ - 2.2f, altarX + 2.2f, 0.6f, altarZ + 2.2f, TextureId.OBSIDIAN_RUNE)
        addWall("altar_core", altarX - 0.9f, 0.6f, altarZ - 0.9f, altarX + 0.9f, 1.85f, altarZ + 0.9f, TextureId.OBSIDIAN_RUNE, rTint = 1.0f, gTint = 0.35f, bTint = 0.35f, emissive = 1.1f)
        l.add(PointLightDef("ritual_core", altarX, 2.8f, altarZ, 1.0f, 0.22f, 0.18f, 24f, 1.8f, flicker = true))
        // 8 Stone Obelisks in a dramatic ritual ring
        for (i in 0 until 8) {
            val angle = i * (Math.PI * 2.0 / 8.0)
            val ox = altarX + (kotlin.math.cos(angle) * 11.5).toFloat()
            val oz = altarZ + (kotlin.math.sin(angle) * 11.5).toFloat()
            val h = if (i % 2 == 0) 5.8f else 4.2f
            addWall("obelisk_$i", ox - 0.75f, 0f, oz - 0.75f, ox + 0.75f, h, oz + 0.75f, TextureId.OBSIDIAN_RUNE, rTint = 0.78f, gTint = 0.75f, bTint = 0.82f)
            if (i % 2 == 0) {
                addWall("ob_glow_$i", ox - 0.25f, h - 1.1f, oz - 0.25f, ox + 0.25f, h - 0.3f, oz + 0.25f, TextureId.OBSIDIAN_RUNE, solid = false, blocksSight = false, rTint = 1f, gTint = 0.2f, bTint = 0.2f, emissive = 1.5f)
            }
        }
        // Forest hiding shack near west clearing
        addWall("wardrobe_forest", -48.5f, 0f, 11.5f, -46.2f, 2.4f, 13.0f, TextureId.WOOD_PLANK, rTint = 0.45f, gTint = 0.35f, bTint = 0.28f)

        // --- ZONE 2: HUTAN GELAP (Dense Surrounding Forest Trunks) ---
        val forestCoords = listOf(
            // West dark forest
            -28f to 42f, -38f to 36f, -46f to 28f, -32f to 22f, -52f to 18f, -42f to 14f,
            -56f to 4f, -39f to 2f, -48f to -4f, -58f to -14f, -44f to -20f, -52f to -30f,
            -46f to -42f, -56f to -54f, -38f to -58f, -26f to -64f, -62f to 32f, -64f to 8f,
            -60f to -26f, -24f to 52f, -36f to 54f, -16f to 56f, -24f to 10f, -35f to 8f,
            // East forest perimeter
            26f to 48f, 38f to 44f, 52f to 36f, 48f to 22f, 58f to 14f, 62f to -4f,
            60f to -20f, 56f to -38f, 44f to -44f, 32f to -40f, 24f to -56f, 36f to -58f,
            18f to 54f, 46f to 52f, 62f to 44f, 50f to 6f, 36f to 4f, 20f to 6f,
            // North behind ritual
            -12f to -68f, 0f to -69f, 12f to -68f, -20f to -62f, 22f to -64f,
            // Mid forest cluster west of road
            -15f to 10f, -12f to -2f, -18f to -4f, -10f to -22f, -14f to -32f, -12f to 44f
        )
        forestCoords.forEachIndexed { idx, (tx, tz) ->
            t.add(Vec3(tx, 0f, tz))
            val trunkR = if (idx % 3 == 0) 0.65f else 0.48f
            val trunkH = if (idx % 4 == 0) 11f else 8.8f
            addWall("trunk_$idx", tx - trunkR, 0f, tz - trunkR, tx + trunkR, trunkH, tz + trunkR, TextureId.TREE_BARK)
            // Layered dark foliage canopy (non-blocking overhead)
            addWall("canopy1_$idx", tx - 3.6f, trunkH - 1.5f, tz - 3.6f, tx + 3.6f, trunkH + 1.8f, tz + 3.6f, TextureId.FOLIAGE, solid = false, blocksSight = false, rTint = 0.6f, gTint = 0.72f, bTint = 0.62f)
            addWall("canopy2_$idx", tx - 2.3f, trunkH + 1.4f, tz - 2.3f, tx + 2.3f, trunkH + 3.6f, tz + 2.3f, TextureId.FOLIAGE, solid = false, blocksSight = false, rTint = 0.5f, gTint = 0.65f, bTint = 0.55f)
        }

        // Add subtle teal moonlight wash light above forest clearing
        l.add(PointLightDef("moon_clear", -45f, 10f, 10f, 0.35f, 0.58f, 0.7f, 26f, 0.9f, flicker = false))

        boxes = b
        ramps = r
        roofPanels = rp
        lights = l
        treeTrunks = t

        items = listOf(
            // Main quest items
            WorldItem("key_house", ItemType.HOUSE_KEY, -14.5f, 0.85f, 27.5f, MapZone.DESA_TERBENGKALAI),
            WorldItem("fuse_hospital", ItemType.GENERATOR_FUSE, 48.0f, 1.05f, -18.0f, MapZone.RUMAH_SAKIT),
            WorldItem("relic_blood", ItemType.RELIC_BLOOD, 35.5f, 4.45f, 19.5f, MapZone.RUMAH_TUA),
            WorldItem("relic_bone", ItemType.RELIC_BONE, -28.0f, 0.9f, -35.0f, MapZone.TEROWONGAN),
            WorldItem("relic_ash", ItemType.RELIC_ASH, -8.5f, 0.9f, -40.5f, MapZone.AREA_RITUAL),
            // Consumables
            WorldItem("bat_village", ItemType.BATTERY, 13.8f, 0.8f, 38.5f, MapZone.DESA_TERBENGKALAI),
            WorldItem("bat_house", ItemType.BATTERY, 28.0f, 0.8f, 18.0f, MapZone.RUMAH_TUA),
            WorldItem("bat_hosp", ItemType.BATTERY, 31.0f, 0.85f, -8.0f, MapZone.RUMAH_SAKIT),
            WorldItem("bat_tun", ItemType.BATTERY, -26.5f, 0.8f, -23.0f, MapZone.TEROWONGAN),
            WorldItem("med_village", ItemType.MEDKIT, 0f, 1.45f, 28f, MapZone.DESA_TERBENGKALAI),
            WorldItem("med_hosp", ItemType.MEDKIT, 39.2f, 1.15f, -24.4f, MapZone.RUMAH_SAKIT),
            WorldItem("med_ritual", ItemType.MEDKIT, 9.5f, 0.85f, -46f, MapZone.AREA_RITUAL),
            // Side quest items
            WorldItem("lore_doctor", ItemType.LORE_DOCTOR, 48.2f, 1.15f, -8.4f, MapZone.RUMAH_SAKIT),
            WorldItem("lore_village", ItemType.LORE_VILLAGE, -45.0f, 0.85f, 9.0f, MapZone.HUTAN_GELAP),
            // Weapons to fight back against monsters
            WorldItem("weapon_spear", ItemType.WEAPON_SPEAR, 29.0f, 4.45f, 22.0f, MapZone.RUMAH_TUA),
            WorldItem("weapon_salt_lantern", ItemType.WEAPON_SALT_LANTERN, 38.2f, 1.25f, -10.5f, MapZone.RUMAH_SAKIT)
        )

        hidingSpots = listOf(
            // Wardrobe & locker hiding spots
            HidingSpot("hide_house", 39.6f, 0f, 29.0f, 37.2f, 28.0f, "Lemari Rumah Tua", HidingSpotType.WARDROBE, 220f),
            HidingSpot("hide_hosp", 50.7f, 0f, -27.9f, 48.0f, -26.2f, "Loker Rumah Sakit", HidingSpotType.WARDROBE, 180f),
            HidingSpot("hide_forest", -47.3f, 0f, 12.2f, -45.0f, 10.6f, "Peti Hutan Gelap", HidingSpotType.WARDROBE, 90f),
            // Open-underneath beds (kolong tempat tidur)
            HidingSpot("hide_bed_hutA", -16.6f, 0f, 25.2f, -16.6f, 27.1f, "Kolong Kasur Gubuk A", HidingSpotType.UNDER_BED, 0f),
            HidingSpot("hide_bed_hutB", 15.6f, 0f, 40.6f, 15.6f, 38.8f, "Kolong Kasur Gubuk B", HidingSpotType.UNDER_BED, 180f),
            HidingSpot("hide_bed_house1", 34.0f, 0f, 29.3f, 34.0f, 27.4f, "Kolong Kasur Rumah Tua", HidingSpotType.UNDER_BED, 180f),
            HidingSpot("hide_bed_house2", 38.2f, 3.7f, 18.0f, 36.2f, 18.0f, "Kolong Kasur Lt.2", HidingSpotType.UNDER_BED, 270f),
            HidingSpot("hide_bed_hosp1", 30.2f, 0f, -24.4f, 30.2f, -22.5f, "Kolong Ranjang RS 1", HidingSpotType.UNDER_BED, 0f),
            HidingSpot("hide_bed_hosp2", 39.2f, 0f, -24.4f, 39.2f, -22.5f, "Kolong Ranjang RS 2", HidingSpotType.UNDER_BED, 0f),
            HidingSpot("hide_bed_hosp3", 48.2f, 0f, -8.4f, 48.2f, -10.3f, "Kolong Ranjang RS 3", HidingSpotType.UNDER_BED, 180f)
        )

        stations = listOf(
            InteractableStation("tunnel_gate", StationKind.TUNNEL_GATE, -28f, 1.2f, -15.2f, "Gerbang Terowongan"),
            InteractableStation("generator", StationKind.GENERATOR, -6.7f, 1.2f, 17.3f, "Genset Desa"),
            InteractableStation("ritual_altar", StationKind.RITUAL_ALTAR, 0f, 1.5f, -48f, "Altar Ritual")
        )

        patrolWaypoints = listOf(
            Vec3(0f, 0f, 20f),
            Vec3(12f, 0f, 24f),
            Vec3(-14f, 0f, 15f),
            Vec3(-32f, 0f, 12f),
            Vec3(-18f, 0f, -12f),
            Vec3(12f, 0f, -9f),
            Vec3(29f, 0f, -10f),
            Vec3(41f, 0f, -18f),
            Vec3(0f, 0f, -26f),
            Vec3(0f, 0f, -42f),
            Vec3(-28f, 0f, -28f),
            Vec3(-28f, 0f, -44f),
            Vec3(28f, 0f, 24f)
        )
    }

    fun getZoneAt(x: Float, z: Float): MapZone = when {
        z < -33f && abs(x) < 19f -> MapZone.AREA_RITUAL
        x in -37f..-19f && z in -49f..-8f -> MapZone.TEROWONGAN
        x in 23.5f..55f && z in -31f..-1.5f -> MapZone.RUMAH_SAKIT
        x in 20f..43f && z in 13.5f..33f -> MapZone.RUMAH_TUA
        abs(x) < 22f && z in 12f..52f -> MapZone.DESA_TERBENGKALAI
        else -> MapZone.HUTAN_GELAP
    }

    /** Returns walkable surface height at (x, z) given current entity foot Y. */
    fun getFloorHeight(x: Float, z: Float, currentY: Float): Float {
        var best = 0f
        // Check inclined ramps (stairs to 2nd floor of Rumah Tua)
        for (ramp in ramps) {
            if (x in (ramp.minX - 0.35f)..(ramp.maxX + 0.35f) &&
                z in (ramp.minZ - 0.35f)..(ramp.maxZ + 0.35f)
            ) {
                val t = if (ramp.axisAlongZ) {
                    ((z - ramp.minZ) / (ramp.maxZ - ramp.minZ)).coerceIn(0f, 1f)
                } else {
                    ((x - ramp.minX) / (ramp.maxX - ramp.minX)).coerceIn(0f, 1f)
                }
                val h = ramp.startY + t * (ramp.endY - ramp.startY)
                if (h <= currentY + 1.0f && h > best) {
                    best = h
                }
            }
        }
        // Check elevated decks/2nd floor slabs
        for (box in boxes) {
            if (box.id == "house_floor2" || box.id == "house_porch_top") {
                if (x in (box.minX - 0.25f)..(box.maxX + 0.25f) &&
                    z in (box.minZ - 0.25f)..(box.maxZ + 0.25f) &&
                    box.maxY <= currentY + 0.9f &&
                    box.maxY > best
                ) {
                    best = box.maxY
                }
            }
        }
        return best
    }

    /** Resolves XZ movement against solid AABBs with swept sub-stepping and smooth wall sliding. */
    fun resolveCollision(
        curX: Float,
        curY: Float,
        curZ: Float,
        targetX: Float,
        targetZ: Float,
        radius: Float,
        tunnelGateUnlocked: Boolean
    ): Pair<Float, Float> {
        val totalDx = targetX - curX
        val totalDz = targetZ - curZ
        val totalDist = sqrt(totalDx * totalDx + totalDz * totalDz)
        val steps = max(1, kotlin.math.ceil(totalDist / 0.22f).toInt())
        val stepDx = totalDx / steps
        val stepDz = totalDz / steps

        var x = curX
        var z = curZ
        repeat(steps) {
            val candX = (x + stepDx).coerceIn(-HALF_SIZE + radius, HALF_SIZE - radius)
            if (!collides(candX, curY, z, radius, tunnelGateUnlocked)) {
                x = candX
            }
            val candZ = (z + stepDz).coerceIn(-HALF_SIZE + radius, HALF_SIZE - radius)
            if (!collides(x, curY, candZ, radius, tunnelGateUnlocked)) {
                z = candZ
            }
        }
        return x to z
    }

    private fun collides(x: Float, footY: Float, z: Float, radius: Float, tunnelGateUnlocked: Boolean): Boolean {
        val headY = footY + 1.6f
        for (box in boxes) {
            if (!box.solid) continue
            if (box.gateId == "tunnel_gate" && tunnelGateUnlocked) continue
            // Allow standing on top of elevated floor slabs
            if (box.maxY <= footY + 0.25f) continue
            if (box.minY >= headY) continue
            val closestX = x.coerceIn(box.minX, box.maxX)
            val closestZ = z.coerceIn(box.minZ, box.maxZ)
            val dx = x - closestX
            val dz = z - closestZ
            if (dx * dx + dz * dz < radius * radius) return true
        }
        return false
    }

    /** Fast 2D XZ segment-vs-AABB occlusion check for monster line of sight. */
    fun hasLineOfSight(ax: Float, az: Float, bx: Float, bz: Float, tunnelGateUnlocked: Boolean): Boolean {
        val steps = 14
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            val px = ax + (bx - ax) * t
            val pz = az + (bz - az) * t
            for (box in boxes) {
                if (!box.solid || !box.blocksSight) continue
                if (box.gateId == "tunnel_gate" && tunnelGateUnlocked) continue
                if (box.maxY < 1.2f || box.minY > 2.2f) continue
                if (px in box.minX..box.maxX && pz in box.minZ..box.maxZ) {
                    return false
                }
            }
        }
        return true
    }
}
