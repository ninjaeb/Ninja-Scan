package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptParserTest {

    private val malaysianReceipt = """
        TAN CHONG TRADING SDN BHD
        (Co. Reg 123456-X)
        SST ID: A01-2345-67890123
        TAX INVOICE
        Date: 18/12/2026 14:32
        1 x Nasi Lemak        8.50
        2 x Teh Tarik         6.00
        Subtotal             14.50
        SST 6%                0.87
        Total (RM)           15.37
        Rounding              0.03
        Total (Rounded)      15.40
        CASH                 20.00
        CHANGE                4.60
    """.trimIndent()

    @Test fun readsAMalaysianReceipt() {
        val r = ReceiptParser.parse(malaysianReceipt)
        assertEquals("TAN CHONG TRADING SDN BHD", r.merchant)
        assertEquals("2026-12-18", ReceiptParser.formatDate(r.dateMillis))
        assertEquals(1537L, r.totalCents)
        assertEquals(87L, r.taxCents)
        assertEquals("MYR", r.currency)
    }

    @Test fun prefersGrandTotalOverPlainTotal() {
        val r = ReceiptParser.parse("Shop\nTotal 10.00\nGrand Total 12.50\n")
        assertEquals(1250L, r.totalCents)
    }

    @Test fun ignoresSubtotalAndCashTendered() {
        val r = ReceiptParser.parse("Shop\nSubtotal 99.00\nCash 100.00\nTotal 45.90\n")
        assertEquals(4590L, r.totalCents)
    }

    @Test fun readsMalayAndChineseKeywords() {
        assertEquals(2500L, ReceiptParser.parse("Kedai Maju\nJumlah Besar RM 25.00").totalCents)
        assertEquals(8800L, ReceiptParser.parse("好运来商行\n合计 RM88.00").totalCents)
    }

    @Test fun readsThousandsSeparators() {
        assertEquals(123450L, ReceiptParser.parse("Acme\nTotal Amount 1,234.50").totalCents)
    }

    @Test fun figureOnTheNextLineIsFound() {
        assertEquals(3000L, ReceiptParser.parse("Acme\nAMOUNT DUE\n30.00").totalCents)
    }

    @Test fun noTotalMeansNull() {
        assertNull(ReceiptParser.parse("Acme\nThank you\n0123456789").totalCents)
    }

    @Test fun phoneNumbersAndPercentagesAreNotAmounts() {
        assertEquals(emptyList<Long>(), ReceiptParser.amountsIn("Tel 03-1234 5678 SST 6% 10"))
        assertEquals(listOf(1050L), ReceiptParser.amountsIn("Total 10.50 qty 3"))
    }

    @Test fun parsesDateFormats() {
        fun d(s: String) = ReceiptParser.formatDate(ReceiptParser.findDateIn(s))
        assertEquals("2026-12-18", d("2026-12-18"))
        assertEquals("2026-12-18", d("18/12/2026"))
        assertEquals("2026-12-18", d("18-12-26"))
        assertEquals("2026-12-18", d("18 Dec 2026"))
        assertEquals("2026-12-18", d("Dec 18, 2026"))
        assertEquals("2026-12-18", d("12/18/2026")) // can't be day 12 month 18, so it's month-first
    }

    @Test fun rejectsImpossibleDates() {
        assertNull(ReceiptParser.findDateIn("31/02/2026"))
        assertNull(ReceiptParser.findDateIn("18/12/1899"))
    }

    @Test fun detectsCurrencies() {
        assertEquals("SGD", ReceiptParser.parse("Shop\nTotal S$12.00").currency)
        assertEquals("USD", ReceiptParser.parse("Shop\nTotal 12.00 USD").currency)
        assertNull(ReceiptParser.parse("Shop\nTotal 12.00").currency)
    }

    @Test fun merchantSkipsGenericHeadings() {
        assertEquals("Kedai Runcit Ali", ReceiptParser.parse("RECEIPT\nKedai Runcit Ali\nTotal 5.00").merchant)
    }

    @Test fun parsesTypedAmounts() {
        assertEquals(4500L, ReceiptParser.parseAmountToCents("45"))
        assertEquals(4550L, ReceiptParser.parseAmountToCents("45.5"))
        assertEquals(123450L, ReceiptParser.parseAmountToCents("RM 1,234.50"))
        assertEquals(1230L, ReceiptParser.parseAmountToCents("12,30"))
        assertNull(ReceiptParser.parseAmountToCents("abc"))
        assertNull(ReceiptParser.parseAmountToCents(""))
    }

    @Test fun formatsCentsAsPlainDecimals() {
        assertEquals("1234.50", ReceiptParser.formatCents(123450))
        assertEquals("0.05", ReceiptParser.formatCents(5))
    }

    @Test fun parsesTypedIsoDates() {
        assertEquals("2026-12-18", ReceiptParser.formatDate(ReceiptParser.parseIsoDate("2026-12-18")))
        assertNull(ReceiptParser.parseIsoDate("18/12/2026"))
        assertNull(ReceiptParser.parseIsoDate("2026-13-01"))
    }
}
