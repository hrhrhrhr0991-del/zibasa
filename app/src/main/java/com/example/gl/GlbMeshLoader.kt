package com.example.gl

import android.content.res.AssetManager
import android.opengl.GLES20
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

data class GlbMaterialData(
    val name: String,
    val baseColor: FloatArray,
    val roughness: Float,
    val metallic: Float,
    val emissive: FloatArray,
    val textureKey: String,
    val alphaBlend: Boolean
)

data class GlbPrimitiveData(
    val interleavedVertices: FloatArray, // pos(3) + normal(3) + uv(2) + color(4) = 12 floats/vert
    val indices: ShortArray,
    val material: GlbMaterialData
)

data class GlbNodeData(
    val name: String,
    val translation: FloatArray,
    val primitives: List<GlbPrimitiveData>
)

data class ParsedGlbModel(
    val assetPath: String,
    val nodes: List<GlbNodeData>
) {
    val totalTriangles: Int
        get() = nodes.sumOf { n -> n.primitives.sumOf { it.indices.size / 3 } }
    val totalVertices: Int
        get() = nodes.sumOf { n -> n.primitives.sumOf { it.interleavedVertices.size / 12 } }

    fun findNode(name: String): GlbNodeData? = nodes.firstOrNull { it.name == name }
}

/** GPU-ready primitive with direct NIO vertex & index buffers for fast OpenGL ES 2.0 draws. */
class GpuPrimitive(val data: GlbPrimitiveData) {
    val indexCount: Int = data.indices.size
    val material: GlbMaterialData = data.material

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(data.interleavedVertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(data.interleavedVertices)
            position(0)
        }

    private val indexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(data.indices.size * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
        .apply {
            put(data.indices)
            position(0)
        }

    fun draw(prog: ShaderProgram) {
        val stride = 12 * 4

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(prog.aPosition)
        GLES20.glVertexAttribPointer(prog.aPosition, 3, GLES20.GL_FLOAT, false, stride, vertexBuffer)

        vertexBuffer.position(3)
        GLES20.glEnableVertexAttribArray(prog.aNormal)
        GLES20.glVertexAttribPointer(prog.aNormal, 3, GLES20.GL_FLOAT, false, stride, vertexBuffer)

        vertexBuffer.position(6)
        GLES20.glEnableVertexAttribArray(prog.aTexCoord)
        GLES20.glVertexAttribPointer(prog.aTexCoord, 2, GLES20.GL_FLOAT, false, stride, vertexBuffer)

        vertexBuffer.position(8)
        GLES20.glEnableVertexAttribArray(prog.aColor)
        GLES20.glVertexAttribPointer(prog.aColor, 4, GLES20.GL_FLOAT, false, stride, vertexBuffer)

        indexBuffer.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, indexBuffer)
    }
}

class GpuNode(
    val name: String,
    val translation: FloatArray,
    val primitives: List<GpuPrimitive>
)

class GpuModel(
    val assetPath: String,
    val nodes: List<GpuNode>
) {
    fun node(name: String): GpuNode? = nodes.firstOrNull { it.name == name }
}

/**
 * Pure Kotlin glTF 2.0 Binary (.glb) loader.
 * Parses standard GLB header, JSON chunk, and BIN chunk into GPU-ready textured meshes.
 */
object GlbMeshLoader {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    fun loadGpuModel(assets: AssetManager, assetPath: String): GpuModel {
        val bytes = assets.open(assetPath).use { it.readBytes() }
        val parsed = parseGlb(bytes, assetPath)
        val gpuNodes = parsed.nodes.map { n ->
            GpuNode(
                name = n.name,
                translation = n.translation,
                primitives = n.primitives.map { GpuPrimitive(it) }
            )
        }
        return GpuModel(assetPath, gpuNodes)
    }

    /** Pure-JVM testable glTF 2.0 binary parser (no OpenGL context required). */
    fun parseGlb(bytes: ByteArray, assetPath: String = "memory.glb"): ParsedGlbModel {
        require(bytes.size >= 20) { "GLB file too small: $assetPath" }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        val version = bb.int
        val totalLen = bb.int
        require(magic == GLB_MAGIC) { "Invalid GLB magic in $assetPath" }
        require(version == 2) { "Unsupported glTF version $version in $assetPath" }
        require(totalLen <= bytes.size) { "Truncated GLB file: $assetPath" }

        var jsonText: String? = null
        var binOffset = -1
        var binLength = 0

        while (bb.position() + 8 <= totalLen) {
            val chunkLen = bb.int
            val chunkType = bb.int
            val dataStart = bb.position()
            if (chunkType == CHUNK_JSON) {
                jsonText = String(bytes, dataStart, chunkLen, Charsets.UTF_8)
            } else if (chunkType == CHUNK_BIN) {
                binOffset = dataStart
                binLength = chunkLen
            }
            bb.position((dataStart + chunkLen).coerceAtMost(bytes.size))
        }

        require(jsonText != null && binOffset >= 0 && binLength > 0) {
            "Missing JSON or BIN chunk in $assetPath"
        }

        val root = JSONObject(jsonText)
        val bufferViews = root.getJSONArray("bufferViews")
        val accessors = root.getJSONArray("accessors")
        val meshesArr = root.getJSONArray("meshes")
        val nodesArr = root.getJSONArray("nodes")
        val matsArr = root.optJSONArray("materials")

        val materials = mutableListOf<GlbMaterialData>()
        if (matsArr != null) {
            for (i in 0 until matsArr.length()) {
                val m = matsArr.getJSONObject(i)
                val pbr = m.optJSONObject("pbrMetallicRoughness")
                val bcArr = pbr?.optJSONArray("baseColorFactor")
                val baseColor = if (bcArr != null && bcArr.length() >= 4) {
                    floatArrayOf(
                        bcArr.getDouble(0).toFloat(),
                        bcArr.getDouble(1).toFloat(),
                        bcArr.getDouble(2).toFloat(),
                        bcArr.getDouble(3).toFloat()
                    )
                } else floatArrayOf(1f, 1f, 1f, 1f)

                val emArr = m.optJSONArray("emissiveFactor")
                val emissive = if (emArr != null && emArr.length() >= 3) {
                    floatArrayOf(
                        emArr.getDouble(0).toFloat(),
                        emArr.getDouble(1).toFloat(),
                        emArr.getDouble(2).toFloat()
                    )
                } else floatArrayOf(0f, 0f, 0f)

                val extras = m.optJSONObject("extras")
                val texKey = extras?.optString("textureKey", "tex_glazed_ceramic") ?: "tex_glazed_ceramic"

                materials += GlbMaterialData(
                    name = m.optString("name", "mat_$i"),
                    baseColor = baseColor,
                    roughness = pbr?.optDouble("roughnessFactor", 0.7)?.toFloat() ?: 0.7f,
                    metallic = pbr?.optDouble("metallicFactor", 0.0)?.toFloat() ?: 0.0f,
                    emissive = emissive,
                    textureKey = texKey,
                    alphaBlend = m.optString("alphaMode", "OPAQUE") == "BLEND"
                )
            }
        }
        val defaultMat = GlbMaterialData(
            name = "default",
            baseColor = floatArrayOf(1f, 1f, 1f, 1f),
            roughness = 0.7f,
            metallic = 0f,
            emissive = floatArrayOf(0f, 0f, 0f),
            textureKey = "tex_glazed_ceramic",
            alphaBlend = false
        )

        fun readFloatAccessor(accIdx: Int, components: Int): FloatArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val byteOffset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val viewBb = ByteBuffer.wrap(bytes, byteOffset, count * components * 4).order(ByteOrder.LITTLE_ENDIAN)
            val out = FloatArray(count * components)
            viewBb.asFloatBuffer().get(out)
            return out
        }

        fun readShortIndices(accIdx: Int): ShortArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val compType = acc.getInt("componentType")
            val byteOffset = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            return if (compType == 5123) { // UNSIGNED_SHORT
                val viewBb = ByteBuffer.wrap(bytes, byteOffset, count * 2).order(ByteOrder.LITTLE_ENDIAN)
                val out = ShortArray(count)
                viewBb.asShortBuffer().get(out)
                out
            } else { // UNSIGNED_INT fallback
                val viewBb = ByteBuffer.wrap(bytes, byteOffset, count * 4).order(ByteOrder.LITTLE_ENDIAN)
                ShortArray(count) { viewBb.int.toShort() }
            }
        }

        val parsedNodes = mutableListOf<GlbNodeData>()
        for (ni in 0 until nodesArr.length()) {
            val nObj = nodesArr.getJSONObject(ni)
            val name = nObj.optString("name", "node_$ni")
            val tArr = nObj.optJSONArray("translation")
            val translation = if (tArr != null && tArr.length() >= 3) {
                floatArrayOf(tArr.getDouble(0).toFloat(), tArr.getDouble(1).toFloat(), tArr.getDouble(2).toFloat())
            } else floatArrayOf(0f, 0f, 0f)

            val meshIdx = nObj.optInt("mesh", -1)
            val primsList = mutableListOf<GlbPrimitiveData>()
            if (meshIdx >= 0) {
                val meshObj = meshesArr.getJSONObject(meshIdx)
                val primsArr = meshObj.getJSONArray("primitives")
                for (pi in 0 until primsArr.length()) {
                    val pObj = primsArr.getJSONObject(pi)
                    val attrs = pObj.getJSONObject("attributes")
                    val pos = readFloatAccessor(attrs.getInt("POSITION"), 3)
                    val vertCount = pos.size / 3
                    val nrm = if (attrs.has("NORMAL")) readFloatAccessor(attrs.getInt("NORMAL"), 3)
                    else FloatArray(vertCount * 3) { if (it % 3 == 1) 1f else 0f }
                    val uvs = if (attrs.has("TEXCOORD_0")) readFloatAccessor(attrs.getInt("TEXCOORD_0"), 2)
                    else FloatArray(vertCount * 2)
                    val cols = if (attrs.has("COLOR_0")) readFloatAccessor(attrs.getInt("COLOR_0"), 4)
                    else FloatArray(vertCount * 4) { 1f }
                    val indices = readShortIndices(pObj.getInt("indices"))
                    val matIdx = pObj.optInt("material", -1)
                    val mat = if (matIdx in materials.indices) materials[matIdx] else defaultMat

                    val interleaved = FloatArray(vertCount * 12)
                    for (v in 0 until vertCount) {
                        val dst = v * 12
                        interleaved[dst] = pos[v * 3]
                        interleaved[dst + 1] = pos[v * 3 + 1]
                        interleaved[dst + 2] = pos[v * 3 + 2]
                        interleaved[dst + 3] = nrm[v * 3]
                        interleaved[dst + 4] = nrm[v * 3 + 1]
                        interleaved[dst + 5] = nrm[v * 3 + 2]
                        interleaved[dst + 6] = uvs[v * 2]
                        interleaved[dst + 7] = uvs[v * 2 + 1]
                        interleaved[dst + 8] = cols[v * 4]
                        interleaved[dst + 9] = cols[v * 4 + 1]
                        interleaved[dst + 10] = cols[v * 4 + 2]
                        interleaved[dst + 11] = cols[v * 4 + 3]
                    }
                    primsList += GlbPrimitiveData(interleaved, indices, mat)
                }
            }
            parsedNodes += GlbNodeData(name, translation, primsList)
        }

        return ParsedGlbModel(assetPath, parsedNodes)
    }
}
