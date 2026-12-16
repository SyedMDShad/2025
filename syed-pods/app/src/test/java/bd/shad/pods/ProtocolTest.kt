package bd.shad.pods

import org.junit.Assert.*
import org.junit.Test

class ProtocolTest {
    private fun hex(s: String) = s.split(" ").filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

    @Test fun batteryPacket() {
        val m = Aap.parse(hex("04 00 04 00 04 00 03 02 01 64 02 01 04 01 63 01 01 08 01 11 02 01")) as Aap.Msg.Battery
        assertEquals(100, m.right!!.level); assertFalse(m.right!!.charging)
        assertEquals(99, m.left!!.level); assertTrue(m.left!!.charging)
        assertEquals(17, m.case!!.level)
    }

    @Test fun noiseModePacket() {
        val m = Aap.parse(hex("04 00 04 00 09 00 0D 03 00 00 00")) as Aap.Msg.Control
        assertEquals(Aap.Id.LISTENING, m.id); assertEquals(Aap.MODE_TRANSPARENCY, m.first)
        assertArrayEquals(hex("04 00 04 00 09 00 0D 02 00 00 00"), Aap.control(Aap.Id.LISTENING, Aap.MODE_ANC))
        assertArrayEquals(hex("04 00 04 00 09 00 28 02 00 00 00"), Aap.toggle(Aap.Id.CONVERSATION, false))
        assertArrayEquals(hex("04 00 04 00 09 00 39 08 00 00 00"), Aap.stemConfig(false, false, false, true))
    }

    @Test fun earAndStemAndConversation() {
        val e = Aap.parse(hex("04 00 04 00 06 00 00 01")) as Aap.Msg.Ear
        assertEquals(1, e.inEarCount)
        val s = Aap.parse(hex("04 00 04 00 19 00 08 01")) as Aap.Msg.Stem
        assertEquals(8, s.type); assertEquals(1, s.bud)
        val c = Aap.parse(hex("04 00 04 00 4B 00 02 00 01 02")) as Aap.Msg.Conversation
        assertEquals(2, c.level)
    }

    @Test fun renamePacket() {
        assertArrayEquals(hex("04 00 04 00 1A 00 01 03 00 41 42 43"), Aap.rename("ABC"))
    }

    @Test fun infoPacket() {
        val raw = "040004001d0002d5000400416972506f64732050726f004133303438004170706c6520496e632e0051584e524848595850360036312e313836383034303030323030303030302e323731330036312e313836383034303030323030303030302e3237313300312e302e3000636f6d2e6170706c652e6163636573736f72792e757064617465722e6170702e3731004859394c5432454632364a59004833504c5748444a32364b3000363335373533360089312a6567a5400f84a3ca234947efd40b90d78436ae5946748d70273e66066a2589300035333935303630363400"
        val p = raw.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val m = Aap.parse(p) as Aap.Msg.Info
        assertEquals("AirPods Pro", m.name)
        assertEquals("A3048", m.modelNumber)
        assertEquals("Apple Inc.", m.manufacturer)
        assertEquals("QXNRHHYXP6", m.serial)
        assertEquals("HY9LT2EF26JY", m.serialLeft)
        assertEquals("H3PLWHDJ26K0", m.serialRight)
    }

    @Test fun keysPacket() {
        val irk = (1..16).map { it.toByte() }.toByteArray()
        val enc = (17..32).map { it.toByte() }.toByteArray()
        val p = hex("04 00 04 00 31 00 02") + hex("01 00 10 00") + irk + hex("04 00 10 00") + enc
        val k = Aap.parse(p) as Aap.Msg.Keys
        assertArrayEquals(irk, k.irk); assertArrayEquals(enc, k.enc)
    }

    @Test fun rpaSpecVector() {
        // Bluetooth Core spec sample: IRK ec0234a357c8ad05341010a60a397d9b, prand 708194 -> hash 0dfbaa
        val irkBe = hex("ec 02 34 a3 57 c8 ad 05 34 10 10 a6 0a 39 7d 9b")
        assertTrue(Proximity.addressMatches("70:81:94:0D:FB:AA", irkBe.reversedArray()))
        assertFalse(Proximity.addressMatches("70:81:94:0D:FB:AB", irkBe.reversedArray()))
    }

    @Test fun proximityAd() {
        // AirPods Pro 2: primary left (bit5), left in ear (bit3 when primary is out of case), right 80%, left 90%, case 50% charging, lid closed
        val d = hex("07 19 01 14 20 28 89 45 08 00 05") + ByteArray(16)
        val a = Proximity.parse("AA:BB:CC:DD:EE:FF", -50, d)!!
        assertEquals(0x1420, a.modelId)
        assertEquals(90, a.left); assertEquals(80, a.right); assertEquals(50, a.case)
        assertTrue(a.caseCharging); assertFalse(a.leftCharging)
        assertTrue(a.leftInEar); assertFalse(a.rightInEar)
        assertFalse(a.lidOpen)
        assertEquals("AirPods Pro 2", Proximity.modelName(a.modelId))
    }
}
