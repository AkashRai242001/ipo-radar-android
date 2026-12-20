package com.iporadar.app

import com.iporadar.app.data.remote.FreeWebIpoFetcher
import com.iporadar.app.domain.BiddingStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FreeWebIpoFetcherTest {

    @Test
    fun parseInvestorGainRows_extractsEscapedNextJsJson() {
        val sampleHtml = """
            <script>self.__next_f.push([1,"{\"initialTableResponse\":{\"reportTableData\":[{\"~orderby1\":8200,\"~ipo_status1\":\"O\",\"~ipo_category1\":\"IPO\",\"~max_gmp1\":\"307\",\"Name\":\"\u003ca href=\\\"/gmp/anjali-labtech-ipo/2040/\\\" title=\\\"Anjali Labtech\\\"\u003eAnjali Labtech\u003c/a\u003e\",\"Sub\":\"3.09x\",\"Price (₹)\":\"539\",\"IPO Size\":\"₹1100.00 Cr\",\"Lot\":\"27\",\"~P/E\":\"40.25\",\"~Srt_Open\":\"2026-12-18\",\"~Srt_Close\":\"2026-12-22\",\"~Srt_BoA_Dt\":\"2026-12-23\",\"~Str_Listing\":\"2026-12-28\",\"Anchor\":\"\u003cspan style=\\\"color:green;\\\"\u003e✅\u003c/span\u003e\",\"Updated-On\":\"\u003cb\u003e20-Dec 22:02\u003c/b\u003e\",\"~urlrewrite_folder_name\":\"/gmp/anjali-labtech-ipo/2040/\",\"~gmp_percent_calc\":\"49.35\",\"~ipo_name\":\"Anjali Labtech\"}]}}"])</script>
        """.trimIndent()

        val rows = FreeWebIpoFetcher.parseInvestorGainRows(sampleHtml)
        assertEquals(1, rows.size)
        val r = rows.first()
        assertEquals("Anjali Labtech", r.name)
        assertEquals("O", r.status)
        assertEquals("mainboard", r.board)
        assertEquals(539.0, r.priceHigh, 0.01)
        assertEquals(49.35, r.gmpPctCalc, 0.01)
        assertEquals(307.0, r.maxGmpRs!!, 0.01)
        assertEquals(3.09, r.subOverall!!, 0.01)
        assertEquals(1100.0, r.issueSizeCr!!, 0.01)
        assertEquals(27, r.lotSize)
        assertEquals(40.25, r.peRatio!!, 0.01)
        assertTrue(r.hasAnchor)
        assertEquals("/gmp/anjali-labtech-ipo/2040/", r.detailPath)
    }

    @Test
    fun parseInvestorGainMetaGmp_extractsExactRupeeGmp() {
        val meta = """{"name":"description","content":"Anjali Labtech IPO Latest GMP Today is ₹266. Check Live Grey Market Premium"}"""
        val gmp = FreeWebIpoFetcher.parseInvestorGainMetaGmp(meta)
        assertNotNull(gmp)
        assertEquals(266.0, gmp!!, 0.01)
    }

    @Test
    fun parseIpoJiDetail_extractsSubscriptionOfsAndFinancials() {
        val html = """
            <html><body>
            Carlsberg India IPO is a ₹3,672.8 crore book-built issue priced at ₹404-425 per share.
            Price band ₹404-425 per equity share Lot size 35 Listing at BSE, NSE
            Qualified Institutional Buyers (QIBs) 0.28x Retail Individual Investors (RIIs) 2.16x
            Non-Institutional Investors (NIIs) 5.45x Retail 2.16x Total 2.33x
            Last updated: 18 Dec 2026, 05:55 PM
            Total issue size 8,64,18,887 shares (aggregating up to ₹3672.8 crore)
            Offer for sale (OFS) 8,64,18,887 shares (aggregating up to ₹3672.8 crore)
            Anchor Investor Shares Offered 2,59,25,665 (30%)
            P/E Pre IPO 45.80 P/E Post IPO 39.94 RoNW 24.87%
            30-Sep-26 31-Mar-26 31-Mar-25 31-Mar-24
            Profit After Tax 306.39 534.51 437.94 321.03
            </body></html>
        """.trimIndent()

        val detail = FreeWebIpoFetcher.parseIpoJiDetail(html, "https://www.ipoji.com/ipo/carlsberg-india-ipo")
        assertEquals(404.0, detail.priceLow!!, 0.01)
        assertEquals(425.0, detail.priceHigh!!, 0.01)
        assertEquals(35, detail.lotSize)
        assertEquals("NSE/BSE", detail.exchange)
        assertEquals(0.28, detail.subQib!!, 0.01)
        assertEquals(5.45, detail.subNii!!, 0.01)
        assertEquals(2.16, detail.subRetail!!, 0.01)
        assertEquals(2.33, detail.subOverall!!, 0.01)
        assertEquals(3672.8, detail.issueSizeCr!!, 0.1)
        assertEquals(0.0, detail.freshIssueCr!!, 0.01)
        assertEquals(3672.8, detail.ofsCr!!, 0.1)
        assertEquals(39.94, detail.peRatio!!, 0.01)
        assertEquals(24.87, detail.ronwPct!!, 0.01)
        // (534.51 - 437.94) / 437.94 * 100 = 22.05%
        assertEquals(22.05, detail.patGrowthPct!!, 0.1)
        assertFalse(detail.latestPatNegative)
        assertEquals(30.0, detail.anchorPercent!!, 0.01)
    }

    @Test
    fun inferStage_computesExactBiddingDay() {
        assertEquals(BiddingStage.UPCOMING, FreeWebIpoFetcher.inferStage("U", "2026-12-22", "2026-12-24", LocalDate.of(2026, 12, 20)))
        assertEquals(BiddingStage.DAY1, FreeWebIpoFetcher.inferStage("O", "2026-12-21", "2026-12-23", LocalDate.of(2026, 12, 21)))
        assertEquals(BiddingStage.DAY2, FreeWebIpoFetcher.inferStage("O", "2026-12-17", "2026-12-21", LocalDate.of(2026, 12, 20)))
        assertEquals(BiddingStage.FINAL, FreeWebIpoFetcher.inferStage("O", "2026-12-17", "2026-12-21", LocalDate.of(2026, 12, 21)))
        assertEquals(BiddingStage.CLOSED, FreeWebIpoFetcher.inferStage("C", "2026-12-16", "2026-12-18", LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun findBestIpoJiSlug_matchesCompanyNames() {
        val slugs = listOf("/ipo/carlsberg-india-ipo", "/ipo/anjali-labtech-ipo", "/ipo/ujin-pharma-ipo")
        assertEquals("/ipo/carlsberg-india-ipo", FreeWebIpoFetcher.findBestIpoJiSlug("Carlsberg India", slugs))
        assertEquals("/ipo/anjali-labtech-ipo", FreeWebIpoFetcher.findBestIpoJiSlug("Anjali Labtech", slugs))
    }
}
