/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.social

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dd3boh.outertune.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

@Composable
fun AvatarCropDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }

    var rotationDeg by remember(uri) { mutableIntStateOf(0) }
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var pan by remember(uri) { mutableStateOf(Offset.Zero) }
    var activeViewportPx by remember(uri) { mutableFloatStateOf(0f) }

    LaunchedEffect(uri) {
        loadFailed = false
        val loaded = withContext(Dispatchers.IO) { loadOrientedBitmap(context, uri, maxSide = 1440) }
        sourceBitmap = loaded
        if (loaded == null) loadFailed = true
    }

    DisposableEffect(sourceBitmap) {
        val bmp = sourceBitmap
        onDispose {
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!exporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(18.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.social_crop_avatar_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { if (!exporting) onDismiss() }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.dismiss),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val cropSizeDp = minOf(maxWidth, 300.dp)
                    val cropSizePx = with(LocalDensity.current) { cropSizeDp.toPx() }
                    LaunchedEffect(cropSizePx) {
                        activeViewportPx = cropSizePx
                    }
                    val bmp = sourceBitmap

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(cropSizeDp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black),
                    ) {
                        when {
                            loadFailed -> {
                                Text(
                                    text = stringResource(R.string.social_upload_failed),
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }

                            bmp == null -> {
                                CircularProgressIndicator(color = Color.White)
                            }

                            else -> {
                                val clampAndUpdate: (Float, Offset, Int) -> Unit = { newZoom, newPan, rot ->
                                    val boundedZoom = newZoom.coerceIn(1f, 4f)
                                    zoom = boundedZoom
                                    pan = clampPan(
                                        bitmapWidth = bmp.width,
                                        bitmapHeight = bmp.height,
                                        viewportPx = cropSizePx,
                                        rotationDeg = rot,
                                        zoom = boundedZoom,
                                        candidatePan = newPan,
                                    )
                                }

                                val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(bmp, rotationDeg, cropSizePx) {
                                            detectTransformGestures { _, panDelta, zoomDelta, _ ->
                                                clampAndUpdate(
                                                    zoom * zoomDelta,
                                                    pan + panDelta,
                                                    rotationDeg,
                                                )
                                            }
                                        },
                                ) {
                                    val matrix = buildCropMatrix(
                                        bitmapWidth = bmp.width,
                                        bitmapHeight = bmp.height,
                                        viewportPx = cropSizePx,
                                        rotationDeg = rotationDeg,
                                        zoom = zoom,
                                        pan = pan,
                                    )
                                    drawIntoCanvas { canvas ->
                                        canvas.nativeCanvas.drawBitmap(bmp, matrix, paint)
                                    }

                                    val circlePath = Path().apply {
                                        addOval(Rect(0f, 0f, size.width, size.height))
                                    }
                                    clipPath(circlePath, clipOp = ClipOp.Difference) {
                                        drawRect(Color.Black.copy(alpha = 0.58f))
                                    }
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.85f),
                                        radius = size.minDimension / 2f - 1.dp.toPx(),
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                }

                                LaunchedEffect(rotationDeg, cropSizePx, bmp) {
                                    pan = clampPan(bmp.width, bmp.height, cropSizePx, rotationDeg, zoom, pan)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.social_crop_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        enabled = sourceBitmap != null && !exporting,
                        onClick = { rotationDeg = (rotationDeg + 270) % 360 },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.RotateLeft,
                            contentDescription = stringResource(R.string.social_crop_rotate_left),
                        )
                    }
                    FilledTonalIconButton(
                        enabled = sourceBitmap != null && !exporting,
                        onClick = {
                            rotationDeg = 0
                            zoom = 1f
                            pan = Offset.Zero
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.reset),
                        )
                    }
                    FilledTonalIconButton(
                        enabled = sourceBitmap != null && !exporting,
                        onClick = { rotationDeg = (rotationDeg + 90) % 360 },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                            contentDescription = stringResource(R.string.social_crop_rotate_right),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        enabled = !exporting,
                        onClick = onDismiss,
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    val fallbackViewportPx = with(LocalDensity.current) { 300.dp.toPx() }
                    Button(
                        enabled = sourceBitmap != null && !exporting,
                        onClick = {
                            val bmp = sourceBitmap ?: return@Button
                            val exportViewportPx = if (activeViewportPx > 0f) activeViewportPx else fallbackViewportPx
                            exporting = true
                            scope.launch {
                                val bytes = withContext(Dispatchers.IO) {
                                    renderCroppedAvatarJpeg(
                                        bitmap = bmp,
                                        viewportPx = exportViewportPx,
                                        rotationDeg = rotationDeg,
                                        zoom = zoom,
                                        pan = pan,
                                    )
                                }
                                exporting = false
                                onConfirm(bytes)
                            }
                        },
                    ) {
                        if (exporting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        }
    }
}

private fun rotatedDimensions(width: Int, height: Int, rotationDeg: Int): Pair<Float, Float> {
    val norm = ((rotationDeg % 360) + 360) % 360
    return if (norm == 90 || norm == 270) {
        height.toFloat() to width.toFloat()
    } else {
        width.toFloat() to height.toFloat()
    }
}

private fun clampPan(
    bitmapWidth: Int,
    bitmapHeight: Int,
    viewportPx: Float,
    rotationDeg: Int,
    zoom: Float,
    candidatePan: Offset,
): Offset {
    if (viewportPx <= 0f) return Offset.Zero
    val (rw, rh) = rotatedDimensions(bitmapWidth, bitmapHeight, rotationDeg)
    val baseScale = max(viewportPx / rw, viewportPx / rh)
    val totalScale = baseScale * zoom
    val maxX = ((rw * totalScale - viewportPx) / 2f).coerceAtLeast(0f)
    val maxY = ((rh * totalScale - viewportPx) / 2f).coerceAtLeast(0f)
    return Offset(
        x = candidatePan.x.coerceIn(-maxX, maxX),
        y = candidatePan.y.coerceIn(-maxY, maxY),
    )
}

private fun buildCropMatrix(
    bitmapWidth: Int,
    bitmapHeight: Int,
    viewportPx: Float,
    rotationDeg: Int,
    zoom: Float,
    pan: Offset,
    targetPx: Float = viewportPx,
): Matrix {
    val (rw, rh) = rotatedDimensions(bitmapWidth, bitmapHeight, rotationDeg)
    val baseScale = max(viewportPx / rw, viewportPx / rh)
    val scaleFactor = if (viewportPx > 0f) targetPx / viewportPx else 1f
    val totalScale = baseScale * zoom * scaleFactor
    return Matrix().apply {
        postTranslate(-bitmapWidth / 2f, -bitmapHeight / 2f)
        postRotate(rotationDeg.toFloat())
        postScale(totalScale, totalScale)
        postTranslate(targetPx / 2f + pan.x * scaleFactor, targetPx / 2f + pan.y * scaleFactor)
    }
}

private fun renderCroppedAvatarJpeg(
    bitmap: Bitmap,
    viewportPx: Float,
    rotationDeg: Int,
    zoom: Float,
    pan: Offset,
    outputSize: Int = 512,
    quality: Int = 88,
): ByteArray {
    val outBitmap = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(outBitmap)
    canvas.drawColor(android.graphics.Color.BLACK)
    val matrix = buildCropMatrix(
        bitmapWidth = bitmap.width,
        bitmapHeight = bitmap.height,
        viewportPx = viewportPx,
        rotationDeg = rotationDeg,
        zoom = zoom,
        pan = pan,
        targetPx = outputSize.toFloat(),
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(bitmap, matrix, paint)
    val out = ByteArrayOutputStream()
    outBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(70, 95), out)
    outBitmap.recycle()
    return out.toByteArray()
}

private fun loadOrientedBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > maxSide * 2 || bounds.outHeight / sample > maxSide * 2) {
        sample *= 2
    }
    val decoded = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null

    val exifOrientation = runCatching {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    val matrix = Matrix()
    when (exifOrientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
    }

    return if (!matrix.isIdentity) {
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
        }
    } else {
        decoded
    }
}
