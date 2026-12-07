package io.github.sor2171.hatsunemify.sim

import io.github.sor2171.hatsunemify.model.Preset
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Fluid particle physics simulation ported from Rust `morph_sim.rs`.
 *
 * Physics operate in a fixed logical coordinate space `[0, logicalSize)` decoupled from
 * offscreen rendering resolution, using flat SoA arrays and a zero-allocation spatial grid.
 */
class MorphSim private constructor(
    val name: String,
    val gridSize: Int,
    val logicalSize: Int,
) {
    val cellCount: Int = gridSize * gridSize
    val pixelSize: Float = logicalSize.toFloat() / gridSize.toFloat()

    val positions: FloatArray = FloatArray(cellCount * 2)
    val colors: FloatArray = FloatArray(cellCount * 4)

    var reversed: Boolean = false
        private set

    private val srcX = FloatArray(cellCount)
    private val srcY = FloatArray(cellCount)
    private val dstX = FloatArray(cellCount)
    private val dstY = FloatArray(cellCount)

    private val velX = FloatArray(cellCount)
    private val velY = FloatArray(cellCount)
    private val accX = FloatArray(cellCount)
    private val accY = FloatArray(cellCount)

    private val dstForce = FloatArray(cellCount)
    private val age = IntArray(cellCount)
    private val strokeId = IntArray(cellCount)

    private val gridHead = IntArray(cellCount)
    private val gridNext = IntArray(cellCount)

    fun setAssignments(assignments: IntArray) {
        require(assignments.size == cellCount) {
            "Expected $cellCount assignments, got ${assignments.size}"
        }
        for (dstIdx in 0 until cellCount) {
            val srcIdx = assignments[dstIdx]
            require(srcIdx in 0 until cellCount) {
                "Assignment index out of range at $dstIdx: $srcIdx"
            }
            val sx = (srcIdx % gridSize).toFloat()
            val sy = (srcIdx / gridSize).toFloat()
            val dx = (dstIdx % gridSize).toFloat()
            val dy = (dstIdx / gridSize).toFloat()

            srcX[srcIdx] = (sx + 0.5f) * pixelSize
            srcY[srcIdx] = (sy + 0.5f) * pixelSize
            dstX[srcIdx] = (dx + 0.5f) * pixelSize
            dstY[srcIdx] = (dy + 0.5f) * pixelSize
            velX[srcIdx] = 0.0f
            velY[srcIdx] = 0.0f
            accX[srcIdx] = 0.0f
            accY[srcIdx] = 0.0f
        }
    }

    fun update() {
        val logicalSizeF = logicalSize.toFloat()
        val maxCellF = (gridSize - 1).toFloat()
        val personalSpace = pixelSize * PERSONAL_SPACE
        val wallSpace = pixelSize * PERSONAL_SPACE * 0.5f

        // Build zero-allocation spatial grid linked lists in ascending index order
        gridHead.fill(-1)
        for (i in cellCount - 1 downTo 0) {
            val posIdx = i * 2
            val gx = floor(positions[posIdx] / pixelSize).coerceIn(0.0f, maxCellF).toInt()
            val gy = floor(positions[posIdx + 1] / pixelSize).coerceIn(0.0f, maxCellF).toInt()
            val cellIdx = gy * gridSize + gx
            gridNext[i] = gridHead[cellIdx]
            gridHead[cellIdx] = i
        }

        // Pass 1: wall boundary forces & destination spring forces
        for (i in 0 until cellCount) {
            val posIdx = i * 2
            val px = positions[posIdx]
            val py = positions[posIdx + 1]

            if (px < wallSpace) {
                accX[i] += (wallSpace - px) / wallSpace
            } else if (px > logicalSizeF - wallSpace) {
                accX[i] -= (px - (logicalSizeF - wallSpace)) / wallSpace
            }

            if (py < wallSpace) {
                accY[i] += (wallSpace - py) / wallSpace
            } else if (py > logicalSizeF - wallSpace) {
                accY[i] -= (py - (logicalSizeF - wallSpace)) / wallSpace
            }

            val elapsed = age[i].toFloat() / 60.0f
            val df = dstForce[i]
            val factor = if (df == 0.0f) {
                0.1f
            } else {
                val t = elapsed * df
                min(t * t * t, 1000.0f)
            }
            val dx = dstX[i] - px
            val dy = dstY[i] - py
            val dist = sqrt(dx * dx + dy * dy)
            accX[i] += (dx * dist * factor) / logicalSizeF
            accY[i] += (dy * dist * factor) / logicalSizeF
        }

        // Pass 2: neighbor repulsion, same-stroke attraction, and velocity alignment
        for (i in 0 until cellCount) {
            val posIdx = i * 2
            val px = positions[posIdx]
            val py = positions[posIdx + 1]
            val col = (px / pixelSize).coerceAtLeast(0.0f).toInt()
            val row = (py / pixelSize).coerceAtLeast(0.0f).toInt()

            var avgXVel = 0.0f
            var avgYVel = 0.0f
            var count = 0.0f
            val myStroke = strokeId[i]

            for (dy in 0..2) {
                for (dx in 0..2) {
                    if (col + dx == 0 ||
                        row + dy == 0 ||
                        col + dx >= gridSize ||
                        row + dy >= gridSize
                    ) {
                        continue
                    }
                    val ncol = col + dx - 1
                    val nrow = row + dy - 1
                    val nindex = nrow * gridSize + ncol
                    var other = gridHead[nindex]
                    while (other != -1) {
                        if (other != i) {
                            val otherPosIdx = other * 2
                            val ox = positions[otherPosIdx]
                            val oy = positions[otherPosIdx + 1]
                            val ddx = ox - px
                            val ddy = oy - py
                            val dist = sqrt(ddx * ddx + ddy * ddy)

                            val weight: Float
                            if (dist > 0.0f && dist < personalSpace) {
                                val w = (1.0f / dist) * (personalSpace - dist) / personalSpace
                                accX[i] -= ddx * w
                                accY[i] -= ddy * w
                                weight = max(w, 0.0f)
                            } else if (abs(dist) < FLOAT_EPSILON) {
                                val seed = (px.toRawBits().toLong() and 0xFFFFFFFFL) xor
                                    (py.toRawBits().toLong() shl 32)
                                val r1 = splitMixUnitFloat(seed)
                                val r2 = splitMixUnitFloat(seed + -7046029254386353131L)
                                accX[i] += (r1 - 0.5f) * 0.1f
                                accY[i] += (r2 - 0.5f) * 0.1f
                                weight = 0.0f
                            } else {
                                weight = 0.0f
                            }

                            if (myStroke == strokeId[other]) {
                                accX[i] += ddx * weight * STROKE_ATTRACTION_FACTOR
                                accY[i] += ddy * weight * STROKE_ATTRACTION_FACTOR
                            }

                            avgXVel += velX[other] * weight
                            avgYVel += velY[other] * weight
                            count += weight
                        }
                        other = gridNext[other]
                    }
                }
            }

            if (count > 0.0f) {
                avgXVel /= count
                avgYVel /= count
                accX[i] += (avgXVel - velX[i]) * ALIGNMENT_FACTOR
                accY[i] += (avgYVel - velY[i]) * ALIGNMENT_FACTOR
            }
        }

        // Pass 3: integrate velocity & position
        for (i in 0 until cellCount) {
            val vx = (velX[i] + accX[i]) * VELOCITY_DAMPING
            val vy = (velY[i] + accY[i]) * VELOCITY_DAMPING
            accX[i] = 0.0f
            accY[i] = 0.0f
            velX[i] = vx
            velY[i] = vy

            val posIdx = i * 2
            positions[posIdx] += vx.coerceIn(-MAX_VELOCITY, MAX_VELOCITY)
            positions[posIdx + 1] += vy.coerceIn(-MAX_VELOCITY, MAX_VELOCITY)
            age[i] += 1
        }
    }

    fun switch() {
        for (i in 0 until cellCount) {
            val sx = srcX[i]
            val sy = srcY[i]
            srcX[i] = dstX[i]
            srcY[i] = dstY[i]
            dstX[i] = sx
            dstY[i] = sy
            age[i] = 0
        }
        reversed = !reversed
    }

    fun preparePlay(reverse: Boolean) {
        if (reversed != reverse) {
            switch()
        }
        for (i in 0 until cellCount) {
            val posIdx = i * 2
            positions[posIdx] = srcX[i]
            positions[posIdx + 1] = srcY[i]
            velX[i] = 0.0f
            velY[i] = 0.0f
            accX[i] = 0.0f
            accY[i] = 0.0f
            age[i] = 0
        }
    }

    fun reset(reverse: Boolean = reversed) {
        preparePlay(reverse)
    }

    fun renderScale(renderSize: Int): Float = renderSize.toFloat() / logicalSize.toFloat()

    fun copyScaledPositions(
        renderWidth: Int,
        renderHeight: Int = renderWidth,
        out: FloatArray,
    ) {
        require(renderWidth > 0 && renderHeight > 0) {
            "Render dimensions must be positive: ${renderWidth}x$renderHeight"
        }
        require(out.size >= positions.size) {
            "Output buffer too small: ${out.size} < ${positions.size}"
        }
        val scaleX = renderWidth.toFloat() / logicalSize.toFloat()
        val scaleY = renderHeight.toFloat() / logicalSize.toFloat()
        for (i in 0 until cellCount) {
            val idx = i * 2
            out[idx] = positions[idx] * scaleX
            out[idx + 1] = positions[idx + 1] * scaleY
        }
    }

    fun positionX(index: Int): Float = positions[index * 2]
    fun positionY(index: Int): Float = positions[index * 2 + 1]
    fun velocityX(index: Int): Float = velX[index]
    fun velocityY(index: Int): Float = velY[index]
    fun ageOf(index: Int): Int = age[index]
    fun srcXOf(index: Int): Float = srcX[index]
    fun srcYOf(index: Int): Float = srcY[index]
    fun dstXOf(index: Int): Float = dstX[index]
    fun dstYOf(index: Int): Float = dstY[index]

    fun setPosition(index: Int, x: Float, y: Float) {
        positions[index * 2] = x
        positions[index * 2 + 1] = y
    }

    fun setVelocity(index: Int, vx: Float, vy: Float) {
        velX[index] = vx
        velY[index] = vy
    }

    fun setAge(index: Int, value: Int) {
        age[index] = value
    }

    fun setDstForce(index: Int, value: Float) {
        dstForce[index] = value
    }

    fun setStrokeId(index: Int, value: Int) {
        strokeId[index] = value
    }

    companion object {
        const val DEFAULT_LOGICAL_SIZE: Int = 1024
        const val PERSONAL_SPACE: Float = 0.95f
        const val MAX_VELOCITY: Float = 6.0f
        const val ALIGNMENT_FACTOR: Float = 0.8f
        const val VELOCITY_DAMPING: Float = 0.97f
        const val DEFAULT_DST_FORCE: Float = 0.13f
        const val STROKE_ATTRACTION_FACTOR: Float = 0.8f
        private const val FLOAT_EPSILON: Float = 1.1920929e-7f

        fun fromPreset(
            preset: Preset,
            logicalSize: Int = DEFAULT_LOGICAL_SIZE,
        ): MorphSim {
            val gridSize = preset.inner.width
            require(gridSize > 0 && preset.inner.height == gridSize) {
                "Preset image must be square: ${preset.inner.width}x${preset.inner.height}"
            }
            require(logicalSize > 0) {
                "logicalSize must be positive: $logicalSize"
            }
            val cellCount = gridSize * gridSize
            require(preset.assignments.size == cellCount) {
                "Expected $cellCount assignments, got ${preset.assignments.size}"
            }
            require(preset.inner.sourceImg.size == cellCount * 3) {
                "Expected ${cellCount * 3} RGB bytes, got ${preset.inner.sourceImg.size}"
            }

            val sim = MorphSim(
                name = preset.inner.name,
                gridSize = gridSize,
                logicalSize = logicalSize,
            )
            val pixelSize = sim.pixelSize
            val rgb = preset.inner.sourceImg
            var srcIdx = 0
            for (y in 0 until gridSize) {
                for (x in 0 until gridSize) {
                    val i = y * gridSize + x
                    val posIdx = i * 2
                    sim.positions[posIdx] = (x.toFloat() + 0.5f) * pixelSize
                    sim.positions[posIdx + 1] = (y.toFloat() + 0.5f) * pixelSize

                    val colIdx = i * 4
                    sim.colors[colIdx] = (rgb[srcIdx++].toInt() and 0xFF) / 255.0f
                    sim.colors[colIdx + 1] = (rgb[srcIdx++].toInt() and 0xFF) / 255.0f
                    sim.colors[colIdx + 2] = (rgb[srcIdx++].toInt() and 0xFF) / 255.0f
                    sim.colors[colIdx + 3] = 1.0f
                }
            }
            sim.setAssignments(preset.assignments)
            sim.dstForce.fill(DEFAULT_DST_FORCE)
            return sim
        }
    }
}

private fun splitMixUnitFloat(seed: Long): Float {
    var z = seed + -7046029254386353131L
    z = (z xor (z ushr 30)) * -4658895280553007687L
    z = (z xor (z ushr 27)) * -7723592293110705685L
    z = z xor (z ushr 31)
    return ((z ushr 40).toInt() and 0xFFFFFF) / 16777216.0f
}
