package com.example.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Process
import android.util.Log
import android.view.MotionEvent
import android.view.TextureView
import com.example.core.simulation.ClothInteractionMode
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.hypot

/**
 * Hardware-composited OpenGL ES 3.0 viewport built on [TextureView] + EGL14.
 *
 * Unlike [android.opengl.GLSurfaceView] (which inherits from SurfaceView and creates a separate
 * WindowManager layer participating in SurfaceSyncGroup transactions), TextureView renders
 * through HWUI's SurfaceTexture compositor and avoids WMS/VRI SurfaceSyncGroup 1000ms stalls
 * during activity launch, Compose layout updates, and modal sheet transitions.
 */
@SuppressLint("ViewConstructor")
class CharacterGlSurfaceView(
    context: Context,
    private val scene: CharacterScene,
    private val onStatsUpdate: (() -> Unit)? = null,
    private val onGarmentPicked: ((String?) -> Unit)? = null
) : TextureView(context), TextureView.SurfaceTextureListener {

    var preserveEGLContextOnPause: Boolean = true

    private var renderer: CharacterGlRenderer? = null
    private var renderThread: GlRenderThread? = null
    private var pendingStartRunnable: Runnable? = null
    private var externallyPaused: Boolean = false

    private var lastX0 = 0f
    private var lastY0 = 0f
    private var downX0 = 0f
    private var downY0 = 0f
    private var draggedBeyondTap = false
    private var grabbingCloth = false
    private var lastPinchDist = 0f
    private var lastMidX = 0f
    private var lastMidY = 0f
    private var activePointers = 0

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    fun onPause() {
        externallyPaused = true
        renderThread?.setPaused(true)
    }

    fun onResume() {
        externallyPaused = false
        renderThread?.setPaused(false)
    }

    fun captureSnapshot(onCaptured: (android.graphics.Bitmap) -> Unit) {
        renderer?.requestSnapshot(onCaptured)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        stopRenderThread()
        val startW = width.coerceAtLeast(1)
        val startH = height.coerceAtLeast(1)
        // Defer EGL context creation and GLSL compilation until after HWUI commits the first
        // window sync frame so WMS/VRI SurfaceSyncGroup never stalls during Activity launch.
        val runnable = Runnable {
            pendingStartRunnable = null
            if (!isAvailable || surfaceTexture !== surface) return@Runnable
            val r = CharacterGlRenderer(scene, onStatsUpdate)
            renderer = r
            val liveW = this@CharacterGlSurfaceView.width.takeIf { it > 0 } ?: startW
            val liveH = this@CharacterGlSurfaceView.height.takeIf { it > 0 } ?: startH
            val t = GlRenderThread(surface, liveW, liveH, r, scene)
            t.setPaused(externallyPaused)
            renderThread = t
            t.start()
        }
        pendingStartRunnable = runnable
        postOnAnimation(runnable)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.onWindowResize(width.coerceAtLeast(1), height.coerceAtLeast(1))
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stopRenderThread()
        return true
    }

    override fun onDetachedFromWindow() {
        stopRenderThread()
        super.onDetachedFromWindow()
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun stopRenderThread() {
        pendingStartRunnable?.let {
            removeCallbacks(it)
            pendingStartRunnable = null
        }
        val t = renderThread
        val r = renderer
        renderThread = null
        renderer = null
        if (t != null) {
            // Signal exit without stalling the UI thread past SurfaceSyncGroup's 1000ms budget;
            // the GL thread releases EGL and renderer resources inside its finally block.
            t.requestExitAsync()
        } else {
            r?.release()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        val aspect = w / h

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointers = 1
                lastX0 = event.x
                lastY0 = event.y
                downX0 = event.x
                downY0 = event.y
                draggedBeyondTap = false
                grabbingCloth = false
                if (scene.interactionMode == ClothInteractionMode.GRAB) {
                    val ndcX = (event.x / w) * 2f - 1f
                    val ndcY = -((event.y / h) * 2f - 1f)
                    grabbingCloth = scene.onClothTouchDown(ndcX, ndcY, aspect)
                }
                updateTouchGaze(event.x, event.y, w, h, true)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (grabbingCloth) {
                    scene.onClothTouchUp()
                    grabbingCloth = false
                }
                draggedBeyondTap = true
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
                    if (!draggedBeyondTap && hypot((event.x - downX0).toDouble(), (event.y - downY0).toDouble()) > 10.0) {
                        draggedBeyondTap = true
                    }
                    if (grabbingCloth) {
                        val ndcX = (event.x / w) * 2f - 1f
                        val ndcY = -((event.y / h) * 2f - 1f)
                        scene.onClothTouchMove(ndcX, ndcY, aspect)
                    } else {
                        scene.camera.orbit(-dx * 0.008f, dy * 0.008f)
                    }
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
                if (grabbingCloth) {
                    scene.onClothTouchUp()
                    grabbingCloth = false
                } else if (
                    event.actionMasked == MotionEvent.ACTION_UP &&
                    !draggedBeyondTap
                ) {
                    val ndcX = (event.x / w) * 2f - 1f
                    val ndcY = -((event.y / h) * 2f - 1f)
                    if (scene.interactionMode == ClothInteractionMode.PIN) {
                        if (scene.onClothPinTap(ndcX, ndcY, aspect) != null) {
                            onStatsUpdate?.invoke()
                        }
                    } else if (scene.interactionMode == ClothInteractionMode.ORBIT) {
                        val picked = scene.pickWornGarmentAtNdc(ndcX, ndcY, aspect)
                        onGarmentPicked?.invoke(picked)
                    }
                }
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

    private class GlRenderThread(
        private val surfaceTexture: SurfaceTexture,
        initialWidth: Int,
        initialHeight: Int,
        private val renderer: CharacterGlRenderer,
        private val scene: CharacterScene
    ) : Thread("CC3D-GLThread") {
        private val released = AtomicBoolean(false)

        private val lock = ReentrantLock()
        private val condition = lock.newCondition()

        private var paused = false
        private var shouldExit = false
        private var exited = false
        private var pendingWidth = initialWidth
        private var pendingHeight = initialHeight
        private var sizeChanged = true

        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        fun setPaused(pause: Boolean) {
            lock.withLock {
                paused = pause
                condition.signalAll()
            }
        }

        fun onWindowResize(w: Int, h: Int) {
            lock.withLock {
                pendingWidth = w
                pendingHeight = h
                sizeChanged = true
                condition.signalAll()
            }
        }

        fun requestExitAsync() {
            lock.withLock {
                shouldExit = true
                condition.signalAll()
            }
        }

        override fun run() {
            try {
                // Keep cold-start EGL init and shader compilation below UI/HWUI priority.
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                if (!initEgl()) return
                renderer.onSurfaceCreated(null, null)
                Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + 1)

                while (true) {
                    var w = 1
                    var h = 1
                    var resized = false
                    lock.withLock {
                        while (paused && !shouldExit) {
                            try {
                                condition.await()
                            } catch (_: InterruptedException) {
                                shouldExit = true
                            }
                        }
                        if (shouldExit) return
                        w = pendingWidth
                        h = pendingHeight
                        resized = sizeChanged
                        sizeChanged = false
                    }

                    val frameStartNs = System.nanoTime()
                    if (resized) {
                        renderer.onSurfaceChanged(null, w, h)
                    }
                    renderer.onDrawFrame(null)
                    if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                        val err = EGL14.eglGetError()
                        if (err == EGL14.EGL_CONTEXT_LOST) {
                            Log.w(TAG, "EGL_CONTEXT_LOST; stopping render loop")
                            break
                        }
                        try {
                            sleep(8L)
                        } catch (_: InterruptedException) {
                            break
                        }
                    } else {
                        val elapsedMs = (System.nanoTime() - frameStartNs) / 1_000_000L
                        val targetFrameMs = if (scene.ready) 15L else 33L
                        if (elapsedMs < targetFrameMs) {
                            try {
                                sleep(targetFrameMs - elapsedMs)
                            } catch (_: InterruptedException) {
                                break
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "GL render thread failure", t)
            } finally {
                if (released.compareAndSet(false, true)) {
                    renderer.release()
                }
                releaseEgl()
                lock.withLock {
                    exited = true
                    condition.signalAll()
                }
            }
        }

        private fun initEgl(): Boolean {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                Log.e(TAG, "eglGetDisplay failed")
                return false
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                Log.e(TAG, "eglInitialize failed")
                return false
            }

            val cfg = chooseConfig(eglDisplay) ?: run {
                Log.e(TAG, "No suitable EGLConfig found")
                return false
            }

            val ctxAttribs3 = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs3, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                Log.e(TAG, "eglCreateContext ES3 failed: ${EGL14.eglGetError()}")
                return false
            }

            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, cfg, surfaceTexture, surfAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                Log.e(TAG, "eglCreateWindowSurface failed: ${EGL14.eglGetError()}")
                return false
            }

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                Log.e(TAG, "eglMakeCurrent failed: ${EGL14.eglGetError()}")
                return false
            }
            EGL14.eglSwapInterval(eglDisplay, 1)
            return true
        }

        private fun chooseConfig(display: EGLDisplay): EGLConfig? {
            val attempts = listOf(
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 24,
                    EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 24,
                    EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE
                )
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            for (attribs in attempts) {
                if (EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfig, 0) &&
                    numConfig[0] > 0 && configs[0] != null
                ) {
                    return configs[0]
                }
            }
            return null
        }

        private fun releaseEgl() {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    eglSurface = EGL14.EGL_NO_SURFACE
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                    eglContext = EGL14.EGL_NO_CONTEXT
                }
                EGL14.eglTerminate(eglDisplay)
                eglDisplay = EGL14.EGL_NO_DISPLAY
            }
        }

        companion object {
            private const val TAG = "CharacterGlView"
            private const val EGL_OPENGL_ES3_BIT_KHR = 0x0040
        }
    }
}
