package com.example.gl

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight textured utility geometry ONLY for ground stone terrace, soft contact shadow discs,
 * proximity highlight rings, water ripples, and ambient particles.
 * All characters, buildings, trees, lanterns, baskets, tables, and jars are loaded from real .glb models.
 */
class TexturedQuadMesh(interleaved12: FloatArray) {
    val vertexCount: Int = interleaved12.size / 12
    private val buffer: FloatBuffer = ByteBuffer
        .allocateDirect(interleaved12.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(interleaved12)
            position(0)
        }

    fun draw(prog: ShaderProgram) {
        val stride = 12 * 4

        buffer.position(0)
        GLES20.glEnableVertexAttribArray(prog.aPosition)
        GLES20.glVertexAttribPointer(prog.aPosition, 3, GLES20.GL_FLOAT, false, stride, buffer)

        buffer.position(3)
        GLES20.glEnableVertexAttribArray(prog.aNormal)
        GLES20.glVertexAttribPointer(prog.aNormal, 3, GLES20.GL_FLOAT, false, stride, buffer)

        buffer.position(6)
        GLES20.glEnableVertexAttribArray(prog.aTexCoord)
        GLES20.glVertexAttribPointer(prog.aTexCoord, 2, GLES20.GL_FLOAT, false, stride, buffer)

        buffer.position(8)
        GLES20.glEnableVertexAttribArray(prog.aColor)
        GLES20.glVertexAttribPointer(prog.aColor, 4, GLES20.GL_FLOAT, false, stride, buffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }
}

object UtilityMeshes {

    private fun MutableList<Float>.addVert(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f
    ) {
        add(x); add(y); add(z)
        add(nx); add(ny); add(nz)
        add(u); add(v)
        add(r); add(g); add(b); add(a)
    }

    /** Flat textured ground plane (1x1 centered on origin, facing +Y). */
    fun createGroundPlane(): TexturedQuadMesh {
        val v = mutableListOf<Float>()
        val h = 0.5f
        v.addVert(-h, 0f, h, 0f, 1f, 0f, 0f, 1f)
        v.addVert(h, 0f, h, 0f, 1f, 0f, 1f, 1f)
        v.addVert(h, 0f, -h, 0f, 1f, 0f, 1f, 0f)
        v.addVert(-h, 0f, h, 0f, 1f, 0f, 0f, 1f)
        v.addVert(h, 0f, -h, 0f, 1f, 0f, 1f, 0f)
        v.addVert(-h, 0f, -h, 0f, 1f, 0f, 0f, 0f)
        return TexturedQuadMesh(v.toFloatArray())
    }

    /** Soft radial-feathered contact shadow disc (alpha fades cleanly to 0 at edge). */
    fun createSoftShadowDisc(segments: Int = 18): TexturedQuadMesh {
        val v = mutableListOf<Float>()
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val x0 = 0.5f * cos(a0); val z0 = 0.5f * sin(a0)
            val x1 = 0.5f * cos(a1); val z1 = 0.5f * sin(a1)
            v.addVert(0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.5f, 1f, 1f, 1f, 1.0f)
            v.addVert(x1, 0f, z1, 0f, 1f, 0f, 0.5f + x1, 0.5f + z1, 1f, 1f, 1f, 0.0f)
            v.addVert(x0, 0f, z0, 0f, 1f, 0f, 0.5f + x0, 0.5f + z0, 1f, 1f, 1f, 0.0f)
        }
        return TexturedQuadMesh(v.toFloatArray())
    }

    /** Hollow interactive floor ring for station proximity & active destination highlight. */
    fun createFloorRing(segments: Int = 24, innerRatio: Float = 0.76f): TexturedQuadMesh {
        val v = mutableListOf<Float>()
        val outer = 0.5f
        val inner = 0.5f * innerRatio
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            val ox0 = outer * c0; val oz0 = outer * s0
            val ox1 = outer * c1; val oz1 = outer * s1
            val ix0 = inner * c0; val iz0 = inner * s0
            val ix1 = inner * c1; val iz1 = inner * s1

            v.addVert(ix0, 0f, iz0, 0f, 1f, 0f, 0f, 0f)
            v.addVert(ox1, 0f, oz1, 0f, 1f, 0f, 1f, 1f)
            v.addVert(ox0, 0f, oz0, 0f, 1f, 0f, 1f, 0f)

            v.addVert(ix0, 0f, iz0, 0f, 1f, 0f, 0f, 0f)
            v.addVert(ix1, 0f, iz1, 0f, 1f, 0f, 0f, 1f)
            v.addVert(ox1, 0f, oz1, 0f, 1f, 0f, 1f, 1f)
        }
        return TexturedQuadMesh(v.toFloatArray())
    }

    /** Soft textured bevel-edged stepping stone tile for courtyard paths. */
    fun createSteppingStone(segments: Int = 8): TexturedQuadMesh {
        val v = mutableListOf<Float>()
        val topY = 0.045f
        val rTop = 0.44f
        val rBot = 0.50f
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            // Top cap
            v.addVert(0f, topY, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
            v.addVert(rTop * c1, topY, rTop * s1, 0f, 1f, 0f, 0.5f + rTop * c1, 0.5f + rTop * s1)
            v.addVert(rTop * c0, topY, rTop * s0, 0f, 1f, 0f, 0.5f + rTop * c0, 0.5f + rTop * s0)
            // Bevel skirt
            val nx = (c0 + c1) * 0.5f * 0.7f
            val nz = (s0 + s1) * 0.5f * 0.7f
            v.addVert(rBot * c0, 0f, rBot * s0, nx, 0.7f, nz, 0f, 0f, 0.85f, 0.85f, 0.85f, 1f)
            v.addVert(rBot * c1, 0f, rBot * s1, nx, 0.7f, nz, 1f, 0f, 0.85f, 0.85f, 0.85f, 1f)
            v.addVert(rTop * c1, topY, rTop * s1, nx, 0.7f, nz, 1f, 1f)

            v.addVert(rBot * c0, 0f, rBot * s0, nx, 0.7f, nz, 0f, 0f, 0.85f, 0.85f, 0.85f, 1f)
            v.addVert(rTop * c1, topY, rTop * s1, nx, 0.7f, nz, 1f, 1f)
            v.addVert(rTop * c0, topY, rTop * s0, nx, 0.7f, nz, 0f, 1f)
        }
        return TexturedQuadMesh(v.toFloatArray())
    }

    /** Small diamond/octahedron sparkle for fountain droplets, care glow, and festival embers. */
    fun createSparkDiamond(): TexturedQuadMesh {
        val v = mutableListOf<Float>()
        val r = 0.5f
        val pts = arrayOf(
            floatArrayOf(r, 0f, 0f), floatArrayOf(0f, 0f, r),
            floatArrayOf(-r, 0f, 0f), floatArrayOf(0f, 0f, -r)
        )
        for (i in 0..3) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val nx = (a[0] + b[0])
            val nz = (a[2] + b[2])
            // Upper pyramid
            v.addVert(0f, r * 1.4f, 0f, nx, 0.6f, nz, 0.5f, 1f)
            v.addVert(a[0], a[1], a[2], nx, 0.6f, nz, 0f, 0.5f)
            v.addVert(b[0], b[1], b[2], nx, 0.6f, nz, 1f, 0.5f)
            // Lower pyramid
            v.addVert(0f, -r * 1.4f, 0f, nx, -0.6f, nz, 0.5f, 0f)
            v.addVert(b[0], b[1], b[2], nx, -0.6f, nz, 1f, 0.5f)
            v.addVert(a[0], a[1], a[2], nx, -0.6f, nz, 0f, 0.5f)
        }
        return TexturedQuadMesh(v.toFloatArray())
    }
}
