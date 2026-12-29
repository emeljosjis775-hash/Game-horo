package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.random.Random

/**
 * Generates atmospheric PBR-inspired procedural textures in memory for OpenGL ES
 * so every surface in the village, forest, house, hospital, tunnel, and ritual site
 * has rich weathered grain, grime, cracks, and mossy detail with zero missing assets.
 */
object ProceduralTextures {
    fun loadAll(useHighFilter: Boolean): Map<TextureId, Int> {
        val out = mutableMapOf<TextureId, Int>()
        val size = 256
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
        val rnd = Random(id.ordinal * 7919 + 42)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (id) {
            TextureId.DIRT_GROUND -> {
                canvas.drawColor(Color.rgb(42, 36, 30))
                addNoiseBlobs(canvas, rnd, s, 900, 12, Color.rgb(28, 23, 18), Color.rgb(66, 56, 44))
                addPebbles(canvas, rnd, s, 140, Color.rgb(74, 68, 60))
            }
            TextureId.COBBLESTONE -> {
                canvas.drawColor(Color.rgb(24, 28, 30))
                val rows = 8
                val rh = s / rows
                for (r in 0 until rows) {
                    val cols = 6
                    val cw = s / cols
                    val offset = if (r % 2 == 0) 0 else cw / 2
                    for (c in -1..cols) {
                        val shade = 52 + rnd.nextInt(32)
                        paint.color = Color.rgb(shade, shade + 4, shade + 7)
                        val x1 = (c * cw + offset + 3).toFloat()
                        val y1 = (r * rh + 3).toFloat()
                        canvas.drawRoundRect(x1, y1, x1 + cw - 6, y1 + rh - 6, 7f, 7f, paint)
                    }
                }
                addNoiseBlobs(canvas, rnd, s, 320, 10, Color.rgb(18, 28, 22), Color.rgb(40, 48, 52))
            }
            TextureId.FOREST_MOSS -> {
                canvas.drawColor(Color.rgb(20, 31, 22))
                addNoiseBlobs(canvas, rnd, s, 950, 16, Color.rgb(12, 22, 15), Color.rgb(38, 54, 34))
                addNoiseBlobs(canvas, rnd, s, 180, 6, Color.rgb(46, 38, 26), Color.rgb(28, 42, 26))
            }
            TextureId.WOOD_PLANK -> {
                canvas.drawColor(Color.rgb(58, 42, 30))
                val planks = 8
                val ph = s / planks
                for (p in 0 until planks) {
                    val tone = rnd.nextInt(-10, 16)
                    paint.color = Color.rgb((68 + tone).coerceIn(25, 110), (49 + tone).coerceIn(20, 88), (34 + tone).coerceIn(15, 65))
                    canvas.drawRect(0f, (p * ph + 2).toFloat(), s.toFloat(), ((p + 1) * ph - 2).toFloat(), paint)
                    paint.color = Color.argb(65, 22, 14, 8)
                    for (g in 0 until 6) {
                        val gy = p * ph + 4 + rnd.nextInt(ph - 8)
                        canvas.drawLine(0f, gy.toFloat(), s.toFloat(), (gy + rnd.nextInt(-2, 3)).toFloat(), paint)
                    }
                    paint.color = Color.rgb(24, 18, 12)
                    canvas.drawRect(0f, (p * ph).toFloat(), s.toFloat(), (p * ph + 2).toFloat(), paint)
                }
            }
            TextureId.OLD_PLASTER -> {
                canvas.drawColor(Color.rgb(104, 108, 102))
                paint.shader = LinearGradient(0f, 0f, 0f, s.toFloat(), Color.rgb(120, 126, 120), Color.rgb(66, 70, 64), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, s.toFloat(), s.toFloat(), paint)
                paint.shader = null
                addNoiseBlobs(canvas, rnd, s, 600, 18, Color.rgb(48, 52, 46), Color.rgb(138, 134, 122))
                addCracks(canvas, rnd, s, 14, Color.argb(140, 26, 28, 24))
            }
            TextureId.HOSPITAL_TILE -> {
                canvas.drawColor(Color.rgb(74, 92, 92))
                val step = s / 4
                for (y in 0 until 4) {
                    for (x in 0 until 4) {
                        val alt = if ((x + y) % 2 == 0) 14 else -8
                        val j = rnd.nextInt(-6, 6)
                        paint.color = Color.rgb((82 + alt + j).coerceIn(30, 140), (104 + alt + j).coerceIn(40, 158), (104 + alt + j).coerceIn(40, 158))
                        canvas.drawRect(x * step + 2f, y * step + 2f, (x + 1) * step - 2f, (y + 1) * step - 2f, paint)
                    }
                }
                addNoiseBlobs(canvas, rnd, s, 280, 10, Color.rgb(42, 52, 50), Color.rgb(98, 66, 60))
                addCracks(canvas, rnd, s, 8, Color.argb(120, 22, 30, 30))
            }
            TextureId.CONCRETE_DARK -> {
                canvas.drawColor(Color.rgb(52, 56, 60))
                addNoiseBlobs(canvas, rnd, s, 800, 14, Color.rgb(30, 34, 38), Color.rgb(76, 82, 86))
                addCracks(canvas, rnd, s, 18, Color.argb(150, 18, 20, 24))
            }
            TextureId.OBSIDIAN_RUNE -> {
                canvas.drawColor(Color.rgb(24, 22, 28))
                addNoiseBlobs(canvas, rnd, s, 450, 12, Color.rgb(14, 12, 18), Color.rgb(46, 38, 52))
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = Color.argb(170, 190, 42, 42)
                canvas.drawCircle(s / 2f, s / 2f, s * 0.34f, paint)
                canvas.drawCircle(s / 2f, s / 2f, s * 0.22f, paint)
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4.0
                    val x1 = (s / 2f + kotlin.math.cos(a) * s * 0.22f).toFloat()
                    val y1 = (s / 2f + kotlin.math.sin(a) * s * 0.22f).toFloat()
                    val x2 = (s / 2f + kotlin.math.cos(a) * s * 0.38f).toFloat()
                    val y2 = (s / 2f + kotlin.math.sin(a) * s * 0.38f).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, paint)
                }
                paint.style = Paint.Style.FILL
            }
            TextureId.TREE_BARK -> {
                canvas.drawColor(Color.rgb(42, 33, 26))
                paint.strokeWidth = 5f
                for (i in 0 until 40) {
                    val x = rnd.nextFloat() * s
                    paint.color = if (rnd.nextBoolean()) Color.rgb(28, 22, 18) else Color.rgb(58, 46, 36)
                    canvas.drawLine(x, 0f, x + rnd.nextInt(-10, 11), s.toFloat(), paint)
                }
                addNoiseBlobs(canvas, rnd, s, 260, 10, Color.rgb(24, 34, 22), Color.rgb(32, 24, 18))
            }
            TextureId.FOLIAGE -> {
                canvas.drawColor(Color.rgb(18, 36, 24))
                addNoiseBlobs(canvas, rnd, s, 1100, 14, Color.rgb(10, 24, 16), Color.rgb(34, 62, 38))
            }
            TextureId.RUSTED_IRON -> {
                canvas.drawColor(Color.rgb(54, 48, 46))
                addNoiseBlobs(canvas, rnd, s, 600, 14, Color.rgb(92, 46, 28), Color.rgb(36, 38, 40))
                paint.color = Color.rgb(22, 20, 20)
                paint.strokeWidth = 8f
                for (x in 16 until s step 32) {
                    canvas.drawLine(x.toFloat(), 0f, x.toFloat(), s.toFloat(), paint)
                }
            }
        }
        return bmp
    }

    private fun addNoiseBlobs(canvas: Canvas, rnd: Random, s: Int, count: Int, maxR: Int, c1: Int, c2: Int) {
        val paint = Paint()
        repeat(count) {
            paint.color = if (rnd.nextBoolean()) c1 else c2
            paint.alpha = rnd.nextInt(32, 92)
            val cx = rnd.nextFloat() * s
            val cy = rnd.nextFloat() * s
            val rad = rnd.nextFloat() * maxR + 2f
            canvas.drawCircle(cx, cy, rad, paint)
        }
    }

    private fun addPebbles(canvas: Canvas, rnd: Random, s: Int, count: Int, color: Int) {
        val paint = Paint()
        paint.color = color
        repeat(count) {
            paint.alpha = rnd.nextInt(50, 130)
            canvas.drawCircle(rnd.nextFloat() * s, rnd.nextFloat() * s, rnd.nextFloat() * 3.5f + 1f, paint)
        }
    }

    private fun addCracks(canvas: Canvas, rnd: Random, s: Int, count: Int, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = color
        paint.strokeWidth = 2f
        repeat(count) {
            var x = rnd.nextFloat() * s
            var y = rnd.nextFloat() * s
            repeat(5) {
                val nx = x + rnd.nextInt(-24, 25)
                val ny = y + rnd.nextInt(-24, 25)
                canvas.drawLine(x, y, nx, ny, paint)
                x = nx
                y = ny
            }
        }
    }
}
