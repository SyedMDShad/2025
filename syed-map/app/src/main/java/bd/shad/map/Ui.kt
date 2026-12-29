package bd.shad.map

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import bd.shad.map.find.Extra
import bd.shad.map.find.Found
import bd.shad.map.find.Group
import bd.shad.map.find.Kinds
import bd.shad.map.route.LL
import bd.shad.map.route.Route
import bd.shad.map.route.Travel
import bd.shad.map.route.distance
import bd.shad.map.transit.Ride
import bd.shad.map.transit.Trip
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** A place on the screen: found, touched, saved or sent by another app. */
data class Spotted(
    val name: String, val other: String, val kind: Int, val at: LL, val area: String,
    val extra: Extra? = null, val saved: SavedPlace? = null, val mine: Boolean = false, val bridge: Bridge? = null
) {
    companion object {
        fun of(f: Found): Spotted {
            val en = Store.labels == 0
            val first = if (en) f.en.ifEmpty { f.name } else f.name
            val second = if (en) f.name else f.en
            return Spotted(first, second.takeIf { it != first } ?: "", f.kind, f.at, if (en) f.areaEn else f.area, f.extra)
        }

        fun of(s: SavedPlace) = Spotted(s.name, "", 199, LL(s.lat, s.lon), s.kind.label, saved = s)
        fun of(r: Store.Recent) = Spotted(r.name, r.en, r.kind, LL(r.lat, r.lon), r.area)
        fun of(b: Bridge) = if (Store.labels == 0) Spotted(b.en, b.bn.takeIf { it != b.en } ?: "", if (b.kind == 0) 152 else 104, b.at, "", bridge = b)
            else Spotted(b.bn, b.en.takeIf { it != b.bn } ?: "", if (b.kind == 0) 152 else 104, b.at, "", bridge = b)
        fun me() = Spotted("My location", "", 199, Locator.here ?: LL(0.0, 0.0), "", mine = true)
    }
}

/** Steps are not here: they are a window of their own. SAVED is a page inside More. */
enum class Tab { MAP, RIDES, TOOLS, SAVED, MORE }

/** What the screen shows. It lives outside the screen, so nothing is lost when a page changes. */
object Ui {
    var tab by mutableStateOf(Tab.MAP)
    var place by mutableStateOf<Spotted?>(null); private set
    /** "" for the map's own search, "from", "to" or "stop" when a trip needs a place. */
    var search by mutableStateOf<String?>(null)
    var typed by mutableStateOf("")
    var found by mutableStateOf(listOf<Spotted>()); private set
    var finding by mutableStateOf(false); private set
    var group by mutableStateOf<Group?>(null); private set
    var near by mutableStateOf(listOf<Spotted>()); private set
    var save by mutableStateOf<Spotted?>(null)
    /** A sheet over the map: "look" for its colours, "spot" for the exact place [exact], "" for none. */
    var sheet by mutableStateOf("")
    var exact by mutableStateOf<Spotted?>(null); private set
    /** Nearest help is open, with what was found; [helpKind] 0 all, 1 hospital, 2 police, 3 fire. */
    var helping by mutableStateOf(false); private set
    var help by mutableStateOf(listOf<Help.At>()); private set
    var helpBusy by mutableStateOf(false); private set
    var helpKind by mutableIntStateOf(0); private set
    /** Set while he points at the map to choose the start, the goal or a stop. */
    var picking by mutableStateOf<String?>(null)
    /** Set while the phone still looks for the position: "map" to show it, or "from", "to", "stop" for a trip, "start" to set off. */
    var waiting by mutableStateOf<String?>(null)
    /** What a new place is saved as, and its name when that was typed in the search. */
    private var addAs: Pair<Kind, String> = Kind.OTHER to ""
    var saveAs by mutableStateOf(Kind.OTHER); private set
    /** Asks whether to set off from here, because the trip starts somewhere else. */
    var fromHere by mutableStateOf(false)
    private var setOff = false

    // The trip
    var trip by mutableStateOf(false); private set
    var from by mutableStateOf<Spotted?>(null)
    var to by mutableStateOf<Spotted?>(null)
    var stops by mutableStateOf(listOf<Spotted>())
    var travel by mutableStateOf(Travel.CAR); private set
    var routes by mutableStateOf(listOf<Route>()); private set
    /** Bus, metro and train in place of his own car or feet. */
    var byBus by mutableStateOf(false); private set
    var trips by mutableStateOf(listOf<Trip>()); private set
    var chosen by mutableIntStateOf(0); private set
    var looking by mutableStateOf(false); private set
    var trouble by mutableStateOf(""); private set
    var steps by mutableStateOf(false)
    /** How much of the map the panels cover, in pixels. */
    var topPx = 0
    var bottomPx = 0

    private val work = Executors.newSingleThreadExecutor()
    private val road = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val asked = AtomicInteger()
    private val tripNo = AtomicInteger()

    fun init() {
        byBus = Store.travelMode == 4
        travel = when (Store.travelMode) { 1 -> Travel.BIKE; 2 -> Travel.WALK; 3 -> Travel.CYCLE; else -> Travel.CAR }
        work.execute { runCatching { Atlas.transit() } }
        Engine.onNear = { if (Store.bridges) marks() }
        Engine.onTap = { p, wide -> touched(p, wide) }
        Engine.onLong = { p -> if (!Guide.on) if (picking != null) pick(p) else drop(p) }
    }

    // ---------------------------------------------------------------- places
    private fun touched(p: LL, wide: Double) {
        if (Guide.on) return
        if (picking != null) return pick(p)
        if (trip) return
        // his own dot: the exact spot
        val me = Locator.here
        if (me != null && place == null && distance(me, p) < wide * 0.9) return spot(Spotted.me())
        work.execute {
            val f = if (Engine.zoom() >= 11) runCatching { Atlas.places()?.at(p, wide) }.getOrNull() else null
            main.post {
                if (f != null) open(Spotted.of(f), false) else if (place != null) close()
            }
        }
    }

    private fun named(p: LL): Spotted {
        val r = Atlas.road(p)
        val a = Atlas.area(p)
        return Spotted(r.ifEmpty { "Point on the map" }, "", 199, p, a.ifEmpty { "%.5f, %.5f".format(java.util.Locale.US, p.lat, p.lon) })
    }

    fun spot(s: Spotted) {
        exact = s
        sheet = "spot"
    }

    /** The exact place where he stands; waits for the position when it is not there yet. */
    fun mySpot(askPosition: () -> Unit) {
        if (Locator.here != null && !Locator.away) return spot(Spotted.me())
        waiting = "spot"
        askPosition()
    }

    // ---------------------------------------------------------------- help
    fun helpOnly(k: Int) { helpKind = k; marks(); helpFit() }
    private fun helpFit() { val l = help.filter { helpKind == 0 || it.kind == helpKind }.take(5).map { it.spot.at }; if (l.isNotEmpty()) Engine.fit(l + listOfNotNull(Locator.here), topPx, bottomPx) }

    fun showHelp(on: Boolean) {
        if (on) show(null)
        helping = on
        help = emptyList()
        helpKind = 0
        marks()
        if (!on) return
        val at = Locator.here ?: Engine.center() ?: return
        helpBusy = true
        work.execute {
            val l = Help.KINDS.flatMapIndexed { i, k ->
                val db = Atlas.places()
                var f = runCatching { db?.nearby(k, at, 8000.0, 6) }.getOrNull() ?: emptyList()
                if (f.size < 3) f = runCatching { db?.nearby(k, at, 50_000.0, 6) }.getOrNull() ?: emptyList()
                // real hospitals first; clinics only where there are few
                if (i == 0) f = f.filter { it.kind == 40 }.takeIf { it.size >= 3 } ?: runCatching { db?.nearby(listOf(40), at, 20_000.0, 4) }.getOrNull().orEmpty().let { h -> (h + f).distinctBy { it.at } }.take(6)
                f.map { Help.At(Spotted.of(it), i + 1, distance(at, it.at), 0) }
            }.sortedBy { it.meters }
            main.post { if (helping) { help = l; helpBusy = false; marks(); helpFit() } }
            // then the real way by car, one after the other
            road.execute {
                val r = Atlas.router() ?: return@execute
                val out = l.map { h -> if (!helping) return@execute; runCatching { r.routes(listOf(at, h.spot.at), Travel.CAR, null, 0).firstOrNull() }.getOrNull()?.let { Help.At(h.spot, h.kind, it.meters, maxOf(1, Math.round(it.seconds / 60).toInt())) } ?: h }
                main.post { if (helping) help = out.sortedWith(compareBy({ if (it.minutes > 0) it.minutes else (it.meters / 360).toInt() + 1 }, { it.meters })) }
            }
        }
    }

    fun drop(p: LL) {
        if (trip) return
        work.execute { val s = named(p); main.post { open(s, false) } }
    }

    private fun pick(p: LL) {
        val what = picking ?: return
        picking = null
        if (what == "add") {
            work.execute {
                val s = named(p)
                main.post {
                    open(s, false)
                    saveAs = addAs.first
                    save = s.copy(name = addAs.second)
                }
            }
            return
        }
        work.execute { val s = named(p); main.post { use(what, s) } }
    }

    fun open(s: Spotted, move: Boolean = true) {
        tab = Tab.MAP
        search = null
        sheet = ""
        if (trip) endTrip()
        place = s
        Engine.follow = false
        if (move) Engine.goTo(s.at, if (Kinds.isArea(s.kind)) 13.5 else 16.5)
        marks()
    }

    /** He points at the map and names a place that the map does not have. */
    fun addPlace(kind: Kind = Kind.OTHER, name: String = "", near: LL? = null) {
        tab = Tab.MAP
        search = null
        close()
        show(null)
        addAs = kind to name
        if (near != null) Engine.goTo(near, 15.5) else if (Engine.zoom() < 15) Locator.here?.let { Engine.goTo(it, 17.0) }
        picking = "add"
    }

    fun edit(s: Spotted) {
        saveAs = s.saved?.kind ?: Kind.OTHER
        save = s
    }

    /** The position came: do what waited for it. */
    fun hereNow() {
        val what = waiting ?: return
        waiting = null
        when (what) {
            "map" -> Engine.follow = true
            "spot" -> spot(Spotted.me())
            "start" -> if (trip) begin()
            else -> use(what, Spotted.me())
        }
        if (what == "map") Locator.here?.let { Engine.goTo(it, 16.4) }
    }

    fun close() {
        place = null
        marks()
    }

    fun show(g: Group?) {
        group = g
        helping = false
        help = emptyList()
        near = emptyList()
        place = null
        if (g == null) return marks()
        val at = Engine.center() ?: return
        val z = Engine.zoom()
        val me = Locator.here
        work.execute {
            val centre = if (me != null && distance(me, at) < 3000) me else at
            var l = runCatching { Atlas.places()?.nearby(g, centre, if (z > 14) 3000.0 else 8000.0, 60) }.getOrNull() ?: emptyList()
            if (l.size < 8) l = runCatching { Atlas.places()?.nearby(g, centre, 30_000.0, 60) }.getOrNull() ?: emptyList()
            val out = l.map { Spotted.of(it) }
            main.post {
                if (group == g) {
                    near = out
                    marks()
                    if (out.isNotEmpty()) Engine.fit(out.take(12).map { it.at }, topPx, bottomPx)
                }
            }
        }
    }

    /** Puts the pins and badges on the map. */
    fun marks() {
        val list = ArrayList<Mark>()
        if (Store.showSaved && !Guide.on) for (s in Store.saved)
            list += Mark(LL(s.lat, s.lon), (PINS.getOrNull(s.color) ?: savedColor(s.kind)).argb(), if (s.color >= 0) "" else s.kind.letter, s.color >= 0) { if (!trip && !Guide.on) open(Spotted.of(s), false) }
        if (Store.bridges && !trip && !Guide.on && group == null && !helping) for (b in Bridges.all()) if (b.great || Engine.near)
            list += Mark(b.at, look().let { if (b.kind == 0) it.gold else it.blue }, "", false, b.icon) { open(Spotted.of(b), false) }
        if (helping) for (h in help) if (helpKind == 0 || h.kind == helpKind) list += Mark(h.spot.at, look().let { when (h.kind) { 1 -> it.hot; 2 -> it.blue; else -> it.gold } }, "", false, Help.icon(h.kind)) { open(h.spot, false) }
        if (!trip && !Guide.on) for (s in near) list += Mark(s.at, kindColor(s.kind).argb(), "", true) { open(s, false) }
        if (trip || Guide.on) {
            from?.let { if (!it.mine) list += Mark(it.at, 0xFF00754F.toInt(), "A", false) }
            if (byBus && !Guide.on) trips.getOrNull(chosen)?.legs?.forEach { l ->
                for (s in listOf(l.from, l.to)) s.at?.let { list += Mark(it, rideColor(l.ride).argb(), if (l.ride == Ride.BUS) "B" else if (l.ride == Ride.METRO) "M" else "T", false) }
            }
            stops.forEachIndexed { i, s -> list += Mark(s.at, 0xFF5B6B7A.toInt(), "${i + 1}", false) }
            to?.let { list += Mark(it.at, 0xFFE02B3C.toInt(), "", true) }
        } else place?.let { list += Mark(it.at, 0xFFE02B3C.toInt(), "", true) }
        Engine.setMarks(list)
    }

    private fun look() = com.shad.syed.core.AppTheme.look ?: com.shad.syed.core.Style.look()

    private fun androidx.compose.ui.graphics.Color.argb() =
        (0xFF shl 24) or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

    // ---------------------------------------------------------------- search
    fun type(text: String) {
        typed = text
        val no = asked.incrementAndGet()
        if (text.isBlank()) {
            found = emptyList()
            finding = false
            return
        }
        finding = true
        val near = Locator.here ?: Engine.center()
        work.execute {
            if (no != asked.get()) return@execute
            val l = runCatching { Atlas.places()?.search(text, near) }.getOrNull() ?: emptyList()
            // His own places first
            val q = text.trim().lowercase()
            val own = Store.saved.filter { it.name.lowercase().contains(q) || it.kind != Kind.OTHER && it.kind.label.lowercase().startsWith(q) }
            val out = own.map { Spotted.of(it) } + l.map { Spotted.of(it) }
            main.post {
                if (no == asked.get()) {
                    found = out
                    finding = false
                }
            }
        }
    }

    fun openSearch(what: String) {
        search = what
        typed = ""
        found = emptyList()
    }

    fun take(s: Spotted) {
        val what = search ?: ""
        search = null
        if (!s.mine && s.saved == null) Store.remember(Store.Recent(s.name, s.other, s.kind, s.at.lat, s.at.lon, s.area))
        if (what.isEmpty()) {
            group = null
            near = emptyList()
            open(s)
        } else use(what, s)
    }

    private fun use(what: String, s: Spotted) {
        when (what) {
            "from" -> from = s
            "to" -> to = s
            "stop" -> stops = stops + s
        }
        trip = true
        plan()
    }

    // ---------------------------------------------------------------- trips
    fun go(s: Spotted?) {
        helping = false
        to = s
        if (from == null || from!!.mine) from = if (Locator.here != null) Spotted.me() else null
        stops = emptyList()
        place = null
        group = null
        near = emptyList()
        trip = true
        tab = Tab.MAP
        plan()
    }

    /** The trip begins at [s]; the goal is chosen next. */
    fun startAt(s: Spotted) {
        helping = false
        from = s
        to = null
        stops = emptyList()
        place = null
        group = null
        near = emptyList()
        trip = true
        tab = Tab.MAP
        plan()
    }

    fun swap() {
        val a = from
        from = to
        to = a
        stops = stops.reversed()
        plan()
    }

    fun byBus() {
        byBus = true
        stops = emptyList()
        Store.setTravel(4)
        plan()
    }

    fun by(t: Travel) {
        byBus = false
        travel = t
        Store.setTravel(when (t) { Travel.BIKE -> 1; Travel.WALK -> 2; Travel.CYCLE -> 3; else -> 0 })
        plan()
    }

    fun moveStop(from: Int, to: Int) {
        stops = stops.toMutableList().apply { add(to, removeAt(from)) }
        plan()
    }

    /** The stops in the order that makes the shortest way. */
    fun bestOrder() {
        val a = from?.let { if (it.mine) Locator.here else it.at } ?: return
        val b = to?.let { if (it.mine) Locator.here else it.at } ?: return
        val o = StopMath.order(a, stops.map { it.at }, b)
        if (o != stops.indices.toList()) { stops = o.map { stops[it] }; plan() }
    }

    fun dropStop(i: Int) {
        stops = stops.filterIndexed { j, _ -> j != i }
        plan()
    }

    fun plan() {
        val no = tripNo.incrementAndGet()
        routes = emptyList()
        trips = emptyList()
        chosen = 0
        steps = false
        trouble = ""
        marks()
        draw()
        val a = from?.let { if (it.mine) Locator.here else it.at }
        val b = to?.let { if (it.mine) Locator.here else it.at }
        if (a == null || b == null) {
            looking = false
            return
        }
        looking = true
        if (byBus) return ride(no, a, b)
        val t = travel
        val all = listOf(a) + stops.map { it.at } + b
        road.execute {
            val r = runCatching { Atlas.router()?.routes(all, t, null, 2) { no != tripNo.get() } }
            main.post {
                if (no != tripNo.get()) return@post
                looking = false
                routes = r.getOrNull() ?: emptyList()
                if (routes.isEmpty()) trouble = when {
                    Pack.have == 0 -> "Directions need the offline map. Get it in More."
                    r.isFailure -> "The way could not be worked out: ${r.exceptionOrNull()?.message}"
                    else -> "No road joins these places on the map. One of them may be on an island or a char."
                }
                draw()
                if (routes.isNotEmpty()) {
                    if (setOff) startGuide(MapApp.app) else Engine.fit(routes[0].points, topPx, bottomPx)
                }
                setOff = false
            }
        }
    }

    private fun ride(no: Int, a: LL, b: LL) {
        road.execute {
            val r = runCatching {
                val t = Atlas.transit()
                val (now, day) = Rides.clock()
                val long = t.railway(a, b, now, day)
                (if (distance(a, b) < 60_000) t.city(a, b) else emptyList()) + long
            }
            main.post {
                if (no != tripNo.get()) return@post
                looking = false
                trips = r.getOrNull() ?: emptyList()
                if (trips.isEmpty()) trouble = when {
                    r.isFailure -> "The way could not be worked out: ${r.exceptionOrNull()?.message}"
                    distance(a, b) < 700 -> "It is close enough to walk."
                    else -> "No bus, metro or train of this app joins these places. It has Dhaka's city buses, the metro and the trains. No free list of long distance buses and launches can be trusted yet."
                }
                marks()
                draw()
                trips.firstOrNull()?.let { Engine.fit(it.line(), topPx, bottomPx) }
            }
        }
    }

    private fun Trip.line() = legs.flatMap { l -> l.path.mapNotNull { it.at } }

    fun choose(i: Int) {
        chosen = i
        draw()
        if (byBus) {
            marks()
            trips.getOrNull(i)?.let { Engine.fit(it.line(), topPx, bottomPx) }
        }
        routes.getOrNull(i)?.let { Engine.fit(it.points, topPx, bottomPx) }
    }

    var dark = false

    fun draw() {
        val guided = Guide.route
        if (Guide.on && guided != null) Engine.drawRoutes(guided.points, emptyList(), dark, guided.travel == Travel.WALK)
        else if (byBus) Engine.drawRoutes(trips.getOrNull(chosen)?.line(), emptyList(), dark, true)
        else {
            val r = routes.getOrNull(chosen)
            Engine.drawRoutes(r?.points, routes.filterIndexed { i, _ -> i != chosen }.map { it.points }, dark, travel == Travel.WALK)
        }
    }

    fun endTrip() {
        tripNo.incrementAndGet()
        trip = false
        looking = false
        from = null
        to = null
        stops = emptyList()
        routes = emptyList()
        trips = emptyList()
        trouble = ""
        steps = false
        setOff = false
        fromHere = false
        if (waiting != "map" && waiting != "spot") waiting = null
        draw()
        marks()
    }

    /** The Start button: follows him from here. A trip that starts elsewhere first asks. */
    fun begin() {
        val me = Locator.here
        val a = from ?: return
        when {
            me == null -> waiting = "start"
            a.mine || distance(me, a.at) < 200 -> startGuide(MapApp.app)
            else -> fromHere = true
        }
    }

    /** Plans the trip again from where he is, and sets off. */
    fun beginHere() {
        from = Spotted.me()
        setOff = true
        plan()
    }

    fun startGuide(ctx: Context) {
        val r = routes.getOrNull(chosen) ?: return
        val goal = to ?: return
        Guide.start(ctx, r, stops.map { it.at } + goal.at, goal.name)
        steps = false
        draw()
        marks()
    }

    fun stopGuide() {
        Guide.stop()
        Engine.north()
        endTrip()
    }
}
