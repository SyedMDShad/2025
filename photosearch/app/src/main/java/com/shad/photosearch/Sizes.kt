package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import com.shad.syed.core.*
import java.io.File
import java.util.concurrent.Executor
import kotlin.math.abs

/** One size a photo can have. [full]: only the whole sensor gives it, and that needs a way of its own. */
class Pix(val size: Size, val full: Boolean, val id: String = "") { val mp get() = name(size.width.toLong() * size.height)
    companion object { private val SOLD = intArrayOf(2, 3, 5, 8, 10, 12, 16, 20, 24, 32, 48, 50, 64, 108, 200)
        /** the number the makers of phones use: 4096 x 3072 is sold as 12, not 13 */
        fun name(points: Long): Int { val m = points / 1_000_000f; return SOLD.minByOrNull { abs(it - m) }!!.takeIf { abs(it - m) <= it * 0.055f } ?: Math.round(m).coerceAtLeast(1) } } }

/** Which sizes this camera lets other apps take, and the photo with the whole sensor. */
object Sizes {
    private fun id(m: CameraManager, front: Boolean) = m.cameraIdList.firstOrNull { m.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK }
    private fun sides(m: CameraManager, front: Boolean) = m.cameraIdList.filter { m.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK }
    private fun whole(x: CameraCharacteristics) = x.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR) == true
    /** megapixels of the sensor itself, where the phone tells it; 0 = it does not. More than [of] gives means: only the phone's own camera app may use them. */
    fun sensor(c: Context, front: Boolean): Int = try { val m = c.getSystemService(CameraManager::class.java); sides(m, front).maxOf { i -> val x = m.getCameraCharacteristics(i); val l = listOfNotNull(x.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE), try { x.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION) } catch (_: Exception) { null }) + (try { x.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)?.getOutputSizes(ImageFormat.JPEG)?.toList() } catch (_: Exception) { null } ?: emptyList()); l.maxOfOrNull { it.width.toLong() * it.height }?.let { Pix.name(it) } ?: 0 } } catch (_: Exception) { 0 }
    /** the biggest first, one for each number of megapixels, in the shape [wide] = 16:9 or 4:3 */
    fun of(c: Context, front: Boolean, wide: Boolean): List<Pix> = try { val m = c.getSystemService(CameraManager::class.java); val ch = m.getCameraCharacteristics(id(m, front)!!); val want = if (wide) 16f / 9 else 4f / 3
        fun fits(s: Size) = abs(maxOf(s.width, s.height).toFloat() / minOf(s.width, s.height) - want) < 0.03f
        val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP); val a = ((map?.getOutputSizes(ImageFormat.JPEG) ?: emptyArray()).toList() + (map?.getHighResolutionOutputSizes(ImageFormat.JPEG) ?: emptyArray())).filter { fits(it) }.map { Pix(it, false) }
        // only a camera that says it can: some phones fill in the list for the whole sensor and then give nothing (S25 Ultra)
        val b = sides(m, front).flatMap { i -> try { val x = m.getCameraCharacteristics(i); if (!whole(x)) emptyList() else (x.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)?.let { y -> (y.getOutputSizes(ImageFormat.JPEG) ?: emptyArray()).toList() + (y.getHighResolutionOutputSizes(ImageFormat.JPEG) ?: emptyArray()) } ?: emptyList()).filter { fits(it) }.map { Pix(it, true, i) } } catch (x: Exception) { android.util.Log.w("SyedGallery", "whole sensor $i", x); emptyList() } }
        android.util.Log.i("SyedGallery", "sizes front=$front wide=$wide: ${a.size} usual, ${b.size} whole")
        val top = a.maxOfOrNull { it.mp } ?: 0; (a + b.filter { it.mp > top + 1 }).filter { it.size.width.toLong() * it.size.height > 1_900_000 }.sortedByDescending { it.size.width.toLong() * it.size.height }.distinctBy { it.mp } } catch (x: Exception) { android.util.Log.w("SyedGallery", "sizes", x); emptyList() }

    /** Takes one photo with every point of the sensor. The other way to the camera must be closed before. [done] comes on the main thread; false = the phone did not let it. */
    @SuppressLint("MissingPermission")
    fun shoot(c: Context, front: Boolean, own: String, size: Size, turn: Int, to: File, done: (Boolean) -> Unit) { val m = c.getSystemService(CameraManager::class.java); val t = HandlerThread("full").apply { start() }; val h = Handler(t.looper); val run = Executor { h.post(it) }
        var dev: CameraDevice? = null; var over = false; val eyes = ImageReader.newInstance(1280, 960, ImageFormat.YUV_420_888, 3); val out = ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 1)
        fun end(ok: Boolean) { if (over) return; over = true; try { dev?.close() } catch (_: Exception) { }; h.postDelayed({ try { eyes.close(); out.close() } catch (_: Exception) { }; t.quitSafely(); ui { done(ok) } }, 250) }
        h.postDelayed({ end(false) }, 15_000)
        eyes.setOnImageAvailableListener({ r -> try { r.acquireLatestImage()?.close() } catch (_: Exception) { } }, h)
        out.setOnImageAvailableListener({ r -> val ok = try { r.acquireNextImage().use { i -> val b = i.planes[0].buffer; to.outputStream().channel.use { w -> while (b.hasRemaining()) w.write(b) } }; to.length() > 0 } catch (x: Throwable) { android.util.Log.e("SyedGallery", "full", x); false }; end(ok) }, h)
        fun open(left: Int) { if (over) return; try { val id = own.ifEmpty { id(m, front)!! }; val ch = m.getCameraCharacteristics(id); val base = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90; val angle = if (front) (base - turn + 360) % 360 else (base + turn) % 360
            m.openCamera(id, run, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { dev = d; if (over) { d.close(); return }; try {
                    val l = listOf(OutputConfiguration(eyes.surface), OutputConfiguration(out.surface).apply { addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION); removeSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_DEFAULT) })
                    d.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR, l, run, object : CameraCaptureSession.StateCallback() {
                        override fun onConfigureFailed(s: CameraCaptureSession) = end(false)
                        override fun onConfigured(s: CameraCaptureSession) { try { s.setRepeatingRequest(d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(eyes.surface); set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) }.build(), null, h)
                            // a moment for the light and the focus
                            h.postDelayed({ if (!over) try { s.stopRepeating(); s.capture(d.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply { addTarget(out.surface); set(CaptureRequest.SENSOR_PIXEL_MODE, CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION); set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE); set(CaptureRequest.JPEG_QUALITY, 96.toByte()); set(CaptureRequest.JPEG_ORIENTATION, angle) }.build(),
                                object : CameraCaptureSession.CaptureCallback() { override fun onCaptureFailed(s: CameraCaptureSession, r: CaptureRequest, f: android.hardware.camera2.CaptureFailure) = end(false) }, h) } catch (x: Exception) { android.util.Log.e("SyedGallery", "full", x); end(false) } }, 900) } catch (x: Exception) { android.util.Log.e("SyedGallery", "full", x); end(false) } } })) } catch (x: Exception) { android.util.Log.e("SyedGallery", "full", x); end(false) } }
                override fun onDisconnected(d: CameraDevice) { d.close(); if (dev == null && left > 0) h.postDelayed({ open(left - 1) }, 300) else end(false) }
                override fun onError(d: CameraDevice, e: Int) { d.close(); if (dev == null && left > 0) h.postDelayed({ open(left - 1) }, 300) else end(false) } }) } catch (x: Exception) { if (left > 0) h.postDelayed({ open(left - 1) }, 300) else end(false) } }
        h.postDelayed({ open(8) }, 200) }
}
