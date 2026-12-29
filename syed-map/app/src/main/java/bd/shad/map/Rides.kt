package bd.shad.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import bd.shad.map.transit.Ride
import bd.shad.map.transit.Stop
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** What the bus, metro and train pages show. It stays when he looks at another page and comes back. */
object Rides {
    var part by mutableStateOf(Ride.BUS)
    /** The two ends, by stop number: one pair for each kind of ride. -1 = not chosen. */
    var from by mutableStateOf(listOf(-1, -1, -1)); private set
    var to by mutableStateOf(listOf(-1, -1, -1)); private set
    /** 0 = today, 1 = tomorrow and so on. */
    var day by mutableIntStateOf(0)
    /** Pages that lie on top of each other, the last one is seen. */
    var pages by mutableStateOf(listOf<RidePage>()); private set

    fun open(p: RidePage) { pages = pages + p }
    fun back() { pages = pages.dropLast(1) }

    fun choose(r: Ride, start: Boolean, stop: Int) {
        if (start) from = from.mapIndexed { i, x -> if (i == r.ordinal) stop else x }
        else to = to.mapIndexed { i, x -> if (i == r.ordinal) stop else x }
    }

    fun swap(r: Ride) {
        val a = from[r.ordinal]
        choose(r, true, to[r.ordinal])
        choose(r, false, a)
    }

    /** From a place on the map to the page with what leaves there. */
    fun leaveFrom(s: Stop) {
        part = s.ride
        choose(s.ride, true, s.id)
        choose(s.ride, false, -1)
        pages = emptyList()
        Ui.tab = Tab.RIDES
    }

    /** Minutes of the day and the weekday (0 = Sunday) in Bangladesh. */
    fun clock(): Pair<Int, Int> {
        val c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"))
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) to c.get(Calendar.DAY_OF_WEEK) - 1
    }

    /** "7:05 AM", or "07:05" when the phone shows 24 hours. */
    fun time(minutes: Int): String {
        val m = Math.floorMod(minutes, 1440)
        return if (android.text.format.DateFormat.is24HourFormat(MapApp.app)) "%02d:%02d".format(Locale.US, m / 60, m % 60)
        else "%d:%02d %s".format(Locale.US, (m / 60 + 11) % 12 + 1, m % 60, if (m < 720) "AM" else "PM")
    }

    fun length(minutes: Int) = if (minutes < 60) "$minutes min" else "${minutes / 60} h" + if (minutes % 60 > 0) " ${minutes % 60} min" else ""
}

sealed interface RidePage {
    class Pick(val ride: Ride, val start: Boolean) : RidePage
    class Bus(val no: Int, val from: Int = -1, val to: Int = -1) : RidePage
    class Chart(val no: Int, val from: Int = -1, val to: Int = -1) : RidePage
    class Train(val number: String, val from: Int = -1, val to: Int = -1) : RidePage
    data object AllBuses : RidePage
    data object NewBuses : RidePage
    data object Services : RidePage
    class Service(val id: String) : RidePage
    data object Helplines : RidePage
    data object Fare : RidePage
    data object Offline : RidePage
}

fun rideColor(r: Ride) = Color(when (r) { Ride.BUS -> 0xFF1F6FB2; Ride.METRO -> 0xFFC2283B; Ride.TRAIN -> 0xFF7A4BB5 })
