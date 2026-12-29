package bd.shad.cctv

import org.junit.Assert.assertEquals
import org.junit.Test

class SerialTest {
    @Test fun shortSerial() {
        assertEquals("AB1234567", Dvr.shortSerial("DS-7108HGHI-K10820200101CCRRAB1234567WCVU"))
        assertEquals("CD7654321", Dvr.shortSerial("DS-7116HGHI-M11620200202CCRRCD7654321WCVU"))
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
