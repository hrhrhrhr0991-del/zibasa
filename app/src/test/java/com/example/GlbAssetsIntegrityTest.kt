package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.gl.GlbMeshLoader
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GlbAssetsIntegrityTest {

    @Test
    fun allTwelveGlbModels_parseCleanlyWithRequiredHeroNodes() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val assets = app.assets

        val expectedModels = mapOf(
            "models/avatar_artisan.glb" to listOf("torso_robe", "head_face", "arm_left", "arm_right", "leg_left", "leg_right"),
            "models/home_cutaway.glb" to listOf("home_structure"),
            "models/bitter_orange_tree.glb" to listOf("tree_canopy"),
            "models/glazed_care_jar.glb" to listOf("jar_body", "jar_balm", "jar_lid"),
            "models/courtyard_fountain.glb" to listOf("fountain_basin"),
            "models/pottery_workshop.glb" to listOf("workshop_building"),
            "models/bazaar_stall.glb" to listOf("bazaar_pavilion"),
            "models/persian_lantern.glb" to listOf("lantern_body"),
            "models/woven_basket.glb" to listOf("basket_full"),
            "models/care_table_set.glb" to listOf("care_table", "table_lamp_shade"),
            "models/neighbor_npc.glb" to listOf("neighbor_figure"),
            "models/persian_skyline.glb" to listOf("skyline_backdrop")
        )

        for ((path, requiredNodes) in expectedModels) {
            val bytes = assets.open(path).use { it.readBytes() }
            val parsed = GlbMeshLoader.parseGlb(bytes, path)
            assertTrue("Model $path should have > 100 triangles", parsed.totalTriangles > 100)
            assertTrue("Model $path should have > 100 vertices", parsed.totalVertices > 100)
            for (nodeName in requiredNodes) {
                val node = parsed.findNode(nodeName)
                assertNotNull("Missing node '$nodeName' in $path", node)
                assertTrue("Node '$nodeName' in $path has no geometry", node!!.primitives.isNotEmpty())
            }
        }
    }

    @Test
    fun allSevenMaterialTextures_andAssetManifest_areBundledAndValid() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val assets = app.assets

        val manifestJson = assets.open("ASSET_MANIFEST.json").bufferedReader().use { it.readText() }
        val root = JSONObject(manifestJson)
        val models = root.getJSONArray("models")
        val textures = root.getJSONArray("textures")
        assertEquals(12, models.length())
        assertEquals(7, textures.length())

        val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        for (i in 0 until textures.length()) {
            val file = textures.getJSONObject(i).getString("file")
            val raw = assets.open("textures/$file").use { it.readBytes() }
            assertTrue("Texture $file too small", raw.size > 1024)
            for (b in pngMagic.indices) {
                assertEquals("Invalid PNG magic in $file", pngMagic[b], raw[b])
            }
        }
    }

    @Test
    fun architecturalStrata_haveNoVerticalCoplanarOverlapInHomeAndWorkshop() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val assets = app.assets

        fun yRangeForMaterial(glbPath: String, nodeName: String, matName: String): Pair<Float, Float> {
            val bytes = assets.open(glbPath).use { it.readBytes() }
            val parsed = GlbMeshLoader.parseGlb(bytes, glbPath)
            val node = parsed.findNode(nodeName)!!
            val prim = node.primitives.first { it.material.name == matName }
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            val verts = prim.interleavedVertices
            var i = 1
            while (i < verts.size) {
                val y = verts[i]
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                i += 12
            }
            return minY to maxY
        }

        // Home cutaway: stucco (0.16..1.90) must not overlap roof brick coping (2.08..2.22),
        // and turquoise cornice must sit cleanly between them without intersecting coping!
        val (_, stuccoMaxY) = yRangeForMaterial("models/home_cutaway.glb", "home_structure", "peach_stucco")
        val (copingMinY, _) = yRangeForMaterial("models/home_cutaway.glb", "home_structure", "brick_coping")
        val (_, tileMaxY) = yRangeForMaterial("models/home_cutaway.glb", "home_structure", "turquoise_spandrel")
        assertTrue("Home stucco ($stuccoMaxY) must stop well below brick coping ($copingMinY)", stuccoMaxY <= 1.91f)
        assertTrue("Home tile ($tileMaxY) must not penetrate brick coping ($copingMinY)", tileMaxY <= copingMinY + 0.005f)

        // Workshop: plaster upper wall (<=1.66) must not overlap turquoise cornice (1.66..1.84)
        val (_, workshopPlasterMaxY) = yRangeForMaterial("models/pottery_workshop.glb", "workshop_building", "kiln_plaster")
        val (workshopTileMinY, _) = yRangeForMaterial("models/pottery_workshop.glb", "workshop_building", "tile_cornice")
        assertTrue(
            "Workshop plaster ($workshopPlasterMaxY) must not overlap tile cornice ($workshopTileMinY)",
            workshopPlasterMaxY <= workshopTileMinY + 0.005f
        )
    }

    @Test
    fun regeneratedMeshes_haveFiniteUvs_andAvatarBootsAreGrounded() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val assets = app.assets

        val avatarBytes = assets.open("models/avatar_artisan.glb").use { it.readBytes() }
        val avatar = GlbMeshLoader.parseGlb(avatarBytes, "models/avatar_artisan.glb")
        for (nodeName in listOf("leg_left", "leg_right")) {
            val node = avatar.findNode(nodeName)!!
            var minY = Float.POSITIVE_INFINITY
            for (prim in node.primitives) {
                val verts = prim.interleavedVertices
                var i = 0
                while (i < verts.size) {
                    val y = verts[i + 1]
                    val u = verts[i + 6]
                    val v = verts[i + 7]
                    assertTrue("Non-finite UV in $nodeName", u.isFinite() && v.isFinite())
                    if (y < minY) minY = y
                    i += 12
                }
            }
            assertTrue("Boot sole in $nodeName ($minY) should sit cleanly around -0.48m", minY in -0.50f..-0.46f)
        }

        val homeBytes = assets.open("models/home_cutaway.glb").use { it.readBytes() }
        val home = GlbMeshLoader.parseGlb(homeBytes, "models/home_cutaway.glb")
        val homeNode = home.findNode("home_structure")!!
        for (prim in homeNode.primitives) {
            val verts = prim.interleavedVertices
            var i = 0
            while (i < verts.size) {
                assertTrue("Non-finite UV in home_cutaway ${prim.material.name}", verts[i + 6].isFinite() && verts[i + 7].isFinite())
                i += 12
            }
        }
    }
}

