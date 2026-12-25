package tests

import com.hopehospital.life.world.WorldBuilder

private var passed = 0
private var failed = 0

private fun check(name: String, cond: Boolean) {
    if (cond) { passed++; println("  PASS $name") }
    else { failed++; println("  FAIL $name") }
}

fun main() {
    val world = WorldBuilder.build()
    val colliders = world.boxes.filter { it.collider }
    println("Kotak total=${world.boxes.size} collider=${colliders.size} " +
        "interaksi=${world.interactables.size} signage=${world.signs.size} npc=${world.npcs.size}")

    fun blocked(x: Float, z: Float, feetY: Float, radius: Float = 0.45f): Boolean {
        for (b in colliders) {
            if (b.maxY <= feetY + 0.25f || b.minY >= feetY + 1.7f) continue
            val cx = x.coerceIn(b.minX, b.maxX)
            val cz = z.coerceIn(b.minZ, b.maxZ)
            val dx = x - cx; val dz = z - cz
            if (dx * dx + dz * dz < radius * radius) return true
        }
        return false
    }

    println("== Spawn & pintu ==")
    check("spawn pemain (0,-2) bebas", !blocked(0f, -2f, 0f))
    check("pintu utama RS (0,-18) bisa dilewati", !blocked(0f, -18f, 0f))
    check("koridor vertikal (0,-25) bebas", !blocked(0f, -25f, 0f))
    check("koridor horizontal (0,-35) bebas", !blocked(0f, -35f, 0f))
    check("pintu rumah (-55,18) bisa dilewati", !blocked(-55f, 18f, 0f))
    check("ruang tamu rumah bebas", !blocked(-55f, 22.8f, 0f))
    check("titik tidur bebas", !blocked(-58.6f, 30f, 0f, 0.3f))
    check("dapur bebas", !blocked(-50f, 31.2f, 0f, 0.3f))
    check("motor spawn bebas", !blocked(6f, -14.6f, 0f, 0.3f))
    check("mobil spawn bebas", !blocked(56f, -20f, 0f, 0.3f))

    println("== Ruangan RS per lantai (depan pintu) ==")
    for (floor in 0..2) {
        val y = floor * 4f
        check("L${floor + 1} pintu SW bebas", !blocked(-14f, -31.5f, y))
        check("L${floor + 1} pintu SE bebas", !blocked(14f, -31.5f, y))
        check("L${floor + 1} pintu NW bebas", !blocked(-14f, -38.5f, y))
        check("L${floor + 1} pintu NE bebas", !blocked(14f, -38.5f, y))
        check("L${floor + 1} depan lift bebas (tidak menjebak)", !blocked(21.5f, -35f, y))
        check("L${floor + 1} depan tangga bebas (tidak menjebak)", !blocked(-21.5f, -35f, y))
        check("L${floor + 1} koridor ujung timur bebas", !blocked(20f, -35f, y))
        check("L${floor + 1} koridor ujung barat bebas", !blocked(-20f, -35f, y))
    }

    println("== Antrean IGD ==")
    WorldBuilder.QUEUE_SPOTS.forEachIndexed { i, (sx, sz) ->
        check("spot antre $i bebas collider", !blocked(sx, sz, 0f, 0.35f))
    }
    check("spot antre unik", WorldBuilder.QUEUE_SPOTS.toSet().size == WorldBuilder.QUEUE_SPOTS.size)

    println("== Titik interaksi tidak di dalam collider ==")
    for (it in world.interactables) {
        val y = if (it.floor >= 0) it.floor * 4f else 0f
        check("interaksi ${it.id} (lantai ${it.floor}) terjangkau", !blocked(it.x, it.z, y, 0.25f))
    }

    println("== Waypoint NPC ==")
    for (npc in world.npcs) {
        val y = if (npc.floor >= 0) npc.floor * 4f else 0f
        val bad = npc.waypoints.count { (wx, wz) -> blocked(wx, wz, y, 0.3f) }
        check("NPC ${npc.role} waypoint bersih ($bad macet)", bad == 0)
    }

    println()
    println("AUDIT: $passed lulus, $failed gagal")
    if (failed > 0) kotlin.system.exitProcess(1)
}
