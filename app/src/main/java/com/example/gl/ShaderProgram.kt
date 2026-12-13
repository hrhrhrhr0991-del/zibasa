package com.example.gl

import android.opengl.GLES20

/**
 * Stylized-Realistic PBR-Lite OpenGL ES 2.0 Shader for Shahr-e Kandoo.
 * Supports:
 *  - 2D material texture mapping (stone, wood, brick, turquoise tile, woven fabric, ceramic glaze)
 *  - Per-vertex shading/AO + per-material tint
 *  - Oblique warm sunset key light + cool sky-blue shadow fill (prevents yellow wash-out)
 *  - Roughness/metallic-driven specular highlight + Fresnel ceramic/glass rim
 *  - Warm localized lantern point-light pool
 */
class ShaderProgram {
    val programId: Int
    val aPosition: Int
    val aNormal: Int
    val aTexCoord: Int
    val aColor: Int

    val uMVPMatrix: Int
    val uModelMatrix: Int
    val uTexture: Int
    val uBaseColor: Int
    val uTintColor: Int
    val uEmissive: Int
    val uRoughness: Int
    val uMetallic: Int

    val uLightDir: Int
    val uSunColor: Int
    val uCoolShadowColor: Int
    val uCameraPos: Int
    val uPointLightPos: Int
    val uPointLightColor: Int
    val uUvScale: Int

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal")
        aTexCoord = GLES20.glGetAttribLocation(programId, "aTexCoord")
        aColor = GLES20.glGetAttribLocation(programId, "aColor")

        uMVPMatrix = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
        uModelMatrix = GLES20.glGetUniformLocation(programId, "uModelMatrix")
        uTexture = GLES20.glGetUniformLocation(programId, "uTexture")
        uBaseColor = GLES20.glGetUniformLocation(programId, "uBaseColor")
        uTintColor = GLES20.glGetUniformLocation(programId, "uTintColor")
        uEmissive = GLES20.glGetUniformLocation(programId, "uEmissive")
        uRoughness = GLES20.glGetUniformLocation(programId, "uRoughness")
        uMetallic = GLES20.glGetUniformLocation(programId, "uMetallic")

        uLightDir = GLES20.glGetUniformLocation(programId, "uLightDir")
        uSunColor = GLES20.glGetUniformLocation(programId, "uSunColor")
        uCoolShadowColor = GLES20.glGetUniformLocation(programId, "uCoolShadowColor")
        uCameraPos = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uPointLightPos = GLES20.glGetUniformLocation(programId, "uPointLightPos")
        uPointLightColor = GLES20.glGetUniformLocation(programId, "uPointLightColor")
        uUvScale = GLES20.glGetUniformLocation(programId, "uUvScale")
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            uniform mat4 uModelMatrix;
            uniform vec2 uUvScale;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aTexCoord;
            attribute vec4 aColor;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec2 vTexCoord;
            varying vec4 vVertColor;
            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize(mat3(uModelMatrix) * aNormal);
                vTexCoord = aTexCoord * uUvScale;
                vVertColor = aColor;
                gl_Position = uMVPMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform vec4 uBaseColor;
            uniform vec3 uTintColor;
            uniform vec3 uEmissive;
            uniform float uRoughness;
            uniform float uMetallic;
            uniform vec3 uLightDir;
            uniform vec3 uSunColor;
            uniform vec3 uCoolShadowColor;
            uniform vec3 uCameraPos;
            uniform vec3 uPointLightPos;
            uniform vec3 uPointLightColor;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec2 vTexCoord;
            varying vec4 vVertColor;

            void main() {
                vec3 N = normalize(vWorldNormal);
                vec3 L = normalize(uLightDir);
                vec3 V = normalize(uCameraPos - vWorldPos);
                vec3 H = normalize(L + V);

                vec4 texSample = texture2D(uTexture, vTexCoord);
                vec3 albedo = texSample.rgb * uBaseColor.rgb * uTintColor * vVertColor.rgb;
                float alpha = uBaseColor.a * vVertColor.a;

                // Soft oblique sunset key + cool blue-violet shadow fill (prevents uniform yellow wash)
                float ndotl = max(dot(N, L), 0.0);
                float wrapDiffuse = clamp((dot(N, L) + 0.28) / 1.28, 0.0, 1.0);
                float hemi = clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 coolFill = uCoolShadowColor * mix(0.62, 1.06, hemi);
                vec3 sunDirect = uSunColor * mix(ndotl, wrapDiffuse, uRoughness * 0.45) * 0.86;

                // Controlled roughness-driven specular (satin ceramic & brass gleam without blinding glare)
                float shininess = mix(48.0, 8.0, clamp(uRoughness, 0.08, 1.0));
                float specIntensity = (1.0 - uRoughness) * mix(0.26, 0.78, uMetallic);
                float spec = pow(max(dot(N, H), 0.0), shininess) * specIntensity;
                vec3 specCol = mix(uSunColor, albedo * uSunColor, uMetallic);

                // Subtle Fresnel glaze rim on ceramic, tile, and glass (capped so wall edges stay crisp)
                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.6) * (1.0 - uRoughness * 0.76) * 0.14;
                vec3 rimCol = mix(uCoolShadowColor * 1.05, uSunColor, ndotl) * fresnel;

                // Soft localized warm amber point light (wider smooth falloff & capped so avatar/wall never wash out)
                vec3 toLight = uPointLightPos - vWorldPos;
                float dist = length(toLight);
                float atten = 1.0 / (1.0 + 0.55 * dist + 0.28 * dist * dist);
                float pNdotL = max(dot(N, normalize(toLight)), 0.0);
                vec3 pointContrib = min(uPointLightColor * (pNdotL * 0.65 + 0.25) * atten, vec3(0.42));

                vec3 lit = albedo * (coolFill + sunDirect + pointContrib) + specCol * spec + rimCol + min(uEmissive, vec3(0.68));

                // Soft atmospheric sunset depth haze at far horizon only
                float camDist = length(uCameraPos - vWorldPos);
                float haze = clamp((camDist - 18.0) / 28.0, 0.0, 0.22);
                lit = mix(lit, uCoolShadowColor * 1.35, haze);

                // Gentle highlight roll-off prevents blown-out hotspots on tiles or near lanterns
                vec3 softLit = lit / (vec3(1.0) + max(lit - vec3(0.78), vec3(0.0)) * 0.45);
                gl_FragColor = vec4(clamp(softLit, 0.0, 1.0), alpha);
            }
        """
    }
}
