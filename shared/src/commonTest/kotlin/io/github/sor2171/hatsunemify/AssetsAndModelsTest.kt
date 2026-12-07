package io.github.sor2171.hatsunemify

import io.github.sor2171.hatsunemify.resources.parseAssignmentsJson
import kotlin.test.Test
import kotlin.test.assertContentEquals

class AssetsAndModelsTest {

    @Test
    fun parseAssignmentsJsonParsesCompactAndSpacedArrays() {
        assertContentEquals(intArrayOf(3, 0, 2, 1), parseAssignmentsJson("[3,0,2,1]"))
        assertContentEquals(intArrayOf(10, 20), parseAssignmentsJson(" [ 10 , 20 ]\n"))
        assertContentEquals(intArrayOf(), parseAssignmentsJson("[]"))
    }
}
