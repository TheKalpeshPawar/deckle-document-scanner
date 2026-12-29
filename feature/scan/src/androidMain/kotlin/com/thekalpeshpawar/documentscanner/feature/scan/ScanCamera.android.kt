package com.thekalpeshpawar.documentscanner.feature.scan

import android.Manifest.permission.CAMERA
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import okio.ForwardingSource
import okio.Source
import okio.source

/** Size of a photo of about 12 megapixels. */
private val PHOTO_SIZE = Size(4000, 3000)

/** Folder in the cache for photos that are not saved as pages yet. */
private const val PHOTO_FOLDER = "photos"

private val logger = appLogger("Camera")

@Composable
internal actual fun rememberScanCamera(): ScanCamera? {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val camera = remember(context) {
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) CameraXScanCamera(context) else null
    } ?: return null

    var wasDenied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) { isGranted ->
        wasDenied = !isGranted
        camera.updatePermission(wasDenied)
    }
    camera.onRequestPermission = { launcher.launch(CAMERA) }
    remember(camera) { camera.updatePermission(wasDenied) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { camera.updatePermission(wasDenied) }
    if (camera.permission == CameraPermission.GRANTED) {
        LaunchedEffect(camera, lifecycleOwner) { camera.run(lifecycleOwner) }
        DisposableEffect(camera) {
            val listener = camera.rotationListener()
            listener.enable()
            onDispose { listener.disable() }
        }
    }
    return camera.takeIf { it.isWorking }
}

/** [ScanCamera] with CameraX. */
private class CameraXScanCamera(private val context: Context) : ScanCamera {
    override var permission by mutableStateOf(CameraPermission.NOT_ASKED)
        private set

    override var hasLight by mutableStateOf(false)
        private set

    override var isLightOn by mutableStateOf(false)
        private set

    /** False when the camera could not be opened. */
    var isWorking by mutableStateOf(true)
        private set

    /** Shows the permission dialog of the system. */
    var onRequestPermission: () -> Unit = {}

    private var surfaceRequest by mutableStateOf<SurfaceRequest?>(null)
    private var camera: Camera? = null
    private val photoFolder = context.cacheDir.resolve(PHOTO_FOLDER)

    private val preview = Preview.Builder()
        .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build())
        .build()
        .apply { setSurfaceProvider { surfaceRequest = it } }

    private val capture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(PHOTO_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build(),
        )
        .build()

    fun updatePermission(wasDenied: Boolean) {
        permission = when {
            context.checkSelfPermission(CAMERA) == PackageManager.PERMISSION_GRANTED -> CameraPermission.GRANTED
            wasDenied -> CameraPermission.DENIED
            else -> CameraPermission.NOT_ASKED
        }
    }

    /** Shows the camera image while [owner] is visible, until the caller is cancelled. */
    suspend fun run(owner: LifecycleOwner) {
        val provider = try {
            ProcessCameraProvider.awaitInstance(context).also { provider ->
                val selector = listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA).firstOrNull(provider::hasCamera)
                    ?: return fail("The device has no camera", null)
                camera = provider.bindToLifecycle(owner, selector, preview, capture).also { hasLight = it.cameraInfo.hasFlashUnit() }
            }
        } catch (exception: IllegalStateException) {
            return fail("The camera cannot be opened", exception)
        } catch (exception: IllegalArgumentException) {
            return fail("The camera does not support photos of pages", exception)
        }
        try {
            awaitCancellation()
        } finally {
            provider.unbind(preview, capture)
            camera = null
            isLightOn = false
        }
    }

    private fun fail(message: String, exception: Exception?) {
        logger.w(exception) { message }
        isWorking = false
    }

    /** Tells the photos how the device is held, also when the screen does not turn. */
    fun rotationListener() = object : OrientationEventListener(context) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation == ORIENTATION_UNKNOWN) return
            capture.targetRotation = when (orientation) {
                in 45 until 135 -> Surface.ROTATION_270
                in 135 until 225 -> Surface.ROTATION_180
                in 225 until 315 -> Surface.ROTATION_90
                else -> Surface.ROTATION_0
            }
        }
    }

    override fun requestPermission() = onRequestPermission()

    override fun openSettings() = context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    override fun toggleLight() {
        val control = camera?.cameraControl ?: return
        isLightOn = !isLightOn
        control.enableTorch(isLightOn)
    }

    @Composable
    override fun Viewfinder(modifier: Modifier) {
        val request = surfaceRequest ?: return
        val transformer = remember { MutableCoordinateTransformer() }
        CameraXViewfinder(
            surfaceRequest = request,
            modifier = modifier.pointerInput(request) {
                detectTapGestures { position ->
                    val point = with(transformer) { position.transform() }
                    val points = SurfaceOrientedMeteringPointFactory(request.resolution.width.toFloat(), request.resolution.height.toFloat())
                    camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(points.createPoint(point.x, point.y)).build())
                }
            },
            coordinateTransformer = transformer,
            alignment = Alignment.Center,
            contentScale = ContentScale.Fit,
        )
    }

    override suspend fun takePhoto(): ImageSource? {
        val file = withContext(Dispatchers.IO) {
            photoFolder.mkdirs()
            photoFolder.resolve("${UUID.randomUUID()}.jpg")
        }
        return try {
            capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build())
            PhotoSource(file)
        } catch (exception: ImageCaptureException) {
            logger.w(exception) { "A photo could not be taken" }
            null
        }
    }
}

/** A photo in the cache, which is deleted once it is read. */
private class PhotoSource(private val file: File) : ImageSource {
    override suspend fun open(): Source? = withContext(Dispatchers.IO) {
        try {
            object : ForwardingSource(file.source()) {
                override fun close() {
                    super.close()
                    file.delete()
                }
            }
        } catch (exception: IOException) {
            logger.w(exception) { "A photo could not be read" }
            null
        }
    }
}
