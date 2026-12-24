package bd.shad.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import bd.shad.map.route.LL
import org.oscim.android.MapView
import org.oscim.android.canvas.AndroidBitmap
import org.oscim.android.theme.AssetsRenderTheme
import org.oscim.backend.canvas.Paint.Cap
import org.oscim.core.BoundingBox
import org.oscim.core.GeoPoint
import org.oscim.core.MapPosition
import org.oscim.event.Event
import org.oscim.event.Gesture
import org.oscim.event.GestureListener
import org.oscim.event.MotionEvent
import org.oscim.layers.Layer
import org.oscim.layers.LocationTextureLayer
import org.oscim.layers.PathLayer
import org.oscim.layers.marker.ItemizedLayer
import org.oscim.layers.marker.MarkerInterface
import org.oscim.layers.marker.MarkerItem
import org.oscim.layers.marker.MarkerSymbol
import org.oscim.layers.tile.vector.VectorTileLayer
import org.oscim.layers.tile.vector.labeling.LabelLayer
import org.oscim.renderer.LocationCallback
import org.oscim.theme.styles.LineStyle
import org.oscim.tiling.source.mapfile.MapFileTileSource
import org.oscim.tiling.source.mapfile.MultiMapFileTileSource
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import org.oscim.map.Map as VMap

/** Something small drawn on the map: a saved place, a found place, the ends of a trip. */
class Mark(val at: LL, val color: Int, val letter: String, val pin: Boolean, val open: (() -> Unit)? = null)

/** The map view and everything drawn on it. It lives as long as the app, so it never has to load twice. */
@SuppressLint("StaticFieldLeak")
object Engine {
    private lateinit var app: Context
    private var view: MapView? = null
    private var base: VectorTileLayer? = null
    private var marks: ItemizedLayer? = null
    private var here: LocationTextureLayer? = null
    private val lines = ArrayList<PathLayer>()
    private var built = ""
    private val ui = Handler(Looper.getMainLooper())
    private val density get() = app.resources.displayMetrics.density

    var error by mutableStateOf("")
    var bearing by mutableFloatStateOf(0f); private set
    /** True while the map moves along with the position. */
    var follow by mutableStateOf(false)
    var onTap: (LL, Double) -> Unit = { _, _ -> }
    var onLong: (LL) -> Unit = {}
    /** Which way the arrow points, null for a plain dot. */
    @Volatile var heading: Float? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    fun view(ctx: Context): MapView {
        view?.let { v ->
            (v.parent as? android.view.ViewGroup)?.removeView(v)
            return v
        }
        val v = MapView(app)
        view = v
        val m = v.map()
        m.viewport().apply {
            minZoomLevel = 6
            maxZoomLevel = 20
            maxTilt = 60f
            mapLimit = BoundingBox(19.5, 87.0, 27.6, 93.8)
        }
        val last = Store.lastView()
        if (last != null) m.setMapPosition(last.first, last.second, two(last.third)) else m.setMapPosition(23.75, 90.35, two(7.0))
        m.events.bind(VMap.UpdateListener { e: Event, p: MapPosition ->
            if (e === VMap.ROTATE_EVENT || e === VMap.POSITION_EVENT || e === VMap.ANIM_END) {
                val b = p.bearing
                if (kotlin.math.abs(b - bearing) > 0.5f) ui.post { bearing = b }
            }
            if (e === VMap.MOVE_EVENT && follow) ui.post { follow = false }
        })
        return v
    }

    private fun two(zoom: Double) = Math.pow(2.0, zoom)
    private fun zoomOf(scale: Double) = ln(scale) / ln(2.0)

    fun keepView() {
        val p = view?.map()?.mapPosition ?: return
        Store.saveView(p.latitude, p.longitude, zoomOf(p.scale))
    }

    fun resume() = view?.onResume()

    fun pause() {
        keepView()
        view?.onPause()
    }

    private fun source(english: Boolean): MultiMapFileTileSource {
        val m = MultiMapFileTileSource()
        fun add(path: String): Boolean {
            val s = MapFileTileSource()
            if (!s.setMapFile(path)) return false
            s.setPreferredLanguage(if (english) "en" else "bn")
            return m.add(s)
        }
        val map = Pack.file("bd.map")
        if (map != null) {
            add(map.path)
            Pack.file("bd-buildings.map")?.let { add(it.path) }
        } else {
            Pack.overview()?.let { add(it.path) }
            Pack.oldMaps().forEach { add(it.path) }
        }
        return m
    }

    /** Shows the map in the wanted look and language, from the newest files on the phone. */
    fun show(dark: Boolean, english: Boolean, version: Int) {
        val v = view ?: return
        val key = "$dark/$english/$version"
        if (key == built) return
        val m = v.map()
        try {
            val look = AssetsRenderTheme(app.assets, "", if (dark) "theme/dark.xml" else "theme/light.xml")
            val b = base
            if (b == null) {
                val layer = m.setBaseMap(source(english))
                base = layer
                m.setTheme(look)
                m.layers().add(Touch(m))
                repeat(6) {
                    val l = PathLayer(m, line(0, 1f))
                    l.isEnabled = false
                    lines.add(l)
                    m.layers().add(l)
                }
                m.layers().add(LabelLayer(m, layer))
                val none = MarkerSymbol(AndroidBitmap(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)), MarkerSymbol.HotspotPlace.CENTER)
                marks = ItemizedLayer(m, ArrayList<MarkerInterface>(), none, object : ItemizedLayer.OnItemGestureListener<MarkerInterface> {
                    override fun onItemSingleTapUp(i: Int, item: MarkerInterface): Boolean {
                        val go = ((item as? MarkerItem)?.uid as? Mark)?.open ?: return false
                        ui.post(go)
                        return true
                    }

                    override fun onItemLongPress(i: Int, item: MarkerInterface) = false
                }).also { m.layers().add(it) }
                here = LocationTextureLayer(m).also { l ->
                    l.locationRenderer.apply {
                        setBitmapMarker(AndroidBitmap(dot(false)))
                        setBitmapArrow(AndroidBitmap(dot(true)))
                        setAnimate(false)
                        setColor(0xFF00845A.toInt())
                        setCallback(object : LocationCallback {
                            override fun hasRotation() = heading != null
                            override fun getRotation() = heading ?: 0f
                        })
                    }
                    l.isEnabled = false
                    m.layers().add(l)
                }
            } else {
                if (built.substringBefore('/') != "$dark") m.setTheme(look)
                if (built.substringAfter('/') != "$english/$version") {
                    b.setTileSource(source(english))
                    m.clearMap()
                }
            }
            built = key
            error = ""
        } catch (e: Exception) {
            error = "The map can't be drawn: ${e.message}"
        }
        m.updateMap(true)
    }

    private class Touch(m: VMap) : Layer(m), GestureListener {
        override fun onGesture(g: Gesture, e: MotionEvent): Boolean {
            if (g !== Gesture.TAP && g !== Gesture.LONG_PRESS) return false
            val p = mMap.viewport().fromScreenPoint(e.x, e.y)
            val at = LL(p.latitude, p.longitude)
            // How many metres a finger covers here
            val q = mMap.viewport().fromScreenPoint(e.x + 20 * density, e.y)
            val wide = p.sphericalDistance(q)
            ui.post { if (g === Gesture.TAP) onTap(at, wide) else onLong(at) }
            return true
        }
    }

    private fun line(color: Int, width: Float) = LineStyle.builder().color(color).strokeWidth(width).fixed(true).cap(Cap.ROUND).build()

    /** Draws the trip: other ways in grey under it, the chosen one on top. */
    fun drawRoutes(chosen: List<LL>?, others: List<List<LL>>, dark: Boolean, walk: Boolean) {
        if (lines.isEmpty()) return
        fun set(i: Int, p: List<LL>?, color: Int, w: Float) {
            val l = lines[i]
            if (p == null || p.size < 2) {
                l.isEnabled = false
                l.clearPath()
            } else {
                l.setStyle(line(color, w))
                l.setPoints(p.map { GeoPoint(it.lat, it.lon) })
                l.isEnabled = true
            }
        }
        for (i in 0..1) {
            set(i * 2, others.getOrNull(i), if (dark) 0xFF0D1413.toInt() else 0xFF6F7B77.toInt(), 7f)
            set(i * 2 + 1, others.getOrNull(i), if (dark) 0xFF6C7A75.toInt() else 0xFFB4BFBB.toInt(), 5f)
        }
        set(4, chosen, if (dark) 0xFF00130C.toInt() else 0xFF00452F.toInt(), if (walk) 7f else 9f)
        set(5, chosen, if (dark) 0xFF2FD39A.toInt() else 0xFF009A68.toInt(), if (walk) 4.5f else 6.5f)
        view?.map()?.updateMap(true)
    }

    private val symbols = HashMap<String, MarkerSymbol>()

    fun setMarks(list: List<Mark>) {
        val l = marks ?: return
        l.removeAllItems()
        l.addItems(list.map { k ->
            MarkerItem(k, k.letter, "", GeoPoint(k.at.lat, k.at.lon)).apply {
                marker = symbols.getOrPut("${k.color}/${k.letter}/${k.pin}") {
                    MarkerSymbol(AndroidBitmap(if (k.pin) pin(k.color) else badge(k.color, k.letter)),
                        if (k.pin) MarkerSymbol.HotspotPlace.BOTTOM_CENTER else MarkerSymbol.HotspotPlace.CENTER)
                }
            }
        })
        view?.map()?.updateMap(true)
    }

    fun setHere(p: LL?, accuracy: Float) {
        val l = here ?: return
        l.isEnabled = p != null
        if (p != null) l.setPosition(p.lat, p.lon, accuracy)
        view?.map()?.updateMap(true)
    }

    fun redraw() { view?.map()?.render() }

    // ---------------------------------------------------------------- moving the map
    fun center(): LL? = view?.map()?.mapPosition?.let { LL(it.latitude, it.longitude) }
    fun zoom(): Double = view?.map()?.mapPosition?.let { zoomOf(it.scale) } ?: 7.0

    fun goTo(p: LL, zoom: Double? = null, ms: Long = 600) {
        val m = view?.map() ?: return
        if (!Locator.onMap(p.lat, p.lon)) return
        m.viewport().setMapViewCenter(0f, 0f)
        val now = m.mapPosition
        val z = zoom?.let { max(it, zoomOf(now.scale)) } ?: zoomOf(now.scale)
        val to = MapPosition(p.lat, p.lon, two(z)).setBearing(now.bearing).setTilt(0f)
        // A far place: jump, because flying over half the country is slow and draws a lot
        if (view!!.width == 0 || bd.shad.map.route.distance(LL(now.latitude, now.longitude), p) > 60_000) m.setMapPosition(to) else m.animator().animateTo(ms, to)
        m.updateMap(true)
    }

    /** Keeps the position low on the screen, with the way ahead up. */
    fun drive(p: LL, course: Float?, zoom: Double, tilt: Float) {
        val m = view?.map() ?: return
        if (!Locator.onMap(p.lat, p.lon)) return
        m.viewport().setMapViewCenter(0f, if (course != null) 0.45f else 0f)
        val now = m.mapPosition
        var turn = -(course ?: 0f)
        while (turn - now.bearing > 180) turn -= 360f
        while (turn - now.bearing < -180) turn += 360f
        m.animator().animateTo(900, MapPosition(p.lat, p.lon, two(zoom)).setBearing(turn).setTilt(tilt), org.oscim.utils.animation.Easing.Type.LINEAR)
        m.updateMap(true)
    }

    fun north() {
        val m = view?.map() ?: return
        follow = false
        m.viewport().setMapViewCenter(0f, 0f)
        m.animator().animateTo(300, m.mapPosition.setBearing(0f).setTilt(0f))
        m.updateMap(true)
    }

    /** Shows all [points] in the part of the screen between [top] and [bottom] pixels of panels. */
    fun fit(points: List<LL>, top: Int, bottom: Int) {
        val v = view ?: return
        if (points.isEmpty() || points.any { !Locator.onMap(it.lat, it.lon) }) return
        val m = v.map()
        m.viewport().setMapViewCenter(0f, 0f)
        val a = LL(points.minOf { it.lat }, points.minOf { it.lon })
        val b = LL(points.maxOf { it.lat }, points.maxOf { it.lon })
        fun y(lat: Double) = org.oscim.core.MercatorProjection.latitudeToY(lat)
        fun x(lon: Double) = org.oscim.core.MercatorProjection.longitudeToX(lon)
        val w = max(1, v.width) - 60 * density
        val h = max(300f * density, max(1, v.height) - top - bottom - 60 * density)
        val tile = org.oscim.core.Tile.SIZE
        val s = min(w / tile / max(1e-9, x(b.lon) - x(a.lon)), h / tile / max(1e-9, y(a.lat) - y(b.lat))).coerceIn(two(6.0), two(17.0))
        val cy = (y(a.lat) + y(b.lat)) / 2 + (bottom - top) / 2.0 / tile / s
        val to = MapPosition()
        to.x = (x(a.lon) + x(b.lon)) / 2
        to.y = cy.coerceIn(0.0, 1.0)
        to.scale = s
        m.setMapPosition(to.setBearing(0f).setTilt(0f))
        m.updateMap(true)
    }

    // ---------------------------------------------------------------- small pictures
    private fun picture(w: Float, h: Float, draw: Canvas.(Paint, Float) -> Unit): Bitmap {
        val d = density
        val b = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(b).draw(Paint(Paint.ANTI_ALIAS_FLAG), d)
        return b
    }

    private fun dot(arrow: Boolean) = picture(40f, 40f) { p, d ->
        val c = 20 * d
        if (arrow) {
            p.color = 0xFFFFFFFF.toInt()
            val s = Path().apply {
                moveTo(c, 2.5f * d); lineTo(c + 12.5f * d, 33 * d); lineTo(c, 26.5f * d); lineTo(c - 12.5f * d, 33 * d); close()
            }
            p.setShadowLayer(3 * d, 0f, 1 * d, 0x66000000)
            p.style = Paint.Style.FILL_AND_STROKE
            p.strokeWidth = 4 * d
            p.strokeJoin = Paint.Join.ROUND
            drawPath(s, p)
            p.clearShadowLayer()
            p.style = Paint.Style.FILL
            p.color = 0xFF007A50.toInt()
            drawPath(s, p)
        } else {
            p.color = 0xFFFFFFFF.toInt()
            p.setShadowLayer(3 * d, 0f, 1 * d, 0x66000000)
            drawCircle(c, c, 10.5f * d, p)
            p.clearShadowLayer()
            p.color = 0xFF007A50.toInt()
            drawCircle(c, c, 7.5f * d, p)
        }
    }

    private fun pin(color: Int) = picture(36f, 46f) { p, d ->
        val c = 18 * d
        val s = Path().apply {
            moveTo(c, 43 * d)
            cubicTo(c - 3 * d, 34 * d, c - 14 * d, 28 * d, c - 14 * d, 17 * d)
            arcTo(c - 14 * d, 3 * d, c + 14 * d, 31 * d, 180f, 180f, false)
            cubicTo(c + 14 * d, 28 * d, c + 3 * d, 34 * d, c, 43 * d)
            close()
        }
        p.color = 0xFFFFFFFF.toInt()
        p.setShadowLayer(2.5f * d, 0f, 1 * d, 0x66000000)
        p.style = Paint.Style.FILL_AND_STROKE
        p.strokeWidth = 2.5f * d
        p.strokeJoin = Paint.Join.ROUND
        drawPath(s, p)
        p.clearShadowLayer()
        p.style = Paint.Style.FILL
        p.color = color
        drawPath(s, p)
        p.color = 0xFFFFFFFF.toInt()
        drawCircle(c, 17 * d, 5 * d, p)
    }

    private fun badge(color: Int, letter: String) = picture(30f, 30f) { p, d ->
        val c = 15 * d
        p.color = 0xFFFFFFFF.toInt()
        p.setShadowLayer(2f * d, 0f, 1 * d, 0x55000000)
        drawCircle(c, c, 12.5f * d, p)
        p.clearShadowLayer()
        p.color = color
        drawCircle(c, c, 10.5f * d, p)
        p.color = 0xFFFFFFFF.toInt()
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = 12 * d
        drawText(letter, c, c + 4.3f * d, p)
    }
}
