package com.hopehospital.life.medical

import com.hopehospital.life.model.ShiftType
import kotlin.random.Random

/** Prioritas triage IGD. */
enum class Triage(val label: String, val colorArgb: Int, val urgencySeconds: Float) {
    MERAH("MERAH - Kritis", 0xFFE53935.toInt(), 150f),
    KUNING("KUNING - Mendesak", 0xFFF9A825.toInt(), 280f),
    HIJAU("HIJAU - Ringan", 0xFF43A047.toInt(), 450f)
}

/** Tindakan / rujukan yang bisa dipilih dokter. */
enum class MedicalAction(val label: String, val destination: String) {
    FARMASI("Beri Obat (Farmasi)", "Farmasi"),
    LAB("Periksa Laboratorium", "Laboratorium"),
    XRAY("Foto Rontgen (X-Ray)", "Radiologi"),
    OK("Operasi (Ruang OK)", "Ruang Operasi"),
    ICU("Rawat Intensif (ICU)", "ICU"),
    PULANG("Observasi & Pulang", "Pulang")
}

/** Satu jenis kasus medis. Logika murni, tanpa dependensi LibGDX. */
data class MedicalCase(
    val id: String,
    val diagnosis: String,
    val minLevel: Int,
    val triage: Triage,
    val complaints: List<String>,
    val distractors: List<String>,
    val correctAction: MedicalAction,
    val fee: Int,          // ribu rupiah
    val xp: Int,
    val staminaCost: Float,
    val tempRange: ClosedFloatingPointRange<Float>,
    val hrRange: IntRange,
    val spo2Range: IntRange,
    val sysRange: IntRange
)

data class VitalSigns(val systolic: Int, val diastolic: Int, val tempC: Float, val heartRate: Int, val spo2: Int) {
    fun lines(): List<String> = listOf(
        "Tensi darah : $systolic/$diastolic mmHg",
        "Suhu tubuh  : ${"%.1f".format(tempC).replace('.', ',')} C",
        "Detak jantung: $heartRate x/menit",
        "SpO2        : $spo2 %"
    )
}

/** Pasien yang sedang antre di IGD. */
class Patient(
    val case: MedicalCase,
    val name: String,
    val complaint: String,
    val vitals: VitalSigns,
    var urgencyLeft: Float,
    val urgencyTotal: Float
) {
    var handled: Boolean = false
    /** Timer urgensi menurun; true bila baru saja habis (pasien kritis/pergi). */
    fun tick(dt: Float): Boolean {
        if (handled) return false
        val before = urgencyLeft
        urgencyLeft -= dt
        return before > 0f && urgencyLeft <= 0f
    }
    fun urgencyFraction(): Float = (urgencyLeft / urgencyTotal).coerceIn(0f, 1f)
}

data class TreatmentResult(
    val diagnosisCorrect: Boolean,
    val actionCorrect: Boolean,
    val moneyEarned: Int,
    val xpEarned: Int,
    val reputationDelta: Int,
    val staminaCost: Float,
    val message: String
)

object MedicalSystem {

    val CASES: List<MedicalCase> = listOf(
        MedicalCase(
            id = "flu", diagnosis = "Demam Tinggi / Flu Berat", minLevel = 1, triage = Triage.HIJAU,
            complaints = listOf(
                "Sudah 2 hari demam, badan pegal, hidung mampet, batuk kering.",
                "Panas naik turun sejak kemarin, tenggorokan sakit, lemas."
            ),
            distractors = listOf("Gastritis Akut", "Dehidrasi Berat"),
            correctAction = MedicalAction.FARMASI, fee = 60, xp = 25, staminaCost = 5f,
            tempRange = 38.2f..39.6f, hrRange = 92..112, spo2Range = 95..98, sysRange = 105..125
        ),
        MedicalCase(
            id = "gastritis", diagnosis = "Gastritis Akut", minLevel = 1, triage = Triage.HIJAU,
            complaints = listOf(
                "Perut bagian atas perih dan mual, sering telat makan.",
                "Nyeri ulu hati, kembung, muntah sekali pagi ini."
            ),
            distractors = listOf("Demam Tinggi / Flu Berat", "Keracunan Makanan"),
            correctAction = MedicalAction.FARMASI, fee = 70, xp = 25, staminaCost = 5f,
            tempRange = 36.6f..37.4f, hrRange = 78..95, spo2Range = 97..99, sysRange = 100..120
        ),
        MedicalCase(
            id = "keseleo", diagnosis = "Keseleo Pergelangan Kaki", minLevel = 3, triage = Triage.KUNING,
            complaints = listOf(
                "Kaki terkilir saat futsal, bengkak dan nyeri saat menapak.",
                "Jatuh dari tangga, pergelangan kaki bengkak membiru."
            ),
            distractors = listOf("Fraktur Ringan", "Dehidrasi Berat"),
            correctAction = MedicalAction.XRAY, fee = 110, xp = 40, staminaCost = 7f,
            tempRange = 36.5f..37.2f, hrRange = 80..98, spo2Range = 97..99, sysRange = 110..130
        ),
        MedicalCase(
            id = "fraktur", diagnosis = "Fraktur Ringan Lengan", minLevel = 3, triage = Triage.KUNING,
            complaints = listOf(
                "Tangan nyeri hebat setelah jatuh dari motor, bentuknya agak bengkok.",
                "Lengan tidak bisa digerakkan, bengkak besar setelah terbentur."
            ),
            distractors = listOf("Keseleo Pergelangan Kaki", "Trauma Kecelakaan Lalu Lintas"),
            correctAction = MedicalAction.XRAY, fee = 160, xp = 55, staminaCost = 9f,
            tempRange = 36.6f..37.5f, hrRange = 88..108, spo2Range = 96..99, sysRange = 115..140
        ),
        MedicalCase(
            id = "dehidrasi", diagnosis = "Dehidrasi Berat", minLevel = 3, triage = Triage.KUNING,
            complaints = listOf(
                "Diare dan muntah sejak semalam, sangat haus, mata cekung.",
                "Baru pulang dari luar kota, lemas, bibir kering, jarang buang air kecil."
            ),
            distractors = listOf("Heatstroke", "Gastritis Akut"),
            correctAction = MedicalAction.ICU, fee = 150, xp = 50, staminaCost = 8f,
            tempRange = 37.5f..38.6f, hrRange = 105..125, spo2Range = 94..97, sysRange = 85..105
        ),
        MedicalCase(
            id = "heatstroke", diagnosis = "Heatstroke", minLevel = 4, triage = Triage.MERAH,
            complaints = listOf(
                "Pingsan saat bekerja di bawah terik, kulit panas dan kering.",
                "Suhu badan sangat tinggi setelah lari siang hari, bingung dan mual."
            ),
            distractors = listOf("Dehidrasi Berat", "Demam Tinggi / Flu Berat"),
            correctAction = MedicalAction.ICU, fee = 220, xp = 70, staminaCost = 11f,
            tempRange = 39.8f..41.2f, hrRange = 120..145, spo2Range = 92..96, sysRange = 90..115
        ),
        MedicalCase(
            id = "keracunan", diagnosis = "Keracunan Makanan", minLevel = 2, triage = Triage.KUNING,
            complaints = listOf(
                "Muntah dan diare setelah makan di acara hajatan, perut melilit.",
                "Beberapa tetangga sakit bersamaan setelah makan katering yang sama."
            ),
            distractors = listOf("Gastritis Akut", "Dehidrasi Berat"),
            correctAction = MedicalAction.LAB, fee = 130, xp = 45, staminaCost = 8f,
            tempRange = 37.2f..38.4f, hrRange = 95..118, spo2Range = 95..98, sysRange = 95..115
        ),
        MedicalCase(
            id = "trauma", diagnosis = "Trauma Kecelakaan Lalu Lintas", minLevel = 6, triage = Triage.MERAH,
            complaints = listOf(
                "Korban tabrakan motor, luka di kepala dan perut nyeri, kesadaran menurun.",
                "Dibawa ambulans setelah kecelakaan, perdarahan dan sesak napas."
            ),
            distractors = listOf("Fraktur Ringan Lengan", "Serangan Jantung Akut"),
            correctAction = MedicalAction.OK, fee = 420, xp = 110, staminaCost = 15f,
            tempRange = 36.0f..37.0f, hrRange = 115..140, spo2Range = 88..94, sysRange = 80..100
        ),
        MedicalCase(
            id = "jantung", diagnosis = "Serangan Jantung Akut", minLevel = 6, triage = Triage.MERAH,
            complaints = listOf(
                "Nyeri dada menjalar ke lengan kiri, keringat dingin, sesak.",
                "Dada terasa tertekan berat sejak 30 menit lalu, mual dan pucat."
            ),
            distractors = listOf("Gastritis Akut", "Heatstroke"),
            correctAction = MedicalAction.ICU, fee = 400, xp = 105, staminaCost = 14f,
            tempRange = 36.4f..37.1f, hrRange = 100..135, spo2Range = 89..95, sysRange = 140..180
        )
    )

    private val NAMES = listOf(
        "Budi Santoso", "Siti Rahayu", "Agus Wijaya", "Dewi Lestari", "Rudi Hartono",
        "Maya Putri", "Joko Prasetyo", "Rina Amelia", "Dedi Kurniawan", "Fitri Handayani",
        "Bambang Sutrisno", "Lilis Suryani", "Andi Firmansyah", "Nurul Hidayah", "Eko Purnomo",
        "Sri Wahyuni", "Hendra Gunawan", "Ratna Sari", "Fajar Ramadhan", "Intan Permata"
    )

    fun casesForLevel(level: Int): List<MedicalCase> = CASES.filter { it.minLevel <= level }

    fun caseById(id: String): MedicalCase? = CASES.firstOrNull { it.id == id }

    /** Buat pasien acak sesuai level dokter & shift (urgensi lebih ketat di shift berat). */
    fun createPatient(level: Int, shift: ShiftType, random: Random = Random.Default, forcedCaseId: String? = null): Patient {
        val pool = casesForLevel(level)
        val case = forcedCaseId?.let { caseById(it) } ?: pool[random.nextInt(pool.size)]
        val vitals = VitalSigns(
            systolic = random.nextInt(case.sysRange.first, case.sysRange.last + 1),
            diastolic = random.nextInt(55, 95),
            tempC = case.tempRange.start + random.nextFloat() * (case.tempRange.endInclusive - case.tempRange.start),
            heartRate = random.nextInt(case.hrRange.first, case.hrRange.last + 1),
            spo2 = random.nextInt(case.spo2Range.first, case.spo2Range.last + 1)
        )
        val urgency = case.triage.urgencySeconds / shift.urgencyMultiplier
        return Patient(
            case = case,
            name = NAMES[random.nextInt(NAMES.size)],
            complaint = case.complaints[random.nextInt(case.complaints.size)],
            vitals = vitals,
            urgencyLeft = urgency,
            urgencyTotal = urgency
        )
    }

    /** Tiga opsi diagnosis (1 benar + 2 pengecoh) teracak. */
    fun diagnosisOptions(case: MedicalCase, random: Random = Random.Default): List<String> =
        (listOf(case.diagnosis) + case.distractors).shuffled(random)

    /** Nilai hasil penanganan pasien. */
    fun evaluate(patient: Patient, chosenDiagnosis: String, chosenAction: MedicalAction): TreatmentResult {
        val diagOk = chosenDiagnosis == patient.case.diagnosis
        val actOk = chosenAction == patient.case.correctAction
        val c = patient.case
        return when {
            diagOk && actOk -> TreatmentResult(
                true, true, c.fee, c.xp, +3, c.staminaCost,
                "Tepat! Diagnosis dan tindakan benar. Pasien dirujuk ke ${chosenAction.destination} dan membaik."
            )
            diagOk || actOk -> TreatmentResult(
                diagOk, actOk, c.fee / 2, c.xp / 2, 0, c.staminaCost,
                if (diagOk) "Diagnosis benar, tapi tindakan kurang tepat. Pasien tetap ditangani tim jaga."
                else "Tindakan membantu, tapi diagnosis meleset. Pelajari lagi gejalanya ya, Dok."
            )
            else -> TreatmentResult(
                false, false, 0, c.xp / 4, -4, c.staminaCost,
                "Diagnosis dan tindakan salah. Pasien dirujuk ulang, reputasi RS turun."
            )
        }
    }

    /** Gaji akhir shift: gaji pokok x multiplier + bonus ketepatan. */
    fun shiftSalary(shift: ShiftType, patientsHandled: Int, correct: Int): Int {
        val base = (shift.baseSalary * shift.salaryMultiplier).toInt()
        val accuracyBonus = if (patientsHandled > 0) (correct * 100 / patientsHandled) else 0
        return base + accuracyBonus
    }
}
