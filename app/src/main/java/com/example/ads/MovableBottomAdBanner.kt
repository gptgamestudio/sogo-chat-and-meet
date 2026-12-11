package com.example.ads

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.LocalSogoPalette
import android.util.Log
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.math.roundToInt

/**
 * Compact adaptive AdMob banner anchored at the bottom of the screen by default and freely
 * draggable up and down via touch within safe screen bounds.
 * Keeps the underlying AdView alive across keyboard/call transitions (paused & GONE while hidden)
 * so WebView thrashing crashes never occur and loaded ads reappear immediately.
 */
@Composable
fun MovableBottomAdBanner(
    bannerUnitId: String,
    isSdkReady: Boolean = true,
    canRequestAds: Boolean = true,
    isHidden: Boolean = false,
    isNetworkOnline: Boolean = true,
    networkReconnectToken: Long = 0L,
    defaultBottomPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    testBannerViewFactory: ((android.content.Context) -> View)? = null
) {
    if (bannerUnitId.isBlank()) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val shouldHide = isHidden || !canRequestAds || imeBottomPx > 0
    val currentShouldHide by rememberUpdatedState(shouldHide)
    val currentIsNetworkOnline by rememberUpdatedState(isNetworkOnline)

    val palette = LocalSogoPalette.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bannerScope = rememberCoroutineScope()

    var adViewRef by remember(bannerUnitId) { mutableStateOf<View?>(null) }
    var isReleased by remember(bannerUnitId) { mutableStateOf(false) }
    var hasEverBeenEligible by remember(bannerUnitId) {
        mutableStateOf(canRequestAds && isSdkReady)
    }
    if (canRequestAds && isSdkReady && !hasEverBeenEligible) {
        hasEverBeenEligible = true
    }
    var bannerRetryCount by remember(bannerUnitId) { mutableIntStateOf(0) }
    var retryTrigger by remember(bannerUnitId) { mutableIntStateOf(0) }
    var retryJob by remember(bannerUnitId) { mutableStateOf<Job?>(null) }
    var hasLoadedOnce by remember(bannerUnitId) { mutableStateOf(false) }
    var isLoadingAd by remember(bannerUnitId) { mutableStateOf(false) }
    var hasLoadFailed by remember(bannerUnitId) { mutableStateOf(false) }
    var lastPausedState by remember(bannerUnitId) { mutableStateOf<Boolean?>(null) }
    var previousOnlineState by remember(bannerUnitId) { mutableStateOf(isNetworkOnline) }
    var lastHandledReconnectToken by remember(bannerUnitId) { mutableStateOf(networkReconnectToken) }

    var previousShouldHide by remember(bannerUnitId) { mutableStateOf(shouldHide) }
    var adContainerMeasured by remember(bannerUnitId) { mutableStateOf(false) }

    LaunchedEffect(shouldHide) {
        val unhidden = previousShouldHide && !shouldHide
        previousShouldHide = shouldHide
        if (shouldHide && !hasLoadedOnce) {
            isLoadingAd = false
        }
        if (unhidden && !hasLoadedOnce && !isLoadingAd) {
            bannerRetryCount = 0
            hasLoadFailed = false
            retryTrigger++
        }
    }

    LaunchedEffect(defaultBottomPadding) {
        if (!hasLoadedOnce && !isLoadingAd && !shouldHide && isNetworkOnline && canRequestAds && isSdkReady) {
            bannerRetryCount = 0
            retryTrigger++
        }
    }

    LaunchedEffect(isLoadingAd, hasLoadedOnce, shouldHide, isNetworkOnline) {
        if (isLoadingAd && !hasLoadedOnce && !shouldHide && isNetworkOnline) {
            delay(20_000L)
            if (isLoadingAd && !hasLoadedOnce && !isReleased) {
                isLoadingAd = false
                hasLoadFailed = true
                retryTrigger++
            }
        }
    }

    LaunchedEffect(isNetworkOnline, networkReconnectToken) {
        val recoveredOnline = !previousOnlineState && isNetworkOnline
        val handoffOccurred = networkReconnectToken > lastHandledReconnectToken && isNetworkOnline
        previousOnlineState = isNetworkOnline
        if (networkReconnectToken > lastHandledReconnectToken) {
            lastHandledReconnectToken = networkReconnectToken
        }
        if (recoveredOnline || handoffOccurred) {
            retryJob?.cancel()
            retryJob = null
            bannerRetryCount = 0
            hasLoadFailed = false
            if (!hasLoadedOnce && !isLoadingAd) {
                retryTrigger++
            }
        }
    }

    LaunchedEffect(isSdkReady, canRequestAds, shouldHide, isNetworkOnline, adViewRef, adContainerMeasured, retryTrigger) {
        val adView = adViewRef
        if (isSdkReady &&
            canRequestAds &&
            !shouldHide &&
            isNetworkOnline &&
            adView != null &&
            !isReleased &&
            !hasLoadedOnce &&
            !isLoadingAd
        ) {
            isLoadingAd = true
            hasLoadFailed = false
            try {
                adView.visibility = View.VISIBLE
                if (adView is AdView) {
                    adView.resume()
                    adView.requestLayout()
                    // Ensure AndroidView is attached and has finished measuring non-zero bounds before loadAd()
                    var layoutWaitCount = 0
                    while (
                        (adView.width <= 0 || adView.height <= 0 || !adView.isAttachedToWindow) &&
                        layoutWaitCount < 50
                    ) {
                        if (layoutWaitCount % 10 == 0) {
                            adView.requestLayout()
                        }
                        delay(32)
                        layoutWaitCount++
                    }
                    yield()
                    if (!isReleased &&
                        !shouldHide &&
                        isNetworkOnline &&
                        adView.width > 0 &&
                        adView.height > 0 &&
                        adView.isAttachedToWindow
                    ) {
                        adView.loadAd(AdRequest.Builder().build())
                    } else {
                        isLoadingAd = false
                        if (!isReleased && !shouldHide && isNetworkOnline && !hasLoadedOnce) {
                            delay(400L)
                            retryTrigger++
                        }
                    }
                } else {
                    isLoadingAd = false
                    hasLoadFailed = false
                    bannerRetryCount = 0
                    hasLoadedOnce = true
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                isLoadingAd = false
                throw ce
            } catch (_: Throwable) {
                isLoadingAd = false
                hasLoadFailed = true
            }
        }
    }

    DisposableEffect(lifecycleOwner, adViewRef, shouldHide) {
        val adView = adViewRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    bannerRetryCount = 0
                    if (adView != null && !isReleased) {
                        if (!shouldHide) {
                            if (adView is AdView) {
                                runCatching { adView.resume() }
                            }
                            if (!hasLoadedOnce && !isLoadingAd) {
                                retryTrigger++
                            }
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isReleased && adView is AdView) {
                        runCatching { adView.pause() }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var offsetY by remember { mutableFloatStateOf(0f) }
    var bannerHeightPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val containerHeightPx = constraints.maxHeight.toFloat()
        val maxAllowedWidthDp = (maxWidth.value - 16f).coerceAtLeast(280f)
        // Leave >= 4dp headroom so +4px pixel-rounding cushion never gets clamped below AdSize width
        val availableWidthDp = (maxAllowedWidthDp.toInt() - 4).coerceIn(280, 360)
        val adaptiveAdSize = remember(context, availableWidthDp) {
            runCatching {
                AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, availableWidthDp)
            }.getOrElse { AdSize.BANNER }
        }
        val adWidthDp = remember(adaptiveAdSize, context, density, availableWidthDp, maxAllowedWidthDp) {
            runCatching {
                val wPx = adaptiveAdSize.getWidthInPixels(context)
                if (wPx > 0) {
                    with(density) { (wPx + 4).toDp() }.coerceIn(availableWidthDp.dp, maxAllowedWidthDp.dp)
                } else {
                    availableWidthDp.dp
                }
            }.getOrElse { availableWidthDp.dp }
        }
        val adHeightDp = remember(adaptiveAdSize, context, density) {
            runCatching {
                val hPx = adaptiveAdSize.getHeightInPixels(context)
                if (hPx > 0) with(density) { (hPx + 2).toDp() } else 54.dp
            }.getOrElse { 54.dp }
        }
        val maxDragUpPx = -((containerHeightPx - bannerHeightPx).coerceAtLeast(0f))

        LaunchedEffect(maxDragUpPx) {
            offsetY = AdMobConfig.clampBannerOffsetY(offsetY, maxDragUpPx)
        }

        val showVisualChrome = hasLoadedOnce && !shouldHide
        val showLoadingSlot = !hasLoadedOnce && !shouldHide && isSdkReady && canRequestAds && isNetworkOnline
        val keepAdMeasured = !shouldHide
        val headerShape = RoundedCornerShape(
            topStart = 10.dp,
            topEnd = 10.dp
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp + defaultBottomPadding),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = if (keepAdMeasured) {
                    Modifier
                        .width(adWidthDp)
                        .offset { IntOffset(0, offsetY.roundToInt()) }
                        .onSizeChanged {
                            val newHeight = it.height.toFloat()
                            if (bannerHeightPx != newHeight) {
                                bannerHeightPx = newHeight
                            }
                        }
                        .then(
                            if (showVisualChrome) {
                                Modifier
                                    .background(palette.surface.copy(alpha = 0.96f))
                                    .border(1.dp, palette.gold.copy(alpha = 0.45f))
                                    .pointerInput(maxDragUpPx) {
                                        detectVerticalDragGestures { change, dragAmount ->
                                            change.consume()
                                            offsetY = AdMobConfig.clampBannerOffsetY(
                                                rawOffsetY = offsetY + dragAmount,
                                                maxDragUpPx = maxDragUpPx
                                            )
                                        }
                                    }
                            } else if (showLoadingSlot) {
                                Modifier
                                    .background(palette.surface.copy(alpha = 0.88f), RoundedCornerShape(10.dp))
                                    .border(1.dp, palette.gold.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                            } else {
                                Modifier
                            }
                        )
                        .testTag("movable_ad_banner")
                } else {
                    Modifier.size(0.dp)
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (showVisualChrome) {
                        // Slim draggable header strip to move banner up/down via touch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .background(palette.surfaceVariant.copy(alpha = 0.9f), headerShape)
                                .padding(horizontal = 10.dp)
                                .semantics {
                                    contentDescription = "Move ad banner up or down"
                                }
                                .testTag("ad_banner_drag_handle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "AD",
                                color = palette.textMuted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(28.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(palette.gold.copy(alpha = 0.8f))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.DragHandle,
                                    contentDescription = "Drag ad banner up or down",
                                    tint = palette.gold,
                                    modifier = Modifier.size(14.dp)
                                )
                            }

                            if (offsetY < -12f) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { offsetY = 0f }
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                        .testTag("ad_banner_dock_bottom_button"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Down",
                                        color = palette.goldSoft,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Dock ad banner back to bottom",
                                        tint = palette.goldSoft,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Move ↕",
                                    color = palette.textMuted,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }

                    Box(
                        modifier = if (keepAdMeasured) {
                            Modifier
                                .width(adWidthDp)
                                .height(adHeightDp)
                                .onSizeChanged { size ->
                                    adContainerMeasured = size.width > 0 && size.height > 0
                                }
                        } else {
                            Modifier
                                .size(0.dp)
                                .onSizeChanged {
                                    adContainerMeasured = false
                                }
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        if (showLoadingSlot) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(adHeightDp)
                                    .padding(horizontal = 12.dp)
                                    .testTag("ad_banner_loading_slot"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "AD",
                                        color = palette.gold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (hasLoadFailed && !isLoadingAd) {
                                            "Sponsored banner retrying…"
                                        } else {
                                            "Loading banner ad…"
                                        },
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                if (hasLoadFailed && !isLoadingAd) {
                                    Text(
                                        text = "Retry",
                                        color = palette.goldSoft,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                retryJob?.cancel()
                                                retryJob = null
                                                bannerRetryCount = 0
                                                hasLoadFailed = false
                                                retryTrigger++
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("ad_banner_retry_button")
                                    )
                                }
                            }
                        }

                        if (testBannerViewFactory != null || hasEverBeenEligible) {
                            AndroidView(
                                modifier = if (keepAdMeasured) {
                                    Modifier
                                        .width(adWidthDp)
                                        .height(adHeightDp)
                                } else {
                                    Modifier.size(0.dp)
                                },
                                factory = { ctx ->
                                    try {
                                        isReleased = false
                                        if (testBannerViewFactory != null) {
                                            testBannerViewFactory(ctx).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                                visibility = if (!currentShouldHide) View.VISIBLE else View.GONE
                                            }.also { created ->
                                                adViewRef = created
                                            }
                                        } else {
                                            AdView(ctx).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                                setAdSize(adaptiveAdSize)
                                                adUnitId = bannerUnitId
                                                visibility = if (currentShouldHide) View.GONE else View.VISIBLE
                                                adListener = object : AdListener() {
                                                    override fun onAdLoaded() {
                                                        if (isReleased || adViewRef !== this@apply) return
                                                        retryJob?.cancel()
                                                        retryJob = null
                                                        isLoadingAd = false
                                                        hasLoadFailed = false
                                                        bannerRetryCount = 0
                                                        hasLoadedOnce = true
                                                        this@apply.visibility = if (currentShouldHide) View.GONE else View.VISIBLE
                                                        this@apply.requestLayout()
                                                        this@apply.invalidate()
                                                    }

                                                    override fun onAdFailedToLoad(error: LoadAdError) {
                                                        if (isReleased || adViewRef !== this@apply) return
                                                        isLoadingAd = false
                                                        Log.w(
                                                            TAG,
                                                            "Banner ad failed to load: code=${error.code}, message=${error.message}"
                                                        )
                                                        if (!hasLoadedOnce) {
                                                            hasLoadFailed = true
                                                            this@apply.visibility = if (currentShouldHide) View.GONE else View.VISIBLE
                                                        }
                                                        if (!hasLoadedOnce && currentIsNetworkOnline) {
                                                            if (bannerRetryCount < MAX_BANNER_RETRIES) {
                                                                bannerRetryCount++
                                                            }
                                                            val delayMs = when (bannerRetryCount) {
                                                                1 -> 3_000L
                                                                2 -> 6_000L
                                                                3 -> 10_000L
                                                                4 -> 15_000L
                                                                in 5 until MAX_BANNER_RETRIES -> (10_000L * bannerRetryCount).coerceAtMost(45_000L)
                                                                else -> 60_000L
                                                            }
                                                            retryJob?.cancel()
                                                            retryJob = bannerScope.launch {
                                                                delay(delayMs)
                                                                if (!isReleased && adViewRef === this@apply && !hasLoadedOnce && currentIsNetworkOnline) {
                                                                    retryTrigger++
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }.also { created ->
                                                adViewRef = created
                                            }
                                        }
                                    } catch (_: Throwable) {
                                        android.widget.FrameLayout(ctx)
                                    }
                                },
                                update = { view ->
                                    if (!isReleased) {
                                        val desiredVis = if (shouldHide) View.GONE else View.VISIBLE
                                        val becameVisible = view.visibility != desiredVis && desiredVis == View.VISIBLE
                                        if (view.visibility != desiredVis) {
                                            view.visibility = desiredVis
                                        }
                                        if (becameVisible) {
                                            view.requestLayout()
                                            view.invalidate()
                                            view.post {
                                                if (!isReleased && view.visibility == View.VISIBLE) {
                                                    view.requestLayout()
                                                    view.invalidate()
                                                }
                                            }
                                        }
                                        if (view is AdView && lastPausedState != shouldHide) {
                                            lastPausedState = shouldHide
                                            runCatching {
                                                if (shouldHide) view.pause() else view.resume()
                                            }
                                        } else if (lastPausedState != shouldHide) {
                                            lastPausedState = shouldHide
                                        }
                                    }
                                },
                                onRelease = { view ->
                                    isReleased = true
                                    isLoadingAd = false
                                    retryJob?.cancel()
                                    retryJob = null
                                    if (view is AdView) {
                                        runCatching {
                                            view.adListener = object : AdListener() {}
                                            view.pause()
                                            view.destroy()
                                        }
                                    }
                                    if (adViewRef === view) {
                                        adViewRef = null
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val TAG = "MovableBottomAdBanner"
private const val MAX_BANNER_RETRIES = 16
