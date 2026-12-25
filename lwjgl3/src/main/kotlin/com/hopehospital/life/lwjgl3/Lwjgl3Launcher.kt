package com.hopehospital.life.lwjgl3

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.hopehospital.life.HopeHospitalGame

fun main() {
    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("Hope Hospital: Doctor Life Simulator")
        setWindowedMode(1280, 720)
        useVsync(true)
        setForegroundFPS(60)
    }
    Lwjgl3Application(HopeHospitalGame(), config)
}
