package bd.shad.loanbook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerTest {
    @Test fun lakhGrouping() {
        assertEquals("0", Fmt.amount(0))
        assertEquals("999", Fmt.amount(99900))
        assertEquals("1,000", Fmt.amount(100000))
        assertEquals("1,23,456", Fmt.amount(12345600))
        assertEquals("12,34,56,789", Fmt.amount(123456789_00))
        assertEquals("1,500.50", Fmt.amount(150050))
        assertEquals("Tk 5,000", Fmt.tk(500000))
    }

    @Test fun parsing() {
        assertEquals(500000L, Fmt.parse("5,000"))
        assertEquals(500050L, Fmt.parse("5000.5"))
        assertEquals(500000L, Fmt.parse("৫০০০"))
        assertNull(Fmt.parse(""))
        assertNull(Fmt.parse("abc"))
        assertNull(Fmt.parse("-5"))
        assertEquals("5000", Fmt.plain(500000))
        assertEquals("5000.50", Fmt.plain(500050))
    }

    @Test fun balances() {
        val a = Loan(personId = "p", kind = Kind.LENT, amount = 1000_00, day = 100, due = 110,
            payments = listOf(Payment(amount = 300_00, day = 105)))
        val b = Loan(personId = "p", kind = Kind.BORROWED, amount = 200_00, day = 101)
        val c = Loan(personId = "q", kind = Kind.LENT, amount = 50_00, day = 90, payments = listOf(Payment(amount = 50_00, day = 95)))
        assertEquals(700_00L, a.left)
        assertTrue(c.settled)
        val t = Ledger.totals(listOf(a, b, c), today = 120)
        assertEquals(700_00L, t.owedToMe)
        assertEquals(200_00L, t.iOwe)
        assertEquals(500_00L, t.net)
        assertEquals(2, t.openLoans)
        assertEquals(1, t.overdue)
        assertEquals(500_00L, Ledger.net(listOf(a, b)))
        assertEquals(listOf(a), Ledger.dueSoon(listOf(a, b, c), today = 109, days = 1))
    }

    @Test fun statementRunsInOrder() {
        val a = Loan(personId = "p", kind = Kind.LENT, amount = 1000_00, day = 100, created = 1,
            payments = listOf(Payment(amount = 300_00, day = 105, created = 3)))
        val b = Loan(personId = "p", kind = Kind.BORROWED, amount = 200_00, day = 101, created = 2)
        val st = Ledger.statement(listOf(a, b))
        assertEquals(listOf(1000_00L, 800_00L, 500_00L), st.map { it.balance })
    }

    @Test fun jsonRoundTrip() {
        val a = Loan(personId = "p", kind = Kind.BORROWED, amount = 123_45, day = 100, due = null, note = "rice, \"bag\"",
            payments = listOf(Payment(amount = 23_45, day = 101, note = "bKash")))
        val back = Loan.fromJson(a.toJson())
        assertEquals(a, back)
        val withDue = a.copy(due = 130)
        assertEquals(130L, Loan.fromJson(withDue.toJson()).due)
    }

    @Test fun csvIsSafe() {
        assertEquals("\"a, b\"", Ledger.csvCell("a, b"))
        assertEquals("\"say \"\"hi\"\"\"", Ledger.csvCell("say \"hi\""))
        assertEquals("'=SUM(A1)", Ledger.csvCell("=SUM(A1)"))
        val p = Person(id = "p", name = "Rahim")
        val csv = Ledger.csv(listOf(p), listOf(Loan(personId = "p", kind = Kind.LENT, amount = 500_00, day = 0)))
        assertTrue(csv.contains("Lent,Rahim,,1970-01-01,,500,0,500,"))
    }
}
