package com.clashprojects.acoustiq.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Interactive pan-zoom square cropper for Artist profile photos (circle guide) and
 * Playlist covers (rounded-square guide), saving cropped JPEG output to app-internal storage.
 */
@Composable
fun ImageCropperDialog(
    sourceUri: Uri,
    title: String,
    circleGuide: Boolean,
    onCropped: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var bitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(sourceUri) { mutableStateOf(false) }
    var isSaving by remember(sourceUri) { mutableStateOf(false) }

    var zoom by remember(sourceUri) { mutableFloatStateOf(1f) }
    var offsetX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var viewportPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(sourceUri) {
        loadFailed = false
        val decoded = withContext(Dispatchers.IO) {
            decodeOrientedBitmap(context, sourceUri, maxDim = 1600)
        }
        if (decoded == null) {
            loadFailed = true
        } else {
            bitmap = decoded
        }
    }

    DisposableEffect(bitmap) {
        val current = bitmap
        onDispose {
            if (current != null && !current.isRecycled) {
                current.recycle()
            }
        }
    }

    fun clampOffsets(rawX: Float, rawY: Float, currentZoom: Float): Pair<Float, Float> {
        val bmp = bitmap ?: return 0f to 0f
        if (viewportPx <= 0f) return 0f to 0f
        val baseScale = max(viewportPx / bmp.width.toFloat(), viewportPx / bmp.height.toFloat())
        val scaledW = bmp.width * baseScale * currentZoom
        val scaledH = bmp.height * baseScale * currentZoom
        val maxX = ((scaledW - viewportPx) / 2f).coerceAtLeast(0f)
        val maxY = ((scaledH - viewportPx) / 2f).coerceAtLeast(0f)
        return rawX.coerceIn(-maxX, maxX) to rawY.coerceIn(-maxY, maxY)
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.64f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isSaving) onDismiss() },
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .border(0.75.dp, colors.hairline, RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Pinch to zoom · Drag to frame",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                            color = colors.textSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.textPrimary.copy(alpha = 0.08f))
                            .border(0.5.dp, colors.hairline, CircleShape)
                            .clickable(enabled = !isSaving, onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(272.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0D0E12))
                        .onSizeChanged { size ->
                            viewportPx = size.width.toFloat()
                        }
                        .pointerInput(bitmap) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                val (clampedX, clampedY) = clampOffsets(
                                    rawX = offsetX + pan.x,
                                    rawY = offsetY + pan.y,
                                    currentZoom = nextZoom,
                                )
                                zoom = nextZoom
                                offsetX = clampedX
                                offsetY = clampedY
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val loaded = bitmap
                    when {
                        loadFailed -> {
                            Text(
                                text = "Could not load image",
                                style = AcoustiQTypography.RowSubtitle,
                                color = colors.fakeCoral,
                            )
                        }
                        loaded == null -> {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        else -> {
                            val imageBitmap = remember(loaded) { loaded.asImageBitmap() }
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = zoom
                                        scaleY = zoom
                                        translationX = offsetX
                                        translationY = offsetY
                                    },
                            )
                            ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                                val guidePath = Path().apply {
                                    if (circleGuide) {
                                        addOval(Rect(Offset.Zero, size))
                                    } else {
                                        val r = 20.dp.toPx()
                                        addRoundRect(
                                            RoundRect(
                                                rect = Rect(Offset.Zero, size),
                                                cornerRadius = CornerRadius(r, r),
                                            ),
                                        )
                                    }
                                }
                                clipPath(guidePath, clipOp = ClipOp.Difference) {
                                    drawRect(Color.Black.copy(alpha = 0.56f))
                                }
                                drawPath(
                                    path = guidePath,
                                    color = Color.White.copy(alpha = 0.72f),
                                    style = Stroke(width = 1.5.dp.toPx()),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            zoom = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        enabled = bitmap != null && !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceElevated,
                            contentColor = colors.textPrimary,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Text(text = "Reset", fontWeight = FontWeight.Medium)
                    }
                    Button(
                        onClick = {
                            val loaded = bitmap ?: return@Button
                            if (viewportPx <= 0f || isSaving) return@Button
                            isSaving = true
                            val saveZoom = zoom
                            val saveOffX = offsetX
                            val saveOffY = offsetY
                            val saveViewport = viewportPx
                            scope.launch {
                                val resultUri = withContext(Dispatchers.IO) {
                                    saveCroppedBitmap(
                                        context = context,
                                        source = loaded,
                                        viewportPx = saveViewport,
                                        zoom = saveZoom,
                                        offsetX = saveOffX,
                                        offsetY = saveOffY,
                                        outputSizePx = 512,
                                    )
                                }
                                isSaving = false
                                if (resultUri != null) {
                                    onCropped(resultUri)
                                }
                            }
                        },
                        enabled = bitmap != null && !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(44.dp),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                color = colors.onAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Spacer(modifier = Modifier.size(0.dp))
                            Text(text = "Apply Crop", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

private fun decodeOrientedBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
        sampleSize *= 2
    }

    val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(
            stream,
            null,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        )
    } ?: return null

    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        else -> return decoded
    }

    return runCatching {
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    }.getOrElse { decoded }
}

private fun saveCroppedBitmap(
    context: Context,
    source: Bitmap,
    viewportPx: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    outputSizePx: Int,
): Uri? = runCatching {
    val outBitmap = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBitmap)
    val outSize = outputSizePx.toFloat()
    val ratio = outSize / viewportPx.coerceAtLeast(1f)
    val baseScale = max(outSize / source.width.toFloat(), outSize / source.height.toFloat())
    val totalScale = baseScale * zoom

    val matrix = Matrix().apply {
        postTranslate(-source.width / 2f, -source.height / 2f)
        postScale(totalScale, totalScale)
        postTranslate(outSize / 2f + offsetX * ratio, outSize / 2f + offsetY * ratio)
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(source, matrix, paint)

    val dir = File(context.filesDir, "covers").apply { mkdirs() }
    val outFile = File(dir, "crop_${System.currentTimeMillis()}.jpg")
    FileOutputStream(outFile).use { fos ->
        outBitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
    }
    outBitmap.recycle()
    Uri.fromFile(outFile)
}.getOrNull()
