package com.auradrape.tryon.ui.threed

import com.auradrape.tryon.domain.AvatarMeasurements
import com.auradrape.tryon.domain.AvatarPose
import com.auradrape.tryon.domain.GarmentCategory
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class MeshBuffers(
    val vertices: FloatArray, // interleaved: x, y, z, nx, ny, nz, u, v (8 floats per vertex)
    val indices: ShortArray
)

object HumanoidMeshBuilder {

    const val STRIDE_FLOATS = 8

    private data class RingSpec(
        val y: Float,
        val rx: Float,
        val rz: Float,
        val cx: Float = 0f,
        val cz: Float = 0f
    )

    fun buildPedestal(radius: Float = 0.68f, height: Float = 0.055f, segs: Int = 40): MeshBuffers {
        val rings = listOf(
            RingSpec(-0.98f, 0.01f, 0.01f),
            RingSpec(-0.98f, radius * 0.96f, radius * 0.96f),
            RingSpec(-0.98f + height * 0.7f, radius, radius),
            RingSpec(-0.98f + height, radius * 0.94f, radius * 0.94f),
            RingSpec(-0.98f + height, 0.01f, 0.01f)
        )
        return loftRings(rings, segs)
    }

    fun buildHumanoidBody(m: AvatarMeasurements): MeshBuffers {
        val heightScale = (m.heightCm / 168f).coerceIn(0.88f, 1.14f)
        val hipShift = when (m.pose) {
            AvatarPose.HIP_TILT -> 0.035f
            AvatarPose.RUNWAY -> 0.018f
            AvatarPose.RELAXED -> 0f
        }
        val shoulderTilt = -hipShift * 0.6f

        val bustRx = 0.168f * m.bustScale
        val bustRz = 0.125f * m.bustScale
        val waistRx = 0.128f * m.waistScale
        val waistRz = 0.095f * m.waistScale
        val hipRx = 0.184f * m.hipScale
        val hipRz = 0.132f * m.hipScale
        val shRx = 0.195f * m.shoulderScale

        // Trunk + neck + head + sculpted minimal swimsuit core
        val trunk = loftRings(
            listOf(
                RingSpec(-0.18f * heightScale, hipRx * 0.62f, hipRz * 0.65f, hipShift),
                RingSpec(-0.08f * heightScale, hipRx, hipRz, hipShift),
                RingSpec(0.02f * heightScale, hipRx * 0.95f, hipRz * 0.95f, hipShift * 0.8f),
                RingSpec(0.14f * heightScale, waistRx, waistRz, hipShift * 0.4f),
                RingSpec(0.24f * heightScale, waistRx * 1.06f, waistRz * 1.04f, shoulderTilt * 0.2f),
                RingSpec(0.35f * heightScale, bustRx, bustRz, shoulderTilt * 0.5f, 0.014f),
                RingSpec(0.47f * heightScale, shRx, 0.105f, shoulderTilt, 0f),
                RingSpec(0.54f * heightScale, 0.068f, 0.064f, shoulderTilt * 0.6f, 0.004f),
                RingSpec(0.63f * heightScale, 0.056f, 0.056f, shoulderTilt * 0.4f, 0.006f),
                RingSpec(0.67f * heightScale, 0.088f, 0.098f, shoulderTilt * 0.3f, 0.010f),
                RingSpec(0.76f * heightScale, 0.096f, 0.108f, shoulderTilt * 0.3f, 0.012f),
                RingSpec(0.84f * heightScale, 0.084f, 0.096f, shoulderTilt * 0.3f, 0.006f),
                RingSpec(0.89f * heightScale, 0.025f, 0.028f, shoulderTilt * 0.3f, 0.0f)
            ),
            segs = 28
        )

        val armAngle = when (m.pose) {
            AvatarPose.RELAXED -> 0.18f
            AvatarPose.RUNWAY -> 0.24f
            AvatarPose.HIP_TILT -> 0.28f
        }
        val leftArm = buildLimb(
            startX = -shRx + shoulderTilt - 0.01f,
            startY = 0.46f * heightScale,
            startZ = 0f,
            elbowX = -shRx - 0.065f * armAngle * 2f + shoulderTilt,
            elbowY = 0.23f * heightScale,
            elbowZ = -0.015f,
            endX = if (m.pose == AvatarPose.HIP_TILT) -hipRx - 0.025f else -shRx - 0.095f,
            endY = 0.01f * heightScale,
            endZ = 0.035f,
            rTop = 0.048f * m.shoulderScale.coerceAtLeast(0.85f),
            rMid = 0.039f,
            rEnd = 0.026f,
            segs = 14
        )
        val rightArm = buildLimb(
            startX = shRx + shoulderTilt + 0.01f,
            startY = 0.46f * heightScale,
            startZ = 0f,
            elbowX = shRx + 0.075f * armAngle * 2f + shoulderTilt,
            elbowY = 0.23f * heightScale,
            elbowZ = -0.01f,
            endX = shRx + 0.09f,
            endY = 0.00f * heightScale,
            endZ = 0.035f,
            rTop = 0.048f * m.shoulderScale.coerceAtLeast(0.85f),
            rMid = 0.039f,
            rEnd = 0.026f,
            segs = 14
        )

        val legSpread = if (m.pose == AvatarPose.RUNWAY) 0.065f else 0.095f
        val leftLeg = buildLimb(
            startX = -hipRx * 0.48f + hipShift,
            startY = -0.10f * heightScale,
            startZ = 0f,
            elbowX = -legSpread * 0.92f + hipShift * 0.4f,
            elbowY = -0.50f * heightScale,
            elbowZ = 0.01f,
            endX = -legSpread,
            endY = -0.92f,
            endZ = if (m.pose == AvatarPose.RUNWAY) 0.03f else 0f,
            rTop = 0.076f * m.hipScale.coerceIn(0.88f, 1.18f),
            rMid = 0.052f,
            rEnd = 0.036f,
            segs = 16
        )
        val rightLeg = buildLimb(
            startX = hipRx * 0.48f + hipShift,
            startY = -0.10f * heightScale,
            startZ = 0f,
            elbowX = legSpread * 0.95f + hipShift * 0.4f,
            elbowY = -0.50f * heightScale,
            elbowZ = -0.01f,
            endX = legSpread,
            endY = -0.92f,
            endZ = if (m.pose == AvatarPose.RUNWAY) -0.03f else 0f,
            rTop = 0.076f * m.hipScale.coerceIn(0.88f, 1.18f),
            rMid = 0.052f,
            rEnd = 0.036f,
            segs = 16
        )

        return mergeMeshes(listOf(trunk, leftArm, rightArm, leftLeg, rightLeg))
    }

    /**
     * Builds a 3D contoured cloth garment shell fitted closely around the humanoid body rings,
     * with cylindrical wrap UVs so snapped shopping dress textures drape cleanly in 360 degrees.
     */
    fun buildDrapedGarmentShell(
        m: AvatarMeasurements,
        category: GarmentCategory,
        waistTaper: Float = 0.80f,
        hemFlare: Float = 1.24f
    ): MeshBuffers {
        val heightScale = (m.heightCm / 168f).coerceIn(0.88f, 1.14f)
        val hipShift = when (m.pose) {
            AvatarPose.HIP_TILT -> 0.035f
            AvatarPose.RUNWAY -> 0.018f
            AvatarPose.RELAXED -> 0f
        }
        val shoulderTilt = -hipShift * 0.6f

        val shRx = (0.195f * m.shoulderScale) + 0.022f
        val bustRx = (0.168f * m.bustScale) + 0.024f
        val bustRz = (0.125f * m.bustScale) + 0.024f
        val waistRx = (0.128f * m.waistScale * waistTaper.coerceIn(0.75f, 1.08f)) + 0.024f
        val waistRz = (0.095f * m.waistScale) + 0.024f
        val hipRx = (0.184f * m.hipScale) + 0.032f
        val hipRz = (0.132f * m.hipScale) + 0.034f

        val topY = 0.485f * heightScale
        val chestY = 0.35f * heightScale
        val waistY = 0.14f * heightScale
        val hipY = -0.08f * heightScale
        val hemY = when (category) {
            GarmentCategory.TOP_BLOUSE -> -0.02f * heightScale
            GarmentCategory.OUTERWEAR -> -0.18f * heightScale
            GarmentCategory.CO_ORD -> -0.32f * heightScale
            GarmentCategory.FULL_DRESS -> -0.44f * heightScale
            GarmentCategory.GOWN_MAXI -> -0.82f * heightScale
        }

        val flareScale = when (category) {
            GarmentCategory.TOP_BLOUSE -> 1.02f
            GarmentCategory.OUTERWEAR -> 1.08f
            GarmentCategory.GOWN_MAXI -> hemFlare.coerceIn(1.12f, 1.56f)
            else -> hemFlare.coerceIn(1.04f, 1.42f)
        }

        val rawRings = listOf(
            RingSpec(topY, shRx * 0.88f, 0.118f, shoulderTilt, 0.002f),
            RingSpec(chestY, bustRx, bustRz, shoulderTilt * 0.5f, 0.014f),
            RingSpec(waistY, waistRx, waistRz, hipShift * 0.45f, 0.006f),
            RingSpec(hipY, hipRx, hipRz, hipShift, 0.004f),
            RingSpec((hipY + hemY) * 0.5f, hipRx * ((1f + flareScale) * 0.5f), hipRz * ((1f + flareScale) * 0.5f), hipShift * 0.6f, 0f),
            RingSpec(hemY, hipRx * flareScale, hipRz * flareScale * 1.05f, hipShift * 0.3f, 0f)
        )

        val segs = 36
        val rows = rawRings.size
        val vertsPerRing = segs + 1
        val verts = FloatArray(rows * vertsPerRing * STRIDE_FLOATS)
        val indices = ArrayList<Short>()

        for (r in 0 until rows) {
            val ring = rawRings[r]
            val vTex = r.toFloat() / (rows - 1).toFloat()
            val pleatWeight = ((vTex - 0.35f) / 0.65f).coerceIn(0f, 1f)

            for (s in 0..segs) {
                val theta = (s.toFloat() / segs.toFloat()) * 2.0 * PI
                // Pleat ripples intensify gracefully along skirt bottom
                val pleat = 1f + pleatWeight * 0.045f * cos(theta * 10.0).toFloat()
                val cosT = cos(theta).toFloat()
                val sinT = sin(theta).toFloat()

                val px = ring.cx + cosT * ring.rx * pleat
                val pz = ring.cz + sinT * ring.rz * pleat
                val py = ring.y

                // Outward normal
                val nxRaw = cosT / ring.rx.coerceAtLeast(0.05f)
                val nzRaw = sinT / ring.rz.coerceAtLeast(0.05f)
                val nLen = sqrt(nxRaw * nxRaw + nzRaw * nzRaw).coerceAtLeast(0.001f)
                val nx = nxRaw / nLen
                val nz = nzRaw / nLen

                // Un-mirrored continuous cylindrical wrap UVs (-X = 0.06, +Z front = 0.50, +X = 0.94)
                val uTex = 0.06f + ((1f + cosT) * 0.5f) * 0.88f

                val base = (r * vertsPerRing + s) * STRIDE_FLOATS
                verts[base] = px
                verts[base + 1] = py
                verts[base + 2] = pz
                verts[base + 3] = nx
                verts[base + 4] = 0.08f
                verts[base + 5] = nz
                verts[base + 6] = uTex
                verts[base + 7] = vTex
            }
        }

        for (r in 0 until rows - 1) {
            for (s in 0 until segs) {
                val a = (r * vertsPerRing + s).toShort()
                val b = ((r + 1) * vertsPerRing + s).toShort()
                val c = ((r + 1) * vertsPerRing + (s + 1)).toShort()
                val d = (r * vertsPerRing + (s + 1)).toShort()
                indices.add(a); indices.add(b); indices.add(d)
                indices.add(d); indices.add(b); indices.add(c)
            }
        }
        return MeshBuffers(verts, indices.toShortArray())
    }

    private fun buildLimb(
        startX: Float, startY: Float, startZ: Float,
        elbowX: Float, elbowY: Float, elbowZ: Float,
        endX: Float, endY: Float, endZ: Float,
        rTop: Float, rMid: Float, rEnd: Float,
        segs: Int
    ): MeshBuffers = loftRings(
        listOf(
            RingSpec(startY, rTop, rTop, startX, startZ),
            RingSpec((startY + elbowY) * 0.5f, (rTop + rMid) * 0.5f, (rTop + rMid) * 0.5f, (startX + elbowX) * 0.5f, (startZ + elbowZ) * 0.5f),
            RingSpec(elbowY, rMid, rMid, elbowX, elbowZ),
            RingSpec((elbowY + endY) * 0.5f, (rMid + rEnd) * 0.5f, (rMid + rEnd) * 0.5f, (elbowX + endX) * 0.5f, (elbowZ + endZ) * 0.5f),
            RingSpec(endY, rEnd, rEnd, endX, endZ),
            RingSpec(endY - 0.02f, rEnd * 0.45f, rEnd * 0.45f, endX, endZ)
        ),
        segs = segs
    )

    private fun loftRings(rings: List<RingSpec>, segs: Int): MeshBuffers {
        val rows = rings.size
        val vertsPerRing = segs + 1
        val verts = FloatArray(rows * vertsPerRing * STRIDE_FLOATS)
        val indices = ArrayList<Short>()

        for (r in 0 until rows) {
            val ring = rings[r]
            val vTex = r.toFloat() / (rows - 1).coerceAtLeast(1)
            val prevY = rings[(r - 1).coerceAtLeast(0)].y
            val nextY = rings[(r + 1).coerceAtMost(rows - 1)].y
            val prevR = rings[(r - 1).coerceAtLeast(0)].rx
            val nextR = rings[(r + 1).coerceAtMost(rows - 1)].rx
            val dy = (nextY - prevY).coerceAtLeast(0.01f)
            val slopeNy = -(nextR - prevR) / dy

            for (s in 0..segs) {
                val theta = (s.toFloat() / segs.toFloat()) * 2.0 * PI
                val cosT = cos(theta).toFloat()
                val sinT = sin(theta).toFloat()

                val px = ring.cx + cosT * ring.rx
                val pz = ring.cz + sinT * ring.rz
                val nxRaw = cosT
                val nzRaw = sinT
                val nyRaw = slopeNy.coerceIn(-0.6f, 0.6f)
                val nLen = sqrt(nxRaw * nxRaw + nyRaw * nyRaw + nzRaw * nzRaw).coerceAtLeast(0.001f)

                val base = (r * vertsPerRing + s) * STRIDE_FLOATS
                verts[base] = px
                verts[base + 1] = ring.y
                verts[base + 2] = pz
                verts[base + 3] = nxRaw / nLen
                verts[base + 4] = nyRaw / nLen
                verts[base + 5] = nzRaw / nLen
                verts[base + 6] = s.toFloat() / segs.toFloat()
                verts[base + 7] = vTex
            }
        }

        for (r in 0 until rows - 1) {
            for (s in 0 until segs) {
                val a = (r * vertsPerRing + s).toShort()
                val b = ((r + 1) * vertsPerRing + s).toShort()
                val c = ((r + 1) * vertsPerRing + (s + 1)).toShort()
                val d = (r * vertsPerRing + (s + 1)).toShort()
                indices.add(a); indices.add(b); indices.add(d)
                indices.add(d); indices.add(b); indices.add(c)
            }
        }
        return MeshBuffers(verts, indices.toShortArray())
    }

    private fun mergeMeshes(parts: List<MeshBuffers>): MeshBuffers {
        val totalVerts = parts.sumOf { it.vertices.size }
        val totalIndices = parts.sumOf { it.indices.size }
        val outVerts = FloatArray(totalVerts)
        val outIndices = ShortArray(totalIndices)

        var vOffFloats = 0
        var vBaseCount = 0
        var iOff = 0
        for (p in parts) {
            p.vertices.copyInto(outVerts, vOffFloats)
            for (idx in p.indices) {
                outIndices[iOff++] = (idx.toInt() + vBaseCount).toShort()
            }
            vOffFloats += p.vertices.size
            vBaseCount += p.vertices.size / STRIDE_FLOATS
        }
        return MeshBuffers(outVerts, outIndices)
    }
}
