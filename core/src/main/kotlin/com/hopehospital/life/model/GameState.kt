package com.hopehospital.life.model

/** Pilihan shift kerja. Multiplier gaji & urgensi berbeda per shift. */
enum class ShiftType(
    val label: String,
    val startHour: Float,
    val endHour: Float,
    val salaryMultiplier: Float,
    val urgencyMultiplier: Float,
    val maxQueue: Int,
    val baseSalary: Int // ribu rupiah
) {
    PAGI("Pagi", 7f, 15f, 1.0f, 1.0f, 4, 450),
    SORE("Siang/Sore", 15f, 23f, 1.2f, 1.15f, 5, 450),
    MALAM("Malam", 23f, 7f, 1.5f, 1.35f, 3, 450);

    fun jamLabel(): String = "%02d.00-%02d.00".format(startHour.toInt(), endHour.toInt())
}

/** Avatar dokter: jenis kelamin + warna jas/kulit. */
data class AvatarOption(
    val label: String,
    val female: Boolean,
    val coatColor: Int,   // ARGB
    val skinColor: Int,
    val hairColor: Int
)

object Avatars {
    val OPTIONS = listOf(
        AvatarOption("Dokter Pria - Jas Putih", false, 0xFFFFFFFF.toInt(), 0xFFE8B48C.toInt(), 0xFF2B2118.toInt()),
        AvatarOption("Dokter Wanita - Jas Putih", true, 0xFFFFFFFF.toInt(), 0xFFF2C9A0.toInt(), 0xFF4A2C17.toInt()),
        AvatarOption("Dokter Pria - Jas Teal", false, 0xFF0E7C86.toInt(), 0xFFC68642.toInt(), 0xFF14100C.toInt()),
        AvatarOption("Dokter Wanita - Jas Teal", true, 0xFF0E7C86.toInt(), 0xFFD9A066.toInt(), 0xFF1C1410.toInt())
    )
}

/**
 * Seluruh state permainan yang bisa disimpan.
 * Uang dalam satuan ribu rupiah (750 = Rp750 ribu).
 */
class GameState {
    var doctorName: String = ""
    var avatarIndex: Int = 0
    var level: Int = 1
    var xp: Int = 0
    var money: Int = 750
    var reputation: Int = 50          // 0..100
    var stamina: Float = 100f         // 0..100
    var mood: Int = 70                // 0..100
    var day: Int = 1
    var clockHour: Float = 7f         // 0..24
    var homeLevel: Int = 0            // 0..3 upgrade rumah
    var ownCar: Boolean = false
    var totalPatients: Int = 0
    var correctCases: Int = 0

    // Posisi pemain (disimpan)
    var playerX: Float = 0f
    var playerZ: Float = -2f
    var playerFloor: Int = 0          // lantai RS 0..2 (0 = lantai 1 / luar)
    var yaw: Float = 180f

    // Shift aktif (tidak wajib persisten, tapi disimpan agar lanjut mulus)
    var shiftActive: Boolean = false
    var shiftType: ShiftType = ShiftType.PAGI
    var shiftPatients: Int = 0
    var shiftCorrect: Int = 0
    var shiftEarned: Int = 0
    var shiftXp: Int = 0
    var shiftRepDelta: Int = 0

    fun xpForNextLevel(): Int = level * 120

    /** Tambah XP, naik level bila cukup. Mengembalikan true bila naik level. */
    fun addXp(amount: Int): Boolean {
        xp += amount
        var leveled = false
        while (xp >= xpForNextLevel()) {
            xp -= xpForNextLevel()
            level++
            leveled = true
        }
        return leveled
    }

    fun addReputation(delta: Int) {
        reputation = (reputation + delta).coerceIn(0, 100)
    }

    fun addStamina(delta: Float) {
        stamina = (stamina + delta).coerceIn(0f, 100f)
    }

    fun resetForNewGame(name: String, avatar: Int) {
        doctorName = name
        avatarIndex = avatar
        level = 1; xp = 0; money = 750; reputation = 50
        stamina = 100f; mood = 70; day = 1; clockHour = 7f
        homeLevel = 0; ownCar = false
        totalPatients = 0; correctCases = 0
        playerX = 0f; playerZ = -2f; playerFloor = 0; yaw = 180f
        shiftActive = false; shiftPatients = 0; shiftCorrect = 0
        shiftEarned = 0; shiftXp = 0; shiftRepDelta = 0
    }
}

/** Format uang ribu rupiah -> "Rp750rb" / "Rp25,0jt". */
fun formatMoney(ribu: Int): String {
    val sign = if (ribu < 0) "-" else ""
    val v = kotlin.math.abs(ribu)
    return if (v >= 1000) {
        val jt = v / 1000f
        val s = if (jt % 1f == 0f) jt.toInt().toString() else "%.1f".format(jt).replace('.', ',')
        "${sign}Rp${s}jt"
    } else {
        "${sign}Rp${v}rb"
    }
}

fun formatClock(hour: Float): String {
    val h = ((hour.toInt() % 24) + 24) % 24
    val m = ((hour - hour.toInt()) * 60).toInt().coerceIn(0, 59)
    return "%02d.%02d".format(h, m)
}
