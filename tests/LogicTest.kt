package tests

import com.hopehospital.life.medical.MedicalAction
import com.hopehospital.life.medical.MedicalSystem
import com.hopehospital.life.medical.Triage
import com.hopehospital.life.model.GameState
import com.hopehospital.life.model.ShiftType
import com.hopehospital.life.model.formatClock
import com.hopehospital.life.model.formatMoney
import com.hopehospital.life.save.SaveSystem
import kotlin.random.Random

private var passed = 0
private var failed = 0

private fun check(name: String, cond: Boolean) {
    if (cond) {
        passed++
        println("  PASS $name")
    } else {
        failed++
        println("  FAIL $name")
    }
}

fun main() {
    println("== Gating kasus per level ==")
    val lv1 = MedicalSystem.casesForLevel(1).map { it.id }
    check("Lv1 hanya flu+gastritis", lv1.toSet() == setOf("flu", "gastritis"))
    val lv3 = MedicalSystem.casesForLevel(3).map { it.id }
    check("Lv3 ada keseleo/fraktur/dehidrasi/keracunan",
        lv3.containsAll(listOf("keseleo", "fraktur", "dehidrasi", "keracunan")))
    check("Lv3 belum trauma/jantung", !lv3.contains("trauma") && !lv3.contains("jantung"))
    val lv6 = MedicalSystem.casesForLevel(6).map { it.id }
    check("Lv6 semua 9 kasus terbuka", lv6.size == 9 && lv6.containsAll(listOf("trauma", "jantung", "heatstroke")))
    check("pasien acak Lv1 selalu kasus Lv1", (1..50).all {
        MedicalSystem.createPatient(1, ShiftType.PAGI, Random(it)).case.minLevel <= 1
    })
    check("pasien paksa keracunan untuk event massal",
        MedicalSystem.createPatient(1, ShiftType.PAGI, Random(1), "keracunan").case.id == "keracunan")

    println("== Triage & timer urgensi ==")
    val red = MedicalSystem.createPatient(6, ShiftType.PAGI, Random(2), "jantung")
    check("jantung = triage MERAH", red.case.triage == Triage.MERAH)
    check("timer merah pagi = 150 dtk", red.urgencyTotal == 150f)
    val redNight = MedicalSystem.createPatient(6, ShiftType.MALAM, Random(2), "jantung")
    check("timer malam lebih ketat (150/1,35)", redNight.urgencyTotal < red.urgencyTotal)
    check("tick belum habis -> false", !red.tick(10f) && red.urgencyLeft == 140f)
    check("tick melewati nol -> true sekali", red.tick(200f))
    check("tick setelah habis -> false lagi", !red.tick(10f))
    val green = MedicalSystem.createPatient(1, ShiftType.PAGI, Random(3), "flu")
    check("flu = HIJAU 450 dtk", green.case.triage == Triage.HIJAU && green.urgencyTotal == 450f)

    println("== Diagnosis & penilaian tindakan ==")
    val flu = MedicalSystem.createPatient(1, ShiftType.PAGI, Random(4), "flu")
    val opts = MedicalSystem.diagnosisOptions(flu.case, Random(5))
    check("3 opsi diagnosis unik, ada yang benar", opts.size == 3 && opts.toSet().size == 3 && opts.contains(flu.case.diagnosis))
    val perfect = MedicalSystem.evaluate(flu, flu.case.diagnosis, MedicalAction.FARMASI)
    check("benar+benar: fee & xp penuh, rep +3",
        perfect.moneyEarned == flu.case.fee && perfect.xpEarned == flu.case.xp && perfect.reputationDelta == 3)
    val partial = MedicalSystem.evaluate(flu, flu.case.diagnosis, MedicalAction.OK)
    check("benar+salah: fee separuh, rep 0", partial.moneyEarned == flu.case.fee / 2 && partial.reputationDelta == 0)
    val wrong = MedicalSystem.evaluate(flu, "Gastritis Akut", MedicalAction.OK)
    check("salah+salah: fee 0, rep -4", wrong.moneyEarned == 0 && wrong.reputationDelta == -4)
    val trauma = MedicalSystem.createPatient(6, ShiftType.MALAM, Random(6), "trauma")
    check("trauma tindakan benar = OK",
        MedicalSystem.evaluate(trauma, trauma.case.diagnosis, MedicalAction.OK).actionCorrect)

    println("== Gaji shift ==")
    check("pagi 0 pasien = 450", MedicalSystem.shiftSalary(ShiftType.PAGI, 0, 0) == 450)
    check("sore gaji x1,2 = 540", MedicalSystem.shiftSalary(ShiftType.SORE, 0, 0) == 540)
    check("malam gaji x1,5 = 675", MedicalSystem.shiftSalary(ShiftType.MALAM, 0, 0) == 675)
    check("bonus ketepatan 100% = +100", MedicalSystem.shiftSalary(ShiftType.PAGI, 4, 4) == 550)
    check("bonus ketepatan 50% = +50", MedicalSystem.shiftSalary(ShiftType.PAGI, 4, 2) == 500)

    println("== Level / XP ==")
    val gs = GameState()
    check("XP naik level di 120", !gs.addXp(119) && gs.level == 1 && gs.addXp(1) && gs.level == 2 && gs.xp == 0)
    gs.addReputation(999)
    check("reputasi clamp 100", gs.reputation == 100)
    gs.addStamina(-999f)
    check("stamina clamp 0", gs.stamina == 0f)

    println("== Save round-trip ==")
    val a = GameState()
    a.resetForNewGame("Sari Wulandari", 3)
    a.level = 7; a.xp = 55; a.money = 12345; a.reputation = 88
    a.stamina = 42.5f; a.mood = 91; a.day = 12; a.clockHour = 21.5f
    a.homeLevel = 2; a.ownCar = true; a.totalPatients = 130; a.correctCases = 101
    a.playerX = 14f; a.playerZ = -35f; a.playerFloor = 1; a.yaw = 123f
    a.shiftActive = true; a.shiftType = ShiftType.MALAM
    a.shiftPatients = 3; a.shiftCorrect = 2; a.shiftEarned = 640; a.shiftXp = 180; a.shiftRepDelta = 2
    val text = SaveSystem.serialize(a)
    val b = GameState()
    check("deserialize sukses", SaveSystem.deserialize(text, b))
    check("nama & avatar sama", b.doctorName == "Sari Wulandari" && b.avatarIndex == 3)
    check("level/xp/uang/reputasi sama", b.level == 7 && b.xp == 55 && b.money == 12345 && b.reputation == 88)
    check("stamina/mood/hari/jam sama", b.stamina == 42.5f && b.mood == 91 && b.day == 12 && b.clockHour == 21.5f)
    check("rumah & mobil sama", b.homeLevel == 2 && b.ownCar)
    check("statistik sama", b.totalPatients == 130 && b.correctCases == 101)
    check("posisi & lantai sama", b.playerX == 14f && b.playerZ == -35f && b.playerFloor == 1 && b.yaw == 123f)
    check("shift sama", b.shiftActive && b.shiftType == ShiftType.MALAM && b.shiftPatients == 3 &&
        b.shiftCorrect == 2 && b.shiftEarned == 640 && b.shiftXp == 180 && b.shiftRepDelta == 2)
    check("serialize ulang identik", SaveSystem.serialize(b) == text)
    check("save kosong ditolak", !SaveSystem.deserialize("", GameState()))
    check("save rusak ditolak", !SaveSystem.deserialize("sampah tanpa sama dengan", GameState()))

    println("== Format uang & jam ==")
    check("750 -> Rp750rb", formatMoney(750) == "Rp750rb")
    check("25000 -> Rp25jt", formatMoney(25000) == "Rp25jt")
    check("1500 -> Rp1,5jt", formatMoney(1500) == "Rp1,5jt")
    check("7.5 -> 07.30", formatClock(7.5f) == "07.30")
    check("23.99 -> 23.59", formatClock(23.99f) == "23.59")

    println()
    println("HASIL: $passed lulus, $failed gagal")
    if (failed > 0) kotlin.system.exitProcess(1)
}
