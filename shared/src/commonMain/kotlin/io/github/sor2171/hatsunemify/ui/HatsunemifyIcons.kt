package io.github.sor2171.hatsunemify.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object HatsunemifyIcons {
    val Play: ImageVector by lazy {
        icon("Play") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7.5f, 5.2f)
                lineTo(18.8f, 12f)
                lineTo(7.5f, 18.8f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6.5f, 5f)
                horizontalLineTo(10f)
                verticalLineTo(19f)
                horizontalLineTo(6.5f)
                close()
                moveTo(14f, 5f)
                horizontalLineTo(17.5f)
                verticalLineTo(19f)
                horizontalLineTo(14f)
                close()
            }
        }
    }

    val Replay: ImageVector by lazy {
        icon("Replay") {
            strokePath {
                moveTo(19.5f, 12f)
                arcTo(
                    horizontalEllipseRadius = 7.5f,
                    verticalEllipseRadius = 7.5f,
                    theta = 0f,
                    isMoreThanHalf = true,
                    isPositiveArc = true,
                    x1 = 17.3f,
                    y1 = 6.7f,
                )
                moveTo(17.3f, 3.2f)
                lineTo(17.3f, 7.2f)
                lineTo(13.3f, 7.2f)
            }
        }
    }

    val Reverse: ImageVector by lazy {
        icon("Reverse") {
            strokePath {
                moveTo(4.5f, 8.5f)
                lineTo(19.5f, 8.5f)
                moveTo(15.5f, 4.5f)
                lineTo(19.5f, 8.5f)
                lineTo(15.5f, 12.5f)

                moveTo(19.5f, 15.5f)
                lineTo(4.5f, 15.5f)
                moveTo(8.5f, 11.5f)
                lineTo(4.5f, 15.5f)
                lineTo(8.5f, 19.5f)
            }
        }
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            strokePath {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            strokePath {
                moveTo(12f, 4f)
                lineTo(12f, 14.5f)
                moveTo(7.5f, 10.5f)
                lineTo(12f, 15f)
                lineTo(16.5f, 10.5f)
                moveTo(4.5f, 16.5f)
                lineTo(4.5f, 19f)
                lineTo(19.5f, 19f)
                lineTo(19.5f, 16.5f)
            }
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            strokePath {
                moveTo(4.5f, 6.5f)
                lineTo(19.5f, 6.5f)
                moveTo(9.5f, 6.5f)
                lineTo(9.5f, 4.5f)
                lineTo(14.5f, 4.5f)
                lineTo(14.5f, 6.5f)
                moveTo(6.5f, 6.5f)
                lineTo(7.5f, 19.5f)
                lineTo(16.5f, 19.5f)
                lineTo(17.5f, 6.5f)
                moveTo(10f, 10f)
                lineTo(10f, 16f)
                moveTo(14f, 10f)
                lineTo(14f, 16f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            strokePath {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            strokePath {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }
    }

    val ChevronUp: ImageVector by lazy {
        icon("ChevronUp") {
            strokePath {
                moveTo(6f, 15f)
                lineTo(12f, 9f)
                lineTo(18f, 15f)
            }
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            strokePath {
                moveTo(4f, 7f)
                lineTo(20f, 7f)
                moveTo(9f, 4.5f)
                lineTo(9f, 9.5f)
                moveTo(4f, 12f)
                lineTo(20f, 12f)
                moveTo(15f, 9.5f)
                lineTo(15f, 14.5f)
                moveTo(4f, 17f)
                lineTo(20f, 17f)
                moveTo(10f, 14.5f)
                lineTo(10f, 19.5f)
            }
        }
    }

    val Image: ImageVector by lazy {
        icon("Image") {
            strokePath {
                moveTo(4.5f, 5.5f)
                horizontalLineTo(19.5f)
                verticalLineTo(18.5f)
                horizontalLineTo(4.5f)
                close()
                moveTo(5.5f, 16.5f)
                lineTo(10f, 12f)
                lineTo(13.5f, 15.5f)
                lineTo(16f, 13f)
                lineTo(19f, 16.5f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 9f)
                arcTo(1.2f, 1.2f, 0f, true, true, 8.99f, 9f)
                close()
            }
        }
    }

    private fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ) {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }
}