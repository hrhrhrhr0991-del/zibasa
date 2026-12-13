package com.example.gl

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Real-time procedural OpenGL ES 2.0 3D Sunset Sky Gradient backdrop.
 * Renders a living horizon-to-zenith atmospheric gradient (golden-peach -> rose-amber -> lavender-violet),
 * soft wispy sunset cloud ribbons, and a parallax-shifting golden sunset disc behind the 3D skyline.
 * Adapts dynamically to Sunset, Festival Twilight, Rain, and Forest modes — never uses a static image.
 */
class SkyBackdrop {
    private val programId: Int
    private val aPos: Int
    private val uHorizonColor: Int
    private val uMidSkyColor: Int
    private val uZenithColor: Int
    private val uSunPos: Int
    private val uSunGlow: Int
    private val uAspect: Int
    private val uTime: Int

    private val quadBuffer: FloatBuffer

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
        aPos = GLES20.glGetAttribLocation(programId, "aPos")
        uHorizonColor = GLES20.glGetUniformLocation(programId, "uHorizonColor")
        uMidSkyColor = GLES20.glGetUniformLocation(programId, "uMidSkyColor")
        uZenithColor = GLES20.glGetUniformLocation(programId, "uZenithColor")
        uSunPos = GLES20.glGetUniformLocation(programId, "uSunPos")
        uSunGlow = GLES20.glGetUniformLocation(programId, "uSunGlow")
        uAspect = GLES20.glGetUniformLocation(programId, "uAspect")
        uTime = GLES20.glGetUniformLocation(programId, "uTime")

        val verts = floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )
        quadBuffer = ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(verts)
        quadBuffer.position(0)
    }

    fun draw(
        aspect: Float,
        orbitDeg: Float,
        timeSec: Float,
        festivalLit: Boolean,
        isRain: Boolean,
        worldTheme: String,
        reduceMotion: Boolean
    ) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(programId)

        when {
            festivalLit -> {
                // Deep Persian indigo twilight sky with warm lantern-glow horizon
                GLES20.glUniform3f(uHorizonColor, 0.34f, 0.26f, 0.36f)
                GLES20.glUniform3f(uMidSkyColor, 0.16f, 0.20f, 0.34f)
                GLES20.glUniform3f(uZenithColor, 0.07f, 0.10f, 0.21f)
                GLES20.glUniform1f(uSunGlow, 0.26f)
            }
            isRain -> {
                // Soft silver-slate rainy twilight sky
                GLES20.glUniform3f(uHorizonColor, 0.56f, 0.62f, 0.68f)
                GLES20.glUniform3f(uMidSkyColor, 0.39f, 0.47f, 0.56f)
                GLES20.glUniform3f(uZenithColor, 0.25f, 0.32f, 0.43f)
                GLES20.glUniform1f(uSunGlow, 0.05f)
            }
            worldTheme == "forest" -> {
                // Soft mint-gold dawn orchard sky
                GLES20.glUniform3f(uHorizonColor, 0.96f, 0.85f, 0.66f)
                GLES20.glUniform3f(uMidSkyColor, 0.74f, 0.84f, 0.80f)
                GLES20.glUniform3f(uZenithColor, 0.48f, 0.64f, 0.72f)
                GLES20.glUniform1f(uSunGlow, 0.85f)
            }
            else -> {
                // Signature Shahr-e Kandoo sunset: golden-peach horizon -> warm rose-amber -> lavender-violet zenith
                GLES20.glUniform3f(uHorizonColor, 1.00f, 0.75f, 0.46f)
                GLES20.glUniform3f(uMidSkyColor, 0.94f, 0.60f, 0.50f)
                GLES20.glUniform3f(uZenithColor, 0.58f, 0.50f, 0.68f)
                GLES20.glUniform1f(uSunGlow, 1.00f)
            }
        }

        // Gentle horizontal parallax for the setting sun disc as camera orbits
        val sunX = (0.76f - orbitDeg * 0.0045f).coerceIn(0.50f, 0.90f)
        val sunY = 0.78f
        GLES20.glUniform2f(uSunPos, sunX, sunY)
        GLES20.glUniform1f(uAspect, aspect.coerceAtLeast(0.4f))
        GLES20.glUniform1f(uTime, if (reduceMotion) 0f else timeSec)

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quadBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPos)

        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec2 aPos;
            varying vec2 vUv;
            void main() {
                vUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.9999, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uHorizonColor;
            uniform vec3 uMidSkyColor;
            uniform vec3 uZenithColor;
            uniform vec2 uSunPos;
            uniform float uSunGlow;
            uniform float uAspect;
            uniform float uTime;
            varying vec2 vUv;

            void main() {
                // Map vertical gradient so upper 55% of viewport shows rich sunset sky above courtyard
                float h = clamp((vUv.y - 0.36) / 0.64, 0.0, 1.0);
                vec3 skyLow = mix(uHorizonColor, uMidSkyColor, smoothstep(0.0, 0.48, h));
                vec3 sky = mix(skyLow, uZenithColor, smoothstep(0.38, 1.0, h));

                // Soft drifting sunset cloud bands
                float drift = uTime * 0.025;
                float c1 = sin((vUv.x * 7.5 + drift) + sin(vUv.y * 14.0) * 0.45);
                float c2 = cos((vUv.x * 13.0 - drift * 0.7) + vUv.y * 9.0);
                float cloudMask = smoothstep(0.35, 0.95, (c1 * 0.55 + c2 * 0.45) * 0.5 + 0.5);
                float bandMask = smoothstep(0.10, 0.35, h) * (1.0 - smoothstep(0.55, 0.96, h));
                vec3 cloudTint = mix(uHorizonColor * 1.06, vec3(1.0, 0.82, 0.64), 0.45);
                sky = mix(sky, cloudTint, cloudMask * bandMask * 0.24 * max(uSunGlow, 0.25));

                // Glowing golden sunset disc + warm atmospheric halo
                vec2 delta = (vUv - uSunPos) * vec2(uAspect, 1.0);
                float dist = length(delta);
                float sunDisc = 1.0 - smoothstep(0.026, 0.036, dist);
                float innerHalo = exp(-dist * 7.5) * 0.52;
                float wideHalo = exp(-dist * 2.6) * 0.22;
                vec3 sunColor = vec3(1.0, 0.94, 0.72);
                vec3 haloColor = vec3(1.0, 0.74, 0.40);
                sky += (sunColor * sunDisc * 0.92 + haloColor * (innerHalo + wideHalo)) * uSunGlow;

                gl_FragColor = vec4(clamp(sky, 0.0, 1.0), 1.0);
            }
        """
    }
}
