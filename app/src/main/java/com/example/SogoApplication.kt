package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.core.graphics.drawable.toDrawable
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import coil.size.Dimension
import coil.size.pxOrElse
import com.example.ads.AdMobManager
import com.example.call.CallRingtonePlayer

class SogoApplication : Application(), ImageLoaderFactory {

    val adMobManager: AdMobManager by lazy { AdMobManager(this) }
    val callRingtonePlayer: CallRingtonePlayer by lazy { CallRingtonePlayer.shared(this) }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("sogo_image_cache"))
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(DataUriFetcherFactory())
            }
            .crossfade(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        // Initialize Google Mobile Ads SDK early only when prior UMP consent already permits ads;
        // otherwise MainActivity gathers consent first via AdMobConsentController.
        adMobManager.initializeIfConsented()
        callRingtonePlayer.warmUpConfigAsync()
    }

    private class DataUriFetcherFactory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!data.scheme.equals("data", ignoreCase = true)) return null
            return Fetcher {
                val raw = data.toString()
                val commaIdx = raw.indexOf(',')
                require(commaIdx > 0) { "Malformed data URI" }
                val header = raw.substring(0, commaIdx)
                val payload = raw.substring(commaIdx + 1)
                val bytes = if (header.contains(";base64", ignoreCase = true)) {
                    Base64.decode(payload, Base64.DEFAULT)
                } else {
                    payload.toByteArray()
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                val requestedWidth = options.size.width.pxOrElse { 2048 }
                val requestedHeight = options.size.height.pxOrElse { 2048 }
                val targetMaxSide = maxOf(requestedWidth, requestedHeight).coerceIn(256, 2048)

                var sampleSize = 1
                while (maxSide > targetMaxSide && (maxSide / (sampleSize * 2)) >= targetMaxSide) {
                    sampleSize *= 2
                }
                val useHighQualityColor = targetMaxSide > 512 ||
                    options.size.width is Dimension.Undefined ||
                    options.size.height is Dimension.Undefined
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = if (useHighQualityColor) {
                        Bitmap.Config.ARGB_8888
                    } else {
                        Bitmap.Config.RGB_565
                    }
                }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    ?: error("Unable to decode base64 profile image")
                DrawableResult(
                    drawable = bitmap.toDrawable(options.context.resources),
                    isSampled = sampleSize > 1,
                    dataSource = DataSource.MEMORY
                )
            }
        }
    }

    companion object {
        private const val TAG = "SogoApplication"
    }
}
