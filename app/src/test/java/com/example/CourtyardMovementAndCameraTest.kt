package com.example

import com.example.gl.CameraMode
import com.example.gl.CourtyardCameraRig
import com.example.gl.CourtyardNavigationEngine
import com.example.gl.TapNavigationResult
import com.example.gl.Vec2
import com.example.model.LocationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

class CourtyardMovementAndCameraTest {

    private fun assertAvatarClearOfAllObstacles(nav: CourtyardNavigationEngine, stepTag: String) {
        val pos = nav.avatarPos
        val blocker = nav.findBlockingObstacle(pos.x, pos.z, CourtyardNavigationEngine.AVATAR_RADIUS - 0.015f)
        assertTrue(
            "Avatar penetrated obstacle '$blocker' at (${pos.x}, ${pos.z}) during $stepTag",
            blocker == null
        )
    }

    @Test
    fun tapOnCareTableCenter_routesToSideInteractionAnchor_neverEntersTable() {
        val nav = CourtyardNavigationEngine()
        // Start in open courtyard south-east
        nav.setPositionSafe(1.5f, 3.2f)

        // Tap dead-center of the Care Table (-3.32, 1.82)
        val res = nav.requestTapDestination(-3.32f, 1.82f)
        assertTrue("Tap on interactable Care Table should snap to interaction anchor", res is TapNavigationResult.AcceptedPath)
        val accepted = res as TapNavigationResult.AcceptedPath
        assertTrue(accepted.snappedToAnchor)
        assertEquals(LocationId.HOME, accepted.matchedLocation)

        // Anchor must NOT be the table center and must be strictly outside table collider
        assertTrue(accepted.destination.distTo(Vec2(-3.32f, 1.82f)) > 0.8f)
        assertTrue(nav.isWalkablePoint(accepted.destination.x, accepted.destination.z))

        var arrived = false
        for (tick in 0 until 600) {
            if (nav.step(1f / 60f)) arrived = true
            assertAvatarClearOfAllObstacles(nav, "care_table_walk_tick_$tick")
            if (arrived) break
        }
        assertTrue("Avatar should arrive cleanly at Care Table anchor", arrived)
        assertTrue(nav.avatarPos.distTo(accepted.destination) < 0.12f)
    }

    @Test
    fun tapOnFountain_isRejected_andCrossCourtyardWalk_pathsAroundFountain() {
        val nav = CourtyardNavigationEngine()
        nav.setPositionSafe(-2.4f, 2.5f)

        // Direct tap in center of fountain pool (0, 0) must be blocked!
        val blocked = nav.requestTapDestination(0.0f, 0.0f)
        assertTrue("Tapping fountain water must be blocked", blocked is TapNavigationResult.Blocked)
        assertEquals("fountain_pool", (blocked as TapNavigationResult.Blocked).obstacleId)

        // Navigating from Home to Market crosses opposite side of fountain -> A* must route AROUND fountain!
        val route = nav.requestNavigateToLocation(LocationId.MARKET)
        assertTrue(route is TapNavigationResult.AcceptedPath)

        var arrived = false
        var minFountainDist = Float.POSITIVE_INFINITY
        for (tick in 0 until 720) {
            if (nav.step(1f / 60f)) arrived = true
            val dFountain = hypot(nav.avatarPos.x, nav.avatarPos.z)
            if (dFountain < minFountainDist) minFountainDist = dFountain
            assertAvatarClearOfAllObstacles(nav, "home_to_market_tick_$tick")
            if (arrived) break
        }
        assertTrue("Avatar should arrive at Market anchor", arrived)
        assertTrue(
            "Avatar got too close to fountain center: $minFountainDist",
            minFountainDist >= 1.66f + CourtyardNavigationEngine.AVATAR_RADIUS - 0.02f
        )
    }

    @Test
    fun diagonalPushIntoHomeWallCorner_slidesCleanly_andNeverSticks() {
        val nav = CourtyardNavigationEngine()
        // Place inside the open Home studio alcove corner beside back wall & care table right edge
        nav.setPositionSafe(-2.05f, 1.35f)
        assertAvatarClearOfAllObstacles(nav, "corner_start")

        // Push diagonally (-1, -1) straight into the corner formed by Home back wall & Care Table for 1.5s
        for (tick in 0 until 90) {
            nav.stepDirectVelocity(-1f, -1f, 1f / 60f)
            assertAvatarClearOfAllObstacles(nav, "diagonal_corner_tick_$tick")
        }

        // Verify avatar is NOT stuck: can cleanly navigate back out through doorway into courtyard!
        val escape = nav.requestTapDestination(0.0f, 2.8f)
        assertTrue("Avatar must not be stuck after corner push", escape is TapNavigationResult.AcceptedPath)
        var escaped = false
        for (tick in 0 until 600) {
            if (nav.step(1f / 60f)) escaped = true
            assertAvatarClearOfAllObstacles(nav, "corner_escape_tick_$tick")
            if (escaped) break
        }
        assertTrue("Avatar should cleanly exit room after corner push", escaped)
    }

    @Test
    fun rapidBackToBackTaps_mixValidAndBlocked_neverPenetratesAndReachesFinalTarget() {
        val nav = CourtyardNavigationEngine()
        nav.setPositionSafe(-2.72f, 2.86f)

        val rapidTargets = listOf(
            Vec2(0.0f, 0.0f),       // blocked: fountain
            Vec2(2.6f, 2.2f),       // valid: garden side
            Vec2(-5.0f, 1.5f),      // blocked: home left wall
            Vec2(-2.2f, -0.9f),     // valid: near workshop
            Vec2(3.2f, -2.6f),      // interactable: bazaar -> anchor
            Vec2(9.0f, 9.0f),       // blocked: out of bounds
            Vec2(-1.8f, 2.9f),      // valid: courtyard south-west
            Vec2(2.5f, 0.4f)        // valid final courtyard point
        )

        for (target in rapidTargets) {
            nav.requestTapDestination(target.x, target.z)
            // Only 4 frames (66ms) between rapid taps!
            for (f in 0 until 4) {
                nav.step(1f / 60f)
                assertAvatarClearOfAllObstacles(nav, "rapid_tap_${target.x}_${target.z}_f$f")
            }
        }

        var arrived = false
        for (tick in 0 until 600) {
            if (nav.step(1f / 60f)) arrived = true
            assertAvatarClearOfAllObstacles(nav, "rapid_final_tick_$tick")
            if (arrived) break
        }
        assertTrue("Avatar should reach final valid rapid-tap target", arrived)
        assertTrue(nav.avatarPos.distTo(Vec2(2.5f, 0.4f)) < 0.12f)
    }

    @Test
    fun timeBasedMovement_isFrameRateIndependent_hasGradual180Turn_andZeroFootSlide() {
        // 1) Frame-rate independence: 30fps vs 60fps vs 120fps over exact 0.8s travel
        fun simulateDistance(fps: Int): Float {
            val nav = CourtyardNavigationEngine()
            nav.setPositionSafe(-2.5f, 3.6f, facingDeg = 90f)
            nav.requestTapDestination(2.8f, 3.6f)
            val start = nav.avatarPos
            val dt = 1f / fps
            val steps = (0.8f * fps).toInt()
            repeat(steps) { nav.step(dt) }
            return start.distTo(nav.avatarPos)
        }
        val d30 = simulateDistance(30)
        val d60 = simulateDistance(60)
        val d120 = simulateDistance(120)
        assertTrue("30fps ($d30) vs 60fps ($d60) should match within 5cm", abs(d30 - d60) < 0.05f)
        assertTrue("60fps ($d60) vs 120fps ($d120) should match within 5cm", abs(d60 - d120) < 0.05f)

        // 2) Gradual 180-degree turnaround & stride-to-displacement sync (zero foot sliding!)
        val nav = CourtyardNavigationEngine()
        nav.setPositionSafe(1.5f, 3.4f, facingDeg = 90f) // facing +X in open south courtyard
        val phaseBefore = nav.walkPhase
        // Command walk in exact opposite direction (-X -> yaw = -90 deg, 180-degree turn!)
        val turnRes = nav.requestTapDestination(-1.2f, 3.4f)
        assertTrue("Open courtyard turnaround target must be accepted", turnRes is TapNavigationResult.AcceptedPath)
        nav.step(1f / 60f)
        val yawAfterOneFrame = nav.avatarFacingDeg
        val firstFrameTurn = abs(nav.shortestAngleDeltaDeg(90f, yawAfterOneFrame))
        assertTrue(
            "180-deg turnaround must be gradual, not single-frame snap (turned $firstFrameTurn deg in 1 frame)",
            firstFrameTurn in 2f..15f
        )

        var totalMoved = 0f
        var prev = nav.avatarPos
        var arrived = false
        for (i in 0 until 180) {
            val justArrived = nav.step(1f / 60f)
            totalMoved += prev.distTo(nav.avatarPos)
            prev = nav.avatarPos
            if (justArrived) {
                arrived = true
                break
            }
        }
        assertTrue("Avatar should finish turnaround walk", arrived)
        val expectedPhaseDelta = totalMoved * (PI.toFloat() / 0.56f)
        val actualPhaseDelta = nav.walkPhase - phaseBefore
        // Within tiny tolerance for the 1 frame before the loop & final snap (< 6cm)
        assertTrue(
            "Walk phase ($actualPhaseDelta) must stay synced to ground displacement ($expectedPhaseDelta)",
            abs(actualPhaseDelta - expectedPhaseDelta) < 0.45f
        )

        // Smooth stop settle: walkBlend decays smoothly to 0 without harsh snap
        repeat(45) { nav.step(1f / 60f) }
        assertTrue("walkBlend should settle smoothly to idle (< 0.05)", nav.walkBlend < 0.05f)
    }

    @Test
    fun backgroundPauseAndResumeMidWalk_doesNotTeleportOrClip_andCompletesRoute() {
        val nav = CourtyardNavigationEngine()
        nav.setPositionSafe(-2.72f, 2.86f)
        nav.requestNavigateToLocation(LocationId.MARKET)

        // Walk halfway
        repeat(60) { nav.step(1f / 60f) }
        val posAtPause = nav.avatarPos
        assertTrue("Avatar should still be mid-route", nav.isMoving)

        // Simulate app going to background -> steps while paused must do nothing
        nav.onBackgroundPause()
        repeat(10) { nav.step(5.0f) } // huge dt spike while paused
        assertEquals(posAtPause.x, nav.avatarPos.x, 1e-4f)
        assertEquals(posAtPause.z, nav.avatarPos.z, 1e-4f)

        // Resume foreground -> continue cleanly to Market with zero penetration
        nav.onForegroundResume()
        var arrived = false
        for (tick in 0 until 600) {
            if (nav.step(1f / 60f)) arrived = true
            assertAvatarClearOfAllObstacles(nav, "post_resume_tick_$tick")
            if (arrived) break
        }
        assertTrue("Avatar should complete route cleanly after foreground resume", arrived)
    }

    @Test
    fun homeToCourtyardWalk_cameraFollowsWithSmoothLag_avoidsWalls_andNeverClipsTiles() {
        val nav = CourtyardNavigationEngine()
        val cam = CourtyardCameraRig()

        nav.setPositionSafe(-2.72f, 2.86f) // Beside Care Table inside Home
        nav.requestNavigateToLocation(LocationId.GARDEN)

        // Prime camera smoothly
        repeat(30) {
            cam.update(
                dtSec = 1f / 60f,
                cameraMode = CameraMode.NEIGHBORHOOD,
                avatarPos = nav.avatarPos,
                waypoints = nav.currentWaypoints,
                destinationPos = nav.currentDestination,
                gardenProgress = 0f,
                orbitOffsetDeg = 0f,
                panOffsetX = 0f,
                panOffsetZ = 0f,
                zoomRadius = CourtyardCameraRig.DEFAULT_ZOOM_RADIUS,
                reduceMotion = false
            )
        }

        var prevEye = cam.eye
        var maxSingleFrameCamJump = 0f
        var arrived = false
        for (tick in 0 until 420) {
            if (nav.step(1f / 60f)) arrived = true
            assertAvatarClearOfAllObstacles(nav, "home_to_courtyard_cam_tick_$tick")

            // Sweep orbit angle near Home walls to stress-test wall pull-in collision!
            val orbitSweep = if (tick < 120) -24f else 18f
            cam.update(
                dtSec = 1f / 60f,
                cameraMode = CameraMode.NEIGHBORHOOD,
                avatarPos = nav.avatarPos,
                waypoints = nav.currentWaypoints,
                destinationPos = nav.currentDestination,
                gardenProgress = 0f,
                orbitOffsetDeg = orbitSweep,
                panOffsetX = 0f,
                panOffsetZ = 0f,
                zoomRadius = CourtyardCameraRig.DEFAULT_ZOOM_RADIUS,
                reduceMotion = false
            )
            assertFalse(
                "Camera clipped into wall/tile/rafter at ${cam.eye} on tick $tick",
                cam.isInsideAnyWallOrCeiling(cam.eye)
            )
            val jump = prevEye.distTo(cam.eye)
            if (jump > maxSingleFrameCamJump) maxSingleFrameCamJump = jump
            prevEye = cam.eye
            if (arrived && tick > 180) break
        }

        assertTrue("Avatar should exit Home doorway and arrive at Garden", arrived)
        assertTrue(
            "Camera must follow smoothly with lag (max frame jump was $maxSingleFrameCamJump m)",
            maxSingleFrameCamJump < 0.35f
        )
    }
}
