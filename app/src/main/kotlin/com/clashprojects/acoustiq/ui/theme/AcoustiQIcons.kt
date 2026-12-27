package com.clashprojects.acoustiq.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom rounded-geometric vector icon pack for AcoustiQ player transport, lyrics,
 * queue, and dynamic audio output routing. Zero Material default rounded clones.
 */
object AcoustiQIcons {
    private val Ink = SolidColor(Color.Black)

    val Play: ImageVector by lazy {
        vector("AcoustiQPlay") {
            path(fill = Ink) {
                moveTo(7.4f, 5.2f)
                curveTo(6.6f, 4.7f, 5.6f, 5.3f, 5.6f, 6.25f)
                verticalLineTo(17.75f)
                curveTo(5.6f, 18.7f, 6.6f, 19.3f, 7.4f, 18.8f)
                lineTo(17.75f, 13.05f)
                curveTo(18.58f, 12.58f, 18.58f, 11.42f, 17.75f, 10.95f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        vector("AcoustiQPause") {
            path(fill = Ink) {
                // Left sculpted bar
                moveTo(6.8f, 5.2f)
                horizontalLineTo(9.4f)
                curveTo(10.06f, 5.2f, 10.6f, 5.74f, 10.6f, 6.4f)
                verticalLineTo(17.6f)
                curveTo(10.6f, 18.26f, 10.06f, 18.8f, 9.4f, 18.8f)
                horizontalLineTo(6.8f)
                curveTo(6.14f, 18.8f, 5.6f, 18.26f, 5.6f, 17.6f)
                verticalLineTo(6.4f)
                curveTo(5.6f, 5.74f, 6.14f, 5.2f, 6.8f, 5.2f)
                close()
                // Right sculpted bar
                moveTo(14.6f, 5.2f)
                horizontalLineTo(17.2f)
                curveTo(17.86f, 5.2f, 18.4f, 5.74f, 18.4f, 6.4f)
                verticalLineTo(17.6f)
                curveTo(18.4f, 18.26f, 17.86f, 18.8f, 17.2f, 18.8f)
                horizontalLineTo(14.6f)
                curveTo(13.94f, 18.8f, 13.4f, 18.26f, 13.4f, 17.6f)
                verticalLineTo(6.4f)
                curveTo(13.4f, 5.74f, 13.94f, 5.2f, 14.6f, 5.2f)
                close()
            }
        }
    }

    val SkipNext: ImageVector by lazy {
        vector("AcoustiQSkipNext") {
            path(fill = Ink) {
                moveTo(5.3f, 6.45f)
                curveTo(5.3f, 5.55f, 6.26f, 4.98f, 7.05f, 5.44f)
                lineTo(15.65f, 10.99f)
                curveTo(16.42f, 11.45f, 16.42f, 12.55f, 15.65f, 13.01f)
                lineTo(7.05f, 18.56f)
                curveTo(6.26f, 19.02f, 5.3f, 18.45f, 5.3f, 17.55f)
                close()
                moveTo(17.25f, 5.4f)
                horizontalLineTo(18.25f)
                curveTo(18.86f, 5.4f, 19.35f, 5.89f, 19.35f, 6.5f)
                verticalLineTo(17.5f)
                curveTo(19.35f, 18.11f, 18.86f, 18.6f, 18.25f, 18.6f)
                horizontalLineTo(17.25f)
                curveTo(16.64f, 18.6f, 16.15f, 18.11f, 16.15f, 17.5f)
                verticalLineTo(6.5f)
                curveTo(16.15f, 5.89f, 16.64f, 5.4f, 17.25f, 5.4f)
                close()
            }
        }
    }

    val SkipPrevious: ImageVector by lazy {
        vector("AcoustiQSkipPrevious") {
            path(fill = Ink) {
                moveTo(18.7f, 6.45f)
                curveTo(18.7f, 5.55f, 17.74f, 4.98f, 16.95f, 5.44f)
                lineTo(8.35f, 10.99f)
                curveTo(7.58f, 11.45f, 7.58f, 12.55f, 8.35f, 13.01f)
                lineTo(16.95f, 18.56f)
                curveTo(17.74f, 19.02f, 18.7f, 18.45f, 18.7f, 17.55f)
                close()
                moveTo(5.75f, 5.4f)
                horizontalLineTo(6.75f)
                curveTo(7.36f, 5.4f, 7.85f, 5.89f, 7.85f, 6.5f)
                verticalLineTo(17.5f)
                curveTo(7.85f, 18.11f, 7.36f, 18.6f, 6.75f, 18.6f)
                horizontalLineTo(5.75f)
                curveTo(5.14f, 18.6f, 4.65f, 18.11f, 4.65f, 17.5f)
                verticalLineTo(6.5f)
                curveTo(4.65f, 5.89f, 5.14f, 5.4f, 5.75f, 5.4f)
                close()
            }
        }
    }

    val Shuffle: ImageVector by lazy {
        vector("AcoustiQShuffle") {
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Upper-left -> lower-right curve
                moveTo(3.5f, 7.2f)
                horizontalLineTo(6.9f)
                curveTo(8.1f, 7.2f, 9.1f, 7.85f, 9.8f, 8.9f)
                lineTo(13.8f, 15.1f)
                curveTo(14.5f, 16.15f, 15.5f, 16.8f, 16.7f, 16.8f)
                horizontalLineTo(20.0f)
                // Arrow head bottom-right
                moveTo(17.7f, 14.4f)
                lineTo(20.2f, 16.8f)
                lineTo(17.7f, 19.2f)
                // Lower-left -> upper-right curve
                moveTo(3.5f, 16.8f)
                horizontalLineTo(6.9f)
                curveTo(8.1f, 16.8f, 9.1f, 16.15f, 9.8f, 15.1f)
                lineTo(10.6f, 13.85f)
                moveTo(13.0f, 10.15f)
                lineTo(13.8f, 8.9f)
                curveTo(14.5f, 7.85f, 15.5f, 7.2f, 16.7f, 7.2f)
                horizontalLineTo(20.0f)
                // Arrow head top-right
                moveTo(17.7f, 4.8f)
                lineTo(20.2f, 7.2f)
                lineTo(17.7f, 9.6f)
            }
        }
    }

    val Repeat: ImageVector by lazy {
        vector("AcoustiQRepeat") {
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top forward bar
                moveTo(4.2f, 11.4f)
                verticalLineTo(9.4f)
                curveTo(4.2f, 7.6f, 5.6f, 6.2f, 7.4f, 6.2f)
                horizontalLineTo(19.2f)
                moveTo(16.9f, 3.9f)
                lineTo(19.4f, 6.2f)
                lineTo(16.9f, 8.5f)
                // Bottom return bar
                moveTo(19.8f, 12.6f)
                verticalLineTo(14.6f)
                curveTo(19.8f, 16.4f, 18.4f, 17.8f, 16.6f, 17.8f)
                horizontalLineTo(4.8f)
                moveTo(7.1f, 15.5f)
                lineTo(4.6f, 17.8f)
                lineTo(7.1f, 20.1f)
            }
        }
    }

    val RepeatOne: ImageVector by lazy {
        vector("AcoustiQRepeatOne") {
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top forward bar
                moveTo(4.2f, 11.4f)
                verticalLineTo(9.4f)
                curveTo(4.2f, 7.6f, 5.6f, 6.2f, 7.4f, 6.2f)
                horizontalLineTo(19.2f)
                moveTo(16.9f, 3.9f)
                lineTo(19.4f, 6.2f)
                lineTo(16.9f, 8.5f)
                // Bottom return bar
                moveTo(19.8f, 12.6f)
                verticalLineTo(14.6f)
                curveTo(19.8f, 16.4f, 18.4f, 17.8f, 16.6f, 17.8f)
                horizontalLineTo(4.8f)
                moveTo(7.1f, 15.5f)
                lineTo(4.6f, 17.8f)
                lineTo(7.1f, 20.1f)
                // Crisp center "1"
                moveTo(10.8f, 10.6f)
                lineTo(12.2f, 9.6f)
                verticalLineTo(14.5f)
            }
        }
    }

    val Quote: ImageVector by lazy {
        vector("AcoustiQQuote") {
            // Rounded speech bubble outline with dual quote glyphs
            path(
                fill = Ink,
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(5.5f, 4.0f)
                horizontalLineTo(18.5f)
                curveTo(20.16f, 4.0f, 21.5f, 5.34f, 21.5f, 7.0f)
                verticalLineTo(15.2f)
                curveTo(21.5f, 16.86f, 20.16f, 18.2f, 18.5f, 18.2f)
                horizontalLineTo(11.3f)
                lineTo(7.4f, 21.0f)
                curveTo(6.85f, 21.38f, 6.1f, 20.98f, 6.1f, 20.3f)
                verticalLineTo(18.2f)
                horizontalLineTo(5.5f)
                curveTo(3.84f, 18.2f, 2.5f, 16.86f, 2.5f, 15.2f)
                verticalLineTo(7.0f)
                curveTo(2.5f, 5.34f, 3.84f, 4.0f, 5.5f, 4.0f)
                close()
                // Cut-out left quote
                moveTo(8.1f, 8.7f)
                horizontalLineTo(10.6f)
                verticalLineTo(11.3f)
                lineTo(9.4f, 13.7f)
                horizontalLineTo(8.0f)
                lineTo(8.9f, 11.4f)
                horizontalLineTo(8.1f)
                close()
                // Cut-out right quote
                moveTo(13.2f, 8.7f)
                horizontalLineTo(15.7f)
                verticalLineTo(11.3f)
                lineTo(14.5f, 13.7f)
                horizontalLineTo(13.1f)
                lineTo(14.0f, 11.4f)
                horizontalLineTo(13.2f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        vector("AcoustiQHeartFilled") {
            path(fill = Ink) {
                moveTo(12.0f, 20.4f)
                curveTo(11.75f, 20.4f, 11.5f, 20.31f, 11.3f, 20.14f)
                curveTo(6.15f, 15.82f, 2.8f, 12.66f, 2.8f, 8.78f)
                curveTo(2.8f, 5.75f, 5.15f, 3.5f, 8.05f, 3.5f)
                curveTo(9.75f, 3.5f, 11.2f, 4.32f, 12.0f, 5.56f)
                curveTo(12.8f, 4.32f, 14.25f, 3.5f, 15.95f, 3.5f)
                curveTo(18.85f, 3.5f, 21.2f, 5.75f, 21.2f, 8.78f)
                curveTo(21.2f, 12.66f, 17.85f, 15.82f, 12.7f, 20.14f)
                curveTo(12.5f, 20.31f, 12.25f, 20.4f, 12.0f, 20.4f)
                close()
            }
        }
    }

    val HeartOutline: ImageVector by lazy {
        vector("AcoustiQHeartOutline") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12.0f, 19.6f)
                curveTo(6.9f, 15.35f, 3.5f, 12.25f, 3.5f, 8.75f)
                curveTo(3.5f, 6.1f, 5.55f, 4.15f, 8.1f, 4.15f)
                curveTo(9.72f, 4.15f, 11.22f, 4.98f, 12.0f, 6.26f)
                curveTo(12.78f, 4.98f, 14.28f, 4.15f, 15.9f, 4.15f)
                curveTo(18.45f, 4.15f, 20.5f, 6.1f, 20.5f, 8.75f)
                curveTo(20.5f, 12.25f, 17.1f, 15.35f, 12.0f, 19.6f)
                close()
            }
        }
    }

    val Queue: ImageVector by lazy {
        vector("AcoustiQQueue") {
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.8f, 6.4f)
                horizontalLineTo(14.5f)
                moveTo(3.8f, 11.6f)
                horizontalLineTo(14.5f)
                moveTo(3.8f, 16.8f)
                horizontalLineTo(10.8f)
            }
            path(fill = Ink) {
                moveTo(15.2f, 12.7f)
                curveTo(14.7f, 12.4f, 14.1f, 12.76f, 14.1f, 13.34f)
                verticalLineTo(18.66f)
                curveTo(14.1f, 19.24f, 14.7f, 19.6f, 15.2f, 19.3f)
                lineTo(19.8f, 16.64f)
                curveTo(20.3f, 16.35f, 20.3f, 15.65f, 19.8f, 15.36f)
                close()
            }
        }
    }

    val OutputPhone: ImageVector by lazy {
        vector("AcoustiQOutputPhone") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Sleek phone body
                moveTo(8.0f, 2.8f)
                horizontalLineTo(16.0f)
                curveTo(17.1f, 2.8f, 18.0f, 3.7f, 18.0f, 4.8f)
                verticalLineTo(19.2f)
                curveTo(18.0f, 20.3f, 17.1f, 21.2f, 16.0f, 21.2f)
                horizontalLineTo(8.0f)
                curveTo(6.9f, 21.2f, 6.0f, 20.3f, 6.0f, 19.2f)
                verticalLineTo(4.8f)
                curveTo(6.0f, 3.7f, 6.9f, 2.8f, 8.0f, 2.8f)
                close()
                // Top dynamic speaker pill
                moveTo(10.8f, 5.4f)
                horizontalLineTo(13.2f)
                // Bottom indicator
                moveTo(10.4f, 18.6f)
                horizontalLineTo(13.6f)
            }
        }
    }

    val OutputHeadphones: ImageVector by lazy {
        vector("AcoustiQOutputHeadphones") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.2f, 13.5f)
                verticalLineTo(11.8f)
                curveTo(4.2f, 7.38f, 7.69f, 3.8f, 12.0f, 3.8f)
                curveTo(16.31f, 3.8f, 19.8f, 7.38f, 19.8f, 11.8f)
                verticalLineTo(13.5f)
            }
            path(fill = Ink) {
                // Left earcup
                moveTo(4.6f, 12.4f)
                horizontalLineTo(6.2f)
                curveTo(7.19f, 12.4f, 8.0f, 13.21f, 8.0f, 14.2f)
                verticalLineTo(17.6f)
                curveTo(8.0f, 18.59f, 7.19f, 19.4f, 6.2f, 19.4f)
                horizontalLineTo(4.6f)
                curveTo(3.61f, 19.4f, 2.8f, 18.59f, 2.8f, 17.6f)
                verticalLineTo(14.2f)
                curveTo(2.8f, 13.21f, 3.61f, 12.4f, 4.6f, 12.4f)
                close()
                // Right earcup
                moveTo(17.8f, 12.4f)
                horizontalLineTo(19.4f)
                curveTo(20.39f, 12.4f, 21.2f, 13.21f, 21.2f, 14.2f)
                verticalLineTo(17.6f)
                curveTo(21.2f, 18.59f, 20.39f, 19.4f, 19.4f, 19.4f)
                horizontalLineTo(17.8f)
                curveTo(16.81f, 19.4f, 16.0f, 18.59f, 16.0f, 17.6f)
                verticalLineTo(14.2f)
                curveTo(16.0f, 13.21f, 16.81f, 12.4f, 17.8f, 12.4f)
                close()
            }
        }
    }

    val OutputEarbuds: ImageVector by lazy {
        vector("AcoustiQOutputEarbuds") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Left earbud + stem
                moveTo(6.2f, 11.8f)
                curveTo(4.6f, 11.8f, 3.5f, 10.55f, 3.5f, 8.9f)
                curveTo(3.5f, 7.15f, 4.9f, 5.8f, 6.7f, 5.8f)
                curveTo(8.3f, 5.8f, 9.6f, 7.0f, 9.6f, 8.6f)
                verticalLineTo(17.2f)
                curveTo(9.6f, 18.1f, 8.9f, 18.8f, 8.0f, 18.8f)
                curveTo(7.1f, 18.8f, 6.4f, 18.1f, 6.4f, 17.2f)
                verticalLineTo(11.8f)
                // Right earbud + stem
                moveTo(17.8f, 11.8f)
                curveTo(19.4f, 11.8f, 20.5f, 10.55f, 20.5f, 8.9f)
                curveTo(20.5f, 7.15f, 19.1f, 5.8f, 17.3f, 5.8f)
                curveTo(15.7f, 5.8f, 14.4f, 7.0f, 14.4f, 8.6f)
                verticalLineTo(17.2f)
                curveTo(14.4f, 18.1f, 15.1f, 18.8f, 16.0f, 18.8f)
                curveTo(16.9f, 18.8f, 17.6f, 18.1f, 17.6f, 17.2f)
                verticalLineTo(11.8f)
            }
        }
    }

    val OutputUsbDac: ImageVector by lazy {
        vector("AcoustiQOutputUsbDac") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // USB-C plug tip
                moveTo(9.6f, 2.8f)
                horizontalLineTo(14.4f)
                verticalLineTo(6.0f)
                horizontalLineTo(9.6f)
                close()
                // DAC body
                moveTo(7.4f, 6.0f)
                horizontalLineTo(16.6f)
                curveTo(17.37f, 6.0f, 18.0f, 6.63f, 18.0f, 7.4f)
                verticalLineTo(15.2f)
                curveTo(18.0f, 15.97f, 17.37f, 16.6f, 16.6f, 16.6f)
                horizontalLineTo(7.4f)
                curveTo(6.63f, 16.6f, 6.0f, 15.97f, 6.0f, 15.2f)
                verticalLineTo(7.4f)
                curveTo(6.0f, 6.63f, 6.63f, 6.0f, 7.4f, 6.0f)
                close()
                // Waveform / hi-res center stripe
                moveTo(9.2f, 11.3f)
                horizontalLineTo(14.8f)
                // Strain relief + 3.5mm/4.4mm tail
                moveTo(12.0f, 16.6f)
                verticalLineTo(21.2f)
            }
        }
    }

    val OutputSpeaker: ImageVector by lazy {
        vector("AcoustiQOutputSpeaker") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Cabinet
                moveTo(6.5f, 2.8f)
                horizontalLineTo(17.5f)
                curveTo(18.49f, 2.8f, 19.3f, 3.61f, 19.3f, 4.6f)
                verticalLineTo(19.4f)
                curveTo(19.3f, 20.39f, 18.49f, 21.2f, 17.5f, 21.2f)
                horizontalLineTo(6.5f)
                curveTo(5.51f, 21.2f, 4.7f, 20.39f, 4.7f, 19.4f)
                verticalLineTo(4.6f)
                curveTo(4.7f, 3.61f, 5.51f, 2.8f, 6.5f, 2.8f)
                close()
                // Tweeter dot
                moveTo(11.4f, 6.8f)
                horizontalLineTo(12.6f)
                // Woofer ring
                moveTo(12.0f, 11.2f)
                curveTo(13.99f, 11.2f, 15.6f, 12.81f, 15.6f, 14.8f)
                curveTo(15.6f, 16.79f, 13.99f, 18.4f, 12.0f, 18.4f)
                curveTo(10.01f, 18.4f, 8.4f, 16.79f, 8.4f, 14.8f)
                curveTo(8.4f, 12.81f, 10.01f, 11.2f, 12.0f, 11.2f)
                close()
            }
        }
    }

    val QualityHiRes: ImageVector by lazy {
        vector("AcoustiQQualityHiRes") {
            path(
                fill = Ink,
                pathFillType = PathFillType.EvenOdd,
            ) {
                // Outer rounded squircle frame
                moveTo(6.4f, 4.2f)
                horizontalLineTo(17.6f)
                curveTo(19.92f, 4.2f, 21.8f, 6.08f, 21.8f, 8.4f)
                verticalLineTo(15.6f)
                curveTo(21.8f, 17.92f, 19.92f, 19.8f, 17.6f, 19.8f)
                horizontalLineTo(6.4f)
                curveTo(4.08f, 19.8f, 2.2f, 17.92f, 2.2f, 15.6f)
                verticalLineTo(8.4f)
                curveTo(2.2f, 6.08f, 4.08f, 4.2f, 6.4f, 4.2f)
                close()
                // Knocked-out 4-bar waveform with crisp sub-pixel-safe width & gaps
                addCutoutBar(left = 5.4f, top = 9.9f, right = 7.5f, bottom = 14.1f, radius = 1.05f)
                addCutoutBar(left = 9.1f, top = 7.2f, right = 11.2f, bottom = 16.8f, radius = 1.05f)
                addCutoutBar(left = 12.8f, top = 8.4f, right = 14.9f, bottom = 15.6f, radius = 1.05f)
                addCutoutBar(left = 16.5f, top = 10.4f, right = 18.6f, bottom = 13.6f, radius = 1.05f)
            }
        }
    }

    val QualityLossless: ImageVector by lazy {
        vector("AcoustiQQualityLossless") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.6f, 4.5f)
                horizontalLineTo(17.4f)
                curveTo(19.61f, 4.5f, 21.4f, 6.29f, 21.4f, 8.5f)
                verticalLineTo(15.5f)
                curveTo(21.4f, 17.71f, 19.61f, 19.5f, 17.4f, 19.5f)
                horizontalLineTo(6.6f)
                curveTo(4.39f, 19.5f, 2.6f, 17.71f, 2.6f, 15.5f)
                verticalLineTo(8.5f)
                curveTo(2.6f, 6.29f, 4.39f, 4.5f, 6.6f, 4.5f)
                close()
            }
            path(fill = Ink) {
                addCutoutBar(left = 5.8f, top = 10.1f, right = 7.7f, bottom = 13.9f, radius = 0.95f)
                addCutoutBar(left = 9.3f, top = 7.6f, right = 11.2f, bottom = 16.4f, radius = 0.95f)
                addCutoutBar(left = 12.8f, top = 8.7f, right = 14.7f, bottom = 15.3f, radius = 0.95f)
                addCutoutBar(left = 16.3f, top = 10.5f, right = 18.2f, bottom = 13.5f, radius = 0.95f)
            }
        }
    }

    val QualityStandard: ImageVector by lazy {
        vector("AcoustiQQualityStandard") {
            path(fill = Ink) {
                addCutoutBar(left = 4.6f, top = 9.6f, right = 6.8f, bottom = 14.4f, radius = 1.1f)
                addCutoutBar(left = 8.8f, top = 6.0f, right = 11.0f, bottom = 18.0f, radius = 1.1f)
                addCutoutBar(left = 13.0f, top = 7.6f, right = 15.2f, bottom = 16.4f, radius = 1.1f)
                addCutoutBar(left = 17.2f, top = 10.1f, right = 19.4f, bottom = 13.9f, radius = 1.1f)
            }
        }
    }

    val HeartOutline: ImageVector by lazy {
        vector("AcoustiQHeartOutline") {
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 20.1f)
                lineTo(10.85f, 19.05f)
                curveTo(5.9f, 14.55f, 3f, 11.9f, 3f, 8.65f)
                curveTo(3f, 6.05f, 5.05f, 4f, 7.65f, 4f)
                curveTo(9.15f, 4f, 10.6f, 4.7f, 11.5f, 5.8f)
                lineTo(12f, 6.42f)
                lineTo(12.5f, 5.8f)
                curveTo(13.4f, 4.7f, 14.85f, 4f, 16.35f, 4f)
                curveTo(18.95f, 4f, 21f, 6.05f, 21f, 8.65f)
                curveTo(21f, 11.9f, 18.1f, 14.55f, 13.15f, 19.05f)
                close()
            }
        }
    }

    val FlameOutline: ImageVector by lazy {
        vector("AcoustiQFlameOutline") {
            path(
                stroke = Ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12.7f, 2.8f)
                curveTo(12.9f, 4.6f, 12.4f, 6.2f, 11.4f, 7.4f)
                curveTo(10.7f, 8.2f, 9.6f, 8.6f, 8.7f, 8.3f)
                curveTo(7.8f, 8.0f, 7.3f, 7.1f, 7.3f, 6.1f)
                curveTo(5.5f, 8.0f, 4.5f, 10.4f, 4.5f, 13.1f)
                curveTo(4.5f, 17.2f, 7.9f, 20.5f, 12.0f, 20.5f)
                curveTo(16.1f, 20.5f, 19.5f, 17.2f, 19.5f, 13.1f)
                curveTo(19.5f, 9.2f, 17.0f, 5.2f, 12.7f, 2.8f)
                close()
            }
            path(
                stroke = Ink,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12.2f, 12.2f)
                curveTo(12.8f, 13.2f, 13.2f, 14.2f, 13.2f, 15.2f)
                curveTo(13.2f, 16.5f, 12.2f, 17.6f, 11.0f, 17.6f)
                curveTo(9.8f, 17.6f, 8.8f, 16.6f, 8.8f, 15.3f)
                curveTo(8.8f, 14.1f, 9.6f, 13.1f, 10.6f, 12.4f)
            }
        }
    }

    val PlayOffOutline: ImageVector by lazy {
        vector("AcoustiQPlayOffOutline") {
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.2f, 4.2f)
                lineTo(19.8f, 19.8f)
            }
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.5f, 6.4f)
                verticalLineTo(5.9f)
                curveTo(7.5f, 5.0f, 8.5f, 4.5f, 9.3f, 5.0f)
                lineTo(18.2f, 11.0f)
                curveTo(18.9f, 11.5f, 18.9f, 12.5f, 18.2f, 13.0f)
                lineTo(16.3f, 14.3f)
            }
            path(
                stroke = Ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.5f, 10.6f)
                verticalLineTo(18.1f)
                curveTo(7.5f, 19.0f, 8.5f, 19.5f, 9.3f, 19.0f)
                lineTo(14.2f, 15.7f)
            }
        }
    }

    private fun androidx.compose.ui.graphics.vector.PathBuilder.addCutoutBar(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
    ) {
        val r = radius.coerceAtMost((right - left) / 2f).coerceAtMost((bottom - top) / 2f)
        moveTo(left + r, top)
        horizontalLineTo(right - r)
        curveTo(right, top, right, top + r, right, top + r)
        verticalLineTo(bottom - r)
        curveTo(right, bottom, right - r, bottom, right - r, bottom)
        horizontalLineTo(left + r)
        curveTo(left, bottom, left, bottom - r, left, bottom - r)
        verticalLineTo(top + r)
        curveTo(left, top, left + r, top, left + r, top)
        close()
    }

    private inline fun vector(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()
}
