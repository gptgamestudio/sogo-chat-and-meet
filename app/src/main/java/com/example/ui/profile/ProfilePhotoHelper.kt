package com.example.ui.profile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

data class ImageDimensions(
    val width: Int,
    val height: Int
) {
    val aspectRatio: Float
        get() = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1).toFloat()
}

object ProfilePhotoHelper {
    const val MAX_FIRESTORE_PHOTO_URI_LENGTH = 60_000
    const val ACTIVITY_MAX_DIMENSION = 1080
    private const val TAG = "ProfilePhotoHelper"

    fun createCameraOutputUri(context: Context): Uri {
        val photosDir = File(context.cacheDir, "profile_photos").apply {
            if (!exists()) mkdirs()
        }
        val imageFile = File(photosDir, "profile_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
    }

    fun inspectDataUriDimensions(imageUri: String?): ImageDimensions? {
        if (imageUri.isNullOrBlank() || !imageUri.startsWith("data:image/")) return null
        val commaIndex = imageUri.indexOf(',')
        if (commaIndex <= 0 || commaIndex >= imageUri.lastIndex) return null
        return try {
            val base64Part = imageUri.substring(commaIndex + 1)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                ImageDimensions(boundsOpts.outWidth, boundsOpts.outHeight)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun processImageUriToDataUri(context: Context, uri: Uri): String? {
        return withContext(Dispatchers.IO) {
            try {
                val oriented = decodeUriToOrientedBitmap(context, uri, maxSideTarget = ACTIVITY_MAX_DIMENSION)
                    ?: return@withContext null
                val encoded = encodeBitmapHighestClarityUnderLimit(
                    bitmap = oriented,
                    initialMaxDimension = ACTIVITY_MAX_DIMENSION
                )
                if (!oriented.isRecycled) {
                    oriented.recycle()
                }
                encoded
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to process picked/captured photo URI: ${t.message}")
                null
            }
        }
    }

    suspend fun loadEditableBitmap(context: Context, uri: Uri): Bitmap? {
        return withContext(Dispatchers.IO) {
            try {
                decodeUriToOrientedBitmap(context, uri, maxSideTarget = 1600)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to load editable bitmap: ${t.message}")
                null
            }
        }
    }

    suspend fun saveTempDraftBitmap(context: Context, bitmap: Bitmap): String? {
        return withContext(Dispatchers.IO) {
            try {
                if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return@withContext null
                val dir = File(context.cacheDir, "profile_photos").apply {
                    if (!exists()) mkdirs()
                }
                val file = File(dir, "editor_draft_${System.currentTimeMillis()}.jpg")
                file.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                file.absolutePath
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
    }

    suspend fun loadBitmapFromFilePath(path: String): Bitmap? {
        return withContext(Dispatchers.IO) {
            try {
                val file = File(path)
                if (!file.exists() || file.length() <= 0L) return@withContext null
                decodeFileOrientedBitmap(file, maxSideTarget = 1600)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun createCroppedBitmap(
        source: Bitmap,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        maxOutputDimension: Int = ACTIVITY_MAX_DIMENSION,
        fitWholeByDefault: Boolean = false
    ): Bitmap {
        require(!source.isRecycled && source.width > 0 && source.height > 0) {
            "Source bitmap is unavailable for cropping."
        }
        val cropRect = PhotoCropMath.computeCropRect(
            sourceWidth = source.width,
            sourceHeight = source.height,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            zoom = zoom,
            panX = panX,
            panY = panY,
            fitWholeByDefault = fitWholeByDefault
        )
        val cropped = Bitmap.createBitmap(
            source,
            cropRect.left,
            cropRect.top,
            cropRect.width,
            cropRect.height
        )
        val scale = (maxOutputDimension.toFloat() / maxOf(cropped.width, cropped.height))
            .coerceAtMost(1f)
        if (scale >= 0.999f) {
            return cropped
        }
        val targetW = (cropped.width * scale).toInt().coerceAtLeast(1)
        val targetH = (cropped.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (scaled !== cropped && cropped !== source && !cropped.isRecycled) {
            cropped.recycle()
        }
        return scaled
    }

    suspend fun encodeBitmapToCompactDataUri(
        bitmap: Bitmap,
        maxDimension: Int = ACTIVITY_MAX_DIMENSION
    ): String? {
        return withContext(Dispatchers.IO) {
            try {
                encodeBitmapHighestClarityUnderLimit(bitmap, initialMaxDimension = maxDimension)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to encode bitmap to data URI: ${t.message}")
                null
            }
        }
    }

    internal fun encodeBytesToCompactDataUri(rawBytes: ByteArray): String? {
        val oriented = decodeOrientedBitmap(rawBytes, maxSideTarget = ACTIVITY_MAX_DIMENSION) ?: return null
        val encoded = encodeBitmapHighestClarityUnderLimit(
            bitmap = oriented,
            initialMaxDimension = ACTIVITY_MAX_DIMENSION
        )
        if (!oriented.isRecycled) {
            oriented.recycle()
        }
        return encoded
    }

    private fun encodeBitmapHighestClarityUnderLimit(
        bitmap: Bitmap,
        initialMaxDimension: Int
    ): String? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val nativeMaxSide = maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val ceiling = minOf(nativeMaxSide, initialMaxDimension.coerceAtLeast(64))
        val candidateMaxDims = listOf(ceiling, 920, 780, 660, 540, 440, 360, 280, 220)
            .filter { it <= ceiling }
            .ifEmpty { listOf(ceiling) }
            .distinct()

        val baos = ByteArrayOutputStream()
        for (dimIndex in candidateMaxDims.indices) {
            val targetMaxDim = candidateMaxDims[dimIndex]
            val scale = (targetMaxDim.toFloat() / nativeMaxSide).coerceAtMost(1f)
            val working = if (scale < 0.999f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }

            val qualities = if (dimIndex < candidateMaxDims.lastIndex) {
                listOf(90, 82, 74)
            } else {
                listOf(90, 82, 74, 62, 48, 34, 24, 18, 12)
            }

            for (quality in qualities) {
                baos.reset()
                working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val encoded = "data:image/jpeg;base64," +
                    Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= MAX_FIRESTORE_PHOTO_URI_LENGTH) {
                    Log.d(
                        TAG,
                        "Encoded photo ${bitmap.width}x${bitmap.height} -> ${working.width}x${working.height} q=$quality len=${encoded.length}"
                    )
                    if (working !== bitmap && !working.isRecycled) {
                        working.recycle()
                    }
                    return encoded
                }
            }

            if (working !== bitmap && !working.isRecycled) {
                working.recycle()
            }
        }
        return null
    }

    private fun decodeUriToOrientedBitmap(
        context: Context,
        uri: Uri,
        maxSideTarget: Int
    ): Bitmap? {
        val tempDir = File(context.cacheDir, "profile_photos").apply {
            if (!exists()) mkdirs()
        }
        val tempFile = File.createTempFile("decode_src_", ".tmp", tempDir)
        return try {
            val copiedBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                copyStreamToFile(input, tempFile)
            } ?: 0L
            if (copiedBytes <= 0L) return null
            decodeFileOrientedBitmap(tempFile, maxSideTarget)
        } finally {
            tempFile.delete()
        }
    }

    private fun copyStreamToFile(input: InputStream, target: File): Long {
        var total = 0L
        val buffer = ByteArray(16 * 1024)
        target.outputStream().use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                total += read
            }
        }
        return total
    }

    private fun decodeFileOrientedBitmap(file: File, maxSideTarget: Int): Bitmap? {
        val orientation = try {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = computeInitialSampleSize(
            srcWidth = boundsOpts.outWidth,
            srcHeight = boundsOpts.outHeight,
            maxSideTarget = maxSideTarget
        )

        var decoded: Bitmap? = null
        repeat(3) {
            if (decoded == null) {
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                try {
                    decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                } catch (_: OutOfMemoryError) {
                    sampleSize *= 2
                }
            }
        }
        val safeDecoded = decoded ?: return null
        val oriented = applyExifOrientation(safeDecoded, orientation)
        if (oriented !== safeDecoded && !safeDecoded.isRecycled) {
            safeDecoded.recycle()
        }
        return oriented
    }

    private fun computeInitialSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        maxSideTarget: Int
    ): Int {
        var sampleSize = 1
        val maxSide = maxOf(srcWidth, srcHeight)
        while ((maxSide / (sampleSize * 2)) >= maxSideTarget) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun decodeOrientedBitmap(rawBytes: ByteArray, maxSideTarget: Int): Bitmap? {
        val orientation = try {
            ExifInterface(ByteArrayInputStream(rawBytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = computeInitialSampleSize(
            srcWidth = boundsOpts.outWidth,
            srcHeight = boundsOpts.outHeight,
            maxSideTarget = maxSideTarget
        )

        var decoded: Bitmap? = null
        repeat(3) {
            if (decoded == null) {
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                try {
                    decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                } catch (_: OutOfMemoryError) {
                    sampleSize *= 2
                }
            }
        }
        val safeDecoded = decoded ?: return null

        val oriented = applyExifOrientation(safeDecoded, orientation)
        if (oriented !== safeDecoded && !safeDecoded.isRecycled) {
            safeDecoded.recycle()
        }
        return oriented
    }

    internal fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Throwable) {
            bitmap
        }
    }
}

class ProfilePhotoPickerController(
    val isProcessing: Boolean,
    val errorMessage: String?,
    val showSourceChooser: Boolean,
    val canReopenEditor: Boolean,
    val openChooser: () -> Unit,
    val dismissChooser: () -> Unit,
    val clearError: () -> Unit,
    val launchGalleryPicker: () -> Unit,
    val launchCameraCapture: () -> Unit,
    val reopenEditor: () -> Unit,
    val clearSessionSource: () -> Unit
)

@Composable
fun rememberProfilePhotoPickerController(
    cropAspect: PhotoCropAspect? = null,
    onPhotoReady: (String) -> Unit
): ProfilePhotoPickerController {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showSourceChooser by rememberSaveable { mutableStateOf(false) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionSourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sessionEditorDraftPath by rememberSaveable { mutableStateOf<String?>(null) }
    var isEditorVisible by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isEditorVisible, sessionEditorDraftPath) {
        if (cropAspect != null && isEditorVisible && sessionSourceBitmap == null) {
            val draftPath = sessionEditorDraftPath
            if (!draftPath.isNullOrBlank()) {
                val restored = ProfilePhotoHelper.loadBitmapFromFilePath(draftPath)
                if (restored != null) {
                    sessionSourceBitmap = restored
                } else {
                    isEditorVisible = false
                    sessionEditorDraftPath = null
                }
            } else {
                isEditorVisible = false
            }
        }
    }

    val clearSessionSource: () -> Unit = {
        isEditorVisible = false
        sessionSourceBitmap = null
        sessionEditorDraftPath?.let { path ->
            runCatching { File(path).delete() }
        }
        sessionEditorDraftPath = null
    }

    val handleResultUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isProcessing = true
                errorMessage = null
                try {
                    if (cropAspect != null) {
                        val loadedBitmap = ProfilePhotoHelper.loadEditableBitmap(context, uri)
                        if (loadedBitmap != null && !loadedBitmap.isRecycled) {
                            val previousDraft = sessionEditorDraftPath
                            sessionSourceBitmap = loadedBitmap
                            sessionEditorDraftPath = ProfilePhotoHelper.saveTempDraftBitmap(context, loadedBitmap)
                            previousDraft?.let { oldPath ->
                                if (oldPath != sessionEditorDraftPath) {
                                    runCatching { File(oldPath).delete() }
                                }
                            }
                            isEditorVisible = true
                        } else {
                            errorMessage = "Could not load selected photo. Please try another photo."
                        }
                    } else {
                        val compressedUri = ProfilePhotoHelper.processImageUriToDataUri(context, uri)
                        if (compressedUri != null) {
                            onPhotoReady(compressedUri)
                        } else {
                            errorMessage = "Could not load selected photo. Please try another photo."
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w("ProfilePhotoPicker", "Photo processing failed: ${t.message}")
                    errorMessage = "Could not load selected photo. Please try another photo."
                } finally {
                    isProcessing = false
                }
            }
        }
    }

    val editorBitmap = sessionSourceBitmap
    if (cropAspect != null && isEditorVisible && editorBitmap != null && !editorBitmap.isRecycled) {
        MovablePhotoEditorDialog(
            sourceBitmap = editorBitmap,
            aspect = cropAspect,
            isSavingExternal = isProcessing,
            onCancel = {
                isEditorVisible = false
            },
            onSaveCropped = { croppedBitmap ->
                coroutineScope.launch {
                    isProcessing = true
                    errorMessage = null
                    try {
                        val encoded = ProfilePhotoHelper.encodeBitmapToCompactDataUri(
                            bitmap = croppedBitmap,
                            maxDimension = cropAspect.outputMaxDimension
                        )
                        if (encoded != null) {
                            onPhotoReady(encoded)
                        } else {
                            errorMessage = "Could not compress cropped photo under upload size limit."
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.w("ProfilePhotoPicker", "Failed to save cropped photo: ${t.message}")
                        errorMessage = "Could not process cropped photo. Please try another photo."
                    } finally {
                        isEditorVisible = false
                        isProcessing = false
                    }
                }
            }
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handleResultUri
    )

    val fallbackGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handleResultUri
    )

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val capturedUri = pendingCameraUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            pendingCameraUriString = null
            if (success && capturedUri != null) {
                handleResultUri(capturedUri)
            } else if (capturedUri != null) {
                runCatching { context.contentResolver.delete(capturedUri, null, null) }
            }
        }
    )

    val startCameraCaptureInternal: () -> Unit = {
        try {
            val outputUri = ProfilePhotoHelper.createCameraOutputUri(context)
            pendingCameraUriString = outputUri.toString()
            takePictureLauncher.launch(outputUri)
        } catch (t: Throwable) {
            pendingCameraUriString = null
            Log.w("ProfilePhotoPicker", "Camera capture failed to launch: ${t.message}")
            errorMessage = "Unable to open camera on this device. Please choose a photo from your gallery."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                startCameraCaptureInternal()
            } else {
                errorMessage = "Camera permission is required to take a photo. You can still choose a photo from your gallery."
            }
        }
    )

    val launchGalleryPicker: () -> Unit = {
        showSourceChooser = false
        errorMessage = null
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (t: Throwable) {
            Log.w("ProfilePhotoPicker", "PickVisualMedia unavailable, falling back to GetContent: ${t.message}")
            try {
                fallbackGalleryLauncher.launch("image/*")
            } catch (_: Throwable) {
                errorMessage = "Unable to open photo gallery on this device."
            }
        }
    }

    val launchCameraCapture: () -> Unit = {
        showSourceChooser = false
        errorMessage = null
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPermission) {
            startCameraCaptureInternal()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    return ProfilePhotoPickerController(
        isProcessing = isProcessing,
        errorMessage = errorMessage,
        showSourceChooser = showSourceChooser,
        canReopenEditor = cropAspect != null && ((editorBitmap != null && !editorBitmap.isRecycled) || !sessionEditorDraftPath.isNullOrBlank()),
        openChooser = {
            errorMessage = null
            showSourceChooser = true
        },
        dismissChooser = { showSourceChooser = false },
        clearError = { errorMessage = null },
        launchGalleryPicker = launchGalleryPicker,
        launchCameraCapture = launchCameraCapture,
        reopenEditor = {
            if (cropAspect != null && ((sessionSourceBitmap != null && sessionSourceBitmap?.isRecycled == false) || !sessionEditorDraftPath.isNullOrBlank())) {
                isEditorVisible = true
            }
        },
        clearSessionSource = clearSessionSource
    )
}

@Composable
fun ProfilePhotoSourceDialog(
    onDismiss: () -> Unit,
    onChooseGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    title: String = "Update Profile Picture"
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) GoldLight else BurgundyPrimary
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = title,
                color = accentHeader,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Upload an existing picture from your gallery or snap a fresh photo with your camera.",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.surfaceVariant,
                    border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onChooseGallery() }
                        .testTag("photo_source_gallery_option")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Choose from Gallery",
                            tint = palette.gold,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Choose from Gallery",
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Uses Android Photo Picker (no storage permission needed)",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BurgundyPrimary.copy(alpha = if (palette.isDark) 0.35f else 0.9f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onTakePhoto() }
                        .testTag("photo_source_camera_option")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Take a Photo",
                            tint = GoldLight,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Take a Photo",
                                color = TextWhite,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Open camera and position before saving",
                                color = TextWhite.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textMuted)
            }
        }
    )
}
