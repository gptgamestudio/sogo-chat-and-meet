package com.example.ui.profile

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.ImageLoader
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.example.data.model.GalleryPhoto
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.MatteBlackBackground
import com.example.ui.theme.MatteBlackSurface
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.launch
import kotlin.math.abs

object GalleryZoomMath {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f
    const val DOUBLE_TAP_ZOOM = 2.5f
    const val ZOOM_THRESHOLD = 1.02f

    fun clampZoom(zoom: Float): Float = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun isZoomed(zoom: Float): Boolean = zoom > ZOOM_THRESHOLD

    fun computeFittedSize(viewportSize: IntSize, contentSize: Size): Size {
        val vpW = viewportSize.width.toFloat()
        val vpH = viewportSize.height.toFloat()
        if (vpW <= 0f || vpH <= 0f) return Size.Zero
        if (contentSize.width <= 0f || contentSize.height <= 0f) {
            return Size(vpW, vpH)
        }
        val fitScale = minOf(vpW / contentSize.width, vpH / contentSize.height)
        return Size(
            width = contentSize.width * fitScale,
            height = contentSize.height * fitScale
        )
    }

    fun clampPan(
        pan: Offset,
        zoom: Float,
        viewportSize: IntSize,
        contentSize: Size
    ): Offset {
        val safeZoom = clampZoom(zoom)
        if (safeZoom <= MIN_ZOOM || viewportSize.width <= 0 || viewportSize.height <= 0) {
            return Offset.Zero
        }
        val fitted = computeFittedSize(viewportSize, contentSize)
        val scaledW = fitted.width * safeZoom
        val scaledH = fitted.height * safeZoom
        val maxPanX = ((scaledW - viewportSize.width.toFloat()) / 2f).coerceAtLeast(0f)
        val maxPanY = ((scaledH - viewportSize.height.toFloat()) / 2f).coerceAtLeast(0f)
        return Offset(
            x = pan.x.coerceIn(-maxPanX, maxPanX),
            y = pan.y.coerceIn(-maxPanY, maxPanY)
        )
    }

    fun computeDoubleTapTransform(
        currentZoom: Float,
        tapOffset: Offset,
        viewportSize: IntSize,
        contentSize: Size,
        targetZoom: Float = DOUBLE_TAP_ZOOM
    ): Pair<Float, Offset> {
        if (isZoomed(currentZoom)) {
            return MIN_ZOOM to Offset.Zero
        }
        val nextZoom = clampZoom(targetZoom)
        if (viewportSize.width <= 0 || viewportSize.height <= 0) {
            return nextZoom to Offset.Zero
        }
        val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
        val rawPan = (center - tapOffset) * (nextZoom - MIN_ZOOM)
        val clampedPan = clampPan(
            pan = rawPan,
            zoom = nextZoom,
            viewportSize = viewportSize,
            contentSize = contentSize
        )
        return nextZoom to clampedPan
    }

    fun isPhotoOwnedByViewer(photo: GalleryPhoto, viewerUserId: String?): Boolean {
        val cleanViewerId = viewerUserId?.trim().orEmpty()
        if (cleanViewerId.isEmpty()) return false
        val photoOwnerId = photo.userId.trim()
        return photoOwnerId.isEmpty() || photoOwnerId == cleanViewerId
    }
}

@Composable
fun GalleryThumbnailCard(
    photo: GalleryPhoto,
    index: Int,
    canDelete: Boolean,
    onOpenViewer: (Int) -> Unit,
    onRequestDelete: ((GalleryPhoto) -> Unit)? = null,
    height: Dp = 132.dp,
    imageLoader: ImageLoader = LocalContext.current.imageLoader,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val context = LocalContext.current
    var retryNonce by remember(photo.photoId, photo.photoUrl) { mutableIntStateOf(0) }
    val precomputedAspect = remember(photo.photoUrl) {
        ProfilePhotoHelper.inspectDataUriDimensions(photo.photoUrl)?.aspectRatio
    }

    val request = remember(photo.photoUrl, retryNonce, context) {
        ImageRequest.Builder(context)
            .data(photo.photoUrl)
            .size(560)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(true)
            .setParameter("retry_nonce", retryNonce, memoryCacheKey = null)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = request,
        imageLoader = imageLoader,
        filterQuality = FilterQuality.High
    )
    val painterState = painter.state

    val resolvedAspect = remember(precomputedAspect, painterState) {
        val intrinsic = (painterState as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
        val intrinsicAspect = if (intrinsic != null && intrinsic.width > 0f && intrinsic.height > 0f) {
            intrinsic.width / intrinsic.height
        } else {
            null
        }
        (intrinsicAspect ?: precomputedAspect ?: 1f).coerceIn(0.68f, 1.75f)
    }

    Box(
        modifier = modifier
            .height(height)
            .aspectRatio(resolvedAspect, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(14.dp))
            .background(MatteBlackSurface.copy(alpha = 0.9f))
            .border(1.dp, OutlineGold.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .clickable { onOpenViewer(index) }
            .testTag("gallery_thumbnail_$index")
    ) {
        Image(
            painter = painter,
            contentDescription = photo.caption?.takeIf { it.isNotBlank() }
                ?: "Gallery photo ${index + 1}, tap to open full screen",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        when (painterState) {
            is AsyncImagePainter.State.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MatteBlackSurface.copy(alpha = 0.6f))
                        .testTag("gallery_thumbnail_loading_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = GoldAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            is AsyncImagePainter.State.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.surfaceVariant.copy(alpha = 0.92f))
                        .padding(8.dp)
                        .testTag("gallery_thumbnail_error_$index"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = "Failed to load gallery thumbnail",
                        tint = palette.textMuted,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap to inspect",
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            else -> Unit
        }

        if (canDelete && onRequestDelete != null) {
            IconButton(
                onClick = { onRequestDelete(photo) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .testTag("gallery_thumbnail_delete_$index")
            ) {
                Surface(
                    color = MatteBlackSurface.copy(alpha = 0.88f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.55f)),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Remove photo ${index + 1}",
                            tint = AlertRed,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FullScreenGalleryViewerDialog(
    photos: List<GalleryPhoto>,
    initialIndex: Int,
    canDelete: Boolean,
    viewerUserId: String?,
    onDismiss: () -> Unit,
    onDeletePhoto: (GalleryPhoto) -> Unit = {},
    imageLoader: ImageLoader = LocalContext.current.imageLoader
) {
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val safeInitialIndex = initialIndex.coerceIn(0, photos.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitialIndex,
        pageCount = { photos.size }
    )
    val coroutineScope = rememberCoroutineScope()
    val pageZoomLevels = remember { mutableStateMapOf<Int, Float>() }
    val pageResetTriggers = remember { mutableStateMapOf<Int, Int>() }
    var pendingDeletePhoto by remember { mutableStateOf<GalleryPhoto?>(null) }

    LaunchedEffect(photos.size) {
        if (photos.isEmpty()) {
            onDismiss()
        } else if (pagerState.currentPage >= photos.size) {
            pagerState.scrollToPage(photos.lastIndex)
        }
    }

    BackHandler {
        if (pendingDeletePhoto != null) {
            pendingDeletePhoto = null
        } else {
            onDismiss()
        }
    }

    val currentPageIndex = pagerState.currentPage.coerceIn(0, photos.lastIndex)
    val currentPhoto = photos[currentPageIndex]
    val currentZoom = pageZoomLevels[currentPageIndex] ?: GalleryZoomMath.MIN_ZOOM
    val isCurrentPageZoomed = GalleryZoomMath.isZoomed(currentZoom)
    val canDeleteCurrentPhoto = canDelete &&
        GalleryZoomMath.isPhotoOwnedByViewer(currentPhoto, viewerUserId)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MatteBlackBackground)
                .testTag("full_screen_gallery_viewer")
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = !isCurrentPageZoomed,
                key = { index -> photos.getOrNull(index)?.photoId?.ifBlank { "idx_$index" } ?: "idx_$index" },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("gallery_viewer_pager")
            ) { pageIndex ->
                val photo = photos[pageIndex]
                val isCurrentPage = pagerState.currentPage == pageIndex
                val resetSignal = pageResetTriggers[pageIndex] ?: 0
                ZoomableGalleryPage(
                    photo = photo,
                    pageIndex = pageIndex,
                    isCurrentPage = isCurrentPage,
                    resetSignal = resetSignal,
                    imageLoader = imageLoader,
                    onZoomChanged = { updatedZoom ->
                        pageZoomLevels[pageIndex] = updatedZoom
                    }
                )
            }

            // Top bar overlay (Counter, Zoom badge, Owner Delete, Close)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.78f),
                                Color.Black.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MatteBlackSurface.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.75f))
                        ) {
                            Text(
                                text = "${currentPageIndex + 1}/${photos.size}",
                                color = GoldLight,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                                    .testTag("gallery_viewer_counter")
                            )
                        }

                        if (isCurrentPageZoomed) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = BurgundyPrimary.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, GoldAccent),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable {
                                        pageResetTriggers[currentPageIndex] =
                                            (pageResetTriggers[currentPageIndex] ?: 0) + 1
                                    }
                                    .testTag("gallery_viewer_zoom_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomOutMap,
                                        contentDescription = "Reset zoom",
                                        tint = GoldLight,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${"%.1f".format(currentZoom)}x • Reset",
                                        color = TextWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canDeleteCurrentPhoto) {
                            IconButton(
                                onClick = { pendingDeletePhoto = currentPhoto },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MatteBlackSurface.copy(alpha = 0.85f))
                                    .border(1.dp, AlertRed.copy(alpha = 0.65f), CircleShape)
                                    .testTag("gallery_viewer_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete photo",
                                    tint = AlertRed
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MatteBlackSurface.copy(alpha = 0.88f))
                                .border(1.dp, OutlineGold.copy(alpha = 0.8f), CircleShape)
                                .testTag("gallery_viewer_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close photo viewer",
                                tint = TextWhite
                            )
                        }
                    }
                }
            }

            // Bottom bar overlay (Prev/Next + Caption)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.45f),
                                Color.Black.copy(alpha = 0.84f)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            if (currentPageIndex > 0) {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(currentPageIndex - 1)
                                }
                            }
                        },
                        enabled = currentPageIndex > 0,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                MatteBlackSurface.copy(
                                    alpha = if (currentPageIndex > 0) 0.85f else 0.35f
                                )
                            )
                            .border(
                                1.dp,
                                if (currentPageIndex > 0) OutlineGold.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.15f),
                                CircleShape
                            )
                            .testTag("gallery_viewer_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous photo",
                            tint = if (currentPageIndex > 0) GoldLight else TextMuted
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val caption = currentPhoto.caption?.trim().orEmpty()
                        if (caption.isNotEmpty()) {
                            Text(
                                text = caption,
                                color = TextWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("gallery_viewer_caption")
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        Text(
                            text = if (isCurrentPageZoomed) {
                                "Drag to pan • Double-tap to reset"
                            } else {
                                "Swipe to browse • Pinch or double-tap to zoom"
                            },
                            color = TextWhite.copy(alpha = 0.7f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    IconButton(
                        onClick = {
                            if (currentPageIndex < photos.lastIndex) {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(currentPageIndex + 1)
                                }
                            }
                        },
                        enabled = currentPageIndex < photos.lastIndex,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                MatteBlackSurface.copy(
                                    alpha = if (currentPageIndex < photos.lastIndex) 0.85f else 0.35f
                                )
                            )
                            .border(
                                1.dp,
                                if (currentPageIndex < photos.lastIndex) OutlineGold.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.15f),
                                CircleShape
                            )
                            .testTag("gallery_viewer_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next photo",
                            tint = if (currentPageIndex < photos.lastIndex) GoldLight else TextMuted
                        )
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDeletePhoto
    if (deleteTarget != null && canDelete && GalleryZoomMath.isPhotoOwnedByViewer(deleteTarget, viewerUserId)) {
        GalleryDeleteConfirmDialog(
            onConfirm = {
                pendingDeletePhoto = null
                onDeletePhoto(deleteTarget)
            },
            onDismiss = { pendingDeletePhoto = null }
        )
    }
}

@Composable
fun GalleryDeleteConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) GoldLight else BurgundyPrimary
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        modifier = Modifier.testTag("gallery_delete_confirm_dialog"),
        title = {
            Text(
                text = "Delete Photo?",
                color = accentHeader,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Text(
                text = "Are you sure you want to permanently remove this photo from your SOGO gallery?",
                color = palette.textMuted,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("gallery_delete_confirm_button")
            ) {
                Text("Delete", color = AlertRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("gallery_delete_cancel_button")
            ) {
                Text("Cancel", color = palette.textPrimary)
            }
        }
    )
}

@Composable
private fun ZoomableGalleryPage(
    photo: GalleryPhoto,
    pageIndex: Int,
    isCurrentPage: Boolean,
    resetSignal: Int,
    imageLoader: ImageLoader,
    onZoomChanged: (Float) -> Unit
) {
    val context = LocalContext.current
    var retryNonce by remember(photo.photoId, photo.photoUrl) { mutableIntStateOf(0) }
    var zoom by remember(photo.photoId) { mutableFloatStateOf(GalleryZoomMath.MIN_ZOOM) }
    var pan by remember(photo.photoId) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    val request = remember(photo.photoUrl, retryNonce, context) {
        ImageRequest.Builder(context)
            .data(photo.photoUrl)
            .size(CoilSize.ORIGINAL)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .setParameter("retry_nonce", retryNonce, memoryCacheKey = null)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = request,
        imageLoader = imageLoader,
        filterQuality = FilterQuality.High
    )
    val painterState = painter.state

    val contentSize = remember(painterState) {
        val intrinsic = (painterState as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
        if (intrinsic != null && intrinsic.width > 0f && intrinsic.height > 0f) {
            intrinsic
        } else {
            Size.Zero
        }
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && (zoom != GalleryZoomMath.MIN_ZOOM || pan != Offset.Zero)) {
            zoom = GalleryZoomMath.MIN_ZOOM
            pan = Offset.Zero
            onZoomChanged(GalleryZoomMath.MIN_ZOOM)
        }
    }

    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) {
            zoom = GalleryZoomMath.MIN_ZOOM
            pan = Offset.Zero
            onZoomChanged(GalleryZoomMath.MIN_ZOOM)
        }
    }

    LaunchedEffect(viewportSize, contentSize) {
        if (zoom > GalleryZoomMath.MIN_ZOOM && viewportSize.width > 0 && viewportSize.height > 0) {
            pan = GalleryZoomMath.clampPan(
                pan = pan,
                zoom = zoom,
                viewportSize = viewportSize,
                contentSize = contentSize
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { newSize -> viewportSize = newSize }
            .semantics {
                stateDescription = "zoom_${"%.2f".format(zoom)}"
            }
            .pointerInput(photo.photoId, viewportSize, contentSize) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        val (nextZoom, nextPan) = GalleryZoomMath.computeDoubleTapTransform(
                            currentZoom = zoom,
                            tapOffset = tapOffset,
                            viewportSize = viewportSize,
                            contentSize = contentSize
                        )
                        zoom = nextZoom
                        pan = nextPan
                        onZoomChanged(nextZoom)
                    }
                )
            }
            .pointerInput(photo.photoId, viewportSize, contentSize) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val canceled = event.changes.any { it.isConsumed }
                        if (canceled) break

                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                        val isPinching = pressedCount >= 2 && (abs(zoomChange - 1f) > 0.001f || centroidSize > 0f)
                        val currentlyZoomed = GalleryZoomMath.isZoomed(zoom)

                        if (isPinching || currentlyZoomed) {
                            val nextZoom = GalleryZoomMath.clampZoom(zoom * zoomChange)
                            val scaleRatio = if (zoom > 0f) nextZoom / zoom else 1f
                            val nextPan = GalleryZoomMath.clampPan(
                                pan = pan * scaleRatio + panChange,
                                zoom = nextZoom,
                                viewportSize = viewportSize,
                                contentSize = contentSize
                            )
                            zoom = nextZoom
                            pan = nextPan
                            onZoomChanged(nextZoom)

                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .testTag("gallery_viewer_page_$pageIndex"),
        contentAlignment = Alignment.Center
    ) {
        when (painterState) {
            is AsyncImagePainter.State.Loading -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("gallery_viewer_loading")
                ) {
                    CircularProgressIndicator(
                        color = GoldAccent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "Loading high-res photo…",
                        color = TextWhite.copy(alpha = 0.85f),
                        fontSize = 13.sp
                    )
                }
            }
            is AsyncImagePainter.State.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .padding(24.dp)
                        .testTag("gallery_viewer_error")
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = "Unable to load photo",
                        tint = GoldAccent,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Could not load this photo",
                        color = TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Check your connection or try reloading.",
                        color = TextWhite.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = { retryNonce++ },
                        border = BorderStroke(1.dp, GoldAccent),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = BurgundyPrimary.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("gallery_viewer_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = GoldLight,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", color = GoldLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                Image(
                    painter = painter,
                    contentDescription = photo.caption?.takeIf { it.isNotBlank() }
                        ?: "Full-screen gallery photo ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                        }
                        .testTag("gallery_viewer_image_$pageIndex")
                )
            }
        }
    }
}
