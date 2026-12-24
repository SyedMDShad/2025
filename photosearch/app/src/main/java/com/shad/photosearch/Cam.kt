package com.shad.photosearch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import com.shad.syed.core.*
import java.io.File
import java.util.concurrent.Executors

/** The camera of the phone, for the scanner and for the camera page. It is on only while its page is seen. */
class Cam(private val a: Host) {
    val view = PreviewView(a).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER }
    var provider: ProcessCameraProvider? = null; private set; private var ext: ExtensionsManager? = null; var camera: Camera? = null; private set; var image: ImageCapture? = null; private set; var video: VideoCapture<Recorder>? = null; private set
    private val eyes = Executors.newSingleThreadExecutor(); private var turn = 0
    fun allowed() = a.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    /** asks once; when the phone does not ask any more, the owner is told where the switch is */
    fun ask(then: () -> Unit) { if (allowed()) { then(); return }; a.askPerms(Manifest.permission.CAMERA) { if (allowed()) then() else Sheet(a, "Gallery may not use the camera yet", "Open Permissions, Camera, and allow it. Then come back.").apply { buttons("Open settings") { a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.packageName))); true } }.show() } }
    /** gets the camera ready; [ready] is called when it can be bound, also with the extras of the phone's maker */
    fun open(extras: Boolean, ready: () -> Unit) { if (!allowed()) return; val t = ++turn; if (provider != null && (ext != null || !extras)) { ready(); return }
        val f = ProcessCameraProvider.getInstance(a); f.addListener({ try { val p = f.get(); provider = p; if (!extras) { if (t == turn && !a.isDestroyed) ready() } else { val e = ExtensionsManager.getInstanceAsync(a, p); e.addListener({ ext = try { e.get() } catch (_: Exception) { null }; if (t == turn && !a.isDestroyed) ready() }, a.mainExecutor) } } catch (x: Exception) { android.util.Log.e("SyedGallery", "camera", x); a.toast("The camera could not start") } }, a.mainExecutor) }
    fun has(front: Boolean) = try { provider?.hasCamera(side(front)) == true } catch (_: Exception) { false }
    fun side(front: Boolean): CameraSelector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    /** what the maker of the phone lets other apps use: night, HDR, a soft background, soft faces */
    fun offers(front: Boolean, mode: Int) = try { ext?.isExtensionAvailable(side(front), mode) == true } catch (_: Exception) { false }

    /** [extra] is one of ExtensionMode, 0 for the plain camera. True when it runs. */
    fun bind(front: Boolean, extra: Int, wide: Boolean, film: Boolean, flash: Int = ImageCapture.FLASH_MODE_OFF, fine: Boolean = true, size: Size? = null, look: ((ImageProxy) -> Unit)? = null): Boolean { val p = provider ?: return false; val ratio = if (wide) AspectRatioStrategy(AspectRatio.RATIO_16_9, AspectRatioStrategy.FALLBACK_RULE_AUTO) else AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)
        val spin = a.display?.rotation ?: 0; val pre = Preview.Builder().setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratio).build()).setTargetRotation(spin).build(); val l = ArrayList<UseCase>(); l += pre; image = null; video = null
        if (film) { video = VideoCapture.withOutput(Recorder.Builder().setQualitySelector(QualitySelector.fromOrderedList(listOf(Quality.UHD, Quality.FHD, Quality.HD), FallbackStrategy.lowerQualityOrHigherThan(Quality.HD))).build()).apply { targetRotation = spin }; l += video!! }
        else { image = ImageCapture.Builder().setCaptureMode(if (fine) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).setJpegQuality(97).setFlashMode(flash).setTargetRotation(spin).setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratio).setResolutionStrategy(if (size == null) ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY else ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).setAllowedResolutionMode(if (size == null) ResolutionSelector.PREFER_CAPTURE_RATE_OVER_HIGHER_RESOLUTION else ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE).build()).build(); l += image!! }
        if (look != null) l += ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setTargetRotation(spin).setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratio).setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()).build().apply { setAnalyzer(eyes) { look(it) } }
        val s = if (extra != 0 && offers(front, extra)) try { ext!!.getExtensionEnabledCameraSelector(side(front), extra) } catch (_: Exception) { side(front) } else side(front)
        // not every phone can do all of it at once: what only looks goes first, then the extra
        for ((sel, use) in listOf(s to l, s to l.filter { it !is ImageAnalysis }, side(front) to l, side(front) to l.filter { it !is ImageAnalysis }).distinct()) try { p.unbindAll(); camera = p.bindToLifecycle(a, sel, *use.toTypedArray()); pre.setSurfaceProvider(view.surfaceProvider); return true } catch (x: Exception) { android.util.Log.w("SyedGallery", "bind", x) }
        camera = null; a.toast("The camera could not start"); return false }
    fun close() { turn++; try { provider?.unbindAll() } catch (_: Exception) { }; camera = null; image = null; video = null }
    fun end() { close(); eyes.shutdown() }

    /** one picture into [to], exactly as the camera made it */
    fun shoot(to: File, mirror: Boolean, flash: () -> Unit = {}, then: (Boolean) -> Unit) { val i = image; if (i == null) { then(false); return }; val o = ImageCapture.OutputFileOptions.Builder(to).setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = mirror }).build()
        try { i.takePicture(o, a.mainExecutor, object : ImageCapture.OnImageSavedCallback { override fun onCaptureStarted() = flash(); override fun onImageSaved(r: ImageCapture.OutputFileResults) = then(true); override fun onError(e: ImageCaptureException) { android.util.Log.e("SyedGallery", "shoot", e); then(false) } }) } catch (x: Exception) { then(false) } }
    /** sharp and rightly lit where the finger was; true when the camera can do that */
    fun focus(x: Float, y: Float): Boolean = try { camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(x, y)).setAutoCancelDuration(4, java.util.concurrent.TimeUnit.SECONDS).build()) != null } catch (_: Exception) { false }
}
