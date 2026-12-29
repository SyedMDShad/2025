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
import org.oscim.backend.canvas.Paint.Cap
import org.oscim.core.BoundingBox
import org.oscim.core.GeoPoint
import org.oscim.core.MapPosition
import org.oscim.event.Event
import org.oscim.event.Gesture
import org.oscim.event.GestureListener
import org.oscim.event.MotionEvent
import org.oscim.layers.Layer
import org.oscim.renderer.GLViewport
import org.oscim.renderer.LocationTextureRenderer
import org.oscim.layers.PathLayer
import org.oscim.layers.marker.ItemizedLayer
import org.oscim.layers.marker.MarkerInterface
import org.oscim.layers.marker.MarkerItem
import org.oscim.layers.marker.MarkerSymbol
import org.oscim.layers.tile.vector.VectorTileLayer
import org.oscim.layers.tile.vector.labeling.SteadyLabelLayer
import org.oscim.layers.tile.TileManager
import org.oscim.layers.tile.VectorTileRenderer
import org.oscim.utils.Parameters
import org.oscim.core.MercatorProjection
import org.oscim.core.Tile
import org.oscim.renderer.LocationCallback
import org.oscim.theme.styles.LineStyle
import org.oscim.tiling.source.mapfile.MapFileTileSource
import org.oscim.tiling.source.mapfile.MultiMapFileTileSource
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import org.oscim.map.Map as VMap

/** Something small drawn on the map: a saved place, a found place, the ends of a trip. */
class Mark(val at: LL, val color: Int, val letter: String, val pin: Boolean, val icon: String = "", val open: (() -> Unit)? = null)

/** The map view and everything drawn on it. It lives as long as the app, so it never has to load twice. */
@SuppressLint("StaticFieldLeak")
object Engine {
    private lateinit var app: Context
    private var view: MapView? = null
    private var base: VectorTileLayer? = null
    private var marks: ItemizedLayer? = null
    private var here: Dot? = null
    private var cam: Camera? = null
    private val lines = ArrayList<PathLayer>()
    private var built = ""
    private val ui = Handler(Looper.getMainLooper())
    private val density get() = app.resources.displayMetrics.density

    var error by mutableStateOf("")
    var bearing by mutableFloatStateOf(0f); private set
    /** True while the map moves along with the position. */
    var follow: Boolean
        get() = following
        set(v) {
            following = v
            cam?.follow = v
        }
    private var following by mutableStateOf(false)
    var onTap: (LL, Double) -> Unit = { _, _ -> }
    var onLong: (LL) -> Unit = {}
    /** the map came closer than zoom 10, or went out again */
    var onNear: () -> Unit = {}
    var near = false; private set
    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    fun view(ctx: Context): MapView {
        view?.let { old ->
            // A new screen: what was given to the graphics chip is gone with the old one, so the map starts anew
            keepView()
            (old.parent as? android.view.ViewGroup)?.removeView(old)
            cam?.sleep()
            old.onDestroy()
            view = null
            base = null
            marks = null
            here = null
            lines.clear()
            symbols.clear()
            built = ""
        }
        // The map glides on after a quick swipe or pinch
        Parameters.ANIMATOR2 = true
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
                val n = zoomOf(p.scale) >= 10
                if (n != near) { near = n; ui.post { onNear() } }
            }
            if (e === VMap.MOVE_EVENT && following) ui.post { follow = false }
        })
        val c = Camera(m) { x, y, acc ->
            here?.locationRenderer?.setLocation(x, y, acc * Tile.SIZE / (40075016.7 * kotlin.math.cos(Math.toRadians(MercatorProjection.toLatitude(y)))))
        }
        cam = c
        c.follow = following
        m.input.bind(VMap.InputListener { _, e ->
            when (e.action and MotionEvent.ACTION_MASK) {
                MotionEvent.ACTION_DOWN -> c.touch(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> c.touch(false)
            }
        })
        return v
    }

    private fun two(zoom: Double) = Math.pow(2.0, zoom)
    private fun zoomOf(scale: Double) = ln(scale) / ln(2.0)

    fun keepView() {
        val p = view?.map()?.mapPosition ?: return
        Store.saveView(p.latitude, p.longitude, zoomOf(p.scale))
    }

    fun resume() {
        view?.onResume()
        view?.map()?.updateMap(true)
        cam?.wake()
    }

    fun pause() {
        keepView()
        cam?.sleep()
        view?.onPause()
    }

    private fun source(english: Boolean): org.oscim.tiling.TileSource {
        val lang = if (english) "en" else "bn"
        val some = Pack.squares()
        if (some != null) {
            val file = Pack.file("bd.map")
            val small = MapFiles.overview(app)
            if (file != null && small != null) {
                fun one(path: String) = MultiMapFileTileSource().also { m -> MapFileTileSource().let { s -> s.setMapFile(path); s.setPreferredLanguage(lang); m.add(s) } }
                val (squares, mask) = some
                return PartSource(one(file.path), one(small.path)) { z, x, y -> squares.has(z, x, y, mask) }
            }
        }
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
            MapFiles.overview(app)?.let { add(it.path) }
            Pack.oldMaps().forEach { add(it.path) }
        }
        return m
    }

    /** Shows the map in the wanted look and language, from the newest files on the phone. */
    fun show(look: Boolean, colors: Int, rivers: Boolean, english: Boolean, version: Int) {
        val v = view ?: return
        val style = "$look $colors $rivers"
        val key = "$style/$english/$version"
        if (key == built) return
        val m = v.map()
        try {
            val theme = MapTheme.make(colors, look, rivers)
            val b = base
            if (b == null) {
                val layer = object : VectorTileLayer(m, TileManager(m, 250), VectorTileRenderer()) {
                    override fun getNumLoaders() = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(3, 6)
                }
                // A little beyond a zoom level before the tiles change, so a map near the limit doesn't go back and forth
                layer.manager.setZoomThresholds(1.85f, 1.15f)
                layer.setTileSource(source(english))
                m.setBaseMap(layer)
                base = layer
                m.setTheme(theme)
                // New tiles don't fade in from an empty colour
                layer.tileRenderer().setOverdrawColor(0)
                m.layers().add(Touch(m))
                repeat(6) {
                    val l = PathLayer(m, line(0, 1f))
                    l.isEnabled = false
                    lines.add(l)
                    m.layers().add(l)
                }
                m.layers().add(SteadyLabelLayer(m, layer))
                val none = MarkerSymbol(AndroidBitmap(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)), MarkerSymbol.HotspotPlace.CENTER)
                marks = ItemizedLayer(m, ArrayList<MarkerInterface>(), none, object : ItemizedLayer.OnItemGestureListener<MarkerInterface> {
                    override fun onItemSingleTapUp(i: Int, item: MarkerInterface): Boolean {
                        val go = ((item as? MarkerItem)?.uid as? Mark)?.open ?: return false
                        ui.post(go)
                        return true
                    }

                    override fun onItemLongPress(i: Int, item: MarkerInterface) = false
                }).also { m.layers().add(it) }
                here = Dot(m).also { l ->
                    l.locationRenderer.apply {
                        setBitmapMarker(AndroidBitmap(dot(false)))
                        setBitmapArrow(AndroidBitmap(dot(true)))
                        setAnimate(false)
                        setShowAccuracyZoom(12)
                        setColor(0xFF00845A.toInt())
                        setCallback(object : LocationCallback {
                            override fun hasRotation() = cam?.heading != null
                            override fun getRotation() = cam?.heading ?: 0f
                        })
                    }
                    l.isEnabled = false
                    m.layers().add(l)
                }
            } else {
                if (built.substringBefore('/') != style) {
                    m.setTheme(theme)
                    b.tileRenderer().setOverdrawColor(0)
                }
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

    /** The dot of the position. VTM shows a green glow at the edge of the screen while the position is outside it. Here nothing shows then. */
    private class Dot(m: VMap) : Layer(m) {
        val locationRenderer = object : LocationTextureRenderer(m, this) {
            override fun update(v: GLViewport) {
                super.update(v)
                if (buckets.get() == null) setReady(false)
            }
        }

        init { mRenderer = locationRenderer }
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
        l.removeAllItems(false)
        l.addItems(list.map { k ->
            MarkerItem(k, k.letter, "", GeoPoint(k.at.lat, k.at.lon)).apply {
                marker = symbols.getOrPut("${k.color}/${k.letter}/${k.pin}/${k.icon}/${if (k.icon.isEmpty()) "" else com.shad.syed.core.AppTheme.look?.id}") {
                    MarkerSymbol(AndroidBitmap(if (k.icon.isNotEmpty()) round(k.color, k.icon) else if (k.pin) pin(k.color) else badge(k.color, k.letter)),
                        if (k.pin) MarkerSymbol.HotspotPlace.BOTTOM_CENTER else MarkerSymbol.HotspotPlace.CENTER)
                }
            }
        })
        view?.map()?.updateMap(true)
    }

    /** The newest position. The dot and, while following, the map go there softly. */
    fun fix(p: LL, accuracy: Float, speed: Float, course: Float?) {
        here?.isEnabled = true
        cam?.fix(p, accuracy, speed, course)
    }

    /** Which way the phone points, null for a plain dot. */
    fun point(deg: Float?) { cam?.point(deg) }

    fun guide(on: Boolean, walking: Boolean) { cam?.guide(on, walking) }

    fun backToMe() {
        cam?.usualZoom()
        follow = true
    }

    // ---------------------------------------------------------------- moving the map
    fun center(): LL? = view?.map()?.mapPosition?.let { LL(it.latitude, it.longitude) }
    fun zoom(): Double = view?.map()?.mapPosition?.let { zoomOf(it.scale) } ?: 7.0

    fun goTo(p: LL, zoom: Double? = null, ms: Long = 650) {
        val m = view?.map() ?: return
        if (!Locator.onMap(p.lat, p.lon)) return
        val now = m.mapPosition
        val z = zoom?.let { max(it, zoomOf(now.scale)) } ?: zoomOf(now.scale)
        move(MapPosition(p.lat, p.lon, two(z)).setBearing(now.bearing).setTilt(0f), ms)
    }

    /** Glides there. A far place comes at once, because flying over half the country is slow and draws a lot. */
    private fun move(to: MapPosition, ms: Long) {
        val v = view ?: return
        val now = v.map().mapPosition
        val screens = kotlin.math.hypot(to.x - now.x, to.y - now.y) * min(now.scale, to.scale) * Tile.SIZE / max(1, v.height)
        if (v.width == 0 || screens > 6) cam?.jump(to) else cam?.go(to, ms)
    }

    fun north() {
        val m = view?.map() ?: return
        follow = false
        move(m.mapPosition.setBearing(0f).setTilt(0f), 350)
    }

    /** Shows all [points] in the part of the screen between [top] and [bottom] pixels of panels. */
    fun fit(points: List<LL>, top: Int, bottom: Int) {
        val v = view ?: return
        if (points.isEmpty() || points.any { !Locator.onMap(it.lat, it.lon) }) return
        follow = false
        val a = LL(points.minOf { it.lat }, points.minOf { it.lon })
        val b = LL(points.maxOf { it.lat }, points.maxOf { it.lon })
        fun y(lat: Double) = org.oscim.core.MercatorProjection.latitudeToY(lat)
        fun x(lon: Double) = org.oscim.core.MercatorProjection.longitudeToX(lon)
        val w = max(1, v.width) - 60 * density
        val h = max(300f * density, max(1, v.height) - top - bottom - 60 * density)
        val tile = Tile.SIZE
        val s = min(w / tile / max(1e-9, x(b.lon) - x(a.lon)), h / tile / max(1e-9, y(a.lat) - y(b.lat))).coerceIn(two(6.0), two(17.0))
        val cy = (y(a.lat) + y(b.lat)) / 2 + (bottom - top) / 2.0 / tile / s
        val to = MapPosition()
        to.x = (x(a.lon) + x(b.lon)) / 2
        to.y = cy.coerceIn(0.0, 1.0)
        to.scale = s
        move(to.setBearing(0f).setTilt(0f), 700)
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

    /** a small round card with one of the drawn icons: a bridge, a ferry, a hospital */
    private fun round(color: Int, icon: String) = picture(34f, 34f) { p, d ->
        val l = com.shad.syed.core.AppTheme.look!!
        val c = 17 * d
        p.color = l.card1
        p.setShadowLayer(2.5f * d, 0f, 1 * d, 0x66000000)
        drawCircle(c, c, 14 * d, p)
        p.clearShadowLayer()
        com.shad.syed.core.Soft.shine(this, android.graphics.RectF(3 * d, 3 * d, 31 * d, 31 * d), 14 * d, l)
        com.shad.syed.core.Ico.draw(this, icon, c, c, 7.8f * d, color, 1.8f * d)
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

/**
 * The map of some divisions: a square that is not completely on the phone is drawn from the small map of the whole country, so no hole is ever seen.
 */
private class PartSource(private val here: MultiMapFileTileSource, private val rest: MultiMapFileTileSource, private val has: (Int, Int, Int) -> Boolean) : org.oscim.tiling.TileSource(0, 20) {
    override fun open(): OpenResult { rest.open(); return here.open() }
    override fun close() { here.close(); rest.close() }
    override fun getDataSource(): org.oscim.tiling.ITileDataSource {
        val a = here.dataSource
        val b = rest.dataSource
        return object : org.oscim.tiling.ITileDataSource {
            override fun query(tile: org.oscim.layers.tile.MapTile, sink: org.oscim.tiling.ITileDataSink) =
                (if (has(tile.zoomLevel.toInt(), tile.tileX, tile.tileY)) a else b).query(tile, sink)
            override fun dispose() { a.dispose(); b.dispose() }
            override fun cancel() { a.cancel(); b.cancel() }
        }
    }
}
