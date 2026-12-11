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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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

    val palette = LocalSogoPalette.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bannerScope = rememberCoroutineScope()

    var adViewRef by remember(bannerUnitId) { mutableStateOf<View?>(null) }
    var isReleased by remember(bannerUnitId) { mutableStateOf(false) }
    var bannerRetryCount by remember(bannerUnitId) { mutableIntStateOf(0) }
    var retryTrigger by remember(bannerUnitId) { mutableIntStateOf(0) }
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
        if (unhidden && !hasLoadedOnce && !isLoadingAd) {
            bannerRetryCount = 0
            hasLoadFailed = false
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
                adView.visibility = if (hasLoadedOnce) View.VISIBLE else View.INVISIBLE
                if (adView is AdView) {
                    adView.resume()
                    // Ensure AndroidView has finished measuring non-zero bounds before loadAd()
                    var layoutWaitCount = 0
                    while ((adView.width <= 0 || adView.height <= 0) && layoutWaitCount < 30) {
                        delay(32)
                        layoutWaitCount++
                    }
                    yield()
                    if (!isReleased && !shouldHide && isNetworkOnline && adView.width > 0 && adView.height > 0) {
                        adView.loadAd(AdRequest.Builder().build())
                    } else {
                        isLoadingAd = false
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
        val availableWidthDp = (maxWidth.value - 16f).toInt().coerceIn(280, 360)
        val adaptiveAdSize = remember(context, availableWidthDp) {
            runCatching {
                AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, availableWidthDp)
            }.getOrElse { AdSize.BANNER }
        }
        val adHeightDp = remember(adaptiveAdSize, context) {
            runCatching {
                val hPx = adaptiveAdSize.getHeightInPixels(context)
                if (hPx > 0) (hPx / context.resources.displayMetrics.density).dp else 50.dp
            }.getOrElse { 50.dp }
        }
        val maxDragUpPx = -((containerHeightPx - bannerHeightPx).coerceAtLeast(0f))

        LaunchedEffect(maxDragUpPx) {
            offsetY = AdMobConfig.clampBannerOffsetY(offsetY, maxDragUpPx)
        }

        val showVisualChrome = hasLoadedOnce && !shouldHide
        val keepAdMeasured = !shouldHide
        val bannerShape = RoundedCornerShape(
            topStart = 12.dp,
            topEnd = 12.dp,
            bottomStart = 10.dp,
            bottomEnd = 10.dp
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
                        .width(availableWidthDp.dp)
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
                                    .shadow(6.dp, bannerShape)
                                    .clip(bannerShape)
                                    .background(palette.surface.copy(alpha = 0.96f), bannerShape)
                                    .border(1.dp, palette.gold.copy(alpha = 0.45f), bannerShape)
                                    .pointerInput(maxDragUpPx) {
                                        detectVerticalDragGestures { change, dragAmount ->
                                            change.consume()
                                            offsetY = AdMobConfig.clampBannerOffsetY(
                                                rawOffsetY = offsetY + dragAmount,
                                                maxDragUpPx = maxDragUpPx
                                            )
                                        }
                                    }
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
                                .background(palette.surfaceVariant.copy(alpha = 0.85f))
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
                                .width(availableWidthDp.dp)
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
                        AndroidView(
                            modifier = if (keepAdMeasured) {
                                Modifier
                                    .width(availableWidthDp.dp)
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
                                                ViewGroup.LayoutParams.WRAP_CONTENT
                                            )
                                            visibility = if (keepAdMeasured) View.VISIBLE else View.GONE
                                        }.also { created ->
                                            adViewRef = created
                                        }
                                    } else {
                                        AdView(ctx).apply {
                                            layoutParams = ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.WRAP_CONTENT
                                            )
                                            setAdSize(adaptiveAdSize)
                                            adUnitId = bannerUnitId
                                            visibility = when {
                                                shouldHide -> View.GONE
                                                hasLoadedOnce -> View.VISIBLE
                                                else -> View.INVISIBLE
                                            }
                                            adListener = object : AdListener() {
                                                override fun onAdLoaded() {
                                                    if (isReleased || adViewRef !== this@apply) return
                                                    isLoadingAd = false
                                                    hasLoadFailed = false
                                                    bannerRetryCount = 0
                                                    hasLoadedOnce = true
                                                    this@apply.visibility = if (shouldHide) View.GONE else View.VISIBLE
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
                                                        this@apply.visibility = if (shouldHide) View.GONE else View.INVISIBLE
                                                    }
                                                    if (bannerRetryCount < MAX_BANNER_RETRIES && isNetworkOnline) {
                                                        bannerRetryCount++
                                                        val delayMs = (15_000L * bannerRetryCount).coerceAtMost(90_000L)
                                                        bannerScope.launch {
                                                            delay(delayMs)
                                                            if (!isReleased && adViewRef === this@apply && !hasLoadedOnce && isNetworkOnline) {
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
                                    val desiredVis = when {
                                        shouldHide -> View.GONE
                                        hasLoadedOnce -> View.VISIBLE
                                        else -> View.INVISIBLE
                                    }
                                    if (view.visibility != desiredVis) {
                                        view.visibility = desiredVis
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

private const val TAG = "MovableBottomAdBanner"
private const val MAX_BANNER_RETRIES = 12
