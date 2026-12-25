package com.hopehospital.life.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.utils.Disposable

/**
 * Helper UI 2D: panel modern (kotak + pita header), tombol, bar, teks wrap.
 * Perintah gambar diantre lalu di-flush berurutan (shape/batch bergantian).
 * Koordinat layar piksel, origin kiri-bawah.
 */
class Hud : Disposable {
    val batch = SpriteBatch()
    val shapes = ShapeRenderer()
    val font = BitmapFont()
    private val layout = GlyphLayout()

    private sealed class Cmd
    private data class RectCmd(val r: Rectangle, val color: Color) : Cmd()
    private data class TextCmd(val text: String, val x: Float, val y: Float, val color: Color, val scale: Float) : Cmd()

    private val queue = mutableListOf<Cmd>()

    /** Tombol yang terdaftar frame ini: id -> rect. */
    val buttons = LinkedHashMap<String, Rectangle>()

    fun beginFrame() {
        queue.clear()
        buttons.clear()
    }

    fun rect(x: Float, y: Float, w: Float, h: Float, color: Color) {
        queue.add(RectCmd(Rectangle(x, y, w, h), Color(color)))
    }

    /** Panel dengan bayangan lembut + pita header teal. */
    fun panel(x: Float, y: Float, w: Float, h: Float, title: String? = null) {
        rect(x + 4f, y - 4f, w, h, Color(0f, 0f, 0f, 0.35f))
        rect(x, y, w, h, Color(0.97f, 0.98f, 0.99f, 0.96f))
        if (title != null) {
            rect(x, y + h - 52f, w, 52f, Color(0.055f, 0.49f, 0.53f, 1f))
            text(title, x + 20f, y + h - 18f, Color.WHITE, 1.7f)
        }
    }

    fun text(text: String, x: Float, y: Float, color: Color = Color(0.13f, 0.16f, 0.18f, 1f), scale: Float = 1.35f) {
        queue.add(TextCmd(text, x, y, Color(color), scale))
    }

    fun textCentered(text: String, cx: Float, y: Float, color: Color, scale: Float) {
        val w = textWidth(text, scale)
        text(text, cx - w / 2f, y, color, scale)
    }

    fun textWidth(text: String, scale: Float): Float {
        font.data.setScale(scale)
        layout.setText(font, text)
        return layout.width
    }

    /** Teks multi-baris dengan wrap kata. Mengembalikan y setelah baris terakhir. */
    fun wrappedText(
        text: String, x: Float, yTop: Float, maxWidth: Float,
        color: Color = Color(0.13f, 0.16f, 0.18f, 1f), scale: Float = 1.3f, lineHeight: Float = 30f
    ): Float {
        var y = yTop
        for (paragraph in text.split("\n")) {
            if (paragraph.isBlank()) {
                y -= lineHeight * 0.6f
                continue
            }
            var line = ""
            for (word in paragraph.split(" ")) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (textWidth(candidate, scale) > maxWidth && line.isNotEmpty()) {
                    text(line, x, y, color, scale)
                    y -= lineHeight
                    line = word
                } else {
                    line = candidate
                }
            }
            if (line.isNotEmpty()) {
                text(line, x, y, color, scale)
                y -= lineHeight
            }
        }
        return y
    }

    /** Tombol terdaftar untuk hit-test sentuh. */
    fun button(id: String, x: Float, y: Float, w: Float, h: Float, label: String, primary: Boolean = false, enabled: Boolean = true) {
        buttons[id] = Rectangle(x, y, w, h)
        val bg = when {
            !enabled -> Color(0.75f, 0.78f, 0.8f, 1f)
            primary -> Color(0.055f, 0.49f, 0.53f, 1f)
            else -> Color(0.88f, 0.93f, 0.94f, 1f)
        }
        rect(x, y - 3f, w, h, Color(0f, 0f, 0f, 0.22f))
        rect(x, y, w, h, bg)
        val fg = if (primary && enabled) Color.WHITE else Color(0.1f, 0.2f, 0.22f, 1f)
        val scale = if (label.length > 22) 1.15f else 1.35f
        textCentered(label, x + w / 2f, y + h / 2f + 9f, fg, scale)
    }

    /** Bar progres (stamina/urgensi/XP). */
    fun bar(x: Float, y: Float, w: Float, h: Float, fraction: Float, fill: Color, bg: Color = Color(0f, 0f, 0f, 0.45f)) {
        rect(x, y, w, h, bg)
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) rect(x + 2f, y + 2f, (w - 4f) * f, h - 4f, fill)
    }

    fun hitButton(x: Float, y: Float): String? {
        // tombol terakhir digambar = paling atas
        for ((id, r) in buttons.entries.reversed()) {
            if (r.contains(x, y)) return id
        }
        return null
    }

    fun flush(screenW: Float, screenH: Float) {
        var mode = 0 // 0 none, 1 shapes, 2 batch
        shapes.projectionMatrix.setToOrtho2D(0f, 0f, screenW, screenH)
        batch.projectionMatrix.setToOrtho2D(0f, 0f, screenW, screenH)
        for (cmd in queue) {
            when (cmd) {
                is RectCmd -> {
                    if (mode != 1) {
                        if (mode == 2) batch.end()
                        shapes.begin(ShapeRenderer.ShapeType.Filled)
                        mode = 1
                    }
                    shapes.color = cmd.color
                    shapes.rect(cmd.r.x, cmd.r.y, cmd.r.width, cmd.r.height)
                }
                is TextCmd -> {
                    if (mode != 2) {
                        if (mode == 1) shapes.end()
                        batch.begin()
                        mode = 2
                    }
                    font.data.setScale(cmd.scale)
                    font.color = cmd.color
                    font.draw(batch, cmd.text, cmd.x, cmd.y)
                }
            }
        }
        if (mode == 1) shapes.end()
        if (mode == 2) batch.end()
        queue.clear()
    }

    override fun dispose() {
        batch.dispose()
        shapes.dispose()
        font.dispose()
    }
}
