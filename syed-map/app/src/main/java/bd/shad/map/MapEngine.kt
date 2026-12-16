package bd.shad.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.model.common.Observer
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.XmlRenderTheme
import org.mapsforge.map.rendertheme.XmlRenderThemeMenuCallback
import org.mapsforge.map.rendertheme.XmlThemeResourceProvider
import java.io.File
import java.io.InputStream
import kotlin.math.max

/** The app's own map style (light or dark), read from the app's resources. */
class SyedTheme(private val dark: Boolean) : XmlRenderTheme {
    private var cb: XmlRenderThemeMenuCallback? = null
    private var rp: XmlThemeResourceProvider? = null
    override fun getMenuCallback(): XmlRenderThemeMenuCallback? = cb
    override fun getRelativePathPrefix(): String = "/assets/"
    override fun getRenderThemeAsStream(): InputStream =
        SyedTheme::class.java.getResourceAsStream(if (dark) "/assets/syedmap/dark.xml" else "/assets/syedmap/light.xml")
            ?: error("Map style missing")
    override fun getResourceProvider(): XmlThemeResourceProvider? = rp
    override fun setMenuCallback(c: XmlRenderThemeMenuCallback?) { cb = c }
    override fun setResourceProvider(p: XmlThemeResourceProvider?) { rp = p }
}

/**
 * Uses the small Bangladesh overview when zoomed out and the detailed packs when zoomed in,
 * so roads are never drawn twice.
 */
class SmartStore(private val detail: MapDataStore?, private val overview: MapDataStore?) : MapDataStore() {
    private val cut = 11

    private fun pick(t: Tile): MapDataStore? {
        if (detail != null && (t.zoomLevel >= cut || overview == null) && detail.supportsTile(t)) return detail
        if (overview != null && overview.supportsTile(t)) return overview
        return if (detail != null && detail.supportsTile(t)) detail else null
    }

    override fun boundingBox(): BoundingBox {
        val a = overview?.boundingBox(); val b = detail?.boundingBox()
        return when {
            a != null && b != null -> a.extendBoundingBox(b)
            a != null -> a
            b != null -> b
            else -> BoundingBox(20.5, 88.0, 26.7, 92.7)
        }
    }
    override fun close() { runCatching { detail?.close() }; runCatching { overview?.close() } }
    override fun getDataTimestamp(t: Tile): Long = pick(t)?.getDataTimestamp(t) ?: 0
    override fun readMapData(t: Tile): MapReadResult? = pick(t)?.readMapData(t)
    override fun readPoiData(t: Tile): MapReadResult? = pick(t)?.readPoiData(t)
    override fun readNamedItems(t: Tile): MapReadResult? = pick(t)?.readNamedItems(t)
    override fun startPosition(): LatLong = LatLong(23.81, 90.41)
    override fun startZoomLevel(): Byte = 7
    override fun supportsTile(t: Tile) = (detail?.supportsTile(t) ?: false) || (overview?.supportsTile(t) ?: false)
    override fun supportsFullTile(t: Tile) = (detail?.supportsFullTile(t) ?: false) || (overview?.supportsFullTile(t) ?: false)
    override fun supportsArea(b: BoundingBox, z: Byte) = (detail?.supportsArea(b, z) ?: false) || (overview?.supportsArea(b, z) ?: false)
    override fun supportsFullArea(b: BoundingBox, z: Byte) = (detail?.supportsFullArea(b, z) ?: false) || (overview?.supportsFullArea(b, z) ?: false)
}

class MapMark(val lat: Double, val lon: Double, val letter: String, val color: Int, val id: Long)

/** Everything drawn on top of the map: route, measuring line, saved places, the picked point and you. */
class OverlayLayer(private val density: Float) : Layer() {
    var route: List<LL> = emptyList()
    var routeColor = 0xFF18C8DB.toInt()
    var measure: List<LL> = emptyList()
    var marks: List<MapMark> = emptyList()
    var pin: LL? = null
    var start: LL? = null
    var me: Location? = null
    var dark = false
    var onTap: (Double, Double, MapMark?) -> Unit = { _, _, _ -> }
    var onLong: (Double, Double) -> Unit = { _, _ -> }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; color = 0xFFFFFFFF.toInt()
    }
    private val path = Path()
    private var lastTopLeft: Point? = null
    private var lastZoom: Byte = 0

    private fun px(ll: LL, size: Long, tl: Point): Pair<Float, Float> {
        val x = MercatorProjection.longitudeToPixelX(ll.lon, size) - tl.x
        val y = MercatorProjection.latitudeToPixelY(ll.lat, size) - tl.y
        return x.toFloat() to y.toFloat()
    }

    override fun draw(bb: BoundingBox, zoom: Byte, c: Canvas, tl: Point, rot: Rotation?) {
        lastTopLeft = tl; lastZoom = zoom
        val cv = AndroidGraphicFactory.getCanvas(c)
        val size = MercatorProjection.getMapSize(zoom, displayModel.tileSize)
        val d = density
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.pathEffect = null

        fun line(pts: List<LL>) {
            path.reset()
            pts.forEachIndexed { i, ll -> val (x, y) = px(ll, size, tl); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        }
        if (route.size > 1) {
            line(route)
            p.color = if (dark) 0xFF02171C.toInt() else 0xFF0B5E7A.toInt(); p.strokeWidth = 9.5f * d; cv.drawPath(path, p)
            p.color = routeColor; p.strokeWidth = 6f * d; cv.drawPath(path, p)
        }
        if (measure.isNotEmpty()) {
            if (measure.size > 1) {
                line(measure)
                p.color = 0xCC000000.toInt(); p.strokeWidth = 5f * d; cv.drawPath(path, p)
                p.color = 0xFFFFC94A.toInt(); p.strokeWidth = 3f * d; p.pathEffect = DashPathEffect(floatArrayOf(10 * d, 7 * d), 0f)
                cv.drawPath(path, p); p.pathEffect = null
            }
            p.style = Paint.Style.FILL
            for (ll in measure) {
                val (x, y) = px(ll, size, tl)
                p.color = 0xFF000000.toInt(); cv.drawCircle(x, y, 6.5f * d, p)
                p.color = 0xFFFFC94A.toInt(); cv.drawCircle(x, y, 5f * d, p)
            }
        }
        // saved places
        p.style = Paint.Style.FILL
        text.textSize = 12f * d
        for (m in marks) {
            val (x, y) = px(LL(m.lat, m.lon), size, tl)
            p.color = 0x55000000; cv.drawCircle(x, y + 1.5f * d, 14f * d, p)
            p.color = 0xFFFFFFFF.toInt(); cv.drawCircle(x, y, 14f * d, p)
            p.color = m.color; cv.drawCircle(x, y, 11.5f * d, p)
            cv.drawText(m.letter, x, y + 4.3f * d, text)
        }
        start?.let { s ->
            val (x, y) = px(s, size, tl)
            p.color = 0xFFFFFFFF.toInt(); cv.drawCircle(x, y, 8f * d, p)
            p.color = 0xFF0E8FB8.toInt(); cv.drawCircle(x, y, 5.5f * d, p)
        }
        pin?.let { s ->
            val (x, y) = px(s, size, tl)
            // a map pin: round head on a short stem
            p.color = 0x44000000; cv.drawOval(x - 6 * d, y - 2.5f * d, x + 6 * d, y + 2.5f * d, p)
            path.reset()
            path.moveTo(x, y)
            path.cubicTo(x - 4 * d, y - 10 * d, x - 13 * d, y - 17 * d, x - 13 * d, y - 26 * d)
            path.arcTo(x - 13 * d, y - 39 * d, x + 13 * d, y - 13 * d, 180f, 180f, false)
            path.cubicTo(x + 13 * d, y - 17 * d, x + 4 * d, y - 10 * d, x, y)
            p.color = 0xFFFF5A4E.toInt(); cv.drawPath(path, p)
            p.color = 0xFFFFFFFF.toInt(); cv.drawCircle(x, y - 26 * d, 5f * d, p)
        }
        me?.let { loc ->
            val (x, y) = px(LL(loc.latitude, loc.longitude), size, tl)
            if (loc.hasAccuracy()) {
                val r = MercatorProjection.metersToPixels(loc.accuracy, loc.latitude, size).toFloat()
                if (r > 12 * d) {
                    p.color = 0x2218C8DB; cv.drawCircle(x, y, r, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1f * d; p.color = 0x6618C8DB; cv.drawCircle(x, y, r, p)
                    p.style = Paint.Style.FILL
                }
            }
            if (loc.hasBearing() && loc.hasSpeed() && loc.speed > 1f) {
                cv.save(); cv.rotate(loc.bearing, x, y)
                path.reset(); path.moveTo(x, y - 17 * d); path.lineTo(x - 7 * d, y - 6 * d); path.lineTo(x + 7 * d, y - 6 * d); path.close()
                p.color = 0xFF0E8FB8.toInt(); cv.drawPath(path, p); cv.restore()
            }
            p.color = 0x33000000; cv.drawCircle(x, y + 1 * d, 10f * d, p)
            p.color = 0xFFFFFFFF.toInt(); cv.drawCircle(x, y, 9.5f * d, p)
            p.color = 0xFF18A9D6.toInt(); cv.drawCircle(x, y, 6.5f * d, p)
        }
    }

    private fun hitMark(tap: LatLong): MapMark? {
        val size = MercatorProjection.getMapSize(lastZoom, displayModel.tileSize)
        val tx = MercatorProjection.longitudeToPixelX(tap.longitude, size)
        val ty = MercatorProjection.latitudeToPixelY(tap.latitude, size)
        var best: MapMark? = null; var bd = 26.0 * density
        for (m in marks) {
            val x = MercatorProjection.longitudeToPixelX(m.lon, size)
            val y = MercatorProjection.latitudeToPixelY(m.lat, size)
            val dd = kotlin.math.hypot(x - tx, y - ty)
            if (dd < bd) { bd = dd; best = m }
        }
        return best
    }

    // mapsforge passes null for layerXY on layers without a position, so every parameter is nullable.
    override fun onTap(tap: LatLong?, layerXY: Point?, tapXY: Point?): Boolean {
        if (tap == null) return false
        onTap(tap.latitude, tap.longitude, hitMark(tap)); return true
    }

    override fun onLongPress(tap: LatLong?, layerXY: Point?, tapXY: Point?): Boolean {
        if (tap == null) return false
        onLong(tap.latitude, tap.longitude); return true
    }
}

/** Owns the map view, its data and the overlay. Lives as long as the app. */
@SuppressLint("StaticFieldLeak")
object MapEngine {
    var view: MapView? = null; private set
    val overlay by lazy { OverlayLayer(appCtx.resources.displayMetrics.density) }
    private lateinit var appCtx: Context
    private var tileCache: TileCache? = null
    private var renderer: TileRendererLayer? = null
    private var store: MapDataStore? = null
    private var builtKey = ""
    var zoom by mutableStateOf(12); private set
    var hasDetail by mutableStateOf(false); private set
    var error by mutableStateOf(""); private set

    fun init(ctx: Context) { appCtx = ctx.applicationContext }

    private var pending: Triple<Boolean, Int, Int>? = null

    fun view(ctx: Context): MapView {
        view?.let { v -> (v.parent as? android.view.ViewGroup)?.removeView(v); return v }
        appCtx = ctx.applicationContext
        val mv = MapView(appCtx)
        mv.isClickable = true
        mv.mapScaleBar.isVisible = false
        mv.setBuiltInZoomControls(false)
        mv.setZoomLevelMin(5); mv.setZoomLevelMax(20)
        mv.model.mapViewPosition.mapLimit = BoundingBox(18.0, 85.5, 28.5, 95.5)
        val last = Store.lastView()
        mv.model.mapViewPosition.setCenter(if (last != null) LatLong(last.first, last.second) else LatLong(23.75, 90.39))
        mv.model.mapViewPosition.setZoomLevel((last?.third ?: 7).toByte())
        mv.model.mapViewPosition.addObserver(object : Observer {
            override fun onChange() {
                val p = mv.model.mapViewPosition
                val z = p.zoomLevel.toInt()
                if (z != zoom) mv.post { zoom = z }
                val c = p.center
                Store.saveView(c.latitude, c.longitude, z)
            }
        })
        view = mv
        pending?.let { (d, l, v) -> pending = null; rebuild(d, l, v) }
        return mv
    }

    /** Builds (or rebuilds) the map from the installed packs, in the chosen style and label language. */
    fun rebuild(dark: Boolean, labels: Int, dataVersion: Int) {
        val mv = view ?: run { pending = Triple(dark, labels, dataVersion); return }
        val key = "$dark/$labels/$dataVersion"
        if (key == builtKey) return
        builtKey = key
        try {
            renderer?.let { mv.layerManager.layers.remove(it); it.onDestroy() }
            mv.layerManager.layers.remove(overlay)
            tileCache?.destroy()
            store?.close()
            val lang: String? = if (labels == 0) "en" else null
            val ids = Packs.installedInOrder()
            val packs = ids.mapNotNull { id -> runCatching { MapFile(Packs.mapFile(id), lang) }.getOrNull() }
            val detail: MapDataStore? = when (packs.size) {
                0 -> null
                1 -> packs[0]
                else -> MultiMapDataStore(MultiMapDataStore.DataPolicy.DEDUPLICATE).also { m -> packs.forEach { m.addMapDataStore(it, false, false) } }
            }
            val ov = Packs.overviewFile(appCtx)?.let { f -> runCatching { MapFile(f, lang) }.getOrNull() }
            hasDetail = detail != null
            val ds = SmartStore(detail, ov)
            store = ds
            val tc = AndroidUtil.createTileCache(appCtx, "syedmap", mv.model.displayModel.tileSize, 1f, mv.model.frameBufferModel.overdrawFactor, false)
            tileCache = tc
            val r = TileRendererLayer(tc, ds, mv.model.mapViewPosition, AndroidGraphicFactory.INSTANCE)
            r.setXmlRenderTheme(SyedTheme(dark))
            renderer = r
            mv.layerManager.layers.add(0, r)
            overlay.dark = dark
            mv.layerManager.layers.add(overlay)
            error = ""
        } catch (e: Throwable) {
            error = "The map could not be opened: ${e.message}"
        }
    }

    fun redraw() { overlay.requestRedraw() }

    fun center(): LL? = view?.model?.mapViewPosition?.center?.let { LL(it.latitude, it.longitude) }

    fun goTo(lat: Double, lon: Double, z: Int? = null) {
        val p = view?.model?.mapViewPosition ?: return
        if (z != null && z > p.zoomLevel) p.setZoomLevel(z.toByte(), true)
        p.animateTo(LatLong(lat, lon))
    }

    fun zoomBy(d: Int) { view?.model?.mapViewPosition?.zoom(d.toByte(), true) }

    fun fit(points: List<LL>, bottomPadPx: Int = 0) {
        val mv = view ?: return
        if (points.isEmpty()) return
        val minLat = points.minOf { it.lat }; val maxLat = points.maxOf { it.lat }
        val minLon = points.minOf { it.lon }; val maxLon = points.maxOf { it.lon }
        val w = max(1, mv.width); val h = max(1, mv.height - bottomPadPx)
        val ts = mv.model.displayModel.tileSize
        var z = 17
        while (z > 5) {
            val size = MercatorProjection.getMapSize(z.toByte(), ts)
            val dx = MercatorProjection.longitudeToPixelX(maxLon, size) - MercatorProjection.longitudeToPixelX(minLon, size)
            val dy = MercatorProjection.latitudeToPixelY(minLat, size) - MercatorProjection.latitudeToPixelY(maxLat, size)
            if (dx < w * 0.8 && dy < h * 0.75) break
            z--
        }
        // shift the centre down so the route sits above the bottom panel
        val size = MercatorProjection.getMapSize(z.toByte(), ts)
        val cx = (MercatorProjection.longitudeToPixelX(minLon, size) + MercatorProjection.longitudeToPixelX(maxLon, size)) / 2
        val cy = (MercatorProjection.latitudeToPixelY(minLat, size) + MercatorProjection.latitudeToPixelY(maxLat, size)) / 2 + bottomPadPx / 2.0
        val c = MercatorProjection.fromPixels(cx, cy.coerceIn(0.0, size.toDouble()), size)
        mv.model.mapViewPosition.setZoomLevel(z.toByte(), true)
        mv.model.mapViewPosition.animateTo(c)
    }
}

/** Where you are, from GPS and the network. Works offline (GPS needs no internet). */
object Locator {
    var last by mutableStateOf<Location?>(null); private set
    var running by mutableStateOf(false); private set
    private var lm: LocationManager? = null
    private val listener = LocationListener { l -> accept(l) }

    private fun accept(l: Location) {
        val cur = last
        // keep a fresh precise fix over an older or rougher one
        if (cur == null || l.time - cur.time > 10_000 || !l.hasAccuracy() || (cur.hasAccuracy() && l.accuracy <= cur.accuracy * 1.5f) ||
            l.provider == LocationManager.GPS_PROVIDER) {
            last = l
            MapEngine.overlay.me = l
            MapEngine.redraw()
        }
    }

    @SuppressLint("MissingPermission")
    fun start(ctx: Context) {
        if (running) return
        val m = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm = m
        runCatching {
            val providers = m.getProviders(true)
            for (p in providers) {
                if (p == LocationManager.PASSIVE_PROVIDER) continue
                m.getLastKnownLocation(p)?.let { if (System.currentTimeMillis() - it.time < 30 * 60_000) accept(it) }
                m.requestLocationUpdates(p, 2000L, 3f, listener, Looper.getMainLooper())
            }
            running = true
        }
    }

    fun stop() {
        runCatching { lm?.removeUpdates(listener) }
        running = false
    }
}

fun overviewExists(ctx: Context) = runCatching { ctx.assets.open("overview.map").close(); true }.getOrDefault(false) ||
    File(ctx.filesDir, "overview.map").exists()
