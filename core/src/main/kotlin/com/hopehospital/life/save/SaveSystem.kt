package com.hopehospital.life.save

import com.badlogic.gdx.Gdx
import com.hopehospital.life.model.GameState
import com.hopehospital.life.model.ShiftType

/**
 * Save/Load via Preferences LibGDX.
 * Serialisasi string murni (key=value;) agar bisa diuji round-trip tanpa Gdx.
 */
object SaveSystem {
    private const val PREFS_NAME = "hope-hospital-save"
    private const val KEY = "save_v1"

    fun serialize(s: GameState): String {
        val m = linkedMapOf<String, String>()
        m["name"] = s.doctorName.replace(";", ",").replace("=", "-")
        m["avatar"] = s.avatarIndex.toString()
        m["level"] = s.level.toString()
        m["xp"] = s.xp.toString()
        m["money"] = s.money.toString()
        m["rep"] = s.reputation.toString()
        m["stamina"] = s.stamina.toString()
        m["mood"] = s.mood.toString()
        m["day"] = s.day.toString()
        m["clock"] = s.clockHour.toString()
        m["home"] = s.homeLevel.toString()
        m["car"] = if (s.ownCar) "1" else "0"
        m["totalPatients"] = s.totalPatients.toString()
        m["correctCases"] = s.correctCases.toString()
        m["px"] = s.playerX.toString()
        m["pz"] = s.playerZ.toString()
        m["floor"] = s.playerFloor.toString()
        m["yaw"] = s.yaw.toString()
        m["shiftActive"] = if (s.shiftActive) "1" else "0"
        m["shiftType"] = s.shiftType.name
        m["shiftPatients"] = s.shiftPatients.toString()
        m["shiftCorrect"] = s.shiftCorrect.toString()
        m["shiftEarned"] = s.shiftEarned.toString()
        m["shiftXp"] = s.shiftXp.toString()
        m["shiftRep"] = s.shiftRepDelta.toString()
        return m.entries.joinToString(";") { "${it.key}=${it.value}" }
    }

    fun deserialize(text: String, into: GameState): Boolean {
        if (text.isBlank()) return false
        val m = HashMap<String, String>()
        for (part in text.split(";")) {
            val i = part.indexOf('=')
            if (i > 0) m[part.substring(0, i)] = part.substring(i + 1)
        }
        if (!m.containsKey("name")) return false
        into.doctorName = m["name"] ?: ""
        into.avatarIndex = m["avatar"]?.toIntOrNull() ?: 0
        into.level = (m["level"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
        into.xp = m["xp"]?.toIntOrNull() ?: 0
        into.money = m["money"]?.toIntOrNull() ?: 750
        into.reputation = (m["rep"]?.toIntOrNull() ?: 50).coerceIn(0, 100)
        into.stamina = (m["stamina"]?.toFloatOrNull() ?: 100f).coerceIn(0f, 100f)
        into.mood = (m["mood"]?.toIntOrNull() ?: 70).coerceIn(0, 100)
        into.day = (m["day"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
        into.clockHour = m["clock"]?.toFloatOrNull() ?: 7f
        into.homeLevel = (m["home"]?.toIntOrNull() ?: 0).coerceIn(0, 3)
        into.ownCar = m["car"] == "1"
        into.totalPatients = m["totalPatients"]?.toIntOrNull() ?: 0
        into.correctCases = m["correctCases"]?.toIntOrNull() ?: 0
        into.playerX = m["px"]?.toFloatOrNull() ?: 0f
        into.playerZ = m["pz"]?.toFloatOrNull() ?: -2f
        into.playerFloor = (m["floor"]?.toIntOrNull() ?: 0).coerceIn(0, 2)
        into.yaw = m["yaw"]?.toFloatOrNull() ?: 180f
        into.shiftActive = m["shiftActive"] == "1"
        into.shiftType = try {
            ShiftType.valueOf(m["shiftType"] ?: "PAGI")
        } catch (e: Exception) {
            ShiftType.PAGI
        }
        into.shiftPatients = m["shiftPatients"]?.toIntOrNull() ?: 0
        into.shiftCorrect = m["shiftCorrect"]?.toIntOrNull() ?: 0
        into.shiftEarned = m["shiftEarned"]?.toIntOrNull() ?: 0
        into.shiftXp = m["shiftXp"]?.toIntOrNull() ?: 0
        into.shiftRepDelta = m["shiftRep"]?.toIntOrNull() ?: 0
        return true
    }

    fun hasSave(): Boolean = try {
        Gdx.app.getPreferences(PREFS_NAME).getString(KEY, "").isNotBlank()
    } catch (e: Exception) {
        false
    }

    fun save(state: GameState) {
        try {
            val prefs = Gdx.app.getPreferences(PREFS_NAME)
            prefs.putString(KEY, serialize(state))
            prefs.flush()
        } catch (e: Exception) {
            // abaikan: save gagal tidak boleh menjatuhkan game
        }
    }

    fun load(into: GameState): Boolean = try {
        val text = Gdx.app.getPreferences(PREFS_NAME).getString(KEY, "")
        deserialize(text, into)
    } catch (e: Exception) {
        false
    }

    fun clear() {
        try {
            val prefs = Gdx.app.getPreferences(PREFS_NAME)
            prefs.remove(KEY)
            prefs.flush()
        } catch (e: Exception) {
        }
    }
}
