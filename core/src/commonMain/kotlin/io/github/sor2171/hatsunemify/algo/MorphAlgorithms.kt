package io.github.sor2171.hatsunemify.algo

import io.github.sor2171.hatsunemify.model.Algorithm
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.Preset
import io.github.sor2171.hatsunemify.model.ResolvedImages
import io.github.sor2171.hatsunemify.model.RgbImage
import io.github.sor2171.hatsunemify.model.UnprocessedPreset
import kotlin.math.max

const val DEFAULT_SWAPS_PER_GENERATION_PER_PIXEL: Int = 128
const val DEFAULT_GENETIC_SEED: Long = 12345L
const val DEFAULT_OPTIMAL_PREVIEW_INTERVAL: Int = 100

sealed interface ProgressMessage {
    data class Progress(val fraction: Float) : ProgressMessage
    class Preview(val width: Int, val height: Int, val rgb: ByteArray) : ProgressMessage
    data class Done(val preset: Preset) : ProgressMessage
    data object Cancelled : ProgressMessage
}

fun interface ProgressSink {
    fun onMessage(message: ProgressMessage)
}

/**
 * Computes the assignment cost between source pixel `(ax, ay)` with RGB `(ar, ag, ab)`
 * and target pixel `(bx, by)` with RGB `(br, bg, bb)`.
 */
fun heuristic(
    ax: Int,
    ay: Int,
    bx: Int,
    by: Int,
    ar: Int,
    ag: Int,
    ab: Int,
    br: Int,
    bg: Int,
    bb: Int,
    colorWeight: Long,
    spatialWeight: Long,
): Long {
    val dx = (ax - bx).toLong()
    val dy = (ay - by).toLong()
    val spatial = dx * dx + dy * dy

    val dr = (ar - br).toLong()
    val dg = (ag - bg).toLong()
    val db = (ab - bb).toLong()
    val color = dr * dr + dg * dg + db * db

    val weightedSpatial = spatial * spatialWeight
    return color * colorWeight + weightedSpatial * weightedSpatial
}

/**
 * Computes the total heuristic cost of a full target-to-source [assignments] permutation.
 */
fun totalAssignmentCost(
    source: RgbImage,
    target: RgbImage,
    weights: IntArray,
    assignments: IntArray,
    proximityImportance: Long,
): Long {
    val sidelen = source.width
    require(sidelen > 0 && source.height == sidelen) {
        "Source image must be square: ${source.width}x${source.height}"
    }
    require(target.width == sidelen && target.height == sidelen) {
        "Target image dimensions (${target.width}x${target.height}) must match source (${sidelen}x$sidelen)"
    }
    val n = sidelen * sidelen
    require(weights.size == n) { "Expected $n weights, got ${weights.size}" }
    require(assignments.size == n) { "Expected $n assignments, got ${assignments.size}" }

    val srcRgb = source.rgb
    val tgtRgb = target.rgb
    var total = 0L
    for (targetIdx in 0 until n) {
        val srcIdx = assignments[targetIdx]
        require(srcIdx in 0 until n) { "Assignment index out of range at $targetIdx: $srcIdx" }
        val srcBase = srcIdx * 3
        val tgtBase = targetIdx * 3
        total += heuristic(
            ax = srcIdx % sidelen,
            ay = srcIdx / sidelen,
            bx = targetIdx % sidelen,
            by = targetIdx / sidelen,
            ar = srcRgb[srcBase].toInt() and 0xFF,
            ag = srcRgb[srcBase + 1].toInt() and 0xFF,
            ab = srcRgb[srcBase + 2].toInt() and 0xFF,
            br = tgtRgb[tgtBase].toInt() and 0xFF,
            bg = tgtRgb[tgtBase + 1].toInt() and 0xFF,
            bb = tgtRgb[tgtBase + 2].toInt() and 0xFF,
            colorWeight = weights[targetIdx].toLong(),
            spatialWeight = proximityImportance,
        )
    }
    return total
}

/**
 * Renders the rearranged RGB byte array where target pixel `i` takes source pixel `assignments[i]`.
 */
fun makeNewImageBytes(
    sourceRgb: ByteArray,
    assignments: IntArray,
    sidelen: Int,
): ByteArray {
    val n = sidelen * sidelen
    require(sourceRgb.size == n * 3) { "Expected ${n * 3} RGB bytes, got ${sourceRgb.size}" }
    require(assignments.size == n) { "Expected $n assignments, got ${assignments.size}" }

    val out = ByteArray(n * 3)
    for (targetIdx in 0 until n) {
        val srcBase = assignments[targetIdx] * 3
        val dstBase = targetIdx * 3
        out[dstBase] = sourceRgb[srcBase]
        out[dstBase + 1] = sourceRgb[srcBase + 1]
        out[dstBase + 2] = sourceRgb[srcBase + 2]
    }
    return out
}

fun makeNewImage(source: RgbImage, assignments: IntArray): RgbImage {
    require(source.width == source.height) {
        "Source image must be square: ${source.width}x${source.height}"
    }
    return RgbImage(
        width = source.width,
        height = source.height,
        rgb = makeNewImageBytes(source.rgb, assignments, source.width),
    )
}

/**
 * Heuristic stochastic swap optimizer ported from Rust `process_genetic`.
 */
fun processGenetic(
    name: String,
    source: RgbImage,
    target: RgbImage,
    weights: IntArray,
    proximityImportance: Long,
    sink: ProgressSink = ProgressSink {},
    isCancelled: () -> Boolean = { false },
    seed: Long = DEFAULT_GENETIC_SEED,
    swapsPerGenerationPerPixel: Int = DEFAULT_SWAPS_PER_GENERATION_PER_PIXEL,
): Preset? {
    val sidelen = validateSquareInputs(source, target, weights)
    require(swapsPerGenerationPerPixel > 0) {
        "swapsPerGenerationPerPixel must be positive: $swapsPerGenerationPerPixel"
    }
    if (isCancelled()) {
        sink.onMessage(ProgressMessage.Cancelled)
        return null
    }

    val n = sidelen * sidelen
    val posX = IntArray(n) { it % sidelen }
    val posY = IntArray(n) { it / sidelen }
    val srcRgb = packRgbArray(source.rgb, n)
    val tgtRgb = packRgbArray(target.rgb, n)
    val targetWeights = LongArray(n) { weights[it].toLong() }

    val assignedSrc = IntArray(n) { it }
    val slotHeuristic = LongArray(n) { i ->
        heuristicPacked(
            ax = posX[i],
            ay = posY[i],
            bx = posX[i],
            by = posY[i],
            aRgb = srcRgb[i],
            bRgb = tgtRgb[i],
            colorWeight = targetWeights[i],
            spatialWeight = proximityImportance,
        )
    }

    var rngState = seed
    val swapsPerGeneration = swapsPerGenerationPerPixel.toLong() * n.toLong()
    var maxDist = sidelen

    while (true) {
        var swapsMade = 0L
        var attempt = 0L
        val span = maxDist * 2 + 1
        while (attempt < swapsPerGeneration) {
            if (attempt > 0L && (attempt and 65535L) == 0L && isCancelled()) {
                sink.onMessage(ProgressMessage.Cancelled)
                return null
            }
            attempt++

            // SplitMix64 + Lemire multiply-shift bounded integer generation (zero allocations)
            var r = nextU32AsLong(rngState)
            rngState += -7046029254386353131L // 0x9E3779B97F4A7C15UL
            val apos = ((r * n.toLong()) ushr 32).toInt()

            val ax = posX[apos]
            val ay = posY[apos]

            r = nextU32AsLong(rngState)
            rngState += -7046029254386353131L
            val dx = ((r * span.toLong()) ushr 32).toInt() - maxDist
            val bx = (ax + dx).coerceIn(0, sidelen - 1)

            r = nextU32AsLong(rngState)
            rngState += -7046029254386353131L
            val dy = ((r * span.toLong()) ushr 32).toInt() - maxDist
            val by = (ay + dy).coerceIn(0, sidelen - 1)

            val bpos = by * sidelen + bx
            if (apos == bpos) continue

            val srcA = assignedSrc[apos]
            val srcB = assignedSrc[bpos]

            val aOnB = heuristicPacked(
                ax = posX[srcA],
                ay = posY[srcA],
                bx = bx,
                by = by,
                aRgb = srcRgb[srcA],
                bRgb = tgtRgb[bpos],
                colorWeight = targetWeights[bpos],
                spatialWeight = proximityImportance,
            )
            val bOnA = heuristicPacked(
                ax = posX[srcB],
                ay = posY[srcB],
                bx = ax,
                by = ay,
                aRgb = srcRgb[srcB],
                bRgb = tgtRgb[apos],
                colorWeight = targetWeights[apos],
                spatialWeight = proximityImportance,
            )

            val improvement = (slotHeuristic[apos] - bOnA) + (slotHeuristic[bpos] - aOnB)
            if (improvement > 0L) {
                assignedSrc[apos] = srcB
                assignedSrc[bpos] = srcA
                slotHeuristic[apos] = bOnA
                slotHeuristic[bpos] = aOnB
                swapsMade++
            }
        }

        if (isCancelled()) {
            sink.onMessage(ProgressMessage.Cancelled)
            return null
        }

        if (maxDist < 4 && swapsMade < 10L) {
            val preset = Preset(
                inner = UnprocessedPreset(
                    name = name,
                    width = sidelen,
                    height = sidelen,
                    sourceImg = source.rgb.copyOf(),
                ),
                assignments = assignedSrc.copyOf(),
            )
            sink.onMessage(ProgressMessage.Done(preset))
            return preset
        }

        sink.onMessage(
            ProgressMessage.Preview(
                width = sidelen,
                height = sidelen,
                rgb = makeNewImageBytes(source.rgb, assignedSrc, sidelen),
            ),
        )
        sink.onMessage(ProgressMessage.Progress(1.0f - maxDist.toFloat() / sidelen.toFloat()))
        maxDist = max(maxDist.toFloat() * 0.99f, 2.0f).toInt()
    }
}

fun processGenetic(
    resolved: ResolvedImages,
    settings: GenerationSettings,
    sink: ProgressSink = ProgressSink {},
    isCancelled: () -> Boolean = { false },
    seed: Long = DEFAULT_GENETIC_SEED,
): Preset? = processGenetic(
    name = settings.name,
    source = resolved.source,
    target = resolved.target,
    weights = resolved.weights,
    proximityImportance = settings.proximityImportance,
    sink = sink,
    isCancelled = isCancelled,
    seed = seed,
)

/**
 * Exact Kuhn-Munkres (Hungarian) optimal assignment ported from Rust `process_optimal`.
 */
fun processOptimal(
    name: String,
    source: RgbImage,
    target: RgbImage,
    weights: IntArray,
    proximityImportance: Long,
    sink: ProgressSink = ProgressSink {},
    isCancelled: () -> Boolean = { false },
    previewInterval: Int = DEFAULT_OPTIMAL_PREVIEW_INTERVAL,
): Preset? {
    val sidelen = validateSquareInputs(source, target, weights)
    if (isCancelled()) {
        sink.onMessage(ProgressMessage.Cancelled)
        return null
    }

    val n = sidelen * sidelen
    val posX = IntArray(n) { it % sidelen }
    val posY = IntArray(n) { it / sidelen }
    val srcRgb = packRgbArray(source.rgb, n)
    val tgtRgb = packRgbArray(target.rgb, n)
    val targetWeights = LongArray(n) { weights[it].toLong() }

    fun weightAt(row: Int, col: Int): Long = -heuristicPacked(
        ax = posX[row],
        ay = posY[row],
        bx = posX[col],
        by = posY[col],
        aRgb = tgtRgb[row],
        bRgb = srcRgb[col],
        colorWeight = targetWeights[row],
        spatialWeight = proximityImportance,
    )

    val xy = IntArray(n) { -1 }
    val yx = IntArray(n) { -1 }
    val lx = LongArray(n) { row ->
        var best = Long.MIN_VALUE
        for (col in 0 until n) {
            val w = weightAt(row, col)
            if (w > best) best = w
        }
        best
    }
    val ly = LongArray(n)
    val sList = IntArray(n)
    val inS = BooleanArray(n)
    val alternating = IntArray(n)
    val slack = LongArray(n)
    val slackx = IntArray(n)
    val previewAssignments = if (previewInterval > 0) IntArray(n) else null

    for (root in 0 until n) {
        if (isCancelled()) {
            sink.onMessage(ProgressMessage.Cancelled)
            return null
        }

        alternating.fill(-1)
        inS.fill(false)
        var sSize = 0
        inS[root] = true
        sList[sSize++] = root

        val lxRoot = lx[root]
        for (y in 0 until n) {
            slack[y] = lxRoot + ly[y] - weightAt(root, y)
            slackx[y] = root
        }

        var foundY: Int
        while (true) {
            var delta = Long.MAX_VALUE
            var bestX = 0
            var bestY = 0
            for (yy in 0 until n) {
                if (alternating[yy] == -1 && slack[yy] < delta) {
                    delta = slack[yy]
                    bestX = slackx[yy]
                    bestY = yy
                }
            }

            if (delta > 0L) {
                for (si in 0 until sSize) {
                    lx[sList[si]] -= delta
                }
                for (y in 0 until n) {
                    if (alternating[y] != -1) {
                        ly[y] += delta
                    } else {
                        slack[y] -= delta
                    }
                }
            }

            alternating[bestY] = bestX
            val matchedX = yx[bestY]
            if (matchedX == -1) {
                foundY = bestY
                break
            }

            if (!inS[matchedX]) {
                inS[matchedX] = true
                sList[sSize++] = matchedX
            }
            val lxMatched = lx[matchedX]
            for (y in 0 until n) {
                if (alternating[y] == -1) {
                    val alternateSlack = lxMatched + ly[y] - weightAt(matchedX, y)
                    if (slack[y] > alternateSlack) {
                        slack[y] = alternateSlack
                        slackx[y] = matchedX
                    }
                }
            }
        }

        var curY = foundY
        while (curY != -1) {
            val x = alternating[curY]
            val prec = xy[x]
            yx[curY] = x
            xy[x] = curY
            curY = prec
        }

        if (previewInterval > 0 && root % previewInterval == 0) {
            if (isCancelled()) {
                sink.onMessage(ProgressMessage.Cancelled)
                return null
            }
            sink.onMessage(ProgressMessage.Progress(root.toFloat() / n.toFloat()))
            val outAssignments = previewAssignments!!
            for (i in 0 until n) {
                val a = xy[i]
                outAssignments[i] = if (a >= 0) a else 0
            }
            sink.onMessage(
                ProgressMessage.Preview(
                    width = sidelen,
                    height = sidelen,
                    rgb = makeNewImageBytes(source.rgb, outAssignments, sidelen),
                ),
            )
        }
    }

    val preset = Preset(
        inner = UnprocessedPreset(
            name = name,
            width = sidelen,
            height = sidelen,
            sourceImg = source.rgb.copyOf(),
        ),
        assignments = xy,
    )
    sink.onMessage(ProgressMessage.Done(preset))
    return preset
}

fun processOptimal(
    resolved: ResolvedImages,
    settings: GenerationSettings,
    sink: ProgressSink = ProgressSink {},
    isCancelled: () -> Boolean = { false },
    previewInterval: Int = DEFAULT_OPTIMAL_PREVIEW_INTERVAL,
): Preset? = processOptimal(
    name = settings.name,
    source = resolved.source,
    target = resolved.target,
    weights = resolved.weights,
    proximityImportance = settings.proximityImportance,
    sink = sink,
    isCancelled = isCancelled,
    previewInterval = previewInterval,
)

fun processMorph(
    resolved: ResolvedImages,
    settings: GenerationSettings,
    sink: ProgressSink = ProgressSink {},
    isCancelled: () -> Boolean = { false },
): Preset? = when (settings.algorithm) {
    Algorithm.OPTIMAL -> processOptimal(resolved, settings, sink, isCancelled)
    Algorithm.GENETIC -> processGenetic(resolved, settings, sink, isCancelled)
}

private fun validateSquareInputs(
    source: RgbImage,
    target: RgbImage,
    weights: IntArray,
): Int {
    val sidelen = source.width
    require(sidelen > 0 && source.height == sidelen) {
        "Source image must be square: ${source.width}x${source.height}"
    }
    require(target.width == sidelen && target.height == sidelen) {
        "Target image dimensions (${target.width}x${target.height}) must match source (${sidelen}x$sidelen)"
    }
    val n = sidelen * sidelen
    require(weights.size == n) { "Expected $n weights, got ${weights.size}" }
    return sidelen
}

private fun packRgbArray(rgb: ByteArray, pixelCount: Int): IntArray {
    val packed = IntArray(pixelCount)
    var byteIdx = 0
    for (i in 0 until pixelCount) {
        val r = rgb[byteIdx++].toInt() and 0xFF
        val g = rgb[byteIdx++].toInt() and 0xFF
        val b = rgb[byteIdx++].toInt() and 0xFF
        packed[i] = (r shl 16) or (g shl 8) or b
    }
    return packed
}

private fun heuristicPacked(
    ax: Int,
    ay: Int,
    bx: Int,
    by: Int,
    aRgb: Int,
    bRgb: Int,
    colorWeight: Long,
    spatialWeight: Long,
): Long {
    val dx = (ax - bx).toLong()
    val dy = (ay - by).toLong()
    val spatial = dx * dx + dy * dy

    val dr = (((aRgb ushr 16) and 0xFF) - ((bRgb ushr 16) and 0xFF)).toLong()
    val dg = (((aRgb ushr 8) and 0xFF) - ((bRgb ushr 8) and 0xFF)).toLong()
    val db = ((aRgb and 0xFF) - (bRgb and 0xFF)).toLong()
    val color = dr * dr + dg * dg + db * db

    val weightedSpatial = spatial * spatialWeight
    return color * colorWeight + weightedSpatial * weightedSpatial
}

private fun nextU32AsLong(state: Long): Long {
    var z = state
    z = (z xor (z ushr 30)) * -4658895280553007687L // 0xBF58476D1CE4E5B9UL
    z = (z xor (z ushr 27)) * -7723592293110705685L // 0x94D049BB133111EBUL
    z = z xor (z ushr 31)
    return (z ushr 32) and 0xFFFFFFFFL
}
