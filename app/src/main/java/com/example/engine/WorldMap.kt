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
    RUSTED_IRON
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

enum class ItemType(val displayName: String, val isKeyItem: Boolean, val description: String) {
    BATTERY("Baterai Senter", false, "Mengisi ulang daya senter (+55%)"),
    MEDKIT("Kotak Medis", false, "Memulihkan luka dan stamina (+55 HP)"),
    HOUSE_KEY("Kunci Gerbang Besi", true, "Membuka gerbang terowongan bawah tanah"),
    GENERATOR_FUSE("Sekering Genset", true, "Menyalakan genset listrik di Desa"),
    RELIC_BLOOD("Jimat Darah", true, "Relik ritual kuno pertama"),
    RELIC_BONE("Jimat Tulang", true, "Relik ritual kuno kedua"),
    RELIC_ASH("Jimat Abu", true, "Relik ritual kuno ketiga"),
    LORE_DOCTOR("Catatan Dokter", false, "Arsip misterius dari Rumah Sakit"),
    LORE_VILLAGE("Lentera Tua", false, "Relik sampingan di Hutan Gelap")
}

data class WorldItem(
    val id: String,
    val type: ItemType,
    val x: Float,
    val y: Float,
    val z: Float,
    val zone: MapZone
)

data class HidingSpot(
    val id: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val exitX: Float,
    val exitZ: Float,
    val label: String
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
    val lights: List<PointLightDef>
    val items: List<WorldItem>
    val hidingSpots: List<HidingSpot>
    val stations: List<InteractableStation>
    val treeTrunks: List<Vec3>
    val patrolWaypoints: List<Vec3>

    init {
        val b = mutableListOf<WorldBox>()
        val r = mutableListOf<WorldRamp>()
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

        // --- ZONE 1: DESA TERBENGKALAI (center-south) ---
        // Village central well
        addWall("well_n", -1.6f, 0f, 26.4f, 1.6f, 1.25f, 27f, TextureId.COBBLESTONE)
        addWall("well_s", -1.6f, 0f, 29f, 1.6f, 1.25f, 29.6f, TextureId.COBBLESTONE)
        addWall("well_w", -1.6f, 0f, 27f, -1.0f, 1.25f, 29f, TextureId.COBBLESTONE)
        addWall("well_e", 1.0f, 0f, 27f, 1.6f, 1.25f, 29f, TextureId.COBBLESTONE)
        // Small Abandoned Hut A (west of square)
        addWall("hutA_w", -19f, 0f, 23f, -18.3f, 4.2f, 32f, TextureId.WOOD_PLANK)
        addWall("hutA_n", -19f, 0f, 23f, -10.5f, 4.2f, 23.7f, TextureId.WOOD_PLANK)
        addWall("hutA_s", -19f, 0f, 31.3f, -10.5f, 4.2f, 32f, TextureId.WOOD_PLANK)
        addWall("hutA_e1", -11.2f, 0f, 23f, -10.5f, 4.2f, 26.4f, TextureId.WOOD_PLANK)
        addWall("hutA_e2", -11.2f, 0f, 28.9f, -10.5f, 4.2f, 32f, TextureId.WOOD_PLANK)
        addWall("hutA_roof", -19.6f, 4.2f, 22.4f, -9.9f, 4.9f, 32.6f, TextureId.WOOD_PLANK, rTint = 0.65f, gTint = 0.58f, bTint = 0.52f)
        // Small Abandoned Hut B (south-east of square)
        addWall("hutB_e", 17.3f, 0f, 34f, 18f, 4.0f, 43f, TextureId.OLD_PLASTER)
        addWall("hutB_n", 10f, 0f, 34f, 18f, 4.0f, 34.7f, TextureId.OLD_PLASTER)
        addWall("hutB_s", 10f, 0f, 42.3f, 18f, 4.0f, 43f, TextureId.OLD_PLASTER)
        addWall("hutB_w1", 10f, 0f, 34f, 10.7f, 4.0f, 37.5f, TextureId.OLD_PLASTER)
        addWall("hutB_w2", 10f, 0f, 40.0f, 10.7f, 4.0f, 43f, TextureId.OLD_PLASTER)
        addWall("hutB_roof", 9.5f, 4.0f, 33.4f, 18.5f, 4.7f, 43.6f, TextureId.WOOD_PLANK, rTint = 0.6f, gTint = 0.52f, bTint = 0.48f)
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
        // Ground floor shell with front west doorway (z: 22..25.5)
        addWall("house_floor2", 24f, 3.3f, 14f, 42f, 3.7f, 32f, TextureId.WOOD_PLANK, solid = true, blocksSight = false)
        // Cut a small visual parapet around stair opening? Keep ramp leading to z: 15..20 on east side x: 36..41
        addWall("house_roof", 23.2f, 7.2f, 13.2f, 42.8f, 7.9f, 32.8f, TextureId.WOOD_PLANK, rTint = 0.55f, gTint = 0.48f, bTint = 0.42f)
        // Exterior walls ground + 2nd floor
        addWall("house_n", 24f, 0f, 14f, 42f, 7.2f, 14.7f, TextureId.WOOD_PLANK)
        addWall("house_s", 24f, 0f, 31.3f, 42f, 7.2f, 32f, TextureId.WOOD_PLANK)
        addWall("house_e", 41.3f, 0f, 14f, 42f, 7.2f, 32f, TextureId.WOOD_PLANK)
        // West wall ground floor doorway gap
        addWall("house_w1", 24f, 0f, 14f, 24.7f, 7.2f, 22f, TextureId.WOOD_PLANK)
        addWall("house_w2", 24f, 0f, 25.5f, 24.7f, 7.2f, 32f, TextureId.WOOD_PLANK)
        addWall("house_w_lintel", 24f, 3.0f, 22f, 24.7f, 7.2f, 25.5f, TextureId.WOOD_PLANK)
        // Interior partition wall on ground floor creating spooky hall
        addWall("house_div1", 31f, 0f, 14.7f, 31.6f, 3.3f, 24f, TextureId.OLD_PLASTER)
        // Wooden balcony railing overlooking village on 2nd floor
        addWall("house_rail", 24.7f, 3.7f, 22f, 25.0f, 4.9f, 25.5f, TextureId.WOOD_PLANK, rTint = 0.7f, gTint = 0.55f, bTint = 0.4f)
        // Walkable exterior-to-2nd-floor timber staircase ramp on south-west porch so player can always ascend smoothly!
        r.add(
            WorldRamp(
                minX = 20.6f, maxX = 23.9f,
                minZ = 14.5f, maxZ = 21.8f,
                startY = 0f, endY = 3.7f,
                axisAlongZ = true,
                texture = TextureId.WOOD_PLANK
            )
        )
        // Add balcony deck connecting top of ramp to 2nd floor doorway gap (we keep a north porch opening via lower wall removal)
        addWall("house_porch_top", 20.5f, 3.3f, 21.8f, 24.7f, 3.7f, 26f, TextureId.WOOD_PLANK, solid = true, blocksSight = false)
        // Interior light inside Rumah Tua
        l.add(PointLightDef("house_l1", 28f, 2.8f, 23f, 1.0f, 0.55f, 0.25f, 14f, 1.15f, flicker = true))
        l.add(PointLightDef("house_l2", 34f, 6.2f, 23f, 1.0f, 0.48f, 0.22f, 16f, 1.1f, flicker = true))
        // Wardrobe hiding cabinet inside Rumah Tua ground floor
        addWall("wardrobe_house", 38.5f, 0f, 28.2f, 40.8f, 2.5f, 29.8f, TextureId.WOOD_PLANK, rTint = 0.55f, gTint = 0.38f, bTint = 0.25f)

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
        // Broken hospital beds
        addWall("bed_1", 29f, 0f, -25f, 31.4f, 0.9f, -23.8f, TextureId.RUSTED_IRON)
        addWall("bed_2", 38f, 0f, -25f, 40.4f, 0.9f, -23.8f, TextureId.RUSTED_IRON)
        addWall("bed_3", 47f, 0f, -9f, 49.4f, 0.9f, -7.8f, TextureId.RUSTED_IRON)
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
            WorldItem("lore_village", ItemType.LORE_VILLAGE, -45.0f, 0.85f, 9.0f, MapZone.HUTAN_GELAP)
        )

        hidingSpots = listOf(
            HidingSpot("hide_house", 39.6f, 0f, 29.0f, 37.2f, 28.0f, "Lemari Rumah Tua"),
            HidingSpot("hide_hosp", 50.7f, 0f, -27.9f, 48.0f, -26.2f, "Loker Rumah Sakit"),
            HidingSpot("hide_forest", -47.3f, 0f, 12.2f, -45.0f, 10.6f, "Peti Hutan Gelap")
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
