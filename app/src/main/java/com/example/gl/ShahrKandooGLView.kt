package com.example.gl

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import com.example.model.LocationId
import kotlin.math.abs
import kotlin.math.hypot

class ShahrKandooGLView(
    context: Context,
    private val onLocationPicked: (LocationId) -> Unit,
    private val onJarRotated: (Float) -> Unit,
    private val onJarLidToggled: () -> Unit,
    private val onCareSwiped: (Float) -> Unit
) : GLSurfaceView(context) {

    val renderer: ShahrKandooRenderer = ShahrKandooRenderer(context.assets) {
        post { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var totalDragPx = 0f
    private var isPinching = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isPinching = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (renderer.snapshot.cameraMode == CameraMode.NEIGHBORHOOD) {
                    renderer.applyNeighborhoodZoom(detector.scaleFactor)
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isPinching = false
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        // Prefer 24-bit depth buffer for crisp non-z-fighting architectural surfaces (safe fallback if unavailable)
        try {
            setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        } catch (_: Exception) {
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        }
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onPause() {
        renderer.onPauseBackground()
        super.onPause()
    }

    override fun onResume() {
        renderer.onResumeBackground()
        super.onResume()
    }

    fun updateScene(snapshot: SceneStateSnapshot) {
        renderer.snapshot = snapshot
    }

    fun setJoystickInput(x: Float, y: Float) {
        renderer.setJoystickInput(x, y)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        val state = renderer.snapshot

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                totalDragPx = 0f
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isPinching || event.pointerCount > 1) return true
                val dx = event.x - lastX
                val dy = event.y - lastY
                lastX = event.x
                lastY = event.y
                totalDragPx += hypot(dx, dy)
                val w = width.coerceAtLeast(1).toFloat()
                val h = height.coerceAtLeast(1).toFloat()

                when (state.cameraMode) {
                    CameraMode.NEIGHBORHOOD -> {
                        renderer.applyNeighborhoodDrag(dx / w, dy / h)
                    }
                    CameraMode.CARE_TABLE_CLOSEUP -> {
                        // Left portion = avatar side (swipe to apply virtual care)
                        // Center/right portion = glazed ceramic jar (horizontal drag rotates, vertical flick opens/closes lid)
                        if (downX < w * 0.42f && state.jarLidOpen) {
                            val deltaProgress = hypot(dx, dy) / (w * 1.4f)
                            onCareSwiped(deltaProgress)
                        } else {
                            if (abs(dx) >= abs(dy)) {
                                onJarRotated(dx * 0.48f)
                            } else if (dy < -24f && !state.jarLidOpen) {
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                onJarLidToggled()
                            } else if (dy > 24f && state.jarLidOpen) {
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                onJarLidToggled()
                            }
                        }
                    }
                    CameraMode.TITLE_MENU, CameraMode.GARDEN_RUN, CameraMode.WORKSHOP_TABLE_CLOSEUP -> Unit
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!isPinching && totalDragPx < 24f) {
                    when (state.cameraMode) {
                        CameraMode.NEIGHBORHOOD -> {
                            val result = renderer.handleNeighborhoodTap(event.x, event.y)
                            if (result is TapNavigationResult.AcceptedPath) {
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                result.matchedLocation?.let { onLocationPicked(it) }
                            }
                        }
                        CameraMode.CARE_TABLE_CLOSEUP -> {
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onJarLidToggled()
                        }
                        CameraMode.TITLE_MENU, CameraMode.GARDEN_RUN, CameraMode.WORKSHOP_TABLE_CLOSEUP -> Unit
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
