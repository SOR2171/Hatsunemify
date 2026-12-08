package io.github.sor2171.hatsunemify.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object GalleryColors {
    val CanvasBackdrop = Color(0xFFF2F8F8)
    val CardWhite = Color(0xFFFFFFFF)
    val SoftMint = Color(0xFFE8F4F4)
    val MikuTeal = Color(0xFF24A19C)
    val MikuAqua = Color(0xFF85D0D1)
    val MikuTint = Color(0xFFD7F2F0)
    val DeepTeal = Color(0xFF0F4C4A)
    val InkPrimary = Color(0xFF172628)
    val InkSecondary = Color(0xFF536B6E)
    val Hairline = Color(0xFFD6E5E5)
    val DarkStage = Color(0xFF12161A)
}

private val HatsunemifyLightColorScheme = lightColorScheme(
    primary = GalleryColors.MikuTeal,
    onPrimary = Color.White,
    primaryContainer = GalleryColors.MikuTint,
    onPrimaryContainer = GalleryColors.DeepTeal,
    secondary = Color(0xFF47696B),
    onSecondary = Color.White,
    secondaryContainer = GalleryColors.SoftMint,
    onSecondaryContainer = GalleryColors.InkPrimary,
    tertiary = Color(0xFFE06D8B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4EC),
    onTertiaryContainer = Color(0xFF6B2237),
    background = GalleryColors.CanvasBackdrop,
    onBackground = GalleryColors.InkPrimary,
    surface = GalleryColors.CardWhite,
    onSurface = GalleryColors.InkPrimary,
    surfaceVariant = GalleryColors.SoftMint,
    onSurfaceVariant = GalleryColors.InkSecondary,
    surfaceContainerLowest = GalleryColors.CardWhite,
    surfaceContainerLow = Color(0xFFF7FBFB),
    surfaceContainer = GalleryColors.SoftMint,
    surfaceContainerHigh = Color(0xFFDCECEC),
    outline = Color(0xFF9BB6B8),
    outlineVariant = GalleryColors.Hairline,
    error = Color(0xFFD14B4B),
    onError = Color.White,
    errorContainer = Color(0xFFFFEAEA),
    onErrorContainer = Color(0xFF6E1A1A),
)

private val HatsunemifyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun HatsunemifyTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HatsunemifyLightColorScheme,
        shapes = HatsunemifyShapes,
        content = content,
    )
}