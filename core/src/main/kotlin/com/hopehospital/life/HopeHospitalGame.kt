package com.hopehospital.life

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.math.Vector3
import com.hopehospital.life.medical.MedicalAction
import com.hopehospital.life.medical.MedicalSystem
import com.hopehospital.life.medical.Patient
import com.hopehospital.life.medical.TreatmentResult
import com.hopehospital.life.medical.Triage
import com.hopehospital.life.model.Avatars
import com.hopehospital.life.model.GameState
import com.hopehospital.life.model.ShiftType
import com.hopehospital.life.model.formatClock
import com.hopehospital.life.model.formatMoney
import com.hopehospital.life.render.WorldRenderer
import com.hopehospital.life.save.SaveSystem
import com.hopehospital.life.ui.Hud
import com.hopehospital.life.world.Interactable
import com.hopehospital.life.world.Npc
import com.hopehospital.life.world.Palette
import com.hopehospital.life.world.WorldBuilder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Hope Hospital: Doctor Life Simulator (RS Harapan).
 * Orkestrasi: layar buat karakter -> prolog -> kota open world + RS 3 lantai
 * + rumah pribadi dalam satu scene 3D first-person tanpa loading.
 */
class HopeHospitalGame : ApplicationAdapter() {

    private enum class Screen { CREATE, PROLOG, PLAY }
    private enum class Overlay { NONE, MEDICAL, SHIFT_SELECT, LIFT, STAIRS, RECAP, PAUSE, CONFIRM_NEW, DEALER, UPGRADE, INFO }

    private lateinit var renderer: WorldRenderer
    private lateinit var hud: Hud
    private lateinit var camera: PerspectiveCamera
    private lateinit var world: WorldBuilder.World

    private val state = GameState()
    private var screen = Screen.CREATE
    private var overlay = Overlay.NONE

    // buat karakter
    private var nameInput = ""
    private var avatarSel = 0
    private var hasSave = false

    // pemain
    private var px = 0f
    private var pz = -2f
    private var floor = 0
    private var yaw = 0f
    private var pitch = 0f
    private var eyeY = 1.65f
    private var walkPhase = 0f
    private var movingNow = false

    // kendaraan
    private var riding = 0 // 0 jalan, 1 motor, 2 mobil
    private var motorX = 6f; private var motorZ = -14.6f; private var motorYaw = 90f
    private var carX = 56f; private var carZ = -20f; private var carYaw = 90f

    // pasien & shift
    private val patients = mutableListOf<Patient>()
    private var spawnTimer = 10f
    private var shiftElapsedHours = 0f
    private var currentPatient: Patient? = null
    private var medicalStage = 0
    private var diagnosisOptions: List<String> = emptyList()
    private var chosenDiagnosis = ""
    private var treatmentResult: TreatmentResult? = null

    // event kota & cuaca
    private var eventTimer = 50f
    private var rainTimer = 0f
    private var rushTimer = 0f
    private val traffic = mutableListOf<FloatArray>() // x, z, speed, colorIdx

    // UI
    private var toast = ""
    private var toastTimer = 0f
    private var infoTitle = ""
    private var infoBody = ""
    private var autosaveTimer = 30f
    private var recapSalary = 0

    // input sentuh
    private val pointerPrev = BooleanArray(10)
    private var joyPointer = -1
    private var joyX = 0f
    private var joyY = 0f
    private var lookPointer = -1
    private var lookLastX = 0f
    private var lookLastY = 0f
    private var runHeld = false

    // audio
    private var cityMusic: Music? = null
    private var hospitalMusic: Music? = null
    private var inHospitalAudio = false

    private val random = Random(System.nanoTime())
    private val tmpV = Vector3()

    override fun create() {
        renderer = WorldRenderer()
        hud = Hud()
        camera = PerspectiveCamera(67f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        camera.near = 0.1f
        camera.far = 240f
        world = WorldBuilder.build()
        hasSave = SaveSystem.hasSave()
        // lalu lintas kota
        traffic.add(floatArrayOf(-60f, -10.2f, 9f, 0f))
        traffic.add(floatArrayOf(10f, -10.2f, 11f, 1f))
        traffic.add(floatArrayOf(60f, -5.8f, -10f, 2f))
        traffic.add(floatArrayOf(-20f, -5.8f, -8f, 3f))
        try {
            cityMusic = Gdx.audio.newMusic(Gdx.files.internal("audio/city_ambient.wav")).apply {
                isLooping = true; volume = 0.32f; play()
            }
            hospitalMusic = Gdx.audio.newMusic(Gdx.files.internal("audio/hospital_ambient.wav")).apply {
                isLooping = true; volume = 0.3f
            }
        } catch (e: Exception) {
            // audio opsional, game tetap jalan
        }
    }

    override fun resize(width: Int, height: Int) {
        camera.viewportWidth = width.toFloat()
        camera.viewportHeight = height.toFloat()
        camera.update()
    }

    // ============================================================ loop utama
    override fun render() {
        val dt = minOf(Gdx.graphics.deltaTime, 0.05f)
        val w = Gdx.graphics.width.toFloat()
        val h = Gdx.graphics.height.toFloat()

        handleInput(dt, w, h)
        if (screen == Screen.PLAY && overlay != Overlay.PAUSE) update(dt)
        if (toastTimer > 0f) toastTimer -= dt

        // langit & cahaya sesuai jam
        val daylight = daylightFactor(state.clockHour)
        val inside = WorldBuilder.insideHospital(px, pz) && screen == Screen.PLAY
        renderer.setDaylight(if (inside) maxOf(daylight, 0.92f) else daylight)
        val sky = skyColor(state.clockHour, rainTimer > 0f)
        Gdx.gl.glClearColor(sky.r, sky.g, sky.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)

        updateCamera(dt)
        renderWorld()
        hud.beginFrame()
        when (screen) {
            Screen.CREATE -> drawCreate(w, h)
            Screen.PROLOG -> drawProlog(w, h)
            Screen.PLAY -> drawPlayHud(w, h)
        }
        if (rainTimer > 0f && screen == Screen.PLAY && !inside) drawRain(w, h)
        hud.flush(w, h)
    }

    private fun daylightFactor(hour: Float): Float = when {
        hour in 7f..17f -> 1f
        hour in 5.5f..7f -> 0.35f + (hour - 5.5f) / 1.5f * 0.65f
        hour in 17f..19f -> 1f - (hour - 17f) / 2f * 0.75f
        else -> 0.22f
    }

    private fun skyColor(hour: Float, raining: Boolean): Color {
        val d = daylightFactor(hour)
        val base = Color(0.25f + 0.35f * d, 0.45f + 0.32f * d, 0.65f + 0.25f * d, 1f)
        if (raining) base.lerp(Color(0.35f, 0.4f, 0.45f, 1f), 0.65f)
        return base
    }

    // ============================================================ update
    private fun update(dt: Float) {
        // jam game: 1 jam = 40 detik nyata
        val hourDelta = dt / 40f
        state.clockHour += hourDelta
        if (state.clockHour >= 24f) {
            state.clockHour -= 24f
            state.day++
            showToast("Hari ke-${state.day} dimulai. Semangat, dr. ${state.doctorName}!")
        }
        // shift
        if (state.shiftActive) {
            shiftElapsedHours += hourDelta
            state.addStamina(-dt * 0.02f)
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnTimer = 16f + random.nextFloat() * 12f
                if (patients.size < state.shiftType.maxQueue) spawnPatient()
            }
            if (overlay != Overlay.MEDICAL) tickPatients(dt)
            if (shiftElapsedHours >= 8f) endShift()
        }
        // NPC
        for (npc in world.npcs) npc.tick(dt)
        // lalu lintas
        val speedMul = if (rushTimer > 0f) 1.7f else 1f
        for (car in traffic) {
            car[0] += car[2] * speedMul * dt
            if (car[0] > 92f) car[0] = -92f
            if (car[0] < -92f) car[0] = 92f
        }
        if (rainTimer > 0f) rainTimer -= dt
        if (rushTimer > 0f) rushTimer -= dt
        // event kota acak
        eventTimer -= dt
        if (eventTimer <= 0f) {
            eventTimer = 55f + random.nextFloat() * 45f
            cityEvent()
        }
        // mood perlahan menuju netral
        // autosave
        autosaveTimer -= dt
        if (autosaveTimer <= 0f) {
            autosaveTimer = 30f
            persist()
        }
        // audio zona
        val inside = WorldBuilder.insideHospital(px, pz)
        if (inside != inHospitalAudio) {
            inHospitalAudio = inside
            try {
                if (inside) { cityMusic?.pause(); hospitalMusic?.play() }
                else { hospitalMusic?.pause(); cityMusic?.play() }
            } catch (e: Exception) { }
        }
    }

    private fun tickPatients(dt: Float) {
        val expired = mutableListOf<Patient>()
        for (p in patients) {
            if (p.tick(dt)) expired.add(p)
        }
        for (p in expired) {
            patients.remove(p)
            state.addReputation(-5)
            state.shiftRepDelta -= 5
            showToast("Pasien ${p.name} (${p.case.triage.label}) menunggu terlalu lama! Reputasi -5")
        }
    }

    private fun spawnPatient(forcedCaseId: String? = null) {
        if (patients.size >= WorldBuilder.QUEUE_SPOTS.size) return
        val p = MedicalSystem.createPatient(state.level, state.shiftType, random, forcedCaseId)
        patients.add(p)
        showToast("Pasien baru di IGD: ${p.name} [${p.case.triage.label}]")
    }

    private fun cityEvent() {
        when (random.nextInt(5)) {
            0 -> {
                rainTimer = 70f
                showToast("Hujan deras mengguyur kota. Hati-hati di jalan!")
                if (state.shiftActive && patients.size < state.shiftType.maxQueue) spawnPatient()
            }
            1 -> {
                showToast("Cuaca panas ekstrem! Warga berisiko dehidrasi.")
                if (state.shiftActive && state.level >= 3) spawnPatient(if (state.level >= 4) "heatstroke" else "dehidrasi")
            }
            2 -> {
                rushTimer = 60f
                showToast("Jam sibuk! Jalan raya padat merayap.")
            }
            3 -> {
                showToast("Kecelakaan lalu lintas di jalan raya! Korban dibawa ke IGD.")
                if (state.shiftActive) spawnPatient(if (state.level >= 6) "trauma" else "fraktur")
            }
            else -> {
                showToast("Keracunan makanan massal dari hajatan warga!")
                if (state.shiftActive) {
                    repeat(3) { if (patients.size < WorldBuilder.QUEUE_SPOTS.size) spawnPatient("keracunan") }
                }
            }
        }
    }

    private fun startShift(type: ShiftType) {
        state.shiftType = type
        state.shiftActive = true
        state.shiftPatients = 0
        state.shiftCorrect = 0
        state.shiftEarned = 0
        state.shiftXp = 0
        state.shiftRepDelta = 0
        state.clockHour = type.startHour
        shiftElapsedHours = 0f
        spawnTimer = 14f
        patients.clear()
        repeat(if (type == ShiftType.MALAM) 2 else 3) { spawnPatient() }
        overlay = Overlay.NONE
        showToast("Shift ${type.label} (${type.jamLabel()}) dimulai. Tangani pasien di IGD lantai 1!")
        persist()
    }

    private fun endShift() {
        recapSalary = MedicalSystem.shiftSalary(state.shiftType, state.shiftPatients, state.shiftCorrect)
        state.money += recapSalary
        state.shiftActive = false
        patients.clear()
        currentPatient = null
        overlay = Overlay.RECAP
        persist()
    }

    private fun persist() {
        if (state.doctorName.isBlank()) return
        state.playerX = px; state.playerZ = pz
        state.playerFloor = floor; state.yaw = yaw
        SaveSystem.save(state)
        hasSave = true
    }

    private fun showToast(msg: String) {
        toast = msg
        toastTimer = 4.5f
    }

    private fun showInfo(title: String, body: String) {
        infoTitle = title
        infoBody = body
        overlay = Overlay.INFO
    }

    // ============================================================ input
    private fun handleInput(dt: Float, w: Float, h: Float) {
        // keyboard
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Input.Keys.BACK) ||
            Gdx.input.isKeyJustPressed(Input.Keys.P)
        ) {
            when {
                overlay != Overlay.NONE && overlay != Overlay.RECAP -> overlay = Overlay.NONE
                screen == Screen.PLAY -> overlay = Overlay.PAUSE
            }
        }
        if (screen == Screen.PLAY && overlay == Overlay.NONE) {
            var mx = 0f; var mz = 0f
            if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) mz += 1f
            if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) mz -= 1f
            if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) mx -= 1f
            if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) mx += 1f
            if (Gdx.input.isKeyPressed(Input.Keys.Q)) yaw -= 110f * dt
            if (Gdx.input.isKeyPressed(Input.Keys.E)) yaw += 110f * dt
            val run = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT)
            if (mx != 0f || mz != 0f) movePlayer(mx, mz, run, dt)
            else movingNow = false
            if (Gdx.input.isKeyJustPressed(Input.Keys.F) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE) ||
                Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
            ) tryInteract()
        }

        // sentuh / mouse
        runHeld = false
        for (i in 0 until 10) {
            val touched = Gdx.input.isTouched(i)
            val tx = Gdx.input.getX(i).toFloat()
            val ty = h - Gdx.input.getY(i).toFloat() // koordinat UI
            if (touched && !pointerPrev[i]) {
                // sentuhan baru: tombol dulu
                val btn = hud.hitButton(tx, ty)
                if (btn != null) {
                    onButton(btn)
                } else if (screen == Screen.PLAY && overlay == Overlay.NONE) {
                    if (tx < w * 0.42f && ty < h * 0.58f && joyPointer == -1) {
                        joyPointer = i
                    } else if (lookPointer == -1) {
                        lookPointer = i
                        lookLastX = tx; lookLastY = ty
                    }
                }
            }
            if (touched && screen == Screen.PLAY && overlay == Overlay.NONE) {
                if (i == joyPointer) {
                    val baseX = 135f; val baseY = 135f
                    var dx = (tx - baseX) / 62f
                    var dy = (ty - baseY) / 62f
                    val len = sqrt(dx * dx + dy * dy)
                    if (len > 1f) { dx /= len; dy /= len }
                    joyX = dx; joyY = dy
                } else if (i == lookPointer) {
                    yaw += (tx - lookLastX) * 0.22f
                    pitch = (pitch + (ty - lookLastY) * 0.18f).coerceIn(-55f, 55f)
                    lookLastX = tx; lookLastY = ty
                }
                // tombol LARI ditahan
                val runBtn = hud.buttons["lari"]
                if (runBtn != null && runBtn.contains(tx, ty)) runHeld = true
            }
            if (!touched && pointerPrev[i]) {
                if (i == joyPointer) { joyPointer = -1; joyX = 0f; joyY = 0f }
                if (i == lookPointer) lookPointer = -1
            }
            pointerPrev[i] = touched
        }
        // gerak dari joystick
        if (screen == Screen.PLAY && overlay == Overlay.NONE && joyPointer != -1 &&
            (abs(joyX) > 0.12f || abs(joyY) > 0.12f)
        ) {
            movePlayer(joyX, joyY, runHeld, dt)
        } else if (screen == Screen.PLAY && overlay == Overlay.NONE && joyPointer == -1) {
            // movingNow diatur keyboard di atas; jangan timpa bila keyboard aktif
            if (!Gdx.input.isKeyPressed(Input.Keys.W) && !Gdx.input.isKeyPressed(Input.Keys.A) &&
                !Gdx.input.isKeyPressed(Input.Keys.S) && !Gdx.input.isKeyPressed(Input.Keys.D)
            ) movingNow = false
        }
    }

    private fun movePlayer(inputX: Float, inputY: Float, run: Boolean, dt: Float) {
        val yawRad = Math.toRadians(yaw.toDouble())
        val fx = sin(yawRad).toFloat(); val fz = -cos(yawRad).toFloat()
        val rx = cos(yawRad).toFloat(); val rz = sin(yawRad).toFloat()
        var vx = fx * inputY + rx * inputX
        var vz = fz * inputY + rz * inputX
        val len = sqrt(vx * vx + vz * vz)
        if (len < 0.01f) { movingNow = false; return }
        vx /= len; vz /= len
        val staminaFactor = if (state.stamina < 15f && riding == 0) 0.65f else 1f
        val speed = when (riding) {
            1 -> if (run) 15f else 11f
            2 -> if (run) 19f else 14f
            else -> (if (run) 6.6f else 4.3f) * staminaFactor
        }
        var nx = px + vx * speed * dt
        var nz = pz + vz * speed * dt
        nx = nx.coerceIn(-WorldBuilder.WORLD_BOUND + 1f, WorldBuilder.WORLD_BOUND - 1f)
        nz = nz.coerceIn(-WorldBuilder.WORLD_BOUND + 1f, WorldBuilder.WORLD_BOUND - 1f)
        // kendaraan tidak boleh masuk gedung
        if (riding != 0 && (WorldBuilder.insideHospital(nx, nz) || WorldBuilder.insideHome(nx, nz))) {
            movingNow = false
            return
        }
        // tabrakan lingkaran vs AABB
        val radius = when (riding) { 2 -> 1.15f; 1 -> 0.55f; else -> 0.45f }
        val feetY = if (WorldBuilder.insideHospital(px, pz)) floor * WorldBuilder.FLOOR_HEIGHT else 0f
        repeat(2) {
            for (b in world.boxes) {
                if (!b.collider) continue
                if (b.minHomeLevel >= 0 && state.homeLevel < b.minHomeLevel) continue
                if (b.maxY <= feetY + 0.25f || b.minY >= feetY + 1.7f) continue
                val closestX = nx.coerceIn(b.minX, b.maxX)
                val closestZ = nz.coerceIn(b.minZ, b.maxZ)
                val dx = nx - closestX
                val dz = nz - closestZ
                val d2 = dx * dx + dz * dz
                if (d2 < radius * radius) {
                    if (d2 > 0.0001f) {
                        val d = sqrt(d2)
                        nx = closestX + dx / d * radius
                        nz = closestZ + dz / d * radius
                    } else {
                        // pusat di dalam kotak: dorong keluar lewat sisi terdekat
                        val pushL = nx - (b.minX - radius)
                        val pushR = (b.maxX + radius) - nx
                        val pushD = nz - (b.minZ - radius)
                        val pushU = (b.maxZ + radius) - nz
                        val m = minOf(pushL, pushR, pushD, pushU)
                        when (m) {
                            pushL -> nx = b.minX - radius
                            pushR -> nx = b.maxX + radius
                            pushD -> nz = b.minZ - radius
                            else -> nz = b.maxZ + radius
                        }
                    }
                }
            }
        }
        px = nx; pz = nz
        movingNow = true
        walkPhase += dt * speed * 1.9f
        if (riding == 1) {
            motorX = px; motorZ = pz
            motorYaw = Math.toDegrees(atan2(vx.toDouble(), vz.toDouble())).toFloat()
        } else if (riding == 2) {
            carX = px; carZ = pz
            carYaw = Math.toDegrees(atan2(vx.toDouble(), vz.toDouble())).toFloat()
        }
        if (!WorldBuilder.insideHospital(px, pz)) floor = 0
    }

    // ============================================================ interaksi
    private fun nearestInteractable(): Interactable? {
        var best: Interactable? = null
        var bestDist = Float.MAX_VALUE
        val insideHosp = WorldBuilder.insideHospital(px, pz)
        for (it in world.interactables) {
            if (it.floor >= 0) {
                if (!insideHosp || it.floor != floor) continue
            } else if (insideHosp) continue
            var ix = it.x; var iz = it.z
            when (it.id) {
                "motor" -> { ix = motorX; iz = motorZ }
                "mobil" -> { if (!state.ownCar) continue; ix = carX; iz = carZ }
            }
            val d = sqrt((px - ix) * (px - ix) + (pz - iz) * (pz - iz))
            if (d < it.radius && d < bestDist) { bestDist = d; best = it }
        }
        return best
    }

    private fun nearestPatient(): Patient? {
        if (!WorldBuilder.insideHospital(px, pz) || floor != 0) return null
        var best: Patient? = null
        var bestDist = 3.2f
        patients.forEachIndexed { idx, _ ->
            val (sx, sz) = WorldBuilder.QUEUE_SPOTS[idx]
            val d = sqrt((px - sx) * (px - sx) + (pz - sz) * (pz - sz))
            if (d < bestDist) { bestDist = d; best = patients[idx] }
        }
        return best
    }

    private fun tryInteract() {
        val patient = nearestPatient()
        if (patient != null) {
            if (!state.shiftActive) {
                showToast("Mulai shift dulu di Administrasi untuk menangani pasien.")
                return
            }
            if (state.stamina < 5f) {
                showToast("Stamina habis! Makan di kantin atau istirahat dulu.")
                return
            }
            currentPatient = patient
            medicalStage = 0
            chosenDiagnosis = ""
            treatmentResult = null
            diagnosisOptions = MedicalSystem.diagnosisOptions(patient.case, random)
            overlay = Overlay.MEDICAL
            return
        }
        val it = nearestInteractable() ?: return
        when (it.id) {
            "admin" -> overlay = Overlay.SHIFT_SELECT
            "lift" -> overlay = Overlay.LIFT
            "tangga" -> overlay = Overlay.STAIRS
            "dealer" -> overlay = Overlay.DEALER
            "upgrade_rumah" -> overlay = Overlay.UPGRADE
            "farmasi" -> buyBoost("Vitamin dari Farmasi", 20, 25f, 0)
            "apotek" -> buyBoost("Obat & minuman energi dari Apotek", 15, 20f, 5)
            "kantin" -> buyBoost("Makan siang di Kantin RS", 18, 40f, 8)
            "istirahat" -> {
                state.addStamina(35f)
                state.mood = (state.mood + 5).coerceAtMost(100)
                advanceClock(0.5f)
                showToast("Istirahat 30 menit. Stamina +35.")
            }
            "tidur" -> {
                if (state.shiftActive) {
                    showToast("Tidak bisa tidur saat shift aktif. Selesaikan shift dulu ya.")
                } else {
                    state.stamina = 100f
                    state.mood = (state.mood + 25).coerceAtMost(100)
                    state.day++
                    state.clockHour = 7f
                    showToast("Tidur nyenyak di rumah. Hari ke-${state.day}, stamina & mood pulih penuh!")
                    persist()
                }
            }
            "dapur" -> {
                state.addStamina(30f)
                advanceClock(0.25f)
                showToast("Masak dan makan di dapur rumah. Stamina +30.")
            }
            "sofa" -> {
                state.addStamina(10f)
                state.mood = (state.mood + 10).coerceAtMost(100)
                showToast("Santai sebentar di sofa. Mood membaik.")
            }
            "motor" -> {
                if (riding == 1) { riding = 0; showToast("Turun dari motor.") }
                else if (riding == 0) { riding = 1; px = motorX; pz = motorZ; showToast("Naik motor. Lebih cepat keliling kota!") }
            }
            "mobil" -> {
                if (riding == 2) { riding = 0; showToast("Turun dari mobil.") }
                else if (riding == 0) { riding = 2; px = carX; pz = carZ; showToast("Naik mobil. Nyaman dan cepat!") }
            }
            "igd_info" -> {
                val list = if (patients.isEmpty()) "Tidak ada pasien antre saat ini."
                else patients.joinToString("\n") { "- ${it.name} [${it.case.triage.label}] sisa ${it.urgencyLeft.toInt()} dtk" }
                showInfo("Papan Triage IGD", "Prioritas: MERAH kritis, KUNING mendesak, HIJAU ringan.\n\n$list")
            }
            "poli_info" -> showInfo("Poli Umum & Spesialis", "Rawat jalan lantai 2. Pasien rujukan ringan dari IGD dilayani di sini oleh dokter poli.")
            "lab_info" -> showInfo("Laboratorium", "Pemeriksaan darah & toksikologi. Kasus keracunan makanan dirujuk ke sini untuk uji lab.")
            "xray_info" -> showInfo("Radiologi / X-Ray", "Foto rontgen untuk keseleo dan fraktur. Hasilnya menentukan perlu gips atau tidak.")
            "icu_info" -> showInfo("ICU", "Rawat intensif untuk pasien kritis: serangan jantung, heatstroke, dehidrasi berat.")
            "ok_info" -> showInfo("Ruang Operasi (OK)", "Operasi darurat, terutama trauma kecelakaan lalu lintas. Steril dan siaga 24 jam.")
        }
    }

    private fun buyBoost(label: String, cost: Int, staminaGain: Float, moodGain: Int) {
        if (state.money < cost) {
            showToast("Uang tidak cukup (${formatMoney(cost)}).")
            return
        }
        state.money -= cost
        state.addStamina(staminaGain)
        state.mood = (state.mood + moodGain).coerceAtMost(100)
        showToast("$label. Stamina +${staminaGain.toInt()} (-${formatMoney(cost)})")
    }

    private fun advanceClock(hours: Float) {
        state.clockHour += hours
        if (state.shiftActive) shiftElapsedHours += hours
        if (state.clockHour >= 24f) {
            state.clockHour -= 24f
            state.day++
        }
    }

    // ============================================================ tombol UI
    private fun onButton(id: String) {
        when {
            id == "aksi" -> tryInteract()
            id == "pause" -> overlay = Overlay.PAUSE
            id == "input_nama" -> {
                Gdx.input.getTextInput(object : Input.TextInputListener {
                    override fun input(text: String) { nameInput = text.trim().take(18) }
                    override fun canceled() {}
                }, "Nama Dokter", nameInput, "cth: Sari")
            }
            id.startsWith("avatar_") -> avatarSel = id.removePrefix("avatar_").toInt()
            id == "mulai" -> {
                if (nameInput.isBlank()) {
                    showToast("Isi nama dokter dulu ya.")
                } else if (hasSave) {
                    overlay = Overlay.CONFIRM_NEW
                } else {
                    beginNewGame()
                }
            }
            id == "lanjutkan" -> {
                if (SaveSystem.load(state)) {
                    px = state.playerX; pz = state.playerZ
                    floor = state.playerFloor; yaw = state.yaw
                    nameInput = state.doctorName
                    avatarSel = state.avatarIndex
                    screen = Screen.PLAY
                    overlay = Overlay.NONE
                    showToast("Selamat datang kembali, dr. ${state.doctorName}!")
                } else {
                    showToast("Save tidak ditemukan.")
                    hasSave = false
                }
            }
            id == "confirm_new_yes" -> beginNewGame()
            id == "confirm_new_no" -> overlay = Overlay.NONE
            id == "prolog_lanjut" -> {
                screen = Screen.PLAY
                overlay = Overlay.SHIFT_SELECT
            }
            id.startsWith("shift_") -> {
                val type = ShiftType.valueOf(id.removePrefix("shift_"))
                startShift(type)
            }
            id == "shift_nanti" -> overlay = Overlay.NONE
            id == "shift_akhiri" -> endShift()
            id.startsWith("lift_") -> {
                floor = id.removePrefix("lift_").toInt()
                px = 21.5f; pz = -35f
                overlay = Overlay.NONE
                showToast("Lift tiba di Lantai ${floor + 1}.")
            }
            id == "tangga_naik" -> {
                if (floor < 2) { floor++; px = -21.5f; pz = -35f; showToast("Naik tangga ke Lantai ${floor + 1}.") }
                overlay = Overlay.NONE
            }
            id == "tangga_turun" -> {
                if (floor > 0) { floor--; px = -21.5f; pz = -35f; showToast("Turun tangga ke Lantai ${floor + 1}.") }
                overlay = Overlay.NONE
            }
            id == "med_lanjut" -> medicalStage = 1
            id.startsWith("diag_") -> {
                chosenDiagnosis = diagnosisOptions[id.removePrefix("diag_").toInt()]
                medicalStage = 2
            }
            id.startsWith("act_") -> {
                val action = MedicalAction.valueOf(id.removePrefix("act_"))
                val patient = currentPatient ?: return
                val result = MedicalSystem.evaluate(patient, chosenDiagnosis, action)
                treatmentResult = result
                patient.handled = true
                state.money += result.moneyEarned
                state.addReputation(result.reputationDelta)
                state.addStamina(-result.staminaCost)
                state.totalPatients++
                state.shiftPatients++
                state.shiftEarned += result.moneyEarned
                state.shiftXp += result.xpEarned
                state.shiftRepDelta += result.reputationDelta
                if (result.diagnosisCorrect && result.actionCorrect) {
                    state.correctCases++
                    state.shiftCorrect++
                }
                val leveled = state.addXp(result.xpEarned)
                if (leveled) showToast("Naik level! Sekarang Level ${state.level}. Kasus baru terbuka.")
                medicalStage = 3
                persist()
            }
            id == "med_selesai" -> {
                currentPatient?.let { patients.remove(it) }
                currentPatient = null
                overlay = Overlay.NONE
            }
            id == "med_tutup" -> {
                currentPatient = null
                overlay = Overlay.NONE
            }
            id == "recap_tutup" -> overlay = Overlay.NONE
            id == "pause_lanjut" -> overlay = Overlay.NONE
            id == "pause_simpan" -> { persist(); showToast("Permainan tersimpan.") }
            id == "pause_muat" -> {
                if (SaveSystem.load(state)) {
                    px = state.playerX; pz = state.playerZ; floor = state.playerFloor; yaw = state.yaw
                    overlay = Overlay.NONE
                    showToast("Save dimuat.")
                } else showToast("Tidak ada save.")
            }
            id == "pause_menu" -> {
                persist()
                screen = Screen.CREATE
                overlay = Overlay.NONE
                hasSave = SaveSystem.hasSave()
            }
            id == "beli_mobil" -> {
                val price = 25000
                if (state.ownCar) showToast("Kamu sudah punya mobil.")
                else if (state.money < price) showToast("Uang belum cukup. Harga mobil ${formatMoney(price)}.")
                else {
                    state.money -= price
                    state.ownCar = true
                    carX = 56f; carZ = -20f; carYaw = 90f
                    overlay = Overlay.NONE
                    showToast("Mobil terbeli! Parkir di area dealer, siap dinaiki.")
                    persist()
                }
            }
            id == "upgrade_beli" -> {
                val costs = listOf(2000, 5000, 10000)
                if (state.homeLevel >= 3) showToast("Rumah sudah level maksimum.")
                else {
                    val cost = costs[state.homeLevel]
                    if (state.money < cost) showToast("Uang belum cukup (${formatMoney(cost)}).")
                    else {
                        state.money -= cost
                        state.homeLevel++
                        showToast("Rumah naik ke level ${state.homeLevel}! Tampilannya berubah.")
                        persist()
                    }
                }
            }
            id == "overlay_tutup" -> overlay = Overlay.NONE
        }
    }

    private fun beginNewGame() {
        state.resetForNewGame(nameInput.ifBlank { "Dokter" }, avatarSel)
        px = 0f; pz = -2f; floor = 0; yaw = 0f; pitch = 0f
        riding = 0
        motorX = 6f; motorZ = -14.6f
        carX = 56f; carZ = -20f
        patients.clear()
        overlay = Overlay.NONE
        screen = Screen.PROLOG
        persist()
    }

    // ============================================================ kamera & render dunia
    private fun updateCamera(dt: Float) {
        when (screen) {
            Screen.CREATE, Screen.PROLOG -> {
                camera.position.set(0f, 1.9f, -8.5f)
                camera.lookAt(0f, 1.3f, -16f)
                camera.up.set(Vector3.Y)
                camera.update()
            }
            Screen.PLAY -> {
                val groundY = if (WorldBuilder.insideHospital(px, pz)) floor * WorldBuilder.FLOOR_HEIGHT else 0f
                val targetEye = groundY + when (riding) { 2 -> 1.95f; 1 -> 1.8f; else -> 1.65f }
                eyeY += (targetEye - eyeY) * minOf(1f, dt * 7f)
                if (abs(targetEye - eyeY) < 0.02f) eyeY = targetEye
                camera.position.set(px, eyeY, pz)
                val yawRad = Math.toRadians(yaw.toDouble())
                val pitchRad = Math.toRadians(pitch.toDouble())
                tmpV.set(
                    (sin(yawRad) * cos(pitchRad)).toFloat(),
                    sin(pitchRad).toFloat(),
                    (-cos(yawRad) * cos(pitchRad)).toFloat()
                )
                camera.direction.set(tmpV)
                camera.up.set(Vector3.Y)
                camera.update()
            }
        }
    }

    private fun renderWorld() {
        val camX = camera.position.x
        val camZ = camera.position.z
        renderer.begin(camera)
        // kotak statis dengan culling jarak
        for (b in world.boxes) {
            if (b.minHomeLevel >= 0 && state.homeLevel < b.minHomeLevel) continue
            val dx = b.cx - camX
            val dz = b.cz - camZ
            val reach = 78f + maxOf(b.sx, b.sz)
            if (dx * dx + dz * dz > reach * reach) continue
            renderer.box(b)
        }
        // kendaraan
        renderer.motorbike(motorX, 0f, motorZ, motorYaw, Palette.TEAL)
        if (state.ownCar) renderer.car(carX, 0f, carZ, carYaw, 0xFF1565C0.toInt())
        // mobil pajangan dealer
        renderer.car(54f, 0f, -26f, 90f, 0xFFE53935.toInt())
        renderer.car(62f, 0f, -26f, 90f, 0xFFF9A825.toInt())
        renderer.car(70f, 0f, -26f, 90f, 0xFF43A047.toInt())
        // lalu lintas
        val trafficColors = listOf(0xFF8E24AA.toInt(), 0xFFFB8C00.toInt(), 0xFF00897B.toInt(), 0xFF5E35B1.toInt())
        for (car in traffic) {
            val heading = if (car[2] > 0) 90f else -90f
            renderer.car(car[0], 0f, car[1], heading, trafficColors[car[3].toInt() % 4])
        }
        // NPC
        for (npc in world.npcs) {
            if (screen == Screen.PLAY) {
                val npcInside = npc.floor >= 0
                val playerInside = WorldBuilder.insideHospital(px, pz)
                if (npcInside != playerInside) continue
                if (npcInside && npc.floor != floor) continue
            } else if (npc.floor >= 0) continue
            val dx = npc.x - camX; val dz = npc.z - camZ
            if (dx * dx + dz * dz > 60f * 60f) continue
            renderer.humanoid(
                npc.x, if (npc.floor >= 0) npc.floor * WorldBuilder.FLOOR_HEIGHT else 0f, npc.z,
                npc.yaw, npc.walkPhase, npc.moving,
                npc.coatColor, npc.skinColor, npc.hairColor, npc.female
            )
        }
        // pasien antre IGD + penanda triage di atas kepala
        if (screen == Screen.PLAY && WorldBuilder.insideHospital(px, pz) && floor == 0) {
            patients.forEachIndexed { idx, p ->
                val (sx, sz) = WorldBuilder.QUEUE_SPOTS[idx]
                val coat = listOf(0xFFFF7043.toInt(), 0xFF66BB6A.toInt(), 0xFFFFCA28.toInt(), 0xFFAB47BC.toInt())[idx % 4]
                renderer.humanoid(sx, 0f, sz, -90f, 0f, false, coat, Palette.SKIN1, Palette.HAIR1, idx % 2 == 0)
                renderer.box(sx, 2.25f, sz, 0.42f, 0.42f, 0.42f, p.case.triage.colorArgb)
            }
        }
        // avatar pratinjau di layar buat karakter
        if (screen == Screen.CREATE || screen == Screen.PROLOG) {
            val av = Avatars.OPTIONS[avatarSel]
            renderer.humanoid(-3.4f, 0f, -13.6f, 0f, 0f, false, av.coatColor, av.skinColor, av.hairColor, av.female)
        }
        renderer.end()
    }

    // ============================================================ HUD layar
    private fun drawCreate(w: Float, h: Float) {
        hud.rect(w / 2f - 300f, h - 106f, 600f, 98f, Color(0.02f, 0.32f, 0.36f, 0.82f))
        hud.textCentered("HOPE HOSPITAL", w / 2f, h - 42f, Color.WHITE, 3.2f)
        hud.textCentered("Doctor Life Simulator - RS Harapan", w / 2f, h - 90f, Color(0.85f, 0.95f, 0.96f, 1f), 1.5f)
        val pw = minOf(560f, w * 0.52f)
        val ph = minOf(500f, h - 130f)
        val px0 = w - pw - 36f
        val py0 = (h - ph) / 2f - 20f
        hud.panel(px0, py0, pw, ph, "Buat Karakter Dokter")
        var y = py0 + ph - 92f
        hud.text("Nama Dokter:", px0 + 24f, y, scale = 1.35f)
        y -= 74f
        hud.button("input_nama", px0 + 24f, y, pw - 48f, 52f,
            if (nameInput.isBlank()) "Ketuk untuk isi nama..." else "dr. $nameInput")
        y -= 34f
        hud.text("Pilih Avatar:", px0 + 24f, y, scale = 1.35f)
        y -= 72f
        val bw = (pw - 60f) / 2f
        Avatars.OPTIONS.forEachIndexed { i, av ->
            val bx = px0 + 24f + (i % 2) * (bw + 12f)
            val by = y - (i / 2) * 58f
            hud.button("avatar_$i", bx, by, bw, 50f,
                (if (i == avatarSel) "[x] " else "") + av.label, primary = i == avatarSel)
        }
        y -= 2 * 58f + 18f
        hud.button("mulai", px0 + 24f, y, pw - 48f, 58f,
            if (hasSave) "MULAI GAME BARU" else "MULAI", primary = true)
        if (hasSave) {
            y -= 68f
            hud.button("lanjutkan", px0 + 24f, y, pw - 48f, 54f, "LANJUTKAN PERMAINAN")
        }
        hud.text("Joystick kiri: jalan - Geser kanan: lihat - AKSI: interaksi", 36f, 36f, Color.WHITE, 1.15f)
        drawToast(w, h)
        if (overlay == Overlay.CONFIRM_NEW) drawConfirmNew(w, h)
    }

    private fun drawConfirmNew(w: Float, h: Float) {
        hud.rect(0f, 0f, w, h, Color(0f, 0f, 0f, 0.55f))
        val pw = minOf(520f, w - 80f); val ph = 250f
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Game Baru?")
        hud.wrappedText(
            "Save lama (dr. ${state.doctorName.ifBlank { "?" }}) akan tertimpa dan tidak bisa kembali. Lanjut?",
            x + 24f, y + ph - 92f, pw - 48f
        )
        hud.button("confirm_new_yes", x + 24f, y + 24f, (pw - 60f) / 2f, 54f, "YA, GAME BARU", primary = true)
        hud.button("confirm_new_no", x + pw / 2f + 6f, y + 24f, (pw - 60f) / 2f, 54f, "BATAL")
    }

    private fun drawProlog(w: Float, h: Float) {
        val pw = minOf(680f, w - 80f); val ph = minOf(430f, h - 110f)
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Prolog - RS Harapan")
        hud.wrappedText(
            "Kota sedang dilanda lonjakan pasien. RS Harapan kekurangan dokter, " +
                "antrean IGD memanjang, dan warga mulai cemas.\n\n" +
                "Mulai hari ini, dr. ${state.doctorName} resmi ditugaskan di RS Harapan. " +
                "Tangani triage IGD, jaga reputasi rumah sakit, atur shift dan stamina, " +
                "lalu pulang beristirahat di rumahmu di kota ini.\n\n" +
                "Selamat bertugas, Dok. Kota ini mengandalkanmu.",
            x + 28f, y + ph - 96f, pw - 56f, scale = 1.4f, lineHeight = 34f
        )
        hud.button("prolog_lanjut", x + pw / 2f - 130f, y + 26f, 260f, 58f, "LANJUT", primary = true)
    }

    private fun drawPlayHud(w: Float, h: Float) {
        drawMinimap(w, h)
        // panel status kanan minimap
        val sx = 186f
        hud.rect(sx - 8f, h - 168f, 430f, 152f, Color(0f, 0f, 0f, 0.42f))
        val shiftLabel = if (state.shiftActive)
            "Shift ${state.shiftType.label} (${state.shiftType.jamLabel()})"
        else "Bebas (belum shift)"
        hud.text("Hari ${state.day} - ${formatClock(state.clockHour)} - $shiftLabel", sx, h - 42f, Color.WHITE, 1.35f)
        hud.text(
            "dr. ${state.doctorName} Lv.${state.level}   ${formatMoney(state.money)}   Reputasi ${state.reputation}",
            sx, h - 74f, Color(0.9f, 0.97f, 0.98f, 1f), 1.3f
        )
        hud.text("Stamina", sx, h - 104f, Color.WHITE, 1.15f)
        hud.bar(sx + 92f, h - 112f, 190f, 16f, state.stamina / 100f,
            if (state.stamina < 25f) Color(0.9f, 0.25f, 0.2f, 1f) else Color(0.3f, 0.85f, 0.45f, 1f))
        hud.text("${state.stamina.toInt()}", sx + 292f, h - 104f, Color.WHITE, 1.15f)
        hud.text("XP", sx, h - 134f, Color.WHITE, 1.15f)
        hud.bar(sx + 92f, h - 142f, 190f, 13f, state.xp.toFloat() / state.xpForNextLevel(),
            Color(0.35f, 0.65f, 0.95f, 1f))
        hud.text("${state.xp}/${state.xpForNextLevel()}", sx + 292f, h - 134f, Color.WHITE, 1.1f)
        if (state.shiftActive) {
            val red = patients.count { it.case.triage == Triage.MERAH }
            hud.text("Antrean IGD: ${patients.size} pasien" + if (red > 0) " ($red KRITIS!)" else "",
                sx, h - 160f, if (red > 0) Color(1f, 0.45f, 0.4f, 1f) else Color.WHITE, 1.2f)
        }
        // tombol pause
        hud.button("pause", w - 84f, h - 84f, 64f, 56f, "II")
        // objektif singkat
        val objective = when {
            state.shiftActive && patients.isNotEmpty() -> "Objektif: tangani pasien di IGD (Lantai 1, ruang timur laut)"
            state.shiftActive -> "Objektif: siaga di IGD, pasien berikutnya segera datang"
            state.stamina < 30f -> "Objektif: istirahat - kantin RS / pulang tidur di rumah"
            else -> "Objektif: ke Administrasi (Lantai 1) untuk pilih shift, atau jelajahi kota"
        }
        hud.rect(12f, h - 222f, 640f, 34f, Color(0f, 0f, 0f, 0.42f))
        hud.text(objective, 20f, h - 198f, Color.WHITE, 1.2f)

        if (overlay == Overlay.NONE) {
            drawLabels(w, h)
            // joystick
            hud.rect(135f - 62f, 135f - 62f, 124f, 124f, Color(1f, 1f, 1f, 0.14f))
            hud.rect(135f + joyX * 42f - 30f, 135f + joyY * 42f - 30f, 60f, 60f, Color(1f, 1f, 1f, 0.35f))
            // tombol aksi & lari (margin nyaman dari tepi)
            hud.button("lari", w - 292f, 64f, 104f, 88f, "LARI")
            hud.button("aksi", w - 168f, 56f, 128f, 104f, "AKSI", primary = true)
            // prompt interaksi
            val prompt = currentPrompt()
            if (prompt != null) {
                val tw = hud.textWidth(prompt, 1.4f)
                hud.rect(w / 2f - tw / 2f - 18f, 118f, tw + 36f, 46f, Color(0f, 0f, 0f, 0.55f))
                hud.textCentered(prompt, w / 2f, 150f, Color.WHITE, 1.4f)
            }
        }
        drawToast(w, h)
        when (overlay) {
            Overlay.MEDICAL -> drawMedical(w, h)
            Overlay.SHIFT_SELECT -> drawShiftSelect(w, h)
            Overlay.LIFT -> drawLift(w, h)
            Overlay.STAIRS -> drawStairs(w, h)
            Overlay.RECAP -> drawRecap(w, h)
            Overlay.PAUSE -> drawPause(w, h)
            Overlay.DEALER -> drawDealer(w, h)
            Overlay.UPGRADE -> drawUpgrade(w, h)
            Overlay.INFO -> drawInfo(w, h)
            Overlay.CONFIRM_NEW -> drawConfirmNew(w, h)
            Overlay.NONE -> {}
        }
    }

    private fun currentPrompt(): String? {
        val patient = nearestPatient()
        if (patient != null) return "AKSI: Tangani ${patient.name} [${patient.case.triage.label}]"
        val it = nearestInteractable() ?: return null
        return "AKSI: ${it.label}"
    }

    private fun drawMinimap(w: Float, h: Float) {
        val size = 154f
        val x0 = 16f; val y0 = h - 16f - size
        hud.rect(x0 - 3f, y0 - 3f, size + 6f, size + 6f, Color(0f, 0f, 0f, 0.5f))
        hud.rect(x0, y0, size, size, Color(0.32f, 0.5f, 0.34f, 0.92f))
        fun mx(worldX: Float) = x0 + (worldX + 90f) / 180f * size
        fun mz(worldZ: Float) = y0 + (90f - worldZ) / 180f * size
        fun rectWorld(wx: Float, wz: Float, ww: Float, wd: Float, color: Color) {
            hud.rect(mx(wx), mz(wz + wd), ww / 180f * size, wd / 180f * size, color)
        }
        // jalan
        rectWorld(-90f, -12f, 180f, 8f, Color(0.25f, 0.27f, 0.3f, 1f))
        rectWorld(36f, -90f, 8f, 180f, Color(0.25f, 0.27f, 0.3f, 1f))
        rectWorld(-42f, -90f, 8f, 180f, Color(0.25f, 0.27f, 0.3f, 1f))
        // RS, rumah, taman, apotek, dealer
        rectWorld(-26f, -52f, 52f, 34f, Color(0.05f, 0.55f, 0.6f, 1f))
        rectWorld(-63f, 18f, 16f, 16f, Color(0.95f, 0.55f, 0.2f, 1f))
        rectWorld(47f, 10f, 34f, 36f, Color(0.25f, 0.65f, 0.3f, 1f))
        rectWorld(14f, 2f, 14f, 12f, Color(0.4f, 0.85f, 0.8f, 1f))
        rectWorld(51f, -33f, 22f, 18f, Color(0.3f, 0.45f, 0.9f, 1f))
        hud.text("RS", mx(-4f), mz(-38f), Color.WHITE, 1.0f)
        hud.text("Rumah", mx(-63f), mz(12f), Color.WHITE, 0.95f)
        // pasien menunggu = titik merah berkedip di RS
        if (patients.isNotEmpty()) {
            hud.rect(mx(18f) - 4f, mz(-44f) - 4f, 8f, 8f, Color(0.95f, 0.2f, 0.18f, 1f))
        }
        // pemain + arah hadap
        val yawRad = Math.toRadians(yaw.toDouble())
        hud.rect(mx(px) - 4.5f, mz(pz) - 4.5f, 9f, 9f, Color.WHITE)
        hud.rect(
            mx(px + sin(yawRad).toFloat() * 7f) - 3f,
            mz(pz - cos(yawRad).toFloat() * 7f) - 3f, 6f, 6f,
            Color(1f, 0.85f, 0.2f, 1f)
        )
    }

    /** Label 2D terproyeksi: signage ruangan, pasien, NPC dekat. */
    private fun drawLabels(w: Float, h: Float) {
        val inside = WorldBuilder.insideHospital(px, pz)
        fun label(text: String, x: Float, y: Float, z: Float, color: Color, scale: Float = 1.15f) {
            tmpV.set(x, y, z)
            val dist = tmpV.dst(camera.position)
            if (dist > 30f) return
            camera.project(tmpV)
            if (tmpV.z !in 0f..1f) return
            if (tmpV.x < 0f || tmpV.x > w || tmpV.y < 0f || tmpV.y > h) return
            val tw = hud.textWidth(text, scale)
            hud.rect(tmpV.x - tw / 2f - 8f, tmpV.y - 8f, tw + 16f, 30f, Color(0f, 0f, 0f, 0.45f))
            hud.textCentered(text, tmpV.x, tmpV.y + 14f, color, scale)
        }
        for (sign in world.signs) {
            if (sign.floor >= 0) {
                if (!inside || sign.floor != floor) continue
            } else if (inside) continue
            label(sign.text, sign.x, sign.y, sign.z, Color(0.75f, 0.97f, 0.98f, 1f))
        }
        if (inside && floor == 0) {
            patients.forEachIndexed { idx, p ->
                val (sx, sz) = WorldBuilder.QUEUE_SPOTS[idx]
                val c = Color(p.case.triage.colorArgb)
                label("${p.name} [${p.case.triage.label}] ${p.urgencyLeft.toInt()}dtk", sx, 2.85f, sz, c)
            }
        }
        for (npc in world.npcs) {
            val npcInside = npc.floor >= 0
            if (npcInside != inside) continue
            if (npcInside && npc.floor != floor) continue
            val d = sqrt((px - npc.x) * (px - npc.x) + (pz - npc.z) * (pz - npc.z))
            if (d > 11f) continue
            label(npc.role, npc.x, (if (npc.floor >= 0) npc.floor * 4f else 0f) + 2.15f, npc.z,
                Color.WHITE, 1.0f)
        }
    }

    private fun drawRain(w: Float, h: Float) {
        val c = Color(0.75f, 0.85f, 0.95f, 0.5f)
        repeat(90) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h
            hud.rect(x, y, 2f, 16f, c)
        }
        hud.rect(0f, 0f, w, h, Color(0.2f, 0.3f, 0.45f, 0.12f))
    }

    private fun drawToast(w: Float, h: Float) {
        if (toastTimer <= 0f || toast.isBlank()) return
        val tw = hud.textWidth(toast, 1.3f)
        val bw = minOf(tw + 40f, w - 40f)
        hud.rect(w / 2f - bw / 2f, h - 258f, bw, 44f, Color(0f, 0f, 0f, 0.62f))
        hud.textCentered(toast, w / 2f, h - 228f, Color.WHITE, 1.3f)
    }

    // ============================================================ overlay
    private fun dim(w: Float, h: Float) = hud.rect(0f, 0f, w, h, Color(0f, 0f, 0f, 0.5f))

    private fun drawMedical(w: Float, h: Float) {
        val patient = currentPatient ?: return
        dim(w, h)
        val pw = minOf(700f, w - 60f); val ph = minOf(540f, h - 70f)
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        val triageColor = Color(patient.case.triage.colorArgb)
        hud.panel(x, y, pw, ph, "IGD - ${patient.name}")
        hud.rect(x, y + ph - 92f, pw, 40f, triageColor)
        hud.text("Triage: ${patient.case.triage.label}   Sisa waktu: ${patient.urgencyLeft.toInt()} detik",
            x + 20f, y + ph - 66f, Color.WHITE, 1.3f)
        var cy = y + ph - 132f
        when (medicalStage) {
            0 -> {
                hud.text("Tanda Vital:", x + 24f, cy, scale = 1.4f); cy -= 34f
                for (line in patient.vitals.lines()) {
                    hud.text(line, x + 40f, cy, scale = 1.3f); cy -= 30f
                }
                cy -= 12f
                hud.text("Anamnesis (keluhan pasien):", x + 24f, cy, scale = 1.4f); cy -= 36f
                cy = hud.wrappedText("\"${patient.complaint}\"", x + 40f, cy, pw - 80f, scale = 1.35f, lineHeight = 32f)
                hud.button("med_tutup", x + 24f, y + 24f, 180f, 54f, "TUTUP")
                hud.button("med_lanjut", x + pw - 264f, y + 24f, 240f, 54f, "TENTUKAN DIAGNOSIS", primary = true)
            }
            1 -> {
                hud.text("Pilih diagnosis yang paling tepat:", x + 24f, cy, scale = 1.4f); cy -= 72f
                diagnosisOptions.forEachIndexed { i, opt ->
                    hud.button("diag_$i", x + 40f, cy, pw - 80f, 58f, opt)
                    cy -= 72f
                }
                hud.button("med_tutup", x + 24f, y + 24f, 180f, 54f, "TUTUP")
            }
            2 -> {
                hud.text("Diagnosis: $chosenDiagnosis", x + 24f, cy, scale = 1.35f); cy -= 40f
                hud.text("Pilih tindakan / rujukan:", x + 24f, cy, scale = 1.4f); cy -= 68f
                val bw = (pw - 92f) / 2f
                MedicalAction.values().forEachIndexed { i, action ->
                    val bx = x + 40f + (i % 2) * (bw + 12f)
                    val by = cy - (i / 2) * 70f
                    hud.button("act_${action.name}", bx, by, bw, 58f, action.label)
                }
                hud.button("med_tutup", x + 24f, y + 24f, 180f, 54f, "TUTUP")
            }
            else -> {
                val r = treatmentResult
                if (r != null) {
                    cy = hud.wrappedText(r.message, x + 24f, cy, pw - 48f, scale = 1.4f, lineHeight = 34f)
                    cy -= 16f
                    hud.text("Diagnosis benar: ${if (r.diagnosisCorrect) "YA" else "TIDAK"}   Tindakan benar: ${if (r.actionCorrect) "YA" else "TIDAK"}",
                        x + 24f, cy, scale = 1.3f); cy -= 38f
                    hud.text("Pendapatan: +${formatMoney(r.moneyEarned)}   XP: +${r.xpEarned}   Reputasi: ${if (r.reputationDelta >= 0) "+" else ""}${r.reputationDelta}",
                        x + 24f, cy, scale = 1.3f); cy -= 38f
                    hud.text("Stamina berkurang ${r.staminaCost.toInt()} (sisa ${state.stamina.toInt()})",
                        x + 24f, cy, scale = 1.3f)
                }
                hud.button("med_selesai", x + pw / 2f - 130f, y + 24f, 260f, 58f, "SELESAI", primary = true)
            }
        }
    }

    private fun drawShiftSelect(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(640f, w - 60f); val ph = minOf(520f, h - 70f)
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Administrasi - Pilih Shift")
        var cy = y + ph - 100f
        if (state.shiftActive) {
            hud.wrappedText(
                "Shift ${state.shiftType.label} sedang berjalan (${formatClock(state.clockHour)}). " +
                    "Pasien ditangani: ${state.shiftPatients}. Selesaikan sampai jam ${formatClock(state.shiftType.endHour)} " +
                    "atau akhiri sekarang (gaji tetap dibayar).",
                x + 24f, cy, pw - 48f, scale = 1.3f, lineHeight = 32f
            )
            hud.button("shift_akhiri", x + 40f, y + 110f, pw - 80f, 58f, "AKHIRI SHIFT SEKARANG", primary = true)
            hud.button("overlay_tutup", x + 40f, y + 36f, pw - 80f, 54f, "KEMBALI BERTUGAS")
            return
        }
        hud.text("Gaji pokok ${formatMoney(450)} x multiplier + bonus ketepatan.", x + 24f, cy, scale = 1.25f)
        cy -= 76f
        for (type in ShiftType.values()) {
            val desc = when (type) {
                ShiftType.PAGI -> "Pasien ramai standar, urgensi normal"
                ShiftType.SORE -> "Lebih ramai, urgensi naik, gaji x1,2"
                ShiftType.MALAM -> "Sepi tapi kritis, urgensi tinggi, gaji x1,5"
            }
            hud.button("shift_${type.name}", x + 40f, cy, pw - 80f, 64f,
                "Shift ${type.label} ${type.jamLabel()} - $desc")
            cy -= 80f
        }
        hud.button("shift_nanti", x + 40f, y + 30f, pw - 80f, 54f, "NANTI SAJA (JELAJAHI KOTA)")
    }

    private fun drawLift(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(460f, w - 60f); val ph = 400f
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Lift RS Harapan")
        hud.text("Sekarang di Lantai ${floor + 1}. Tujuan:", x + 24f, y + ph - 96f, scale = 1.3f)
        val labels = listOf("Lantai 1 - Lobby, IGD, Farmasi", "Lantai 2 - Poli, Lab, X-Ray", "Lantai 3 - OK, ICU, Kantin")
        var cy = y + ph - 168f
        for (f in 0..2) {
            hud.button("lift_$f", x + 40f, cy, pw - 80f, 56f, labels[f], primary = f == floor)
            cy -= 70f
        }
        hud.button("overlay_tutup", x + 40f, y + 24f, pw - 80f, 50f, "BATAL")
    }

    private fun drawStairs(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(460f, w - 60f); val ph = 330f
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Tangga - Lantai ${floor + 1}")
        var cy = y + ph - 150f
        if (floor < 2) {
            hud.button("tangga_naik", x + 40f, cy, pw - 80f, 58f, "NAIK KE LANTAI ${floor + 2}", primary = true)
            cy -= 74f
        }
        if (floor > 0) {
            hud.button("tangga_turun", x + 40f, cy, pw - 80f, 58f, "TURUN KE LANTAI $floor", primary = true)
            cy -= 74f
        }
        hud.button("overlay_tutup", x + 40f, y + 24f, pw - 80f, 50f, "BATAL")
    }

    private fun drawRecap(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(600f, w - 60f); val ph = minOf(500f, h - 70f)
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Rekap Shift ${state.shiftType.label}")
        val accuracy = if (state.shiftPatients > 0) state.shiftCorrect * 100 / state.shiftPatients else 0
        var cy = y + ph - 110f
        val lines = listOf(
            "Pasien ditangani : ${state.shiftPatients}",
            "Tepat diagnosis+tindakan: ${state.shiftCorrect} ($accuracy%)",
            "Pendapatan tindakan: +${formatMoney(state.shiftEarned)}",
            "XP diperoleh     : +${state.shiftXp} (Level ${state.level})",
            "Perubahan reputasi: ${if (state.shiftRepDelta >= 0) "+" else ""}${state.shiftRepDelta} (sekarang ${state.reputation})",
            "Gaji shift       : +${formatMoney(recapSalary)}",
            "Saldo sekarang   : ${formatMoney(state.money)}",
            "Stamina tersisa  : ${state.stamina.toInt()}/100"
        )
        for (line in lines) {
            hud.text(line, x + 32f, cy, scale = 1.4f)
            cy -= 40f
        }
        hud.button("recap_tutup", x + pw / 2f - 150f, y + 26f, 300f, 58f, "ISTIRAHAT / LANJUT", primary = true)
    }

    private fun drawPause(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(520f, w - 60f); val ph = minOf(540f, h - 70f)
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Jeda - dr. ${state.doctorName}")
        hud.wrappedText(
            "Kontrol: joystick kiri jalan, geser layar kanan untuk melihat, " +
                "AKSI interaksi, LARI tahan untuk berlari.\n" +
                "Keyboard: WASD jalan, Q/E putar, F interaksi, Shift lari.",
            x + 24f, y + ph - 96f, pw - 48f, scale = 1.2f, lineHeight = 29f
        )
        var cy = y + ph - 240f
        hud.button("pause_lanjut", x + 40f, cy, pw - 80f, 56f, "LANJUT MAIN", primary = true); cy -= 70f
        hud.button("pause_simpan", x + 40f, cy, pw - 80f, 56f, "SIMPAN MANUAL"); cy -= 70f
        hud.button("pause_muat", x + 40f, cy, pw - 80f, 56f, "MUAT SAVE"); cy -= 70f
        hud.button("pause_menu", x + 40f, cy, pw - 80f, 56f, "MENU AWAL")
    }

    private fun drawDealer(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(560f, w - 60f); val ph = 400f
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Dealer Mobil Aether")
        hud.wrappedText(
            if (state.ownCar) "Mobilmu sudah terbeli dan siap dinaiki. Terima kasih, Dok!"
            else "Mobil keluarga nyaman untuk berangkat kerja dan pulang. " +
                "Harga ${formatMoney(25000)}. Saldo kamu ${formatMoney(state.money)}.",
            x + 24f, y + ph - 100f, pw - 48f, scale = 1.35f, lineHeight = 34f
        )
        if (!state.ownCar) {
            hud.button("beli_mobil", x + 40f, y + 100f, pw - 80f, 58f, "BELI MOBIL ${formatMoney(25000)}",
                primary = true, enabled = state.money >= 25000)
        }
        hud.button("overlay_tutup", x + 40f, y + 30f, pw - 80f, 54f, "TUTUP")
    }

    private fun drawUpgrade(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(580f, w - 60f); val ph = 440f
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, "Upgrade Rumah (Level ${state.homeLevel}/3)")
        val desc = listOf(
            "Lv1: pagar halaman + aksen cat teal",
            "Lv2: taman bunga, karpet, lukisan, lampu taman",
            "Lv3: kolam kecil, gazebo, perabot tambahan"
        )
        var cy = y + ph - 104f
        desc.forEachIndexed { i, d ->
            hud.text((if (state.homeLevel > i) "[x] " else "[ ] ") + d, x + 28f, cy, scale = 1.3f)
            cy -= 38f
        }
        hud.text("Saldo: ${formatMoney(state.money)}", x + 28f, cy - 8f, scale = 1.3f)
        val costs = listOf(2000, 5000, 10000)
        if (state.homeLevel < 3) {
            hud.button("upgrade_beli", x + 40f, y + 100f, pw - 80f, 58f,
                "UPGRADE KE LV${state.homeLevel + 1} - ${formatMoney(costs[state.homeLevel])}",
                primary = true, enabled = state.money >= costs[state.homeLevel])
        }
        hud.button("overlay_tutup", x + 40f, y + 30f, pw - 80f, 54f, "TUTUP")
    }

    private fun drawInfo(w: Float, h: Float) {
        dim(w, h)
        val pw = minOf(600f, w - 60f); val ph = minOf(420f, h - 80f)
        val x = (w - pw) / 2f; val y = (h - ph) / 2f
        hud.panel(x, y, pw, ph, infoTitle)
        hud.wrappedText(infoBody, x + 26f, y + ph - 100f, pw - 52f, scale = 1.35f, lineHeight = 34f)
        hud.button("overlay_tutup", x + pw / 2f - 120f, y + 26f, 240f, 56f, "TUTUP", primary = true)
    }

    override fun pause() {
        if (screen == Screen.PLAY) persist()
    }

    override fun dispose() {
        renderer.dispose()
        hud.dispose()
        cityMusic?.dispose()
        hospitalMusic?.dispose()
    }
}
