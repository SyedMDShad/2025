package bd.shad.cctv

import org.junit.Assert.assertEquals
import org.junit.Test

class SerialTest {
    @Test fun shortSerial() {
        assertEquals("AW5786180", Dvr.shortSerial("DS-7108HGHI-K10820191020CCRRAW5786180WCVU"))
        assertEquals("FC0048217", Dvr.shortSerial("DS-7116HGHI-M11620210101CCRRFC0048217WCVU"))
    }

    @Test fun times() {
        val t = java.time.LocalDateTime.of(2026, 12, 21, 9, 5, 7)
        assertEquals("20261221T090507Z", Dvr.compactZ(t))
        assertEquals("2026-12-21T09:05:07Z", Dvr.isoZ(t))
        assertEquals(t, Dvr.parseIso("2026-12-21T09:05:07Z"))
        assertEquals("rtsp://x/Streaming/tracks/101/?starttime=20261221T090507Z&endtime=20261221T090507Z&name=a",
            Dvr.withTimes("rtsp://x/Streaming/tracks/101/?starttime=20261220T000000Z&endtime=20261220T010000Z&name=a", t, t))
    }
}
