package io.github.sor2171.hatsunemify.model

data class GenerationSettings(
    val id: String,
    val name: String,
    val proximityImportance: Long = 13L,
    val algorithm: Algorithm = Algorithm.GENETIC,
    val sidelen: Int = 128,
    val customTarget: RgbImage? = null,
    val customTargetWeights: WeightMap? = null,
    val targetCropScale: CropScale = CropScale(),
    val sourceCropScale: CropScale = CropScale(),
) {
    fun resolveTargetAndWeights(
        defaultTarget: RgbImage,
        defaultWeights: WeightMap,
    ): Pair<RgbImage, IntArray> {
        val rawTarget = customTarget ?: defaultTarget
        val target = targetCropScale.apply(rawTarget, sidelen)
        val weights = when {
            customTarget == null -> targetCropScale.applyWeights(defaultWeights, sidelen)
            customTargetWeights != null -> targetCropScale.applyWeights(customTargetWeights, sidelen)
            else -> IntArray(sidelen * sidelen) { 255 }
        }
        return target to weights
    }

    fun resolveImages(
        source: RgbImage,
        defaultTarget: RgbImage,
        defaultWeights: WeightMap,
    ): ResolvedImages {
        val croppedSource = sourceCropScale.apply(source, sidelen)
        val (croppedTarget, weights) = resolveTargetAndWeights(defaultTarget, defaultWeights)
        return ResolvedImages(croppedSource, croppedTarget, weights)
    }
}
