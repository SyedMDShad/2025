package bd.shad.steps

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** A pretend phone: real steps, a sensor that counts since the last start, and both apps reading it. */
class EngineTest {
    private val z = ZoneId.of("Asia/Dhaka")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(z).toInstant().toEpochMilli()
    private inner class Phone(start: String) {
        var wall = at(start); var bootTrue = wall - 3_600_000; var boot = 5; var counter = 0.0; var el = 3_600_000L; val real = HashMap<String, Double>(); var n = 0
        fun pass(ms: Long) { wall += ms; el += ms }
        fun walk(steps: Int, ms: Long = steps * 600L) { val k = 20; for (i in 0 until k) { pass(ms / k); val a = steps / k + if (i < steps % k) 1 else 0; counter += a; real.merge(d(), a.toDouble(), Double::plus) } }
        fun d() = Engine.day(wall, z).toString()
        fun restart(offMs: Long) { wall += offMs; boot++; el = 20_000; counter = 0.0 }
        fun r(stream: Boolean = false) = Engine.Reading(counter, wall, el, boot, stream)
        /** exactly what SyedPlus does with its copy */
        fun plus(o: JSONObject) { val days = o.optJSONObject("days") ?: JSONObject(); val last = o.optDouble("counter", -1.0); val bn = wall - el; val re = Math.abs(bn - o.optLong("boot", 0)) > 60000
            val add = when { last < 0 -> 0.0; re || counter < last -> counter; else -> counter - last }; if (add > 0 && add < 100000) days.put(d(), days.optDouble(d(), 0.0) + add); o.put("days", days).put("counter", counter).put("boot", bn) }
    }
    private fun day(o: JSONObject, d: String) = o.optJSONObject("days")?.optDouble(d, 0.0) ?: 0.0
    private fun copy(o: JSONObject) = JSONObject(o.toString())

    @Test fun countsADay() { val p = Phone("2026-12-25T09:00:00"); val o = JSONObject(); Engine.read(o, p.r(), z)
        repeat(8) { p.walk(700); Engine.read(o, p.r(true), z); p.pass(3_000_000) }
        assertEquals(5600.0, day(o, "2026-12-25"), 0.1) }

    @Test fun walkAcrossMidnightIsSharedOut() { val p = Phone("2026-12-25T23:50:00"); val o = JSONObject(); Engine.read(o, p.r(), z)
        repeat(20) { p.walk(100, 60_000); Engine.read(o, p.r(true), z) }
        assertEquals(1000.0, day(o, "2026-12-25"), 110.0); assertEquals(2000.0, day(o, "2026-12-25") + day(o, "2026-12-26"), 0.1) }

    @Test fun restartLosesAndDoublesNothing() { val p = Phone("2026-12-25T09:00:00"); val o = JSONObject(); Engine.read(o, p.r(), z)
        p.walk(1000); Engine.read(o, p.r(true), z); p.restart(120_000); p.walk(300); Engine.read(o, p.r(), z); p.walk(200); Engine.read(o, p.r(true), z)
        assertEquals(1500.0, day(o, "2026-12-25"), 0.1) }

    @Test fun changedClockAddsNothing() { val p = Phone("2026-12-25T09:00:00"); val o = JSONObject(); Engine.read(o, p.r(), z)
        p.walk(4000); Engine.read(o, p.r(true), z); p.wall += 600_000; p.walk(10); Engine.read(o, p.r(true), z); p.wall -= 1_200_000; p.walk(10); Engine.read(o, p.r(true), z)
        assertEquals(4020.0, day(o, "2026-12-25"), 0.1) }

    @Test fun aClockFarInThePastIsNotUsed() { val p = Phone("2026-12-25T09:00:00"); val o = JSONObject(); Engine.read(o, p.r(), z); p.walk(500); Engine.read(o, p.r(true), z)
        p.restart(60_000); val w = p.wall; p.wall = 86_400_000; p.counter = 40.0; assertTrue(Engine.read(o, p.r(), z).adds.isEmpty()); p.wall = w + 60_000; p.el += 60_000; p.counter = 90.0; Engine.read(o, p.r(), z)
        assertEquals(590.0, day(o, "2026-12-25"), 0.1); assertEquals(1, o.getJSONObject("days").length()) }

    @Test fun sensorGlitch() { val p = Phone("2026-12-25T09:00:00"); p.counter = 20000.0; val o = JSONObject(); Engine.read(o, p.r(), z); p.walk(500); Engine.read(o, p.r(true), z)
        val c = p.counter; p.counter = 0.0; p.pass(5000); Engine.read(o, p.r(true), z); p.counter = c; p.walk(20); Engine.read(o, p.r(true), z); p.walk(100); Engine.read(o, p.r(true), z)
        assertEquals(620.0, day(o, "2026-12-25"), 1.0) }

    @Test fun sensorHubStartsAgain() { val p = Phone("2026-12-25T09:00:00"); p.counter = 9000.0; val o = JSONObject(); Engine.read(o, p.r(), z); p.counter = 0.0; repeat(100) { p.walk(100); Engine.read(o, p.r(true), z) }
        assertEquals(10000.0, day(o, "2026-12-25"), 1.0) }

    @Test fun closedForTwoDays() { val p = Phone("2026-12-25T18:00:00"); val o = JSONObject(); Engine.read(o, p.r(), z)
        p.walk(1000); p.pass(48 * 3_600_000L); p.walk(500); Engine.read(o, p.r(), z)
        val d = o.getJSONObject("days"); assertEquals(1500.0, d.keys().asSequence().sumOf { d.getDouble(it) }, 0.1); assertEquals(3, d.length()) }

    @Test fun oldFileFromVersion1GoesOn() { val p = Phone("2026-12-25T15:00:00"); p.counter = 8000.0; val o = JSONObject().put("days", JSONObject().put("2026-12-01", 7123.0).put("2026-12-25", 3000.0)).put("counter", 7600.0).put("boot", p.wall - p.el + 900)
        Engine.read(o, p.r(), z); assertEquals(3400.0, day(o, "2026-12-25"), 0.1); assertEquals(7123.0, day(o, "2026-12-01"), 0.0); p.walk(100); Engine.read(o, p.r(true), z); assertEquals(3500.0, day(o, "2026-12-25"), 0.1) }

    /** both apps count and send their copies back and forth for a week, with restarts, a clock change and one app asleep at times */
    @Test fun bothAppsTogether() { val rnd = java.util.Random(7)
        repeat(60) { round -> val p = Phone("2026-12-20T07:00:00"); var mine = JSONObject(); var plus = JSONObject(); Engine.read(mine, p.r(), z); p.plus(plus); val fix = ArrayList<Engine.Add>()
            for (i in 0 until 7 * 24 * 4) {
                if (rnd.nextInt(3) == 0) p.walk(rnd.nextInt(900) + 1, 540_000) else p.pass(540_000)
                p.pass(360_000)
                if (rnd.nextInt(150) == 0) { p.plus(plus); if (rnd.nextBoolean()) Engine.read(mine, p.r(true), z); p.restart(60_000L + rnd.nextInt(300_000)) }
                if (rnd.nextInt(4) != 0) Engine.read(mine, p.r(true), z)
                if (rnd.nextInt(3) != 0) { p.plus(plus); if (Engine.merge(mine, copy(plus), p.r(), z, fix)) plus = copy(mine) } else if (rnd.nextInt(3) == 0) plus = copy(mine) }
            Engine.read(mine, p.r(true), z); Engine.merge(mine, copy(plus), p.r(), z, fix)
            val sum = mine.getJSONObject("days").let { d -> d.keys().asSequence().sumOf { d.getDouble(it) } }; val real = p.real.values.sum()
            assertTrue("round $round: $sum of $real", sum <= real + 0.5 && sum >= real * 0.985) } }

    @Test fun syedPlusCountingTwiceIsNotTakenOver() { val p = Phone("2026-12-25T09:00:00"); p.counter = 30000.0; val o = JSONObject().put("days", JSONObject().put("2026-12-24", 5000.0)); Engine.read(o, p.r(), z)
        p.pass(86_400_000L); p.walk(1000); Engine.read(o, p.r(true), z); val plus = copy(o); p.wall += 200_000; p.walk(50); p.plus(plus)      // the clock jump makes SyedPlus add all 31050 again
        assertTrue(day(plus, "2026-12-26") > 30000); assertTrue(Engine.merge(o, plus, p.r(), z, ArrayList())); assertEquals(1050.0, day(o, "2026-12-26"), 60.0) }

    @Test fun stepsBeforeARestartComeFromSyedPlus() { val p = Phone("2026-12-25T09:00:00"); val o = JSONObject(); Engine.read(o, p.r(), z); p.pass(60_000); Engine.read(o, p.r(true), z); val plus = copy(o)
        p.walk(900); p.plus(plus); p.restart(60_000); p.walk(100); Engine.read(o, p.r(), z); assertEquals(100.0, day(o, "2026-12-25"), 0.1)
        assertFalse(Engine.merge(o, copy(plus), p.r(), z, ArrayList()) && day(o, "2026-12-25") < 1000); assertEquals(1000.0, day(o, "2026-12-25"), 0.1)
        Engine.merge(o, copy(plus), p.r(), z, ArrayList()); assertEquals(1000.0, day(o, "2026-12-25"), 0.1) }

    @Test fun freshInstallTakesAllFromSyedPlus() { val p = Phone("2026-12-25T09:00:00"); p.counter = 700.0; val plus = JSONObject().put("days", JSONObject().put("2026-12-24", 5000.0).put("2026-12-25", 700.0)); plus.put("counter", 700.0).put("boot", p.wall - p.el)
        val o = JSONObject(); assertFalse(Engine.merge(o, plus, p.r(), z, ArrayList())); p.walk(30); Engine.read(o, p.r(), z); assertEquals(730.0, day(o, "2026-12-25"), 0.1); assertEquals(5000.0, day(o, "2026-12-24"), 0.1) }

    @Test fun walksAndActiveMinutes() { var act = 0; val walks = ArrayList<Triple<Long, Long, Int>>(); val m = Minutes({ _, _ -> act++ }, { a, b, n -> walks += Triple(a, b, n) }); var t = at("2026-12-25T07:00:00")
        repeat(15) { t += 60_000; m.add(Engine.Add(t - 60_000, t, 105, true)) }; t += 120_000; repeat(5) { t += 60_000; m.add(Engine.Add(t - 60_000, t, 105, true)) }
        t += 1_800_000; repeat(4) { t += 60_000; m.add(Engine.Add(t - 60_000, t, 90, true)) }; m.settle(t + 600_000)
        assertEquals(24, act); assertEquals(1, walks.size); assertEquals(2100, walks[0].third); assertEquals(22 * 60_000L, walks[0].second - walks[0].first) }

    @Test fun oneBigPacketOfAWalk() { val walks = ArrayList<Int>(); var act = 0; val m = Minutes({ _, _ -> act++ }, { _, _, n -> walks += n }); val t = at("2026-12-25T07:30:00"); m.add(Engine.Add(t - 1_800_000, t, 1700, true)); m.settle(t + 600_000); assertEquals(listOf(1700), walks); assertTrue(act in 16..18) }

    @Test fun nightGetsFewSteps() { val m = Engine.split(Engine.Add(at("2026-12-25T20:00:00"), at("2026-12-26T09:00:00"), 1000, false), z, null); assertEquals(1000.0, m.values.sumOf { it.sum() }, 0.1); assertTrue(m.values.sumOf { it.slice(0..4).sum() } < 100) }
}
