package com.example.gl

import com.example.model.LocationId
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float) {
    fun distTo(other: Vec3): Float {
        val dx = other.x - x
        val dy = other.y - y
        val dz = other.z - z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}

data class WallBox3D(
    val id: String,
    val minX: Float, val maxX: Float,
    val minY: Float, val maxY: Float,
    val minZ: Float, val maxZ: Float
) {
    fun contains(p: Vec3, margin: Float = 0f): Boolean =
        p.x in (minX - margin)..(maxX + margin) &&
            p.y in (minY - margin)..(maxY + margin) &&
            p.z in (minZ - margin)..(maxZ + margin)

    /**
     * Exact slab ray-vs-AABB intersection for segment P(t) = origin + dir * t, t in [0, 1].
     * Returns smallest hit t in [0, 1], or null if no intersection.
     */
    fun intersectSegment(origin: Vec3, end: Vec3, margin: Float): Float? {
        val dx = end.x - origin.x
        val dy = end.y - origin.y
        val dz = end.z - origin.z

        var tMin = 0f
        var tMax = 1f

        val axes = arrayOf(
            floatArrayOf(origin.x, dx, minX - margin, maxX + margin),
            floatArrayOf(origin.y, dy, minY - margin, maxY + margin),
            floatArrayOf(origin.z, dz, minZ - margin, maxZ + margin)
        )
        for (a in axes) {
            val o = a[0]; val d = a[1]; val lo = a[2]; val hi = a[3]
            if (kotlin.math.abs(d) < 1e-6f) {
                if (o < lo || o > hi) return null
            } else {
                var t1 = (lo - o) / d
                var t2 = (hi - o) / d
                if (t1 > t2) {
                    val tmp = t1; t1 = t2; t2 = tmp
                }
                tMin = max(tMin, t1)
                tMax = min(tMax, t2)
                if (tMin > tMax) return null
            }
        }
        return if (tMin in 0f..1f) tMin else null
    }
}

/**
 * Pure-Kotlin smooth-lag 3D camera rig with:
 * - Exponential time-based follow lag (never jumps or snaps on normal motion)
 * - 3D wall/tile/rafter spring-arm collision that smoothly shortens distance when obstructed
 * - Simultaneous framing of full avatar, destination, and path between them
 */
class CourtyardCameraRig {

    companion object {
        const val CAMERA_MARGIN = 0.48f
        const val MIN_ARM_DIST = 3.20f
        const val DEFAULT_ZOOM_RADIUS = 6.35f
        const val MIN_ZOOM_RADIUS = 4.60f
        const val MAX_ZOOM_RADIUS = 9.20f

        // Landscape start-menu 3/4-front hero framing:
        // Left = open cutaway home & care table; Center-Left = full avatar & face;
        // Center-Right = all 5 path flagstones + doorway + tiled pool;
        // Bottom-Right corner stays clear sandstone courtyard for the compact start sheet.
        val TITLE_LOOK_AT = Vec3(-0.55f, 0.50f, 2.28f)
        const val TITLE_RADIUS = 8.50f
        const val TITLE_AZIMUTH_DEG = 15.0f
        const val TITLE_ELEVATION_Y = 3.90f
        val TITLE_INITIAL_EYE = Vec3(
            x = TITLE_LOOK_AT.x + sin(Math.toRadians(TITLE_AZIMUTH_DEG.toDouble())).toFloat() * TITLE_RADIUS,
            y = TITLE_ELEVATION_Y,
            z = TITLE_LOOK_AT.z + cos(Math.toRadians(TITLE_AZIMUTH_DEG.toDouble())).toFloat() * TITLE_RADIUS
        )
    }

    // 3D architectural colliders preventing camera from clipping into walls, turquoise tiles, or cutaway rafters
    val wallVolumes: List<WallBox3D> = listOf(
        // Home cutaway back wall + turquoise spandrel + terracotta brick coping
        WallBox3D("home_back_wall_tile", -5.18f, -1.62f, 0.0f, 2.38f, 0.44f, 0.90f),
        // Home cutaway left wall + turquoise cornice + coping
        WallBox3D("home_left_wall_tile", -5.20f, -4.76f, 0.0f, 2.38f, 0.44f, 3.38f),
        // Home cutaway back ceiling rafters zone
        WallBox3D("home_cutaway_rafters", -5.00f, -1.78f, 1.72f, 2.28f, 0.72f, 1.48f),
        // Pottery workshop building + turquoise cornice + kiln dome
        WallBox3D("workshop_building_3d", -4.65f, -1.75f, 0.0f, 2.95f, -4.25f, -1.92f),
        // Bazaar pergola wooden canopy & counter
        WallBox3D("bazaar_pergola_3d", 1.72f, 4.68f, 0.0f, 2.60f, -3.32f, -1.85f)
    )

    // Initial landscape composition matches TITLE_MENU exact eye & lookAt so frame 0 opens cleanly
    var eye: Vec3 = TITLE_INITIAL_EYE
        private set
    var lookAt: Vec3 = TITLE_LOOK_AT
        private set
    var currentArmDist: Float = TITLE_LOOK_AT.distTo(TITLE_INITIAL_EYE)
        private set
    var lastSafeArmDist: Float = TITLE_LOOK_AT.distTo(TITLE_INITIAL_EYE)
        private set
    var isWallPullInActive: Boolean = false
        private set
    private var smoothedOrbitDeg: Float = 0f

    fun isInsideAnyWallOrCeiling(point: Vec3 = eye): Boolean {
        for (box in wallVolumes) {
            if (box.contains(point, margin = CAMERA_MARGIN * 0.65f)) return true
        }
        return false
    }

    fun update(
        dtSec: Float,
        cameraMode: CameraMode,
        avatarPos: Vec2,
        waypoints: List<Vec2>,
        destinationPos: Vec2,
        gardenProgress: Float,
        orbitOffsetDeg: Float,
        panOffsetX: Float,
        panOffsetZ: Float,
        zoomRadius: Float,
        reduceMotion: Boolean
    ) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)

        val desiredLook: Vec3
        val desiredEyeRaw: Vec3
        val desiredArm: Float

        when (cameraMode) {
            CameraMode.TITLE_MENU -> {
                desiredLook = TITLE_LOOK_AT
                desiredEyeRaw = TITLE_INITIAL_EYE
                desiredArm = desiredLook.distTo(desiredEyeRaw)
            }
            CameraMode.CARE_TABLE_CLOSEUP -> {
                desiredLook = Vec3(LocationId.HOME.worldX - 0.04f, 1.00f, LocationId.HOME.worldZ - 0.04f)
                desiredEyeRaw = Vec3(LocationId.HOME.worldX + 0.16f, 1.90f, LocationId.HOME.worldZ + 2.18f)
                desiredArm = desiredLook.distTo(desiredEyeRaw)
            }
            CameraMode.WORKSHOP_TABLE_CLOSEUP -> {
                desiredLook = Vec3(LocationId.WORKSHOP.worldX + 1.10f, 0.84f, LocationId.WORKSHOP.worldZ + 0.45f)
                desiredEyeRaw = Vec3(LocationId.WORKSHOP.worldX + 2.55f, 2.38f, LocationId.WORKSHOP.worldZ + 2.75f)
                desiredArm = desiredLook.distTo(desiredEyeRaw)
            }
            CameraMode.GARDEN_RUN -> {
                val pZ = 4.0f - gardenProgress * 3.5f
                desiredLook = Vec3(LocationId.GARDEN.worldX, 0.72f, pZ - 0.8f)
                desiredEyeRaw = Vec3(LocationId.GARDEN.worldX + 1.1f, 4.35f, pZ + 4.15f)
                desiredArm = desiredLook.distTo(desiredEyeRaw)
            }
            CameraMode.NEIGHBORHOOD -> {
                val pathMid = if (waypoints.size >= 2) waypoints[waypoints.size / 2] else destinationPos
                val span = hypot(destinationPos.x - avatarPos.x, destinationPos.z - avatarPos.z)

                // Keep avatar + path ahead + destination framed cleanly in wide landscape viewport:
                // At spawn (-1.95, 2.52), small forward bias (+0.05, -0.98) centers avatar while showing Home/Table left & Pool right!
                val destWeight = if (span > 0.35f) 0.32f else 0.0f
                val midWeight = if (span > 1.5f) 0.10f else 0.0f
                val avatarWeight = 1f - destWeight - midWeight

                val forwardBiasX = if (span > 0.35f) 0.08f else 0.05f
                val forwardBiasZ = if (span > 0.35f) -0.45f else -0.98f

                val lx = (avatarPos.x * avatarWeight + destinationPos.x * destWeight + pathMid.x * midWeight + forwardBiasX + panOffsetX)
                    .coerceIn(-3.6f, 3.8f)
                val lz = (avatarPos.z * avatarWeight + destinationPos.z * destWeight + pathMid.z * midWeight + forwardBiasZ + panOffsetZ)
                    .coerceIn(-2.8f, 3.2f)
                desiredLook = Vec3(lx, 0.80f, lz)

                val spanBoost = ((span - 3.6f) * 0.32f).coerceIn(0f, 1.8f)
                val targetRadius = (zoomRadius + spanBoost).coerceIn(MIN_ZOOM_RADIUS, MAX_ZOOM_RADIUS)
                smoothedOrbitDeg = if (reduceMotion) {
                    orbitOffsetDeg
                } else {
                    smoothedOrbitDeg + (orbitOffsetDeg - smoothedOrbitDeg) * (1f - exp(-6.5f * dt))
                }
                // +8 deg 3/4-front azimuth frames studio/table left, avatar face & path center, tiled pool right
                val azimuthRad = Math.toRadians((8f + smoothedOrbitDeg).toDouble()).toFloat()
                val elevationY = (targetRadius * 0.52f).coerceIn(2.85f, 5.40f)

                desiredEyeRaw = Vec3(
                    x = (lx + sin(azimuthRad) * targetRadius).coerceIn(-5.6f, 6.0f),
                    y = elevationY,
                    z = (lz + cos(azimuthRad) * targetRadius).coerceIn(1.35f, 10.2f)
                )
                desiredArm = desiredLook.distTo(desiredEyeRaw)
            }
        }

        // 3D Wall/Tile/Rafter Spring-Arm Collision Check:
        // Cast segment from look-pivot (raised slightly above floor) to desiredEyeRaw
        val pivot = Vec3(desiredLook.x, max(desiredLook.y, 1.10f), desiredLook.z)
        var earliestHitT = 1.0f
        for (vol in wallVolumes) {
            val hitT = vol.intersectSegment(pivot, desiredEyeRaw, CAMERA_MARGIN)
            if (hitT != null && hitT < earliestHitT) {
                earliestHitT = hitT
            }
        }

        isWallPullInActive = earliestHitT < 0.999f
        val safeArmDist = if (isWallPullInActive) {
            (desiredArm * earliestHitT - 0.14f).coerceAtLeast(MIN_ARM_DIST)
        } else {
            desiredArm
        }
        lastSafeArmDist = safeArmDist

        // Smooth arm pull-in (fast enough to avoid clipping, smooth enough to never snap!) and gentler pull-out
        val armRate = if (safeArmDist < currentArmDist) 10.5f else 3.8f
        currentArmDist = if (reduceMotion) {
            safeArmDist
        } else {
            currentArmDist + (safeArmDist - currentArmDist) * (1f - exp(-armRate * dt))
        }

        // Reconstruct collision-safe target eye along the arm ray
        val armScale = if (desiredArm > 1e-4f) (currentArmDist / desiredArm).coerceIn(0.35f, 1.0f) else 1f
        var safeTargetEye = Vec3(
            x = pivot.x + (desiredEyeRaw.x - pivot.x) * armScale,
            y = max(2.00f, pivot.y + (desiredEyeRaw.y - pivot.y) * armScale),
            z = pivot.z + (desiredEyeRaw.z - pivot.z) * armScale
        )

        // Final safeguard: ensure eye itself is strictly outside every wall/tile/rafter box
        for (vol in wallVolumes) {
            if (vol.contains(safeTargetEye, margin = CAMERA_MARGIN * 0.75f)) {
                // Elevate smoothly into open cutaway sky above roof coping or step southward into open courtyard
                safeTargetEye = Vec3(
                    x = safeTargetEye.x,
                    y = max(safeTargetEye.y, vol.maxY + CAMERA_MARGIN),
                    z = max(safeTargetEye.z, vol.maxZ + CAMERA_MARGIN)
                )
            }
        }

        if (reduceMotion) {
            lookAt = desiredLook
            eye = safeTargetEye
        } else {
            // Frame-rate independent exponential lag follow (smooth, never jumps)
            val lookAlpha = 1f - exp(-5.0f * dt)
            val eyeAlpha = 1f - exp(-4.4f * dt)
            lookAt = Vec3(
                x = lookAt.x + (desiredLook.x - lookAt.x) * lookAlpha,
                y = lookAt.y + (desiredLook.y - lookAt.y) * lookAlpha,
                z = lookAt.z + (desiredLook.z - lookAt.z) * lookAlpha
            )
            var nextEye = Vec3(
                x = eye.x + (safeTargetEye.x - eye.x) * eyeAlpha,
                y = eye.y + (safeTargetEye.y - eye.y) * eyeAlpha,
                z = eye.z + (safeTargetEye.z - eye.z) * eyeAlpha
            )
            // Guarantee interpolated eye never passes through a wall/tile slab
            for (vol in wallVolumes) {
                if (vol.contains(nextEye, margin = CAMERA_MARGIN * 0.65f)) {
                    nextEye = Vec3(
                        x = nextEye.x,
                        y = max(nextEye.y, vol.maxY + CAMERA_MARGIN),
                        z = max(nextEye.z, vol.maxZ + CAMERA_MARGIN)
                    )
                }
            }
            eye = nextEye
        }
    }
}
