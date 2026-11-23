package com.example.core.simulation

import kotlin.math.hypot
import kotlin.math.sin

object ClothWind {
    const val WIND_MAX = 6f
    private val DIR = run {
        val l = hypot(hypot(0.55, 0.0), -0.83).toFloat()
        floatArrayOf(0.55f / l, 0f, -0.83f / l)
    }

    fun windVelocity(strength: Float, time: Float): FloatArray {
        if (strength <= 0f) return floatArrayOf(0f, 0f, 0f)
        val gust = 0.75 + 0.18 * sin(time * 1.7) + 0.12 * sin(time * 4.3 + 1.3) + 0.06 * sin(time * 9.1 + 0.4)
        val v = (strength * WIND_MAX * gust).toFloat()
        val swirl = (0.15 * sin(time * 0.9 + 2.1)).toFloat()
        return floatArrayOf(
            v * (DIR[0] + swirl * DIR[2]),
            0.05f * v * sin((time * 2.3).toDouble()).toFloat(),
            v * (DIR[2] - swirl * DIR[0])
        )
    }
}
