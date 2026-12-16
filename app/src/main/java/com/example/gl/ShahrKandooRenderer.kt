package com.example.gl

import android.content.res.AssetManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.model.LocationId
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Native OpenGL ES 2.0 Stylized-Realistic 3D Renderer for «شهر کندو».
 * Loads all 11 local glTF 2.0 (.glb) sculpted models & 7 PNG material textures from assets:
 *  - Unified articulated avatar (avatar_artisan.glb) with walking/idle/carrying/celebrate motion
 *  - Cutaway Persian courtyard home (home_cutaway.glb) with pointed arch & wooden lattice
 *  - Asymmetric bitter-orange trees (bitter_orange_tree.glb) with leaf clusters & visible fruit
 *  - Glazed ceramic care jar with separate animated hexagonal lid (glazed_care_jar.glb)
 *  - Octagonal turquoise tiled fountain, arched pottery kiln workshop, draped bazaar stall,
 *    faceted brass Persian lanterns, woven harvest baskets, walnut care table, and neighborhood NPCs.
 */
class ShahrKandooRenderer(
    private val assetManager: AssetManager,
    private val onStationProximityArrived: () -> Unit = {}
) : GLSurfaceView.Renderer {

    @Volatile
    var snapshot: SceneStateSnapshot = SceneStateSnapshot()

    @Volatile
    private var orbitOffsetDeg: Float = 0f
    @Volatile
    private var panOffsetX: Float = 0f
    @Volatile
    private var panOffsetZ: Float = 0f
    @Volatile
    private var zoomRadius: Float = CourtyardCameraRig.DEFAULT_ZOOM_RADIUS
    @Volatile
    private var joyInputX: Float = 0f
    @Volatile
    private var joyInputY: Float = 0f

    private var shader: ShaderProgram? = null
    private var skyBackdrop: SkyBackdrop? = null
    private val textureManager = TextureManager()

    // Real local .glb 3D models (12 art-target sculpted assets)
    private var avatarModel: GpuModel? = null
    private var homeModel: GpuModel? = null
    private var orangeTreeModel: GpuModel? = null
    private var careJarModel: GpuModel? = null
    private var fountainModel: GpuModel? = null
    private var workshopModel: GpuModel? = null
    private var bazaarModel: GpuModel? = null
    private var lanternModel: GpuModel? = null
    private var basketModel: GpuModel? = null
    private var careTableModel: GpuModel? = null
    private var npcModel: GpuModel? = null
    private var skylineModel: GpuModel? = null

    // Utility textured ground, soft contact shadows, proximity rings & droplets
    private var groundMesh: TexturedQuadMesh? = null
    private var shadowDiscMesh: TexturedQuadMesh? = null
    private var ringMesh: TexturedQuadMesh? = null
    private var stoneStepMesh: TexturedQuadMesh? = null
    private var sparkMesh: TexturedQuadMesh? = null

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val invVpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var viewportW = 1
    private var viewportH = 1
    private var lastFrameNs = 0L
    private var elapsedSec = 0f

    // Real 2D obstacle collision, A* pathfinding, and stride-synced time-based avatar controller
    val navEngine: CourtyardNavigationEngine = CourtyardNavigationEngine()
    // Smooth-lag wall/tile/rafter-colliding 3D camera rig
    val cameraRig: CourtyardCameraRig = CourtyardCameraRig()

    private var lastSyncedLocation: LocationId? = LocationId.HOME
    private var lastCameraMode: CameraMode = CameraMode.TITLE_MENU
    private var nearActiveStation = true
    private var lidOpenAnim = 0f
    private var celebrateTimer = 0f
    private var lastCelebrateTrigger = 0

    // Thread-safe lock for touch raycast / nav commands between UI thread and GL thread
    private val navLock = Any()

    // Rain & ember seeds
    private val rainDrops = FloatArray(48 * 3) { idx ->
        when (idx % 3) {
            0 -> ((idx * 37 % 100) / 100f - 0.5f) * 14f
            1 -> ((idx * 53 % 100) / 100f) * 8f
            else -> ((idx * 71 % 100) / 100f - 0.5f) * 12f
        }
    }

    fun onPauseBackground() {
        synchronized(navLock) {
            navEngine.onBackgroundPause()
            lastFrameNs = 0L
        }
    }

    fun onResumeBackground() {
        synchronized(navLock) {
            navEngine.onForegroundResume()
            lastFrameNs = 0L
        }
    }

    fun applyNeighborhoodDrag(dxNorm: Float, dyNorm: Float) {
        orbitOffsetDeg = (orbitOffsetDeg + dxNorm * 42f).coerceIn(-26f, 26f)
        panOffsetX = (panOffsetX - dxNorm * 1.4f).coerceIn(-1.4f, 1.4f)
        panOffsetZ = (panOffsetZ + dyNorm * 1.4f).coerceIn(-1.2f, 1.2f)
    }

    fun applyNeighborhoodZoom(scaleFactor: Float) {
        if (scaleFactor <= 0.01f) return
        zoomRadius = (zoomRadius / scaleFactor).coerceIn(
            CourtyardCameraRig.MIN_ZOOM_RADIUS,
            CourtyardCameraRig.MAX_ZOOM_RADIUS
        )
    }

    fun resetCameraOffsets() {
        orbitOffsetDeg = 0f
        panOffsetX = 0f
        panOffsetZ = 0f
        zoomRadius = CourtyardCameraRig.DEFAULT_ZOOM_RADIUS
    }

    fun setJoystickInput(x: Float, y: Float) {
        joyInputX = x.coerceIn(-1f, 1f)
        joyInputY = y.coerceIn(-1f, 1f)
    }

    /**
     * Casts a 3D touch ray through the scene:
     * 1. First checks if the ray hits the starting-room wooden Care Table / mirror / lamp / stool
     *    3D bounding box BEFORE reaching the ground plane, so tapping the wooden table never shoots
     *    through onto the floor behind the wall — instead walking cleanly up to the table's near edge.
     * 2. Otherwise intersects the ground plane (y = 0), validates walkability & A* reachability,
     *    and rejects taps inside obstacles (fountain, walls, columns, trees, room bounds).
     */
    fun handleNeighborhoodTap(touchX: Float, touchY: Float): TapNavigationResult {
        synchronized(navLock) {
            val ray = screenToWorldRay(touchX, touchY)
            if (ray != null) {
                val tGround = if (abs(ray.dy) > 1e-4f) -ray.oy / ray.dy else Float.POSITIVE_INFINITY
                val tTable = rayIntersectsAabb(
                    ox = ray.ox, oy = ray.oy, oz = ray.oz,
                    dx = ray.dx, dy = ray.dy, dz = ray.dz,
                    minX = CourtyardNavigationEngine.CARE_STOOL_MIN_X,
                    maxX = CourtyardNavigationEngine.CARE_TABLE_MAX_X,
                    minY = 0.12f,
                    maxY = 1.90f,
                    minZ = 1.30f,
                    maxZ = CourtyardNavigationEngine.CARE_TABLE_MAX_Z
                )
                if (tTable != null && (tGround <= 0f || tTable <= tGround)) {
                    val res = navEngine.requestApproachCareTable()
                    if (res is TapNavigationResult.AcceptedPath) {
                        nearActiveStation = false
                        lastSyncedLocation = LocationId.HOME
                    }
                    return res
                }

                if (tGround > 0f && tGround.isFinite()) {
                    val gx = ray.ox + ray.dx * tGround
                    val gz = ray.oz + ray.dz * tGround
                    val res = navEngine.requestTapDestination(gx, gz)
                    if (res is TapNavigationResult.AcceptedPath) {
                        nearActiveStation = false
                        if (res.matchedLocation != null) {
                            lastSyncedLocation = res.matchedLocation
                        }
                        return res
                    }
                    // Explicitly blocked by fountain, wall, column, tree, or room boundary -> NEVER enter obstacle!
                    return res
                }
            }
            // Fallback only if tap landed high on a tall building facade above horizon plane
            val picked = pickLocationAt(touchX, touchY)
                ?: return TapNavigationResult.Blocked("no_ground_hit", navEngine.avatarPos)
            val res = navEngine.requestNavigateToLocation(picked)
            if (res is TapNavigationResult.AcceptedPath) {
                nearActiveStation = false
                lastSyncedLocation = picked
            }
            return res
        }
    }

    private data class WorldRay(
        val ox: Float, val oy: Float, val oz: Float,
        val dx: Float, val dy: Float, val dz: Float
    )

    private fun screenToWorldRay(touchX: Float, touchY: Float): WorldRay? {
        if (viewportW <= 1 || viewportH <= 1) return null
        if (!Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)) return null

        val ndcX = (touchX / viewportW) * 2f - 1f
        val ndcY = 1f - (touchY / viewportH) * 2f

        val nearNdc = floatArrayOf(ndcX, ndcY, -1f, 1f)
        val farNdc = floatArrayOf(ndcX, ndcY, 1f, 1f)
        val nearW = FloatArray(4)
        val farW = FloatArray(4)

        Matrix.multiplyMV(nearW, 0, invVpMatrix, 0, nearNdc, 0)
        Matrix.multiplyMV(farW, 0, invVpMatrix, 0, farNdc, 0)
        if (abs(nearW[3]) < 1e-5f || abs(farW[3]) < 1e-5f) return null

        val nx = nearW[0] / nearW[3]
        val ny = nearW[1] / nearW[3]
        val nz = nearW[2] / nearW[3]
        val fx = farW[0] / farW[3]
        val fy = farW[1] / farW[3]
        val fz = farW[2] / farW[3]
        return WorldRay(nx, ny, nz, fx - nx, fy - ny, fz - nz)
    }

    private fun rayIntersectsAabb(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        minX: Float, maxX: Float,
        minY: Float, maxY: Float,
        minZ: Float, maxZ: Float
    ): Float? {
        var tMin = 0f
        var tMax = Float.POSITIVE_INFINITY

        fun clipAxis(o: Float, d: Float, lo: Float, hi: Float): Boolean {
            if (abs(d) < 1e-6f) {
                return o in lo..hi
            }
            val inv = 1f / d
            var t1 = (lo - o) * inv
            var t2 = (hi - o) * inv
            if (t1 > t2) {
                val tmp = t1
                t1 = t2
                t2 = tmp
            }
            if (t1 > tMin) tMin = t1
            if (t2 < tMax) tMax = t2
            return tMin <= tMax
        }

        if (!clipAxis(ox, dx, minX, maxX)) return null
        if (!clipAxis(oy, dy, minY, maxY)) return null
        if (!clipAxis(oz, dz, minZ, maxZ)) return null
        return if (tMax >= 0f) tMin else null
    }

    /** Screen-space projection picking of the 4 3D neighborhood locations. */
    fun pickLocationAt(touchX: Float, touchY: Float): LocationId? {
        if (viewportW <= 1 || viewportH <= 1) return null
        val ndcX = (touchX / viewportW) * 2f - 1f
        val ndcY = 1f - (touchY / viewportH) * 2f

        var best: LocationId? = null
        var bestDist = 0.42f
        val vec = FloatArray(4)
        val out = FloatArray(4)

        for (loc in LocationId.entries) {
            vec[0] = loc.worldX
            vec[1] = 1.0f
            vec[2] = loc.worldZ
            vec[3] = 1f
            Matrix.multiplyMV(out, 0, vpMatrix, 0, vec, 0)
            if (abs(out[3]) < 0.001f) continue
            val sx = out[0] / out[3]
            val sy = out[1] / out[3]
            val dist = sqrt((sx - ndcX) * (sx - ndcX) + (sy - ndcY) * (sy - ndcY))
            if (dist < bestDist) {
                bestDist = dist
                best = loc
            }
        }
        return best
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        shader = ShaderProgram()
        skyBackdrop = SkyBackdrop()
        textureManager.loadAll(assetManager)

        // Load all 12 real bundled glTF 2.0 (.glb) 3D models
        avatarModel = GlbMeshLoader.loadGpuModel(assetManager, "models/avatar_artisan.glb")
        homeModel = GlbMeshLoader.loadGpuModel(assetManager, "models/home_cutaway.glb")
        orangeTreeModel = GlbMeshLoader.loadGpuModel(assetManager, "models/bitter_orange_tree.glb")
        careJarModel = GlbMeshLoader.loadGpuModel(assetManager, "models/glazed_care_jar.glb")
        fountainModel = GlbMeshLoader.loadGpuModel(assetManager, "models/courtyard_fountain.glb")
        workshopModel = GlbMeshLoader.loadGpuModel(assetManager, "models/pottery_workshop.glb")
        bazaarModel = GlbMeshLoader.loadGpuModel(assetManager, "models/bazaar_stall.glb")
        lanternModel = GlbMeshLoader.loadGpuModel(assetManager, "models/persian_lantern.glb")
        basketModel = GlbMeshLoader.loadGpuModel(assetManager, "models/woven_basket.glb")
        careTableModel = GlbMeshLoader.loadGpuModel(assetManager, "models/care_table_set.glb")
        npcModel = GlbMeshLoader.loadGpuModel(assetManager, "models/neighbor_npc.glb")
        skylineModel = GlbMeshLoader.loadGpuModel(assetManager, "models/persian_skyline.glb")

        groundMesh = UtilityMeshes.createGroundPlane()
        shadowDiscMesh = UtilityMeshes.createSoftShadowDisc(20)
        ringMesh = UtilityMeshes.createFloorRing(28, 0.78f)
        stoneStepMesh = UtilityMeshes.createSteppingStone(8)
        sparkMesh = UtilityMeshes.createSparkDiamond()

        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        val ratio = viewportW.toFloat() / viewportH.toFloat()
        // Tightened near/far (0.45..44) doubles depth-buffer precision to eliminate far-wall z-fighting
        Matrix.perspectiveM(projMatrix, 0, 38f, ratio, 0.45f, 44f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = if (lastFrameNs == 0L) 0.016f else ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs
        elapsedSec += dt

        val state = snapshot
        val prog = shader ?: return

        if (state.avatarCelebrateTrigger != lastCelebrateTrigger) {
            lastCelebrateTrigger = state.avatarCelebrateTrigger
            celebrateTimer = 1.7f
        }
        if (celebrateTimer > 0f) {
            celebrateTimer = (celebrateTimer - dt).coerceAtLeast(0f)
        }

        val targetLid = if (state.jarLidOpen) 1f else 0f
        lidOpenAnim = if (state.reduceMotion) targetLid
        else lidOpenAnim + (targetLid - lidOpenAnim) * (dt * 7.5f).coerceAtMost(1f)

        updateAvatarMotion(state, dt)

        val effectiveRain = state.isRaining || state.worldTheme == "rain"
        // Balanced twilight/sunset sky — warm apricot horizon with cool twilight balance (NOT flat yellow)
        when {
            state.festivalLit -> GLES20.glClearColor(0.13f, 0.18f, 0.28f, 1f)
            effectiveRain -> GLES20.glClearColor(0.30f, 0.39f, 0.47f, 1f)
            state.worldTheme == "forest" -> GLES20.glClearColor(0.68f, 0.80f, 0.78f, 1f)
            else -> GLES20.glClearColor(0.84f, 0.72f, 0.64f, 1f)
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // Render real-time procedural sunset sky gradient + parallax sun disc behind 3D world
        val aspect = viewportW.toFloat() / viewportH.toFloat().coerceAtLeast(1f)
        skyBackdrop?.draw(
            aspect = aspect,
            orbitDeg = orbitOffsetDeg,
            timeSec = elapsedSec,
            festivalLit = state.festivalLit,
            isRain = effectiveRain,
            worldTheme = state.worldTheme,
            reduceMotion = state.reduceMotion
        )

        // Smooth lag-follow + 3D wall/tile/rafter collision pull-in camera rig
        val activeAvatarPos: Vec2
        val activeWaypoints: List<Vec2>
        val activeDest: Vec2
        synchronized(navLock) {
            activeAvatarPos = navEngine.avatarPos
            activeWaypoints = navEngine.currentWaypoints
            activeDest = if (navEngine.isMoving) {
                navEngine.currentDestination
            } else {
                navEngine.interactionAnchorFor(state.selectedLocation)
            }
        }
        cameraRig.update(
            dtSec = dt,
            cameraMode = state.cameraMode,
            avatarPos = activeAvatarPos,
            waypoints = activeWaypoints,
            destinationPos = activeDest,
            gardenProgress = state.gardenProgress,
            orbitOffsetDeg = orbitOffsetDeg,
            panOffsetX = panOffsetX,
            panOffsetZ = panOffsetZ,
            zoomRadius = zoomRadius,
            reduceMotion = state.reduceMotion
        )

        val camEye = cameraRig.eye
        val camLook = cameraRig.lookAt
        Matrix.setLookAtM(viewMatrix, 0, camEye.x, camEye.y, camEye.z, camLook.x, camLook.y, camLook.z, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(prog.programId)
        GLES20.glUniform3f(prog.uCameraPos, camEye.x, camEye.y, camEye.z)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(prog.uTexture, 0)

        // Oblique warm sunset sun + cool twilight-blue shadow fill + localized warm lantern point light
        when {
            state.festivalLit -> {
                GLES20.glUniform3f(prog.uLightDir, -0.55f, 0.52f, 0.48f)
                GLES20.glUniform3f(prog.uSunColor, 0.96f, 0.74f, 0.42f)
                GLES20.glUniform3f(prog.uCoolShadowColor, 0.28f, 0.34f, 0.50f)
                GLES20.glUniform3f(prog.uPointLightPos, 0f, 2.3f, 0.2f)
                GLES20.glUniform3f(prog.uPointLightColor, 1.35f, 0.92f, 0.38f)
            }
            effectiveRain -> {
                GLES20.glUniform3f(prog.uLightDir, -0.35f, 0.85f, 0.35f)
                GLES20.glUniform3f(prog.uSunColor, 0.72f, 0.80f, 0.88f)
                GLES20.glUniform3f(prog.uCoolShadowColor, 0.38f, 0.46f, 0.56f)
                GLES20.glUniform3f(prog.uPointLightPos, LocationId.HOME.worldX + 1.4f, 1.8f, LocationId.HOME.worldZ + 1.1f)
                GLES20.glUniform3f(prog.uPointLightColor, 0.85f, 0.62f, 0.26f)
            }
            else -> {
                // Warm oblique golden-peach sunset key + cool lavender-blue shadow fill (low glare!)
                GLES20.glUniform3f(prog.uLightDir, 0.76f, 0.48f, 0.44f)
                GLES20.glUniform3f(prog.uSunColor, 0.98f, 0.78f, 0.56f)
                GLES20.glUniform3f(prog.uCoolShadowColor, 0.45f, 0.45f, 0.62f)
                val lampX = if (state.cameraMode == CameraMode.CARE_TABLE_CLOSEUP) LocationId.HOME.worldX + 0.66f else LocationId.HOME.worldX + 0.15f
                val lampY = if (state.cameraMode == CameraMode.CARE_TABLE_CLOSEUP) 1.38f else 2.02f
                val lampZ = if (state.cameraMode == CameraMode.CARE_TABLE_CLOSEUP) LocationId.HOME.worldZ - 0.18f else LocationId.HOME.worldZ - 0.35f
                val lampPower = if (state.lampOn || state.recentSuccessGlow) 0.72f else 0.46f
                GLES20.glUniform3f(prog.uPointLightPos, lampX, lampY, lampZ)
                GLES20.glUniform3f(prog.uPointLightColor, 1.0f * lampPower, 0.72f * lampPower, 0.32f * lampPower)
            }
        }

        // 0) Distant Real 3D Persian Skyline (turquoise dome, twin minarets & cypresses with camera parallax)
        skylineModel?.let { skyline ->
            drawGlbModel(
                prog, skyline,
                tx = 1.4f, ty = -0.35f, tz = -11.4f,
                sx = 1.18f, sy = 1.18f, sz = 1.18f,
                rotYDeg = -6f,
                emissiveBoost = if (state.festivalLit) 0.08f else 0.02f
            )
        }

        // 1) Textured cobblestone courtyard terrace, meadow, 8-point star turquoise pool & illuminated paths
        drawCourtyardGroundAndFountain(prog, state, effectiveRain)

        // 2) Cutaway Persian Home + Walnut Care Table + Glazed Ceramic Jar with separate animated Hex Lid
        drawHomeAndCareTable(prog, state)

        // 3) Bitter-Orange Orchard (asymmetric trees with fruit), woven baskets & footbridge
        drawBitterOrangeGarden(prog, state)

        // 4) Pottery Kiln Workshop facing alley + live workbench assembly preview
        drawPotteryWorkshop(prog, state)

        // 5) Carved Bazaar Pavilion + hanging Persian lanterns + Neighborhood NPCs + Festival transformation!
        drawBazaarLanternsAndNpcs(prog, state)

        // 6) Unified Sculpted Articulated Artisan Avatar
        drawArticulatedAvatar(prog, state)

        // 7) Water jet sparkles, rain streaks, care shimmer, and festival lantern embers
        drawAmbientParticles(prog, state, effectiveRain)
    }

    private fun updateAvatarMotion(state: SceneStateSnapshot, dt: Float) {
        var arrivedNow = false
        synchronized(navLock) {
            if (state.cameraMode != lastCameraMode) {
                lastCameraMode = state.cameraMode
                when (state.cameraMode) {
                    CameraMode.CARE_TABLE_CLOSEUP -> {
                        val anchor = navEngine.interactionAnchorFor(LocationId.HOME)
                        navEngine.setPositionSafe(anchor.x, anchor.z, facingDeg = -145f)
                    }
                    CameraMode.WORKSHOP_TABLE_CLOSEUP -> {
                        val anchor = navEngine.interactionAnchorFor(LocationId.WORKSHOP)
                        navEngine.setPositionSafe(anchor.x, anchor.z, facingDeg = -140f)
                    }
                    CameraMode.GARDEN_RUN -> {
                        val laneOffset = (state.gardenLane - 1) * 0.85f
                        val pZ = 4.0f - state.gardenProgress * 3.5f
                        navEngine.setPositionSafe(LocationId.GARDEN.worldX + laneOffset, pZ, facingDeg = 180f)
                    }
                    CameraMode.TITLE_MENU -> {
                        lastSyncedLocation = state.selectedLocation
                    }
                    CameraMode.NEIGHBORHOOD -> {
                        lastSyncedLocation = state.selectedLocation
                    }
                }
            }

            when (state.cameraMode) {
                CameraMode.TITLE_MENU -> {
                    navEngine.step(dt, state.reduceMotion)
                }
                CameraMode.GARDEN_RUN -> {
                    val laneOffset = (state.gardenLane - 1) * 0.85f
                    val tx = (LocationId.GARDEN.worldX + laneOffset).coerceIn(1.9f, 5.2f)
                    val tz = (4.0f - state.gardenProgress * 3.5f).coerceIn(0.35f, 4.4f)
                    val dx = tx - navEngine.avatarPos.x
                    val dz = tz - navEngine.avatarPos.z
                    if (sqrt(dx * dx + dz * dz) > 0.05f) {
                        navEngine.stepDirectVelocity(dx, dz, dt)
                    } else {
                        navEngine.step(dt, state.reduceMotion)
                    }
                }
                CameraMode.CARE_TABLE_CLOSEUP, CameraMode.WORKSHOP_TABLE_CLOSEUP -> {
                    navEngine.step(dt, state.reduceMotion)
                }
                CameraMode.NEIGHBORHOOD -> {
                    val jx = joyInputX
                    val jy = joyInputY
                    val jMag = sqrt(jx * jx + jy * jy)
                    if (jMag > 0.08f) {
                        val camEye = cameraRig.eye
                        val camLook = cameraRig.lookAt
                        var fwdX = camLook.x - camEye.x
                        var fwdZ = camLook.z - camEye.z
                        val fwdLen = sqrt(fwdX * fwdX + fwdZ * fwdZ).coerceAtLeast(1e-4f)
                        fwdX /= fwdLen
                        fwdZ /= fwdLen
                        val rightX = -fwdZ
                        val rightZ = fwdX
                        val worldDirX = rightX * jx + fwdX * jy
                        val worldDirZ = rightZ * jx + fwdZ * jy
                        navEngine.stepDirectVelocity(worldDirX, worldDirZ, dt, speedScale = jMag.coerceAtMost(1f))
                        val anchor = navEngine.interactionAnchorFor(state.selectedLocation)
                        nearActiveStation = navEngine.avatarPos.distTo(anchor) < 1.25f
                        // Sync selectedLocation when user manually walks right up to another station without snapping back!
                        for (loc in LocationId.entries) {
                            if (navEngine.avatarPos.distTo(navEngine.interactionAnchorFor(loc)) < 0.90f &&
                                loc != lastSyncedLocation
                            ) {
                                lastSyncedLocation = loc
                            }
                        }
                    } else {
                        if (state.selectedLocation != lastSyncedLocation) {
                            lastSyncedLocation = state.selectedLocation
                            val res = navEngine.requestNavigateToLocation(state.selectedLocation)
                            if (res is TapNavigationResult.AcceptedPath) {
                                nearActiveStation = false
                            }
                        }
                        if (navEngine.step(dt, state.reduceMotion)) {
                            nearActiveStation = true
                            arrivedNow = true
                        }
                    }
                }
            }
        }
        if (arrivedNow) {
            onStationProximityArrived()
        }
    }

    private fun drawCourtyardGroundAndFountain(prog: ShaderProgram, state: SceneStateSnapshot, isRain: Boolean) {
        val ground = groundMesh ?: return
        val stepMesh = stoneStepMesh ?: return
        val ring = ringMesh ?: return

        // Surrounding orchard meadow (eliminates any screen-edge void)
        drawUtility(
            prog, ground, "tex_foliage_bark",
            0f, -0.06f, 0f, 34f, 1f, 32f, 0f,
            0.24f, 0.42f, 0.28f, 1f, roughness = 0.92f, uvScaleX = 12f, uvScaleY = 12f
        )

        // Main calm sandstone courtyard floor (larger flagstones, soft joints -> readable & calm!)
        drawUtility(
            prog, ground, "tex_courtyard_stone",
            0f, 0.0f, 0f, 13.8f, 1f, 11.8f, 0f,
            0.94f, 0.91f, 0.88f, 1f,
            roughness = if (isRain) 0.40f else 0.84f,
            uvScaleX = 4.6f, uvScaleY = 4.0f
        )

        // Lush botanical orchard soil & grass bed in Garden quadrant (clean 2cm lift -> zero z-fighting!)
        drawUtility(
            prog, ground, "tex_foliage_bark",
            3.65f, 0.02f, 2.30f, 5.1f, 1f, 4.9f, 0f,
            0.28f, 0.50f, 0.28f, 1f, roughness = 0.90f, uvScaleX = 3f, uvScaleY = 3f
        )

        // Courtyard low brick perimeter walls
        drawPerimeterLowWall(prog, 0f, -5.75f, 13.8f, 0.36f)
        drawPerimeterLowWall(prog, -6.75f, 0f, 0.36f, 11.6f)
        drawPerimeterLowWall(prog, 6.75f, 0f, 0.36f, 11.6f)

        // Calm stone path flagstones connecting Home doorway (-2.0, 2.5) clearly toward Courtyard Pool (-0.4, 1.4)
        val pathStones = arrayOf(
            floatArrayOf(-1.62f, 2.38f, 0.56f, 0.44f, 18f),
            floatArrayOf(-1.12f, 2.15f, 0.58f, 0.46f, 24f),
            floatArrayOf(-0.62f, 1.88f, 0.56f, 0.44f, 28f),
            floatArrayOf(-0.15f, 1.72f, 0.58f, 0.44f, 10f),
            floatArrayOf(0.42f, 1.76f, 0.56f, 0.44f, -12f)
        )
        for (ps in pathStones) {
            drawUtility(
                prog, stepMesh, "tex_courtyard_stone",
                ps[0], 0.008f, ps[1], ps[2], 0.35f, ps[3], ps[4],
                0.91f, 0.85f, 0.77f, 1f, roughness = 0.88f, uvScaleX = 0.35f, uvScaleY = 0.35f
            )
        }

        // Central sculpted 8-Point Star Turquoise Tiled Persian Fountain (courtyard_fountain.glb)
        drawShadow(prog, state, 0f, 0f, 3.1f, 3.1f)
        fountainModel?.let { drawGlbModel(prog, it, 0f, 0.01f, 0f, 1f, 1f, 1f, 0f) }

        // Flat floor decals rendered with depthMask(false) + polygonOffset to guarantee ZERO z-fighting!
        GLES20.glDepthMask(false)
        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glPolygonOffset(-2f, -2f)

        // Gently animated concentric water ripple flush on the stepped 8-point star pool surface
        val ripplePhase = if (state.reduceMotion) 0.45f else (elapsedSec * 0.65f) % 1f
        val rippleScale = 0.40f + ripplePhase * 1.10f
        val rippleAlpha = (1f - ripplePhase) * 0.40f
        drawUtility(
            prog, ring, "tex_turquoise_tile",
            0f, 0.295f, 0f, rippleScale, 1f, rippleScale, 0f,
            0.86f, 0.98f, 0.99f, rippleAlpha, roughness = 0.24f,
            emissiveR = 0.08f, emissiveG = 0.14f, emissiveB = 0.16f
        )

        // Calm breadcrumb trail along the live A* obstacle-avoiding path (never crosses fountain or walls!)
        val activePathCopy: List<Vec2>
        val activeGoal: Vec2
        synchronized(navLock) {
            activePathCopy = navEngine.currentWaypoints
            activeGoal = if (navEngine.isMoving) navEngine.currentDestination else navEngine.interactionAnchorFor(state.selectedLocation)
        }
        if (state.cameraMode == CameraMode.NEIGHBORHOOD && activePathCopy.isNotEmpty()) {
            var prev = navEngine.avatarPos
            for (wp in activePathCopy) {
                val segLen = prev.distTo(wp)
                val dots = (segLen / 0.72f).toInt().coerceIn(1, 6)
                for (i in 1..dots) {
                    val t = i.toFloat() / (dots + 1)
                    val px = prev.x + (wp.x - prev.x) * t
                    val pz = prev.z + (wp.z - prev.z) * t
                    drawUtility(
                        prog, ring, "tex_courtyard_stone",
                        px, 0.025f, pz, 0.28f, 1f, 0.28f, 0f,
                        0.96f, 0.82f, 0.48f, 0.52f, roughness = 0.6f,
                        emissiveR = 0.16f, emissiveG = 0.12f, emissiveB = 0.04f
                    )
                }
                prev = wp
            }
        }

        // Interactive proximity highlight ring at the verified walkable interaction anchor (never inside a model!)
        val ringPulse = if (state.reduceMotion) 1f else 1f + 0.06f * sin(elapsedSec * 4.0f)
        val ringR = if (nearActiveStation) 0.94f else 0.26f
        val ringG = if (nearActiveStation) 0.74f else 0.68f
        val ringB = if (nearActiveStation) 0.32f else 0.66f
        drawUtility(
            prog, ring, "tex_courtyard_stone",
            activeGoal.x, 0.028f, activeGoal.z, 1.05f * ringPulse, 1f, 1.05f * ringPulse, elapsedSec * 10f,
            ringR, ringG, ringB, 0.62f, roughness = 0.4f,
            emissiveR = ringR * 0.24f, emissiveG = ringG * 0.24f, emissiveB = ringB * 0.18f
        )

        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glDepthMask(true)
    }

    private fun drawPerimeterLowWall(prog: ShaderProgram, x: Float, z: Float, sx: Float, sz: Float) {
        val step = stoneStepMesh ?: return
        drawUtility(
            prog, step, "tex_brick_plaster",
            x, 0.01f, z, sx, 4.2f, sz, 0f,
            0.94f, 0.88f, 0.84f, 1f, roughness = 0.86f, uvScaleX = 4f, uvScaleY = 1f
        )
    }

    private fun drawHomeAndCareTable(prog: ShaderProgram, state: SceneStateSnapshot) {
        val hx = LocationId.HOME.worldX
        val hz = LocationId.HOME.worldZ

        drawShadow(prog, state, hx, hz, 3.8f, 3.1f)
        // Hero Asset 2: Cutaway Persian Home (strictly non-overlapping stucco, turquoise border & brick coping)
        homeModel?.let { drawGlbModel(prog, it, hx, 0.0f, hz, 1f, 1f, 1f, 0f) }

        // Twin pierced brass lanterns suspended cleanly beneath cutaway rafters (soft warm glow, zero glare!)
        val lanternSwing = if (state.reduceMotion) 0f else sin(elapsedSec * 2.2f) * 3.5f
        lanternModel?.let { model ->
            val archBoost = if (state.festivalLit || state.lampOn) 0.14f else 0.05f
            drawGlbModel(
                prog, model, hx - 0.55f, 1.66f, hz - 0.72f, 0.78f, 0.78f, 0.78f, lanternSwing,
                emissiveBoost = archBoost
            )
            drawGlbModel(
                prog, model, hx + 0.62f, 1.66f, hz - 0.72f, 0.78f, 0.78f, 0.78f, -lanternSwing * 0.85f,
                emissiveBoost = archBoost
            )
        }

        // Deeply carved Walnut Care Table, kilim runner, brass mirror & ceramic lamp (care_table_set.glb)
        val tx = hx + 0.08f
        val tz = hz - 0.08f
        drawShadow(prog, state, tx, tz, 1.75f, 1.05f)
        careTableModel?.let { model ->
            model.node("care_table")?.let { drawGlbNode(prog, it, tx, 0.028f, tz, 1f, 1f, 1f, 0f) }
            model.node("table_lamp_shade")?.let {
                val lampBoost = if (state.lampOn || state.festivalLit || state.recentSuccessGlow) 0.24f else 0.05f
                drawGlbNode(prog, it, tx, 0.028f, tz, 1f, 1f, 1f, 0f, emissiveBoost = lampBoost)
            }
        }

        // Hero Asset 4: Plump Glazed Persian Ceramic Care Jar seated flush on the woven kilim runner!
        val ownedJar = "starter_jar" in state.ownedItems
        if (ownedJar || state.cameraMode == CameraMode.CARE_TABLE_CLOSEUP) {
            val jarX = tx + 0.08f
            val jarY = 0.918f
            val jarZ = tz + 0.06f
            val jarRot = state.jarRotationDeg
            val jarScale = if (state.cameraMode == CameraMode.CARE_TABLE_CLOSEUP) 1.08f else 0.98f
            val alphaTint = if (ownedJar) 1.0f else 0.65f

            careJarModel?.let { jar ->
                jar.node("jar_body")?.let {
                    drawGlbNode(prog, it, jarX, jarY, jarZ, jarScale, jarScale, jarScale, jarRot, alphaMul = alphaTint)
                }
                jar.node("jar_balm")?.let {
                    val balmBoost = if (state.jarLidOpen) 0.16f else 0.03f
                    drawGlbNode(prog, it, jarX, jarY, jarZ, jarScale, jarScale, jarScale, jarRot, emissiveBoost = balmBoost)
                }
                jar.node("jar_lid")?.let {
                    val lidLiftY = jarY + (0.44f + lidOpenAnim * 0.28f) * jarScale
                    val lidShiftX = jarX + lidOpenAnim * 0.14f
                    val lidTiltZ = -lidOpenAnim * 18f
                    drawGlbNode(
                        prog, it, lidShiftX, lidLiftY, jarZ,
                        jarScale, jarScale, jarScale,
                        rotYDeg = jarRot + lidOpenAnim * 55f,
                        rotZDeg = lidTiltZ,
                        alphaMul = alphaTint
                    )
                }
            }
        }

        // Owned Glazed Ceramic Pot placed visibly on the Care Table right corner
        if ("glazed_pot" in state.ownedItems) {
            careJarModel?.node("jar_body")?.let {
                drawGlbNode(
                    prog, it, tx + 0.50f, 0.898f, tz + 0.20f, 0.72f, 0.68f, 0.72f, 25f,
                    tintR = 0.85f, tintG = 1.05f, tintB = 1.02f
                )
            }
        }

        // Owned Festival Lantern placed beside mirror
        if ("festival_ribbon" in state.ownedItems) {
            lanternModel?.let {
                drawGlbModel(prog, it, tx - 0.60f, 1.048f, tz + 0.18f, 0.58f, 0.58f, 0.58f, elapsedSec * 18f, emissiveBoost = 0.16f)
            }
        }
    }

    private fun drawBitterOrangeGarden(prog: ShaderProgram, state: SceneStateSnapshot) {
        val gx = LocationId.GARDEN.worldX
        val gz = LocationId.GARDEN.worldZ
        val rustle = if (state.reduceMotion) 0f else sin(elapsedSec * 1.9f) * 2.2f

        // Hero Asset 3: Potted Asymmetric Bitter-Orange Trees (درخت نارنج) in Garden & Courtyard Backdrop!
        orangeTreeModel?.let { tree ->
            drawShadow(prog, state, gx + 1.68f, gz - 0.92f, 2.2f, 1.9f)
            drawGlbModel(prog, tree, gx + 1.55f, 0.01f, gz - 0.95f, 1.12f, 1.12f, 1.12f, 14f, rotZDeg = rustle)

            drawShadow(prog, state, gx + 1.72f, gz + 1.32f, 1.9f, 1.7f)
            drawGlbModel(prog, tree, gx + 1.62f, 0.01f, gz + 1.25f, 0.94f, 0.96f, 0.94f, 128f, rotZDeg = -rustle * 0.8f)

            drawShadow(prog, state, gx - 1.12f, gz + 1.68f, 1.75f, 1.55f)
            drawGlbModel(prog, tree, gx - 1.22f, 0.01f, gz + 1.65f, 0.86f, 0.90f, 0.86f, 235f, rotZDeg = rustle * 0.9f)

            // Signature courtyard potted bitter-orange tree framing between archway and bazaar pergola!
            drawShadow(prog, state, -0.32f, -3.55f, 1.55f, 1.45f)
            drawGlbModel(prog, tree, -0.40f, 0.01f, -3.60f, 0.96f, 1.00f, 0.96f, 48f, rotZDeg = rustle * 0.7f)
        }

        // Woven harvest baskets filled with bitter oranges & herbs (woven_basket.glb)
        val remaining = (3 - state.gardenDeliveredBaskets).coerceAtLeast(1)
        basketModel?.let { basket ->
            for (i in 0 until remaining) {
                val bx = gx - 0.82f + i * 0.76f
                val bz = gz - 0.56f
                drawShadow(prog, state, bx, bz, 0.65f, 0.65f)
                drawGlbModel(prog, basket, bx, 0.02f, bz, 1.0f, 1.0f, 1.0f, i * 32f)
            }
        }

        // Wooden footbridge shortcut planks (visibly highlighted or blocked in rain)
        val step = stoneStepMesh ?: return
        for (p in 0..3) {
            val bz = gz - 0.65f + p * 0.56f
            drawUtility(
                prog, step, "tex_walnut_wood",
                gx + 0.95f, 0.05f, bz, 0.88f, 1.6f, 0.44f, 0f,
                if (state.isRaining) 0.72f else 0.96f,
                if (state.isRaining) 0.56f else 0.86f,
                if (state.isRaining) 0.52f else 0.76f,
                1f, roughness = 0.78f
            )
        }

        // Garden customer neighbor waiting at delivery point during Garden Run
        if (state.cameraMode == CameraMode.GARDEN_RUN) {
            drawShadow(prog, state, gx, 0.35f, 0.85f, 0.85f)
            npcModel?.let {
                drawGlbModel(prog, it, gx, 0.01f, 0.35f, 1.0f, 1.0f, 1.0f, 180f, tintR = 0.55f, tintG = 0.86f, tintB = 0.76f)
            }
            ringMesh?.let { ring ->
                val pulse = 1.0f + if (state.reduceMotion) 0f else 0.08f * sin(elapsedSec * 5f)
                drawUtility(
                    prog, ring, "tex_turquoise_tile",
                    gx, 0.03f, 0.35f, 1.45f * pulse, 1f, 1.45f * pulse, 0f,
                    0.98f, 0.76f, 0.28f, 0.82f, emissiveR = 0.55f, emissiveG = 0.40f, emissiveB = 0.12f
                )
            }
        }
    }

    private fun drawPotteryWorkshop(prog: ShaderProgram, state: SceneStateSnapshot) {
        val wx = LocationId.WORKSHOP.worldX
        val wz = LocationId.WORKSHOP.worldZ

        drawShadow(prog, state, wx, wz - 0.15f, 3.6f, 2.9f)
        // Sculpted terracotta pottery workshop with pointed alley arch, kiln dome & potter's table
        workshopModel?.let { drawGlbModel(prog, it, wx, 0.01f, wz, 1f, 1f, 1f, 0f) }

        // Live 3D order assembly pieces appearing right on the potter's workbench as player places them!
        if (state.workshopFilledSlots > 0) {
            careJarModel?.node("jar_body")?.let { pieceNode ->
                val colors = if (state.workshopIsFloral) {
                    arrayOf(
                        floatArrayOf(0.82f, 0.44f, 0.34f),
                        floatArrayOf(0.28f, 0.62f, 0.38f),
                        floatArrayOf(0.24f, 0.62f, 0.60f),
                        floatArrayOf(0.95f, 0.74f, 0.28f)
                    )
                } else {
                    arrayOf(
                        floatArrayOf(0.22f, 0.66f, 0.64f),
                        floatArrayOf(0.96f, 0.74f, 0.26f),
                        floatArrayOf(0.22f, 0.66f, 0.64f),
                        floatArrayOf(0.78f, 0.42f, 0.32f)
                    )
                }
                for (i in 0 until state.workshopFilledSlots.coerceAtMost(4)) {
                    val col = colors[i]
                    val px = wx + 1.24f + (i % 2) * 0.36f
                    val pz = wz + 0.18f + (i / 2) * 0.44f
                    drawGlbNode(
                        prog, pieceNode, px, 0.62f, pz, 0.66f, 0.66f, 0.66f, elapsedSec * 22f + i * 40f,
                        tintR = col[0], tintG = col[1], tintB = col[2], emissiveBoost = 0.12f
                    )
                }
            }
        }
    }

    private fun drawBazaarLanternsAndNpcs(prog: ShaderProgram, state: SceneStateSnapshot) {
        val mx = LocationId.MARKET.worldX
        val mz = LocationId.MARKET.worldZ

        drawShadow(prog, state, mx, mz, 3.2f, 2.0f)
        // Carved wooden Bazaar Pavilion with draped scalloped awning (bazaar_stall.glb)
        bazaarModel?.let { drawGlbModel(prog, it, mx, 0.01f, mz, 1f, 1f, 1f, 0f) }

        // Upgraded stall bonus lantern + display centerpiece!
        if (state.stallUpgraded || state.festivalLit) {
            careJarModel?.let { jar ->
                val showX = mx + 0.44f
                val showZ = mz + 0.12f
                val rot = if (state.reduceMotion) 20f else elapsedSec * 24f
                jar.node("jar_body")?.let {
                    drawGlbNode(prog, it, showX, 0.96f, showZ, 0.85f, 0.85f, 0.85f, rot, emissiveBoost = if (state.festivalLit) 0.18f else 0.04f)
                }
                jar.node("jar_lid")?.let {
                    drawGlbNode(prog, it, showX, 0.96f + 0.37f, showZ, 0.85f, 0.85f, 0.85f, rot)
                }
            }
        }

        // Sculpted Bazaar neighbor NPC behind/beside counter (and Festival guests gathered in courtyard!)
        npcModel?.let { npc ->
            // Bazaar neighbor (Maryam / Sara)
            drawShadow(prog, state, mx + 0.92f, mz + 0.85f, 0.72f, 0.72f)
            val bob = if (state.reduceMotion) 0f else abs(sin(elapsedSec * 2.4f)) * 0.03f
            drawGlbModel(
                prog, npc, mx + 0.92f, 0.01f + bob, mz + 0.85f, 0.96f, 0.96f, 0.96f, -35f,
                tintR = if (state.stallUpgraded) 0.92f else 0.68f,
                tintG = if (state.stallUpgraded) 0.64f else 0.80f,
                tintB = if (state.stallUpgraded) 0.42f else 0.86f
            )

            // Festival Real Scene Transformation: Neighborhood NPCs gather joyfully around the fountain!
            if (state.festivalLit) {
                val guests = arrayOf(
                    floatArrayOf(-1.75f, 1.15f, 52f, 0.84f, 0.56f, 0.44f),
                    floatArrayOf(1.75f, 1.05f, -58f, 0.48f, 0.78f, 0.74f),
                    floatArrayOf(-1.45f, -1.65f, 132f, 0.92f, 0.78f, 0.46f),
                    floatArrayOf(1.55f, -1.55f, -135f, 0.62f, 0.76f, 0.54f)
                )
                for ((idx, g) in guests.withIndex()) {
                    val hop = if (state.reduceMotion) 0f else abs(sin(elapsedSec * 3.8f + idx * 1.1f)) * 0.09f
                    drawShadow(prog, state, g[0], g[1], 0.70f, 0.70f)
                    drawGlbModel(
                        prog, npc, g[0], 0.01f + hop, g[1], 0.94f, 0.94f, 0.94f, g[2],
                        tintR = g[3], tintG = g[4], tintB = g[5]
                    )
                }
            }
        }

        // Hanging pierced brass Persian Lanterns across Bazaar & Courtyard (low gentle glare)
        val lanternGlow = when {
            state.festivalLit -> 0.24f + if (state.reduceMotion) 0f else 0.06f * sin(elapsedSec * 4.5f)
            state.recentSuccessGlow -> 0.14f
            else -> 0.04f
        }
        val lanternPositions = arrayOf(
            floatArrayOf(mx - 1.16f, 1.98f, mz + 0.58f),
            floatArrayOf(mx, 2.02f, mz + 0.58f),
            floatArrayOf(mx + 1.16f, 1.98f, mz + 0.58f),
            floatArrayOf(0f, 2.38f, -2.25f),
            floatArrayOf(-1.68f, 2.25f, -0.35f),
            floatArrayOf(1.68f, 2.25f, -0.35f)
        )
        lanternModel?.let { lantern ->
            for ((idx, pos) in lanternPositions.withIndex()) {
                val swing = if (state.reduceMotion) 0f else sin(elapsedSec * 2.1f + idx * 0.9f) * 6.0f
                drawGlbModel(
                    prog, lantern, pos[0], pos[1], pos[2],
                    0.92f, 0.92f, 0.92f, idx * 24f,
                    rotZDeg = swing,
                    emissiveBoost = lanternGlow
                )
            }
        }
    }

    /**
     * Hero Asset 1: Unified Sculpted Articulated Artisan Avatar (avatar_artisan.glb).
     * Feet stay solidly planted on stone ground (boots never float on idle breath!),
     * relaxed natural idle arm pose + subtle weight sway, smooth displacement-synced stride & arm swing.
     */
    private fun drawArticulatedAvatar(prog: ShaderProgram, state: SceneStateSnapshot) {
        val avatar = avatarModel ?: return
        val tunic = colorFloats(state.avatarStyle.tunicHex)
        val scarf = colorFloats(state.avatarStyle.scarfHex)
        val hat = colorFloats(state.avatarStyle.hatHex)

        val pos: Vec2
        val facingDeg: Float
        val phase: Float
        val blend: Float
        val moving: Boolean
        synchronized(navLock) {
            pos = navEngine.avatarPos
            facingDeg = navEngine.avatarFacingDeg
            phase = navEngine.walkPhase
            blend = navEngine.walkBlend
            moving = navEngine.isMoving
        }

        val idleWeight = (1f - blend).coerceIn(0f, 1f)
        val idleChestBreath = if (state.reduceMotion || moving) 0f else sin(elapsedSec * 2.1f) * 0.012f * idleWeight
        val idleSwayDeg = if (state.reduceMotion) 0f else sin(elapsedSec * 1.4f) * 2.2f * idleWeight
        val walkBounce = if (state.reduceMotion) 0f else abs(sin(phase)) * 0.044f * blend
        val celebBounce = if (celebrateTimer > 0f && !state.reduceMotion) abs(sin(celebrateTimer * 9f)) * 0.28f else 0f

        val x = pos.x
        val z = pos.z
        val onStudioFloor = x in -5.12f..-1.68f && z in 0.48f..3.32f
        val groundY = if (onStudioFloor) 0.030f else 0.004f
        val baseY = groundY + walkBounce + celebBounce

        drawShadow(prog, state, x, z, 0.78f, 0.72f)

        // Leg swing strictly scaled by velocity blend & driven by displacement-synced phase -> ZERO foot sliding!
        val legSwingDeg = if (state.reduceMotion) 0f else sin(phase) * 28f * blend
        val carrying = state.cameraMode == CameraMode.GARDEN_RUN && state.gardenCarryingBasket
        val idleArmRelax = -7f + if (state.reduceMotion) 0f else sin(elapsedSec * 1.4f + 0.5f) * 2.8f * idleWeight
        val leftArmPitchDeg = when {
            celebrateTimer > 0f && !state.reduceMotion -> -135f + sin(celebrateTimer * 14f) * 18f
            carrying -> -62f
            else -> idleArmRelax * idleWeight - legSwingDeg * 0.85f
        }
        val rightArmPitchDeg = when {
            celebrateTimer > 0f && !state.reduceMotion -> -135f - sin(celebrateTimer * 14f) * 18f
            carrying -> -62f
            else -> (-7f - if (state.reduceMotion) 0f else sin(elapsedSec * 1.4f + 0.5f) * 2.8f * idleWeight) * idleWeight + legSwingDeg * 0.85f
        }
        val headYawDeg = if (state.reduceMotion) 0f else sin(elapsedSec * 1.2f) * 6.5f * idleWeight
        val torsoTwistDeg = if (state.reduceMotion) 0f else -sin(phase) * 3.5f * blend + idleSwayDeg

        val matTint: (String) -> FloatArray = { matName ->
            when (matName) {
                "cloth_tunic" -> tunic
                "cloth_sash" -> scarf
                "cloth_headwrap" -> hat
                else -> WHITE_TINT
            }
        }

        avatar.node("torso_robe")?.let {
            drawArticulatedNode(prog, it, x, baseY + idleChestBreath, z, facingDeg, 0f, torsoTwistDeg, matTint)
        }
        avatar.node("head_face")?.let {
            drawArticulatedNode(prog, it, x, baseY + idleChestBreath, z, facingDeg, 0f, headYawDeg, matTint)
        }
        avatar.node("arm_left")?.let {
            drawArticulatedNode(prog, it, x, baseY + idleChestBreath, z, facingDeg, leftArmPitchDeg, 0f, matTint, localRollZDeg = -6f)
        }
        avatar.node("arm_right")?.let {
            drawArticulatedNode(prog, it, x, baseY + idleChestBreath, z, facingDeg, rightArmPitchDeg, 0f, matTint, localRollZDeg = 6f)
        }
        avatar.node("leg_left")?.let {
            drawArticulatedNode(prog, it, x, baseY, z, facingDeg, legSwingDeg, 0f, matTint)
        }
        avatar.node("leg_right")?.let {
            drawArticulatedNode(prog, it, x, baseY, z, facingDeg, -legSwingDeg, 0f, matTint)
        }

        if (carrying) {
            basketModel?.let { basket ->
                val rad = Math.toRadians(facingDeg.toDouble()).toFloat()
                val bx = x + sin(rad) * 0.42f
                val bz = z + cos(rad) * 0.42f
                drawGlbModel(prog, basket, bx, baseY + 0.74f, bz, 0.88f, 0.88f, 0.88f, facingDeg)
            }
        }
    }

    private fun drawAmbientParticles(prog: ShaderProgram, state: SceneStateSnapshot, isRain: Boolean) {
        val spark = sparkMesh ?: return
        GLES20.glDepthMask(false)

        val jetCount = if (state.lightGraphics) 4 else 8
        for (i in 0 until jetCount) {
            val phase = if (state.reduceMotion) (i / jetCount.toFloat()) else ((elapsedSec * 1.4f + i / jetCount.toFloat()) % 1f)
            val ang = i * (2f * PI.toFloat() / jetCount) + elapsedSec * 0.4f
            val r = phase * 0.42f
            val y = 0.56f + sin(phase * PI.toFloat()) * 0.48f
            drawUtility(
                prog, spark, "tex_turquoise_tile",
                cos(ang) * r, y, sin(ang) * r, 0.07f, 0.09f, 0.07f, 0f,
                0.86f, 0.97f, 0.99f, (1f - phase * 0.6f) * 0.80f,
                roughness = 0.2f, emissiveR = 0.14f, emissiveG = 0.20f, emissiveB = 0.22f
            )
        }

        if (isRain) {
            val dropCount = if (state.lightGraphics) 16 else 40
            for (i in 0 until dropCount) {
                val rx = rainDrops[i * 3]
                val baseY = rainDrops[i * 3 + 1]
                val rz = rainDrops[i * 3 + 2]
                val ry = ((baseY - elapsedSec * 7.8f) % 8f + 8f) % 8f
                drawUtility(
                    prog, spark, "tex_turquoise_tile",
                    rx, ry, rz, 0.028f, 0.28f, 0.028f, 0f,
                    0.78f, 0.90f, 0.98f, 0.55f,
                    emissiveR = 0.18f, emissiveG = 0.22f, emissiveB = 0.28f
                )
            }
        }

        if (state.cameraMode == CameraMode.CARE_TABLE_CLOSEUP && state.careProgress > 0.05f) {
            val pos = synchronized(navLock) { navEngine.avatarPos }
            val count = if (state.lightGraphics) 5 else 9
            for (i in 0 until count) {
                val angle = elapsedSec * 2.5f + i * (2f * PI.toFloat() / count)
                val sx = pos.x + cos(angle) * 0.44f
                val sy = 0.92f + sin(elapsedSec * 3.4f + i) * 0.32f + state.careProgress * 0.42f
                val sz = pos.z + sin(angle) * 0.44f
                drawUtility(
                    prog, spark, "tex_glazed_ceramic",
                    sx, sy, sz, 0.09f, 0.11f, 0.09f, elapsedSec * 60f,
                    1.0f, 0.86f, 0.42f, 0.85f,
                    emissiveR = 0.55f, emissiveG = 0.42f, emissiveB = 0.14f
                )
            }
        }

        if (state.festivalLit && !state.lightGraphics) {
            for (i in 0 until 12) {
                val angle = elapsedSec * 0.65f + i * 0.52f
                val fx = cos(angle) * (2.0f + (i % 3) * 1.45f)
                val fy = 1.45f + ((elapsedSec * 0.55f + i * 0.42f) % 3.0f)
                val fz = sin(angle) * (1.85f + (i % 2) * 1.65f)
                drawUtility(
                    prog, spark, "tex_glazed_ceramic",
                    fx, fy, fz, 0.10f, 0.12f, 0.10f, elapsedSec * 45f,
                    1.0f, 0.82f, 0.36f, 0.82f,
                    emissiveR = 0.55f, emissiveG = 0.38f, emissiveB = 0.12f
                )
            }
        }
        GLES20.glDepthMask(true)
    }

    private fun drawShadow(prog: ShaderProgram, state: SceneStateSnapshot, x: Float, z: Float, sx: Float, sz: Float) {
        if (state.lightGraphics) return
        val disc = shadowDiscMesh ?: return
        GLES20.glDepthMask(false)
        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glPolygonOffset(-1.5f, -1.5f)
        drawUtility(
            prog, disc, "tex_courtyard_stone",
            x + 0.14f, 0.022f, z + 0.10f, sx, 1f, sz, 0f,
            0.12f, 0.15f, 0.20f, 0.32f, roughness = 1.0f
        )
        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glDepthMask(true)
    }

    private fun drawGlbModel(
        prog: ShaderProgram,
        model: GpuModel,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        rotYDeg: Float,
        rotZDeg: Float = 0f,
        tintR: Float = 1f, tintG: Float = 1f, tintB: Float = 1f,
        emissiveBoost: Float = 0f
    ) {
        for (node in model.nodes) {
            drawGlbNode(
                prog, node,
                tx + node.translation[0] * sx,
                ty + node.translation[1] * sy,
                tz + node.translation[2] * sz,
                sx, sy, sz, rotYDeg, rotZDeg, tintR, tintG, tintB, 1f, emissiveBoost
            )
        }
    }

    private fun drawGlbNode(
        prog: ShaderProgram,
        node: GpuNode,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        rotYDeg: Float,
        rotZDeg: Float = 0f,
        tintR: Float = 1f, tintG: Float = 1f, tintB: Float = 1f,
        alphaMul: Float = 1f,
        emissiveBoost: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        if (rotYDeg != 0f) Matrix.rotateM(modelMatrix, 0, rotYDeg, 0f, 1f, 0f)
        if (rotZDeg != 0f) Matrix.rotateM(modelMatrix, 0, rotZDeg, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(prog.uMVPMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(prog.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniform2f(prog.uUvScale, 1f, 1f)

        for (prim in node.primitives) {
            val mat = prim.material
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureManager.get(mat.textureKey))
            GLES20.glUniform4f(prog.uBaseColor, mat.baseColor[0], mat.baseColor[1], mat.baseColor[2], mat.baseColor[3] * alphaMul)
            GLES20.glUniform3f(prog.uTintColor, tintR, tintG, tintB)
            GLES20.glUniform3f(
                prog.uEmissive,
                mat.emissive[0] + emissiveBoost,
                mat.emissive[1] + emissiveBoost * 0.72f,
                mat.emissive[2] + emissiveBoost * 0.25f
            )
            GLES20.glUniform1f(prog.uRoughness, if (snapshot.lightGraphics) 0.85f else mat.roughness)
            GLES20.glUniform1f(prog.uMetallic, if (snapshot.lightGraphics) 0f else mat.metallic)
            prim.draw(prog)
        }
    }

    private fun drawArticulatedNode(
        prog: ShaderProgram,
        node: GpuNode,
        rootX: Float, rootY: Float, rootZ: Float,
        rootYawDeg: Float,
        localPitchXDeg: Float,
        localYawYDeg: Float,
        tintForMaterial: (String) -> FloatArray,
        localRollZDeg: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, rootX, rootY, rootZ)
        Matrix.rotateM(modelMatrix, 0, rootYawDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, node.translation[0], node.translation[1], node.translation[2])
        if (localYawYDeg != 0f) Matrix.rotateM(modelMatrix, 0, localYawYDeg, 0f, 1f, 0f)
        if (localRollZDeg != 0f) Matrix.rotateM(modelMatrix, 0, localRollZDeg, 0f, 0f, 1f)
        if (localPitchXDeg != 0f) Matrix.rotateM(modelMatrix, 0, localPitchXDeg, 1f, 0f, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(prog.uMVPMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(prog.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniform2f(prog.uUvScale, 1f, 1f)

        for (prim in node.primitives) {
            val mat = prim.material
            val tint = tintForMaterial(mat.name)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureManager.get(mat.textureKey))
            GLES20.glUniform4f(prog.uBaseColor, mat.baseColor[0], mat.baseColor[1], mat.baseColor[2], mat.baseColor[3])
            GLES20.glUniform3f(prog.uTintColor, tint[0], tint[1], tint[2])
            GLES20.glUniform3f(prog.uEmissive, mat.emissive[0], mat.emissive[1], mat.emissive[2])
            GLES20.glUniform1f(prog.uRoughness, if (snapshot.lightGraphics) 0.85f else mat.roughness)
            GLES20.glUniform1f(prog.uMetallic, if (snapshot.lightGraphics) 0f else mat.metallic)
            prim.draw(prog)
        }
    }

    private fun drawUtility(
        prog: ShaderProgram,
        mesh: TexturedQuadMesh,
        texKey: String,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        rotYDeg: Float,
        r: Float, g: Float, b: Float, a: Float,
        roughness: Float = 0.8f,
        emissiveR: Float = 0f, emissiveG: Float = 0f, emissiveB: Float = 0f,
        uvScaleX: Float = 1f, uvScaleY: Float = 1f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        if (rotYDeg != 0f) Matrix.rotateM(modelMatrix, 0, rotYDeg, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(prog.uMVPMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(prog.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniform2f(prog.uUvScale, uvScaleX, uvScaleY)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureManager.get(texKey))
        GLES20.glUniform4f(prog.uBaseColor, r, g, b, a)
        GLES20.glUniform3f(prog.uTintColor, 1f, 1f, 1f)
        GLES20.glUniform3f(prog.uEmissive, emissiveR, emissiveG, emissiveB)
        GLES20.glUniform1f(prog.uRoughness, roughness)
        GLES20.glUniform1f(prog.uMetallic, 0f)
        mesh.draw(prog)
    }

    private fun colorFloats(argb: Int): FloatArray = floatArrayOf(
        ((argb shr 16) and 0xFF) / 255f,
        ((argb shr 8) and 0xFF) / 255f,
        (argb and 0xFF) / 255f
    )

    companion object {
        private val WHITE_TINT = floatArrayOf(1f, 1f, 1f)
    }
}
