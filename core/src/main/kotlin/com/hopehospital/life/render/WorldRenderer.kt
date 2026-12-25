package com.hopehospital.life.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import com.hopehospital.life.world.Box3
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renderer kotak prosedural: model unit-box di-cache per warna,
 * instance di-pool per frame, culling jarak ~75m demi HP kelas bawah.
 */
class WorldRenderer : Disposable {
    val batch = ModelBatch()
    val environment = Environment()
    private val sun = DirectionalLight()
    private val modelCache = HashMap<Int, Model>()
    private val pools = HashMap<Int, MutableList<ModelInstance>>()
    private val poolIndex = HashMap<Int, Int>()
    private val tmpColor = Color()
    private val tmpM = Matrix4()
    private val tmpV = Vector3()

    init {
        environment.set(ColorAttribute(ColorAttribute.AmbientLight, 0.62f, 0.64f, 0.68f, 1f))
        sun.set(1f, 0.96f, 0.88f, -0.55f, -0.85f, -0.35f)
        environment.add(sun)
    }

    fun setDaylight(factor: Float) {
        val f = factor.coerceIn(0.12f, 1f)
        environment.set(ColorAttribute(ColorAttribute.AmbientLight, 0.62f * f + 0.14f, 0.64f * f + 0.14f, 0.72f * f + 0.18f, 1f))
        sun.color.set(f, f * 0.96f, f * 0.88f, 1f)
    }

    private fun modelFor(colorArgb: Int): Model {
        modelCache[colorArgb]?.let { return it }
        // warna dunia ditulis ARGB (0xAARRGGBB); Color.set(Int) membaca RGBA8888
        tmpColor.set((colorArgb shl 8) or (colorArgb ushr 24))
        val builder = ModelBuilder()
        val model = builder.createBox(
            1f, 1f, 1f,
            Material(ColorAttribute.createDiffuse(tmpColor)),
            (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
        )
        modelCache[colorArgb] = model
        return model
    }

    fun begin(camera: com.badlogic.gdx.graphics.Camera) {
        poolIndex.clear()
        batch.begin(camera)
    }

    fun end() {
        batch.end()
    }

    /** Gambar satu kotak. rotY derajat. */
    fun box(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, color: Int, rotY: Float = 0f) {
        val pool = pools.getOrPut(color) { mutableListOf() }
        val idx = poolIndex.getOrDefault(color, 0)
        val instance = if (idx < pool.size) pool[idx] else ModelInstance(modelFor(color)).also { pool.add(it) }
        poolIndex[color] = idx + 1
        tmpM.idt()
        tmpM.translate(cx, cy, cz)
        if (rotY != 0f) tmpM.rotate(Vector3.Y, rotY)
        tmpM.scale(sx, sy, sz)
        instance.transform.set(tmpM)
        batch.render(instance, environment)
    }

    fun box(b: Box3) = box(b.cx, b.cy, b.cz, b.sx, b.sy, b.sz, b.color, b.rotY)

    /**
     * Humanoid prosedural proporsi manusia wajar (~1,75m):
     * kepala, torso jas, lengan atas/bawah berayun, kaki melangkah.
     * yaw derajat, 0 = menghadap +Z.
     */
    fun humanoid(
        x: Float, y: Float, z: Float, yawDeg: Float, walkPhase: Float, moving: Boolean,
        coatColor: Int, skinColor: Int, hairColor: Int, female: Boolean,
        pantsColor: Int = 0xFF37474F.toInt()
    ) {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val fx = sin(yaw).toFloat()   // arah hadap
        val fz = cos(yaw).toFloat()
        val rx = fz                   // arah kanan
        val rz = -fx
        val swing = if (moving) sin(walkPhase) * 0.42f else 0f
        val bob = if (moving) kotlin.math.abs(cos(walkPhase)) * 0.05f else 0f
        val baseY = y + bob

        fun part(side: Float, up: Float, fwd: Float, sx: Float, sy: Float, sz: Float, color: Int) {
            box(
                x + rx * side + fx * fwd, baseY + up, z + rz * side + fz * fwd,
                sx, sy, sz, color, yawDeg
            )
        }
        // kaki (paha+betis menyatu, bergeser maju/mundur saat jalan)
        part(-0.11f, 0.42f, swing * 0.55f, 0.17f, 0.84f, 0.2f, pantsColor)
        part(0.11f, 0.42f, -swing * 0.55f, 0.17f, 0.84f, 0.2f, pantsColor)
        // sepatu
        part(-0.11f, 0.05f, swing * 0.55f + 0.06f, 0.18f, 0.1f, 0.3f, 0xFF263238.toInt())
        part(0.11f, 0.05f, -swing * 0.55f + 0.06f, 0.18f, 0.1f, 0.3f, 0xFF263238.toInt())
        // torso jas (sedikit lebih lebar di bahu)
        part(0f, 1.13f, 0f, 0.46f, 0.62f, 0.26f, coatColor)
        part(0f, 1.42f, 0f, 0.52f, 0.16f, 0.28f, coatColor)
        // kancing/stetoskop aksen dada
        part(0f, 1.28f, 0.15f, 0.1f, 0.3f, 0.05f, 0xFF37474F.toInt())
        // lengan atas + bawah (siku menekuk ringan), berayun berlawanan kaki
        val armSwingL = -swing * 0.5f
        val armSwingR = swing * 0.5f
        part(-0.33f, 1.22f, armSwingL * 0.6f, 0.14f, 0.42f, 0.16f, coatColor)
        part(0.33f, 1.22f, armSwingR * 0.6f, 0.14f, 0.42f, 0.16f, coatColor)
        part(-0.34f, 0.88f, armSwingL + 0.07f, 0.12f, 0.36f, 0.14f, skinColor)
        part(0.34f, 0.88f, armSwingR + 0.07f, 0.12f, 0.36f, 0.14f, skinColor)
        // tangan
        part(-0.34f, 0.66f, armSwingL + 0.09f, 0.11f, 0.14f, 0.13f, skinColor)
        part(0.34f, 0.66f, armSwingR + 0.09f, 0.11f, 0.14f, 0.13f, skinColor)
        // leher + kepala
        part(0f, 1.52f, 0f, 0.14f, 0.12f, 0.14f, skinColor)
        part(0f, 1.72f, 0f, 0.27f, 0.32f, 0.27f, skinColor)
        // rambut (wanita lebih panjang ke belakang)
        part(0f, 1.9f, -0.02f, 0.3f, 0.12f, 0.3f, hairColor)
        if (female) {
            part(0f, 1.62f, -0.16f, 0.3f, 0.55f, 0.1f, hairColor)
        } else {
            part(0f, 1.82f, -0.1f, 0.29f, 0.18f, 0.12f, hairColor)
        }
    }

    /** Motor sederhana. yaw derajat 0=+Z. */
    fun motorbike(x: Float, y: Float, z: Float, yawDeg: Float, color: Int) {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val fx = sin(yaw).toFloat(); val fz = cos(yaw).toFloat()
        val rx = fz; val rz = -fx
        fun part(side: Float, up: Float, fwd: Float, sx: Float, sy: Float, sz: Float, c: Int) {
            box(x + rx * side + fx * fwd, y + up, z + rz * side + fz * fwd, sx, sy, sz, c, yawDeg)
        }
        part(0f, 0.35f, 0.72f, 0.16f, 0.7f, 0.7f, 0xFF1C1F22.toInt())
        part(0f, 0.35f, -0.72f, 0.16f, 0.7f, 0.7f, 0xFF1C1F22.toInt())
        part(0f, 0.62f, 0.05f, 0.34f, 0.4f, 1.25f, color)
        part(0f, 0.92f, -0.28f, 0.4f, 0.16f, 0.75f, 0xFF263238.toInt())
        part(0f, 1.05f, 0.62f, 0.62f, 0.09f, 0.12f, 0xFF263238.toInt())
        part(0f, 0.88f, 0.72f, 0.3f, 0.34f, 0.1f, 0xFFFFF2B2.toInt())
    }

    /** Mobil sederhana. */
    fun car(x: Float, y: Float, z: Float, yawDeg: Float, color: Int) {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val fx = sin(yaw).toFloat(); val fz = cos(yaw).toFloat()
        val rx = fz; val rz = -fx
        fun part(side: Float, up: Float, fwd: Float, sx: Float, sy: Float, sz: Float, c: Int) {
            box(x + rx * side + fx * fwd, y + up, z + rz * side + fz * fwd, sx, sy, sz, c, yawDeg)
        }
        part(0f, 0.62f, 0f, 1.85f, 0.75f, 4.3f, color)
        part(0f, 1.22f, -0.25f, 1.65f, 0.62f, 2.2f, 0xFF9FD4E8.toInt())
        part(0f, 1.56f, -0.25f, 1.7f, 0.1f, 2.3f, color)
        for (sx in listOf(-0.85f, 0.85f)) for (fz2 in listOf(1.45f, -1.45f)) {
            part(sx, 0.38f, fz2, 0.32f, 0.76f, 0.76f, 0xFF1C1F22.toInt())
        }
        part(-0.6f, 0.72f, 2.16f, 0.42f, 0.22f, 0.06f, 0xFFFFF2B2.toInt())
        part(0.6f, 0.72f, 2.16f, 0.42f, 0.22f, 0.06f, 0xFFFFF2B2.toInt())
        part(-0.6f, 0.72f, -2.16f, 0.42f, 0.22f, 0.06f, 0xFFE53935.toInt())
        part(0.6f, 0.72f, -2.16f, 0.42f, 0.22f, 0.06f, 0xFFE53935.toInt())
    }

    override fun dispose() {
        batch.dispose()
        modelCache.values.forEach { it.dispose() }
    }
}
