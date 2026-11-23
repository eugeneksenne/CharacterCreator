package com.example.render

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import kotlin.math.hypot

@SuppressLint("ViewConstructor")
class CharacterGlSurfaceView(
    context: Context,
    private val scene: CharacterScene,
    onStatsUpdate: (() -> Unit)? = null
) : GLSurfaceView(context) {

    private val renderer: CharacterGlRenderer
    private var lastX0 = 0f
    private var lastY0 = 0f
    private var lastPinchDist = 0f
    private var lastMidX = 0f
    private var lastMidY = 0f
    private var activePointers = 0

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        renderer = CharacterGlRenderer(scene, onStatsUpdate)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointers = 1
                lastX0 = event.x
                lastY0 = event.y
                updateTouchGaze(event.x, event.y, w, h, true)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                activePointers = event.pointerCount
                if (event.pointerCount >= 2) {
                    val dx = event.getX(0) - event.getX(1)
                    val dy = event.getY(0) - event.getY(1)
                    lastPinchDist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    lastMidX = (event.getX(0) + event.getX(1)) * 0.5f
                    lastMidY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && activePointers == 1) {
                    val dx = event.x - lastX0
                    val dy = event.y - lastY0
                    lastX0 = event.x
                    lastY0 = event.y
                    scene.camera.orbit(-dx * 0.008f, dy * 0.008f)
                    updateTouchGaze(event.x, event.y, w, h, true)
                } else if (event.pointerCount >= 2) {
                    val x0 = event.getX(0); val y0 = event.getY(0)
                    val x1 = event.getX(1); val y1 = event.getY(1)
                    val dist = hypot((x0 - x1).toDouble(), (y0 - y1).toDouble()).toFloat()
                    val midX = (x0 + x1) * 0.5f
                    val midY = (y0 + y1) * 0.5f
                    if (lastPinchDist > 1f) {
                        val ratio = lastPinchDist / dist.coerceAtLeast(1f)
                        scene.camera.zoom(ratio)
                        scene.camera.pan((midX - lastMidX) / w, -(midY - lastMidY) / h)
                    }
                    lastPinchDist = dist
                    lastMidX = midX
                    lastMidY = midY
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                activePointers = event.pointerCount - 1
                if (activePointers == 1) {
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    lastX0 = event.getX(remaining)
                    lastY0 = event.getY(remaining)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointers = 0
                scene.touchActive = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun updateTouchGaze(x: Float, y: Float, w: Float, h: Float, active: Boolean) {
        scene.touchNdcX = (x / w) * 2f - 1f
        scene.touchNdcY = -((y / h) * 2f - 1f)
        scene.touchAspect = w / h
        scene.touchActive = active
    }
}
