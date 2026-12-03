package com.example.core.math

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object QMath {
    const val DEGF: Float = (PI / 180.0).toFloat()

    // ---- 3D Vector Operations ----

    fun vAdd(a: FloatArray, b: FloatArray): FloatArray =
        floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])

    fun vSub(a: FloatArray, b: FloatArray): FloatArray =
        floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])

    fun vScale(a: FloatArray, s: Float): FloatArray =
        floatArrayOf(a[0] * s, a[1] * s, a[2] * s)

    fun vDot(a: FloatArray, b: FloatArray): Float =
        a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    fun vCross(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    )

    fun vLen(a: FloatArray): Float =
        hypot(hypot(a[0].toDouble(), a[1].toDouble()), a[2].toDouble()).toFloat()

    fun vNorm(a: FloatArray): FloatArray {
        val l = vLen(a)
        return if (l > 1e-12f) floatArrayOf(a[0] / l, a[1] / l, a[2] / l) else floatArrayOf(0f, 0f, 0f)
    }

    fun vLerp(a: FloatArray, b: FloatArray, t: Float): FloatArray = floatArrayOf(
        a[0] + (b[0] - a[0]) * t,
        a[1] + (b[1] - a[1]) * t,
        a[2] + (b[2] - a[2]) * t
    )

    // ---- Quaternion Operations ([x, y, z, w]) ----

    fun qIdentity(): FloatArray = floatArrayOf(0f, 0f, 0f, 1f)

    fun qNormalize(q: FloatArray): FloatArray {
        val l = sqrt((q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]).toDouble()).toFloat()
        return if (l > 1e-12f) floatArrayOf(q[0] / l, q[1] / l, q[2] / l, q[3] / l) else qIdentity()
    }

    fun qConj(q: FloatArray): FloatArray = floatArrayOf(-q[0], -q[1], -q[2], q[3])

    fun qMul(a: FloatArray, b: FloatArray): FloatArray {
        val ax = a[0]; val ay = a[1]; val az = a[2]; val aw = a[3]
        val bx = b[0]; val by = b[1]; val bz = b[2]; val bw = b[3]
        return floatArrayOf(
            aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz
        )
    }

    fun qAxisAngle(axis: FloatArray, angle: Float): FloatArray {
        val n = vNorm(axis)
        val half = angle * 0.5
        val s = sin(half).toFloat()
        val c = cos(half).toFloat()
        return qNormalize(floatArrayOf(n[0] * s, n[1] * s, n[2] * s, c))
    }

    fun qFromTo(uIn: FloatArray, vIn: FloatArray): FloatArray {
        val u = vNorm(uIn)
        val v = vNorm(vIn)
        val d = vDot(u, v).coerceIn(-1f, 1f)
        if (d > 1f - 1e-6f) return qIdentity()
        if (d < -1f + 1e-6f) {
            var ortho = vCross(floatArrayOf(1f, 0f, 0f), u)
            if (vLen(ortho) < 1e-4f) ortho = vCross(floatArrayOf(0f, 1f, 0f), u)
            val ax = vNorm(ortho)
            return floatArrayOf(ax[0], ax[1], ax[2], 0f)
        }
        val c = vCross(u, v)
        return qNormalize(floatArrayOf(c[0], c[1], c[2], 1f + d))
    }

    fun qRotate(q: FloatArray, v: FloatArray): FloatArray {
        val qx = q[0]; val qy = q[1]; val qz = q[2]; val qw = q[3]
        val vx = v[0]; val vy = v[1]; val vz = v[2]
        val cx = qy * vz - qz * vy
        val cy = qz * vx - qx * vz
        val cz = qx * vy - qy * vx
        val dx = qy * cz - qz * cy
        val dy = qz * cx - qx * cz
        val dz = qx * cy - qy * cx
        return floatArrayOf(
            vx + 2f * (qw * cx + dx),
            vy + 2f * (qw * cy + dy),
            vz + 2f * (qw * cz + dz)
        )
    }

    fun qSlerp(a: FloatArray, bIn: FloatArray, t: Float): FloatArray {
        var bx = bIn[0]; var by = bIn[1]; var bz = bIn[2]; var bw = bIn[3]
        var dot = a[0] * bx + a[1] * by + a[2] * bz + a[3] * bw
        if (dot < 0f) {
            dot = -dot
            bx = -bx; by = -by; bz = -bz; bw = -bw
        }
        if (dot > 0.9995f) {
            return qNormalize(
                floatArrayOf(
                    a[0] + (bx - a[0]) * t,
                    a[1] + (by - a[1]) * t,
                    a[2] + (bz - a[2]) * t,
                    a[3] + (bw - a[3]) * t
                )
            )
        }
        val theta0 = acos(dot.coerceIn(-1f, 1f).toDouble())
        val sinTheta0 = sin(theta0)
        val theta = theta0 * t
        val sinTheta = sin(theta)
        val s1 = (sinTheta / sinTheta0).toFloat()
        val s0 = (cos(theta) - dot * s1).toFloat()
        return qNormalize(
            floatArrayOf(
                s0 * a[0] + s1 * bx,
                s0 * a[1] + s1 * by,
                s0 * a[2] + s1 * bz,
                s0 * a[3] + s1 * bw
            )
        )
    }

    fun qToLocal(restLocal: FloatArray, restWorld: FloatArray, worldDelta: FloatArray): FloatArray =
        qMul(restLocal, qMul(qConj(restWorld), qMul(worldDelta, restWorld)))

    // ---- 4x4 Column-Major Matrix Operations ----

    fun mat4Identity(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    fun mat4Translation(x: Float, y: Float, z: Float, out: FloatArray = FloatArray(16)): FloatArray {
        out.fill(0f)
        out[0] = 1f; out[5] = 1f; out[10] = 1f; out[15] = 1f
        out[12] = x; out[13] = y; out[14] = z
        return out
    }

    fun mat4FromTrs(t: FloatArray, q: FloatArray, s: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        val x = q[0]; val y = q[1]; val z = q[2]; val w = q[3]
        val x2 = x + x; val y2 = y + y; val z2 = z + z
        val xx = x * x2; val xy = x * y2; val xz = x * z2
        val yy = y * y2; val yz = y * z2; val zz = z * z2
        val wx = w * x2; val wy = w * y2; val wz = w * z2
        val sx = s[0]; val sy = s[1]; val sz = s[2]

        out[0] = (1f - (yy + zz)) * sx
        out[1] = (xy + wz) * sx
        out[2] = (xz - wy) * sx
        out[3] = 0f

        out[4] = (xy - wz) * sy
        out[5] = (1f - (xx + zz)) * sy
        out[6] = (yz + wx) * sy
        out[7] = 0f

        out[8] = (xz + wy) * sz
        out[9] = (yz - wx) * sz
        out[10] = (1f - (xx + yy)) * sz
        out[11] = 0f

        out[12] = t[0]
        out[13] = t[1]
        out[14] = t[2]
        out[15] = 1f
        return out
    }

    fun mat4DecomposeTrs(m: FloatArray): Triple<FloatArray, FloatArray, FloatArray> {
        val t = floatArrayOf(m[12], m[13], m[14])
        var sx = hypot(hypot(m[0].toDouble(), m[1].toDouble()), m[2].toDouble()).toFloat()
        val sy = hypot(hypot(m[4].toDouble(), m[5].toDouble()), m[6].toDouble()).toFloat()
        val sz = hypot(hypot(m[8].toDouble(), m[9].toDouble()), m[10].toDouble()).toFloat()

        val det = m[0] * (m[5] * m[10] - m[6] * m[9]) -
            m[4] * (m[1] * m[10] - m[2] * m[9]) +
            m[8] * (m[1] * m[6] - m[2] * m[5])
        if (det < 0f) sx = -sx

        val q = mat3ToQuat(
            if (sx != 0f) m[0] / sx else 1f, if (sx != 0f) m[1] / sx else 0f, if (sx != 0f) m[2] / sx else 0f,
            if (sy != 0f) m[4] / sy else 0f, if (sy != 0f) m[5] / sy else 1f, if (sy != 0f) m[6] / sy else 0f,
            if (sz != 0f) m[8] / sz else 0f, if (sz != 0f) m[9] / sz else 0f, if (sz != 0f) m[10] / sz else 1f
        )
        return Triple(t, q, floatArrayOf(sx, sy, sz))
    }

    fun mat4GetRotation(m: FloatArray): FloatArray {
        var sx = hypot(hypot(m[0].toDouble(), m[1].toDouble()), m[2].toDouble()).toFloat()
        val sy = hypot(hypot(m[4].toDouble(), m[5].toDouble()), m[6].toDouble()).toFloat()
        val sz = hypot(hypot(m[8].toDouble(), m[9].toDouble()), m[10].toDouble()).toFloat()
        val det = m[0] * (m[5] * m[10] - m[6] * m[9]) -
            m[4] * (m[1] * m[10] - m[2] * m[9]) +
            m[8] * (m[1] * m[6] - m[2] * m[5])
        if (det < 0f) sx = -sx
        return mat3ToQuat(
            if (sx > 1e-8f || sx < -1e-8f) m[0] / sx else 1f,
            if (sx > 1e-8f || sx < -1e-8f) m[1] / sx else 0f,
            if (sx > 1e-8f || sx < -1e-8f) m[2] / sx else 0f,
            if (sy > 1e-8f) m[4] / sy else 0f,
            if (sy > 1e-8f) m[5] / sy else 1f,
            if (sy > 1e-8f) m[6] / sy else 0f,
            if (sz > 1e-8f) m[8] / sz else 0f,
            if (sz > 1e-8f) m[9] / sz else 0f,
            if (sz > 1e-8f) m[10] / sz else 1f
        )
    }

    private fun mat3ToQuat(
        m00: Float, m10: Float, m20: Float,
        m01: Float, m11: Float, m21: Float,
        m02: Float, m12: Float, m22: Float
    ): FloatArray {
        val trace = m00 + m11 + m22
        val q = FloatArray(4)
        if (trace > 0f) {
            val s = 0.5f / sqrt(max(1e-12f, trace + 1f).toDouble()).toFloat()
            q[3] = 0.25f / s
            q[0] = (m21 - m12) * s
            q[1] = (m02 - m20) * s
            q[2] = (m10 - m01) * s
        } else if (m00 > m11 && m00 > m22) {
            val s = 2f * sqrt(max(1e-12f, 1f + m00 - m11 - m22).toDouble()).toFloat()
            q[3] = (m21 - m12) / s
            q[0] = 0.25f * s
            q[1] = (m01 + m10) / s
            q[2] = (m02 + m20) / s
        } else if (m11 > m22) {
            val s = 2f * sqrt(max(1e-12f, 1f + m11 - m00 - m22).toDouble()).toFloat()
            q[3] = (m02 - m20) / s
            q[0] = (m01 + m10) / s
            q[1] = 0.25f * s
            q[2] = (m12 + m21) / s
        } else {
            val s = 2f * sqrt(max(1e-12f, 1f + m22 - m00 - m11).toDouble()).toFloat()
            q[3] = (m10 - m01) / s
            q[0] = (m02 + m20) / s
            q[1] = (m12 + m21) / s
            q[2] = 0.25f * s
        }
        return qNormalize(q)
    }

    fun mat4Mul(a: FloatArray, b: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        val a00 = a[0]; val a10 = a[1]; val a20 = a[2]; val a30 = a[3]
        val a01 = a[4]; val a11 = a[5]; val a21 = a[6]; val a31 = a[7]
        val a02 = a[8]; val a12 = a[9]; val a22 = a[10]; val a32 = a[11]
        val a03 = a[12]; val a13 = a[13]; val a23 = a[14]; val a33 = a[15]

        val b00 = b[0]; val b10 = b[1]; val b20 = b[2]; val b30 = b[3]
        val b01 = b[4]; val b11 = b[5]; val b21 = b[6]; val b31 = b[7]
        val b02 = b[8]; val b12 = b[9]; val b22 = b[10]; val b32 = b[11]
        val b03 = b[12]; val b13 = b[13]; val b23 = b[14]; val b33 = b[15]

        out[0] = a00 * b00 + a01 * b10 + a02 * b20 + a03 * b30
        out[1] = a10 * b00 + a11 * b10 + a12 * b20 + a13 * b30
        out[2] = a20 * b00 + a21 * b10 + a22 * b20 + a23 * b30
        out[3] = a30 * b00 + a31 * b10 + a32 * b20 + a33 * b30

        out[4] = a00 * b01 + a01 * b11 + a02 * b21 + a03 * b31
        out[5] = a10 * b01 + a11 * b11 + a12 * b21 + a13 * b31
        out[6] = a20 * b01 + a21 * b11 + a22 * b21 + a23 * b31
        out[7] = a30 * b01 + a31 * b11 + a32 * b21 + a33 * b31

        out[8] = a00 * b02 + a01 * b12 + a02 * b22 + a03 * b32
        out[9] = a10 * b02 + a11 * b12 + a12 * b22 + a13 * b32
        out[10] = a20 * b02 + a21 * b12 + a22 * b22 + a23 * b32
        out[11] = a30 * b02 + a31 * b12 + a32 * b22 + a33 * b32

        out[12] = a00 * b03 + a01 * b13 + a02 * b23 + a03 * b33
        out[13] = a10 * b03 + a11 * b13 + a12 * b23 + a13 * b33
        out[14] = a20 * b03 + a21 * b13 + a22 * b23 + a23 * b33
        out[15] = a30 * b03 + a31 * b13 + a32 * b23 + a33 * b33
        return out
    }

    fun mat4Invert(m: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        val m00 = m[0]; val m10 = m[1]; val m20 = m[2]; val m30 = m[3]
        val m01 = m[4]; val m11 = m[5]; val m21 = m[6]; val m31 = m[7]
        val m02 = m[8]; val m12 = m[9]; val m22 = m[10]; val m32 = m[11]
        val m03 = m[12]; val m13 = m[13]; val m23 = m[14]; val m33 = m[15]

        val n11 = m11 * m22 * m33 - m11 * m32 * m23 - m12 * m21 * m33 + m12 * m31 * m23 + m13 * m21 * m32 - m13 * m31 * m22
        val n21 = -m10 * m22 * m33 + m10 * m32 * m23 + m12 * m20 * m33 - m12 * m30 * m23 - m13 * m20 * m32 + m13 * m30 * m22
        val n31 = m10 * m21 * m33 - m10 * m31 * m23 - m11 * m20 * m33 + m11 * m30 * m23 + m13 * m20 * m31 - m13 * m30 * m21
        val n41 = -m10 * m21 * m32 + m10 * m31 * m22 + m11 * m20 * m32 - m11 * m30 * m22 - m12 * m20 * m31 + m12 * m30 * m21

        val det = m00 * n11 + m01 * n21 + m02 * n31 + m03 * n41
        if (kotlin.math.abs(det) < 1e-18f) {
            out.fill(0f)
            out[0] = 1f; out[5] = 1f; out[10] = 1f; out[15] = 1f
            return out
        }
        val invDet = 1f / det

        val n12 = -m01 * m22 * m33 + m01 * m32 * m23 + m02 * m21 * m33 - m02 * m31 * m23 - m03 * m21 * m32 + m03 * m31 * m22
        val n13 = m01 * m12 * m33 - m01 * m32 * m13 - m02 * m11 * m33 + m02 * m31 * m13 + m03 * m11 * m32 - m03 * m31 * m12
        val n14 = -m01 * m12 * m23 + m01 * m22 * m13 + m02 * m11 * m23 - m02 * m21 * m13 - m03 * m11 * m22 + m03 * m21 * m12

        val n22 = m00 * m22 * m33 - m00 * m32 * m23 - m02 * m20 * m33 + m02 * m30 * m23 + m03 * m20 * m32 - m03 * m30 * m22
        val n23 = -m00 * m12 * m33 + m00 * m32 * m13 + m02 * m10 * m33 - m02 * m30 * m13 - m03 * m10 * m32 + m03 * m30 * m12
        val n24 = m00 * m12 * m23 - m00 * m22 * m13 - m02 * m10 * m23 + m02 * m20 * m13 + m03 * m10 * m22 - m03 * m20 * m12

        val n32 = -m00 * m21 * m33 + m00 * m31 * m23 + m01 * m20 * m33 - m01 * m30 * m23 - m03 * m20 * m31 + m03 * m30 * m21
        val n33 = m00 * m11 * m33 - m00 * m31 * m13 - m01 * m10 * m33 + m01 * m30 * m13 + m03 * m10 * m31 - m03 * m30 * m11
        val n34 = -m00 * m11 * m23 + m00 * m21 * m13 + m01 * m10 * m23 - m01 * m20 * m13 - m03 * m10 * m21 + m03 * m20 * m11

        val n42 = m00 * m21 * m32 - m00 * m31 * m22 - m01 * m20 * m32 + m01 * m30 * m22 + m02 * m20 * m31 - m02 * m30 * m21
        val n43 = -m00 * m11 * m32 + m00 * m31 * m12 + m01 * m10 * m32 - m01 * m30 * m12 - m02 * m10 * m31 + m02 * m30 * m11
        val n44 = m00 * m11 * m22 - m00 * m21 * m12 - m01 * m10 * m22 + m01 * m20 * m12 + m02 * m10 * m21 - m02 * m20 * m11

        out[0] = n11 * invDet; out[1] = n21 * invDet; out[2] = n31 * invDet; out[3] = n41 * invDet
        out[4] = n12 * invDet; out[5] = n22 * invDet; out[6] = n32 * invDet; out[7] = n42 * invDet
        out[8] = n13 * invDet; out[9] = n23 * invDet; out[10] = n33 * invDet; out[11] = n43 * invDet
        out[12] = n14 * invDet; out[13] = n24 * invDet; out[14] = n34 * invDet; out[15] = n44 * invDet
        return out
    }

    fun mat4TransformPoint(m: FloatArray, p: FloatArray): FloatArray {
        val x = p[0]; val y = p[1]; val z = p[2]
        return floatArrayOf(
            m[0] * x + m[4] * y + m[8] * z + m[12],
            m[1] * x + m[5] * y + m[9] * z + m[13],
            m[2] * x + m[6] * y + m[10] * z + m[14]
        )
    }

    fun mat4LookAt(eye: FloatArray, target: FloatArray, up: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        val f = vNorm(vSub(target, eye))
        var r = vCross(f, up)
        if (vLen(r) < 1e-6f) r = floatArrayOf(1f, 0f, 0f) else r = vNorm(r)
        val u = vCross(r, f)

        out[0] = r[0]; out[1] = u[0]; out[2] = -f[0]; out[3] = 0f
        out[4] = r[1]; out[5] = u[1]; out[6] = -f[1]; out[7] = 0f
        out[8] = r[2]; out[9] = u[2]; out[10] = -f[2]; out[11] = 0f
        out[12] = -vDot(r, eye)
        out[13] = -vDot(u, eye)
        out[14] = vDot(f, eye)
        out[15] = 1f
        return out
    }

    fun mat4Perspective(fovDeg: Float, aspect: Float, near: Float, far: Float, out: FloatArray = FloatArray(16)): FloatArray {
        val f = (1.0 / tan((fovDeg * PI / 180.0) * 0.5)).toFloat()
        val nf = 1f / (near - far)
        out.fill(0f)
        out[0] = f / aspect
        out[5] = f
        out[10] = (far + near) * nf
        out[11] = -1f
        out[14] = (2f * far * near) * nf
        return out
    }
}
