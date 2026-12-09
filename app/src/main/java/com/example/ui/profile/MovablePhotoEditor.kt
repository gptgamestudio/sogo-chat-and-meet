package com.example.ui.profile

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun MovablePhotoEditorDialog(
    sourceBitmap: Bitmap,
    aspect: PhotoCropAspect,
    isSavingExternal: Boolean = false,
    onCancel: () -> Unit,
    onSaveCropped: (croppedBitmap: Bitmap) -> Unit
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) GoldLight else BurgundyPrimary
    val coroutineScope = rememberCoroutineScope()

    var zoom by remember(sourceBitmap, aspect) { mutableFloatStateOf(1f) }
    var panX by remember(sourceBitmap, aspect) { mutableFloatStateOf(0f) }
    var panY by remember(sourceBitmap, aspect) { mutableFloatStateOf(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(300f) }
    var viewportHeightPx by remember { mutableFloatStateOf(300f) }
    var previewBitmap by remember(sourceBitmap, aspect) { mutableStateOf<Bitmap?>(null) }
    var isFinalizing by remember { mutableStateOf(false) }

    if (sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0) {
        return
    }

    val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
    val effectiveAspectRatio = remember(sourceBitmap, aspect) {
        if (aspect.fitWholeByDefault) {
            PhotoCropMath.computeActivityViewportAspectRatio(sourceBitmap.width, sourceBitmap.height)
        } else {
            aspect.aspectRatio
        }
    }

    LaunchedEffect(sourceBitmap, zoom, panX, panY, viewportWidthPx, viewportHeightPx, aspect) {
        if (sourceBitmap.isRecycled) return@LaunchedEffect
        val w = viewportWidthPx
        val h = viewportHeightPx
        val z = zoom
        val px = panX
        val py = panY
        val generated = withContext(Dispatchers.Default) {
            runCatching {
                ProfilePhotoHelper.createCroppedBitmap(
                    source = sourceBitmap,
                    viewportWidth = w,
                    viewportHeight = h,
                    zoom = z,
                    panX = px,
                    panY = py,
                    maxOutputDimension = when {
                        aspect == PhotoCropAspect.ACTIVITY_POST -> 480
                        aspect.isCircular -> 200
                        else -> 320
                    },
                    fitWholeByDefault = aspect.fitWholeByDefault
                )
            }.getOrNull()
        }
        if (generated != null) {
            previewBitmap = generated
        }
    }

    Dialog(
        onDismissRequest = { if (!isFinalizing && !isSavingExternal) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("movable_photo_editor_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, OutlineGold)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = aspect.title,
                            color = accentHeader,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = aspect.subtitle,
                            color = palette.textMuted,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(
                        onClick = onCancel,
                        enabled = !isFinalizing && !isSavingExternal,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("photo_editor_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close editor",
                            tint = palette.textMuted
                        )
                    }
                }

                // Interactive Pan & Zoom Viewport
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val density = LocalDensity.current
                    val maxViewportHeight = 280.dp
                    val naturalHeight = maxWidth / effectiveAspectRatio
                    val vpWidthDp = if (naturalHeight <= maxViewportHeight) {
                        maxWidth
                    } else {
                        maxViewportHeight * effectiveAspectRatio
                    }
                    val vpHeightDp = if (naturalHeight <= maxViewportHeight) {
                        naturalHeight
                    } else {
                        maxViewportHeight
                    }

                    Box(
                        modifier = Modifier
                            .size(width = vpWidthDp, height = vpHeightDp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black)
                            .border(1.5.dp, GoldAccent, RoundedCornerShape(16.dp))
                            .clipToBounds()
                            .testTag("photo_editor_viewport")
                    ) {
                        val viewW = with(density) { vpWidthDp.toPx() }.coerceAtLeast(1f)
                        val viewH = with(density) { vpHeightDp.toPx() }.coerceAtLeast(1f)
                        LaunchedEffect(viewW, viewH) {
                            if (viewportWidthPx != viewW || viewportHeightPx != viewH) {
                                viewportWidthPx = viewW
                                viewportHeightPx = viewH
                            }
                        }

                        val placement = PhotoCropMath.computePlacement(
                            sourceWidth = sourceBitmap.width,
                            sourceHeight = sourceBitmap.height,
                            viewportWidth = viewW,
                            viewportHeight = viewH,
                            zoom = zoom,
                            panX = panX,
                            panY = panY,
                            fitWholeByDefault = aspect.fitWholeByDefault
                        )

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(sourceBitmap, viewW, viewH, aspect) {
                                    detectTransformGestures { _, pan, gestureZoom, _ ->
                                        val prevZoom = zoom
                                        val nextZoom = PhotoCropMath.clampZoom(prevZoom * gestureZoom)
                                        val zoomScaleRatio = if (prevZoom > 0f) nextZoom / prevZoom else 1f
                                        val updated = PhotoCropMath.computePlacement(
                                            sourceWidth = sourceBitmap.width,
                                            sourceHeight = sourceBitmap.height,
                                            viewportWidth = viewW,
                                            viewportHeight = viewH,
                                            zoom = nextZoom,
                                            panX = panX * zoomScaleRatio + pan.x,
                                            panY = panY * zoomScaleRatio + pan.y,
                                            fitWholeByDefault = aspect.fitWholeByDefault
                                        )
                                        zoom = updated.clampedZoom
                                        panX = updated.clampedPanX
                                        panY = updated.clampedPanY
                                    }
                                }
                        ) {
                        drawImage(
                            image = imageBitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(imageBitmap.width, imageBitmap.height),
                            dstOffset = IntOffset(
                                placement.leftPx.roundToInt(),
                                placement.topPx.roundToInt()
                            ),
                            dstSize = IntSize(
                                placement.widthPx.roundToInt().coerceAtLeast(1),
                                placement.heightPx.roundToInt().coerceAtLeast(1)
                            )
                        )

                        // Overlay cutout guide + rule-of-thirds gridlines
                        if (aspect.isCircular) {
                            val scrimPath = Path().apply {
                                fillType = PathFillType.EvenOdd
                                addRect(Rect(Offset.Zero, Size(size.width, size.height)))
                                val radius = minOf(size.width, size.height) / 2f
                                addOval(
                                    Rect(
                                        center = Offset(size.width / 2f, size.height / 2f),
                                        radius = radius
                                    )
                                )
                            }
                            drawPath(path = scrimPath, color = Color.Black.copy(alpha = 0.56f))
                            drawCircle(
                                color = GoldLight,
                                radius = minOf(size.width, size.height) / 2f,
                                center = Offset(size.width / 2f, size.height / 2f),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        } else {
                            val borderPath = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        rect = Rect(Offset.Zero, Size(size.width, size.height)),
                                        cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
                                    )
                                )
                            }
                            drawPath(
                                path = borderPath,
                                color = GoldLight.copy(alpha = 0.7f),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }

                        val thirdW = size.width / 3f
                        val thirdH = size.height / 3f
                        val gridColor = Color.White.copy(alpha = 0.22f)
                        val strokePx = 1.dp.toPx()
                        drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokePx)
                        drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokePx)
                        drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokePx)
                        drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokePx)
                        }
                    }
                }

                // Zoom In / Slider / Zoom Out
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            val (nextZ, nextX, nextY) = PhotoCropMath.applyZoomStep(
                                currentZoom = zoom,
                                zoomDelta = -PhotoCropMath.ZOOM_STEP,
                                panX = panX,
                                panY = panY,
                                sourceWidth = sourceBitmap.width,
                                sourceHeight = sourceBitmap.height,
                                viewportWidth = viewportWidthPx,
                                viewportHeight = viewportHeightPx,
                                fitWholeByDefault = aspect.fitWholeByDefault
                            )
                            zoom = nextZ
                            panX = nextX
                            panY = nextY
                        },
                        enabled = zoom > PhotoCropMath.MIN_ZOOM && !isFinalizing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("photo_editor_zoom_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomOut,
                            contentDescription = "Zoom out",
                            tint = accentHeader
                        )
                    }

                    Slider(
                        value = zoom,
                        onValueChange = { nextValue ->
                            val (nextZ, nextX, nextY) = PhotoCropMath.applyZoomStep(
                                currentZoom = zoom,
                                zoomDelta = nextValue - zoom,
                                panX = panX,
                                panY = panY,
                                sourceWidth = sourceBitmap.width,
                                sourceHeight = sourceBitmap.height,
                                viewportWidth = viewportWidthPx,
                                viewportHeight = viewportHeightPx,
                                fitWholeByDefault = aspect.fitWholeByDefault
                            )
                            zoom = nextZ
                            panX = nextX
                            panY = nextY
                        },
                        valueRange = PhotoCropMath.MIN_ZOOM..PhotoCropMath.MAX_ZOOM,
                        colors = SliderDefaults.colors(
                            thumbColor = GoldAccent,
                            activeTrackColor = BurgundyPrimary,
                            inactiveTrackColor = palette.outline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_editor_zoom_slider")
                    )

                    IconButton(
                        onClick = {
                            val (nextZ, nextX, nextY) = PhotoCropMath.applyZoomStep(
                                currentZoom = zoom,
                                zoomDelta = PhotoCropMath.ZOOM_STEP,
                                panX = panX,
                                panY = panY,
                                sourceWidth = sourceBitmap.width,
                                sourceHeight = sourceBitmap.height,
                                viewportWidth = viewportWidthPx,
                                viewportHeight = viewportHeightPx,
                                fitWholeByDefault = aspect.fitWholeByDefault
                            )
                            zoom = nextZ
                            panX = nextX
                            panY = nextY
                        },
                        enabled = zoom < PhotoCropMath.MAX_ZOOM && !isFinalizing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("photo_editor_zoom_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = "Zoom in",
                            tint = accentHeader
                        )
                    }
                }

                // Center & Reset Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            panX = 0f
                            panY = 0f
                        },
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("photo_editor_center_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = null,
                            tint = accentHeader,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Center", color = palette.textPrimary, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            zoom = 1f
                            panX = 0f
                            panY = 0f
                        },
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("photo_editor_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = accentHeader,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset Position",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Live Final Crop Preview Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_editor_live_preview_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val preview = previewBitmap
                        if (preview != null && !preview.isRecycled) {
                            if (aspect.isCircular) {
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = "Final circular crop preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, GoldAccent, CircleShape)
                                )
                            } else {
                                val previewAspect = (preview.width.toFloat() / preview.height.coerceAtLeast(1).toFloat())
                                    .coerceIn(0.6f, 2.2f)
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = "Final photo crop preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .height(64.dp)
                                        .aspectRatio(previewAspect, matchHeightConstraintsFirst = true)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.5.dp, GoldAccent, RoundedCornerShape(10.dp))
                                )
                            }
                        }
                        val cropRect = PhotoCropMath.computeCropRect(
                            sourceWidth = sourceBitmap.width,
                            sourceHeight = sourceBitmap.height,
                            viewportWidth = viewportWidthPx,
                            viewportHeight = viewportHeightPx,
                            zoom = zoom,
                            panX = panX,
                            panY = panY,
                            fitWholeByDefault = aspect.fitWholeByDefault
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FINAL CROP PREVIEW",
                                color = accentHeader,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (aspect == PhotoCropAspect.ACTIVITY_POST) {
                                    "Zoom ${"%.2f".format(zoom)}x • ${cropRect.width}×${cropRect.height} crop • Matches published post"
                                } else {
                                    "Zoom ${"%.2f".format(zoom)}x • Exact result saved to your profile"
                                },
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Cancel & Save Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = onCancel,
                        enabled = !isFinalizing && !isSavingExternal,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("photo_editor_cancel_button")
                    ) {
                        Text("Cancel", color = palette.textMuted, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            if (isFinalizing || isSavingExternal) return@Button
                            isFinalizing = true
                            val w = viewportWidthPx
                            val h = viewportHeightPx
                            val z = zoom
                            val px = panX
                            val py = panY
                            coroutineScope.launch {
                                try {
                                    val finalBitmap = withContext(Dispatchers.Default) {
                                        runCatching {
                                            ProfilePhotoHelper.createCroppedBitmap(
                                                source = sourceBitmap,
                                                viewportWidth = w,
                                                viewportHeight = h,
                                                zoom = z,
                                                panX = px,
                                                panY = py,
                                                maxOutputDimension = aspect.outputMaxDimension,
                                                fitWholeByDefault = aspect.fitWholeByDefault
                                            )
                                        }.getOrNull()
                                    }
                                    if (finalBitmap != null && !finalBitmap.isRecycled) {
                                        onSaveCropped(finalBitmap)
                                    } else if (!sourceBitmap.isRecycled) {
                                        onSaveCropped(sourceBitmap)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } finally {
                                    isFinalizing = false
                                }
                            }
                        },
                        enabled = !isFinalizing && !isSavingExternal,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BurgundyPrimary,
                            contentColor = TextWhite
                        ),
                        border = BorderStroke(1.dp, GoldAccent),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("photo_editor_save_button")
                    ) {
                        if (isFinalizing || isSavingExternal) {
                            CircularProgressIndicator(
                                color = GoldLight,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = "Save Photo",
                                color = GoldLight,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
