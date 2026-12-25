package com.hopehospital.life.world

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Kotak prosedural dunia. Warna ARGB. minHomeLevel>=0 = hanya tampil bila level rumah cukup. */
data class Box3(
    val cx: Float, val cy: Float, val cz: Float,
    val sx: Float, val sy: Float, val sz: Float,
    val color: Int,
    val collider: Boolean = false,
    val minHomeLevel: Int = -1,
    val rotY: Float = 0f
) {
    val minX get() = cx - sx / 2f
    val maxX get() = cx + sx / 2f
    val minY get() = cy - sy / 2f
    val maxY get() = cy + sy / 2f
    val minZ get() = cz - sz / 2f
    val maxZ get() = cz + sz / 2f
}

/** Titik interaksi konteks (prompt AKSI). floor: lantai RS 0..2, -1 = luar/kota/rumah. */
data class Interactable(
    val id: String,
    val label: String,
    val x: Float, val z: Float,
    val floor: Int = -1,
    val radius: Float = 2.6f
)

/** Papan nama ruangan untuk label 2D terproyeksi. */
data class Sign(val text: String, val x: Float, val y: Float, val z: Float, val floor: Int)

/** NPC humanoid prosedural yang jalan mengikuti waypoint. */
class Npc(
    var x: Float, var z: Float,
    val floor: Int,
    val waypoints: List<Pair<Float, Float>>,
    val coatColor: Int,
    val skinColor: Int,
    val hairColor: Int,
    val female: Boolean,
    val role: String,
    val speed: Float = 1.4f
) {
    var yaw: Float = 0f
    var walkPhase: Float = 0f
    var moving: Boolean = false
    private var wpIndex: Int = 0
    private var waitTimer: Float = 0f

    fun tick(dt: Float) {
        if (waypoints.isEmpty()) return
        if (waitTimer > 0f) {
            waitTimer -= dt
            moving = false
            return
        }
        val (tx, tz) = waypoints[wpIndex]
        val dx = tx - x
        val dz = tz - z
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 0.35f) {
            wpIndex = (wpIndex + 1) % waypoints.size
            waitTimer = 1.5f + (wpIndex % 3)
            moving = false
            return
        }
        moving = true
        yaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
        x += dx / dist * speed * dt
        z += dz / dist * speed * dt
        walkPhase += dt * speed * 3.4f
    }
}

object Palette {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val WALL = 0xFFF2EFE6.toInt()
    const val WALL_TEAL = 0xFFBFE3E0.toInt()
    const val TEAL = 0xFF0E7C86.toInt()
    const val TEAL_DARK = 0xFF0A5F66.toInt()
    const val FLOOR = 0xFFD8DEE2.toInt()
    const val FLOOR_BLUE = 0xFFB9CFE8.toInt()
    const val ROAD = 0xFF3A3F44.toInt()
    const val SIDEWALK = 0xFFB8BDC2.toInt()
    const val GRASS = 0xFF5FA85C.toInt()
    const val GRASS_DARK = 0xFF4C8F4A.toInt()
    const val TREE = 0xFF3E7D3A.toInt()
    const val TRUNK = 0xFF6B4A2F.toInt()
    const val RED = 0xFFE53935.toInt()
    const val WOOD = 0xFF9C6B43.toInt()
    const val WOOD_DARK = 0xFF75502F.toInt()
    const val METAL = 0xFF9AA5AD.toInt()
    const val GLASS = 0xFF9FD4E8.toInt()
    const val SKIN1 = 0xFFE8B48C.toInt()
    const val SKIN2 = 0xFFC68642.toInt()
    const val SKIN3 = 0xFFF2C9A0.toInt()
    const val HAIR1 = 0xFF2B2118.toInt()
    const val HAIR2 = 0xFF4A2C17.toInt()
    const val NURSE = 0xFF7FD1C8.toInt()
    const val STAFF = 0xFF5B8DEF.toInt()
}

/**
 * Membangun seluruh dunia: kota open world + RS 3 lantai + rumah pribadi,
 * semua dalam satu scene tanpa loading.
 *
 * Koordinat RS: x[-26,26], z[-52,-18], tinggi lantai 4m (lantai 1 y=0, 2 y=4, 3 y=8).
 * Pintu utama di dinding selatan z=-18 menghadap jalan raya z[-12,-4].
 * Rumah pemain: x[-63,-47], z[18,34], pintu di dinding selatan z=18.
 */
object WorldBuilder {
    const val FLOOR_HEIGHT = 4f
    const val HOSP_MIN_X = -26f
    const val HOSP_MAX_X = 26f
    const val HOSP_MIN_Z = -52f
    const val HOSP_MAX_Z = -18f
    const val HOME_MIN_X = -63f
    const val HOME_MAX_X = -47f
    const val HOME_MIN_Z = 18f
    const val HOME_MAX_Z = 34f
    const val WORLD_BOUND = 88f

    /** Posisi antre pasien IGD (lantai 1, ruang NE). */
    val QUEUE_SPOTS = listOf(
        23f to -40f, 23f to -43.5f, 23f to -47f,
        19f to -49.5f, 15f to -49.5f, 11f to -49.5f
    )

    fun insideHospital(x: Float, z: Float): Boolean =
        x in HOSP_MIN_X..HOSP_MAX_X && z in HOSP_MIN_Z..HOSP_MAX_Z

    fun insideHome(x: Float, z: Float): Boolean =
        x in HOME_MIN_X..HOME_MAX_X && z in HOME_MIN_Z..HOME_MAX_Z

    class World(
        val boxes: List<Box3>,
        val interactables: List<Interactable>,
        val signs: List<Sign>,
        val npcs: List<Npc>
    )

    fun build(): World {
        val boxes = mutableListOf<Box3>()
        val signs = mutableListOf<Sign>()
        buildCity(boxes, signs)
        buildHospital(boxes, signs)
        buildHome(boxes, signs)
        return World(boxes, interactables(), signs, npcs())
    }

    // ---------- helper ----------
    private fun b(
        boxes: MutableList<Box3>, cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float, color: Int,
        collider: Boolean = false, minHome: Int = -1
    ) {
        boxes.add(Box3(cx, cy, cz, sx, sy, sz, color, collider, minHome))
    }

    /** Dinding sepanjang X pada z tetap, dengan celah pintu (daftar rentang x yang terbuka). */
    private fun wallX(
        boxes: MutableList<Box3>, z: Float, yBase: Float, xFrom: Float, xTo: Float,
        color: Int, gaps: List<Pair<Float, Float>> = emptyList(), height: Float = FLOOR_HEIGHT
    ) {
        var cursor = xFrom
        val sorted = gaps.sortedBy { it.first }
        for ((g0, g1) in sorted) {
            if (g0 > cursor) {
                val w = g0 - cursor
                b(boxes, cursor + w / 2, yBase + height / 2, z, w, height, 0.4f, color, collider = true)
            }
            // ambang atas pintu
            val gw = g1 - g0
            b(boxes, g0 + gw / 2, yBase + 2.7f + (height - 2.7f) / 2, z, gw, height - 2.7f, 0.4f, color)
            cursor = maxOf(cursor, g1)
        }
        if (cursor < xTo) {
            val w = xTo - cursor
            b(boxes, cursor + w / 2, yBase + height / 2, z, w, height, 0.4f, color, collider = true)
        }
    }

    /** Dinding sepanjang Z pada x tetap, dengan celah pintu. */
    private fun wallZ(
        boxes: MutableList<Box3>, x: Float, yBase: Float, zFrom: Float, zTo: Float,
        color: Int, gaps: List<Pair<Float, Float>> = emptyList(), height: Float = FLOOR_HEIGHT
    ) {
        var cursor = zFrom
        val sorted = gaps.sortedBy { it.first }
        for ((g0, g1) in sorted) {
            if (g0 > cursor) {
                val w = g0 - cursor
                b(boxes, x, yBase + height / 2, cursor + w / 2, 0.4f, height, w, color, collider = true)
            }
            val gw = g1 - g0
            b(boxes, x, yBase + 2.7f + (height - 2.7f) / 2, g0 + gw / 2, 0.4f, height - 2.7f, gw, color)
            cursor = maxOf(cursor, g1)
        }
        if (cursor < zTo) {
            val w = zTo - cursor
            b(boxes, x, yBase + height / 2, cursor + w / 2, 0.4f, height, w, color, collider = true)
        }
    }

    private fun bed(boxes: MutableList<Box3>, x: Float, y: Float, z: Float, blanket: Int) {
        b(boxes, x, y + 0.35f, z, 1.1f, 0.7f, 2.3f, Palette.WHITE, collider = true)
        b(boxes, x, y + 0.75f, z + 0.25f, 1.05f, 0.18f, 1.7f, blanket)
        b(boxes, x, y + 0.8f, z - 0.85f, 0.8f, 0.2f, 0.5f, Palette.WHITE)
        b(boxes, x, y + 0.9f, z - 1.2f, 1.1f, 1.0f, 0.12f, Palette.METAL)
    }

    private fun desk(boxes: MutableList<Box3>, x: Float, y: Float, z: Float, w: Float = 2.6f) {
        b(boxes, x, y + 0.55f, z, w, 1.1f, 0.9f, Palette.WOOD, collider = true)
        b(boxes, x, y + 1.15f, z, w + 0.2f, 0.1f, 1.05f, Palette.WOOD_DARK)
        b(boxes, x - w / 4, y + 1.45f, z - 0.15f, 0.7f, 0.5f, 0.08f, 0xFF22262B.toInt())
    }

    private fun chairRow(boxes: MutableList<Box3>, x: Float, y: Float, z: Float, count: Int, color: Int) {
        for (i in 0 until count) {
            b(boxes, x + i * 0.85f, y + 0.45f, z, 0.7f, 0.12f, 0.7f, color, collider = true)
            b(boxes, x + i * 0.85f, y + 0.85f, z - 0.32f, 0.7f, 0.8f, 0.1f, color)
        }
    }

    private fun shelf(boxes: MutableList<Box3>, x: Float, y: Float, z: Float, w: Float, accent: Int) {
        b(boxes, x, y + 1.1f, z, w, 2.2f, 0.5f, Palette.WHITE, collider = true)
        for (i in 0..2) {
            b(boxes, x, y + 0.55f + i * 0.65f, z + 0.28f, w - 0.3f, 0.4f, 0.06f, accent)
        }
    }

    private fun tree(boxes: MutableList<Box3>, x: Float, z: Float, scale: Float = 1f) {
        b(boxes, x, 0.9f * scale, z, 0.35f, 1.8f * scale, 0.35f, Palette.TRUNK, collider = true)
        b(boxes, x, 2.6f * scale, z, 1.9f * scale, 1.9f * scale, 1.9f * scale, Palette.TREE)
        b(boxes, x, 3.8f * scale, z, 1.3f * scale, 1.2f * scale, 1.3f * scale, Palette.GRASS_DARK)
    }

    // ---------- kota ----------
    private fun buildCity(boxes: MutableList<Box3>, signs: MutableList<Sign>) {
        // tanah & rumput
        b(boxes, 0f, -0.25f, 0f, 190f, 0.5f, 190f, Palette.GRASS)
        // jalan raya utama (timur-barat) di depan RS
        b(boxes, 0f, 0.02f, -8f, 190f, 0.08f, 8f, Palette.ROAD)
        b(boxes, 40f, 0.02f, 0f, 8f, 0.08f, 190f, Palette.ROAD)
        b(boxes, -38f, 0.02f, 0f, 8f, 0.08f, 190f, Palette.ROAD)
        // marka jalan
        var x = -86f
        while (x < 88f) {
            if (abs(x - 40f) > 6f && abs(x + 38f) > 6f) b(boxes, x, 0.08f, -8f, 2.4f, 0.03f, 0.28f, 0xFFF5D90A.toInt())
            x += 6f
        }
        var z = -86f
        while (z < 88f) {
            if (abs(z + 8f) > 6f) {
                b(boxes, 40f, 0.08f, z, 0.28f, 0.03f, 2.4f, 0xFFF5D90A.toInt())
                b(boxes, -38f, 0.08f, z, 0.28f, 0.03f, 2.4f, 0xFFF5D90A.toInt())
            }
            z += 6f
        }
        // trotoar depan RS & seberang
        b(boxes, 0f, 0.06f, -15.6f, 70f, 0.14f, 4.6f, Palette.SIDEWALK)
        b(boxes, 0f, 0.06f, -1.2f, 120f, 0.14f, 2.6f, Palette.SIDEWALK)
        // plaza depan RS
        b(boxes, 0f, 0.05f, -16.5f, 16f, 0.12f, 3f, Palette.FLOOR_BLUE)
        // taman kota (timur laut)
        b(boxes, 64f, 0.04f, 28f, 34f, 0.1f, 36f, Palette.GRASS_DARK)
        b(boxes, 64f, 0.09f, 28f, 3f, 0.06f, 36f, Palette.SIDEWALK)
        b(boxes, 64f, 0.09f, 28f, 34f, 0.06f, 3f, Palette.SIDEWALK)
        // air mancur taman
        b(boxes, 64f, 0.4f, 28f, 5f, 0.8f, 5f, Palette.FLOOR_BLUE, collider = true)
        b(boxes, 64f, 1.6f, 28f, 0.6f, 2.4f, 0.6f, Palette.METAL)
        b(boxes, 64f, 3.0f, 28f, 1.6f, 0.3f, 1.6f, Palette.GLASS)
        for ((tx, tz) in listOf(52f to 14f, 76f to 14f, 52f to 42f, 76f to 42f, 58f to 20f, 70f to 36f, 58f to 36f, 70f to 20f)) {
            tree(boxes, tx, tz, 1.15f)
        }
        chairRow(boxes, 58f, 0f, 24f, 3, Palette.WOOD)
        chairRow(boxes, 68f, 0f, 32f, 3, Palette.WOOD)
        signs.add(Sign("Taman Kota", 64f, 3.6f, 28f, -1))

        // apotek / toko (seberang RS)
        building(boxes, 21f, 8f, 14f, 12f, 5f, 0xFFFFF3E0.toInt(), Palette.TEAL)
        b(boxes, 21f, 4.4f, 1.7f, 10f, 1.1f, 0.3f, Palette.TEAL)
        b(boxes, 21f, 1.3f, 1.9f, 3.4f, 2.6f, 0.25f, Palette.GLASS)
        signs.add(Sign("Apotek Sehat", 21f, 5.6f, 1.5f, -1))

        // dealer mobil (selatan jalan, timur)
        b(boxes, 62f, 0.05f, -24f, 24f, 0.12f, 18f, Palette.SIDEWALK)
        building(boxes, 62f, -36f, 22f, 8f, 6f, 0xFFE3F2FD.toInt(), 0xFF1565C0.toInt())
        b(boxes, 62f, 5.2f, -31.7f, 14f, 1.2f, 0.3f, 0xFF1565C0.toInt())
        signs.add(Sign("Dealer Mobil Aether", 62f, 6.6f, -31.5f, -1))

        // gedung-gedung kota dekoratif
        val buildings = listOf(
            floatArrayOf(-58f, -30f, 16f, 14f, 12f), floatArrayOf(-62f, 52f, 18f, 16f, 15f),
            floatArrayOf(-14f, 30f, 16f, 18f, 10f), floatArrayOf(14f, 34f, 14f, 16f, 18f),
            floatArrayOf(64f, 62f, 20f, 16f, 14f), floatArrayOf(-16f, -70f, 20f, 16f, 16f),
            floatArrayOf(18f, -68f, 16f, 14f, 11f), floatArrayOf(66f, -62f, 18f, 16f, 20f),
            floatArrayOf(-66f, -62f, 16f, 16f, 9f), floatArrayOf(0f, 62f, 22f, 16f, 13f)
        )
        val wallColors = listOf(0xFFF5E6CC.toInt(), 0xFFE8E0F0.toInt(), 0xFFDCEFEA.toInt(), 0xFFF3D9D7.toInt(), 0xFFE6ECF5.toInt())
        buildings.forEachIndexed { i, bd ->
            building(boxes, bd[0], bd[1], bd[2], bd[3], bd[4], wallColors[i % wallColors.size], Palette.TEAL_DARK)
        }

        // lampu jalan
        var lx = -72f
        while (lx <= 72f) {
            lamp(boxes, lx, -13.2f)
            lamp(boxes, lx + 12f, -2.8f)
            lx += 24f
        }
        // pohon pinggir jalan & sekitar RS
        for ((tx, tz) in listOf(-30f to -14f, 30f to -14f, -30f to 4f, 32f to 6f, -20f to 8f, -52f to 8f, 50f to -14f, -70f to -14f)) {
            tree(boxes, tx, tz)
        }
        // pagar batas dunia (tak terlihat tapi collider)
        b(boxes, 0f, 2f, -WORLD_BOUND, 190f, 4f, 1f, Palette.GRASS_DARK, collider = true)
        b(boxes, 0f, 2f, WORLD_BOUND, 190f, 4f, 1f, Palette.GRASS_DARK, collider = true)
        b(boxes, -WORLD_BOUND, 2f, 0f, 1f, 4f, 190f, Palette.GRASS_DARK, collider = true)
        b(boxes, WORLD_BOUND, 2f, 0f, 1f, 4f, 190f, Palette.GRASS_DARK, collider = true)
    }

    private fun building(
        boxes: MutableList<Box3>, cx: Float, cz: Float, w: Float, d: Float, h: Float,
        wall: Int, roof: Int
    ) {
        b(boxes, cx, h / 2, cz, w, h, d, wall, collider = true)
        b(boxes, cx, h + 0.3f, cz, w + 0.8f, 0.6f, d + 0.8f, roof)
        // pita jendela per lantai
        var wy = 2.2f
        while (wy < h - 0.8f) {
            b(boxes, cx, wy, cz - d / 2 - 0.06f, w - 2f, 1.1f, 0.12f, Palette.GLASS)
            b(boxes, cx, wy, cz + d / 2 + 0.06f, w - 2f, 1.1f, 0.12f, Palette.GLASS)
            wy += 3f
        }
    }

    private fun lamp(boxes: MutableList<Box3>, x: Float, z: Float) {
        b(boxes, x, 2.2f, z, 0.22f, 4.4f, 0.22f, Palette.METAL, collider = true)
        b(boxes, x, 4.6f, z, 0.55f, 0.35f, 0.55f, 0xFFFFF2B2.toInt())
    }

    // ---------- rumah sakit ----------
    private fun buildHospital(boxes: MutableList<Box3>, signs: MutableList<Sign>) {
        val roomNames = arrayOf(
            arrayOf("Farmasi", "IGD / UGD", "Lobby Utama", "Administrasi"),
            arrayOf("Radiologi / X-Ray", "Laboratorium", "Poli Umum", "Poli Spesialis"),
            arrayOf("ICU", "Ruang Operasi (OK)", "Ruang Istirahat Dokter", "Kantin RS")
        )
        for (floor in 0..2) {
            val y = floor * FLOOR_HEIGHT
            // lantai
            b(boxes, 0f, y - 0.12f, -35f, 52.8f, 0.24f, 34.8f, if (floor == 0) Palette.FLOOR else Palette.FLOOR_BLUE)
            // dinding luar
            if (floor == 0) {
                wallX(boxes, HOSP_MAX_Z, y, HOSP_MIN_X, HOSP_MAX_X, Palette.WALL, gaps = listOf(-2.2f to 2.2f))
            } else {
                wallX(boxes, HOSP_MAX_Z, y, HOSP_MIN_X, HOSP_MAX_X, Palette.WALL)
            }
            wallX(boxes, HOSP_MIN_Z, y, HOSP_MIN_X, HOSP_MAX_X, Palette.WALL)
            wallZ(boxes, HOSP_MIN_X, y, HOSP_MIN_Z, HOSP_MAX_Z, Palette.WALL)
            wallZ(boxes, HOSP_MAX_X, y, HOSP_MIN_Z, HOSP_MAX_Z, Palette.WALL)
            // pita kaca fasad selatan + aksen teal
            b(boxes, -14f, y + 2.5f, HOSP_MAX_Z + 0.25f, 18f, 1.3f, 0.12f, Palette.GLASS)
            b(boxes, 14f, y + 2.5f, HOSP_MAX_Z + 0.25f, 18f, 1.3f, 0.12f, Palette.GLASS)
            b(boxes, 0f, y + 3.75f, HOSP_MAX_Z + 0.22f, 52.4f, 0.5f, 0.14f, Palette.TEAL)
            // partisi koridor horizontal z=-33 (selatan) & z=-37 (utara)
            wallX(boxes, -33f, y, HOSP_MIN_X, HOSP_MAX_X, Palette.WALL_TEAL,
                gaps = listOf(-15f to -13f, -2f to 2f, 13f to 15f))
            wallX(boxes, -37f, y, HOSP_MIN_X, HOSP_MAX_X, Palette.WALL_TEAL,
                gaps = listOf(-15f to -13f, 13f to 15f))
            // partisi koridor vertikal x=-2 & x=2 (area selatan)
            wallZ(boxes, -2f, y, -33f, HOSP_MAX_Z, Palette.WALL_TEAL)
            wallZ(boxes, 2f, y, -33f, HOSP_MAX_Z, Palette.WALL_TEAL)
            // pemisah ruang utara dari koridor vertikal bayangan (x=-2..2 utara tertutup)
            wallZ(boxes, -2f, y, HOSP_MIN_Z, -37f, Palette.WALL_TEAL)
            wallZ(boxes, 2f, y, HOSP_MIN_Z, -37f, Palette.WALL_TEAL)
            // karpet koridor
            b(boxes, 0f, y + 0.03f, -35f, 50f, 0.06f, 3.4f, Palette.TEAL)
            b(boxes, 0f, y + 0.03f, -25.5f, 3.4f, 0.06f, 15f, Palette.TEAL)
            // signage ruangan di atas pintu
            val names = roomNames[floor]
            signs.add(Sign(names[0], -14f, y + 3.1f, -36.6f, floor)) // NW
            signs.add(Sign(names[1], 14f, y + 3.1f, -36.6f, floor))  // NE
            signs.add(Sign(names[2], -14f, y + 3.1f, -33.4f, floor)) // SW
            signs.add(Sign(names[3], 14f, y + 3.1f, -33.4f, floor))  // SE
            // papan warna di atas pintu
            for (dx in listOf(-14f, 14f)) {
                b(boxes, dx, y + 2.95f, -36.75f, 3.4f, 0.55f, 0.15f, Palette.TEAL)
                b(boxes, dx, y + 2.95f, -33.25f, 3.4f, 0.55f, 0.15f, Palette.TEAL)
            }
            // lift (ujung timur koridor) & tangga (ujung barat)
            b(boxes, 24.6f, y + 1.5f, -35f, 2.2f, 3f, 3.4f, Palette.METAL, collider = true)
            b(boxes, 23.45f, y + 1.3f, -35f, 0.15f, 2.6f, 1.8f, Palette.GLASS)
            signs.add(Sign("LIFT", 23.4f, y + 3.2f, -35f, floor))
            // anak tangga dekoratif barat
            for (i in 0..5) {
                b(boxes, -24.8f + i * 0.45f, y + 0.25f + i * 0.32f, -35f, 0.5f, 0.5f + i * 0.64f, 3f, Palette.METAL)
            }
            signs.add(Sign("TANGGA", -23.4f, y + 3.2f, -35f, floor))
            furnishFloor(boxes, floor, y)
        }
        // atap + papan nama besar + salib merah
        b(boxes, 0f, 12.3f, -35f, 53.6f, 0.6f, 35.6f, Palette.TEAL_DARK)
        b(boxes, 0f, 10.6f, HOSP_MAX_Z + 0.45f, 22f, 2.2f, 0.4f, Palette.TEAL)
        b(boxes, -8.5f, 10.6f, HOSP_MAX_Z + 0.75f, 0.7f, 1.9f, 0.3f, Palette.WHITE)
        b(boxes, -8.5f, 10.6f, HOSP_MAX_Z + 0.75f, 1.9f, 0.7f, 0.3f, Palette.WHITE)
        signs.add(Sign("RS HARAPAN - Hope Hospital", 2f, 10.6f, HOSP_MAX_Z + 1.2f, -1))
        // kanopi pintu masuk + tiang
        b(boxes, 0f, 3.4f, -15.8f, 10f, 0.35f, 4.6f, Palette.TEAL)
        b(boxes, -4.4f, 1.7f, -14f, 0.4f, 3.4f, 0.4f, Palette.METAL, collider = true)
        b(boxes, 4.4f, 1.7f, -14f, 0.4f, 3.4f, 0.4f, Palette.METAL, collider = true)
        // ambulans parkir
        ambulance(boxes, 12f, -15.5f)
        // garis parkir
        for (i in 0..4) b(boxes, -18f + i * 4f, 0.1f, -15.5f, 0.18f, 0.03f, 4f, Palette.WHITE)
    }

    private fun ambulance(boxes: MutableList<Box3>, x: Float, z: Float) {
        b(boxes, x, 1.25f, z, 5.2f, 1.9f, 2.1f, Palette.WHITE, collider = true)
        b(boxes, x + 3.1f, 0.95f, z, 1.4f, 1.3f, 2f, Palette.WHITE, collider = true)
        b(boxes, x + 3.15f, 1.35f, z, 1.1f, 0.6f, 1.9f, Palette.GLASS)
        b(boxes, x - 0.6f, 1.55f, z + 1.08f, 0.35f, 1.1f, 0.08f, Palette.RED)
        b(boxes, x - 0.6f, 1.55f, z + 1.08f, 1.1f, 0.35f, 0.08f, Palette.RED)
        b(boxes, x, 0.75f, z + 1.06f, 5.2f, 0.35f, 0.06f, Palette.RED)
        for (wx in listOf(x - 1.8f, x + 2.6f)) for (wz in listOf(z - 1.05f, z + 1.05f)) {
            b(boxes, wx, 0.42f, wz, 0.85f, 0.85f, 0.3f, 0xFF1C1F22.toInt())
        }
        b(boxes, x - 0.6f, 2.35f, z, 1.2f, 0.25f, 0.5f, Palette.RED)
    }

    private fun furnishFloor(boxes: MutableList<Box3>, floor: Int, y: Float) {
        when (floor) {
            0 -> {
                // SW Lobby
                chairRow(boxes, -22f, y, -21f, 5, Palette.TEAL)
                chairRow(boxes, -22f, y, -27f, 5, Palette.TEAL)
                desk(boxes, -14f, y, -30.5f, 4f)
                b(boxes, -24.5f, y + 0.6f, -30f, 1f, 1.2f, 1f, Palette.GRASS_DARK, collider = true)
                // SE Administrasi
                desk(boxes, 14f, y, -27f, 5f)
                chairRow(boxes, 8f, y, -21f, 4, Palette.STAFF)
                shelf(boxes, 24.5f, y, -25f, 0.6f, Palette.STAFF)
                // NW Farmasi: rak obat + konter
                shelf(boxes, -18f, y, -50.8f, 12f, Palette.NURSE)
                shelf(boxes, -18f, y, -46f, 12f, 0xFFF9A825.toInt())
                desk(boxes, -14f, y, -40.5f, 6f)
                // NE IGD: bed darurat + monitor vital
                for (i in 0..2) {
                    bed(boxes, 6.5f, y, -41f - i * 4.2f, Palette.RED)
                    b(boxes, 5.2f, y + 1.5f, -42.2f - i * 4.2f, 0.7f, 0.55f, 0.12f, 0xFF123524.toInt())
                    b(boxes, 5.2f, y + 0.75f, -42.2f - i * 4.2f, 0.16f, 1.5f, 0.16f, Palette.METAL)
                }
                desk(boxes, 14f, y, -39.5f, 4f)
                chairRow(boxes, 20f, y, -38.6f, 4, Palette.RED)
            }
            1 -> {
                // SW Poli Umum: meja periksa + bed periksa
                desk(boxes, -16f, y, -27f, 3.4f)
                bed(boxes, -21f, y, -24f, Palette.NURSE)
                chairRow(boxes, -12f, y, -21f, 4, Palette.NURSE)
                // SE Poli Spesialis
                desk(boxes, 16f, y, -27f, 3.4f)
                bed(boxes, 21f, y, -24f, Palette.STAFF)
                chairRow(boxes, 8f, y, -21f, 4, Palette.STAFF)
                // NW Radiologi: mesin X-Ray
                b(boxes, -16f, y + 1.1f, -45f, 4.5f, 0.5f, 1.6f, Palette.METAL, collider = true)
                b(boxes, -16f, y + 2.6f, -45f, 1.1f, 1.1f, 1.1f, Palette.WHITE, collider = true)
                b(boxes, -16f, y + 1.9f, -45f, 0.3f, 1.2f, 0.3f, Palette.METAL)
                desk(boxes, -8f, y, -40f, 3f)
                // NE Laboratorium: meja lab + tabung warna
                for (i in 0..2) {
                    b(boxes, 8f + i * 6f, y + 0.55f, -47f, 5f, 1.1f, 1.4f, Palette.WHITE, collider = true)
                    b(boxes, 8f + i * 6f, y + 1.35f, -47f, 4.4f, 0.5f, 0.5f,
                        listOf(Palette.NURSE, 0xFFF9A825.toInt(), Palette.RED)[i])
                }
                shelf(boxes, 18f, y, -50.8f, 12f, Palette.STAFF)
            }
            else -> {
                // SW Ruang Istirahat: sofa + kasur
                b(boxes, -18f, y + 0.55f, -24f, 4.5f, 1.1f, 1.6f, 0xFF7E57C2.toInt(), collider = true)
                bed(boxes, -23f, y, -29f, 0xFF7E57C2.toInt())
                bed(boxes, -8f, y, -29f, 0xFF7E57C2.toInt())
                // SE Kantin: meja makan + konter
                desk(boxes, 14f, y, -30.5f, 7f)
                for (tx in listOf(8f, 13f, 18f, 22f)) for (tz in listOf(-21f, -25f)) {
                    b(boxes, tx, y + 0.5f, tz, 1.7f, 1.0f, 1.7f, Palette.WOOD, collider = true)
                    b(boxes, tx, y + 1.05f, tz, 1.9f, 0.1f, 1.9f, Palette.WOOD_DARK)
                }
                // NW ICU: bed + monitor
                for (i in 0..2) {
                    bed(boxes, -8f - i * 6f, y, -45f, Palette.STAFF)
                    b(boxes, -8f - i * 6f, y + 1.6f, -47f, 0.8f, 0.6f, 0.12f, 0xFF123524.toInt())
                }
                // NE Ruang Operasi: meja operasi + lampu bedah
                b(boxes, 14f, y + 0.7f, -45f, 1.4f, 1.4f, 3.2f, Palette.METAL, collider = true)
                b(boxes, 14f, y + 1.5f, -45f, 1.2f, 0.25f, 3f, Palette.NURSE)
                b(boxes, 14f, y + 3.1f, -45f, 1.8f, 0.25f, 1.8f, 0xFFFFF2B2.toInt())
                b(boxes, 14f, y + 3.6f, -45f, 0.25f, 0.8f, 0.25f, Palette.METAL)
                shelf(boxes, 23f, y, -50.8f, 5f, Palette.NURSE)
            }
        }
    }

    // ---------- rumah pribadi ----------
    private fun buildHome(boxes: MutableList<Box3>, signs: MutableList<Sign>) {
        val y = 0f
        // lantai & dinding (pintu selatan z=18, celah x[-56,-54])
        b(boxes, -55f, -0.1f, 26f, 16.6f, 0.2f, 16.6f, Palette.WOOD)
        wallX(boxes, HOME_MIN_Z, y, HOME_MIN_X, HOME_MAX_X, 0xFFFFF3E0.toInt(),
            gaps = listOf(-56f to -54f), height = 3.6f)
        wallX(boxes, HOME_MAX_Z, y, HOME_MIN_X, HOME_MAX_X, 0xFFFFF3E0.toInt(), height = 3.6f)
        wallZ(boxes, HOME_MIN_X, y, HOME_MIN_Z, HOME_MAX_Z, 0xFFFFF3E0.toInt(), height = 3.6f)
        wallZ(boxes, HOME_MAX_X, y, HOME_MIN_Z, HOME_MAX_Z, 0xFFFFF3E0.toInt(), height = 3.6f)
        // atap
        b(boxes, -55f, 3.9f, 26f, 17.6f, 0.5f, 17.6f, 0xFFB5542D.toInt())
        b(boxes, -55f, 4.45f, 26f, 12f, 0.6f, 12f, 0xFF9C4525.toInt())
        // partisi: kamar barat x[-63,-57], dapur timur x[-53,-47], ruang tamu tengah
        wallZ(boxes, -57f, y, 24f, HOME_MAX_Z, Palette.WALL, gaps = listOf(27f to 29f), height = 3.6f)
        wallX(boxes, 24f, y, HOME_MIN_X, -57f, Palette.WALL, height = 3.6f)
        wallZ(boxes, -53f, y, 24f, HOME_MAX_Z, Palette.WALL, gaps = listOf(27f to 29f), height = 3.6f)
        wallX(boxes, 24f, y, -53f, HOME_MAX_X, Palette.WALL, height = 3.6f)
        // ruang tamu: sofa, meja, TV
        b(boxes, -55f, 0.55f, 21.5f, 4f, 1.1f, 1.5f, Palette.TEAL, collider = true)
        b(boxes, -55f, 0.4f, 19.8f, 2.2f, 0.8f, 1f, Palette.WOOD, collider = true)
        b(boxes, -61.5f, 1.4f, 21f, 0.18f, 1.5f, 2.6f, 0xFF22262B.toInt())
        // kamar: kasur + lemari
        bed(boxes, -60.5f, y, 30f, 0xFF5B8DEF.toInt())
        b(boxes, -60f, 1.1f, 33f, 3.4f, 2.2f, 0.8f, Palette.WOOD_DARK, collider = true)
        // dapur: konter + kompor + kulkas
        b(boxes, -50f, 0.55f, 33f, 5.4f, 1.1f, 1.1f, Palette.WHITE, collider = true)
        b(boxes, -48.2f, 1.0f, 33f, 1f, 2f, 1f, Palette.METAL, collider = true)
        b(boxes, -51.5f, 1.15f, 33f, 1.2f, 0.12f, 0.9f, 0xFF22262B.toInt())
        signs.add(Sign("Rumahku", -55f, 4.9f, 17.4f, -1))
        // halaman + carport/garasi timur
        b(boxes, -55f, 0.04f, 14.5f, 18f, 0.1f, 7f, Palette.GRASS_DARK)
        b(boxes, -43f, 0.05f, 26f, 7.6f, 0.12f, 13f, Palette.SIDEWALK)
        b(boxes, -43f, 3.1f, 26f, 8.4f, 0.3f, 13.8f, Palette.TEAL_DARK)
        for ((px, pz) in listOf(-46.4f to 20f, -39.6f to 20f, -46.4f to 32f, -39.6f to 32f)) {
            b(boxes, px, 1.55f, pz, 0.35f, 3.1f, 0.35f, Palette.METAL, collider = true)
        }
        tree(boxes, -66f, 14f)
        tree(boxes, -44f, 12f, 0.9f)
        // --- upgrade bertahap (visual berubah) ---
        // Lv1: pagar halaman + cat aksen
        for (fx in -64..-46 step 2) {
            if (fx in -57..-53) continue // gerbang
            b(boxes, fx.toFloat(), 0.55f, 11f, 1.9f, 1.1f, 0.18f, Palette.WHITE, collider = true, minHome = 1)
        }
        b(boxes, -55f, 3.35f, 17.75f, 16.4f, 0.5f, 0.15f, Palette.TEAL, minHome = 1)
        // Lv2: taman bunga, karpet, lukisan, lampu taman
        for (i in 0..5) {
            b(boxes, -62f + i * 2.6f, 0.35f, 15.8f, 0.7f, 0.7f, 0.7f,
                listOf(Palette.RED, 0xFFF9A825.toInt(), 0xFFEC407A.toInt())[i % 3], minHome = 2)
        }
        b(boxes, -55f, 0.06f, 20.6f, 5f, 0.06f, 3.4f, 0xFFB5542D.toInt(), minHome = 2)
        b(boxes, -55f, 2.1f, 33.7f, 3f, 1.6f, 0.12f, Palette.GLASS, minHome = 2)
        lamp(boxes, -64f, 12f)
        // Lv3: kolam kecil, gazebo, perabot tambahan
        b(boxes, -60f, 0.3f, 13.5f, 4.4f, 0.6f, 2.6f, Palette.FLOOR_BLUE, collider = true, minHome = 3)
        b(boxes, -49f, 2.6f, 13.5f, 4.6f, 0.3f, 4.6f, Palette.WOOD_DARK, minHome = 3)
        for ((px, pz) in listOf(-51f to 11.6f, -47f to 11.6f, -51f to 15.4f, -47f to 15.4f)) {
            b(boxes, px, 1.3f, pz, 0.3f, 2.6f, 0.3f, Palette.WOOD, collider = true, minHome = 3)
        }
        b(boxes, -50f, 0.55f, 21f, 1.6f, 1.1f, 1.6f, 0xFF7E57C2.toInt(), collider = true, minHome = 3)
        shelf(boxes, -61f, y, 19f, 0.6f, Palette.TEAL)
    }

    // ---------- interaksi ----------
    private fun interactables(): List<Interactable> {
        val list = mutableListOf<Interactable>()
        // RS lantai 1
        list.add(Interactable("admin", "Administrasi - Pilih Shift", 14f, -29.2f, floor = 0))
        list.add(Interactable("farmasi", "Farmasi - Beli Vitamin", -14f, -38.6f, floor = 0))
        list.add(Interactable("igd_info", "Papan Triage IGD", 14f, -37.8f, floor = 0))
        // lantai 2
        list.add(Interactable("poli_info", "Poli Umum", -16f, -25.2f, floor = 1))
        list.add(Interactable("lab_info", "Laboratorium", 14f, -44.8f, floor = 1))
        list.add(Interactable("xray_info", "Radiologi / X-Ray", -16f, -42.6f, floor = 1))
        // lantai 3
        list.add(Interactable("istirahat", "Istirahat Sebentar", -18f, -22.2f, floor = 2))
        list.add(Interactable("kantin", "Kantin - Makan & Minum", 14f, -28.6f, floor = 2))
        list.add(Interactable("icu_info", "ICU", -14f, -42.4f, floor = 2))
        list.add(Interactable("ok_info", "Ruang Operasi (OK)", 14f, -42.2f, floor = 2))
        // lift & tangga tiap lantai
        for (f in 0..2) {
            list.add(Interactable("lift", "Lift - Pilih Lantai", 22.2f, -35f, floor = f))
            list.add(Interactable("tangga", "Tangga", -22.2f, -35f, floor = f))
        }
        // kota
        list.add(Interactable("apotek", "Apotek Sehat - Beli Obat", 21f, 0.2f))
        list.add(Interactable("dealer", "Dealer - Beli Mobil", 62f, -30f))
        list.add(Interactable("motor", "Motor - Naik / Turun", 6f, -14.8f))
        list.add(Interactable("mobil", "Mobil - Naik / Turun", 56f, -20f))
        // rumah
        list.add(Interactable("tidur", "Tidur (Pulih Penuh)", -58.6f, 30f))
        list.add(Interactable("dapur", "Dapur - Masak & Makan", -50f, 31.2f))
        list.add(Interactable("upgrade_rumah", "Upgrade Rumah", -52.5f, 16.2f))
        list.add(Interactable("sofa", "Santai di Sofa", -55f, 22.8f))
        return list
    }

    // ---------- NPC ----------
    private fun npcs(): List<Npc> {
        val list = mutableListOf<Npc>()
        // perawat & staf RS per lantai (waypoint koridor + ruangan)
        list.add(Npc(-10f, -35f, 0, listOf(-20f to -35f, 20f to -35f, 17f to -41f, 14f to -35f), Palette.NURSE, Palette.SKIN3, Palette.HAIR2, true, "Perawat"))
        list.add(Npc(10f, -25f, 0, listOf(14f to -29f, 0f to -25f, -14f to -29f, 0f to -35f), Palette.STAFF, Palette.SKIN1, Palette.HAIR1, false, "Staf Admin"))
        list.add(Npc(18f, -44f, 0, listOf(20f to -44f, 10f to -44f, 17f to -41f), Palette.NURSE, Palette.SKIN2, Palette.HAIR1, true, "Perawat IGD"))
        list.add(Npc(-14f, -35f, 1, listOf(-20f to -35f, 20f to -35f, 14f to -43f, -14f to -43f), Palette.WHITE, Palette.SKIN1, Palette.HAIR1, false, "Dokter Poli"))
        list.add(Npc(14f, -35f, 1, listOf(20f to -35f, -20f to -35f, -14f to -28f), Palette.NURSE, Palette.SKIN3, Palette.HAIR2, true, "Perawat Poli"))
        list.add(Npc(0f, -35f, 2, listOf(-18f to -35f, 18f to -35f, 14f to -28f, -14f to -28f), Palette.NURSE, Palette.SKIN2, Palette.HAIR2, true, "Perawat ICU"))
        list.add(Npc(14f, -24f, 2, listOf(10f to -23f, 18f to -23f, 14f to -35f), Palette.STAFF, Palette.SKIN1, Palette.HAIR1, false, "Staf Kantin"))
        // pasien/warga di lobby & kota
        list.add(Npc(-16f, -23f, 0, listOf(-18f to -23f, -10f to -23f, -14f to -28f), 0xFFF9A825.toInt(), Palette.SKIN2, Palette.HAIR1, false, "Pengunjung"))
        list.add(Npc(-20f, -1.2f, -1, listOf(-30f to -1.2f, 30f to -1.2f), 0xFFEC407A.toInt(), Palette.SKIN3, Palette.HAIR2, true, "Warga", 1.2f))
        list.add(Npc(20f, -14.8f, -1, listOf(30f to -14.8f, -28f to -14.8f), 0xFF5B8DEF.toInt(), Palette.SKIN1, Palette.HAIR1, false, "Warga", 1.3f))
        list.add(Npc(56f, 18f, -1, listOf(56f to 18f, 72f to 18f, 72f to 38f, 56f to 38f), 0xFF66BB6A.toInt(), Palette.SKIN2, Palette.HAIR1, false, "Warga", 1.1f))
        list.add(Npc(-45f, 8f, -1, listOf(-45f to 8f, -24f to 6f, -20f to -1.2f), 0xFFFF7043.toInt(), Palette.SKIN3, Palette.HAIR2, true, "Warga", 1.2f))
        return list
    }
}
