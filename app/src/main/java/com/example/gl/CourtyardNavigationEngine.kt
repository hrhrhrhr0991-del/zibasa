package com.example.gl

import com.example.model.LocationId
import java.util.PriorityQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2(val x: Float, val z: Float) {
    fun distTo(other: Vec2): Float = hypot(other.x - x, other.z - z)
}

sealed class CourtyardObstacle(val id: String, val blocksMovement: Boolean = true) {
    abstract fun containsPoint(x: Float, z: Float, margin: Float = 0f): Boolean
    abstract fun pushOutCircle(x: Float, z: Float, radius: Float): Vec2
}

data class CircleObstacle(
    val obstacleId: String,
    val cx: Float,
    val cz: Float,
    val radius: Float
) : CourtyardObstacle(obstacleId) {
    override fun containsPoint(x: Float, z: Float, margin: Float): Boolean {
        val r = radius + margin
        val dx = x - cx
        val dz = z - cz
        return dx * dx + dz * dz < r * r
    }

    override fun pushOutCircle(x: Float, z: Float, radius: Float): Vec2 {
        val minDist = this.radius + radius
        val dx = x - cx
        val dz = z - cz
        val distSq = dx * dx + dz * dz
        if (distSq >= minDist * minDist) return Vec2(x, z)
        val dist = sqrt(distSq)
        return if (dist < 1e-4f) {
            Vec2(cx + minDist, cz)
        } else {
            val scale = minDist / dist
            Vec2(cx + dx * scale, cz + dz * scale)
        }
    }
}

data class BoxObstacle(
    val obstacleId: String,
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float
) : CourtyardObstacle(obstacleId) {
    override fun containsPoint(x: Float, z: Float, margin: Float): Boolean {
        val closestX = x.coerceIn(minX, maxX)
        val closestZ = z.coerceIn(minZ, maxZ)
        val dx = x - closestX
        val dz = z - closestZ
        return dx * dx + dz * dz < margin * margin
    }

    override fun pushOutCircle(x: Float, z: Float, radius: Float): Vec2 {
        val closestX = x.coerceIn(minX, maxX)
        val closestZ = z.coerceIn(minZ, maxZ)
        val dx = x - closestX
        val dz = z - closestZ
        val distSq = dx * dx + dz * dz
        if (distSq >= radius * radius) return Vec2(x, z)
        if (distSq > 1e-6f) {
            val dist = sqrt(distSq)
            val push = (radius - dist) / dist
            return Vec2(x + dx * push, z + dz * push)
        }
        // Center is inside the box: push out along shortest axis
        val penLeft = abs(x - minX)
        val penRight = abs(maxX - x)
        val penTop = abs(z - minZ)
        val penBottom = abs(maxZ - z)
        val best = min(min(penLeft, penRight), min(penTop, penBottom))
        return when (best) {
            penLeft -> Vec2(minX - radius, z)
            penRight -> Vec2(maxX + radius, z)
            penTop -> Vec2(x, minZ - radius)
            else -> Vec2(x, maxZ + radius)
        }
    }
}

data class InteractableProp(
    val id: String,
    val locationId: LocationId,
    val boundsMinX: Float,
    val boundsMaxX: Float,
    val boundsMinZ: Float,
    val boundsMaxZ: Float,
    val interactionAnchor: Vec2,
    val facingTarget: Vec2
) {
    fun containsTap(x: Float, z: Float, pad: Float = 0.25f): Boolean =
        x in (boundsMinX - pad)..(boundsMaxX + pad) && z in (boundsMinZ - pad)..(boundsMaxZ + pad)
}

sealed class TapNavigationResult {
    data class AcceptedPath(
        val destination: Vec2,
        val waypoints: List<Vec2>,
        val matchedLocation: LocationId?,
        val snappedToAnchor: Boolean
    ) : TapNavigationResult()

    data class Blocked(val obstacleId: String, val attemptedPoint: Vec2) : TapNavigationResult()
}

/**
 * Pure-Kotlin 2D obstacle collision, A* grid pathfinding, string-pulling, and time-based avatar kinematics
 * for «شهر کندو». Zero OpenGL dependencies so every path, corner, fountain, doorway, rapid-tap, and
 * pause/resume edge case is deterministically verifiable.
 */
class CourtyardNavigationEngine {

    companion object {
        const val AVATAR_RADIUS = 0.34f
        const val WORLD_MIN_X = -6.00f
        const val WORLD_MAX_X = 6.00f
        const val WORLD_MIN_Z = -5.00f
        const val WORLD_MAX_Z = 4.95f

        // Exact solid footprint of the wooden Care Table & companion stool in the starting room
        const val CARE_TABLE_MIN_X = -4.18f
        const val CARE_TABLE_MAX_X = -2.46f
        const val CARE_TABLE_MIN_Z = 0.86f
        const val CARE_TABLE_MAX_Z = 2.38f

        const val CARE_STOOL_MIN_X = -4.64f
        const val CARE_STOOL_MAX_X = -4.16f
        const val CARE_STOOL_MIN_Z = 1.82f
        const val CARE_STOOL_MAX_Z = 2.26f

        private const val CELL_SIZE = 0.20f
        private const val MAX_SPEED = 3.15f        // meters / second
        private const val ACCEL = 9.5f             // meters / second^2
        private const val DECEL = 12.5f            // meters / second^2
        private const val TURN_RATE_DEG = 420f     // deg / second (smooth gradual turning)
        private const val STRIDE_LENGTH = 0.56f    // meters per half-stride -> synced to leg swing!
        private const val MAX_SUBSTEP_DT = 0.016f
    }

    // Real physical colliders matching every rendered 3D model's exact world footprint
    val obstacles: List<CourtyardObstacle> = listOf(
        // Central 8-point star Persian fountain pool (fountain_basin outer coping radius ~1.46 * 1.13 = 1.65)
        CircleObstacle("fountain_pool", 0f, 0f, 1.66f),

        // Home cutaway studio walls, porch column, foreground planter, wooden care table & companion stool
        // Home origin = (-3.4, 1.9); table + kilim front overhang reach z=2.35, sealed cleanly against back arch (z=0.86)
        BoxObstacle("home_back_wall", -5.12f, -1.68f, 0.46f, 0.86f),
        BoxObstacle("home_left_wall", -5.14f, -4.82f, 0.46f, 3.34f),
        // Tall column relocated to back-right arch pier (-1.84, 0.74) so foreground & doorway stay open!
        CircleObstacle("home_porch_column", -1.84f, 0.74f, 0.15f),
        CircleObstacle("home_geranium_pot", -4.78f, 3.48f, 0.32f),
        BoxObstacle("home_care_table", CARE_TABLE_MIN_X, CARE_TABLE_MAX_X, CARE_TABLE_MIN_Z, CARE_TABLE_MAX_Z),
        BoxObstacle("home_care_stool", CARE_STOOL_MIN_X, CARE_STOOL_MAX_X, CARE_STOOL_MIN_Z, CARE_STOOL_MAX_Z),

        // Pottery Workshop kiln building & potter's workbench (origin = (-3.2, -2.8))
        BoxObstacle("workshop_kiln", -4.58f, -1.82f, -4.22f, -2.04f),
        BoxObstacle("workshop_bench", -2.28f, -1.28f, -3.04f, -1.52f),

        // Bazaar wooden stall counter, posts & stacked wicker baskets (origin = (3.2, -2.6))
        BoxObstacle("bazaar_counter", 1.78f, 4.62f, -3.28f, -1.92f),
        CircleObstacle("bazaar_baskets", 1.65f, -2.26f, 0.28f),

        // Potted bitter-orange trees in garden & courtyard north backdrop
        CircleObstacle("tree_garden_ne", 4.95f, 1.25f, 0.50f),
        CircleObstacle("tree_garden_se", 5.02f, 3.45f, 0.48f),
        CircleObstacle("tree_garden_sw", 2.18f, 3.85f, 0.46f),
        CircleObstacle("tree_courtyard_n", -0.40f, -3.60f, 0.48f)
    )

    // Interactable props with verified walkable interaction anchors beside (never inside) the models
    val interactableProps: List<InteractableProp> = listOf(
        InteractableProp(
            id = "prop_care_table",
            locationId = LocationId.HOME,
            boundsMinX = CARE_STOOL_MIN_X, boundsMaxX = CARE_TABLE_MAX_X,
            boundsMinZ = 1.30f, boundsMaxZ = CARE_TABLE_MAX_Z,
            interactionAnchor = Vec2(-1.95f, 2.52f),
            facingTarget = Vec2(-3.32f, 1.82f)
        ),
        InteractableProp(
            id = "prop_workshop",
            locationId = LocationId.WORKSHOP,
            boundsMinX = -4.60f, boundsMaxX = -1.25f,
            boundsMinZ = -4.25f, boundsMaxZ = -1.50f,
            interactionAnchor = Vec2(-2.05f, -1.02f),
            facingTarget = Vec2(-3.20f, -2.40f)
        ),
        InteractableProp(
            id = "prop_market",
            locationId = LocationId.MARKET,
            boundsMinX = 1.45f, boundsMaxX = 4.65f,
            boundsMinZ = -3.30f, boundsMaxZ = -1.85f,
            interactionAnchor = Vec2(2.85f, -1.35f),
            facingTarget = Vec2(3.20f, -2.60f)
        ),
        InteractableProp(
            id = "prop_garden",
            locationId = LocationId.GARDEN,
            boundsMinX = 2.35f, boundsMaxX = 4.45f,
            boundsMinZ = 1.35f, boundsMaxZ = 3.25f,
            interactionAnchor = Vec2(2.45f, 2.25f),
            facingTarget = Vec2(3.40f, 2.20f)
        )
    )

    private val gridCols = ((WORLD_MAX_X - WORLD_MIN_X) / CELL_SIZE).roundToInt() + 1
    private val gridRows = ((WORLD_MAX_Z - WORLD_MIN_Z) / CELL_SIZE).roundToInt() + 1
    private val walkableGrid = BooleanArray(gridCols * gridRows)

    // Live avatar kinematic state
    var avatarPos: Vec2 = interactionAnchorFor(LocationId.HOME)
        private set
    var avatarFacingDeg: Float = 26f
        private set
    var currentSpeed: Float = 0f
        private set
    var walkPhase: Float = 0f
        private set
    var walkBlend: Float = 0f
        private set
    var isMoving: Boolean = false
        private set

    private var activePath: MutableList<Vec2> = mutableListOf()
    private var activeFacingTarget: Vec2? = null
    private var arrivedCallbackFired: Boolean = true
    private var pausedInBackground: Boolean = false

    val currentWaypoints: List<Vec2>
        get() = activePath.toList()

    val currentDestination: Vec2
        get() = activePath.lastOrNull() ?: avatarPos

    init {
        bakeWalkableGrid()
        avatarPos = resolveCollisions(avatarPos.x, avatarPos.z)
    }

    private fun bakeWalkableGrid() {
        for (rz in 0 until gridRows) {
            val wz = gridToWorldZ(rz)
            for (cx in 0 until gridCols) {
                val wx = gridToWorldX(cx)
                walkableGrid[rz * gridCols + cx] = isWalkablePoint(wx, wz, AVATAR_RADIUS + 0.03f)
            }
        }
    }

    fun interactionAnchorFor(location: LocationId): Vec2 =
        interactableProps.first { it.locationId == location }.interactionAnchor

    fun facingTargetFor(location: LocationId): Vec2 =
        interactableProps.first { it.locationId == location }.facingTarget

    /** True if the avatar circle at (x, z) is strictly inside room bounds and clear of every obstacle. */
    fun isWalkablePoint(x: Float, z: Float, margin: Float = AVATAR_RADIUS): Boolean {
        if (x < WORLD_MIN_X + margin || x > WORLD_MAX_X - margin ||
            z < WORLD_MIN_Z + margin || z > WORLD_MAX_Z - margin
        ) {
            return false
        }
        for (obs in obstacles) {
            if (obs.containsPoint(x, z, margin)) return false
        }
        return true
    }

    /** Returns the id of the obstacle containing (x, z) (or "world_boundary"), or null if free. */
    fun findBlockingObstacle(x: Float, z: Float, margin: Float = AVATAR_RADIUS): String? {
        if (x < WORLD_MIN_X + margin || x > WORLD_MAX_X - margin ||
            z < WORLD_MIN_Z + margin || z > WORLD_MAX_Z - margin
        ) {
            return "world_boundary"
        }
        for (obs in obstacles) {
            if (obs.containsPoint(x, z, margin)) return obs.id
        }
        return null
    }

    /** Resolves all circle-vs-obstacle and boundary penetrations iteratively (guarantees non-penetration). */
    fun resolveCollisions(x: Float, z: Float, radius: Float = AVATAR_RADIUS): Vec2 {
        var px = x.coerceIn(WORLD_MIN_X + radius, WORLD_MAX_X - radius)
        var pz = z.coerceIn(WORLD_MIN_Z + radius, WORLD_MAX_Z - radius)
        for (iter in 0 until 6) {
            var moved = false
            for (obs in obstacles) {
                val pushed = obs.pushOutCircle(px, pz, radius)
                if (abs(pushed.x - px) > 1e-5f || abs(pushed.z - pz) > 1e-5f) {
                    px = pushed.x
                    pz = pushed.z
                    moved = true
                }
            }
            val clampedX = px.coerceIn(WORLD_MIN_X + radius, WORLD_MAX_X - radius)
            val clampedZ = pz.coerceIn(WORLD_MIN_Z + radius, WORLD_MAX_Z - radius)
            if (abs(clampedX - px) > 1e-5f || abs(clampedZ - pz) > 1e-5f) {
                px = clampedX
                pz = clampedZ
                moved = true
            }
            if (!moved) break
        }
        return Vec2(px, pz)
    }

    /** Places the avatar at a guaranteed safe position (used for tests or mode switches). */
    fun setPositionSafe(x: Float, z: Float, facingDeg: Float = avatarFacingDeg) {
        avatarPos = resolveCollisions(x, z)
        avatarFacingDeg = normalizeDeg(facingDeg)
        activePath.clear()
        activeFacingTarget = null
        currentSpeed = 0f
        walkBlend = 0f
        isMoving = false
        arrivedCallbackFired = true
    }

    /** Plans a guaranteed obstacle-free route to a named LocationId's verified interaction anchor. */
    fun requestNavigateToLocation(location: LocationId): TapNavigationResult {
        val anchor = interactionAnchorFor(location)
        val facing = facingTargetFor(location)
        val path = computePath(avatarPos, anchor)
            ?: return TapNavigationResult.Blocked("unreachable_${location.name}", anchor)
        setActivePath(path, facing)
        return TapNavigationResult.AcceptedPath(anchor, path, location, snappedToAnchor = true)
    }

    /**
     * Routes the avatar directly up to the closest unobstructed floor spot on the near edge
     * of the starting-room wooden table (never inside the table or stool, and never behind the wall).
     */
    fun requestApproachCareTable(): TapNavigationResult {
        val nearEdgeTarget = computeNearEdgeCareTableAnchor(avatarPos)
        val facing = facingTargetFor(LocationId.HOME)
        val path = computePath(avatarPos, nearEdgeTarget)
            ?: return TapNavigationResult.Blocked("home_care_table", nearEdgeTarget)
        setActivePath(path, facing)
        return TapNavigationResult.AcceptedPath(
            destination = nearEdgeTarget,
            waypoints = path,
            matchedLocation = LocationId.HOME,
            snappedToAnchor = true
        )
    }

    fun computeNearEdgeCareTableAnchor(from: Vec2): Vec2 {
        val candidate = if (from.x > CARE_TABLE_MAX_X + 0.15f && from.z < CARE_TABLE_MAX_Z + 0.20f) {
            // Approaching from the East doorway side -> stop cleanly beside the right edge
            Vec2(CARE_TABLE_MAX_X + AVATAR_RADIUS + 0.06f, from.z.coerceIn(1.32f, CARE_TABLE_MAX_Z))
        } else {
            // Approaching from the room floor / courtyard front -> stop cleanly at the near edge
            Vec2(from.x.coerceIn(-4.10f, -2.55f), CARE_TABLE_MAX_Z + AVATAR_RADIUS + 0.06f)
        }
        return if (isWalkablePoint(candidate.x, candidate.z, AVATAR_RADIUS)) {
            candidate
        } else {
            interactionAnchorFor(LocationId.HOME)
        }
    }

    /**
     * Validates a raw world-space ground tap before committing a destination:
     * 1. If the tap lands on an interactable prop (e.g. Care Table, Workshop, Bazaar), routes to its
     *    verified interaction anchor beside the prop — NEVER the middle of the model!
     * 2. If the tap lands inside a solid non-interactive obstacle (fountain, wall, column, tree, out of bounds),
     *    rejects it cleanly so the avatar NEVER attempts to cross into or through the obstacle.
     * 3. Otherwise verifies walkability AND A* reachability from the avatar's current position.
     */
    fun requestTapDestination(tapX: Float, tapZ: Float): TapNavigationResult {
        // 1. Check interactable props first (walk to near edge / interaction point beside prop, not model center!)
        for (prop in interactableProps) {
            if (prop.containsTap(tapX, tapZ, pad = 0.22f)) {
                if (prop.locationId == LocationId.HOME) {
                    return requestApproachCareTable()
                }
                val path = computePath(avatarPos, prop.interactionAnchor)
                    ?: return TapNavigationResult.Blocked(prop.id, Vec2(tapX, tapZ))
                setActivePath(path, prop.facingTarget)
                return TapNavigationResult.AcceptedPath(
                    destination = prop.interactionAnchor,
                    waypoints = path,
                    matchedLocation = prop.locationId,
                    snappedToAnchor = true
                )
            }
        }

        // 2. Reject taps inside non-interactive obstacles (fountain, walls, columns, trees, boundary)
        val blocker = findBlockingObstacle(tapX, tapZ, AVATAR_RADIUS)
        if (blocker != null) {
            return TapNavigationResult.Blocked(blocker, Vec2(tapX, tapZ))
        }

        // 3. Verify reachability via A* from current position
        val target = Vec2(tapX, tapZ)
        val path = computePath(avatarPos, target)
            ?: return TapNavigationResult.Blocked("unreachable", target)
        setActivePath(path, null)
        return TapNavigationResult.AcceptedPath(
            destination = target,
            waypoints = path,
            matchedLocation = null,
            snappedToAnchor = false
        )
    }

    /** Direct velocity steering with continuous collision sliding (supports thumbstick analog speed & diagonal tests). */
    fun stepDirectVelocity(dirX: Float, dirZ: Float, dtSec: Float, speedScale: Float = 1f) {
        if (pausedInBackground) return
        val dt = dtSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        val len = hypot(dirX, dirZ)
        if (len < 1e-4f || speedScale <= 0.01f) {
            step(dt)
            return
        }
        // Manual thumbstick steering overrides any previous tap path & target lock
        activePath.clear()
        activeFacingTarget = null

        val nx = dirX / len
        val nz = dirZ / len
        val clampedScale = speedScale.coerceIn(0.15f, 1.0f)
        val targetYaw = Math.toDegrees(atan2(nx.toDouble(), nz.toDouble())).toFloat()
        avatarFacingDeg = stepAngleToward(avatarFacingDeg, targetYaw, TURN_RATE_DEG * dt)

        val prev = avatarPos
        val speed = MAX_SPEED * clampedScale
        val desiredX = prev.x + nx * speed * dt
        val desiredZ = prev.z + nz * speed * dt
        // Slide safely along obstacles with swept substeps
        avatarPos = moveWithSweptCollision(prev, Vec2(desiredX, desiredZ))
        val moved = prev.distTo(avatarPos)
        currentSpeed = if (dt > 1e-5f) moved / dt else 0f
        walkPhase += moved * (PI.toFloat() / STRIDE_LENGTH)
        val targetBlend = (currentSpeed / MAX_SPEED).coerceIn(0f, 1f)
        walkBlend += (targetBlend - walkBlend) * (1f - exp(-12f * dt))
        isMoving = moved > 1e-4f
    }

    fun onBackgroundPause() {
        pausedInBackground = true
    }

    fun onForegroundResume() {
        pausedInBackground = false
        // Re-assert safe non-penetrating coordinates and preserve active path cleanly
        avatarPos = resolveCollisions(avatarPos.x, avatarPos.z)
    }

    /**
     * Advances time-based avatar movement, gradual turning, stride-synced animation phase,
     * and swept obstacle collision resolution. Returns true on the exact tick the avatar arrives.
     */
    fun step(dtSec: Float, reduceMotion: Boolean = false): Boolean {
        if (pausedInBackground) return false
        val clampedDt = dtSec.coerceIn(0f, 0.05f)
        if (clampedDt <= 0f) return false

        if (reduceMotion) {
            if (activePath.isNotEmpty()) {
                val dest = resolveCollisions(activePath.last().x, activePath.last().z)
                val dx = dest.x - avatarPos.x
                val dz = dest.z - avatarPos.z
                if (hypot(dx, dz) > 0.05f) {
                    avatarFacingDeg = normalizeDeg(Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat())
                }
                avatarPos = dest
                activePath.clear()
                currentSpeed = 0f
                walkBlend = 0f
                walkPhase = 0f
                isMoving = false
                val justArrived = !arrivedCallbackFired
                arrivedCallbackFired = true
                return justArrived
            }
            return false
        }

        // Subdivide large dt into deterministic <= 16ms physics substeps so movement is 100% frame-rate independent
        var remaining = clampedDt
        var arrivedThisStep = false
        while (remaining > 1e-5f) {
            val subDt = min(remaining, MAX_SUBSTEP_DT)
            if (stepSub(subDt)) {
                arrivedThisStep = true
            }
            remaining -= subDt
        }
        return arrivedThisStep
    }

    private fun stepSub(dt: Float): Boolean {
        if (activePath.isEmpty()) {
            // Smooth time-based deceleration & settle to neutral idle pose
            currentSpeed = max(0f, currentSpeed - DECEL * dt)
            val blendDecay = 1f - exp(-10f * dt)
            walkBlend += (0f - walkBlend) * blendDecay
            if (walkBlend < 0.005f) {
                walkBlend = 0f
                // Gently unwind phase back toward nearest neutral 0 mod 2*PI so legs rest naturally
                val modPhase = ((walkPhase % (2f * PI.toFloat())) + 2f * PI.toFloat()) % (2f * PI.toFloat())
                val targetPhase = if (modPhase > PI.toFloat()) 2f * PI.toFloat() else 0f
                walkPhase += (targetPhase - modPhase) * (1f - exp(-8f * dt))
            }
            activeFacingTarget?.let { ft ->
                val desiredYaw = Math.toDegrees(atan2((ft.x - avatarPos.x).toDouble(), (ft.z - avatarPos.z).toDouble())).toFloat()
                avatarFacingDeg = stepAngleToward(avatarFacingDeg, desiredYaw, TURN_RATE_DEG * 0.7f * dt)
            }
            isMoving = false
            return false
        }

        // Advance past reached intermediate waypoints
        while (activePath.size > 1 && avatarPos.distTo(activePath.first()) < 0.14f) {
            activePath.removeAt(0)
        }

        val waypoint = activePath.first()
        val isFinalWaypoint = activePath.size == 1
        val dx = waypoint.x - avatarPos.x
        val dz = waypoint.z - avatarPos.z
        val distToWp = hypot(dx, dz)

        if (isFinalWaypoint && distToWp < 0.06f) {
            avatarPos = moveWithSweptCollision(avatarPos, waypoint)
            activePath.clear()
            currentSpeed = 0f
            isMoving = false
            val justArrived = !arrivedCallbackFired
            arrivedCallbackFired = true
            return justArrived
        }

        val dirX = if (distToWp > 1e-5f) dx / distToWp else 0f
        val dirZ = if (distToWp > 1e-5f) dz / distToWp else 1f
        val desiredYaw = Math.toDegrees(atan2(dirX.toDouble(), dirZ.toDouble())).toFloat()
        val angleDelta = abs(shortestAngleDeltaDeg(avatarFacingDeg, desiredYaw))

        // Gradual body rotation aligned to travel direction (no single-frame 180-deg snap!)
        avatarFacingDeg = stepAngleToward(avatarFacingDeg, desiredYaw, TURN_RATE_DEG * dt)

        // Compute remaining total path distance for smooth stop deceleration
        var remainingTotalDist = distToWp
        for (i in 0 until activePath.size - 1) {
            remainingTotalDist += activePath[i].distTo(activePath[i + 1])
        }

        // Smooth slowdown for sharp turns (180-deg turnaround) and arrival braking
        val turnSpeedScale = when {
            angleDelta > 110f -> 0.14f
            angleDelta > 60f -> 0.45f
            angleDelta > 25f -> 0.80f
            else -> 1.0f
        }
        val brakingSpeed = sqrt(2f * DECEL * remainingTotalDist).coerceAtMost(MAX_SPEED)
        val targetSpeed = min(MAX_SPEED * turnSpeedScale, brakingSpeed)

        currentSpeed = if (currentSpeed < targetSpeed) {
            min(targetSpeed, currentSpeed + ACCEL * dt)
        } else {
            max(targetSpeed, currentSpeed - DECEL * dt)
        }

        val stepDist = min(currentSpeed * dt, distToWp)
        val prev = avatarPos
        val candidate = Vec2(prev.x + dirX * stepDist, prev.z + dirZ * stepDist)
        avatarPos = moveWithSweptCollision(prev, candidate)

        // Sync walk cycle strictly to ACTUAL ground displacement -> ZERO foot sliding!
        val actualMoved = prev.distTo(avatarPos)
        walkPhase += actualMoved * (PI.toFloat() / STRIDE_LENGTH)

        val actualSpeed = if (dt > 1e-5f) actualMoved / dt else 0f
        val targetBlend = (actualSpeed / MAX_SPEED).coerceIn(0f, 1f)
        walkBlend += (targetBlend - walkBlend) * (1f - exp(-12f * dt))
        isMoving = actualMoved > 1e-4f || angleDelta > 4f

        // Safety: if blocked unexpectedly during a waypoint, abort cleanly without sticking
        if (stepDist > 0.008f && actualMoved < stepDist * 0.05f && angleDelta < 35f) {
            activePath.clear()
            currentSpeed = 0f
            isMoving = false
        }
        return false
    }

    /**
     * True incremental swept collision resolution: advances in <= 4cm substeps from the
     * already-resolved position and resolves all obstacle boundaries BEFORE committing each step,
     * preventing corner cutting or tunneling into the wooden table or walls.
     */
    private fun moveWithSweptCollision(from: Vec2, to: Vec2): Vec2 {
        var cur = resolveCollisions(from.x, from.z)
        val totalDx = to.x - cur.x
        val totalDz = to.z - cur.z
        val dist = hypot(totalDx, totalDz)
        if (dist < 1e-5f) return cur
        val steps = max(1, (dist / 0.04f).toInt() + 1)
        val stepDx = totalDx / steps
        val stepDz = totalDz / steps
        for (i in 1..steps) {
            cur = resolveCollisions(cur.x + stepDx, cur.z + stepDz)
        }
        return cur
    }

    private fun setActivePath(path: List<Vec2>, facingTarget: Vec2?) {
        activePath.clear()
        // Drop starting point if it's essentially where we already stand
        for (pt in path) {
            if (activePath.isEmpty() && pt.distTo(avatarPos) < 0.12f) continue
            activePath.add(pt)
        }
        if (activePath.isEmpty() && path.isNotEmpty()) {
            activePath.add(path.last())
        }
        activeFacingTarget = facingTarget
        arrivedCallbackFired = false
    }

    /** A* pathfinding on baked 0.25m navgrid with line-of-sight string-pulling. */
    fun computePath(start: Vec2, goal: Vec2): List<Vec2>? {
        val safeStart = resolveCollisions(start.x, start.z)
        if (!isWalkablePoint(goal.x, goal.z, AVATAR_RADIUS)) return null

        // Fast path: direct obstacle-free line of sight!
        if (hasClearLineOfSight(safeStart, goal, AVATAR_RADIUS + 0.03f)) {
            return listOf(goal)
        }

        val startCell = findNearestWalkableCell(safeStart.x, safeStart.z) ?: return null
        val goalCell = findNearestWalkableCell(goal.x, goal.z) ?: return null

        val total = gridCols * gridRows
        val gScore = FloatArray(total) { Float.POSITIVE_INFINITY }
        val cameFrom = IntArray(total) { -1 }
        val closed = BooleanArray(total)

        val startIdx = startCell.second * gridCols + startCell.first
        val goalIdx = goalCell.second * gridCols + goalCell.first

        data class OpenNode(val idx: Int, val f: Float)
        val open = PriorityQueue<OpenNode>(compareBy { it.f })
        gScore[startIdx] = 0f
        open.add(OpenNode(startIdx, heuristic(startCell.first, startCell.second, goalCell.first, goalCell.second)))

        val dirs = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1),
            intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1)
        )

        var found = false
        while (open.isNotEmpty()) {
            val cur = open.poll() ?: break
            if (cur.idx == goalIdx) {
                found = true
                break
            }
            if (closed[cur.idx]) continue
            closed[cur.idx] = true

            val cx = cur.idx % gridCols
            val cz = cur.idx / gridCols

            for (d in dirs) {
                val nx = cx + d[0]
                val nz = cz + d[1]
                if (nx !in 0 until gridCols || nz !in 0 until gridRows) continue
                val nIdx = nz * gridCols + nx
                if (closed[nIdx] || !walkableGrid[nIdx]) continue
                // Prevent diagonal corner cutting across solid cells!
                if (d[0] != 0 && d[1] != 0) {
                    if (!walkableGrid[cz * gridCols + nx] || !walkableGrid[nz * gridCols + cx]) continue
                }
                val stepCost = if (d[0] != 0 && d[1] != 0) 1.4142135f else 1.0f
                val tentativeG = gScore[cur.idx] + stepCost
                if (tentativeG < gScore[nIdx]) {
                    cameFrom[nIdx] = cur.idx
                    gScore[nIdx] = tentativeG
                    val f = tentativeG + heuristic(nx, nz, goalCell.first, goalCell.second)
                    open.add(OpenNode(nIdx, f))
                }
            }
        }

        if (!found) return null

        val raw = mutableListOf<Vec2>()
        var trace = goalIdx
        while (trace != -1) {
            val tx = trace % gridCols
            val tz = trace / gridCols
            raw.add(Vec2(gridToWorldX(tx), gridToWorldZ(tz)))
            trace = cameFrom[trace]
        }
        raw.reverse()
        raw[0] = safeStart
        raw[raw.lastIndex] = goal

        // Line-of-sight string-pulling so paths are smooth, natural, and obstacle-safe
        val smoothed = mutableListOf<Vec2>()
        var anchorIdx = 0
        while (anchorIdx < raw.lastIndex) {
            var farthest = anchorIdx + 1
            for (probe in raw.lastIndex downTo anchorIdx + 2) {
                if (hasClearLineOfSight(raw[anchorIdx], raw[probe], AVATAR_RADIUS + 0.04f)) {
                    farthest = probe
                    break
                }
            }
            smoothed.add(raw[farthest])
            anchorIdx = farthest
        }
        return smoothed
    }

    fun hasClearLineOfSight(a: Vec2, b: Vec2, margin: Float = AVATAR_RADIUS): Boolean {
        val dist = a.distTo(b)
        val steps = max(2, (dist / 0.06f).toInt() + 1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val px = a.x + (b.x - a.x) * t
            val pz = a.z + (b.z - a.z) * t
            if (!isWalkablePoint(px, pz, margin)) return false
        }
        return true
    }

    private fun findNearestWalkableCell(wx: Float, wz: Float): Pair<Int, Int>? {
        val cx = worldToGridX(wx)
        val cz = worldToGridZ(wz)
        val origin = Vec2(wx, wz)
        if (walkableGrid[cz * gridCols + cx]) return cx to cz
        for (r in 1..4) {
            var best: Pair<Int, Int>? = null
            var bestDist = Float.POSITIVE_INFINITY
            for (dz in -r..r) {
                for (dx in -r..r) {
                    val nx = cx + dx
                    val nz = cz + dz
                    if (nx !in 0 until gridCols || nz !in 0 until gridRows) continue
                    if (!walkableGrid[nz * gridCols + nx]) continue
                    val cellPt = Vec2(gridToWorldX(nx), gridToWorldZ(nz))
                    if (!hasClearLineOfSight(origin, cellPt, AVATAR_RADIUS - 0.02f)) continue
                    val d = origin.distTo(cellPt)
                    if (d < bestDist) {
                        bestDist = d
                        best = nx to nz
                    }
                }
            }
            if (best != null) return best
        }
        return null
    }

    private fun heuristic(x0: Int, z0: Int, x1: Int, z1: Int): Float =
        hypot((x1 - x0).toFloat(), (z1 - z0).toFloat())

    private fun worldToGridX(wx: Float): Int =
        floor((wx - WORLD_MIN_X) / CELL_SIZE + 0.5f).toInt().coerceIn(0, gridCols - 1)

    private fun worldToGridZ(wz: Float): Int =
        floor((wz - WORLD_MIN_Z) / CELL_SIZE + 0.5f).toInt().coerceIn(0, gridRows - 1)

    private fun gridToWorldX(cx: Int): Float = WORLD_MIN_X + cx * CELL_SIZE
    private fun gridToWorldZ(cz: Int): Float = WORLD_MIN_Z + cz * CELL_SIZE

    fun shortestAngleDeltaDeg(fromDeg: Float, toDeg: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    private fun stepAngleToward(currentDeg: Float, targetDeg: Float, maxDeltaDeg: Float): Float {
        val diff = shortestAngleDeltaDeg(currentDeg, targetDeg)
        return if (abs(diff) <= maxDeltaDeg) {
            normalizeDeg(targetDeg)
        } else {
            normalizeDeg(currentDeg + if (diff > 0f) maxDeltaDeg else -maxDeltaDeg)
        }
    }

    private fun normalizeDeg(deg: Float): Float {
        var r = deg % 360f
        if (r > 180f) r -= 360f
        if (r < -180f) r += 360f
        return r
    }
}
