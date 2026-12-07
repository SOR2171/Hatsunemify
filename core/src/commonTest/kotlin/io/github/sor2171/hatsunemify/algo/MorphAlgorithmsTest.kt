package io.github.sor2171.hatsunemify.algo

import io.github.sor2171.hatsunemify.model.Algorithm
import io.github.sor2171.hatsunemify.model.GenerationSettings
import io.github.sor2171.hatsunemify.model.ResolvedImages
import io.github.sor2171.hatsunemify.model.RgbImage
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MorphAlgorithmsTest {

    @Test
    fun heuristicMatchesRustReferenceValues() {
        assertEquals(0L, heuristic(3, 4, 3, 4, 100, 150, 200, 100, 150, 200, 255L, 13L))
        assertEquals(250L, heuristic(0, 0, 0, 0, 10, 20, 30, 13, 24, 35, 5L, 0L))
        assertEquals(105_625L, heuristic(1, 2, 4, 6, 0, 0, 0, 0, 0, 0, 0L, 13L))

        // Unsigned high-bit RGB (> 127) and 256x256 corner-to-corner (exceeds 32-bit Int)
        val expectedCorner = (255L * 255L + 150L * 150L + 1L) * 255L +
            (130_050L * 13L) * (130_050L * 13L)
        assertEquals(2_858_319_741_630L, expectedCorner)
        assertEquals(
            expectedCorner,
            heuristic(0, 0, 255, 255, 255, 200, 128, 0, 50, 127, 255L, 13L),
        )
    }

    @Test
    fun processOptimalFindsExactGlobalMinimumOn2x2And3x3() {
        // 2x2 with high-bit (> 127) unsigned RGB values and varied weights
        val source2 = RgbImage(
            width = 2,
            height = 2,
            rgb = byteArrayOf(
                240.toByte(), 10, 20,
                15, 230.toByte(), 30,
                25, 40, 220.toByte(),
                200.toByte(), 210.toByte(), 220.toByte(),
            ),
        )
        val target2 = RgbImage(
            width = 2,
            height = 2,
            rgb = byteArrayOf(
                200.toByte(), 210.toByte(), 220.toByte(),
                240.toByte(), 10, 20,
                15, 230.toByte(), 30,
                25, 40, 220.toByte(),
            ),
        )
        val weights2 = intArrayOf(10, 200, 50, 255)
        val preset2 = assertNotNull(
            processOptimal(
                name = "opt2",
                source = source2,
                target = target2,
                weights = weights2,
                proximityImportance = 13L,
                previewInterval = 1,
            ),
        )
        assertValidPermutation(preset2.assignments, 4)

        val optimalCost2 = totalAssignmentCost(source2, target2, weights2, preset2.assignments, 13L)
        var bruteMinCost = Long.MAX_VALUE
        forEachPermutation(4) { perm ->
            val cost = totalAssignmentCost(source2, target2, weights2, perm, 13L)
            if (cost < bruteMinCost) bruteMinCost = cost
        }
        assertEquals(bruteMinCost, optimalCost2)

        // 3x3 exact 0-cost recovery when spatial weight is 0 and colors are permuted
        val sidelen3 = 3
        val n3 = sidelen3 * sidelen3
        val sourceRgb3 = ByteArray(n3 * 3)
        for (i in 0 until n3) {
            sourceRgb3[i * 3] = (20 + i * 25).toByte()
            sourceRgb3[i * 3 + 1] = (230 - i * 20).toByte()
            sourceRgb3[i * 3 + 2] = (50 + i * 17).toByte()
        }
        val expectedPerm3 = intArrayOf(4, 8, 1, 6, 0, 7, 2, 5, 3)
        val targetRgb3 = makeNewImageBytes(sourceRgb3, expectedPerm3, sidelen3)
        val source3 = RgbImage(sidelen3, sidelen3, sourceRgb3)
        val target3 = RgbImage(sidelen3, sidelen3, targetRgb3)
        val weights3 = IntArray(n3) { 255 }

        val preset3 = assertNotNull(
            processOptimal(
                name = "opt3",
                source = source3,
                target = target3,
                weights = weights3,
                proximityImportance = 0L,
                previewInterval = 0,
            ),
        )
        assertContentEquals(expectedPerm3, preset3.assignments)
        assertEquals(0L, totalAssignmentCost(source3, target3, weights3, preset3.assignments, 0L))
        assertContentEquals(target3.rgb, makeNewImage(source3, preset3.assignments).rgb)

        // 4x4 local optimality (no improving 2-swap)
        val source4 = makeDistinctTestImage(4, seedOffset = 1)
        val target4 = makeDistinctTestImage(4, seedOffset = 9)
        val weights4 = IntArray(16) { 100 + (it * 9) % 156 }
        val preset4 = assertNotNull(
            processOptimal("opt4", source4, target4, weights4, 13L, previewInterval = 0),
        )
        assertValidPermutation(preset4.assignments, 16)
        val opt4Cost = totalAssignmentCost(source4, target4, weights4, preset4.assignments, 13L)
        for (a in 0 until 16) {
            for (b in a + 1 until 16) {
                val swapped = preset4.assignments.copyOf()
                val tmp = swapped[a]
                swapped[a] = swapped[b]
                swapped[b] = tmp
                val swappedCost = totalAssignmentCost(source4, target4, weights4, swapped, 13L)
                assertTrue(swappedCost >= opt4Cost, "Found improving 2-swap ($a, $b) over processOptimal")
            }
        }
    }

    @Test
    fun processGeneticProducesValidPermutationMonotonicCostAndStrongConvergence() {
        val sidelen = 16
        val n = sidelen * sidelen
        val source = makeDistinctTestImage(sidelen, seedOffset = 3)
        val target = makeDistinctTestImage(sidelen, seedOffset = 17)
        val weights = IntArray(n) { 64 + ((it * 19) % 192) }
        val proximity = 13L

        // Map unique RGB -> source index so every preview frame yields exact assignment cost
        val rgbToSrcIndex = HashMap<Int, Int>(n * 2)
        for (i in 0 until n) {
            val base = i * 3
            val key = ((source.rgb[base].toInt() and 0xFF) shl 16) or
                ((source.rgb[base + 1].toInt() and 0xFF) shl 8) or
                (source.rgb[base + 2].toInt() and 0xFF)
            rgbToSrcIndex[key] = i
        }

        val initialAssignments = IntArray(n) { it }
        val initialCost = totalAssignmentCost(source, target, weights, initialAssignments, proximity)
        val costHistory = mutableListOf(initialCost)
        var doneCount = 0

        val preset = assertNotNull(
            processGenetic(
                name = "genetic16",
                source = source,
                target = target,
                weights = weights,
                proximityImportance = proximity,
                sink = { msg ->
                    when (msg) {
                        is ProgressMessage.Preview -> {
                            val perm = IntArray(n) { idx ->
                                val base = idx * 3
                                val key = ((msg.rgb[base].toInt() and 0xFF) shl 16) or
                                    ((msg.rgb[base + 1].toInt() and 0xFF) shl 8) or
                                    (msg.rgb[base + 2].toInt() and 0xFF)
                                rgbToSrcIndex.getValue(key)
                            }
                            costHistory.add(totalAssignmentCost(source, target, weights, perm, proximity))
                        }
                        is ProgressMessage.Done -> doneCount++
                        else -> Unit
                    }
                },
            ),
        )

        assertEquals(1, doneCount)
        assertValidPermutation(preset.assignments, n)
        assertTrue(costHistory.size > 10, "Expected multiple generation previews, got ${costHistory.size}")
        for (i in 1 until costHistory.size) {
            assertTrue(
                costHistory[i] <= costHistory[i - 1],
                "Cost increased at generation $i: ${costHistory[i]} > ${costHistory[i - 1]}",
            )
        }

        val finalCost = totalAssignmentCost(source, target, weights, preset.assignments, proximity)
        assertTrue(finalCost <= costHistory.last(), "Final cost $finalCost exceeded last preview ${costHistory.last()}")
        assertTrue(finalCost < initialCost, "Expected strict cost improvement: $finalCost < $initialCost")

        val rendered = makeNewImage(source, preset.assignments)
        assertEquals(sidelen, rendered.width)
        assertEquals(sidelen, rendered.height)
        assertContentEquals(
            makeNewImageBytes(source.rgb, preset.assignments, sidelen),
            rendered.rgb,
        )

        // Compare convergence quality against exact Kuhn-Munkres on an 8x8 instance
        val s8 = makeDistinctTestImage(8, seedOffset = 5)
        val t8 = makeDistinctTestImage(8, seedOffset = 11)
        val w8 = IntArray(64) { 255 }
        val optimal8 = assertNotNull(processOptimal("opt8", s8, t8, w8, proximity, previewInterval = 0))
        val genetic8 = assertNotNull(processGenetic("gen8", s8, t8, w8, proximity))
        val optimalCost8 = totalAssignmentCost(s8, t8, w8, optimal8.assignments, proximity)
        val geneticCost8 = totalAssignmentCost(s8, t8, w8, genetic8.assignments, proximity)
        val initialCost8 = totalAssignmentCost(s8, t8, w8, IntArray(64) { it }, proximity)
        assertTrue(geneticCost8 < initialCost8)
        assertTrue(
            geneticCost8 <= (optimalCost8.toDouble() * 1.15).toLong() + 1L,
            "Genetic cost $geneticCost8 diverged too far from optimal $optimalCost8",
        )
    }

    @Test
    fun cancellationStopsGeneticAndOptimalCleanly() {
        val source = makeDistinctTestImage(8, seedOffset = 2)
        val target = makeDistinctTestImage(8, seedOffset = 7)
        val weights = IntArray(64) { 255 }

        // Immediate cancellation
        val genImmediateMsgs = mutableListOf<ProgressMessage>()
        val genImmediate = processGenetic(
            name = "gen-cancel-now",
            source = source,
            target = target,
            weights = weights,
            proximityImportance = 13L,
            sink = { genImmediateMsgs.add(it) },
            isCancelled = { true },
        )
        assertNull(genImmediate)
        assertEquals(listOf<ProgressMessage>(ProgressMessage.Cancelled), genImmediateMsgs)

        val optImmediateMsgs = mutableListOf<ProgressMessage>()
        val optImmediate = processOptimal(
            name = "opt-cancel-now",
            source = source,
            target = target,
            weights = weights,
            proximityImportance = 13L,
            sink = { optImmediateMsgs.add(it) },
            isCancelled = { true },
        )
        assertNull(optImmediate)
        assertEquals(listOf<ProgressMessage>(ProgressMessage.Cancelled), optImmediateMsgs)

        // Mid-run cancellation
        var genPreviewCount = 0
        val genMidMsgs = mutableListOf<ProgressMessage>()
        val genMid = processGenetic(
            name = "gen-cancel-mid",
            source = source,
            target = target,
            weights = weights,
            proximityImportance = 13L,
            sink = { msg ->
                genMidMsgs.add(msg)
                if (msg is ProgressMessage.Preview) genPreviewCount++
            },
            isCancelled = { genPreviewCount >= 2 },
        )
        assertNull(genMid)
        assertEquals(ProgressMessage.Cancelled, genMidMsgs.last())
        assertTrue(genMidMsgs.none { it is ProgressMessage.Done })

        var optChecks = 0
        val optMidMsgs = mutableListOf<ProgressMessage>()
        val optMid = processOptimal(
            name = "opt-cancel-mid",
            source = source,
            target = target,
            weights = weights,
            proximityImportance = 13L,
            sink = { optMidMsgs.add(it) },
            isCancelled = { ++optChecks >= 5 },
            previewInterval = 1,
        )
        assertNull(optMid)
        assertEquals(ProgressMessage.Cancelled, optMidMsgs.last())
        assertTrue(optMidMsgs.none { it is ProgressMessage.Done })
    }

    @Test
    fun processMorphDispatchesSelectedAlgorithm() {
        val source = makeDistinctTestImage(4, seedOffset = 1)
        val target = makeDistinctTestImage(4, seedOffset = 4)
        val weights = IntArray(16) { 255 }
        val resolved = ResolvedImages(source, target, weights)

        val geneticPreset = assertNotNull(
            processMorph(
                resolved,
                GenerationSettings(id = "g", name = "g", algorithm = Algorithm.GENETIC, sidelen = 4),
            ),
        )
        assertValidPermutation(geneticPreset.assignments, 16)

        val optimalPreset = assertNotNull(
            processMorph(
                resolved,
                GenerationSettings(id = "o", name = "o", algorithm = Algorithm.OPTIMAL, sidelen = 4),
            ),
        )
        assertValidPermutation(optimalPreset.assignments, 16)
    }

    private fun makeDistinctTestImage(sidelen: Int, seedOffset: Int): RgbImage {
        val n = sidelen * sidelen
        val rgb = ByteArray(n * 3)
        for (i in 0 until n) {
            val v = (i + seedOffset * 13)
            val r = ((v * 53) % 256)
            val g = ((v * 97 + 128) % 256)
            val b = ((v * 149 + 64) % 256)
            // Encode i in low bits / mix to guarantee uniqueness up to 256+ pixels
            rgb[i * 3] = ((r and 0xF0) or (i and 0x0F)).toByte()
            rgb[i * 3 + 1] = ((g and 0xF0) or ((i ushr 4) and 0x0F)).toByte()
            rgb[i * 3 + 2] = b.toByte()
        }
        return RgbImage(sidelen, sidelen, rgb)
    }

    private fun assertValidPermutation(assignments: IntArray, expectedSize: Int) {
        assertEquals(expectedSize, assignments.size)
        val seen = BooleanArray(expectedSize)
        for (idx in assignments) {
            assertTrue(idx in 0 until expectedSize, "Out of range index: $idx")
            assertTrue(!seen[idx], "Duplicate index in permutation: $idx")
            seen[idx] = true
        }
    }

    private fun forEachPermutation(n: Int, action: (IntArray) -> Unit) {
        val arr = IntArray(n) { it }
        fun permute(start: Int) {
            if (start == n) {
                action(arr)
                return
            }
            for (i in start until n) {
                val tmp = arr[start]
                arr[start] = arr[i]
                arr[i] = tmp
                permute(start + 1)
                arr[i] = arr[start]
                arr[start] = tmp
            }
        }
        permute(0)
    }
}
