package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.random.Random

/**
 * Generates crisp HD 512x512 procedural textures with wood grain nails, wet stone bevels,
 * hospital grime/blood stains, mossy bark, iron grates, glowing runes, and fabric mattress/blanket.
 */
object ProceduralTextures {
    fun loadAll(useHighFilter: Boolean, hdSize: Int = 512): Map<TextureId, Int> {
        val out = mutableMapOf<TextureId, Int>()
        val size = hdSize.coerceIn(256, 512)
        TextureId.entries.forEach { id ->
            val bmp = generateBitmap(id, size)
            out[id] = uploadTexture(bmp, useHighFilter)
            bmp.recycle()
        }
        return out
    }

    private fun uploadTexture(bitmap: Bitmap, useHighFilter: Boolean): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        if (useHighFilter) {
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        } else {
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        }
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        if (useHighFilter) {
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        }
        return texId
    }

    private fun generateBitmap(id: TextureId, s: Int): Bitmap {
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rnd = Random(id.ordinal * 7919 + 101)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val f = s / 256f

        when (id) {
            TextureId.DIRT_GROUND -> {
                canvas.drawColor(Color.rgb(44, 38, 32))
                addNoiseBlobs(canvas, rnd, s, 1600, (14 * f).toInt(), Color.rgb(24, 19, 15), Color.rgb(72, 62, 48))
                // Damp puddle sheen patches
                addPuddles(canvas, rnd, s, 6)
                addPebbles(canvas, rnd, s, 260, Color.rgb(88, 82, 74))
            }
            TextureId.COBBLESTONE -> {
                canvas.drawColor(Color.rgb(18, 22, 26))
                val rows = 8
                val rh = s / rows
                for (r in 0 until rows) {
                    val cols = 6
                    val cw = s / cols
                    val offset = if (r % 2 == 0) 0 else cw / 2
                    for (c in -1..cols) {
                        val shade = 56 + rnd.nextInt(38)
                        val x1 = (c * cw + offset + 3 * f)
                        val y1 = (r * rh + 3 * f)
                        val x2 = x1 + cw - 6 * f
                        val y2 = y1 + rh - 6 * f
                        // Beveled highlight top/left edge
                        paint.shader = LinearGradient(
                            x1, y1, x2, y2,
                            Color.rgb(shade + 18, shade + 24, shade + 30),
                            Color.rgb(shade - 18, shade - 14, shade - 10),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawRoundRect(x1, y1, x2, y2, 8f * f, 8f * f, paint)
                    }
                }
                paint.shader = null
                addNoiseBlobs(canvas, rnd, s, 500, (12 * f).toInt(), Color.rgb(16, 30, 22), Color.rgb(42, 52, 58))
                addPuddles(canvas, rnd, s, 4)
            }
            TextureId.FOREST_MOSS -> {
                canvas.drawColor(Color.rgb(22, 34, 24))
                addNoiseBlobs(canvas, rnd, s, 1800, (16 * f).toInt(), Color.rgb(10, 20, 14), Color.rgb(44, 62, 38))
                // Fine grass blade strokes
                paint.strokeWidth = 1.6f * f
                repeat(750) {
                    val gx = rnd.nextFloat() * s
                    val gy = rnd.nextFloat() * s
                    paint.color = if (rnd.nextBoolean()) Color.argb(120, 38, 66, 36) else Color.argb(95, 58, 48, 30)
                    canvas.drawLine(gx, gy, gx + rnd.nextInt(-5, 6) * f, gy - rnd.nextInt(4, 11) * f, paint)
                }
            }
            TextureId.WOOD_PLANK -> {
                canvas.drawColor(Color.rgb(54, 38, 26))
                val planks = 8
                val ph = s / planks
                for (p in 0 until planks) {
                    val tone = rnd.nextInt(-12, 18)
                    val top = (p * ph + 2 * f)
                    val bot = ((p + 1) * ph - 2 * f)
                    paint.shader = LinearGradient(
                        0f, top, 0f, bot,
                        Color.rgb((78 + tone).coerceIn(28, 128), (56 + tone).coerceIn(22, 98), (38 + tone).coerceIn(16, 72)),
                        Color.rgb((52 + tone).coerceIn(18, 92), (37 + tone).coerceIn(14, 72), (24 + tone).coerceIn(10, 50)),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, top, s.toFloat(), bot, paint)
                    paint.shader = null
                    // Rich wood grain lines
                    paint.strokeWidth = 1.3f * f
                    paint.color = Color.argb(75, 22, 12, 6)
                    for (g in 0 until 9) {
                        val gy = top + 3 * f + rnd.nextFloat() * (ph - 8 * f)
                        canvas.drawLine(0f, gy, s.toFloat(), gy + rnd.nextInt(-3, 4) * f, paint)
                    }
                    // Iron nail heads
                    paint.color = Color.rgb(28, 24, 24)
                    val nailX1 = (24f + (p % 3) * 14f) * f
                    val nailX2 = s - (28f + ((p + 1) % 3) * 12f) * f
                    canvas.drawCircle(nailX1, top + ph * 0.3f, 2.6f * f, paint)
                    canvas.drawCircle(nailX1, top + ph * 0.7f, 2.6f * f, paint)
                    canvas.drawCircle(nailX2, top + ph * 0.35f, 2.6f * f, paint)
                    // Deep seam
                    paint.color = Color.rgb(16, 11, 8)
                    canvas.drawRect(0f, (p * ph).toFloat(), s.toFloat(), top, paint)
                }
            }
            TextureId.OLD_PLASTER -> {
                paint.shader = LinearGradient(0f, 0f, 0f, s.toFloat(), Color.rgb(132, 138, 130), Color.rgb(68, 72, 66), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, s.toFloat(), s.toFloat(), paint)
                paint.shader = null
                addNoiseBlobs(canvas, rnd, s, 900, (20 * f).toInt(), Color.rgb(44, 48, 42), Color.rgb(152, 146, 134))
                // Water streaks dripping from top
                paint.strokeWidth = 3f * f
                repeat(28) {
                    val sx = rnd.nextFloat() * s
                    paint.color = Color.argb(65, 36, 42, 34)
                    canvas.drawLine(sx, 0f, sx + rnd.nextInt(-4, 5) * f, rnd.nextFloat() * s * 0.85f, paint)
                }
                addCracks(canvas, rnd, s, 20, Color.argb(165, 22, 24, 20), f)
            }
            TextureId.HOSPITAL_TILE -> {
                canvas.drawColor(Color.rgb(66, 86, 86))
                val step = s / 4
                for (y in 0 until 4) {
                    for (x in 0 until 4) {
                        val alt = if ((x + y) % 2 == 0) 16 else -8
                        val j = rnd.nextInt(-6, 7)
                        val x1 = x * step + 2f * f
                        val y1 = y * step + 2f * f
                        paint.color = Color.rgb(
                            (86 + alt + j).coerceIn(30, 148),
                            (112 + alt + j).coerceIn(40, 166),
                            (112 + alt + j).coerceIn(40, 166)
                        )
                        canvas.drawRect(x1, y1, (x + 1) * step - 2f * f, (y + 1) * step - 2f * f, paint)
                        // Subtle gloss bevel
                        paint.color = Color.argb(38, 220, 245, 245)
                        canvas.drawRect(x1, y1, (x + 1) * step - 2f * f, y1 + 4f * f, paint)
                    }
                }
                addNoiseBlobs(canvas, rnd, s, 450, (12 * f).toInt(), Color.rgb(34, 48, 46), Color.rgb(108, 42, 38))
                addCracks(canvas, rnd, s, 12, Color.argb(145, 18, 26, 26), f)
            }
            TextureId.CONCRETE_DARK -> {
                canvas.drawColor(Color.rgb(50, 56, 62))
                addNoiseBlobs(canvas, rnd, s, 1300, (16 * f).toInt(), Color.rgb(26, 30, 34), Color.rgb(84, 90, 96))
                // Formwork horizontal seams
                paint.color = Color.argb(110, 18, 22, 26)
                paint.strokeWidth = 2f * f
                for (y in 0 until s step (s / 4)) {
                    canvas.drawLine(0f, y.toFloat(), s.toFloat(), y.toFloat(), paint)
                }
                addCracks(canvas, rnd, s, 22, Color.argb(165, 14, 16, 20), f)
            }
            TextureId.OBSIDIAN_RUNE -> {
                canvas.drawColor(Color.rgb(22, 20, 28))
                addNoiseBlobs(canvas, rnd, s, 800, (14 * f).toInt(), Color.rgb(10, 8, 16), Color.rgb(48, 40, 58))
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f * f
                paint.color = Color.argb(210, 220, 48, 42)
                canvas.drawCircle(s / 2f, s / 2f, s * 0.35f, paint)
                paint.strokeWidth = 3f * f
                paint.color = Color.argb(200, 245, 168, 66)
                canvas.drawCircle(s / 2f, s / 2f, s * 0.24f, paint)
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4.0
                    val x1 = (s / 2f + kotlin.math.cos(a) * s * 0.22f).toFloat()
                    val y1 = (s / 2f + kotlin.math.sin(a) * s * 0.22f).toFloat()
                    val x2 = (s / 2f + kotlin.math.cos(a) * s * 0.40f).toFloat()
                    val y2 = (s / 2f + kotlin.math.sin(a) * s * 0.40f).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, paint)
                }
                paint.style = Paint.Style.FILL
            }
            TextureId.TREE_BARK -> {
                canvas.drawColor(Color.rgb(40, 32, 24))
                paint.strokeWidth = 5f * f
                for (i in 0 until 64) {
                    val x = rnd.nextFloat() * s
                    paint.color = if (rnd.nextBoolean()) Color.rgb(24, 18, 14) else Color.rgb(64, 50, 38)
                    canvas.drawLine(x, 0f, x + rnd.nextInt(-14, 15) * f, s.toFloat(), paint)
                }
                addNoiseBlobs(canvas, rnd, s, 420, (12 * f).toInt(), Color.rgb(22, 42, 24), Color.rgb(28, 20, 14))
            }
            TextureId.FOLIAGE -> {
                canvas.drawColor(Color.rgb(16, 36, 22))
                addNoiseBlobs(canvas, rnd, s, 1800, (14 * f).toInt(), Color.rgb(8, 22, 14), Color.rgb(38, 72, 42))
            }
            TextureId.RUSTED_IRON -> {
                canvas.drawColor(Color.rgb(58, 52, 50))
                addNoiseBlobs(canvas, rnd, s, 950, (16 * f).toInt(), Color.rgb(108, 48, 26), Color.rgb(34, 38, 42))
                paint.color = Color.rgb(20, 18, 18)
                paint.strokeWidth = 7f * f
                for (x in (16 * f).toInt() until s step (32 * f).toInt()) {
                    canvas.drawLine(x.toFloat(), 0f, x.toFloat(), s.toFloat(), paint)
                }
            }
            TextureId.FABRIC_BED -> {
                canvas.drawColor(Color.rgb(138, 134, 124))
                // Quilted mattress grid
                paint.color = Color.argb(60, 80, 76, 68)
                paint.strokeWidth = 2f * f
                val step = s / 8
                for (i in 0 until s step step) {
                    canvas.drawLine(i.toFloat(), 0f, i.toFloat(), s.toFloat(), paint)
                    canvas.drawLine(0f, i.toFloat(), s.toFloat(), i.toFloat(), paint)
                }
                addNoiseBlobs(canvas, rnd, s, 600, (14 * f).toInt(), Color.rgb(96, 86, 74), Color.rgb(156, 152, 142))
                // Subtle aged stain
                addNoiseBlobs(canvas, rnd, s, 30, (24 * f).toInt(), Color.rgb(104, 48, 42), Color.rgb(92, 82, 58))
            }
            TextureId.SURVIVOR_JACKET -> {
                canvas.drawColor(Color.rgb(58, 78, 86))
                addNoiseBlobs(canvas, rnd, s, 500, (12 * f).toInt(), Color.rgb(38, 54, 62), Color.rgb(88, 108, 114))
                // Tactical seam lines
                paint.color = Color.argb(120, 24, 30, 34)
                paint.strokeWidth = 3f * f
                canvas.drawLine(s * 0.5f, 0f, s * 0.5f, s.toFloat(), paint)
                canvas.drawLine(0f, s * 0.38f, s.toFloat(), s * 0.38f, paint)
            }
        }
        return bmp
    }

    private fun addPuddles(canvas: Canvas, rnd: Random, s: Int, count: Int) {
        val paint = Paint()
        repeat(count) {
            val cx = rnd.nextFloat() * s
            val cy = rnd.nextFloat() * s
            val r = s * (0.08f + rnd.nextFloat() * 0.12f)
            paint.shader = RadialGradient(cx, cy, r, Color.argb(95, 76, 98, 116), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, paint)
        }
        paint.shader = null
    }

    private fun addNoiseBlobs(canvas: Canvas, rnd: Random, s: Int, count: Int, maxR: Int, c1: Int, c2: Int) {
        val paint = Paint()
        repeat(count) {
            paint.color = if (rnd.nextBoolean()) c1 else c2
            paint.alpha = rnd.nextInt(32, 96)
            canvas.drawCircle(rnd.nextFloat() * s, rnd.nextFloat() * s, rnd.nextFloat() * maxR + 2f, paint)
        }
    }

    private fun addPebbles(canvas: Canvas, rnd: Random, s: Int, count: Int, color: Int) {
        val paint = Paint()
        paint.color = color
        repeat(count) {
            paint.alpha = rnd.nextInt(55, 145)
            canvas.drawCircle(rnd.nextFloat() * s, rnd.nextFloat() * s, rnd.nextFloat() * 4.5f + 1.5f, paint)
        }
    }

    private fun addCracks(canvas: Canvas, rnd: Random, s: Int, count: Int, color: Int, f: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = color
        paint.strokeWidth = 2f * f
        repeat(count) {
            var x = rnd.nextFloat() * s
            var y = rnd.nextFloat() * s
            repeat(6) {
                val nx = x + rnd.nextInt(-28, 29) * f
                val ny = y + rnd.nextInt(-28, 29) * f
                canvas.drawLine(x, y, nx, ny, paint)
                x = nx
                y = ny
            }
        }
    }
}
